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
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val rootEnabled: Boolean = false,
    val leftPaneUri: String = "",
    val rightPaneUri: String = "",
    val leftSortField: SortField = SortField.NAME,
    val leftSortAsc: Boolean = true,
    val rightSortField: SortField = SortField.NAME,
    val rightSortAsc: Boolean = true,
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val editorFontSizeSp: Float = 13f,
    val editorWordWrap: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val DUAL_PANE = booleanPreferencesKey("dual_pane")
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
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val rawBookmarks = prefs[Keys.BOOKMARKS]
        val parsedBookmarks = if (!rawBookmarks.isNullOrBlank()) {
            runCatching { json.decodeFromString<List<BookmarkEntry>>(rawBookmarks) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        AppPreferences(
            isDualPane = prefs[Keys.DUAL_PANE] ?: true,
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.DARK,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            rootEnabled = prefs[Keys.ROOT_ENABLED] ?: false,
            leftPaneUri = prefs[Keys.LEFT_URI] ?: "",
            rightPaneUri = prefs[Keys.RIGHT_URI] ?: "",
            leftSortField = prefs[Keys.LEFT_SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: SortField.NAME,
            leftSortAsc = prefs[Keys.LEFT_SORT_ASC] ?: true,
            rightSortField = prefs[Keys.RIGHT_SORT_FIELD]?.let { runCatching { SortField.valueOf(it) }.getOrNull() } ?: SortField.NAME,
            rightSortAsc = prefs[Keys.RIGHT_SORT_ASC] ?: true,
            bookmarks = parsedBookmarks,
            editorFontSizeSp = prefs[Keys.EDITOR_FONT_SIZE] ?: 13f,
            editorWordWrap = prefs[Keys.EDITOR_WORD_WRAP] ?: false
        )
    }

    suspend fun setDualPane(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DUAL_PANE] = enabled }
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
}
