package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.ChromeTabCountBadge
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoOnSurfaceVariant
import com.bansify.browser.ui.theme.IncognitoPrimary
import com.bansify.browser.ui.theme.IncognitoSurfaceContainer
import com.bansify.browser.ui.theme.IncognitoSurfaceContainerHigh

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

    // Track collapsed groups across recomposition and configuration changes
    var collapsedGroupNames by rememberSaveable { mutableStateOf(emptySet<String>()) }

    // Dialog states for Tab Groups management
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<String?>(null) }
    var recoloringGroup by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var closingGroupConfirm by remember { mutableStateOf<String?>(null) }
    var movingTabToGroup by remember { mutableStateOf<BrowserTab?>(null) }

    val bgColor = if (showingIncognito) IncognitoBackground else MaterialTheme.colorScheme.surfaceContainerLow
    val cardBgColor = if (showingIncognito) IncognitoSurfaceContainer else MaterialTheme.colorScheme.surface
    val textColor = if (showingIncognito) IncognitoOnSurface else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (showingIncognito) IncognitoOnSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant
    val activeBorderColor = if (showingIncognito) IncognitoPrimary else MaterialTheme.colorScheme.primary

    Surface(
        color = bgColor,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Chrome Tab Switcher Top Bar (+ button | Segmented Normal/Incognito Switcher | Create Group | 3-Dot Menu)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onCreateNewTab(showingIncognito) },
                    modifier = Modifier.testTag("tab_switcher_add_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.new_tab),
                        tint = textColor,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Centered Chrome Segmented Normal / Incognito Pill
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (showingIncognito) IncognitoSurfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.height(40.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Normal Tabs Segment
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (!showingIncognito) MaterialTheme.colorScheme.surface
                                    else Color.Transparent
                                )
                                .clickable {
                                    BansifyFeedback.selection()
                                    showingIncognito = false
                                }
                                .testTag("tab_switcher_normal_segment")
                                .padding(horizontal = 18.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ChromeTabCountBadge(
                                count = normalTabs.size,
                                color = if (!showingIncognito) MaterialTheme.colorScheme.primary else mutedColor
                            )
                        }

                        // Incognito Tabs Segment
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (showingIncognito) IncognitoBackground
                                    else Color.Transparent
                                )
                                .clickable {
                                    BansifyFeedback.selection()
                                    showingIncognito = true
                                }
                                .testTag("tab_switcher_incognito_segment")
                                .padding(horizontal = 18.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IncognitoIcon(
                                size = 20.dp,
                                tint = if (showingIncognito) IncognitoOnSurface else mutedColor
                            )
                            if (incognitoTabs.isNotEmpty()) {
                                Text(
                                    text = incognitoTabs.size.toString(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (showingIncognito) IncognitoOnSurface else mutedColor
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (displayedTabs.isNotEmpty()) {
                    IconButton(
                        onClick = { showCreateGroupDialog = true },
                        modifier = Modifier.testTag("tab_switcher_new_group_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CreateNewFolder,
                            contentDescription = stringResource(R.string.tab_group_new_title),
                            tint = textColor
                        )
                    }
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("tab_switcher_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.cd_more_options),
                            tint = textColor
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.new_tab)) },
                            onClick = {
                                menuExpanded = false
                                onCreateNewTab(false)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.new_incognito_tab)) },
                            onClick = {
                                menuExpanded = false
                                onCreateNewTab(true)
                            }
                        )
                        if (displayedTabs.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.tab_group_new_title)) },
                                onClick = {
                                    menuExpanded = false
                                    showCreateGroupDialog = true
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
                                menuExpanded = false
                                onCloseAllTabs(showingIncognito)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings)) },
                            onClick = {
                                menuExpanded = false
                                onOpenSettings()
                            }
                        )
                    }
                }
            }

            if (displayedTabs.isEmpty()) {
                // Empty Incognito or Normal Tabs State
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(68.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showingIncognito) IncognitoSurfaceContainerHigh
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (showingIncognito) {
                                IncognitoIcon(size = 38.dp, tint = textColor)
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Public,
                                    contentDescription = null,
                                    tint = textColor,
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
            } else {
                // Authentic Chrome 2-Column Tab Thumbnail Grid with Full-Width Collapsible Tab Group Sections
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    contentPadding = PaddingValues(12.dp),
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
                            items(groupTabs, key = { "grouped_${it.id}" }) { tab ->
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
                                    onUngroupClick = { onRemoveTabFromGroup(tab.id) }
                                )
                            }
                        }
                    }

                    items(ungroupedTabs, key = { it.id }) { tab ->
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
                            onUngroupClick = null
                        )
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
