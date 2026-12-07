package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.PageTurnAnimation
import com.example.data.model.PdfColorMode
import com.example.data.model.ReaderFontFamily
import com.example.data.model.ReaderSettings
import com.example.data.model.ReadingMode
import com.example.data.model.TapAction
import com.example.data.model.TextAlignOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "novaread_settings")

class ReaderPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_ID = stringPreferencesKey("theme_id")
        val CUSTOM_BG = longPreferencesKey("custom_bg")
        val CUSTOM_TEXT = longPreferencesKey("custom_text")
        val USE_CUSTOM_COLORS = booleanPreferencesKey("use_custom_colors")
        val FONT_FAMILY = stringPreferencesKey("font_family")
        val FONT_SIZE_SP = floatPreferencesKey("font_size_sp")
        val LINE_HEIGHT = floatPreferencesKey("line_height")
        val PARAGRAPH_SPACING = floatPreferencesKey("paragraph_spacing")
        val LETTER_SPACING = floatPreferencesKey("letter_spacing")
        val H_MARGIN = floatPreferencesKey("h_margin")
        val V_MARGIN = floatPreferencesKey("v_margin")
        val TEXT_ALIGN = stringPreferencesKey("text_align")
        val FIRST_LINE_INDENT = booleanPreferencesKey("first_line_indent")
        val BIONIC_READING = booleanPreferencesKey("bionic_reading")
        val READING_MODE = stringPreferencesKey("reading_mode")
        val PAGE_ANIM = stringPreferencesKey("page_anim")
        val PDF_COLOR_MODE = stringPreferencesKey("pdf_color_mode")
        val PDF_AUTO_CROP = booleanPreferencesKey("pdf_auto_crop")
        val COMIC_RTL = booleanPreferencesKey("comic_rtl")
        val BLUE_LIGHT = floatPreferencesKey("blue_light")
        val SOFTWARE_DIM = floatPreferencesKey("software_dim")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_STATUS_BAR = booleanPreferencesKey("show_status_bar")
        val VOLUME_KEYS = booleanPreferencesKey("volume_keys")
        val AUTO_SCROLL_SPEED = floatPreferencesKey("auto_scroll_speed")
        val DAILY_GOAL_MIN = intPreferencesKey("daily_goal_min")
        val EYE_CARE_REMINDER = booleanPreferencesKey("eye_care_reminder")
        val TAP_LEFT = stringPreferencesKey("tap_left")
        val TAP_CENTER = stringPreferencesKey("tap_center")
        val TAP_RIGHT = stringPreferencesKey("tap_right")
        val TAP_TOP_LEFT = stringPreferencesKey("tap_top_left")
        val TAP_BOTTOM_RIGHT = stringPreferencesKey("tap_bottom_right")
        val TTS_RATE = floatPreferencesKey("tts_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val LIBRARY_GRID_VIEW = booleanPreferencesKey("library_grid_view")
        val LIBRARY_SHOW_HERO = booleanPreferencesKey("library_show_hero")
    }

    val settingsFlow: Flow<ReaderSettings> = context.dataStore.data.map { prefs ->
        ReaderSettings(
            themeId = prefs[Keys.THEME_ID] ?: "cream",
            customBgHex = prefs[Keys.CUSTOM_BG] ?: 0xFFFBF7EE,
            customTextHex = prefs[Keys.CUSTOM_TEXT] ?: 0xFF231F1A,
            useCustomColors = prefs[Keys.USE_CUSTOM_COLORS] ?: false,
            fontFamily = ReaderFontFamily.entries.firstOrNull { it.id == prefs[Keys.FONT_FAMILY] }
                ?: ReaderFontFamily.LITERATA,
            fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 18f,
            lineHeightMultiplier = prefs[Keys.LINE_HEIGHT] ?: 1.55f,
            paragraphSpacingDp = prefs[Keys.PARAGRAPH_SPACING] ?: 12f,
            letterSpacingEm = prefs[Keys.LETTER_SPACING] ?: 0.01f,
            horizontalMarginDp = prefs[Keys.H_MARGIN] ?: 22f,
            verticalMarginDp = prefs[Keys.V_MARGIN] ?: 18f,
            textAlign = enumValueOrDefault(prefs[Keys.TEXT_ALIGN], TextAlignOption.LEFT),
            firstLineIndent = prefs[Keys.FIRST_LINE_INDENT] ?: false,
            bionicReading = prefs[Keys.BIONIC_READING] ?: false,
            readingMode = enumValueOrDefault(prefs[Keys.READING_MODE], ReadingMode.PAGINATED),
            pageTurnAnimation = enumValueOrDefault(prefs[Keys.PAGE_ANIM], PageTurnAnimation.BOOK_FLIP),
            pdfColorMode = enumValueOrDefault(prefs[Keys.PDF_COLOR_MODE], PdfColorMode.ORIGINAL),
            pdfAutoCropMargins = prefs[Keys.PDF_AUTO_CROP] ?: false,
            comicRtl = prefs[Keys.COMIC_RTL] ?: false,
            blueLightFilterIntensity = prefs[Keys.BLUE_LIGHT] ?: 0f,
            softwareDimming = prefs[Keys.SOFTWARE_DIM] ?: 0f,
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
            showStatusBar = prefs[Keys.SHOW_STATUS_BAR] ?: true,
            volumeKeysTurnPages = prefs[Keys.VOLUME_KEYS] ?: true,
            autoScrollSpeed = prefs[Keys.AUTO_SCROLL_SPEED] ?: 40f,
            dailyGoalMinutes = prefs[Keys.DAILY_GOAL_MIN] ?: 30,
            eyeCareReminderEnabled = prefs[Keys.EYE_CARE_REMINDER] ?: false,
            tapLeftAction = enumValueOrDefault(prefs[Keys.TAP_LEFT], TapAction.PREV_PAGE),
            tapCenterAction = enumValueOrDefault(prefs[Keys.TAP_CENTER], TapAction.TOGGLE_MENU),
            tapRightAction = enumValueOrDefault(prefs[Keys.TAP_RIGHT], TapAction.NEXT_PAGE),
            tapTopLeftAction = enumValueOrDefault(prefs[Keys.TAP_TOP_LEFT], TapAction.PREV_PAGE),
            tapBottomRightAction = enumValueOrDefault(prefs[Keys.TAP_BOTTOM_RIGHT], TapAction.NEXT_PAGE),
            ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
            ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.0f
        )
    }

    val isLibraryGridView: Flow<Boolean> = context.dataStore.data.map { it[Keys.LIBRARY_GRID_VIEW] ?: true }

    suspend fun setLibraryGridView(grid: Boolean) {
        context.dataStore.edit { it[Keys.LIBRARY_GRID_VIEW] = grid }
    }

    suspend fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        context.dataStore.edit { prefs ->
            val current = ReaderSettings(
                themeId = prefs[Keys.THEME_ID] ?: "cream",
                customBgHex = prefs[Keys.CUSTOM_BG] ?: 0xFFFBF7EE,
                customTextHex = prefs[Keys.CUSTOM_TEXT] ?: 0xFF231F1A,
                useCustomColors = prefs[Keys.USE_CUSTOM_COLORS] ?: false,
                fontFamily = ReaderFontFamily.entries.firstOrNull { it.id == prefs[Keys.FONT_FAMILY] }
                    ?: ReaderFontFamily.LITERATA,
                fontSizeSp = prefs[Keys.FONT_SIZE_SP] ?: 18f,
                lineHeightMultiplier = prefs[Keys.LINE_HEIGHT] ?: 1.55f,
                paragraphSpacingDp = prefs[Keys.PARAGRAPH_SPACING] ?: 12f,
                letterSpacingEm = prefs[Keys.LETTER_SPACING] ?: 0.01f,
                horizontalMarginDp = prefs[Keys.H_MARGIN] ?: 22f,
                verticalMarginDp = prefs[Keys.V_MARGIN] ?: 18f,
                textAlign = enumValueOrDefault(prefs[Keys.TEXT_ALIGN], TextAlignOption.LEFT),
                firstLineIndent = prefs[Keys.FIRST_LINE_INDENT] ?: false,
                bionicReading = prefs[Keys.BIONIC_READING] ?: false,
                readingMode = enumValueOrDefault(prefs[Keys.READING_MODE], ReadingMode.PAGINATED),
                pageTurnAnimation = enumValueOrDefault(prefs[Keys.PAGE_ANIM], PageTurnAnimation.BOOK_FLIP),
                pdfColorMode = enumValueOrDefault(prefs[Keys.PDF_COLOR_MODE], PdfColorMode.ORIGINAL),
                pdfAutoCropMargins = prefs[Keys.PDF_AUTO_CROP] ?: false,
                comicRtl = prefs[Keys.COMIC_RTL] ?: false,
                blueLightFilterIntensity = prefs[Keys.BLUE_LIGHT] ?: 0f,
                softwareDimming = prefs[Keys.SOFTWARE_DIM] ?: 0f,
                keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                showStatusBar = prefs[Keys.SHOW_STATUS_BAR] ?: true,
                volumeKeysTurnPages = prefs[Keys.VOLUME_KEYS] ?: true,
                autoScrollSpeed = prefs[Keys.AUTO_SCROLL_SPEED] ?: 40f,
                dailyGoalMinutes = prefs[Keys.DAILY_GOAL_MIN] ?: 30,
                eyeCareReminderEnabled = prefs[Keys.EYE_CARE_REMINDER] ?: false,
                tapLeftAction = enumValueOrDefault(prefs[Keys.TAP_LEFT], TapAction.PREV_PAGE),
                tapCenterAction = enumValueOrDefault(prefs[Keys.TAP_CENTER], TapAction.TOGGLE_MENU),
                tapRightAction = enumValueOrDefault(prefs[Keys.TAP_RIGHT], TapAction.NEXT_PAGE),
                tapTopLeftAction = enumValueOrDefault(prefs[Keys.TAP_TOP_LEFT], TapAction.PREV_PAGE),
                tapBottomRightAction = enumValueOrDefault(prefs[Keys.TAP_BOTTOM_RIGHT], TapAction.NEXT_PAGE),
                ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
                ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.0f
            )
            val updated = transform(current)
            prefs[Keys.THEME_ID] = updated.themeId
            prefs[Keys.CUSTOM_BG] = updated.customBgHex
            prefs[Keys.CUSTOM_TEXT] = updated.customTextHex
            prefs[Keys.USE_CUSTOM_COLORS] = updated.useCustomColors
            prefs[Keys.FONT_FAMILY] = updated.fontFamily.id
            prefs[Keys.FONT_SIZE_SP] = updated.fontSizeSp.coerceIn(12f, 36f)
            prefs[Keys.LINE_HEIGHT] = updated.lineHeightMultiplier.coerceIn(1.1f, 2.2f)
            prefs[Keys.PARAGRAPH_SPACING] = updated.paragraphSpacingDp.coerceIn(2f, 32f)
            prefs[Keys.LETTER_SPACING] = updated.letterSpacingEm.coerceIn(-0.02f, 0.12f)
            prefs[Keys.H_MARGIN] = updated.horizontalMarginDp.coerceIn(8f, 48f)
            prefs[Keys.V_MARGIN] = updated.verticalMarginDp.coerceIn(8f, 48f)
            prefs[Keys.TEXT_ALIGN] = updated.textAlign.name
            prefs[Keys.FIRST_LINE_INDENT] = updated.firstLineIndent
            prefs[Keys.BIONIC_READING] = updated.bionicReading
            prefs[Keys.READING_MODE] = updated.readingMode.name
            prefs[Keys.PAGE_ANIM] = updated.pageTurnAnimation.name
            prefs[Keys.PDF_COLOR_MODE] = updated.pdfColorMode.name
            prefs[Keys.PDF_AUTO_CROP] = updated.pdfAutoCropMargins
            prefs[Keys.COMIC_RTL] = updated.comicRtl
            prefs[Keys.BLUE_LIGHT] = updated.blueLightFilterIntensity.coerceIn(0f, 0.7f)
            prefs[Keys.SOFTWARE_DIM] = updated.softwareDimming.coerceIn(0f, 0.75f)
            prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOn
            prefs[Keys.SHOW_STATUS_BAR] = updated.showStatusBar
            prefs[Keys.VOLUME_KEYS] = updated.volumeKeysTurnPages
            prefs[Keys.AUTO_SCROLL_SPEED] = updated.autoScrollSpeed.coerceIn(15f, 150f)
            prefs[Keys.DAILY_GOAL_MIN] = updated.dailyGoalMinutes.coerceIn(5, 240)
            prefs[Keys.EYE_CARE_REMINDER] = updated.eyeCareReminderEnabled
            prefs[Keys.TAP_LEFT] = updated.tapLeftAction.name
            prefs[Keys.TAP_CENTER] = updated.tapCenterAction.name
            prefs[Keys.TAP_RIGHT] = updated.tapRightAction.name
            prefs[Keys.TAP_TOP_LEFT] = updated.tapTopLeftAction.name
            prefs[Keys.TAP_BOTTOM_RIGHT] = updated.tapBottomRightAction.name
            prefs[Keys.TTS_RATE] = updated.ttsSpeechRate.coerceIn(0.5f, 2.5f)
            prefs[Keys.TTS_PITCH] = updated.ttsPitch.coerceIn(0.6f, 1.5f)
        }
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(raw: String?, default: T): T {
        if (raw == null) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
