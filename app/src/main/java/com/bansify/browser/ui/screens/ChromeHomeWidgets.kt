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
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Search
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
import com.bansify.browser.ui.screens.settings.drawSearchBarFluidArt
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

internal data class QuickAction(
    val icon: ImageVector? = null,
    val isIncognitoIcon: Boolean = false,
    val shortLabel: String,
    val pastel: BansifyPastelPair,
    val contentDescription: String,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
internal fun Wordmark(
    isIncognito: Boolean,
    currentSearchEngine: com.bansify.browser.data.SearchEngine = com.bansify.browser.data.SearchEngine.GOOGLE,
    onSelectSearchEngine: (com.bansify.browser.data.SearchEngine) -> Unit = {},
    onVoiceSearchClick: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val badgeBg = if (isDark) {
        BansifyTokens.DarkContainerHigh
    } else {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.72f)
    }
    val badgeBorder = if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.28f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.14f)
    }
    val badgeText = if (isDark) {
        BansifyPastelPalette.Purple.container
    } else {
        BansifyPastelPalette.Purple.onContainer
    }
    val pillSurface = if (isIncognito) {
        Color(0xFF23212D)
    } else if (isDark) {
        BansifyTokens.DarkContainer
    } else {
        BansifyTokens.LightContainer
    }
    val pillBorder = if (isIncognito) {
        Color.White.copy(alpha = 0.14f)
    } else if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.26f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.14f)
    }
    val micFlowerFill = if (isIncognito) {
        Color(0xFF2D2B38)
    } else if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.86f)
    }
    val micFlowerStroke = if (isIncognito) {
        Color.White.copy(alpha = 0.18f)
    } else if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.32f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.16f)
    }
    val micTint = if (isIncognito) {
        Color(0xFFC2C0FF)
    } else if (isDark) {
        BansifyPastelPalette.Purple.container
    } else {
        BansifyPastelPalette.Purple.onContainer
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!isIncognito) {
            // Subtle editorial "Made in India" badge pill above the brand pill row
            Row(
                modifier = Modifier
                    .height(24.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(badgeBg, BansifyTokens.FullShape)
                    .border(0.9.dp, badgeBorder, BansifyTokens.FullShape)
                    .padding(horizontal = 12.dp)
                    .testTag("ntp_made_in_india_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.5.dp)
                        .clip(CircleShape)
                        .background(badgeText)
                )
                Text(
                    text = stringResource(R.string.home_tagline_india).uppercase(),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = badgeText,
                    maxLines = 1
                )
            }

            Spacer(Modifier.height(8.dp))
        }

        // Main Hero Row:
        // [Left: 12-petal Flower Search Engine Switcher with real vector logo]
        // [Center: "Bansify Browser" in a Search-Bar-Style Pill]
        // [Right: 12-petal Flower Mic Button]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.bansify.browser.ui.components.FlowerSearchEnginePickerButton(
                currentEngine = currentSearchEngine,
                onSelectEngine = onSelectSearchEngine,
                size = 52.dp,
                isIncognito = isIncognito,
                testTag = "ntp_search_engine_picker"
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(pillSurface)
                    .border(1.dp, pillBorder, RoundedCornerShape(26.dp))
                    .drawBehind {
                        if (!isIncognito) {
                            drawSearchBarFluidArt(isDark = isDark)
                        }
                    }
                    .padding(horizontal = 14.dp)
                    .testTag("ntp_brand_big_pill"),
                contentAlignment = Alignment.Center
            ) {
                if (isIncognito) {
                    Text(
                        text = stringResource(R.string.incognito_label),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = if (isDark) Color(0xFFC2C0FF) else Color(0xFF4B46C8),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    val brandTitle = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                color = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append("Bansify ")
                        }
                        withStyle(
                            SpanStyle(
                                color = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        ) {
                            append("Browser")
                        }
                    }

                    Text(
                        text = brandTitle,
                        fontSize = 20.5.sp,
                        letterSpacing = (-0.5).sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .clickable {
                        BansifyFeedback.click()
                        onVoiceSearchClick()
                    }
                    .testTag("ntp_mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(this.size)
                    drawPath(path = flowerPath, color = micFlowerFill)
                    drawPath(
                        path = flowerPath,
                        color = micFlowerStroke,
                        style = Stroke(width = 1.15.dp.toPx())
                    )
                }
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.cd_voice_search),
                    tint = micTint,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Suppress("UNUSED_PARAMETER")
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
        BansifyTokens.CardPurple.copy(alpha = 0.26f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.14f)
    }
    val searchBadgeBg = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.72f)
    }
    val searchIconTint = if (isDark) {
        BansifyPastelPalette.Purple.container
    } else {
        BansifyPastelPalette.Purple.onContainer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(surface)
            .border(1.dp, pillBorder, RoundedCornerShape(26.dp))
            .drawBehind {
                if (!isIncognito) {
                    drawSearchBarFluidArt(isDark = isDark)
                }
            }
            .clickable {
                BansifyFeedback.click()
                onSearchClick()
            }
            .testTag("ntp_search_bar")
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(searchBadgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = androidx.compose.material.icons.Icons.Outlined.Search,
                contentDescription = null,
                tint = searchIconTint,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = if (isIncognito) {
                stringResource(R.string.home_search_incognito)
            } else {
                "Search ${currentSearchEngine.displayName} or type URL"
            },
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Expressive Quick-Action Dock Card housing the 6 signature flower-badged quick actions:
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
    val cardContainer = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.20f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val actions = listOf(
        QuickAction(
            icon = Icons.Filled.BookmarkBorder,
            shortLabel = "Saved",
            pastel = BansifyPastelPalette.Peach,
            contentDescription = stringResource(R.string.bookmarks),
            testTag = "ntp_bookmarks_tile",
            onClick = onOpenBookmarks
        ),
        QuickAction(
            icon = Icons.Outlined.MenuBook,
            shortLabel = "Reading",
            pastel = BansifyPastelPalette.Purple,
            contentDescription = stringResource(R.string.reading_list_title),
            testTag = "ntp_reading_list_tile",
            onClick = onOpenReadingList
        ),
        QuickAction(
            icon = Icons.Outlined.History,
            shortLabel = "History",
            pastel = BansifyPastelPalette.Mint,
            contentDescription = stringResource(R.string.history),
            testTag = "ntp_history_tile",
            onClick = onOpenHistory
        ),
        QuickAction(
            icon = Icons.Outlined.Download,
            shortLabel = "Files",
            pastel = BansifyPastelPalette.Blue,
            contentDescription = stringResource(R.string.downloads),
            testTag = "ntp_downloads_tile",
            onClick = onOpenDownloads
        ),
        QuickAction(
            icon = Icons.Outlined.Shield,
            shortLabel = "Safety",
            pastel = BansifyPastelPalette.Cyan,
            contentDescription = stringResource(R.string.home_quick_action_safe_browsing),
            testTag = "ntp_safe_browsing_tile",
            onClick = onOpenSafeBrowsing
        ),
        QuickAction(
            isIncognitoIcon = true,
            shortLabel = "Private",
            pastel = BansifyPastelPalette.Rose,
            contentDescription = stringResource(R.string.incognito_label),
            testTag = "ntp_incognito_tile",
            onClick = onNewIncognitoTabClick
        )
    )

    val dockShape = RoundedCornerShape(24.dp)
    Surface(
        shape = dockShape,
        color = cardContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .drawBehind {
                val waveColor = if (isDark) {
                    BansifyTokens.CardPurple.copy(alpha = 0.07f)
                } else {
                    BansifyTokens.CardPurple.copy(alpha = 0.42f)
                }
                drawPath(
                    path = buildWaveRibbonPath(
                        width = size.width,
                        height = size.height,
                        startXRatio = 0.48f,
                        crestRatio = 0.28f
                    ),
                    color = waveColor
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp)
                .testTag("ntp_quick_action_icon_row"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            actions.forEach { action ->
                val fill = if (isDark) {
                    BansifyTokens.DarkContainerHighest
                } else {
                    action.pastel.container.copy(alpha = 0.85f)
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

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            BansifyFeedback.click()
                            action.onClick()
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag(action.testTag),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flowerPath = buildScallop12Path(this.size)
                            drawPath(path = flowerPath, color = fill)
                            drawPath(
                                path = flowerPath,
                                color = stroke,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                        if (action.isIncognitoIcon) {
                            IncognitoIcon(
                                size = 19.dp,
                                tint = iconTint
                            )
                        } else if (action.icon != null) {
                            Icon(
                                imageVector = action.icon,
                                contentDescription = action.contentDescription,
                                tint = iconTint,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = action.shortLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Most visited sites rendered as a single horizontally scrollable row ([LazyRow]) of
 * rounded-square speed-dial cards matching the Settings design language.
 */
@Suppress("UNUSED_PARAMETER")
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
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val cardContainer = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.18f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.09f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ntp_most_visited_section")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.home_most_visited).uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = accent
            )
            Text(
                text = "+ " + stringResource(R.string.home_add_shortcut),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAddClick)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        Spacer(Modifier.height(6.dp))

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ntp_most_visited_row"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(
                items = shortcuts,
                key = { shortcut -> "shortcut_${shortcut.id}" }
            ) { shortcut ->
                val label = shortcut.title.ifBlank { shortcut.url.hostLabel() }
                val tileShape = RoundedCornerShape(20.dp)
                Surface(
                    shape = tileShape,
                    color = cardContainer,
                    modifier = Modifier
                        .width(76.dp)
                        .clip(tileShape)
                        .border(1.dp, cardBorder, tileShape)
                        .combinedClickable(
                            onClick = { onOpenUrl(shortcut.url) },
                            onLongClick = { onEditShortcut(shortcut) }
                        )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        SiteAvatar(
                            title = label,
                            url = shortcut.url,
                            accentColor = shortcut.accentColor,
                            size = 42.dp
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = label,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            item(key = "shortcut_add_tile") {
                val tileShape = RoundedCornerShape(20.dp)
                Surface(
                    shape = tileShape,
                    color = cardContainer,
                    modifier = Modifier
                        .width(76.dp)
                        .clip(tileShape)
                        .border(1.dp, cardBorder, tileShape)
                        .clickable(onClick = onAddClick)
                        .testTag("ntp_add_shortcut_tile")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isDark) {
                                        BansifyTokens.DarkContainerHighest
                                    } else {
                                        BansifyPastelPalette.Purple.container.copy(alpha = 0.72f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.home_add_shortcut),
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = stringResource(R.string.home_add_shortcut),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

/**
 * 2×2 Expressive Bento Grid for the 4 Bansify Workspace apps (Mail, Drive, Accounts, Notes),
 * styled with [BansifyTokens.BadgeShape] icon badges and subtle corner floral artwork matching Settings.
 */
@Composable
internal fun BansifyWorkspaceSuiteSection(
    onOpenService: (ServiceId) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val cardContainer = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

    val pairs = remember {
        listOf(
            listOf(ServiceId.MAIL, ServiceId.DRIVE),
            listOf(ServiceId.ACCOUNTS, ServiceId.NOTES)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = stringResource(R.string.service_apps_section).uppercase(),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            color = accent,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
        )

        Spacer(Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pairs.forEach { rowServices ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowServices.forEach { service ->
                        val pastel = service.pastel()
                        val border = if (isDark) {
                            pastel.container.copy(alpha = 0.22f)
                        } else {
                            pastel.onContainer.copy(alpha = 0.10f)
                        }
                        val badgeBg = if (isDark) {
                            pastel.container.copy(alpha = 0.18f)
                        } else {
                            pastel.container
                        }
                        val badgeFg = if (isDark) {
                            pastel.container
                        } else {
                            pastel.onContainer
                        }
                        val cardShape = RoundedCornerShape(20.dp)

                        Surface(
                            shape = cardShape,
                            color = cardContainer,
                            modifier = Modifier
                                .weight(1f)
                                .clip(cardShape)
                                .border(1.dp, border, cardShape)
                                .drawBehind {
                                    val bloomColor = if (isDark) {
                                        pastel.container.copy(alpha = 0.09f)
                                    } else {
                                        pastel.container.copy(alpha = 0.50f)
                                    }
                                    val flower = buildPolarFlowerPath(
                                        cx = size.width - 14.dp.toPx(),
                                        cy = size.height - 12.dp.toPx(),
                                        baseRadius = 18.dp.toPx(),
                                        amplitude = 3.2.dp.toPx(),
                                        petals = 10,
                                        phaseRad = 0.3f
                                    )
                                    drawPath(path = flower, color = bloomColor)
                                }
                                .clickable {
                                    BansifyFeedback.click()
                                    onOpenService(service)
                                }
                                .testTag("ntp_service_${service.name.lowercase()}_tile")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(BansifyTokens.BadgeShape)
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = service.icon(),
                                        contentDescription = stringResource(service.labelRes()),
                                        tint = badgeFg,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(service.labelRes()),
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = service.url.hostLabel(),
                                        fontSize = 11.sp,
                                        color = onVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Outlined.ChevronRight,
                                    contentDescription = null,
                                    tint = onVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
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
    val accent = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ntp_recent_tabs_section")
    ) {
        Text(
            text = stringResource(R.string.home_recent_tabs).uppercase(),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            color = accent,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp)
        )

        Spacer(Modifier.height(6.dp))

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
    val cardShape = RoundedCornerShape(20.dp)
    val cardContainer = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val pastel = remember(tab.id, tab.url) {
        bansifyPastelPairForKey(tab.url.ifBlank { tab.id })
    }
    val borderColor = if (isDark) {
        pastel.container.copy(alpha = 0.22f)
    } else {
        pastel.onContainer.copy(alpha = 0.12f)
    }
    val displayTitle = remember(tab.title, tab.url) {
        tab.title.ifBlank { tab.url.hostLabel() }
    }

    Box {
        Surface(
            shape = cardShape,
            color = cardContainer,
            modifier = Modifier
                .width(142.dp)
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
                        .height(94.dp)
                        .padding(start = 6.dp, end = 6.dp, top = 6.dp)
                        .clip(RoundedCornerShape(14.dp))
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
                        color = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface,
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
