package com.example.data.model

import androidx.compose.ui.graphics.Color

enum class BookFormat(val label: String, val extensions: List<String>) {
    EPUB("EPUB", listOf("epub")),
    PDF("PDF", listOf("pdf")),
    FB2("FB2", listOf("fb2")),
    CBZ("CBZ", listOf("cbz")),
    TXT("TXT", listOf("txt")),
    MD("MD", listOf("md", "markdown")),
    HTML("HTML", listOf("html", "htm", "xhtml"));

    companion object {
        fun fromExtension(ext: String): BookFormat {
            val clean = ext.lowercase().trimStart('.')
            return entries.firstOrNull { clean in it.extensions } ?: TXT
        }
    }
}

enum class ReadingStatus(val label: String) {
    UNREAD("Unread"),
    READING("Reading"),
    FINISHED("Finished")
}

enum class SortOption(val label: String) {
    LAST_READ("Recently Read"),
    DATE_ADDED("Date Added"),
    TITLE("Title A–Z"),
    AUTHOR("Author A–Z"),
    PROGRESS("Progress %")
}

enum class HighlightColor(val label: String, val argbHex: Long, val composeColor: Color) {
    SOLAR_YELLOW("Solar Yellow", 0x66FFD54F, Color(0xFFFFD54F)),
    MINT_GREEN("Mint Sage", 0x6681C784, Color(0xFF81C784)),
    SKY_BLUE("Cerulean", 0x6664B5F6, Color(0xFF64B5F6)),
    ROSE_CORAL("Rose Coral", 0x66F06292, Color(0xFFF06292)),
    LAVENDER("Lavender", 0x66BA68C8, Color(0xFFBA68C8))
}

enum class HighlightStyle(val label: String) {
    BACKGROUND("Highlight"),
    UNDERLINE("Underline"),
    SQUIGGLE("Wave"),
    STRIKETHROUGH("Strike")
}

enum class ReaderFontFamily(val id: String, val displayName: String, val subtitle: String) {
    LITERATA("literata", "Literata", "Editorial Book Serif"),
    MERRIWEATHER("merriweather", "Merriweather", "Classic Print Serif"),
    LORA("lora", "Lora", "Warm Literary Serif"),
    LEXEND("lexend", "Lexend", "High-Legibility Sans"),
    PLUS_JAKARTA("plus_jakarta", "Plus Jakarta", "Modern Clean Sans"),
    JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono", "Technical Monospace")
}

enum class ReadingMode(val label: String) {
    PAGINATED("Paginated"),
    CONTINUOUS_SCROLL("Scroll"),
    DUAL_PAGE("2-Column")
}

enum class PageTurnAnimation(val label: String) {
    SLIDE("Slide"),
    BOOK_FLIP("Page Turn"),
    FADE("Crossfade"),
    NONE("Instant")
}

enum class PdfColorMode(val label: String) {
    ORIGINAL("Original"),
    NIGHT_INVERT("Night Invert"),
    SEPIA_PAPER("Warm Sepia"),
    HIGH_CONTRAST("Crisp Gray")
}

enum class TapAction(val label: String) {
    PREV_PAGE("Previous Page"),
    NEXT_PAGE("Next Page"),
    TOGGLE_MENU("Reader Menu"),
    TOGGLE_NIGHT("Night Mode"),
    ADD_BOOKMARK("Quick Bookmark"),
    TOGGLE_TTS("Read Aloud (TTS)"),
    NONE("Do Nothing")
}

enum class TextAlignOption(val label: String) {
    LEFT("Left"),
    JUSTIFY("Justify")
}

data class ReaderThemePreset(
    val id: String,
    val name: String,
    val backgroundHex: Long,
    val textHex: Long,
    val accentHex: Long,
    val secondaryTextHex: Long,
    val isDark: Boolean
) {
    val backgroundColor: Color get() = Color(backgroundHex)
    val textColor: Color get() = Color(textHex)
    val accentColor: Color get() = Color(accentHex)
    val secondaryTextColor: Color get() = Color(secondaryTextHex)
}

