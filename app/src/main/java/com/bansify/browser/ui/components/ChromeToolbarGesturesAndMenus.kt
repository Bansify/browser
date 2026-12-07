package com.bansify.browser.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPasteGo
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Coordinates live drag-to-open and drag-to-select between the 3-dot toolbar button and [ChromeOverflowMenu].
 */
internal object OverflowMenuDragCoordinator {
    var highlightedRowIndex by mutableStateOf<Int?>(null)
    var triggeredRowIndex by mutableStateOf<Int?>(null)
}

/**
 * Chrome-style unified gesture detector for the Address Bar pill:
 * - Single tap -> opens Omnibox.
 * - Long press (hold) -> opens Address Bar Context Menu (Copy link, Move to bottom/top, Paste & Go, etc.).
 * - Swipe Left / Right -> switches between open tabs with live horizontal pill translation.
 * - Swipe Up / Down -> opens the Tab Switcher (all tabs view).
 */
internal fun Modifier.chromeAddressBarGestures(
    key: Any?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onHorizontalDragOffset: (Float) -> Unit,
    onSwipeTab: (direction: Int) -> Unit,
    onSwipeOpenAllTabs: () -> Unit
): Modifier = pointerInput(key) {
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val horizontalThresholdPx = 38.dp.toPx()
    val verticalThresholdPx = 28.dp.toPx()

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var dragging = false
        var longPressed = false

        val earlyResult = withTimeoutOrNull(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) return@withTimeoutOrNull true
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y
                if (hypot(totalDx, totalDy) > touchSlop) {
                    dragging = true
                    change.consume()
                    onHorizontalDragOffset(totalDx)
                    return@withTimeoutOrNull false
                }
            }
            false
        }

        if (earlyResult == null && !dragging) {
            longPressed = true
            BansifyFeedback.selection()
            onLongPress()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.changes.none { it.pressed }) break
            }
            return@awaitEachGesture
        }

        if (earlyResult == true && !dragging && !longPressed) {
            BansifyFeedback.click()
            onTap()
            return@awaitEachGesture
        }

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) break
            val delta = change.positionChange()
            totalDx += delta.x
            totalDy += delta.y
            change.consume()
            if (abs(totalDx) >= abs(totalDy)) {
                onHorizontalDragOffset(totalDx)
            }
        }

        onHorizontalDragOffset(0f)

        if (abs(totalDx) > abs(totalDy) && abs(totalDx) >= horizontalThresholdPx) {
            onSwipeTab(if (totalDx < 0f) 1 else -1)
        } else if (abs(totalDy) > abs(totalDx) && abs(totalDy) >= verticalThresholdPx) {
            BansifyFeedback.selection()
            onSwipeOpenAllTabs()
        }
    }
}

/**
 * Chrome-style gesture detector for Toolbar buttons (Tab Counter & 3-Dot Overflow):
 * - Single tap -> calls [onTap].
 * - Hold (long press) OR Drag/Scroll -> immediately calls [onOpenMenu] without needing a click!
 * - Continuing to drag after the menu opens updates [onDragHighlightChange] (0..itemCount-1)
 *   and releasing while an item is highlighted calls [onDragSelect] to execute it in one fluid motion.
 */
