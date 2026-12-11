package com.bansify.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

@Composable
internal fun TabGroupHeaderCard(
    groupName: String,
    groupColorHex: Long,
    groupTabs: List<BrowserTab>,
    isCollapsed: Boolean,
    cardBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    isDropTargetHighlighted: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onToggleCollapse: () -> Unit,
    onSelectTab: (String) -> Unit,
    onRenameClick: () -> Unit,
    onRecolorClick: () -> Unit,
    onUngroupAllClick: () -> Unit,
    onCloseGroupClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val accentColor = Color(groupColorHex)
    var groupMenuExpanded by remember { mutableStateOf(false) }
    val tintedBg = when {
        isDropTargetHighlighted -> lerp(cardBgColor, accentColor, if (isDark) 0.26f else 0.32f)
        isSimpleTheme -> cardBgColor
        isDark -> lerp(cardBgColor, accentColor, 0.14f)
        else -> lerp(cardBgColor, accentColor, 0.22f)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = tintedBg),
        border = BorderStroke(
            width = if (isDropTargetHighlighted) 2.5.dp else if (isSimpleTheme) 1.dp else 1.5.dp,
            color = when {
                isDropTargetHighlighted -> accentColor
                isSimpleTheme -> MaterialTheme.colorScheme.outlineVariant
                else -> accentColor.copy(alpha = 0.72f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    onBoundsChanged(coords.boundsInRoot())
                }
            }
            .graphicsLayer {
                val s = if (isDropTargetHighlighted) 1.02f else 1f
                scaleX = s
                scaleY = s
            }
            .testTag("tab_group_card_$groupName")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!isSimpleTheme) {
                        Modifier.drawBehind {
                            drawPath(
                                path = buildWaveRibbonPath(
                                    width = size.width,
                                    height = size.height,
                                    startXRatio = 0.48f,
                                    crestRatio = 0.28f
                                ),
                                color = accentColor.copy(alpha = if (isDark) 0.12f else 0.18f)
                            )
                            drawPath(
                                path = buildPolarFlowerPath(
                                    cx = size.width - 56.dp.toPx(),
                                    cy = size.height * 0.5f,
                                    baseRadius = 24.dp.toPx(),
                                    amplitude = 4.dp.toPx(),
                                    petals = 12,
                                    phaseRad = 0.2f
                                ),
                                color = accentColor.copy(alpha = if (isDark) 0.14f else 0.22f)
                            )
                        }
                    } else {
                        Modifier
                    }
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleCollapse)
                    .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .then(
                            if (isSimpleTheme) Modifier.background(accentColor.copy(alpha = 0.16f))
                            else Modifier
                        )
                        .clickable(onClick = onRecolorClick)
                        .testTag("tab_group_color_$groupName"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isSimpleTheme) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawPath(
                                path = buildScallop12Path(size),
                                color = accentColor.copy(alpha = 0.28f)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onRenameClick)
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("tab_group_title_$groupName")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = groupName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.tab_group_action_rename),
                            tint = mutedColor.copy(alpha = 0.75f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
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
                            color = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else accentColor.copy(alpha = 0.22f),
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
                                    size = 18.dp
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
