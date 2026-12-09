package com.bansify.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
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
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.bansifyPastelPairForKey
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.companionPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.screens.settings.drawSearchBarFluidArt
import com.bansify.browser.ui.theme.IncognitoBackground
import com.bansify.browser.ui.theme.IncognitoSurface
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

/**
 * 16:9 Swipeable Hero Banner Carousel placed right below the Search Bar with 3 hero slides
 * (featuring the new main hero banner in front) and a centered 3-dot indicator below:
 * 1. Bansify Browser Dual-Emblem Main Hero (`R.drawable.home_hero_main`)
 * 2. Bansify Browser 3D Aurora Hero (`R.drawable.home_hero_aurora`)
 * 3. Bansify Browser Flagship Preview (`R.drawable.home_banner_browser`)
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun Wordmark(
    isIncognito: Boolean,
    currentSearchEngine: com.bansify.browser.data.SearchEngine = com.bansify.browser.data.SearchEngine.GOOGLE,
    onSelectSearchEngine: (com.bansify.browser.data.SearchEngine) -> Unit = {},
    onVoiceSearchClick: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val bannerImages = remember {
        listOf(
            R.drawable.home_hero_main,
            R.drawable.home_hero_aurora,
            R.drawable.home_banner_browser
        )
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { bannerImages.size })
    val coroutineScope = rememberCoroutineScope()

    val cardBorder = if (isIncognito) {
        Color.White.copy(alpha = 0.16f)
    } else if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.28f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.14f)
    }
    val activeDotColor = if (isIncognito) {
        Color(0xFFC2C0FF)
    } else if (isDark) {
        BansifyTokens.DarkPrimary
    } else {
        BansifyTokens.LightPrimary
    }
    val inactiveDotColor = if (isIncognito) {
        Color.White.copy(alpha = 0.28f)
    } else if (isDark) {
        BansifyTokens.DarkOnSurfaceVariant.copy(alpha = 0.35f)
    } else {
        BansifyTokens.LightOnSurfaceVariant.copy(alpha = 0.30f)
    }
    val heroShape = RoundedCornerShape(24.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("ntp_brand_big_pill"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = heroShape,
            color = Color(0xFF0B111E),
            shadowElevation = 3.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(heroShape)
                .border(1.1.dp, cardBorder, heroShape)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("ntp_banner_pager")
            ) { page ->
                Image(
                    painter = painterResource(id = bannerImages[page]),
                    contentDescription = stringResource(R.string.app_name),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(heroShape)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // Centered 3-dot page indicator below the 16:9 banner
        Row(
            modifier = Modifier
                .testTag("ntp_made_in_india_pill")
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(bannerImages.size) { index ->
                val isSelected = pagerState.currentPage == index
                val dotWidth by animateDpAsState(
                    targetValue = if (isSelected) 20.dp else 7.dp,
                    label = "banner_dot_width"
                )
                Box(
                    modifier = Modifier
                        .width(dotWidth)
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) activeDotColor else inactiveDotColor)
                        .clickable {
                            BansifyFeedback.click()
                            coroutineScope.launch {
                                pagerState.animateScrollToPage(index)
                            }
                        }
                        .testTag("ntp_banner_dot_$index")
                )
            }
        }
    }
}

/**
 * Search Bar Row at the top of the Home Page:
 * - Left (outside pill): Search Engine Flower Button (`ntp_search_engine_picker`)
 * - Center (`weight(1f)`): Search Bar Pill with magnifying glass search icon + `"Search"` prompt
 * - Right (outside pill): Microphone Flower Button (`ntp_mic_button`)
 */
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
    val searchIconTint = if (isIncognito) {
        Color(0xFFC2C0FF)
    } else if (isDark) {
        BansifyTokens.DarkPrimary
    } else {
        BansifyTokens.LightPrimary
    }
    val micPastel = BansifyPastelPalette.Purple
    val micFill = if (isIncognito) {
        Color(0xFF3A3846)
    } else if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        micPastel.container.copy(alpha = 0.85f)
    }
    val micStroke = if (isIncognito) {
        Color.White.copy(alpha = 0.16f)
    } else if (isDark) {
        micPastel.container.copy(alpha = 0.28f)
    } else {
        micPastel.onContainer.copy(alpha = 0.14f)
    }
    val micTint = if (isIncognito) {
        Color(0xFFC2C0FF)
    } else if (isDark) {
        micPastel.container
    } else {
        micPastel.onContainer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left (outside pill): Search Engine Flower Button (Google, DuckDuckGo, Bing, etc.)
        com.bansify.browser.ui.components.FlowerSearchEnginePickerButton(
            currentEngine = currentSearchEngine,
            onSelectEngine = onSelectSearchEngine,
            size = 52.dp,
            isIncognito = isIncognito,
            testTag = "ntp_search_engine_picker"
        )

        // Center: Search Bar Pill with Search Icon inside on the left and concise "Search" label
        Row(
            modifier = Modifier
                .weight(1f)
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
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = searchIconTint,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (isIncognito) {
                    stringResource(R.string.home_search_incognito)
                } else {
                    "Search"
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

        // Right (outside pill): Mic Flower Button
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
                drawPath(path = flowerPath, color = micFill)
                drawPath(
                    path = flowerPath,
                    color = micStroke,
                    style = Stroke(width = 1.1.dp.toPx())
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

/**
 * Expressive Quick-Action Dock Card housing the 6 signature flower-badged quick actions:
 * 1. Saved (Bookmarks), 2. Reading, 3. History, 4. Downloads, 5. Safety, 6. Private.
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
            icon = Icons.AutoMirrored.Outlined.MenuBook,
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
            shortLabel = "Downloads",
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
 * Bansify Apps Dock Card placed right below Quick Shortcuts, with NO section heading above it.
 * Houses the 6 Bansify apps in a single horizontal row matching [QuickActionIconRow]:
 * 1. Mail (`mail.bansify.com`)
 * 2. Drive (`drive.bansify.com`)
 * 3. Accounts (`accounts.bansify.com`)
 * 4. Notes (`notes.bansify.com`)
 * 5. Pay (`pay.bansify.com`)
 * 6. Files (File Manager)
 */
@Composable
internal fun BansifyWorkspaceSuiteSection(
    onOpenService: (ServiceId) -> Unit,
    onOpenFiles: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val cardContainer = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.20f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val dockShape = RoundedCornerShape(24.dp)

    val services = remember {
        listOf(
            ServiceId.MAIL,
            ServiceId.DRIVE,
            ServiceId.ACCOUNTS,
            ServiceId.NOTES,
            ServiceId.PAY
        )
    }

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
                    BansifyTokens.CardMint.copy(alpha = 0.07f)
                } else {
                    BansifyTokens.CardMint.copy(alpha = 0.38f)
                }
                drawPath(
                    path = buildWaveRibbonPath(
                        width = size.width,
                        height = size.height,
                        startXRatio = 0.42f,
                        crestRatio = 0.26f
                    ),
                    color = waveColor
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            services.forEach { service ->
                val pastel = service.pastel()
                val fill = if (isDark) {
                    BansifyTokens.DarkContainerHighest
                } else {
                    pastel.container.copy(alpha = 0.85f)
                }
                val stroke = if (isDark) {
                    pastel.container.copy(alpha = 0.28f)
                } else {
                    pastel.onContainer.copy(alpha = 0.14f)
                }
                val iconTint = if (isDark) {
                    pastel.container
                } else {
                    pastel.onContainer
                }

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            BansifyFeedback.click()
                            onOpenService(service)
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                        .testTag("ntp_service_${service.name.lowercase()}_tile"),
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
                        Icon(
                            imageVector = service.icon(),
                            contentDescription = stringResource(service.labelRes()),
                            tint = iconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = stringResource(service.labelRes()),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // 6th item: Files (File Manager)
            val filesPastel = BansifyPastelPalette.Rose
            val filesFill = if (isDark) {
                BansifyTokens.DarkContainerHighest
            } else {
                filesPastel.container.copy(alpha = 0.85f)
            }
            val filesStroke = if (isDark) {
                filesPastel.container.copy(alpha = 0.28f)
            } else {
                filesPastel.onContainer.copy(alpha = 0.14f)
            }
            val filesTint = if (isDark) {
                filesPastel.container
            } else {
                filesPastel.onContainer
            }

            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        BansifyFeedback.click()
                        onOpenFiles()
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                    .testTag("ntp_service_files_tile"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier.size(42.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val flowerPath = buildScallop12Path(this.size)
                        drawPath(path = flowerPath, color = filesFill)
                        drawPath(
                            path = flowerPath,
                            color = filesStroke,
                            style = Stroke(width = 1.1.dp.toPx())
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = stringResource(R.string.service_files),
                        tint = filesTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = stringResource(R.string.service_files),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = labelColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

/**
 * Most visited / popular sites rendered inside a multi-row wrapping Expressive Dock Card:
 * - Once a row of 5 items fills up, subsequent shortcuts automatically wrap onto the next row below
 *   inside the card instead of scrolling horizontally.
 * - Very FIRST item inside the grid is the `+ Add` button (`ntp_add_shortcut_tile`), followed by
 *   all user & default popular shortcuts.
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
        BansifyTokens.CardPurple.copy(alpha = 0.20f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val dockShape = RoundedCornerShape(24.dp)

    val columnsPerRow = 5
    // All ShortcutEntity items first, followed by null representing the "+ Add" tile at the very end
    val allItems: List<ShortcutEntity?> = remember(shortcuts) {
        buildList {
            addAll(shortcuts)
            add(null)
        }
    }
    val rows: List<List<ShortcutEntity?>> = remember(allItems) {
        allItems.chunked(columnsPerRow)
    }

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
                    BansifyTokens.CardBlue.copy(alpha = 0.07f)
                } else {
                    BansifyTokens.CardBlue.copy(alpha = 0.38f)
                }
                drawPath(
                    path = buildWaveRibbonPath(
                        width = size.width,
                        height = size.height,
                        startXRatio = 0.35f,
                        crestRatio = 0.30f
                    ),
                    color = waveColor
                )
            }
            .testTag("ntp_most_visited_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp)
                .testTag("ntp_most_visited_row"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    rowItems.forEach { shortcut ->
                        if (shortcut == null) {
                            // First slot: "+ Add" shortcut button
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onAddClick)
                                    .padding(vertical = 2.dp)
                                    .testTag("ntp_add_shortcut_tile"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = if (isDark) 0.16f else 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.home_add_shortcut),
                                        tint = accent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = stringResource(R.string.home_add_shortcut).firstWordLabel(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = labelColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            val rawLabel = shortcut.title.ifBlank { shortcut.url.hostLabel() }
                            val shortLabel = rawLabel.firstWordLabel()

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .combinedClickable(
                                        onClick = { onOpenUrl(shortcut.url) },
                                        onLongClick = { onEditShortcut(shortcut) }
                                    )
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SiteAvatar(
                                        title = rawLabel,
                                        url = shortcut.url,
                                        accentColor = shortcut.accentColor,
                                        size = 38.dp
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    text = shortLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = labelColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    // Fill remaining columns in the last row so items stay aligned to the 5-column grid
                    val emptySlots = columnsPerRow - rowItems.size
                    repeat(emptySlots) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

internal data class BansifyDiscoverFeedItem(
    val id: String,
    val imageRes: Int,
    val category: String,
    val badge: String,
    val title: String,
    val description: String,
    val onClick: () -> Unit
)

/**
 * Chrome Discover / News-style vertical feed placed right below the website shortcuts card.
 * Showcases all 5 official Bansify 16:9 feature & announcement cards with a publisher row,
 * bold article headline, and rich description underneath each banner image.
 */
@Composable
internal fun BansifyDiscoverFeedSection(
    onOpenUrl: (String) -> Unit,
    onOpenService: (ServiceId) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val cardContainer = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.22f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val titleColor = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val bodyColor = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val accentColor = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val badgeBg = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.75f)
    }

    val feedItems = remember(onOpenUrl, onOpenService) {
        listOf(
            BansifyDiscoverFeedItem(
                id = "browser_next_gen",
                imageRes = R.drawable.home_banner_browser,
                category = "Flagship Release",
                badge = "Made in India",
                title = "Bansify Browser: The Next-Gen Browser Built in India, for India",
                description = "Experience a faster, smarter, and seamless web experience with built-in privacy protection, expressive Material design, and deep integration across the Bansify ecosystem.",
                onClick = { onOpenUrl("https://bansify.com") }
            ),
            BansifyDiscoverFeedItem(
                id = "bansify_mail",
                imageRes = R.drawable.home_banner_mail,
                category = "Bansify Ecosystem",
                badge = "Encrypted",
                title = "Bansify Mail: India's Secure & End-to-End Encrypted Email System",
                description = "Upgrade to a zero-spam smart inbox with lightning-fast delivery, end-to-end encryption, and multi-language Indian support crafted for privacy-first communication.",
                onClick = { onOpenService(ServiceId.MAIL) }
            ),
            BansifyDiscoverFeedItem(
                id = "launch_offer_free",
                imageRes = R.drawable.home_banner_offer,
                category = "Limited-Time Offer",
                badge = "₹0 Free",
                title = "All Is Free for Now: Unlock Lifetime Pro Access & Verified Blue Tick at ₹0",
                description = "Early users get unlimited cloud storage, a verified Blue Tick on Bansify accounts, and lifetime Pro membership benefits at zero rupees with no hidden charges.",
                onClick = { onOpenService(ServiceId.ACCOUNTS) }
            ),
            BansifyDiscoverFeedItem(
                id = "building_fast_updates",
                imageRes = R.drawable.home_banner_updates,
                category = "Rapid Engineering",
                badge = "5–10x Daily",
                title = "Building Fast for You: 5 to 10 Daily Updates & Non-Stop New Features",
                description = "Our developers push 5–10 live updates every day to bring you instant speed boosts, audio upgrades, and fresh interface polish. Thank you for your support as we craft India's browser!",
                onClick = { onOpenUrl("https://bansify.com") }
            ),
            BansifyDiscoverFeedItem(
                id = "help_us_improve",
                imageRes = R.drawable.home_banner_feedback,
                category = "Community & Support",
                badge = "1–3 Days Fix",
                title = "Help Us Improve Bansify: Report Bugs & Get Fixes Within 1 to 3 Days",
                description = "Found a bug or have a feature idea? Submit a report via Menu > Help & Feedback with optional screenshots and our team will resolve it within 24 to 72 hours.",
                onClick = { onOpenUrl("https://bansify.com") }
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("ntp_discover_feed_section"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        feedItems.forEach { item ->
            val cardShape = RoundedCornerShape(24.dp)
            Surface(
                shape = cardShape,
                color = cardContainer,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .border(1.dp, cardBorder, cardShape)
                    .clickable {
                        BansifyFeedback.click()
                        item.onClick()
                    }
                    .testTag("ntp_discover_card_${item.id}")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Top 16:9 Discover Article Image
                    Image(
                        painter = painterResource(id = item.imageRes),
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                    )

                    // Bottom Article Metadata, Headline & Description
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.bansify_logo),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                )
                                Text(
                                    text = "Bansify • ${item.category}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .clip(BansifyTokens.FullShape)
                                    .background(badgeBg, BansifyTokens.FullShape)
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = item.badge,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        Text(
                            text = item.title,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 21.sp,
                            color = titleColor
                        )

                        Spacer(Modifier.height(6.dp))

                        Text(
                            text = item.description,
                            fontSize = 13.sp,
                            lineHeight = 18.5.sp,
                            color = bodyColor
                        )

                        Spacer(Modifier.height(10.dp))

                        // Subtle normal-styled pill at the bottom of the description: "Image by Bansify AI"
                        Box(
                            modifier = Modifier
                                .clip(BansifyTokens.FullShape)
                                .background(
                                    color = if (isDark) {
                                        BansifyTokens.DarkContainerHigh
                                    } else {
                                        BansifyTokens.LightSurfaceContainerLow
                                    },
                                    shape = BansifyTokens.FullShape
                                )
                                .border(
                                    width = 0.8.dp,
                                    color = cardBorder,
                                    shape = BansifyTokens.FullShape
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("ntp_discover_ai_pill_${item.id}")
                        ) {
                            Text(
                                text = "Image by Bansify AI",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Normal,
                                color = bodyColor
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Open / Recent Tabs row at the bottom of the Home Page, rendering each tab using the exact same
 * Tab Switcher Grid Card preview design (`[Favicon] [Title] [×]` header + full live portrait page
 * screenshot or expressive preview surface) with NO section heading above the row.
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

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ntp_recent_tabs_section"),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        itemsIndexed(
            items = recentTabs,
            key = { _, tab -> "recent_tab_${tab.id}" }
        ) { index, tab ->
            HomeTabPreviewCard(
                tab = tab,
                cardIndex = index,
                isDark = isDark,
                onClick = { onSelectTab(tab.id) },
                onClose = { onCloseTab(tab.id) }
            )
        }
    }
}

@Composable
private fun HomeTabPreviewCard(
    tab: BrowserTab,
    cardIndex: Int,
    isDark: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit
) {
    val defaultTabTitle = if (tab.isIncognito) {
        stringResource(R.string.new_incognito_tab)
    } else {
        stringResource(R.string.new_tab)
    }

    val cardPastel: BansifyPastelPair = remember(tab.id, tab.url, cardIndex) {
        if (tab.isNewTab) {
            bansifyPastelPair(cardIndex)
        } else {
            bansifyPastelPairForKey(tab.url.ifBlank { tab.id })
        }
    }
    val companionPastel = remember(cardPastel) { companionPastelPair(cardPastel) }
    val groupAccent = tab.groupColor?.let { Color(it) }

    val expressiveCardBg = when {
        tab.isIncognito -> IncognitoSurface
        isDark -> lerp(BansifyTokens.DarkContainerHigh, cardPastel.container, 0.15f)
        else -> lerp(BansifyTokens.LightContainer, cardPastel.container, 0.52f)
    }

    val headerTextColor = when {
        tab.isIncognito -> Color(0xFFF3F2F8)
        isDark -> BansifyTokens.DarkOnSurface
        else -> cardPastel.onContainer
    }
    val headerIconTint = when {
        tab.isIncognito -> Color(0xFFBDB9CD)
        isDark -> cardPastel.container
        else -> cardPastel.onContainer.copy(alpha = 0.82f)
    }

    val borderStroke = when {
        groupAccent != null -> BorderStroke(1.5.dp, groupAccent.copy(alpha = 0.75f))
        isDark -> BorderStroke(1.dp, cardPastel.container.copy(alpha = 0.24f))
        else -> BorderStroke(1.dp, cardPastel.onContainer.copy(alpha = 0.14f))
    }

    val rawTitle = remember(tab.title, tab.url, defaultTabTitle) {
        tab.title.ifBlank {
            if (tab.isNewTab) defaultTabTitle else tab.url.hostLabel()
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = expressiveCardBg),
        border = borderStroke,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
        modifier = Modifier
            .width(164.dp)
            .height(220.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable {
                BansifyFeedback.click()
                onClick()
            }
            .testTag("ntp_recent_tab_${tab.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val waveAlpha = if (isDark) 0.12f else 0.35f
                    val flowerAlpha = if (isDark) 0.14f else 0.42f
                    drawPath(
                        path = buildWaveRibbonPath(
                            width = size.width,
                            height = 46.dp.toPx(),
                            startXRatio = 0.25f,
                            crestRatio = 0.35f
                        ),
                        color = companionPastel.container.copy(alpha = waveAlpha)
                    )
                    drawPath(
                        path = buildPolarFlowerPath(
                            cx = size.width - 20.dp.toPx(),
                            cy = 21.dp.toPx(),
                            baseRadius = 16.dp.toPx(),
                            amplitude = 2.8.dp.toPx(),
                            petals = 12,
                            phaseRad = 0.2f
                        ),
                        color = cardPastel.container.copy(alpha = flowerAlpha)
                    )
                }
        ) {
            // Card Header: [Favicon] [Single-line Title] [× Close Button] — matching TabGridCard 1:1
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(start = 10.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when {
                    tab.isIncognito && tab.isNewTab -> {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(cardPastel.container.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            IncognitoIcon(size = 15.dp, tint = headerTextColor)
                        }
                    }
                    tab.isNewTab -> {
                        NewTabHeaderBadge(
                            pastel = cardPastel,
                            isDark = isDark,
                            size = 24.dp
                        )
                    }
                    else -> {
                        SiteAvatar(
                            title = rawTitle,
                            url = tab.url,
                            favicon = tab.favicon,
                            size = 24.dp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = rawTitle,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = headerTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(4.dp))

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable {
                            BansifyFeedback.click()
                            onClose()
                        }
                        .testTag("ntp_recent_tab_close_${tab.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_close_tab),
                        tint = headerIconTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (!tab.groupName.isNullOrBlank()) {
                val badgeColor = Color(tab.groupColor ?: 0xFF8AB4F8L)
                Row(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .padding(bottom = 4.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeColor.copy(alpha = 0.24f))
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
                        color = headerTextColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val innerPreviewBg = when {
                tab.isIncognito -> IncognitoBackground
                isDark -> BansifyTokens.DarkBackground
                else -> Color.White
            }
            val innerBorderColor = if (isDark) {
                cardPastel.container.copy(alpha = 0.18f)
            } else {
                cardPastel.onContainer.copy(alpha = 0.10f)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 6.dp, end = 6.dp, bottom = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(innerPreviewBg)
                    .border(1.dp, innerBorderColor, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.TopCenter
            ) {
                val thumb = remember(tab.thumbnail) { tab.thumbnail?.asImageBitmap() }
                when {
                    tab.isNewTab -> {
                        NewTabPageCardPreview(
                            isIncognito = tab.isIncognito,
                            isDark = isDark
                        )
                    }
                    thumb != null -> {
                        Image(
                            bitmap = thumb,
                            contentDescription = rawTitle,
                            contentScale = ContentScale.FillWidth,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    else -> {
                        NeutralPagePreviewPlaceholder(
                            pastel = cardPastel,
                            isDark = isDark
                        )
                    }
                }
            }
        }
    }
}

internal fun String.hostLabel(): String =
    removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').ifBlank { this }

internal fun String.initial(): String =
    hostLabel().take(1).uppercase().ifBlank { "?" }

/**
 * Extracts only the clean first word of a site or tab title so every icon tile in the dock cards
 * displays a consistent single-word label.
 */
internal fun String.firstWordLabel(): String {
    val clean = trim()
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
    val token = clean.split(Regex("[\\s|\\-–—:•/._]+")).firstOrNull { it.isNotBlank() }.orEmpty()
    return token.ifBlank { clean.take(8) }
}