object ReaderThemes {
    val presets = listOf(
        ReaderThemePreset("cream", "Paperback", 0xFFFBF7EE, 0xFF231F1A, 0xFFB8762C, 0xFF6E655B, false),
        ReaderThemePreset("daylight", "Daylight", 0xFFFFFFFF, 0xFF1A1C1E, 0xFF2B59C3, 0xFF5F6368, false),
        ReaderThemePreset("sepia", "Warm Sepia", 0xFFF2E6D0, 0xFF3E2D1E, 0xFF9E5A21, 0xFF735B45, false),
        ReaderThemePreset("sage", "E-Ink Sage", 0xFFE6EDE4, 0xFF1F2B21, 0xFF3A6B4C, 0xFF546657, false),
        ReaderThemePreset("nordic", "Nordic Dusk", 0xFF1D222B, 0xFFD9E1EC, 0xFF7AA2F7, 0xFF8A95A5, true),
        ReaderThemePreset("midnight", "Midnight", 0xFF111520, 0xFFE3E7F0, 0xFFE8B86D, 0xFF8F99AD, true),
        ReaderThemePreset("amber", "Amber Eye", 0xFF1A1410, 0xFFE6C8A0, 0xFFD98A3C, 0xFF9C8367, true),
        ReaderThemePreset("oled", "OLED Black", 0xFF000000, 0xFFD4D4D4, 0xFFE8B86D, 0xFF787878, true)
    )

    fun byId(id: String): ReaderThemePreset = presets.firstOrNull { it.id == id } ?: presets.first()
}

data class ReaderSettings(
    val themeId: String = "cream",
    val customBgHex: Long = 0xFFFBF7EE,
    val customTextHex: Long = 0xFF231F1A,
    val useCustomColors: Boolean = false,
    val fontFamily: ReaderFontFamily = ReaderFontFamily.LITERATA,
    val fontSizeSp: Float = 18f,
    val lineHeightMultiplier: Float = 1.55f,
    val paragraphSpacingDp: Float = 12f,
    val letterSpacingEm: Float = 0.01f,
    val horizontalMarginDp: Float = 22f,
    val verticalMarginDp: Float = 18f,
    val textAlign: TextAlignOption = TextAlignOption.LEFT,
    val firstLineIndent: Boolean = false,
    val bionicReading: Boolean = false,
    val readingMode: ReadingMode = ReadingMode.PAGINATED,
    val pageTurnAnimation: PageTurnAnimation = PageTurnAnimation.BOOK_FLIP,
    val pdfColorMode: PdfColorMode = PdfColorMode.ORIGINAL,
    val pdfAutoCropMargins: Boolean = false,
    val comicRtl: Boolean = false,
    val blueLightFilterIntensity: Float = 0f,
    val softwareDimming: Float = 0f,
    val keepScreenOn: Boolean = true,
    val showStatusBar: Boolean = true,
    val volumeKeysTurnPages: Boolean = true,
    val autoScrollSpeed: Float = 40f,
    val dailyGoalMinutes: Int = 30,
    val eyeCareReminderEnabled: Boolean = false,
    val tapLeftAction: TapAction = TapAction.PREV_PAGE,
    val tapCenterAction: TapAction = TapAction.TOGGLE_MENU,
    val tapRightAction: TapAction = TapAction.NEXT_PAGE,
    val tapTopLeftAction: TapAction = TapAction.PREV_PAGE,
    val tapBottomRightAction: TapAction = TapAction.NEXT_PAGE,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f
)

sealed class TextBlock {
    abstract val blockIndex: Int

    data class Heading(val level: Int, val text: String, override val blockIndex: Int) : TextBlock()
    data class Paragraph(
        val text: String,
        override val blockIndex: Int,
        val isQuote: Boolean = false,
        val isCode: Boolean = false,
        val spans: List<InlineSpan> = emptyList()
    ) : TextBlock()
    data class ImageBlock(val imagePath: String, val caption: String = "", override val blockIndex: Int) : TextBlock()
    data class Divider(override val blockIndex: Int) : TextBlock()
}

enum class InlineSpanType { BOLD, ITALIC, UNDERLINE, CODE }

data class InlineSpan(
    val start: Int,
    val end: Int,
    val type: InlineSpanType
)

data class BookChapter(
    val index: Int,
    val title: String,
    val blocks: List<TextBlock>,
    val plainText: String,
    val wordCount: Int
)

data class TocItem(
    val title: String,
    val chapterIndex: Int,
    val depth: Int = 0
)

data class ParsedBook(
    val title: String,
    val author: String,
    val description: String,
    val chapters: List<BookChapter>,
    val toc: List<TocItem>,
    val totalWords: Int,
    val imagePages: List<String> = emptyList() // For CBZ comics
)

data class SearchMatch(
    val chapterIndex: Int,
    val chapterTitle: String,
    val blockIndex: Int,
    val snippet: String,
    val matchStartInSnippet: Int,
    val matchLength: Int
)

data class InkPoint(val xNorm: Float, val yNorm: Float)
