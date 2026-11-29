package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "prism_settings")

enum class SearchEngine(
    val id: String,
    val shortLabel: String,
    val displayName: String,
    val queryUrlPrefix: String,
    val homeUrl: String
) {
    DUCKDUCKGO("duckduckgo", "DDG", "DuckDuckGo", "https://duckduckgo.com/?q=", "https://duckduckgo.com"),
    GOOGLE("google", "Google", "Google", "https://www.google.com/search?q=", "https://www.google.com"),
    BRAVE("brave", "Brave", "Brave Search", "https://search.brave.com/search?q=", "https://search.brave.com"),
    BING("bing", "Bing", "Bing", "https://www.bing.com/search?q=", "https://www.bing.com"),
    ECOSIA("ecosia", "Ecosia", "Ecosia", "https://www.ecosia.org/search?q=", "https://www.ecosia.org"),
    STARTPAGE("startpage", "Startpage", "Startpage", "https://www.startpage.com/do/search?q=", "https://www.startpage.com");

    companion object {
        fun fromId(id: String?): SearchEngine =
            entries.firstOrNull { it.id == id } ?: DUCKDUCKGO
    }
}

data class BrowserSettings(
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val javascriptEnabled: Boolean = true,
    val defaultDesktopMode: Boolean = false,
    val blockThirdPartyCookies: Boolean = true,
    val clearPrivateDataOnClose: Boolean = true,
    val lastInspectorTabIndex: Int = 0
)

class SettingsManager(private val context: Context) {
    private object Keys {
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val JS_ENABLED = booleanPreferencesKey("javascript_enabled")
        val DEFAULT_DESKTOP_MODE = booleanPreferencesKey("default_desktop_mode")
        val BLOCK_THIRD_PARTY_COOKIES = booleanPreferencesKey("block_third_party_cookies")
        val CLEAR_PRIVATE_ON_CLOSE = booleanPreferencesKey("clear_private_on_close")
        val LAST_INSPECTOR_TAB = intPreferencesKey("last_inspector_tab")
    }

    val settings: Flow<BrowserSettings> = context.settingsDataStore.data.map { prefs ->
        BrowserSettings(
            searchEngine = SearchEngine.fromId(prefs[Keys.SEARCH_ENGINE]),
            javascriptEnabled = prefs[Keys.JS_ENABLED] ?: true,
            defaultDesktopMode = prefs[Keys.DEFAULT_DESKTOP_MODE] ?: false,
            blockThirdPartyCookies = prefs[Keys.BLOCK_THIRD_PARTY_COOKIES] ?: true,
            clearPrivateDataOnClose = prefs[Keys.CLEAR_PRIVATE_ON_CLOSE] ?: true,
            lastInspectorTabIndex = (prefs[Keys.LAST_INSPECTOR_TAB] ?: 0).coerceIn(0, 5)
        )
    }

    suspend fun setSearchEngine(engine: SearchEngine) {
        context.settingsDataStore.edit { it[Keys.SEARCH_ENGINE] = engine.id }
    }

    suspend fun setJavascriptEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.JS_ENABLED] = enabled }
    }

    suspend fun setDefaultDesktopMode(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_DESKTOP_MODE] = enabled }
    }

    suspend fun setBlockThirdPartyCookies(blocked: Boolean) {
        context.settingsDataStore.edit { it[Keys.BLOCK_THIRD_PARTY_COOKIES] = blocked }
    }

    suspend fun setClearPrivateDataOnClose(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.CLEAR_PRIVATE_ON_CLOSE] = enabled }
    }

    suspend fun setLastInspectorTabIndex(index: Int) {
        context.settingsDataStore.edit { it[Keys.LAST_INSPECTOR_TAB] = index.coerceIn(0, 5) }
    }
}
