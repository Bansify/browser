package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ClosedTab

enum class CommandPaletteCategory(val label: String) {
    OPEN_TAB("Open tab"),
    ACTION("Action"),
    BOOKMARK("Bookmark"),
    RECENT_CLOSED("Recently closed")
}

data class CommandPaletteItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: CommandPaletteCategory,
    val shortcutHint: String? = null,
    val onExecute: () -> Unit
)

/**
 * Pure filter helper for Command Palette items (matches title, subtitle, or category).
 */
fun filterCommandPaletteItems(
    items: List<CommandPaletteItem>,
    query: String
): List<CommandPaletteItem> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return items
    return items.filter { item ->
        item.title.lowercase().contains(q) ||
            item.subtitle.lowercase().contains(q) ||
            item.category.label.lowercase().contains(q)
    }
}

fun buildCommandPaletteItems(
    tabs: List<BrowserTab>,
    activeTabId: String,
    bookmarks: List<BookmarkEntity>,
    recentlyClosed: List<ClosedTab>,
    actions: List<CommandPaletteItem>,
    onSelectTab: (String) -> Unit,
    onOpenUrl: (String) -> Unit
): List<CommandPaletteItem> {
    val tabItems = tabs.map { tab ->
        val host = if (tab.isNewTab) "New tab" else UrlUtils.extractDisplayHost(tab.url).ifBlank { tab.url }
        val badge = buildString {
            if (tab.id == activeTabId) append("Current · ")
            if (tab.isPinned) append("Pinned · ")
            if (tab.isIncognito) append("Incognito · ")
            append(host)
        }
        CommandPaletteItem(
            id = "tab_${tab.id}",
            title = tab.title.ifBlank { host },
            subtitle = badge,
            category = CommandPaletteCategory.OPEN_TAB,
            onExecute = { onSelectTab(tab.id) }
        )
    }
    val closedItems = recentlyClosed.take(8).mapIndexed { index, closed ->
        CommandPaletteItem(
            id = "closed_${index}_${closed.url}",
            title = closed.title.ifBlank { closed.url },
            subtitle = UrlUtils.extractDisplayHost(closed.url).ifBlank { closed.url },
            category = CommandPaletteCategory.RECENT_CLOSED,
            onExecute = { onOpenUrl(closed.url) }
        )
    }
    val bookmarkItems = bookmarks.take(20).map { bm ->
        CommandPaletteItem(
            id = "bm_${bm.id}",
            title = bm.title.ifBlank { bm.url },
            subtitle = UrlUtils.extractDisplayHost(bm.url).ifBlank { bm.url },
            category = CommandPaletteCategory.BOOKMARK,
            onExecute = { onOpenUrl(bm.url) }
        )
    }
    return tabItems + actions + closedItems + bookmarkItems
}

/**
 * Floating Chrome/Arc-style Command Palette (`Ctrl+K` / `Ctrl+Shift+A`) for instant navigation
 * across open tabs, bookmarks, recently closed tabs, and browser quick actions.
 */
@Composable
fun CommandPaletteDialog(
    items: List<CommandPaletteItem>,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(items, query) { filterCommandPaletteItems(items, query) }
    var selectedIndex by remember(filtered.size, query) { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .padding(vertical = 24.dp)
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.Escape -> {
                            onDismiss()
                            true
                        }
                        Key.DirectionDown -> {
                            if (filtered.isNotEmpty()) {
                                selectedIndex = (selectedIndex + 1).coerceAtMost(filtered.lastIndex)
                            }
                            true
                        }
                        Key.DirectionUp -> {
                            if (filtered.isNotEmpty()) {
                                selectedIndex = (selectedIndex - 1).coerceAtLeast(0)
                            }
                            true
                        }
                        Key.Enter -> {
                            filtered.getOrNull(selectedIndex)?.let { chosen ->
                                onDismiss()
                                chosen.onExecute()
                            }
                            true
                        }
                        else -> false
                    }
                }
                .testTag("command_palette_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Jump to tab, bookmark, or action...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 15.sp
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("command_palette_input")
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close command palette",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                if (filtered.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching tabs, bookmarks, or actions",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp)
                            .padding(vertical = 6.dp, horizontal = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { idx, item ->
                            val highlighted = idx == selectedIndex
                            val icon: ImageVector = when (item.category) {
                                CommandPaletteCategory.OPEN_TAB -> Icons.Outlined.Tab
                                CommandPaletteCategory.ACTION -> Icons.Outlined.Bolt
                                CommandPaletteCategory.BOOKMARK -> Icons.Outlined.BookmarkBorder
                                CommandPaletteCategory.RECENT_CLOSED -> Icons.Outlined.History
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .clickable {
                                        onDismiss()
                                        item.onExecute()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("command_palette_item_${item.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = item.shortcutHint ?: item.category.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
