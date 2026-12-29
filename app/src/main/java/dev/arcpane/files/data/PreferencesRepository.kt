package dev.arcpane.files.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "arcpane_prefs")

enum class AppLanguage {
    SYSTEM,
    ZH,
    EN
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    OLED("Pure Black OLED")
}

enum class SortField(val label: String) {
    NAME("Name"),
    SIZE("Size"),
    DATE("Date"),
    EXTENSION("Extension")
}

@Serializable
data class BookmarkEntry(
    val title: String,
    val uri: String
)

data class AppPreferences(
    val isDualPane: Boolean = true,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val showHiddenFiles: Boolean = false,
    val rootEnabled: Boolean = false,
    val leftPaneUri: String = "",
    val rightPaneUri: String = "",
    val leftSortField: SortField = SortField.NAME,
    val leftSortAsc: Boolean = true,
    val rightSortField: SortField = SortField.NAME,
    val rightSortAsc: Boolean = true,
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val editorFontSizeSp: Float = 12f,
    val editorWordWrap: Boolean = false,
    val uiFontScale: Float = DEFAULT_UI_FONT_SCALE,
    val uiIconSizeDp: Float = DEFAULT_UI_ICON_SIZE_DP,
    val defaultOpenRules: Map<String, DefaultOpenRule> = emptyMap()
) {
    companion object {
        const val DEFAULT_UI_FONT_SCALE = 0.90f
        const val MIN_UI_FONT_SCALE = 0.75f
        const val MAX_UI_FONT_SCALE = 1.25f

        const val DEFAULT_UI_ICON_SIZE_DP = 24f
        const val MIN_UI_ICON_SIZE_DP = 16f
        const val MAX_UI_ICON_SIZE_DP = 42f
    }
}

class PreferencesRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val DUAL_PANE = booleanPreferencesKey("dual_pane")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val ROOT_ENABLED = booleanPreferencesKey("root_enabled")
        val LEFT_URI = stringPreferencesKey("left_uri")
        val RIGHT_URI = stringPreferencesKey("right_uri")
        val LEFT_SORT_FIELD = stringPreferencesKey("left_sort_field")
        val LEFT_SORT_ASC = booleanPreferencesKey("left_sort_asc")
        val RIGHT_SORT_FIELD = stringPreferencesKey("right_sort_field")
        val RIGHT_SORT_ASC = booleanPreferencesKey("right_sort_asc")
        val BOOKMARKS = stringPreferencesKey("bookmarks_json")
        val EDITOR_FONT_SIZE = floatPreferencesKey("editor_font_size")
        val EDITOR_WORD_WRAP = booleanPreferencesKey("editor_word_wrap")
        val UI_FONT_SCALE = floatPreferencesKey("ui_font_scale")
        val UI_ICON_SIZE_DP = floatPreferencesKey("ui_icon_size_dp")
        val DEFAULT_OPEN_RULES = stringPreferencesKey("default_open_rules_json")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val rawBookmarks = prefs[Keys.BOOKMARKS]
        val parsedBookmarks = if (!rawBookmarks.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<BookmarkEntry>>(rawBookmarks) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val rawDefaultRules = prefs[Keys.DEFAULT_OPEN_RULES]
        val parsedDefaultRules = if (!rawDefaultRules.isNullOrBlank()) {
            runCatching { json.decodeFromString<Map<String, DefaultOpenRule>>(rawDefaultRules) }.getOrDefault(emptyMap())
        } else {
            emptyMap()
        }
        AppPreferences(
            isDualPane = prefs[Keys.DUAL_PANE] ?: true,
            language = prefs[Keys.APP_LANGUAGE]?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() } ?: AppLanguage.SYSTEM,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            rootEnabled = prefs[Keys.ROOT_ENABLED] ?: false,
            leftPaneUri = prefs[Keys.LEFT_URI] ?: "",
            rightPaneUri = prefs[Keys.RIGHT_URI] ?: "",
            leftSortField = prefs[Keys.LEFT_SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: SortField.NAME,
            leftSortAsc = prefs[Keys.LEFT_SORT_ASC] ?: true,
            rightSortField = prefs[Keys.RIGHT_SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: SortField.NAME,
            rightSortAsc = prefs[Keys.RIGHT_SORT_ASC] ?: true,
            bookmarks = parsedBookmarks,
            editorFontSizeSp = prefs[Keys.EDITOR_FONT_SIZE] ?: 12f,
            editorWordWrap = prefs[Keys.EDITOR_WORD_WRAP] ?: false,
            uiFontScale = (prefs[Keys.UI_FONT_SCALE] ?: AppPreferences.DEFAULT_UI_FONT_SCALE)
                .coerceIn(AppPreferences.MIN_UI_FONT_SCALE, AppPreferences.MAX_UI_FONT_SCALE),
            uiIconSizeDp = (prefs[Keys.UI_ICON_SIZE_DP] ?: AppPreferences.DEFAULT_UI_ICON_SIZE_DP)
                .coerceIn(AppPreferences.MIN_UI_ICON_SIZE_DP, AppPreferences.MAX_UI_ICON_SIZE_DP),
            defaultOpenRules = parsedDefaultRules
        )
    }

    suspend fun setDualPane(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DUAL_PANE] = enabled }
    }

    suspend fun setLanguage(language: AppLanguage) {
        context.dataStore.edit { it[Keys.APP_LANGUAGE] = language.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setShowHiddenFiles(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    }

    suspend fun setRootEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ROOT_ENABLED] = enabled }
    }

    suspend fun savePaneState(isLeft: Boolean, uri: String, sortField: SortField, ascending: Boolean) {
        context.dataStore.edit { prefs ->
            if (isLeft) {
                prefs[Keys.LEFT_URI] = uri
                prefs[Keys.LEFT_SORT_FIELD] = sortField.name
                prefs[Keys.LEFT_SORT_ASC] = ascending
            } else {
                prefs[Keys.RIGHT_URI] = uri
                prefs[Keys.RIGHT_SORT_FIELD] = sortField.name
                prefs[Keys.RIGHT_SORT_ASC] = ascending
            }
        }
    }

    suspend fun setBookmarks(bookmarks: List<BookmarkEntry>) {
        context.dataStore.edit { it[Keys.BOOKMARKS] = json.encodeToString(bookmarks) }
    }

    suspend fun setEditorFontSize(sizeSp: Float) {
        context.dataStore.edit { it[Keys.EDITOR_FONT_SIZE] = sizeSp.coerceIn(9f, 26f) }
    }

    suspend fun setEditorWordWrap(wrap: Boolean) {
        context.dataStore.edit { it[Keys.EDITOR_WORD_WRAP] = wrap }
    }

    suspend fun setUiFontScale(scale: Float) {
        context.dataStore.edit {
            it[Keys.UI_FONT_SCALE] = scale.coerceIn(AppPreferences.MIN_UI_FONT_SCALE, AppPreferences.MAX_UI_FONT_SCALE)
        }
    }

    suspend fun setUiIconSizeDp(sizeDp: Float) {
        context.dataStore.edit {
            it[Keys.UI_ICON_SIZE_DP] = sizeDp.coerceIn(AppPreferences.MIN_UI_ICON_SIZE_DP, AppPreferences.MAX_UI_ICON_SIZE_DP)
        }
    }

    suspend fun setDefaultOpenRule(rule: DefaultOpenRule) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.DEFAULT_OPEN_RULES]
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<Map<String, DefaultOpenRule>>(it) }.getOrNull() }
                ?: emptyMap()
            val updated = DefaultOpenRulesLogic.withRule(current, rule)
            prefs[Keys.DEFAULT_OPEN_RULES] = json.encodeToString(updated)
        }
    }

    suspend fun removeDefaultOpenRule(extension: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.DEFAULT_OPEN_RULES]
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString<Map<String, DefaultOpenRule>>(it) }.getOrNull() }
                ?: emptyMap()
            val updated = DefaultOpenRulesLogic.withoutExtension(current, extension)
            prefs[Keys.DEFAULT_OPEN_RULES] = json.encodeToString(updated)
        }
    }

    suspend fun clearAllDefaultOpenRules() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.DEFAULT_OPEN_RULES)
        }
    }
}
