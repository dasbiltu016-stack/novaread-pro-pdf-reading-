package com.example.data.parser

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.local.dao.BookDao
import com.example.data.local.dao.ShelfDao
import com.example.data.local.entity.ShelfEntity
import com.example.data.model.BookFormat
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SampleLibrarySeeder(
    private val importer: BookImporter,
    private val bookDao: BookDao,
    private val shelfDao: ShelfDao
) {
    suspend fun seedIfEmpty() {
        if (bookDao.getBookCount() > 0) return

        // Default shelves
        shelfDao.insertShelf(ShelfEntity(name = "General", accentHex = 0xFFE8B86D))
        shelfDao.insertShelf(ShelfEntity(name = "Philosophy", accentHex = 0xFF81C784))
        shelfDao.insertShelf(ShelfEntity(name = "Fiction", accentHex = 0xFF64B5F6))
        shelfDao.insertShelf(ShelfEntity(name = "Reference", accentHex = 0xFFBA68C8))

        // 1. Meditations EPUB
        val meditationsFile = File(importer.booksDir, "sample_meditations.epub")
        writeEpubFile(
            dest = meditationsFile,
            title = "Meditations",
            author = "Marcus Aurelius",
            description = "Personal philosophical writings of the Roman Emperor Marcus Aurelius on Stoic virtue, equanimity, and duty.",
            chapters = listOf(
                "Book I — Debts and Lessons" to """
                    <h2>From My Grandfather Verus</h2>
                    <p>From my grandfather Verus I learned good morals and the government of my temper. From the reputation and remembrance of my father, modesty and a manly character.</p>
                    <p>From my mother, piety and beneficence, and abstinence, not only from evil deeds, but even from evil thoughts; and further, simplicity in my way of living, far removed from the habits of the rich.</p>
                    <blockquote>"Nothing happens to any man that he is not formed by nature to bear."</blockquote>
                    <p>From my governor, to be neither of the green nor of the blue party at the games in the Circus, nor a partizan either of the Parmularius or the Scutarius at the gladiators' fights; from him too I learned endurance of labor, and to want little, and to work with my own hands.</p>
                """.trimIndent(),
                "Book II — On Morning Resolve" to """
                    <h2>Begin the Morning</h2>
                    <p>Begin the morning by saying to thyself, I shall meet with the busy-body, the ungrateful, arrogant, deceitful, envious, unsocial. All these things happen to them by reason of their ignorance of what is good and evil.</p>
                    <p>But I who have seen the nature of the good that it is beautiful, and of the bad that it is ugly, and the nature of him who does wrong, that it is akin to me, not only of the same blood or seed, but that it participates in the same intelligence and the same portion of the divinity, I can neither be injured by any of them.</p>
                    <p>Remember how long thou hast been putting off these things, and how often thou hast received an opportunity from the gods, and yet dost not use it. Thou must now at last perceive of what universe thou art a part, and of what administrator of the universe thy existence is an efflux.</p>
                """.trimIndent(),
                "Book IV — The Inner Citadel" to """
                    <h2>Retreat Within</h2>
                    <p>Men seek retreats for themselves, houses in the country, sea-shores, and mountains; and thou too art wont to desire such things very much. But this is altogether a mark of the most common sort of men, for it is in thy power whenever thou shalt choose to retire into thyself.</p>
                    <blockquote>"The happiness of your life depends upon the quality of your thoughts: therefore, guard accordingly, and take care that you entertain no notions unsuitable to virtue and reasonable nature."</blockquote>
                    <p>Look within. Within is the fountain of good, and it will ever bubble up, if thou wilt ever dig. Tranquility is nothing else than the good ordering of the mind.</p>
                """.trimIndent()
            )
        )
        bookDao.insertBook(
            importer.buildEntityFromFile(
                file = meditationsFile,
                format = BookFormat.EPUB,
                fallbackTitle = "Meditations",
                uniqueKey = "sample_meditations",
                shelfName = "Philosophy",
                isBundledSample = true,
                customAuthor = "Marcus Aurelius",
                customPalette = 0xFF1E3A2F.toInt() to 0xFF0F211A.toInt()
            )
        )

        // 2. The Art of War EPUB
        val artOfWarFile = File(importer.booksDir, "sample_art_of_war.epub")
        writeEpubFile(
            dest = artOfWarFile,
            title = "The Art of War",
            author = "Sun Tzu",
            description = "Ancient Chinese treatise on strategy, foresight, adaptability, and achieving victory without unnecessary conflict.",
            chapters = listOf(
                "I. Laying Plans" to """
                    <h2>Five Constant Factors</h2>
                    <p>Sun Tzu said: The art of war is of vital importance to the State. It is a matter of life and death, a road either to safety or to ruin. Hence it is a subject of inquiry which can on no account be neglected.</p>
                    <p>The art of war, then, is governed by five constant factors, to be taken into account in one's deliberations, when seeking to determine the conditions obtaining in the field. These are: The Moral Law; Heaven; Earth; The Commander; Method and discipline.</p>
                    <blockquote>"All warfare is based on deception. Hence, when we are able to attack, we must seem unable; when using our forces, we must seem inactive."</blockquote>
                """.trimIndent(),
                "III. Attack by Stratagem" to """
                    <h2>Supreme Excellence</h2>
                    <p>In the practical art of war, the best thing of all is to take the enemy's country whole and intact; to shatter and destroy it is not so good. So, too, it is better to recapture an army entire than to destroy it.</p>
                    <blockquote>"Hence to fight and conquer in all your battles is not supreme excellence; supreme excellence consists in breaking the enemy's resistance without fighting."</blockquote>
                    <p>If you know the enemy and know yourself, you need not fear the result of a hundred battles. If you know yourself but not the enemy, for every victory gained you will also suffer a defeat.</p>
                """.trimIndent(),
                "V. Energy & Momentum" to """
                    <h2>Direct and Indirect</h2>
                    <p>The control of a large force is the same principle as the control of a few men: it is merely a question of dividing up their numbers. In battle, there are not more than two methods of attack—the direct and the indirect; yet these two in combination give rise to an endless series of maneuvers.</p>
                    <p>Water shapes its course according to the nature of the ground over which it flows; the soldier works out his victory in relation to the foe whom he is facing.</p>
                """.trimIndent()
            )
        )
        bookDao.insertBook(
            importer.buildEntityFromFile(
                file = artOfWarFile,
                format = BookFormat.EPUB,
                fallbackTitle = "The Art of War",
                uniqueKey = "sample_art_of_war",
                shelfName = "Philosophy",
                isBundledSample = true,
                customAuthor = "Sun Tzu",
                customPalette = 0xFF4A1D24.toInt() to 0xFF280E12.toInt()
            )
        )

        // 3. A Scandal in Bohemia EPUB
        val sherlockFile = File(importer.booksDir, "sample_sherlock.epub")
        writeEpubFile(
            dest = sherlockFile,
            title = "A Scandal in Bohemia",
            author = "Arthur Conan Doyle",
            description = "Sherlock Holmes and Dr. Watson investigate a royal cipher and the remarkable Irene Adler in Victorian London.",
            chapters = listOf(
                "Chapter I — Baker Street" to """
                    <h2>The Woman</h2>
                    <p>To Sherlock Holmes she is always <em>the</em> woman. I have seldom heard him mention her under any other name. In his eyes she eclipses and predominates the whole of her sex.</p>
                    <p>It was not that he felt any emotion akin to love for Irene Adler. All emotions, and that one particularly, were abhorrent to his cold, precise but admirably balanced mind.</p>
                    <blockquote>"You see, but you do not observe. The distinction is clear."</blockquote>
                    <p>I had seen little of Holmes lately. My marriage had drifted us away from each other. My own complete happiness, and the home-centred interests which rise up around the man who first finds himself master of his own establishment, were sufficient to absorb all my attention.</p>
                """.trimIndent(),
                "Chapter II — The Masked Visitor" to """
                    <h2>A Singular Note</h2>
                    <p>A slow and heavy step, which had been heard upon the stairs and in the passage, paused immediately outside the door. Then there was a loud and authoritative tap.</p>
                    <p>"Come in!" said Holmes. A man entered who could hardly have been less than six feet six inches in height, with the chest and limbs of a Hercules. His dress was rich with a richness which would, in England, be looked upon as akin to bad taste.</p>
                    <p>"You may address me as the Count Von Kramm, a Bohemian nobleman. I understand that this gentleman, your friend, is a man of honour and discretion, whom I may trust with a matter of the most extreme importance."</p>
                """.trimIndent()
            )
        )
        bookDao.insertBook(
            importer.buildEntityFromFile(
                file = sherlockFile,
                format = BookFormat.EPUB,
                fallbackTitle = "A Scandal in Bohemia",
                uniqueKey = "sample_sherlock",
                shelfName = "Fiction",
                isBundledSample = true,
                customAuthor = "Arthur Conan Doyle",
                customPalette = 0xFF1B263B.toInt() to 0xFF0D1321.toInt()
            )
        )

        // 4. Real Multi-Page PDF Sample
        val pdfFile = File(importer.booksDir, "sample_typography_manual.pdf")
        writeSamplePdf(pdfFile)
        bookDao.insertBook(
            importer.buildEntityFromFile(
                file = pdfFile,
                format = BookFormat.PDF,
                fallbackTitle = "Editorial Typography Specimen",
                uniqueKey = "sample_pdf",
                shelfName = "Reference",
                isBundledSample = true,
                customAuthor = "NovaRead Press"
            )
        )

        // 5. Markdown Feature Guide
        val mdFile = File(importer.booksDir, "sample_novaread_guide.md")
        mdFile.writeText(
            """
            # NovaRead Pro Field Manual

            Welcome to **NovaRead Pro** — a distraction-free, completely offline sanctuary for deep reading across *EPUB, PDF, FB2, CBZ, Markdown, HTML, and TXT*.

            ---

            ## Typography & Visual Comfort

            Open the **Aa Appearance** sheet at any time while reading to fine-tune:
            - **6 Bundled Offline Fonts**: Literata, Merriweather, Lora, Lexend, Plus Jakarta Sans, and JetBrains Mono.
            - **8 Curated Color Themes**: From *Paperback Cream* and *Warm Sepia* to *OLED Pitch Black* and *Amber Eye-Care*.
            - **Bionic Focus Assist**: Boldens initial word stems to anchor your eyes during rapid reading.
            - **Blue Light Filter & Ultra-Dim**: Read comfortably in dark rooms below hardware brightness limits.

            > "A room without books is like a body without a soul." — Marcus Tullius Cicero

            ## Speed Reading & Audio

            - **RSVP Speed Reader**: Rapid Serial Visual Presentation focuses one word at a time with an *Optimal Recognition Point* anchor from 200 to 750 WPM.
            - **Offline Read Aloud (TTS)**: Listen hands-free with pitch, speed, and sleep timer controls.
            - **Auto-Scroll Teleprompter**: Smooth hands-free vertical rolling with instant speed slider.

            ```
            Quick Tap Zones:
            [ Left 30% ]   -> Previous Page
            [ Center 40% ] -> Toggle Reader Menu
            [ Right 30% ]  -> Next Page
            ```

            ## Highlights, Dictionary & Flashcards

            Tap any paragraph to highlight in 5 colors, attach marginalia notes, or tap any word (like *equanimity*, *stratagem*, or *palimpsest*) to consult the offline lexicon and build your personal Vocabulary deck.
            """.trimIndent()
        )
        bookDao.insertBook(
            importer.buildEntityFromFile(
                file = mdFile,
                format = BookFormat.MD,
                fallbackTitle = "NovaRead Pro Field Manual",
                uniqueKey = "sample_guide",
                shelfName = "Reference",
                isBundledSample = true,
                customAuthor = "NovaRead Pro",
                customPalette = 0xFF3A2D4C.toInt() to 0xFF1F172B.toInt()
            )
        )
    }

    private fun writeEpubFile(
        dest: File,
        title: String,
        author: String,
        description: String,
        chapters: List<Pair<String, String>>
    ) {
        ZipOutputStream(dest.outputStream()).use { zos ->
            // mimetype must be first
            zos.putNextEntry(ZipEntry("mimetype"))
            zos.write("application/epub+zip".toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("META-INF/container.xml"))
            zos.write(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent().toByteArray(Charsets.UTF_8)
            )
            zos.closeEntry()

            val manifestItems = chapters.indices.joinToString("\n") { i ->
                """    <item id="ch$i" href="chapter_$i.xhtml" media-type="application/xhtml+xml"/>"""
            }
            val spineItems = chapters.indices.joinToString("\n") { i ->
                """    <itemref idref="ch$i"/>"""
            }

            val opfXml = buildString {
                appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                appendLine("""<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="BookId">""")
                appendLine("""  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">""")
                appendLine("""    <dc:title>${escapeXml(title)}</dc:title>""")
                appendLine("""    <dc:creator>${escapeXml(author)}</dc:creator>""")
                appendLine("""    <dc:description>${escapeXml(description)}</dc:description>""")
                appendLine("""    <dc:language>en</dc:language>""")
                appendLine("""  </metadata>""")
                appendLine("""  <manifest>""")
                appendLine("""    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>""")
                appendLine(manifestItems)
                appendLine("""  </manifest>""")
                appendLine("""  <spine toc="ncx">""")
                appendLine(spineItems)
                appendLine("""  </spine>""")
                appendLine("""</package>""")
            }
            zos.putNextEntry(ZipEntry("OEBPS/content.opf"))
            zos.write(opfXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val navPoints = chapters.mapIndexed { i, (chTitle, _) ->
                buildString {
                    appendLine("""    <navPoint id="nav$i" playOrder="${i + 1}">""")
                    appendLine("""      <navLabel><text>${escapeXml(chTitle)}</text></navLabel>""")
                    appendLine("""      <content src="chapter_$i.xhtml"/>""")
                    append("""    </navPoint>""")
                }
            }.joinToString("\n")

            val ncxXml = buildString {
                appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                appendLine("""<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">""")
                appendLine("""  <head><meta name="dtb:uid" content="novaread-sample"/></head>""")
                appendLine("""  <docTitle><text>${escapeXml(title)}</text></docTitle>""")
                appendLine("""  <navMap>""")
                appendLine(navPoints)
                appendLine("""  </navMap>""")
                appendLine("""</ncx>""")
            }
            zos.putNextEntry(ZipEntry("OEBPS/toc.ncx"))
            zos.write(ncxXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            chapters.forEachIndexed { i, (chTitle, htmlBody) ->
                val chapterXhtml = buildString {
                    appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                    appendLine("""<html xmlns="http://www.w3.org/1999/xhtml">""")
                    appendLine("""  <head><title>${escapeXml(chTitle)}</title></head>""")
                    appendLine("""  <body>""")
                    appendLine("""    <h1>${escapeXml(chTitle)}</h1>""")
                    appendLine(htmlBody)
                    appendLine("""  </body>""")
                    appendLine("""</html>""")
                }
                zos.putNextEntry(ZipEntry("OEBPS/chapter_$i.xhtml"))
                zos.write(chapterXhtml.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
    }

    private fun writeSamplePdf(dest: File) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842

        val pages = listOf(
            "Page 1 — Principles of Editorial Layout" to listOf(
                "Good typography invites the eye effortlessly across the page.",
                "Measure, leading, and margin proportion determine reading endurance.",
                "In NovaRead Pro's PDF engine, you can toggle Night Invert, Warm Sepia,",
                "Auto-Crop Margins, Pinch-Zoom, and freehand Ink Annotations directly",
                "on any page — all 100% offline using Android's native PdfRenderer.",
                "",
                "Try tapping the Ink Pen icon in the PDF toolbar to sketch or highlight",
                "directly over this specimen sheet, or switch to Warm Sepia paper mode."
            ),
            "Page 2 — Proportion & Margins" to listOf(
                "Classical page construction relies on generous outer and bottom margins",
                "so the reader's thumb never obscures the body column.",
                "",
                "Key Readability Guidelines:",
                "• Optimal line measure: 55 to 75 characters per line.",
                "• Comfortable leading: 1.4x to 1.65x the body font size.",
                "• High contrast without glare: warm cream or soft slate backgrounds.",
                "• Clear typographic hierarchy between chapter heads and body prose."
            ),
            "Page 3 — Offline Archival Reliability" to listOf(
                "Digital books belong in the hands of their readers forever.",
                "By importing documents locally into private storage and indexing",
                "bookmarks, ink strokes, and reading progress in SQLite via Room,",
                "your annotations remain intact even across flights, off-grid cabins,",
                "and decades of offline reading."
            )
        )

        pages.forEachIndexed { idx, (heading, lines) ->
            val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
            val page = doc.startPage(info)
            val canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(19, 27, 46)
                textSize = 24f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(212, 160, 74)
                strokeWidth = 2.5f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(38, 38, 42)
                textSize = 14.5f
                typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
            }
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.GRAY
                textSize = 11f
            }

            canvas.drawText(heading, 56f, 88f, headerPaint)
            canvas.drawLine(56f, 104f, pageWidth - 56f, 104f, rulePaint)

            var y = 148f
            lines.forEach { line ->
                canvas.drawText(line, 56f, y, bodyPaint)
                y += 28f
            }

            canvas.drawText("NovaRead Pro PDF Engine • Page ${idx + 1} of ${pages.size}", 56f, pageHeight - 44f, footerPaint)
            doc.finishPage(page)
        }

        dest.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    private fun escapeXml(raw: String): String =
        raw.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
}
