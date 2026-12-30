package com.bansify.browser.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Wallpaper
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.TabHygieneHelper
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.desktopHoverAndFocus
import com.bansify.browser.ui.components.desktopRightClick
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalAppFontStyle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.resolveHeroBrandFontFamily
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Single full-width Desktop Home top line:
 * `"Bansify Browser"` brand label followed inline by all user shortcuts and a compact `+` button.
 * Replaces the mobile-style centered wordmark + duplicate search pill hero on Desktop Home.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DesktopHomeShortcutsStrip(
    shortcuts: List<ShortcutEntity>,
    isIncognito: Boolean,
    onOpenUrl: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onReorderShortcuts: (List<ShortcutEntity>) -> Unit = {},
    onWallpaperClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val scrollState = rememberScrollState()
    val scrollScope = rememberCoroutineScope()
    var contextMenuShortcutId by remember { mutableStateOf<Long?>(null) }

    val stripShape = RoundedCornerShape(16.dp)
    val stripFill = when {
        isIncognito -> Color(0xFF282633)
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainer
        isSimple -> Color.White
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val stripBorder = when {
        isIncognito -> Color.White.copy(alpha = 0.12f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.72f else 0.85f)
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.22f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val titleColor = if (isIncognito) Color.White else MaterialTheme.colorScheme.onSurface
    val labelColor = if (isIncognito) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = stripShape,
        color = stripFill,
        shadowElevation = if (isSimple && !isDark && !isIncognito) 1.dp else 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .border(1.dp, stripBorder, stripShape)
            .testTag("desktop_ntp_shortcuts_strip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Bansify Browser",
                fontFamily = resolveHeroBrandFontFamily(LocalAppFontStyle.current),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                letterSpacing = (-0.2).sp,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("desktop_ntp_brand_label")
            )

            if (!isIncognito) {
                Spacer(modifier = Modifier.width(12.dp))
                VerticalDivider(
                    modifier = Modifier.height(22.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                )
                Spacer(modifier = Modifier.width(10.dp))

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState)
                        .pointerInput(scrollState) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.type == PointerEventType.Scroll) {
                                        val change = event.changes.firstOrNull() ?: continue
                                        val delta = if (abs(change.scrollDelta.x) > abs(change.scrollDelta.y)) {
                                            change.scrollDelta.x
                                        } else {
                                            change.scrollDelta.y
                                        }
                                        if (abs(delta) > 0.001f) {
                                            change.consume()
                                            scrollScope.launch { scrollState.scrollBy(delta * 96f) }
                                        }
                                    }
                                }
                            }
                        },
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    shortcuts.forEachIndexed { idx, shortcut ->
                        val rawLabel = shortcut.title.ifBlank { shortcut.url.hostLabel() }
                        val chipShape = RoundedCornerShape(10.dp)
                        Box {
                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(chipShape)
                                    .desktopHoverAndFocus(shape = chipShape)
                                    .desktopRightClick(key = "desktop_strip_rc_${shortcut.id}") {
                                        contextMenuShortcutId = shortcut.id
                                    }
                                    .combinedClickable(
                                        onClick = {
                                            BansifyFeedback.click()
                                            onOpenUrl(shortcut.url)
                                        },
                                        onLongClick = { onEditShortcut(shortcut) }
                                    )
                                    .padding(horizontal = 8.dp)
                                    .testTag("desktop_strip_shortcut_${shortcut.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                SiteAvatar(
                                    title = rawLabel,
                                    url = shortcut.url,
                                    accentColor = shortcut.accentColor,
                                    size = 20.dp
                                )
                                Text(
                                    text = rawLabel,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = labelColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            DropdownMenu(
                                expanded = contextMenuShortcutId == shortcut.id,
                                onDismissRequest = { contextMenuShortcutId = null }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Open") },
                                    leadingIcon = { Icon(Icons.Outlined.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        contextMenuShortcutId = null
                                        onOpenUrl(shortcut.url)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Edit") },
                                    leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    onClick = {
                                        contextMenuShortcutId = null
                                        onEditShortcut(shortcut)
                                    }
                                )
                                if (idx > 0) {
                                    DropdownMenuItem(
                                        text = { Text("Move left") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            contextMenuShortcutId = null
                                            val next = TabHygieneHelper.reorderShortcuts(shortcuts, shortcut.id, shortcuts[idx - 1].id)
                                            onReorderShortcuts(next)
                                        }
                                    )
                                }
                                if (idx < shortcuts.lastIndex) {
                                    DropdownMenuItem(
                                        text = { Text("Move right") },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            contextMenuShortcutId = null
                                            val next = TabHygieneHelper.reorderShortcuts(shortcuts, shortcut.id, shortcuts[idx + 1].id)
                                            onReorderShortcuts(next)
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Remove", color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Outlined.DeleteOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = {
                                        contextMenuShortcutId = null
                                        onDeleteShortcut(shortcut.id)
                                    }
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .desktopHoverAndFocus(shape = CircleShape)
                            .clickable {
                                BansifyFeedback.click()
                                onAddClick()
                            }
                            .testTag("desktop_strip_add_shortcut_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.home_add_shortcut_action),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .desktopHoverAndFocus(shape = CircleShape)
                        .clickable {
                            BansifyFeedback.click()
                            onWallpaperClick()
                        }
                        .testTag("desktop_strip_wallpaper_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Wallpaper,
                        contentDescription = "Customize home wallpaper",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Incognito",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor
                )
            }
        }
    }
}
