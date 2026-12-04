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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.browser.UrlUtils
import com.bansify.browser.data.BansifyAccountState
import com.bansify.browser.data.BookmarkEntity
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePillSearchBar
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.screens.settings.BansifyTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkEntity>,
    accountState: BansifyAccountState,
    onClose: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenInNewTab: (String, Boolean) -> Unit,
    onAddBookmark: () -> Unit,
    onEditBookmark: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenSyncSettings: () -> Unit,
    onOpenReadingList: () -> Unit = {}
) {
    BackHandler { onClose() }

    val canvasBg = expressiveCanvasColor()
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("All") }

    val customFolders = remember(bookmarks) {
        val defaultSet = setOf("Mobile bookmarks", "Favorites", "Reading list")
        bookmarks.map { it.folder.ifBlank { "Mobile bookmarks" } }
            .distinct()
            .filter { it !in defaultSet }
    }

    val filterChips = remember(bookmarks.size, customFolders) {
        buildList {
            add("All" to null as Int?)
            add("Mobile bookmarks" to R.string.bookmark_folder_mobile_bookmarks)
            add("Favorites" to R.string.bookmark_folder_favorites)
            customFolders.forEach { folder -> add(folder to null) }
            add("Reading list" to R.string.bookmark_folder_reading_list)
        }
    }

    val filtered = remember(bookmarks, searchQuery, selectedFolder) {
        bookmarks.filter { bm ->
            val effectiveFolder = bm.folder.ifBlank { "Mobile bookmarks" }
            val matchesFolder = selectedFolder == "All" || effectiveFolder == selectedFolder
            val matchesQuery = searchQuery.isBlank() ||
                bm.title.contains(searchQuery, ignoreCase = true) ||
                bm.url.contains(searchQuery, ignoreCase = true) ||
                effectiveFolder.contains(searchQuery, ignoreCase = true)
            matchesFolder && matchesQuery
        }
    }

    val bentoFolders = remember(bookmarks, customFolders) {
        val allFolderNames = buildList {
            add("Mobile bookmarks")
            add("Favorites")
            addAll(customFolders)
            add("Reading list")
        }.take(4)

        allFolderNames.mapIndexed { idx, folderName ->
            val itemsInFolder = bookmarks.filter {
                (it.folder.ifBlank { "Mobile bookmarks" }) == folderName
            }
            val domainsPreview = itemsInFolder
                .map { UrlUtils.extractShortDomain(it.url) }
                .distinct()
                .take(2)
                .joinToString(", ")
                .ifBlank {
                    if (folderName == "Reading list") "Offline articles" else "Tap to browse"
                }
            val pair = when (idx % 4) {
                0 -> BansifyPastelPalette.Purple
                1 -> BansifyPastelPalette.Mint
                2 -> BansifyPastelPalette.Blue
                else -> BansifyPastelPalette.Peach
            }
            val icon = when (folderName) {
                "Favorites" -> Icons.Outlined.StarOutline
                "Reading list" -> Icons.Outlined.MenuBook
                else -> Icons.Outlined.Folder
            }
            FolderBentoSpec(
                folderKey = folderName,
                count = itemsInFolder.size,
                subtitle = domainsPreview,
                pastel = pair,
                icon = icon
            )
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.bookmarks),
                onBack = onClose,
                actions = {
                    val purplePair = BansifyPastelPalette.Purple
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = purplePair.containerColor(),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onAddBookmark)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CreateNewFolder,
                                contentDescription = null,
                                tint = purplePair.contentColor(),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.bookmark_add_title),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = purplePair.contentColor()
                            )
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddBookmark,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.bookmark_add_title))
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            // Search Pill
            item(key = "search_pill") {
                ExpressivePillSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.bookmarks_search_placeholder),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // Bansify Account Bookmarks Sync Pill Card
            item(key = "sync_banner") {
                val syncActive = accountState.effectiveBookmarksSync
                val mintPair = BansifyPastelPalette.Mint
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (syncActive) mintPair.containerColor() else BansifyTokens.surfaceContainer(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenSyncSettings)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (syncActive) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                            contentDescription = null,
                            tint = if (syncActive) mintPair.contentColor() else BansifyTokens.onSurfaceVariant(),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = when {
                                !accountState.isSignedIn -> stringResource(R.string.bookmarks_sign_in_to_sync)
                                syncActive -> stringResource(R.string.bookmarks_synced_with_fmt, accountState.email)
                                else -> stringResource(R.string.bookmarks_sync_off_tap_manage)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (syncActive) mintPair.contentColor() else BansifyTokens.onSurfaceVariant(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Folder Filter Chips
            item(key = "filter_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filterChips, key = { it.first }) { (folderKey, labelRes) ->
                        val isSelected = selectedFolder == folderKey
                        val chipLabel = when {
                            folderKey == "All" -> "${stringResource(R.string.filter_all)} ${bookmarks.size}"
                            labelRes != null -> stringResource(labelRes)
                            else -> folderKey
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                BansifyTokens.surfaceContainer()
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    if (folderKey == "Reading list") {
                                        onOpenReadingList()
                                    } else {
                                        selectedFolder = folderKey
                                    }
                                }
                        ) {
                            Text(
                                text = chipLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    BansifyTokens.onSurfaceVariant()
                                },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Folders 2-Column Pastel Bento Grid (when not actively searching)
            if (searchQuery.isBlank() && bentoFolders.isNotEmpty()) {
                item(key = "folders_section") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Text(
                            text = "Folders",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                        )
                        val rows = bentoFolders.chunked(2)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { rowSpecs ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowSpecs.forEach { spec ->
                                        FolderPastelBentoCard(
                                            spec = spec,
                                            isSelected = selectedFolder == spec.folderKey,
                                            onClick = {
                                                if (spec.folderKey == "Reading list") {
                                                    onOpenReadingList()
                                                } else {
                                                    selectedFolder = if (selectedFolder == spec.folderKey) {
                                                        "All"
                                                    } else {
                                                        spec.folderKey
                                                    }
                                                }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowSpecs.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Saved pages section header
            item(key = "saved_pages_header") {
                Text(
                    text = if (selectedFolder == "All") {
                        "Saved pages"
                    } else {
                        "$selectedFolder (${filtered.size})"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 18.dp, bottom = 8.dp)
                )
            }

            if (filtered.isEmpty()) {
                item(key = "empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        ExpressiveGroupedCard(index = 0, totalCount = 1) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BookmarkBorder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(
                                        if (searchQuery.isNotBlank()) R.string.bookmarks_no_matching else R.string.no_bookmarks
                                    ),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.bookmarks_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(filtered, key = { _, bm -> bm.id }) { idx, bm ->
                    var itemMenuExpanded by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                        ExpressiveGroupedCard(index = idx, totalCount = filtered.size) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenUrl(bm.url) }
                                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SiteAvatar(title = bm.title, url = bm.url, size = 38.dp)
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bm.title.ifBlank { bm.url },
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = UrlUtils.extractShortDomain(bm.url).ifBlank { bm.url },
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box {
                                    IconButton(onClick = { itemMenuExpanded = true }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = stringResource(R.string.cd_bookmark_options),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = itemMenuExpanded,
                                        onDismissRequest = { itemMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.open_in_new_tab)) },
                                            onClick = {
                                                itemMenuExpanded = false
                                                onOpenInNewTab(bm.url, false)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.open_in_incognito_tab)) },
                                            onClick = {
                                                itemMenuExpanded = false
                                                onOpenInNewTab(bm.url, true)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.edit)) },
                                            onClick = {
                                                itemMenuExpanded = false
                                                onEditBookmark(bm)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.copy_link)) },
                                            onClick = {
                                                itemMenuExpanded = false
                                                onCopyUrl(bm.url)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    stringResource(R.string.delete),
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                itemMenuExpanded = false
                                                onDeleteBookmark(bm.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class FolderBentoSpec(
    val folderKey: String,
    val count: Int,
    val subtitle: String,
    val pastel: BansifyPastelPair,
    val icon: ImageVector
)

@Composable
private fun FolderPastelBentoCard(
    spec: FolderBentoSpec,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = spec.pastel.containerColor()
    val contentColor = spec.pastel.contentColor()
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) contentColor else Color.White.copy(alpha = 0.55f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = if (isSelected) containerColor else contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = spec.count.toString(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = contentColor.copy(alpha = 0.78f)
                )
            }
            Column {
                Text(
                    text = spec.folderKey,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = spec.subtitle,
                    fontSize = 11.sp,
                    color = contentColor.copy(alpha = 0.75f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
