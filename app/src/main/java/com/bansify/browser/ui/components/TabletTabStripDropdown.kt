package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.theme.LocalAppFontStyle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.resolveFontFamily

@Composable
internal fun TabStripSimpleMenuItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .desktopHoverAndFocus(shape = RoundedCornerShape(10.dp))
            .clickable {
                BansifyFeedback.click()
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun TabStripAllTabsDropdown(
    expanded: Boolean,
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    onDismiss: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseOtherTabs: (String) -> Unit,
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit,
    onNewTabClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val appFont = resolveFontFamily(LocalAppFontStyle.current)
    val themeScheme = MaterialTheme.colorScheme
    val visibleTabs = remember(tabs, activeTab.isIncognito) {
        tabs.filter { it.isIncognito == activeTab.isIncognito }
    }
    val entries = remember(visibleTabs, activeTab.id, activeTab.isIncognito) {
        val items = visibleTabs.mapIndexed { idx, tab ->
            TabStripDropdownItem(
                id = tab.id,
                title = tab.title,
                url = tab.url,
                groupName = tab.groupName,
                groupColor = tab.groupColor,
                isActive = tab.id == activeTab.id,
                isIncognito = tab.isIncognito,
                isNewTab = tab.isNewTab,
                originalIndex = idx
            )
        }
        buildTabStripDropdownEntries(items, activeTab.isIncognito)
    }
    val tabById = remember(visibleTabs) { visibleTabs.associateBy { it.id } }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = if (isDark) themeScheme.surfaceContainerHigh else themeScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        modifier = Modifier
            .width(320.dp)
            .heightIn(max = 440.dp)
            .border(
                1.dp,
                themeScheme.outlineVariant.copy(alpha = if (isDark) 0.7f else 0.85f),
                RoundedCornerShape(20.dp)
            )
            .testTag("tablet_strip_all_tabs_dropdown")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${if (activeTab.isIncognito) "Incognito" else "Open"} tabs (${visibleTabs.size})",
                    fontFamily = appFont,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (visibleTabs.size > 1) {
                        Text(
                            text = "Close others",
                            fontFamily = appFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = themeScheme.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .desktopHoverAndFocus(shape = RoundedCornerShape(8.dp))
                                .clickable {
                                    BansifyFeedback.click()
                                    onCloseOtherTabs(activeTab.id)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("tablet_strip_dropdown_close_others")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(themeScheme.primaryContainer)
                            .desktopHoverAndFocus(shape = CircleShape)
                            .clickable {
                                BansifyFeedback.click()
                                onNewTabClick()
                            }
                            .testTag("tablet_strip_dropdown_new_tab"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.new_tab),
                            tint = themeScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.7.dp, color = themeScheme.outlineVariant.copy(alpha = 0.55f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                entries.forEach { entry ->
                    when (entry) {
                        is TabStripDropdownEntry.GroupHeader -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(entry.groupColor?.let { Color(it) } ?: themeScheme.outline)
                                )
                                Text(
                                    text = "${entry.groupName} (${entry.count})",
                                    fontFamily = appFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = themeScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        is TabStripDropdownEntry.TabRow -> {
                            val tab = tabById[entry.item.id] ?: return@forEach
                            val idx = visibleTabs.indexOfFirst { it.id == tab.id }
                            val isSelected = tab.id == activeTab.id
                            val defaultTitle = if (tab.isIncognito) {
                                stringResource(R.string.new_incognito_tab)
                            } else {
                                stringResource(R.string.new_tab)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) themeScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.72f)
                                        else Color.Transparent
                                    )
                                    .desktopHoverAndFocus(shape = RoundedCornerShape(12.dp))
                                    .clickable {
                                        BansifyFeedback.selection()
                                        onSelectTab(tab.id)
                                    }
                                    .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
                                    .testTag("tablet_strip_dropdown_tab_${tab.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (tab.isIncognito && tab.isNewTab) {
                                    IncognitoIcon(size = 18.dp, tint = themeScheme.onSurface)
                                } else {
                                    SiteAvatar(
                                        title = tab.title,
                                        url = tab.url,
                                        favicon = tab.favicon,
                                        size = 20.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = tab.title.ifBlank { defaultTitle },
                                    fontFamily = appFont,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) themeScheme.onPrimaryContainer else themeScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = themeScheme.primary,
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .size(15.dp)
                                    )
                                }
                                if (idx > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .desktopHoverAndFocus(shape = CircleShape)
                                            .clickable {
                                                onReorderTab(tab.id, visibleTabs[idx - 1].id)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowUpward,
                                            contentDescription = "Move tab up",
                                            tint = themeScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                if (idx in 0 until visibleTabs.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .desktopHoverAndFocus(shape = CircleShape)
                                            .clickable {
                                                onReorderTab(tab.id, visibleTabs[idx + 1].id)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowDownward,
                                            contentDescription = "Move tab down",
                                            tint = themeScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .desktopHoverAndFocus(shape = CircleShape)
                                        .clickable {
                                            BansifyFeedback.click()
                                            onCloseTab(tab.id)
                                        }
                                        .testTag("tablet_strip_dropdown_close_${tab.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.cd_close_tab),
                                        tint = themeScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