internal fun Modifier.chromeHoldOrDragMenuTrigger(
    key: Any?,
    itemCount: Int,
    isBottomPlacement: Boolean,
    onTap: () -> Unit,
    onOpenMenu: () -> Unit,
    onDragHighlightChange: (Int?) -> Unit,
    onDragSelect: (Int) -> Unit
): Modifier = pointerInput(key, itemCount, isBottomPlacement) {
    val touchSlop = viewConfiguration.touchSlop * 0.72f
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val stepPx = 44.dp.toPx()
    val activateHighlightPx = 22.dp.toPx()

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var menuOpened = false
        var currentHighlight: Int? = null

        val releasedEarly = withTimeoutOrNull(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) return@withTimeoutOrNull true
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y
                if (hypot(totalDx, totalDy) > touchSlop) {
                    change.consume()
                    menuOpened = true
                    BansifyFeedback.selection()
                    onOpenMenu()
                    return@withTimeoutOrNull false
                }
            }
            false
        }

        if (releasedEarly == true && !menuOpened) {
            BansifyFeedback.click()
            onTap()
            return@awaitEachGesture
        }

        if (releasedEarly == null && !menuOpened) {
            menuOpened = true
            BansifyFeedback.selection()
            onOpenMenu()
        }

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) break
            val delta = change.positionChange()
            totalDx += delta.x
            totalDy += delta.y
            change.consume()

            val effectiveVert = if (isBottomPlacement) -totalDy else totalDy
            if (itemCount > 0 && effectiveVert >= activateHighlightPx) {
                val idx = ((effectiveVert - activateHighlightPx) / stepPx).toInt().coerceIn(0, itemCount - 1)
                if (idx != currentHighlight) {
                    currentHighlight = idx
                    BansifyFeedback.dialTick()
                    onDragHighlightChange(idx)
                }
            } else if (currentHighlight != null && effectiveVert < activateHighlightPx * 0.6f) {
                currentHighlight = null
                onDragHighlightChange(null)
            }
        }

        val finalSelection = currentHighlight
        onDragHighlightChange(null)
        if (finalSelection != null) {
            BansifyFeedback.click()
            onDragSelect(finalSelection)
        }
    }
}

/**
 * Chrome-style Tab Quick Popup Menu matching the user's screenshot:
 * 1. Close tab (with horizontal divider underneath)
 * 2. New tab
 * 3. New Incognito tab
 * 4. Add tab to new group
 */
@Composable
internal fun ChromeTabQuickMenuPopup(
    expanded: Boolean,
    highlightedIndex: Int?,
    onDismiss: () -> Unit,
    onCloseActiveTabClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onAddTabToNewGroupClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val surfaceBg = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        offset = DpOffset(x = (-12).dp, y = 6.dp),
        shape = RoundedCornerShape(22.dp),
        containerColor = surfaceBg,
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        modifier = Modifier
            .width(236.dp)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .testTag("tab_quick_dropdown_menu")
    ) {
        TabQuickMenuRow(
            icon = Icons.Default.Close,
            label = stringResource(R.string.close_tab),
            highlighted = highlightedIndex == 0,
            testTag = "tab_quick_close_tab",
            onClick = { onDismiss(); onCloseActiveTabClick() }
        )
        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            thickness = 0.7.dp,
            color = dividerColor
        )
        TabQuickMenuRow(
            icon = Icons.Default.Add,
            label = stringResource(R.string.new_tab),
            highlighted = highlightedIndex == 1,
            testTag = "tab_quick_new_tab",
            onClick = { onDismiss(); onNewTabClick() }
        )
        TabQuickMenuRow(
            isIncognitoIcon = true,
            label = stringResource(R.string.new_incognito_tab),
            highlighted = highlightedIndex == 2,
            testTag = "tab_quick_new_incognito_tab",
            onClick = { onDismiss(); onNewIncognitoTabClick() }
        )
        TabQuickMenuRow(
            icon = Icons.Outlined.DashboardCustomize,
            label = stringResource(R.string.menu_add_tab_to_group),
            highlighted = highlightedIndex == 3,
            testTag = "tab_quick_add_to_group",
            onClick = { onDismiss(); onAddTabToNewGroupClick() }
        )
    }
}

