package com.bansify.browser.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.ui.components.SiteAvatar
import kotlin.math.roundToInt

internal fun resolveTabDropTarget(
    draggedTab: BrowserTab,
    pointerInRoot: Offset,
    ungroupDropBounds: Rect?,
    groupHeaderBounds: Map<String, Rect>,
    tabBounds: Map<String, Rect>,
    tabsById: Map<String, BrowserTab>
): TabDropTarget? {
    val draggedGroup = draggedTab.groupName?.takeIf { it.isNotBlank() }
    if (draggedGroup != null && ungroupDropBounds != null && ungroupDropBounds.contains(pointerInRoot)) {
        return TabDropTarget.RemoveFromGroup
    }
    for ((groupName, rect) in groupHeaderBounds) {
        if (groupName != draggedGroup && rect.contains(pointerInRoot)) {
            val color = tabsById.values.firstOrNull { it.groupName == groupName }?.groupColor
            return TabDropTarget.AddToExistingGroup(groupName = groupName, groupColor = color)
        }
    }
    for ((targetTabId, rect) in tabBounds) {
        if (targetTabId != draggedTab.id && rect.contains(pointerInRoot)) {
            val targetTab = tabsById[targetTabId] ?: continue
            val targetGroup = targetTab.groupName?.takeIf { it.isNotBlank() }
            return if (targetGroup != null) {
                if (targetGroup == draggedGroup) null
                else TabDropTarget.AddToExistingGroup(groupName = targetGroup, groupColor = targetTab.groupColor)
            } else {
                TabDropTarget.CreateGroupWithTab(targetTabId)
            }
        }
    }
    return null
}

/**
 * Floating miniature preview card displayed under the finger while dragging a tab card
 * inside [TabSwitcherScreen] to create or join a tab group.
 */
@Composable
internal fun FloatingTabDragPreviewCard(
    tab: BrowserTab,
    localPos: Offset,
    activeDropTarget: TabDropTarget?,
    cardBgColor: Color,
    textColor: Color,
    activeBorderColor: Color
) {
    val thumb = remember(tab.thumbnail) { tab.thumbnail?.asImageBitmap() }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBgColor,
        shadowElevation = 14.dp,
        tonalElevation = 6.dp,
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (localPos.x - 86.dp.toPx()).roundToInt().coerceAtLeast(8),
                    y = (localPos.y - 54.dp.toPx()).roundToInt().coerceAtLeast(8)
                )
            }
            .width(172.dp)
            .graphicsLayer {
                scaleX = 1.04f
                scaleY = 1.04f
            }
            .border(2.dp, activeBorderColor, RoundedCornerShape(20.dp))
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SiteAvatar(
                    title = tab.title,
                    url = tab.url,
                    favicon = tab.favicon,
                    size = 20.dp
                )
                Text(
                    text = tab.title.ifBlank { stringResource(R.string.new_tab) },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (thumb != null && !tab.isNewTab) {
                Spacer(modifier = Modifier.height(6.dp))
                Image(
                    bitmap = thumb,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = when (val drop = activeDropTarget) {
                    is TabDropTarget.CreateGroupWithTab ->
                        stringResource(R.string.tab_group_new_group)
                    is TabDropTarget.AddToExistingGroup ->
                        drop.groupName
                    TabDropTarget.RemoveFromGroup ->
                        stringResource(R.string.tab_group_action_remove_from_group)
                    null ->
                        stringResource(R.string.tab_group_drag_hint)
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = activeBorderColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
