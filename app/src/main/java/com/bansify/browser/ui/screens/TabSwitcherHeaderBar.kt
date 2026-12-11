package com.bansify.browser.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ChromeTabCountBadge
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import androidx.compose.foundation.shape.CircleShape
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoSurfaceContainerHigh
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

@Composable
internal fun TabSwitcherTopBar(
    isDark: Boolean,
    showingIncognito: Boolean,
    normalTabCount: Int,
    incognitoTabCount: Int,
    hasDisplayedTabs: Boolean,
    mutedColor: Color,
    menuExpanded: Boolean,
    onSelectNormalSegment: () -> Unit,
    onSelectIncognitoSegment: () -> Unit,
    onCreateNewTab: (Boolean) -> Unit,
    onOpenNewGroupDialog: () -> Unit,
    onSetMenuExpanded: (Boolean) -> Unit,
    onCloseAllTabs: (Boolean) -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        TabSwitcherScallopButton(
            icon = Icons.Default.Add,
            contentDescription = stringResource(R.string.new_tab),
            pastel = BansifyPastelPalette.Mint,
            isDark = isDark || showingIncognito,
            testTag = "tab_switcher_add_button",
            onClick = {
                BansifyFeedback.click()
                onCreateNewTab(showingIncognito)
            }
        )

        Spacer(modifier = Modifier.weight(1f))

        val isSimple = LocalIsSimpleTheme.current
        val pillContainer = when {
            showingIncognito -> IncognitoSurfaceContainerHigh
            isSimple -> MaterialTheme.colorScheme.surfaceContainer
            isDark -> BansifyTokens.DarkContainer
            else -> BansifyTokens.LightContainer
        }
        val pillBorder = when {
            isSimple -> MaterialTheme.colorScheme.outlineVariant
            isDark || showingIncognito -> BansifyPastelPalette.Purple.container.copy(alpha = 0.22f)
            else -> BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.12f)
        }

        Box(
            modifier = Modifier
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(pillContainer)
                .border(1.dp, pillBorder, RoundedCornerShape(22.dp))
                .then(
                    if (isSimple) {
                        Modifier
                    } else {
                        Modifier.drawBehind {
                            drawPath(
                                path = buildWaveRibbonPath(
                                    width = size.width,
                                    height = size.height,
                                    startXRatio = 0.35f,
                                    crestRatio = 0.32f
                                ),
                                color = BansifyPastelPalette.Purple.container.copy(
                                    alpha = if (isDark || showingIncognito) 0.12f else 0.45f
                                )
                            )
                        }
                    }
                )
                .padding(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val normalSelectedBg = if (!showingIncognito) {
                    when {
                        isSimple -> MaterialTheme.colorScheme.surfaceContainerHighest
                        isDark -> BansifyPastelPalette.Cyan.container.copy(alpha = 0.24f)
                        else -> BansifyPastelPalette.Cyan.container
                    }
                } else {
                    Color.Transparent
                }
                val normalSelectedFg = if (!showingIncognito) {
                    when {
                        isSimple -> MaterialTheme.colorScheme.onSurface
                        isDark -> BansifyPastelPalette.Cyan.container
                        else -> BansifyPastelPalette.Cyan.onContainer
                    }
                } else {
                    mutedColor
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(normalSelectedBg)
                        .clickable {
                            BansifyFeedback.selection()
                            onSelectNormalSegment()
                        }
                        .testTag("tab_switcher_normal_segment")
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ChromeTabCountBadge(
                        count = normalTabCount,
                        color = normalSelectedFg
                    )
                    Text(
                        text = stringResource(R.string.tabs),
                        fontSize = 13.sp,
                        fontWeight = if (!showingIncognito) FontWeight.SemiBold else FontWeight.Medium,
                        color = normalSelectedFg
                    )
                }

                val incogSelectedBg = if (showingIncognito) {
                    BansifyPastelPalette.Purple.container.copy(alpha = 0.24f)
                } else {
                    Color.Transparent
                }
                val incogSelectedFg = if (showingIncognito) {
                    BansifyPastelPalette.Purple.container
                } else {
                    mutedColor
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(incogSelectedBg)
                        .clickable {
                            BansifyFeedback.selection()
                            onSelectIncognitoSegment()
                        }
                        .testTag("tab_switcher_incognito_segment")
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IncognitoIcon(
                        size = 19.dp,
                        tint = incogSelectedFg
                    )
                    if (incognitoTabCount > 0) {
                        Text(
                            text = incognitoTabCount.toString(),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = incogSelectedFg
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        if (hasDisplayedTabs) {
            TabSwitcherScallopButton(
                icon = Icons.Outlined.CreateNewFolder,
                contentDescription = stringResource(R.string.tab_group_new_title),
                pastel = BansifyPastelPalette.Blue,
                isDark = isDark || showingIncognito,
                testTag = "tab_switcher_new_group_button",
                onClick = {
                    BansifyFeedback.click()
                    onOpenNewGroupDialog()
                }
            )
        }

        Box {
            TabSwitcherScallopButton(
                icon = Icons.Default.MoreVert,
                contentDescription = stringResource(R.string.cd_more_options),
                pastel = BansifyPastelPalette.Peach,
                isDark = isDark || showingIncognito,
                testTag = "tab_switcher_menu_button",
                onClick = {
                    BansifyFeedback.click()
                    onSetMenuExpanded(true)
                }
            )
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onSetMenuExpanded(false) },
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.new_tab)) },
                    onClick = {
                        onSetMenuExpanded(false)
                        onCreateNewTab(false)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.new_incognito_tab)) },
                    onClick = {
                        onSetMenuExpanded(false)
                        onCreateNewTab(true)
                    }
                )
                if (hasDisplayedTabs) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tab_group_new_title)) },
                        onClick = {
                            onSetMenuExpanded(false)
                            onOpenNewGroupDialog()
                        }
                    )
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            if (showingIncognito) {
                                stringResource(R.string.tab_switcher_close_all_incognito)
                            } else {
                                stringResource(R.string.tab_switcher_close_all_tabs)
                            }
                        )
                    },
                    onClick = {
                        onSetMenuExpanded(false)
                        onCloseAllTabs(showingIncognito)
                    }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.settings)) },
                    onClick = {
                        onSetMenuExpanded(false)
                        onOpenSettings()
                    }
                )
            }
        }
    }
}

