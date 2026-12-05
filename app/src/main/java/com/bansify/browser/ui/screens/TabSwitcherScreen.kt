package com.bansify.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.ChromeTabCountBadge
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoOnSurface
import com.bansify.browser.ui.theme.IncognitoOnSurfaceVariant
import com.bansify.browser.ui.theme.IncognitoPrimary
import com.bansify.browser.ui.theme.IncognitoSurfaceContainer
import com.bansify.browser.ui.theme.IncognitoSurfaceContainerHigh

private val DEFAULT_GROUP_COLORS = listOf(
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

    // 1. Create New Tab Group Dialog (select multiple tabs, name, and color)
    if (showCreateGroupDialog) {
        val defaultGroupName = stringResource(R.string.tab_group_name_fmt, existingGroupNames.size + 1)
        var groupNameInput by remember { mutableStateOf(defaultGroupName) }
        var selectedColor by remember { mutableLongStateOf(groupColors.firstOrNull() ?: 0xFF8AB4F8L) }
        val selectedTabIds = remember {
            mutableStateListOf<String>().apply {
                val activeInMode = displayedTabs.firstOrNull { it.id == activeTabId } ?: displayedTabs.firstOrNull()
                if (activeInMode != null) add(activeInMode.id)
            }
        }

        AlertDialog(
            onDismissRequest = { showCreateGroupDialog = false },
            title = { Text(stringResource(R.string.tab_group_new_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = groupNameInput,
                        onValueChange = { groupNameInput = it },
                        label = { Text(stringResource(R.string.tab_group_name_label)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tab_group_name_input")
                    )

                    Text(
                        text = stringResource(R.string.tab_group_color_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GroupColorSwatchesRow(
                        colors = groupColors,
                        selectedColor = selectedColor,
                        onSelectColor = { selectedColor = it }
                    )

                    Text(
                        text = stringResource(R.string.tab_group_select_tabs_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        displayedTabs.take(8).forEach { tab ->
                            val isChecked = selectedTabIds.contains(tab.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        if (isChecked) selectedTabIds.remove(tab.id) else selectedTabIds.add(tab.id)
                                    }
                                    .padding(vertical = 4.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            if (!selectedTabIds.contains(tab.id)) selectedTabIds.add(tab.id)
                                        } else {
                                            selectedTabIds.remove(tab.id)
                                        }
                                    }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = tab.title.ifBlank { stringResource(R.string.new_tab) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalName = groupNameInput.trim().ifBlank { defaultGroupName }
                        onCreateGroupWithTabs(selectedTabIds.toList(), finalName, selectedColor)
                        showCreateGroupDialog = false
                    },
                    enabled = selectedTabIds.isNotEmpty(),
                    modifier = Modifier.testTag("tab_group_create_confirm")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateGroupDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 2. Rename Tab Group Dialog
    renamingGroup?.let { oldName ->
        var newNameInput by remember(oldName) { mutableStateOf(oldName) }
        AlertDialog(
            onDismissRequest = { renamingGroup = null },
            title = { Text(stringResource(R.string.tab_group_rename_title)) },
            text = {
                OutlinedTextField(
                    value = newNameInput,
                    onValueChange = { newNameInput = it },
                    label = { Text(stringResource(R.string.tab_group_name_label)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tab_group_rename_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clean = newNameInput.trim()
                        if (clean.isNotBlank()) {
                            if (collapsedGroupNames.contains(oldName)) {
                                collapsedGroupNames = (collapsedGroupNames - oldName) + clean
                            }
                            onRenameGroup(oldName, clean, showingIncognito)
                        }
                        renamingGroup = null
                    },
                    enabled = newNameInput.isNotBlank(),
                    modifier = Modifier.testTag("tab_group_rename_confirm")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingGroup = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 3. Recolor Tab Group Dialog
    recoloringGroup?.let { (groupName, currentColor) ->
        var chosenColor by remember(currentColor) { mutableLongStateOf(currentColor) }
        AlertDialog(
            onDismissRequest = { recoloringGroup = null },
            title = { Text(stringResource(R.string.tab_group_recolor_title)) },
            text = {
                GroupColorSwatchesRow(
                    colors = groupColors,
                    selectedColor = chosenColor,
                    onSelectColor = { chosenColor = it }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRecolorGroup(groupName, chosenColor, showingIncognito)
                        recoloringGroup = null
                    },
                    modifier = Modifier.testTag("tab_group_recolor_confirm")
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { recoloringGroup = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 4. Close Whole Tab Group Confirmation Dialog
    closingGroupConfirm?.let { groupName ->
        val tabCountInGroup = groupedMap[groupName]?.size ?: 0
        AlertDialog(
            onDismissRequest = { closingGroupConfirm = null },
            title = { Text(stringResource(R.string.tab_group_close_confirm_title, groupName)) },
            text = {
                Text(stringResource(R.string.tab_group_close_confirm_body, tabCountInGroup))
            },
            confirmButton = {
                Button(
                    onClick = {
                        collapsedGroupNames = collapsedGroupNames - groupName
                        onCloseGroup(groupName, showingIncognito)
                        closingGroupConfirm = null
                    },
                    modifier = Modifier.testTag("tab_group_close_confirm_button")
                ) {
                    Text(stringResource(R.string.tab_group_action_close_group))
                }
            },
            dismissButton = {
                TextButton(onClick = { closingGroupConfirm = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    // 5. Move Tab Into / Out Of a Group Dialog
    movingTabToGroup?.let { targetTab ->
        val fallbackNewGroup = stringResource(R.string.tab_group_name_fmt, existingGroupNames.size + 1)
        var customGroupName by remember { mutableStateOf("") }
        var selectedColor by remember { mutableLongStateOf(groupColors.firstOrNull() ?: 0xFF8AB4F8L) }

        AlertDialog(
            onDismissRequest = { movingTabToGroup = null },
            title = { Text(stringResource(R.string.tab_group_move_tab_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (existingGroupNames.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.tab_group_existing_groups_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        existingGroupNames.forEach { existingName ->
                            val existingColor = groupedMap[existingName]?.firstOrNull()?.groupColor ?: 0xFF8AB4F8L
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onAssignTabToGroup(targetTab.id, existingName, existingColor)
                                        movingTabToGroup = null
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(Color(existingColor))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = existingName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = customGroupName,
                        onValueChange = { customGroupName = it },
                        label = { Text(stringResource(R.string.tab_group_new_name_placeholder, fallbackNewGroup)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    GroupColorSwatchesRow(
                        colors = groupColors,
                        selectedColor = selectedColor,
                        onSelectColor = { selectedColor = it }
                    )

                    if (!targetTab.groupName.isNullOrBlank()) {
                        TextButton(
                            onClick = {
                                onRemoveTabFromGroup(targetTab.id)
                                movingTabToGroup = null
                            }
                        ) {
                            Icon(Icons.Outlined.FolderOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.tab_group_action_remove_from_group))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val finalGroupName = customGroupName.trim().ifBlank { fallbackNewGroup }
                        onAssignTabToGroup(targetTab.id, finalGroupName, selectedColor)
                        movingTabToGroup = null
                    }
                ) {
                    Text(stringResource(R.string.save))
                }
            },
            dismissButton = {
                TextButton(onClick = { movingTabToGroup = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun GroupColorSwatchesRow(
    colors: List<Long>,
    selectedColor: Long,
    onSelectColor: (Long) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.forEach { colorHex ->
            val isSelected = colorHex == selectedColor
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(colorHex))
                    .then(
                        if (isSelected) {
                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                        } else {
                            Modifier
                        }
                    )
                    .clickable { onSelectColor(colorHex) },
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TabGroupHeaderCard(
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
private fun TabGridCard(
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
