package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.dp
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoOnSurfaceVariant
import com.bansify.browser.ui.theme.IncognitoPrimary
import com.bansify.browser.ui.theme.IncognitoSurfaceContainer
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

internal val DEFAULT_GROUP_COLORS = listOf(
    0xFF8AB4F8L,
    0xFFF28B82L,
    0xFFFDD663L,
    0xFF81C995L,
    0xFFC58AF9L,
    0xFF78D9ECL
)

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
    var showingIncognito by remember(initialShowIncognito) { mutableStateOf(initialShowIncognito) }
    var menuExpanded by remember { mutableStateOf(false) }

    val normalTabs = remember(tabs) { tabs.filter { !it.isIncognito } }
    val incognitoTabs = remember(tabs) { tabs.filter { it.isIncognito } }
    val displayedTabs = if (showingIncognito) incognitoTabs else normalTabs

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

    val bgColor = when {
        showingIncognito -> IncognitoBackground
        isDark -> BansifyTokens.DarkBackground
        else -> BansifyTokens.LightBackground
    }
    val cardBgColor = when {
        showingIncognito -> IncognitoSurfaceContainer
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val textColor = when {
        showingIncognito -> IncognitoOnSurface
        isDark -> BansifyTokens.DarkOnSurface
        else -> BansifyTokens.LightOnSurface
    }
    val mutedColor = when {
        showingIncognito -> IncognitoOnSurfaceVariant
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
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = if (maxWidth < 540.dp) {
                        GridCells.Fixed(2)
                    } else {
                        GridCells.Adaptive(minSize = 188.dp)
                    }

                    LazyVerticalGrid(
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
                                    TabGridCard(
                                        tab = tab,
                                        isActive = isActive,
                                        cardBgColor = cardBgColor,
                                        textColor = textColor,
                                        mutedColor = mutedColor,
                                        activeBorderColor = activeBorderColor,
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
                            TabGridCard(
                                tab = tab,
                                isActive = isActive,
                                cardBgColor = cardBgColor,
                                textColor = textColor,
                                mutedColor = mutedColor,
                                activeBorderColor = activeBorderColor,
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
