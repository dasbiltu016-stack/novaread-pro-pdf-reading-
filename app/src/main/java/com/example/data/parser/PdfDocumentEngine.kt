package com.example.data.parser

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.collection.LruCache
import com.example.data.model.PdfColorMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class PdfDocumentEngine(private val pdfFile: File) : AutoCloseable {

    private val mutex = Mutex()
    private var descriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null

    private val bitmapCache = object : LruCache<String, Bitmap>(12) {
        override fun entryRemoved(evicted: Boolean, key: String, oldValue: Bitmap, newValue: Bitmap?) {
            // Let GC collect evicted bitmaps safely without recycling while Compose draws
        }
    }

    suspend fun getPageCount(): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            ensureOpen().pageCount
        }
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        autoCropMargins: Boolean = false
    ): Bitmap? = withContext(Dispatchers.IO) {
        val safeWidth = targetWidthPx.coerceIn(320, 2400)
        val cacheKey = "${pageIndex}_${safeWidth}_$autoCropMargins"
        bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        mutex.withLock {
            val r = ensureOpen()
            if (pageIndex !in 0 until r.pageCount) return@withContext null
            r.openPage(pageIndex).use { page ->
                val aspect = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
                val targetHeight = (safeWidth * aspect).toInt().coerceIn(320, 3600)
                val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                val finalBitmap = if (autoCropMargins) cropWhiteMargins(bitmap) else bitmap
                bitmapCache.put(cacheKey, finalBitmap)
                finalBitmap
            }
        }
    }

    private fun cropWhiteMargins(source: Bitmap): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        var left = w
        var top = h
        var right = 0
        var bottom = 0
        val step = 4

        for (y in 0 until h step step) {
            for (x in 0 until w step step) {
                val c = pixels[y * w + x]
                val r = Color.red(c)
                val g = Color.green(c)
                val b = Color.blue(c)
                if (r < 242 || g < 242 || b < 242) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }

        if (right <= left || bottom <= top) return source
        val pad = (w * 0.025f).toInt()
        val cropRect = Rect(
            (left - pad).coerceAtLeast(0),
            (top - pad).coerceAtLeast(0),
            (right + pad).coerceAtMost(w),
            (bottom + pad).coerceAtMost(h)
        )
        if (cropRect.width() < w * 0.35 || cropRect.height() < h * 0.35) return source
        return Bitmap.createBitmap(source, cropRect.left, cropRect.top, cropRect.width(), cropRect.height())
    }

    private fun ensureOpen(): PdfRenderer {
        renderer?.let { return it }
        val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        descriptor = pfd
        return PdfRenderer(pfd).also { renderer = it }
    }

    override fun close() {
        runCatching { renderer?.close() }
        runCatching { descriptor?.close() }
        renderer = null
        descriptor = null
        bitmapCache.evictAll()
    }

    companion object {
        fun renderCoverToFile(pdfFile: File, outCoverFile: File): Boolean {
            return runCatching {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { r ->
                        if (r.pageCount <= 0) return false
                        r.openPage(0).use { page ->
                            val w = 480
                            val h = (w * (page.height.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceIn(320, 900)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            outCoverFile.parentFile?.mkdirs()
                            outCoverFile.outputStream().use { os ->
                                bmp.compress(Bitmap.CompressFormat.JPEG, 88, os)
                            }
                            true
                        }
                    }
                }
            }.getOrDefault(false)
        }

        fun colorFilterFor(mode: PdfColorMode): ColorMatrixColorFilter? {
            return when (mode) {
                PdfColorMode.ORIGINAL -> null
                PdfColorMode.NIGHT_INVERT -> ColorMatrixColorFilter(
                    ColorMatrix(
                        floatArrayOf(
                            -1f, 0f, 0f, 0f, 255f,
                            0f, -1f, 0f, 0f, 255f,
                            0f, 0f, -1f, 0f, 255f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
                PdfColorMode.SEPIA_PAPER -> ColorMatrixColorFilter(
                    ColorMatrix(
                        floatArrayOf(
                            0.95f, 0f, 0f, 0f, 0f,
                            0f, 0.89f, 0f, 0f, 0f,
                            0f, 0f, 0.78f, 0f, 0f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
                PdfColorMode.HIGH_CONTRAST -> {
                    val sat = ColorMatrix().apply { setSaturation(0f) }
                    val contrast = ColorMatrix(
                        floatArrayOf(
                            1.35f, 0f, 0f, 0f, -40f,
                            0f, 1.35f, 0f, 0f, -40f,
                            0f, 0f, 1.35f, 0f, -40f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                    sat.postConcat(contrast)
                    ColorMatrixColorFilter(sat)
                }
            }
        }
    }
}