@Composable
private fun TabQuickMenuRow(
    icon: ImageVector? = null,
    isIncognitoIcon: Boolean = false,
    label: String,
    highlighted: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val highlightBg = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent
    val contentTint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(highlightBg)
            .clickable { BansifyFeedback.click(); onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isIncognitoIcon) {
            IncognitoIcon(size = 20.dp, tint = contentTint)
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = contentTint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun AddressBarContextMenu(
    expanded: Boolean,
    currentUrl: String,
    isBottomPlacement: Boolean,
    onDismiss: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onPasteAndGo: (String) -> Unit,
    onToggleAddressBarPosition: () -> Unit,
    onEditUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onPageInfoClick: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val surfaceBg = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainer
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)

    val clipboardText = remember(expanded) { if (!expanded) "" else readClipboardText(context) }
    val cleanUrl = remember(currentUrl) { stripTrackingParameters(currentUrl) }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = surfaceBg,
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        modifier = Modifier
            .width(268.dp)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .testTag("address_bar_context_menu")
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                text = currentUrl,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider(thickness = 0.6.dp, color = dividerColor)

        TabQuickMenuRow(
            icon = Icons.Outlined.ContentCopy,
            label = "Copy link",
            highlighted = false,
            testTag = "address_bar_menu_copy_link",
            onClick = { onDismiss(); onCopyUrl(currentUrl) }
        )
        if (cleanUrl != currentUrl) {
            TabQuickMenuRow(
                icon = Icons.Outlined.AutoFixHigh,
                label = "Copy clean link (no trackers)",
                highlighted = false,
                testTag = "address_bar_menu_copy_clean_link",
                onClick = { onDismiss(); onCopyUrl(cleanUrl) }
            )
        }
        if (clipboardText.isNotBlank()) {
            TabQuickMenuRow(
                icon = Icons.Outlined.ContentPasteGo,
                label = if (clipboardText.startsWith("http")) "Open copied link" else "Search copied text",
                highlighted = false,
                testTag = "address_bar_menu_paste_go",
                onClick = { onDismiss(); onPasteAndGo(clipboardText) }
            )
        }
        TabQuickMenuRow(
            icon = Icons.Outlined.Edit,
            label = "Edit URL",
            highlighted = false,
            testTag = "address_bar_menu_edit_url",
            onClick = { onDismiss(); onEditUrl() }
        )
        TabQuickMenuRow(
            icon = Icons.Outlined.Share,
            label = "Share link",
            highlighted = false,
            testTag = "address_bar_menu_share_link",
            onClick = { onDismiss(); onShareUrl() }
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), thickness = 0.6.dp, color = dividerColor)
        TabQuickMenuRow(
            icon = if (isBottomPlacement) Icons.Outlined.VerticalAlignTop else Icons.Outlined.VerticalAlignBottom,
            label = if (isBottomPlacement) "Move address bar to top" else "Move address bar to bottom",
            highlighted = false,
            testTag = "address_bar_menu_toggle_position",
            onClick = { onDismiss(); onToggleAddressBarPosition() }
        )
        TabQuickMenuRow(
            icon = Icons.Outlined.Lock,
            label = "Site info & permissions",
            highlighted = false,
            testTag = "address_bar_menu_site_info",
            onClick = { onDismiss(); onPageInfoClick() }
        )
    }
}

private fun readClipboardText(context: Context): String = runCatching {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = cm?.primaryClip
    if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty() else ""
}.getOrDefault("")

private val TRACKING_QUERY_PARAMS = setOf(
    "fbclid", "gclid", "dclid", "msclkid", "twclid", "igshid", "mc_eid", "oly_enc_id",
    "oly_anon_id", "_hsenc", "_hsmi", "vero_id", "mkt_tok", "si", "ref", "ref_src"
)

internal fun stripTrackingParameters(url: String): String = runCatching {
    val uri = Uri.parse(url)
    val names = uri.queryParameterNames
    if (names.isEmpty()) return url
    val kept = names.filterNot { key ->
        val lower = key.lowercase()
        lower.startsWith("utm_") || TRACKING_QUERY_PARAMS.contains(lower)
    }
    if (kept.size == names.size) return url
    val builder = uri.buildUpon().clearQuery()
    kept.forEach { key -> uri.getQueryParameters(key).forEach { value -> builder.appendQueryParameter(key, value) } }
    builder.build().toString()
}.getOrDefault(url)
