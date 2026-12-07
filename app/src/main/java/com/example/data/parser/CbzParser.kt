package com.example.data.parser

import com.example.data.model.BookChapter
import com.example.data.model.ParsedBook
import com.example.data.model.TocItem
import java.io.File
import java.util.zip.ZipFile

object CbzParser {

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif")

    fun parse(
        cbzFile: File,
        cacheDir: File,
        coverOutputDir: File? = null,
        bookUniqueKey: String = cbzFile.nameWithoutExtension
    ): Pair<ParsedBook, String?> {
        val extractDir = File(cacheDir, "cbz_$bookUniqueKey").apply { mkdirs() }
        val extractedPaths = mutableListOf<String>()

        ZipFile(cbzFile).use { zip ->
            val entries = zip.entries().asSequence()
                .filter { !it.isDirectory }
                .filter { entry ->
                    val ext = entry.name.substringAfterLast('.', "").lowercase()
                    ext in imageExtensions && !entry.name.contains("__MACOSX")
                }
                .sortedBy { naturalSortKey(it.name) }
                .toList()

            entries.forEachIndexed { idx, entry ->
                val ext = entry.name.substringAfterLast('.', "jpg")
                val outFile = File(extractDir, "page_${idx.toString().padStart(4, '0')}.$ext")
                if (!outFile.exists()) {
                    zip.getInputStream(entry).use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                extractedPaths += outFile.absolutePath
            }
        }

        var coverPath: String? = null
        if (extractedPaths.isNotEmpty() && coverOutputDir != null) {
            coverOutputDir.mkdirs()
            val first = File(extractedPaths.first())
            val coverFile = File(coverOutputDir, "${bookUniqueKey}_cover.${first.extension}")
            first.copyTo(coverFile, overwrite = true)
            coverPath = coverFile.absolutePath
        }

        val toc = extractedPaths.mapIndexed { i, _ ->
            TocItem("Page ${i + 1}", i, 0)
        }

        val parsed = ParsedBook(
            title = cbzFile.nameWithoutExtension,
            author = "Comic Archive (${extractedPaths.size} pages)",
            description = "CBZ Graphic Novel / Manga",
            chapters = listOf(
                BookChapter(0, "Pages", emptyList(), "", 0)
            ),
            toc = toc,
            totalWords = 0,
            imagePages = extractedPaths
        )
        return parsed to coverPath
    }

    private fun naturalSortKey(input: String): String {
        return input.lowercase().replace(Regex("\\d+")) { m ->
            m.value.padStart(8, '0')
        }
    }
}
