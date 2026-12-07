package com.example

import com.example.data.local.OfflineDictionary
import com.example.data.model.BookFormat
import com.example.data.model.TextBlock
import com.example.data.parser.TextDocumentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ParserAndDictionaryTest {

    @Test
    fun markdownParser_parsesHeadingsQuotesAndCode() {
        val tempFile = File.createTempFile("sample_md", ".md").apply {
            writeText(
                """
                # Title One
                Intro **bold** and *italic* text.
                
                > Stoic wisdom quote
                
                ## Section Two
                ```
                val x = 42
                ```
                """.trimIndent()
            )
        }
        try {
            val parsed = TextDocumentParser.parse(tempFile, BookFormat.MD, "Fallback")
            assertEquals("Title One", parsed.title)
            assertEquals(2, parsed.chapters.size)
            assertTrue(parsed.chapters[0].blocks.any { it is TextBlock.Paragraph && it.isQuote })
            assertTrue(parsed.chapters[1].blocks.any { it is TextBlock.Paragraph && it.isCode })
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun plainTextParser_detectsChapters() {
        val tempFile = File.createTempFile("sample_txt", ".txt").apply {
            writeText(
                """
                Chapter 1: The Arrival
                
                It was a bright cold day in April.
                
                Chapter 2: The Departure
                
                They sailed at dawn across the quiet bay.
                """.trimIndent()
            )
        }
        try {
            val parsed = TextDocumentParser.parse(tempFile, BookFormat.TXT, "Novel")
            assertEquals(2, parsed.chapters.size)
            assertTrue(parsed.chapters[0].title.contains("Chapter 1"))
            assertTrue(parsed.chapters[1].title.contains("Chapter 2"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun offlineDictionary_stemsInflectedWords() {
        val direct = OfflineDictionary.lookup("equanimity")
        assertNotNull(direct)
        assertEquals("noun", direct?.partOfSpeech)

        val inflected = OfflineDictionary.lookup("observing")
        assertNotNull(inflected)
        assertEquals("observe", inflected?.word)
    }

    @Test
    fun bookFormat_mapsExtensionsAccurately() {
        assertEquals(BookFormat.EPUB, BookFormat.fromExtension("epub"))
        assertEquals(BookFormat.PDF, BookFormat.fromExtension(".PDF"))
        assertEquals(BookFormat.CBZ, BookFormat.fromExtension("cbz"))
        assertEquals(BookFormat.FB2, BookFormat.fromExtension("fb2"))
        assertEquals(BookFormat.MD, BookFormat.fromExtension("markdown"))
    }
}
