package com.example.data.parser

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.collection.LruCache
import com.example.data.model.PdfColorMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.InflaterInputStream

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

        fun extractAllPagesText(pdfFile: File, pageCountHint: Int = 0): List<String> {
            val count = if (pageCountHint > 0) pageCountHint else runCatching {
                ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { it.pageCount }
                }
            }.getOrDefault(0)
            if (count <= 0) return emptyList()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val nativeTexts = runCatching {
                    ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { r ->
                            (0 until r.pageCount).map { idx ->
                                r.openPage(idx).use { page ->
                                    page.textContents.joinToString(" ") { it.text }
                                        .replace(Regex("\\s+"), " ")
                                        .trim()
                                }
                            }
                        }
                    }
                }.getOrNull()
                if (nativeTexts != null && nativeTexts.any { it.isNotBlank() }) {
                    return nativeTexts
                }
            }

            return extractStreamTextsFallback(pdfFile, count)
        }

        private fun extractStreamTextsFallback(pdfFile: File, pageCount: Int): List<String> {
            val bytes = runCatching { pdfFile.readBytes() }.getOrNull() ?: return List(pageCount) { "" }
            val latin = String(bytes, Charsets.ISO_8859_1)

            // Parse objects map: objNum -> raw body
            val objRegex = Regex("""(\d+)\s+\d+\s+obj\b(.*?)endobj""", RegexOption.DOT_MATCHES_ALL)
            val objects = HashMap<Int, Pair<String, Int>>() // objNum -> (body, startOffsetInFile)
            for (m in objRegex.findAll(latin)) {
                val num = m.groupValues[1].toIntOrNull() ?: continue
                objects[num] = m.groupValues[2] to m.range.first
            }

            fun decodeStreamForObject(body: String, objStartOffset: Int): String {
                val streamIdx = body.indexOf("stream")
                val endStreamIdx = body.lastIndexOf("endstream")
                if (streamIdx < 0 || endStreamIdx <= streamIdx) return ""

                var dataStart = objStartOffset + streamIdx + "stream".length
                // Match leading "num 0 obj" length offset properly by finding stream inside body directly
                val bodyBeforeStream = body.substring(0, streamIdx)
                val bodyHeaderOffset = latin.indexOf(body, objStartOffset).coerceAtLeast(objStartOffset)
                dataStart = bodyHeaderOffset + streamIdx + "stream".length
                if (dataStart < bytes.size && bytes[dataStart] == '\r'.code.toByte()) dataStart++
                if (dataStart < bytes.size && bytes[dataStart] == '\n'.code.toByte()) dataStart++
                var dataEnd = bodyHeaderOffset + endStreamIdx
                if (dataEnd > dataStart && bytes[dataEnd - 1] == '\n'.code.toByte()) dataEnd--
                if (dataEnd > dataStart && bytes[dataEnd - 1] == '\r'.code.toByte()) dataEnd--
                if (dataEnd <= dataStart || dataEnd > bytes.size) return ""

                val slice = bytes.copyOfRange(dataStart, dataEnd)
                val isFlate = bodyBeforeStream.contains("/FlateDecode")
                val decodedBytes = if (isFlate) {
                    runCatching {
                        InflaterInputStream(ByteArrayInputStream(slice)).use { it.readBytes() }
                    }.getOrDefault(ByteArray(0))
                } else {
                    slice
                }
                return String(decodedBytes, Charsets.ISO_8859_1)
            }

            val pageTexts = mutableListOf<String>()
            val pageObjects = objects.entries
                .filter { (_, pair) ->
                    val b = pair.first
                    b.contains(Regex("""/Type\s*/Page\b""")) && !b.contains(Regex("""/Type\s*/Pages\b"""))
                }
                .sortedBy { it.key }

            for ((_, pair) in pageObjects) {
                val body = pair.first
                val contentRefs = mutableListOf<Int>()
                val arrayMatch = Regex("""/Contents\s*\[(.*?)]""", RegexOption.DOT_MATCHES_ALL).find(body)
                if (arrayMatch != null) {
                    Regex("""(\d+)\s+\d+\s+R""").findAll(arrayMatch.groupValues[1]).forEach { rm ->
                        rm.groupValues[1].toIntOrNull()?.let { contentRefs += it }
                    }
                } else {
                    Regex("""/Contents\s+(\d+)\s+\d+\s+R""").find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
                        contentRefs += it
                    }
                }
                val combined = buildString {
                    for (ref in contentRefs) {
                        val target = objects[ref] ?: continue
                        val streamStr = decodeStreamForObject(target.first, target.second)
                        val extracted = extractTextFromContentStream(streamStr)
                        if (extracted.isNotBlank()) {
                            if (isNotEmpty()) append(' ')
                            append(extracted)
                        }
                    }
                }
                pageTexts += combined.trim()
            }

            if (pageTexts.size == pageCount && pageTexts.any { it.isNotBlank() }) {
                return pageTexts
            }

            // Fallback: scan all BT..ET text streams in order
            val streamTexts = objects.values
                .sortedBy { it.second }
                .mapNotNull { (body, off) ->
                    val s = decodeStreamForObject(body, off)
                    val t = extractTextFromContentStream(s)
                    t.takeIf { it.isNotBlank() }
                }

            return if (streamTexts.size >= pageCount) {
                streamTexts.take(pageCount)
            } else {
                List(pageCount) { idx -> streamTexts.getOrElse(idx) { "" } }
            }
        }

        private fun extractTextFromContentStream(stream: String): String {
            if (stream.isBlank() || !stream.contains("BT")) return ""
            val out = StringBuilder()
            val btEtRegex = Regex("""BT\b(.*?)\bET""", RegexOption.DOT_MATCHES_ALL)
            for (block in btEtRegex.findAll(stream)) {
                val content = block.groupValues[1]
                var i = 0
                val n = content.length
                val lineBuf = StringBuilder()
                while (i < n) {
                    val ch = content[i]
                    if (ch == '(') {
                        val (str, nextIdx) = readPdfLiteralString(content, i + 1)
                        lineBuf.append(str)
                        i = nextIdx
                        continue
                    } else if (ch == '\n' || ch == '\r') {
                        if (lineBuf.isNotEmpty() && !lineBuf.endsWith(" ")) {
                            lineBuf.append(' ')
                        }
                    }
                    i++
                }
                val cleaned = lineBuf.toString().replace(Regex("\\s+"), " ").trim()
                if (cleaned.isNotEmpty()) {
                    if (out.isNotEmpty()) out.append(". ")
                    out.append(cleaned)
                }
            }
            return out.toString().replace(Regex("\\s+"), " ").trim()
        }

        private fun readPdfLiteralString(src: String, startIdx: Int): Pair<String, Int> {
            val sb = StringBuilder()
            var i = startIdx
            var depth = 1
            while (i < src.length && depth > 0) {
                val c = src[i]
                if (c == '\\' && i + 1 < src.length) {
                    val next = src[i + 1]
                    when (next) {
                        'n' -> { sb.append(' '); i += 2 }
                        'r' -> { sb.append(' '); i += 2 }
                        't' -> { sb.append(' '); i += 2 }
                        'b', 'f' -> { i += 2 }
                        '(', ')', '\\' -> { sb.append(next); i += 2 }
                        in '0'..'7' -> {
                            var oct = next.toString()
                            var j = i + 2
                            while (j < src.length && oct.length < 3 && src[j] in '0'..'7') {
                                oct += src[j]
                                j++
                            }
                            sb.append(oct.toInt(8).toChar())
                            i = j
                        }
                        else -> { sb.append(next); i += 2 }
                    }
                } else if (c == '(') {
                    depth++
                    sb.append(c)
                    i++
                } else if (c == ')') {
                    depth--
                    if (depth > 0) sb.append(c)
                    i++
                } else {
                    sb.append(c)
                    i++
                }
            }
            return sb.toString() to i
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
