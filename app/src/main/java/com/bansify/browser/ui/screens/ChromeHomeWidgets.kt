package com.bansify.browser.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.bansifyPastelPairForKey
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

internal data class QuickAction(
    val icon: ImageVector? = null,
    val isIncognitoIcon: Boolean = false,
    val pastel: BansifyPastelPair,
    val contentDescription: String,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
internal fun Wordmark(isIncognito: Boolean) {
    val isDark = LocalIsDarkBrowserTheme.current
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val bigPillBorder = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.22f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val subPillBg = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        BansifyPastelPalette.Peach.container.copy(alpha = 0.78f)
    }
    val subPillBorder = if (isDark) {
        BansifyPastelPalette.Peach.container.copy(alpha = 0.28f)
    } else {
        BansifyPastelPalette.Peach.onContainer.copy(alpha = 0.16f)
    }
    val subPillText = if (isDark) {
        BansifyPastelPalette.Peach.container
    } else {
        BansifyPastelPalette.Peach.onContainer
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isIncognito) {
            Box(
                modifier = Modifier
                    .height(52.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(container, BansifyTokens.FullShape)
                    .border(1.dp, bigPillBorder, BansifyTokens.FullShape)
                    .padding(horizontal = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.incognito_label),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.6).sp,
                    color = if (isDark) Color(0xFFC2C0FF) else Color(0xFF4B46C8),
                    maxLines = 1
                )
            }
        } else {
            val brandTitle = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append("Bansify ")
                }
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                ) {
                    append("Browser")
                }
            }

            // Big Pill: "Bansify Browser" with Settings-style wave ribbon & 12-petal flower artwork
            Box(
                modifier = Modifier
                    .height(54.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(container, BansifyTokens.FullShape)
                    .border(1.dp, bigPillBorder, BansifyTokens.FullShape)
                    .drawBehind {
                        val pillFlowerColor = if (isDark) {
                            BansifyTokens.CardPurple.copy(alpha = 0.14f)
                        } else {
                            BansifyTokens.CardPurple.copy(alpha = 0.72f)
                        }
                        val pillWaveColor = if (isDark) {
                            BansifyTokens.CardBlue.copy(alpha = 0.10f)
                        } else {
                            BansifyTokens.CardBlue.copy(alpha = 0.55f)
                        }
                        val pillOutlineColor = if (isDark) {
                            BansifyTokens.CardPurple.copy(alpha = 0.22f)
                        } else {
                            BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.35f,
                                crestRatio = 0.32f
                            ),
                            color = pillWaveColor
                        )
                        val rightFlower = buildPolarFlowerPath(
                            cx = size.width - 22.dp.toPx(),
                            cy = size.height * 0.5f,
                            baseRadius = 14.dp.toPx(),
                            amplitude = 2.5.dp.toPx(),
                            petals = 12,
                            phaseRad = 0.2f
                        )
                        drawPath(path = rightFlower, color = pillFlowerColor)
                        drawPath(
                            path = rightFlower,
                            color = pillOutlineColor,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    .padding(horizontal = 30.dp)
                    .testTag("ntp_brand_big_pill"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = brandTitle,
                    fontSize = 24.sp,
                    letterSpacing = (-0.5).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(8.dp))

            // Smaller Pill right below the big pill: "Made in India"
            Box(
                modifier = Modifier
                    .height(30.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(subPillBg, BansifyTokens.FullShape)
                    .border(1.dp, subPillBorder, BansifyTokens.FullShape)
                    .padding(horizontal = 16.dp)
                    .testTag("ntp_made_in_india_pill"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.home_tagline_india),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = subPillText,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun SearchPill(
    isIncognito: Boolean,
    currentSearchEngine: com.bansify.browser.data.SearchEngine = com.bansify.browser.data.SearchEngine.GOOGLE,
    onSelectSearchEngine: (com.bansify.browser.data.SearchEngine) -> Unit = {},
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val surface = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val pillBorder = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.24f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val micBadgeBg = if (isDark) BansifyTokens.DarkContainerHigh else BansifyTokens.LightContainerHigh

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(surface)
            .border(1.dp, pillBorder, RoundedCornerShape(28.dp))
            .clickable {
                BansifyFeedback.click()
                onSearchClick()
            }
            .testTag("ntp_search_bar")
            .padding(start = 10.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.bansify.browser.ui.components.QuickSearchEngineBadgePicker(
            currentEngine = currentSearchEngine,
            onSelectEngine = onSelectSearchEngine,
            isIncognito = isIncognito,
            testTag = "ntp_search_engine_picker"
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (isIncognito) {
                stringResource(R.string.home_search_incognito)
            } else {
                "Search ${currentSearchEngine.displayName} or type URL"
            },
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(micBadgeBg)
                .clickable {
                    BansifyFeedback.click()
                    onVoiceSearchClick()
                }
                .testTag("ntp_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = stringResource(R.string.cd_voice_search),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/**
 * Single horizontal row of 6 quick-action icons below the search bar, styled with the exact
 * same 12-petal scallop flower background ([buildScallop12Path]) and pastel colors as the top
 * header flower buttons:
 * 1. Bookmarks, 2. Reading List, 3. History, 4. Downloads, 5. Safe Browsing, 6. Incognito.
 */
@Composable
internal fun QuickActionIconRow(
    onOpenBookmarks: () -> Unit,
    onOpenReadingList: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenSafeBrowsing: () -> Unit,
    onNewIncognitoTabClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val actions = listOf(
        QuickAction(
            icon = Icons.Filled.BookmarkBorder,
            pastel = BansifyPastelPalette.Peach,
            contentDescription = stringResource(R.string.bookmarks),
            testTag = "ntp_bookmarks_tile",
            onClick = onOpenBookmarks
        ),
        QuickAction(
            icon = Icons.Outlined.MenuBook,
            pastel = BansifyPastelPalette.Purple,
            contentDescription = stringResource(R.string.reading_list_title),
            testTag = "ntp_reading_list_tile",
            onClick = onOpenReadingList
        ),
        QuickAction(
            icon = Icons.Outlined.History,
            pastel = BansifyPastelPalette.Mint,
            contentDescription = stringResource(R.string.history),
            testTag = "ntp_history_tile",
            onClick = onOpenHistory
        ),
        QuickAction(
            icon = Icons.Outlined.Download,
            pastel = BansifyPastelPalette.Blue,
            contentDescription = stringResource(R.string.downloads),
            testTag = "ntp_downloads_tile",
            onClick = onOpenDownloads
        ),
        QuickAction(
            icon = Icons.Outlined.Shield,
            pastel = BansifyPastelPalette.Cyan,
            contentDescription = stringResource(R.string.home_quick_action_safe_browsing),
            testTag = "ntp_safe_browsing_tile",
            onClick = onOpenSafeBrowsing
        ),
        QuickAction(
            isIncognitoIcon = true,
            pastel = BansifyPastelPalette.Rose,
            contentDescription = stringResource(R.string.incognito_label),
            testTag = "ntp_incognito_tile",
            onClick = onNewIncognitoTabClick
        )
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .testTag("ntp_quick_action_icon_row"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        actions.forEach { action ->
            val fill = if (isDark) {
                BansifyTokens.DarkContainerHighest
            } else {
                action.pastel.container.copy(alpha = 0.86f)
            }
            val stroke = if (isDark) {
                action.pastel.container.copy(alpha = 0.28f)
            } else {
                action.pastel.onContainer.copy(alpha = 0.14f)
            }
            val iconTint = if (isDark) {
                action.pastel.container
            } else {
                action.pastel.onContainer
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable {
                        BansifyFeedback.click()
                        action.onClick()
                    }
                    .testTag(action.testTag),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(this.size)
                    drawPath(path = flowerPath, color = fill)
                    drawPath(
                        path = flowerPath,
                        color = stroke,
                        style = Stroke(width = 1.15.dp.toPx())
                    )
                }
                if (action.isIncognitoIcon) {
                    IncognitoIcon(
                        size = 21.dp,
                        tint = iconTint
                    )
                } else if (action.icon != null) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = action.contentDescription,
                        tint = iconTint,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }
    }
}

/**
 * Most visited sites rendered as a single horizontally scrollable row ([LazyRow]) —
 * never two rows or a wrapping grid. Mail lives in the top header, so only non-Mail services
 * and shortcuts appear here.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MostVisitedSingleRow(
    shortcuts: List<ShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onOpenService: (ServiceId) -> Unit = {},
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val serviceEntries = remember { ServiceId.entries.filter { it != ServiceId.MAIL } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ntp_most_visited_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.home_most_visited),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.home_add_shortcut),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAddClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(4.dp))

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ntp_most_visited_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(
                items = serviceEntries,
                key = { service -> "service_${service.name}" }
            ) { service ->
                val pastel = service.pastel()
                val tileBorder = if (isDark) {
                    pastel.container.copy(alpha = 0.25f)
                } else {
                    pastel.onContainer.copy(alpha = 0.14f)
                }
                val iconTint = if (isDark) pastel.container else pastel.onContainer

                Column(
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            BansifyFeedback.click()
                            onOpenService(service)
                        }
                        .testTag("ntp_service_${service.name.lowercase()}_tile")
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (isDark) {
                                    BansifyTokens.DarkContainerHighest
                                } else {
                                    pastel.container.copy(alpha = 0.65f)
                                }
                            )
                            .border(1.dp, tileBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = service.icon(),
                            contentDescription = stringResource(service.labelRes()),
                            tint = iconTint,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(service.labelRes()),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            items(
                items = shortcuts,
                key = { shortcut -> "shortcut_${shortcut.id}" }
            ) { shortcut ->
                val label = shortcut.title.ifBlank { shortcut.url.hostLabel() }
                Column(
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { onOpenUrl(shortcut.url) },
                            onLongClick = { onEditShortcut(shortcut) }
                        )
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        SiteAvatar(
                            title = label,
                            url = shortcut.url,
                            accentColor = shortcut.accentColor,
                            size = 44.dp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = label,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            item(key = "shortcut_add_tile") {
                Column(
                    modifier = Modifier
                        .width(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onAddClick)
                        .testTag("ntp_add_shortcut_tile")
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.home_add_shortcut),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.home_add_shortcut),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Second horizontally scrollable row ([LazyRow]) of recently opened tabs, each rendered as a
 * compact card showing a tab preview thumbnail (reusing [TabPreviewComponents.kt]) plus the tab title.
 * Completely hidden when [recentTabs] is empty.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RecentTabsPreviewRow(
    recentTabs: List<BrowserTab>,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit
) {
    if (recentTabs.isEmpty()) return

    val isDark = LocalIsDarkBrowserTheme.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ntp_recent_tabs_section")
    ) {
        Text(
            text = stringResource(R.string.home_recent_tabs),
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )

        Spacer(Modifier.height(4.dp))

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ntp_recent_tabs_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(
                items = recentTabs,
                key = { tab -> "recent_tab_${tab.id}" }
            ) { tab ->
                RecentTabPreviewCard(
                    tab = tab,
                    isDark = isDark,
                    onClick = { onSelectTab(tab.id) },
                    onClose = { onCloseTab(tab.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentTabPreviewCard(
    tab: BrowserTab,
    isDark: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val cardShape = RoundedCornerShape(18.dp)
    val pastel = remember(tab.id, tab.url) {
        bansifyPastelPairForKey(tab.url.ifBlank { tab.id })
    }
    val borderColor = if (isDark) {
        pastel.container.copy(alpha = 0.22f)
    } else {
        pastel.onContainer.copy(alpha = 0.14f)
    }
    val displayTitle = remember(tab.title, tab.url) {
        tab.title.ifBlank { tab.url.hostLabel() }
    }

    Box {
        Surface(
            shape = cardShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .width(136.dp)
                .clip(cardShape)
                .border(1.dp, borderColor, cardShape)
                .combinedClickable(
                    onClick = {
                        BansifyFeedback.click()
                        onClick()
                    },
                    onLongClick = {
                        BansifyFeedback.selection()
                        showMenu = true
                    }
                )
                .testTag("ntp_recent_tab_${tab.id}")
        ) {
            Column {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .padding(start = 6.dp, end = 6.dp, top = 6.dp)
                        .clip(RoundedCornerShape(13.dp))
                ) {
                    val bitmap = remember(tab.thumbnail) {
                        tab.thumbnail?.takeIf { !it.isRecycled }?.asImageBitmap()
                    }
                    when {
                        bitmap != null -> {
                            Image(
                                bitmap = bitmap,
                                contentDescription = displayTitle,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        tab.isNewTab -> {
                            NewTabPageCardPreview(
                                isIncognito = tab.isIncognito,
                                isDark = isDark
                            )
                        }
                        else -> {
                            NeutralPagePreviewPlaceholder(
                                pastel = pastel,
                                isDark = isDark
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SiteAvatar(
                        title = displayTitle,
                        url = tab.url,
                        favicon = tab.favicon,
                        size = 18.dp
                    )
                    Text(
                        text = displayTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        DropdownMenu(
            expanded = showMenu,
            onDismissRequest = { showMenu = false }
        ) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.cd_close_tab)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = null
                    )
                },
                onClick = {
                    showMenu = false
                    onClose()
                }
            )
        }
    }
}

internal fun String.hostLabel(): String =
    removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').ifBlank { this }

internal fun String.initial(): String =
    hostLabel().take(1).uppercase().ifBlank { "?" }
