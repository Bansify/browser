package com.bansify.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.theme.IncognitoBackground

@Composable
internal fun TabGroupHeaderCard(
    groupName: String,
    groupColorHex: Long,
    groupTabs: List<BrowserTab>,
    isCollapsed: Boolean,
    cardBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    onToggleCollapse: () -> Unit,
    onSelectTab: (String) -> Unit,
    onRenameClick: () -> Unit,
    onRecolorClick: () -> Unit,
    onUngroupAllClick: () -> Unit,
    onCloseGroupClick: () -> Unit
) {
    val accentColor = Color(groupColorHex)
    var groupMenuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.75f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tab_group_card_$groupName")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleCollapse)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = groupName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.tab_group_tabs_count_fmt, groupTabs.size),
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor
                    )
                }

                IconButton(
                    onClick = onToggleCollapse,
                    modifier = Modifier.testTag("tab_group_collapse_$groupName")
                ) {
                    Icon(
                        imageVector = if (isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                        contentDescription = stringResource(
                            if (isCollapsed) R.string.cd_expand_tab_group else R.string.cd_collapse_tab_group
                        ),
                        tint = textColor
                    )
                }

                Box {
                    IconButton(
                        onClick = { groupMenuExpanded = true },
                        modifier = Modifier.testTag("tab_group_menu_$groupName")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.cd_tab_group_options),
                            tint = mutedColor
                        )
                    }
                    DropdownMenu(
                        expanded = groupMenuExpanded,
                        onDismissRequest = { groupMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                            text = { Text(stringResource(R.string.tab_group_action_rename)) },
                            onClick = {
                                groupMenuExpanded = false
                                onRenameClick()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                            text = { Text(stringResource(R.string.tab_group_action_change_color)) },
                            onClick = {
                                groupMenuExpanded = false
                                onRecolorClick()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Outlined.FolderOff, contentDescription = null) },
                            text = { Text(stringResource(R.string.tab_group_action_ungroup)) },
                            onClick = {
                                groupMenuExpanded = false
                                onUngroupAllClick()
                            }
                        )
                        DropdownMenuItem(
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Close,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            text = {
                                Text(
                                    text = stringResource(R.string.tab_group_action_close_group),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                groupMenuExpanded = false
                                onCloseGroupClick()
                            }
                        )
                    }
                }
            }

            // When collapsed, show compact row of grouped tab chips so user can see or jump to any tab
            if (isCollapsed) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    groupTabs.forEach { tab ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = accentColor.copy(alpha = 0.16f),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onSelectTab(tab.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SiteAvatar(
                                    title = tab.title,
                                    url = tab.url,
                                    favicon = tab.favicon,
                                    size = 16.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.title.ifBlank { stringResource(R.string.new_tab) }.take(22),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = textColor,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TabGridCard(
    tab: BrowserTab,
    isActive: Boolean,
    cardBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    activeBorderColor: Color,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onMoveOrGroupClick: () -> Unit,
    onUngroupClick: (() -> Unit)?
) {
    val defaultTabTitle = if (tab.isIncognito) {
        stringResource(R.string.new_incognito_tab)
    } else {
        stringResource(R.string.new_tab)
    }
    val groupAccent = tab.groupColor?.let { Color(it) }
    val borderStroke = when {
        isActive -> BorderStroke(2.5.dp, activeBorderColor)
        groupAccent != null -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.7f))
        else -> BorderStroke(0.5.dp, mutedColor.copy(alpha = 0.25f))
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBgColor),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isActive) 4.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onSelect)
            .testTag("tab_card_${tab.id}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Card Header Bar (Favicon + Title + Group Button + Close X)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (tab.isIncognito && tab.isNewTab) {
                    IncognitoIcon(size = 16.dp, tint = textColor)
                } else {
                    SiteAvatar(
                        title = tab.title,
                        url = tab.url,
                        favicon = tab.favicon,
                        size = 20.dp
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = tab.title.ifBlank { defaultTabTitle },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onMoveOrGroupClick,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("tab_card_group_btn_${tab.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Workspaces,
                        contentDescription = stringResource(R.string.cd_move_tab_to_group),
                        tint = groupAccent ?: mutedColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("tab_card_close_btn_${tab.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close_tab),
                        tint = mutedColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Tab Group Chip (if tab belongs to a group) with quick Ungroup action
            if (!tab.groupName.isNullOrBlank()) {
                val badgeColor = Color(tab.groupColor ?: 0xFF8AB4F8L)
                Row(
                    modifier = Modifier
                        .padding(horizontal = 10.dp)
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(badgeColor.copy(alpha = 0.22f))
                        .clickable { onUngroupClick?.invoke() }
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = tab.groupName,
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (onUngroupClick != null) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.tab_group_action_remove_from_group),
                            tint = textColor,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }

            // Tab Thumbnail Body
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 4.dp, end = 4.dp, bottom = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (tab.isIncognito) IncognitoBackground
                        else MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                contentAlignment = Alignment.Center
            ) {
                val thumb = remember(tab.thumbnail) { tab.thumbnail?.asImageBitmap() }
                if (thumb != null && !tab.isNewTab) {
                    Image(
                        bitmap = thumb,
                        contentDescription = tab.title.ifBlank { defaultTabTitle },
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (tab.isIncognito) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IncognitoIcon(size = 34.dp, tint = mutedColor)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (tab.isNewTab) {
                                stringResource(R.string.incognito_badge)
                            } else {
                                UrlUtils.extractShortDomain(tab.url)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SiteAvatar(
                            title = tab.title,
                            url = tab.url,
                            favicon = tab.favicon,
                            size = 40.dp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (tab.isNewTab) {
                                stringResource(R.string.brand_short_name)
                            } else {
                                UrlUtils.extractShortDomain(tab.url)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
