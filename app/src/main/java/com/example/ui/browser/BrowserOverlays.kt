package com.example.ui.browser

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.browser.engine.BrowserTab
import com.example.browser.engine.TabManagerState
import com.example.data.BookmarkEntity
import com.example.data.BrowserSettings
import com.example.data.DownloadEntity
import com.example.data.HistoryEntity
import com.example.data.SearchEngine
import com.example.data.SitePermissionEntity
import com.example.ui.theme.CharcoalSurface
import com.example.ui.theme.DevCoral
import com.example.ui.theme.DevEmerald
import com.example.ui.theme.GraphiteElevated
import com.example.ui.theme.GraphitePanel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.PrismPurple
import com.example.ui.theme.PrismPurpleBright
import com.example.ui.theme.PrismPurpleContainer
import com.example.ui.theme.PrivateVioletBorder
import com.example.ui.theme.PrivateVioletSurface
import com.example.ui.theme.SubtleDivider
import com.example.viewmodel.ActiveOverlayScreen
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserOverflowMenuSheet(
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isInspectorOpen: Boolean,
    onDismiss: () -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSharePage: () -> Unit,
    onFindInPage: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onToggleInspector: () -> Unit,
    onOpenOverlay: (ActiveOverlayScreen) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quick Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MenuQuickChip(
                    icon = if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    label = if (isBookmarked) "Saved" else "Bookmark",
                    active = isBookmarked,
                    onClick = { onToggleBookmark(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
                MenuQuickChip(
                    icon = Icons.Default.Share,
                    label = "Share",
                    active = false,
                    onClick = { onSharePage(); onDismiss() },
                    modifier = Modifier.weight(1f)
                )
                MenuQuickChip(
                    icon = Icons.Default.Search,
                    label = "Find",
                    active = false,
                    onClick = onFindInPage,
                    modifier = Modifier.weight(1f)
                )
                MenuQuickChip(
                    icon = Icons.Default.Code,
                    label = "Inspect",
                    active = isInspectorOpen,
                    onClick = onToggleInspector,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = SubtleDivider)

            MenuActionRow(Icons.Default.Add, "New Tab", onClick = onNewTab)
            MenuActionRow(Icons.Default.VisibilityOff, "New Private Tab", onClick = onNewPrivateTab)
            MenuActionRow(
                icon = Icons.Default.DesktopWindows,
                label = "Desktop Site",
                trailingChecked = activeTab.isDesktopMode,
                onClick = onToggleDesktopMode
            )
            MenuActionRow(
                icon = Icons.Default.Fullscreen,
                label = "Full-Screen Browsing",
                onClick = onToggleFullscreen
            )

            HorizontalDivider(color = SubtleDivider)

            MenuActionRow(Icons.Default.Bookmark, "Bookmarks", onClick = { onOpenOverlay(ActiveOverlayScreen.BOOKMARKS) })
            MenuActionRow(Icons.Default.History, "History", onClick = { onOpenOverlay(ActiveOverlayScreen.HISTORY) })
            MenuActionRow(Icons.Default.Download, "Downloads", onClick = { onOpenOverlay(ActiveOverlayScreen.DOWNLOADS) })
            MenuActionRow(Icons.Default.Security, "Website Permissions", onClick = { onOpenOverlay(ActiveOverlayScreen.SITE_PERMISSIONS) })
            MenuActionRow(Icons.Default.Settings, "Settings & Privacy", onClick = { onOpenOverlay(ActiveOverlayScreen.SETTINGS) })
            MenuActionRow(Icons.Default.Info, "Inspector Capabilities & Guide", onClick = { onOpenOverlay(ActiveOverlayScreen.INSPECTOR_GUIDE) })

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MenuQuickChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) PrismPurpleContainer else GraphitePanel)
            .border(1.dp, if (active) PrismPurple else HairlineBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) PrismPurpleBright else InkPrimary,
            modifier = Modifier.size(19.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) PrismPurpleBright else InkSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun MenuActionRow(
    icon: ImageVector,
    label: String,
    trailingChecked: Boolean? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = InkSecondary, modifier = Modifier.size(20.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = InkPrimary,
            modifier = Modifier.weight(1f)
        )
        if (trailingChecked != null) {
            Text(
                text = if (trailingChecked) "ON" else "OFF",
                fontFamily = JetBrainsMonoFamily,
                fontSize = 11.sp,
                color = if (trailingChecked) PrismPurpleBright else InkMuted
            )
        }
    }
}

@Composable
fun TabSwitcherOverlay(
    tabState: TabManagerState,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onCloseAllPrivate: () -> Unit,
    onCloseOverlay: () -> Unit
) {
    OverlayScaffold(
        title = "Tabs (${tabState.tabs.size})",
        onBack = onCloseOverlay,
        trailingAction = {
            if (tabState.privateTabsCount > 0) {
                TextButton(onClick = onCloseAllPrivate) {
                    Text("Wipe Private", color = PrismPurpleBright)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onNewTab,
                    colors = ButtonDefaults.buttonColors(containerColor = PrismPurple),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_tab_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = ObsidianBase, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Tab", color = ObsidianBase)
                }
                OutlinedButton(
                    onClick = onNewPrivateTab,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("new_private_tab_button")
                ) {
                    Icon(Icons.Default.VisibilityOff, contentDescription = null, tint = PrismPurpleBright, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Private Tab", color = PrismPurpleBright)
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(tabState.tabs, key = { it.id }) { tab ->
                    val isActive = tab.id == tabState.activeTabId
                    val cardBg = if (tab.isPrivate) PrivateVioletSurface else GraphitePanel
                    val borderColor = when {
                        isActive -> PrismPurple
                        tab.isPrivate -> PrivateVioletBorder
                        else -> HairlineBorder
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(cardBg)
                            .border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
                            .clickable { onSelectTab(tab.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (tab.isPrivate) {
                            Icon(Icons.Default.VisibilityOff, contentDescription = "Private", tint = PrismPurpleBright, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Default.Code, contentDescription = null, tint = if (isActive) PrismPurple else InkMuted, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (tab.isHomePage) "Start Page" else tab.url,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 10.5.sp,
                                color = InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { onCloseTab(tab.id) }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.action_close_tab), tint = InkSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BookmarksOverlay(
    bookmarks: List<BookmarkEntity>,
    onOpenUrl: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit
) {
    OverlayScaffold(title = stringResource(R.string.title_bookmarks), onBack = onClose) { padding ->
        if (bookmarks.isEmpty()) {
            EmptyOverlayState("No bookmarks saved yet", "Tap Bookmark in the menu on any website to save it locally.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(bookmarks, key = { it.id }) { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .clickable { onOpenUrl(bm.url) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.title, style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(bm.url, fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onDelete(bm.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete bookmark", tint = InkSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryOverlay(
    history: List<HistoryEntity>,
    onOpenUrl: (String) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    OverlayScaffold(
        title = stringResource(R.string.title_history),
        onBack = onClose,
        trailingAction = {
            if (history.isNotEmpty()) {
                TextButton(onClick = onClearAll) { Text("Clear All", color = DevCoral) }
            }
        }
    ) { padding ->
        if (history.isEmpty()) {
            EmptyOverlayState("Browsing history is empty", "Visited pages from regular tabs appear here.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(history, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .clickable { onOpenUrl(item.url) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.url, fontFamily = JetBrainsMonoFamily, fontSize = 10.5.sp, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(item.visitedAt)),
                                style = MaterialTheme.typography.bodySmall,
                                color = InkMuted
                            )
                        }
                        IconButton(onClick = { onDeleteItem(item.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete entry", tint = InkSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DownloadsOverlay(
    downloads: List<DownloadEntity>,
    onDelete: (Long) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    OverlayScaffold(
        title = stringResource(R.string.title_downloads),
        onBack = onClose,
        trailingAction = {
            if (downloads.isNotEmpty()) {
                TextButton(onClick = onClearAll) { Text("Clear", color = DevCoral) }
            }
        }
    ) { padding ->
        if (downloads.isEmpty()) {
            EmptyOverlayState("No downloads yet", "Files downloaded via Android DownloadManager will be tracked here.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(downloads, key = { it.id }) { dl ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dl.fileName, style = MaterialTheme.typography.titleSmall, color = InkPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${dl.status} • ${dl.mimeType}", style = MaterialTheme.typography.bodySmall, color = DevEmerald)
                            Text(dl.url, fontFamily = JetBrainsMonoFamily, fontSize = 10.sp, color = InkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onDelete(dl.id) }) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove download", tint = InkSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SitePermissionsOverlay(
    permissions: List<SitePermissionEntity>,
    onRevoke: (String, String) -> Unit,
    onClearAll: () -> Unit,
    onClose: () -> Unit
) {
    OverlayScaffold(
        title = stringResource(R.string.title_site_permissions),
        onBack = onClose,
        trailingAction = {
            if (permissions.isNotEmpty()) {
                TextButton(onClick = onClearAll) { Text("Reset All", color = DevCoral) }
            }
        }
    ) { padding ->
        if (permissions.isEmpty()) {
            EmptyOverlayState("No site permissions saved", "Camera, microphone, and location decisions per origin appear here.")
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(permissions, key = { "${it.origin}_${it.permissionType}" }) { perm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(GraphitePanel)
                            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(perm.origin, fontFamily = JetBrainsMonoFamily, fontSize = 11.5.sp, color = InkPrimary)
                            Text(
                                "${perm.permissionType}: ${if (perm.granted) "Allowed" else "Blocked"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (perm.granted) DevEmerald else DevCoral
                            )
                        }
                        TextButton(onClick = { onRevoke(perm.origin, perm.permissionType) }) {
                            Text("Revoke")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsOverlay(
    settings: BrowserSettings,
    isCheckingForUpdates: Boolean,
    lastUpdateStatusMessage: String?,
    onSelectSearchEngine: (SearchEngine) -> Unit,
    onToggleJavascript: (Boolean) -> Unit,
    onToggleDefaultDesktop: (Boolean) -> Unit,
    onToggleBlockThirdPartyCookies: (Boolean) -> Unit,
    onToggleClearPrivateOnClose: (Boolean) -> Unit,
    onToggleAutoCheckUpdates: (Boolean) -> Unit,
    onUpdateGithubRepo: (String) -> Unit,
    onCheckForUpdates: (String) -> Unit,
    onClearBrowsingData: (Boolean, Boolean, Boolean, Boolean) -> Unit,
    onClose: () -> Unit
) {
    var clearHist by remember { mutableStateOf(true) }
    var clearCookies by remember { mutableStateOf(true) }
    var clearCache by remember { mutableStateOf(true) }
    var clearWebStorage by remember { mutableStateOf(true) }
    var repoDraft by remember(settings.githubRepo) { mutableStateOf(settings.githubRepo) }

    LaunchedEffect(settings.githubRepo) {
        if (repoDraft.isBlank() && settings.githubRepo.isNotBlank()) {
            repoDraft = settings.githubRepo
        }
    }

    OverlayScaffold(title = stringResource(R.string.title_settings), onBack = onClose) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("SEARCH ENGINE", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            ) {
                SearchEngine.entries.forEachIndexed { idx, engine ->
                    if (idx > 0) HorizontalDivider(color = SubtleDivider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSearchEngine(engine) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = settings.searchEngine == engine,
                            onClick = { onSelectSearchEngine(engine) }
                        )
                        Column {
                            Text(engine.displayName, style = MaterialTheme.typography.bodyLarge, color = InkPrimary)
                            Text(engine.homeUrl.removePrefix("https://"), style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                    }
                }
            }

            Text("ENGINE & PRIVACY", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                SettingToggleRow("JavaScript Execution", "Required for interactive web apps & DevTools", settings.javascriptEnabled, onToggleJavascript)
                HorizontalDivider(color = SubtleDivider)
                SettingToggleRow("Default Desktop Mode", "Use desktop user-agent for new tabs", settings.defaultDesktopMode, onToggleDefaultDesktop)
                HorizontalDivider(color = SubtleDivider)
                SettingToggleRow("Block Third-Party Cookies", "Restrict cross-site tracking cookies", settings.blockThirdPartyCookies, onToggleBlockThirdPartyCookies)
                HorizontalDivider(color = SubtleDivider)
                SettingToggleRow("Wipe Data on Private Tab Close", "Flush WebView cookies & storage when last private tab closes", settings.clearPrivateDataOnClose, onToggleClearPrivateOnClose)
            }

            Text("APP UPDATES (GITHUB RELEASES)", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Installed version", style = MaterialTheme.typography.bodyMedium, color = InkSecondary)
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        color = PrismPurpleBright
                    )
                }
                HorizontalDivider(color = SubtleDivider)
                SettingToggleRow(
                    title = "Auto-check on launch",
                    subtitle = "Prompt when a newer GitHub Release is published",
                    checked = settings.autoCheckUpdates,
                    onCheckedChange = onToggleAutoCheckUpdates
                )
                OutlinedTextField(
                    value = repoDraft,
                    onValueChange = { repoDraft = it },
                    label = { Text("GitHub Repository (owner/repo)") },
                    placeholder = { Text("e.g. username/prism-browser") },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrismPurple,
                        unfocusedBorderColor = HairlineBorder,
                        focusedTextColor = InkPrimary,
                        unfocusedTextColor = InkPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("github_repo_input")
                )
                Text(
                    text = "GitHub Actions releases automatically embed your repository here. For local builds, enter owner/repo and tap Check Now.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onUpdateGithubRepo(repoDraft) },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save Repo", color = InkPrimary)
                    }
                    Button(
                        onClick = { onCheckForUpdates(repoDraft) },
                        enabled = !isCheckingForUpdates,
                        colors = ButtonDefaults.buttonColors(containerColor = PrismPurple),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("check_updates_button")
                    ) {
                        if (isCheckingForUpdates) {
                            CircularProgressIndicator(
                                color = ObsidianBase,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Text("Check Now", color = ObsidianBase, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (!lastUpdateStatusMessage.isNullOrBlank()) {
                    Text(
                        text = lastUpdateStatusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            }

            Text("CLEAR BROWSING DATA", style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(GraphitePanel)
                    .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ClearCheckboxRow("Browsing History", clearHist) { clearHist = it }
                ClearCheckboxRow("Cookies", clearCookies) { clearCookies = it }
                ClearCheckboxRow("WebView Cache", clearCache) { clearCache = it }
                ClearCheckboxRow("Local / Session Storage", clearWebStorage) { clearWebStorage = it }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { onClearBrowsingData(clearHist, clearCookies, clearCache, clearWebStorage) },
                    colors = ButtonDefaults.buttonColors(containerColor = DevCoral),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear Selected Data", color = ObsidianBase, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = InkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ClearCheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = InkPrimary)
    }
}

@Composable
fun InspectorGuideOverlay(onClose: () -> Unit) {
    OverlayScaffold(title = "Engine Capabilities & Limitations", onBack = onClose) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CapabilitySection(
                title = "Supported Real-Time Inspection",
                items = listOf(
                    "Live DOM tree expansion, search, element picker tap-to-inspect, highlight overlay, attribute & text editing, HTML & CSS selector copy.",
                    "Live CSS box model, computed & inherited styles, matched stylesheet rules, inline style editing, and per-property or full revert.",
                    "In-page JavaScript console REPL with console.log/info/warn/error/debug, uncaught exceptions, and unhandled promise rejections.",
                    "Fetch & XMLHttpRequest full instrumentation (method, status, duration, headers, text/JSON preview) plus Resource Timing API entries.",
                    "Navigation Timing, DOMContentLoaded, TTFB, LCP, CLS, JS heap (when exposed by Chromium), and Resource Timings.",
                    "Responsive viewport preview with presets, custom dimensions, portrait/landscape, and zoom controls.",
                    "USB Chrome DevTools Protocol (chrome://inspect) enabled via WebView.setWebContentsDebuggingEnabled(true)."
                )
            )
            CapabilitySection(
                title = "Transparent Android WebView Limitations",
                items = listOf(
                    "Passively intercepted subresources (images, scripts, CSS via WebViewClient.shouldInterceptRequest) do not expose HTTP response status, response headers, or body bytes unless requested via Fetch/XHR.",
                    "Cross-origin stylesheets without CORS headers (Access-Control-Allow-Origin) block reading cssRules in JavaScript; Styles panel reports the exact count of restricted sheets.",
                    "Cross-origin subresources without Timing-Allow-Origin omit transferSize in Resource Timing API and are shown as Unavailable.",
                    "All DOM & CSS inspector edits run inside the live page memory of the active tab and never modify the remote website server."
                )
            )
        }
    }
}

@Composable
private fun CapabilitySection(title: String, items: List<String>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(GraphitePanel)
            .border(1.dp, HairlineBorder, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = PrismPurpleBright)
        items.forEach { line ->
            Text("• $line", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        }
    }
}

@Composable
private fun OverlayScaffold(
    title: String,
    onBack: () -> Unit,
    trailingAction: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit
) {
    Surface(
        color = ObsidianBase,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CharcoalSurface)
                    .statusBarsPadding()
                    .height(54.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = InkPrimary)
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    modifier = Modifier.weight(1f)
                )
                trailingAction()
            }
            HorizontalDivider(color = SubtleDivider)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                content(PaddingValues(0.dp))
            }
        }
    }
}

@Composable
private fun EmptyOverlayState(title: String, subtitle: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = InkPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
        }
    }
}