@Composable
internal fun TabSwitcherEmptyState(
    isDark: Boolean,
    showingIncognito: Boolean,
    textColor: Color,
    mutedColor: Color,
    onCreateNewTab: (Boolean) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val isSimpleEmpty = LocalIsSimpleTheme.current
            Box(
                modifier = Modifier
                    .size(74.dp)
                    .then(
                        if (isSimpleEmpty) {
                            Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (!isSimpleEmpty) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = buildScallop12Path(size)
                        drawPath(
                            path = path,
                            color = if (showingIncognito || isDark) {
                                BansifyPastelPalette.Purple.container.copy(alpha = 0.20f)
                            } else {
                                BansifyPastelPalette.Purple.container
                            }
                        )
                    }
                }
                if (showingIncognito) {
                    IncognitoIcon(size = 36.dp, tint = textColor)
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = null,
                        tint = if (isSimpleEmpty) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyPastelPalette.Purple.container else BansifyPastelPalette.Purple.onContainer,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (showingIncognito) {
                    stringResource(R.string.tab_switcher_empty_incognito_title)
                } else {
                    stringResource(R.string.tab_switcher_empty_normal_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = textColor
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (showingIncognito) {
                    stringResource(R.string.tab_switcher_empty_incognito_subtitle)
                } else {
                    stringResource(R.string.tab_switcher_empty_normal_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = mutedColor,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            Button(onClick = { onCreateNewTab(showingIncognito) }) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    if (showingIncognito) {
                        stringResource(R.string.new_incognito_tab)
                    } else {
                        stringResource(R.string.new_tab)
                    }
                )
            }
        }
    }
}

@Composable
internal fun TabSwitcherScallopButton(
    icon: ImageVector,
    contentDescription: String,
    pastel: BansifyPastelPair,
    isDark: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val isSimple = LocalIsSimpleTheme.current
    val fill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.85f)
    val stroke = if (isDark) pastel.container.copy(alpha = 0.28f) else pastel.onContainer.copy(alpha = 0.14f)
    val tint = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) pastel.container else pastel.onContainer

    Box(
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (!isSimple) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = buildScallop12Path(size)
                drawPath(path = path, color = fill)
                drawPath(path = path, color = stroke, style = Stroke(width = 1.2.dp.toPx()))
            }
        }
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
    }
}
