package com.bansify.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * The three-dot panel.
 *
 * Chrome's shape, Bansify's surfaces: one sheet that slides up from the bottom,
 * the five circular actions you actually reach for on top, then quiet rows
 * grouped by intent — open, find, share, and the destructive tail at the end.
 */
@Composable
fun ChromeMenuPanel(
    expanded: Boolean,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomPlacement: Boolean = false,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onReloadOrStop: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onAddTabToNewGroup: () -> Unit,
    onHistory: () -> Unit,
    onDeleteBrowsingData: () -> Unit,
    onSiteControls: () -> Unit,
    onDownloads: () -> Unit,
    onBookmarks: () -> Unit,
    onRecentTabs: () -> Unit,
    onShare: () -> Unit,
    onFindInPage: () -> Unit,
    onPrint: () -> Unit = {},
    onAllowAdsOnThisSite: () -> Unit = {},
    showAllowAds: Boolean = false,
    onTranslate: () -> Unit,
    onReadingMode: () -> Unit,
    onAddToHomeScreen: () -> Unit,
    onToggleDesktopSite: () -> Unit,
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit,
) {
    BackHandler(enabled = expanded) { onDismiss() }

    val dark = LocalIsDarkBrowserTheme.current
    val sheetColor = if (dark) Color(0xFF1F2124) else MaterialTheme.colorScheme.surfaceContainerLow
    val circleBg = if (dark) Color(0xFF2B2E33) else MaterialTheme.colorScheme.surfaceContainerHigh
    val isWebPage = !activeTab.isNewTab
    val scroll = rememberScrollState()

    LaunchedEffect(expanded) { if (expanded) scroll.scrollTo(0) }

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(100)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.32f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            AnimatedVisibility(
                visible = expanded,
                enter = slideInVertically(tween(220)) { it / 2 },
                exit = slideOutVertically(tween(180)) { it / 2 },
            ) {
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = sheetColor,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .verticalScroll(scroll)
                            .padding(bottom = 12.dp),
                    ) {
                        // Drag handle
                        Box(
                            modifier = Modifier
                                .padding(top = 10.dp, bottom = 6.dp)
                                .align(Alignment.CenterHorizontally)
                                .width(34.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )

                        // Page context
                        Column(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = activeTab.title.ifBlank { "New tab" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = activeTab.url.removePrefix("https://").removePrefix("http://"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // Circular actions
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            CircleAction(
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                label = "Back",
                                bg = circleBg,
                                enabled = activeTab.canGoBack || isWebPage,
                                onClick = { onDismiss(); onBack() },
                            )
                            CircleAction(
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                label = "Forward",
                                bg = circleBg,
                                enabled = activeTab.canGoForward,
                                onClick = { onDismiss(); onForward() },
                            )
                            CircleAction(
                                icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                                label = "Bookmark",
                                bg = circleBg,
                                enabled = isWebPage,
                                onClick = { onToggleBookmark() },
                            )
                            CircleAction(
                                icon = Icons.Filled.Download,
                                label = "Download",
                                bg = circleBg,
                                enabled = isWebPage,
                                onClick = { onDismiss(); onDownloadPage() },
                            )
                            CircleAction(
                                icon = if (activeTab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                label = if (activeTab.isLoading) "Stop" else "Reload",
                                bg = circleBg,
                                enabled = true,
                                onClick = { onDismiss(); onReloadOrStop() },
                            )
                        }

                        Spacer(Modifier.height(14.dp))

                        MenuRow(Icons.Outlined.Add, "New tab") { onDismiss(); onNewTab() }
                        MenuRow(Icons.Outlined.VisibilityOff, "New Incognito tab") {
                            onDismiss(); onNewIncognitoTab()
                        }
                        MenuRow(Icons.Outlined.Tab, "Add tab to group") {
                            onDismiss(); onAddTabToNewGroup()
                        }

                        MenuDivider()

                        MenuRow(Icons.Outlined.History, "History") { onDismiss(); onHistory() }
                        MenuRow(Icons.Outlined.Download, "Downloads") { onDismiss(); onDownloads() }
                        MenuRow(Icons.Outlined.Bookmarks, "Bookmarks") { onDismiss(); onBookmarks() }
                        MenuRow(Icons.Outlined.ContentCopy, "Recent tabs") { onDismiss(); onRecentTabs() }

                        MenuDivider()

                        MenuRow(Icons.Outlined.MoreHoriz, "Find in page") { onDismiss(); onFindInPage() }
                        MenuRow(Icons.Outlined.Translate, "Translate") { onDismiss(); onTranslate() }
                        MenuRow(Icons.Outlined.MenuBook, "Reading mode") { onDismiss(); onReadingMode() }
                        MenuSwitchRow(
                            icon = Icons.Outlined.DesktopWindows,
                            label = "Desktop site",
                            checked = activeTab.isDesktopSite,
                        ) { onToggleDesktopSite() }
                        MenuRow(Icons.Outlined.Add, "Add to Home screen") {
                            onDismiss(); onAddToHomeScreen()
                        }

                        MenuDivider()

                        MenuRow(Icons.Outlined.Share, "Share") { onDismiss(); onShare() }
                        MenuRow(Icons.Outlined.Print, "Print") { onDismiss(); onPrint() }
                        MenuRow(Icons.Outlined.Tune, "Site settings") { onDismiss(); onSiteControls() }

                        if (showAllowAds) {
                            MenuRow(Icons.Outlined.Info, "Allow ads on this site") {
                                onDismiss(); onAllowAdsOnThisSite()
                            }
                        }

                        MenuDivider()

                        MenuRow(Icons.Outlined.Delete, "Delete browsing data") {
                            onDismiss(); onDeleteBrowsingData()
                        }
                        MenuRow(Icons.Outlined.Settings, "Settings") { onDismiss(); onSettings() }
                        MenuRow(Icons.Outlined.HelpOutline, "Help & feedback") {
                            onDismiss(); onHelpAndFeedback()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CircleAction(
    icon: ImageVector,
    label: String,
    bg: Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val tint = if (enabled) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .background(if (enabled) bg else bg.copy(alpha = 0.5f))
                .clickable(enabled = enabled, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(21.dp))
        }
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MenuSwitchRow(
    icon: ImageVector,
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 22.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
            maxLines = 1,
        )
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun MenuDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 6.dp)
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
    )
}
