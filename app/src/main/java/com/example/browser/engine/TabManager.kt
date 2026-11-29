package com.example.browser.engine

import com.example.inspector.engine.TabInspectionContext
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = NavigationController.HOME_URL,
    val isPrivate: Boolean = false,
    val isDesktopMode: Boolean = false,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val securityState: PageSecurityState = PageSecurityState.INTERNAL,
    val hasCrashed: Boolean = false,
    val errorBanner: String? = null,
    val inspection: TabInspectionContext = TabInspectionContext(),
    val createdAt: Long = System.currentTimeMillis()
) {
    val isHomePage: Boolean
        get() = url == NavigationController.HOME_URL || url.isBlank()
}

data class TabManagerState(
    val tabs: List<BrowserTab> = emptyList(),
    val activeTabId: String = ""
) {
    val activeTab: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    val regularTabsCount: Int
        get() = tabs.count { !it.isPrivate }

    val privateTabsCount: Int
        get() = tabs.count { it.isPrivate }
}

class TabManager {
    private var state = createInitialState()

    private fun createInitialState(): TabManagerState {
        val initialTab = BrowserTab(
            title = "Start Page",
            url = NavigationController.HOME_URL
        )
        return TabManagerState(tabs = listOf(initialTab), activeTabId = initialTab.id)
    }

    fun currentState(): TabManagerState = state

    fun createTab(
        url: String = NavigationController.HOME_URL,
        isPrivate: Boolean = false,
        defaultDesktopMode: Boolean = false,
        activate: Boolean = true
    ): Pair<BrowserTab, TabManagerState> {
        val tab = BrowserTab(
            title = if (url == NavigationController.HOME_URL) {
                if (isPrivate) "Private Tab" else "Start Page"
            } else {
                NavigationController.extractDisplayHost(url).ifBlank { url }
            },
            url = url,
            isPrivate = isPrivate,
            isDesktopMode = defaultDesktopMode,
            securityState = NavigationController.classifySecurityState(url, false)
        )
        state = state.copy(
            tabs = state.tabs + tab,
            activeTabId = if (activate) tab.id else state.activeTabId
        )
        return tab to state
    }

    fun selectTab(tabId: String): TabManagerState {
        if (state.tabs.any { it.id == tabId }) {
            state = state.copy(activeTabId = tabId)
        }
        return state
    }

    fun closeTab(tabId: String): Pair<Boolean, TabManagerState> {
        val closedTab = state.tabs.firstOrNull { it.id == tabId } ?: return false to state
        val remaining = state.tabs.filterNot { it.id == tabId }
        val wasLastPrivateTab = closedTab.isPrivate && remaining.none { it.isPrivate }

        state = if (remaining.isEmpty()) {
            createInitialState()
        } else {
            val nextActiveId = if (state.activeTabId == tabId) {
                remaining.last().id
            } else {
                state.activeTabId
            }
            state.copy(tabs = remaining, activeTabId = nextActiveId)
        }
        return wasLastPrivateTab to state
    }

    fun closeAllPrivateTabs(): Pair<List<String>, TabManagerState> {
        val closedIds = state.tabs.filter { it.isPrivate }.map { it.id }
        if (closedIds.isEmpty()) return emptyList<String>() to state

        val remaining = state.tabs.filterNot { it.isPrivate }
        state = if (remaining.isEmpty()) {
            createInitialState()
        } else {
            val nextActive = if (remaining.any { it.id == state.activeTabId }) {
                state.activeTabId
            } else {
                remaining.last().id
            }
            state.copy(tabs = remaining, activeTabId = nextActive)
        }
        return closedIds to state
    }

    fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab): TabManagerState {
        var changed = false
        val updated = state.tabs.map { tab ->
            if (tab.id == tabId) {
                changed = true
                transform(tab)
            } else {
                tab
            }
        }
        if (changed) {
            state = state.copy(tabs = updated)
        }
        return state
    }

    fun updateInspection(
        tabId: String,
        transform: (TabInspectionContext) -> TabInspectionContext
    ): TabManagerState = updateTab(tabId) { tab ->
        tab.copy(inspection = transform(tab.inspection))
    }
}
