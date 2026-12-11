package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoOnSurfaceVariant
import com.bansify.browser.ui.theme.IncognitoPrimary
import com.bansify.browser.ui.theme.IncognitoSurfaceContainer
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal val DEFAULT_GROUP_COLORS = listOf(
    0xFF8AB4F8L,
    0xFFF28B82L,
    0xFFFDD663L,
    0xFF81C995L,
    0xFFC58AF9L,
    0xFF78D9ECL
)

internal sealed interface TabDropTarget {
    data class CreateGroupWithTab(val targetTabId: String) : TabDropTarget
    data class AddToExistingGroup(val groupName: String, val groupColor: Long?) : TabDropTarget
    data object RemoveFromGroup : TabDropTarget
}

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
                if (targetGroup == draggedGroup) {
                    null
                } else {
                    TabDropTarget.AddToExistingGroup(
                        groupName = targetGroup,
                        groupColor = targetTab.groupColor
                    )
                }
            } else {
                TabDropTarget.CreateGroupWithTab(targetTabId)
            }
        }
    }

    return null
}

@Composable
fun TabSwitcherScreen(
    tabs: List<BrowserTab>,
    activeTabId: String,
    initialShowIncognito: Boolean,
    onDismiss: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCreateNewTab: (isIncognito: Boolean) -> Unit,
    onCloseAllTabs: (incognitoOnly: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    groupColors: List<Long> = DEFAULT_GROUP_COLORS,
    onCreateGroupWithTabs: (tabIds: List<String>, groupName: String, groupColor: Long) -> Unit = { _, _, _ -> },
    onAssignTabToGroup: (tabId: String, groupName: String, groupColor: Long?) -> Unit = { _, _, _ -> },
    onRemoveTabFromGroup: (tabId: String) -> Unit = {},
    onRenameGroup: (oldName: String, newName: String, isIncognito: Boolean) -> Unit = { _, _, _ -> },
    onRecolorGroup: (groupName: String, newColor: Long, isIncognito: Boolean) -> Unit = { _, _, _ -> },
    onUngroupAll: (groupName: String, isIncognito: Boolean) -> Unit = { _, _ -> },
    onCloseGroup: (groupName: String, isIncognito: Boolean) -> Unit = { _, _ -> }
) {
    BackHandler { onDismiss() }

    val isDark = LocalIsDarkBrowserTheme.current
    val density = LocalDensity.current
    var showingIncognito by remember(initialShowIncognito) { mutableStateOf(initialShowIncognito) }
    var menuExpanded by remember { mutableStateOf(false) }

    val normalTabs = remember(tabs) { tabs.filter { !it.isIncognito } }
    val incognitoTabs = remember(tabs) { tabs.filter { it.isIncognito } }
    val displayedTabs = if (showingIncognito) incognitoTabs else normalTabs
    val displayedTabsById = remember(displayedTabs) { displayedTabs.associateBy { it.id } }

    val groupedMap = remember(displayedTabs) {
        displayedTabs
            .filter { !it.groupName.isNullOrBlank() }
            .groupBy { it.groupName.orEmpty() }
    }
    val ungroupedTabs = remember(displayedTabs) {
        displayedTabs.filter { it.groupName.isNullOrBlank() }
    }
    val existingGroupNames = remember(groupedMap) { groupedMap.keys.toList() }

    var collapsedGroupNames by rememberSaveable { mutableStateOf(emptySet<String>()) }

    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<String?>(null) }
    var recoloringGroup by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var closingGroupConfirm by remember { mutableStateOf<String?>(null) }
    var movingTabToGroup by remember { mutableStateOf<BrowserTab?>(null) }

    // Drag-to-group state
    val gridState = rememberLazyGridState()
    var draggedTab by remember { mutableStateOf<BrowserTab?>(null) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var dragTotalDistance by remember { mutableFloatStateOf(0f) }
    var containerOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var gridBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var ungroupDropBounds by remember { mutableStateOf<Rect?>(null) }
    val tabBounds = remember { mutableStateMapOf<String, Rect>() }
    val groupHeaderBounds = remember { mutableStateMapOf<String, Rect>() }

    LaunchedEffect(displayedTabs, collapsedGroupNames) {
        val visibleIds = displayedTabs
            .filter { it.groupName.isNullOrBlank() || it.groupName !in collapsedGroupNames }
            .map { it.id }
            .toSet()
        tabBounds.keys.toList().forEach { id ->
            if (id !in visibleIds) tabBounds.remove(id)
        }
        val activeGroups = groupedMap.keys
        groupHeaderBounds.keys.toList().forEach { name ->
            if (name !in activeGroups) groupHeaderBounds.remove(name)
        }
    }

    val activeDropTarget by remember(displayedTabsById) {
        derivedStateOf {
            val active = draggedTab ?: return@derivedStateOf null
            resolveTabDropTarget(
                draggedTab = active,
                pointerInRoot = dragPointerInRoot,
                ungroupDropBounds = ungroupDropBounds,
                groupHeaderBounds = groupHeaderBounds,
                tabBounds = tabBounds,
                tabsById = displayedTabsById
            )
        }
    }

    // Auto-scroll LazyVerticalGrid when dragged tab approaches top or bottom edge
    LaunchedEffect(draggedTab?.id, dragPointerInRoot) {
        val active = draggedTab ?: return@LaunchedEffect
        val bounds = gridBoundsInRoot ?: return@LaunchedEffect
        val edgeZonePx = with(density) { 76.dp.toPx() }
        val stepPx = with(density) { 15.dp.toPx() }
        while (draggedTab?.id == active.id) {
            val y = dragPointerInRoot.y
            when {
                y in (bounds.top - edgeZonePx)..(bounds.top + edgeZonePx) -> {
                    gridState.scrollBy(-stepPx)
                }
                y in (bounds.bottom - edgeZonePx)..(bounds.bottom + edgeZonePx) -> {
                    gridState.scrollBy(stepPx)
                }
            }
            delay(16L)
        }
    }

    val completeTabDragDrop: () -> Unit = {
        val dragged = draggedTab
        val target = activeDropTarget
        val movedDistance = dragTotalDistance
        draggedTab = null
        dragTotalDistance = 0f

        if (dragged != null) {
            when (target) {
                is TabDropTarget.CreateGroupWithTab -> {
                    var idx = existingGroupNames.size + 1
                    var candidateName = "Group $idx"
                    while (candidateName in existingGroupNames) {
                        idx++
                        candidateName = "Group $idx"
                    }
                    val color = groupColors[(idx - 1) % groupColors.size]
                    onCreateGroupWithTabs(
                        listOf(target.targetTabId, dragged.id),
                        candidateName,
                        color
                    )
                    BansifyFeedback.selection()
                }
                is TabDropTarget.AddToExistingGroup -> {
                    onAssignTabToGroup(dragged.id, target.groupName, target.groupColor)
                    BansifyFeedback.selection()
                }
                TabDropTarget.RemoveFromGroup -> {
                    onRemoveTabFromGroup(dragged.id)
                    BansifyFeedback.selection()
                }
                null -> {
                    if (movedDistance < 18f) {
                        movingTabToGroup = dragged
                    }
                }
            }
        }
    }

    val isSimpleTheme = LocalIsSimpleTheme.current
    val bgColor = when {
        showingIncognito -> IncognitoBackground
        isSimpleTheme -> MaterialTheme.colorScheme.background
        isDark -> BansifyTokens.DarkBackground
        else -> BansifyTokens.LightBackground
    }
    val cardBgColor = when {
        showingIncognito -> IncognitoSurfaceContainer
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val textColor = when {
        showingIncognito -> IncognitoOnSurface
        isSimpleTheme -> MaterialTheme.colorScheme.onSurface
        isDark -> BansifyTokens.DarkOnSurface
        else -> BansifyTokens.LightOnSurface
    }
    val mutedColor = when {
        showingIncognito -> IncognitoOnSurfaceVariant
        isSimpleTheme -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> BansifyTokens.DarkOnSurfaceVariant
        else -> BansifyTokens.LightOnSurfaceVariant
    }
    val activeBorderColor = if (showingIncognito) IncognitoPrimary else MaterialTheme.colorScheme.primary
    val canvasPastel = if (showingIncognito) BansifyPastelPalette.Purple else BansifyPastelPalette.Cyan

    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.DisposableEffect(isDark, showingIncognito) {
            val window = (view.context as? android.app.Activity)?.window
            val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightStatusBars = !(isDark || showingIncognito)
            controller?.isAppearanceLightNavigationBars = !(isDark || showingIncognito)
            onDispose {
                controller?.isAppearanceLightStatusBars = !isDark
                controller?.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    Surface(
        color = bgColor,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        containerOriginInRoot = coords.boundsInRoot().topLeft
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDark || showingIncognito,
                            primaryPastel = canvasPastel,
                            includeTopGradientWash = true
                        )
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                TabSwitcherTopBar(
                    isDark = isDark,
                    showingIncognito = showingIncognito,
                    normalTabCount = normalTabs.size,
                    incognitoTabCount = incognitoTabs.size,
                    hasDisplayedTabs = displayedTabs.isNotEmpty(),
                    mutedColor = mutedColor,
                    menuExpanded = menuExpanded,
                    onSelectNormalSegment = { showingIncognito = false },
                    onSelectIncognitoSegment = { showingIncognito = true },
                    onCreateNewTab = onCreateNewTab,
                    onOpenNewGroupDialog = { showCreateGroupDialog = true },
                    onSetMenuExpanded = { menuExpanded = it },
                    onCloseAllTabs = onCloseAllTabs,
                    onOpenSettings = onOpenSettings
                )

                // Drop target banner when dragging a grouped tab to remove it from its group
                val showUngroupDropZone =
                    draggedTab != null && !draggedTab?.groupName.isNullOrBlank()
                if (showUngroupDropZone) {
                    val isUngroupHighlighted = activeDropTarget is TabDropTarget.RemoveFromGroup
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    ungroupDropBounds = coords.boundsInRoot()
                                }
                            }
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isUngroupHighlighted) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    cardBgColor
                                }
                            )
                            .border(
                                width = if (isUngroupHighlighted) 2.dp else 1.dp,
                                color = if (isUngroupHighlighted) activeBorderColor else mutedColor.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("tab_switcher_ungroup_drop_zone"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOff,
                            contentDescription = null,
                            tint = if (isUngroupHighlighted) activeBorderColor else textColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tab_group_drop_to_ungroup),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isUngroupHighlighted) activeBorderColor else textColor
                        )
                    }
                } else {
                    ungroupDropBounds = null
                }

                if (displayedTabs.isEmpty()) {
                    TabSwitcherEmptyState(
                        isDark = isDark,
                        showingIncognito = showingIncognito,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCreateNewTab = onCreateNewTab
                    )
                } else {
                    // Exact Chrome 2-Column Tab Grid on handhelds, adaptive multi-column on tablets/desktop
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    gridBoundsInRoot = coords.boundsInRoot()
                                }
                            }
                    ) {
                        val columns = if (maxWidth < 540.dp) {
                            GridCells.Fixed(2)
                        } else {
                            GridCells.Adaptive(minSize = 188.dp)
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = columns,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .stepScrollSound()
                        ) {
                            groupedMap.forEach { (groupName, groupTabs) ->
                                val groupColorHex = groupTabs.firstOrNull()?.groupColor ?: DEFAULT_GROUP_COLORS.first()
                                val isCollapsed = collapsedGroupNames.contains(groupName)
                                val isGroupDropHighlighted =
                                    (activeDropTarget as? TabDropTarget.AddToExistingGroup)?.groupName == groupName

                                item(
                                    key = "group_header_$groupName",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    TabGroupHeaderCard(
                                        groupName = groupName,
                                        groupColorHex = groupColorHex,
                                        groupTabs = groupTabs,
                                        isCollapsed = isCollapsed,
                                        cardBgColor = cardBgColor,
                                        textColor = textColor,
                                        mutedColor = mutedColor,
                                        isDropTargetHighlighted = isGroupDropHighlighted,
                                        onBoundsChanged = { rect ->
                                            groupHeaderBounds[groupName] = rect
                                        },
                                        onToggleCollapse = {
                                            collapsedGroupNames = if (isCollapsed) {
                                                collapsedGroupNames - groupName
                                            } else {
                                                collapsedGroupNames + groupName
                                            }
                                        },
                                        onSelectTab = onSelectTab,
                                        onRenameClick = { renamingGroup = groupName },
                                        onRecolorClick = { recoloringGroup = groupName to groupColorHex },
                                        onUngroupAllClick = {
                                            collapsedGroupNames = collapsedGroupNames - groupName
                                            onUngroupAll(groupName, showingIncognito)
                                        },
                                        onCloseGroupClick = { closingGroupConfirm = groupName }
                                    )
                                }

                                if (!isCollapsed) {
                                    itemsIndexed(groupTabs, key = { _, tab -> "grouped_${tab.id}" }) { idx, tab ->
                                        val isActive = tab.id == activeTabId
                                        val isDropHighlighted =
                                            (activeDropTarget as? TabDropTarget.AddToExistingGroup)?.groupName == groupName &&
                                                tabBounds[tab.id]?.contains(dragPointerInRoot) == true
                                        TabGridCard(
                                            tab = tab,
                                            isActive = isActive,
                                            cardBgColor = cardBgColor,
                                            textColor = textColor,
                                            mutedColor = mutedColor,
                                            activeBorderColor = activeBorderColor,
                                            isBeingDragged = draggedTab?.id == tab.id,
                                            isDropTargetHighlighted = isDropHighlighted,
                                            onBoundsChanged = { rect -> tabBounds[tab.id] = rect },
                                            onDragStart = { startRootPos ->
                                                BansifyFeedback.selection()
                                                draggedTab = tab
                                                dragPointerInRoot = startRootPos
                                                dragTotalDistance = 0f
                                            },
                                            onDragBy = { delta ->
                                                dragPointerInRoot += delta
                                                dragTotalDistance += delta.getDistance()
                                            },
                                            onDragEnd = completeTabDragDrop,
                                            onDragCancel = {
                                                draggedTab = null
                                                dragTotalDistance = 0f
                                            },
                                            onSelect = { onSelectTab(tab.id) },
                                            onClose = { onCloseTab(tab.id) },
                                            onMoveOrGroupClick = { movingTabToGroup = tab },
                                            onUngroupClick = { onRemoveTabFromGroup(tab.id) },
                                            cardIndex = idx
                                        )
                                    }
                                }
                            }

                            itemsIndexed(ungroupedTabs, key = { _, tab -> tab.id }) { idx, tab ->
                                val isActive = tab.id == activeTabId
                                val isDropHighlighted =
                                    (activeDropTarget as? TabDropTarget.CreateGroupWithTab)?.targetTabId == tab.id
                                TabGridCard(
                                    tab = tab,
                                    isActive = isActive,
                                    cardBgColor = cardBgColor,
                                    textColor = textColor,
                                    mutedColor = mutedColor,
                                    activeBorderColor = activeBorderColor,
                                    isBeingDragged = draggedTab?.id == tab.id,
                                    isDropTargetHighlighted = isDropHighlighted,
                                    onBoundsChanged = { rect -> tabBounds[tab.id] = rect },
                                    onDragStart = { startRootPos ->
                                        BansifyFeedback.selection()
                                        draggedTab = tab
                                        dragPointerInRoot = startRootPos
                                        dragTotalDistance = 0f
                                    },
                                    onDragBy = { delta ->
                                        dragPointerInRoot += delta
                                        dragTotalDistance += delta.getDistance()
                                    },
                                    onDragEnd = completeTabDragDrop,
                                    onDragCancel = {
                                        draggedTab = null
                                        dragTotalDistance = 0f
                                    },
                                    onSelect = { onSelectTab(tab.id) },
                                    onClose = { onCloseTab(tab.id) },
                                    onMoveOrGroupClick = { movingTabToGroup = tab },
                                    onUngroupClick = null,
                                    cardIndex = idx
                                )
                            }
                        }
                    }
                }
            }

            // Floating lifted preview card while dragging a tab
            val activeDraggedTab = draggedTab
            if (activeDraggedTab != null) {
                val localPos = dragPointerInRoot - containerOriginInRoot
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cardBgColor,
                    shadowElevation = 12.dp,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (localPos.x - 95.dp.toPx()).roundToInt().coerceAtLeast(8),
                                y = (localPos.y - 36.dp.toPx()).roundToInt().coerceAtLeast(8)
                            )
                        }
                        .width(196.dp)
                        .graphicsLayer {
                            scaleX = 1.05f
                            scaleY = 1.05f
                        }
                        .border(2.dp, activeBorderColor, RoundedCornerShape(18.dp))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SiteAvatar(
                            title = activeDraggedTab.title,
                            url = activeDraggedTab.url,
                            favicon = activeDraggedTab.favicon,
                            size = 24.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeDraggedTab.title.ifBlank { stringResource(R.string.new_tab) },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
                                color = activeBorderColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    TabSwitcherDialogsHost(
        showCreateGroupDialog = showCreateGroupDialog,
        onDismissCreateGroup = { showCreateGroupDialog = false },
        renamingGroup = renamingGroup,
        onDismissRenamingGroup = { renamingGroup = null },
        recoloringGroup = recoloringGroup,
        onDismissRecoloringGroup = { recoloringGroup = null },
        closingGroupConfirm = closingGroupConfirm,
        onDismissClosingGroupConfirm = { closingGroupConfirm = null },
        movingTabToGroup = movingTabToGroup,
        onDismissMovingTabToGroup = { movingTabToGroup = null },
        displayedTabs = displayedTabs,
        activeTabId = activeTabId,
        showingIncognito = showingIncognito,
        groupedMap = groupedMap,
        existingGroupNames = existingGroupNames,
        groupColors = groupColors,
        collapsedGroupNames = collapsedGroupNames,
        onUpdateCollapsedGroupNames = { collapsedGroupNames = it },
        onCreateGroupWithTabs = onCreateGroupWithTabs,
        onAssignTabToGroup = onAssignTabToGroup,
        onRemoveTabFromGroup = onRemoveTabFromGroup,
        onRenameGroup = onRenameGroup,
        onRecolorGroup = onRecolorGroup,
        onCloseGroup = onCloseGroup
    )
}
