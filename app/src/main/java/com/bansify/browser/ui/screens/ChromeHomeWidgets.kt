package com.bansify.browser.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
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
 * Spacious Flagship Hero Brand Card:
 * - Multi-layered pastel background canvas (soft diagonal wash + dual wave ribbons + corner polar flower blooms)
 * - Top Centered Dual-Emblem Lockup: 58.dp rounded-square Bansify Browser Icon paired with 58.dp rounded-square
 *   official Bansify Parent Logo via an expressive capsule connector
 * - Center: Large, bold "BANSIFY BROWSER" title across the full card width
 * - Bottom: Centered "MADE IN INDIA" badge pill with tricolor accent dots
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
    val pastel = BansifyPastelPalette.Purple
    val companion = companionPastelPair(pastel)
    val mintPastel = BansifyPastelPalette.Mint

    val cardContainer = if (isIncognito) {
        Color(0xFF211F2A)
    } else if (isDark) {
        BansifyTokens.DarkContainer
    } else {
        BansifyTokens.LightContainer
    }
    val cardBorder = if (isIncognito) {
        Color.White.copy(alpha = 0.16f)
    } else if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.28f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.14f)
    }
    val badgeBg = if (isIncognito) {
        Color(0xFF2E2B3C)
    } else if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        pastel.container.copy(alpha = 0.78f)
    }
    val badgeBorder = if (isIncognito) {
        Color.White.copy(alpha = 0.18f)
    } else if (isDark) {
        pastel.container.copy(alpha = 0.32f)
    } else {
        pastel.onContainer.copy(alpha = 0.16f)
    }
    val badgeText = if (isIncognito) {
        Color(0xFFD6D3FF)
    } else if (isDark) {
        pastel.container
    } else {
        pastel.onContainer
    }
    val heroShape = RoundedCornerShape(28.dp)

    Surface(
        shape = heroShape,
        color = cardContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(heroShape)
            .border(1.2.dp, cardBorder, heroShape)
            .drawBehind {
                if (!isIncognito) {
                    val washStart = if (isDark) {
                        BansifyTokens.CardPurple.copy(alpha = 0.12f)
                    } else {
                        BansifyTokens.CardPurple.copy(alpha = 0.34f)
                    }
                    val washEnd = if (isDark) {
                        mintPastel.container.copy(alpha = 0.08f)
                    } else {
                        mintPastel.container.copy(alpha = 0.28f)
                    }
                    drawRect(
                        brush = Brush.linearGradient(
                            colors = listOf(washStart, Color.Transparent, washEnd)
                        )
                    )
                }

                val waveColor = if (isDark) {
                    BansifyTokens.CardPurple.copy(alpha = 0.10f)
                } else {
                    BansifyTokens.CardPurple.copy(alpha = 0.48f)
                }
                drawPath(
                    path = buildWaveRibbonPath(
                        width = size.width,
                        height = size.height,
                        startXRatio = 0.22f,
                        crestRatio = 0.34f
                    ),
                    color = waveColor
                )

                val topLeftBloom = buildPolarFlowerPath(
                    cx = 28.dp.toPx(),
                    cy = 28.dp.toPx(),
                    baseRadius = 34.dp.toPx(),
                    amplitude = 5.dp.toPx(),
                    petals = 12,
                    phaseRad = 0.15f
                )
                drawPath(
                    path = topLeftBloom,
                    color = if (isDark) {
                        pastel.container.copy(alpha = 0.10f)
                    } else {
                        pastel.container.copy(alpha = 0.45f)
                    }
                )

                val bottomRightBloom = buildPolarFlowerPath(
                    cx = size.width - 26.dp.toPx(),
                    cy = size.height - 26.dp.toPx(),
                    baseRadius = 38.dp.toPx(),
                    amplitude = 5.5.dp.toPx(),
                    petals = 12,
                    phaseRad = 0.28f
                )
                drawPath(
                    path = bottomRightBloom,
                    color = if (isDark) {
                        companion.container.copy(alpha = 0.12f)
                    } else {
                        companion.container.copy(alpha = 0.52f)
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Tier 1: Centered Dual-Emblem Lockup (Bansify Browser Logo + Capsule Connector + Bansify Parent Brand Logo)
            val logoCornerShape = RoundedCornerShape(18.dp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                // Left Emblem: Bansify Browser App Logo (58.dp rounded-square)
                Surface(
                    shape = logoCornerShape,
                    color = if (isIncognito) Color(0xFF2E2B3C) else Color.White,
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .size(58.dp)
                        .border(1.2.dp, cardBorder, logoCornerShape)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(logoCornerShape)
                            .background(if (isIncognito) Color(0xFF2E2B3C) else Color.White),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isIncognito) {
                            IncognitoIcon(
                                size = 30.dp,
                                tint = Color(0xFFC2C0FF)
                            )
                        } else {
                            Image(
                                painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                                contentDescription = stringResource(R.string.app_name),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(1.36f)
                            )
                        }
                    }
                }

                // Center Emblem Connector Pill
                Row(
                    modifier = Modifier
                        .padding(horizontal = 12.dp)
                        .height(24.dp)
                        .clip(BansifyTokens.FullShape)
                        .background(badgeBg.copy(alpha = 0.85f), BansifyTokens.FullShape)
                        .border(0.9.dp, badgeBorder, BansifyTokens.FullShape)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(badgeText.copy(alpha = 0.75f))
                    )
                    Box(
                        modifier = Modifier
                            .width(12.dp)
                            .height(2.dp)
                            .clip(BansifyTokens.FullShape)
                            .background(badgeText.copy(alpha = 0.45f))
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF0095FF))
                    )
                }

                // Right Emblem: Bansify Parent Brand Logo (58.dp rounded-square)
                Surface(
                    shape = logoCornerShape,
                    color = Color(0xFF0095FF),
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .size(58.dp)
                        .border(1.2.dp, cardBorder, logoCornerShape)
                        .testTag("ntp_bansify_parent_logo")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.bansify_logo),
                        contentDescription = "Bansify",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(logoCornerShape)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Tier 2: Full-width Centered Brand Title ("BANSIFY BROWSER")
            if (isIncognito) {
                Text(
                    text = stringResource(R.string.incognito_label).uppercase(),
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = if (isDark) Color(0xFFC2C0FF) else Color(0xFF4B46C8),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ntp_brand_big_pill")
                )
            } else {
                val brandTitle = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface,
                            fontWeight = FontWeight.ExtraBold
                        )
                    ) {
                        append("BANSIFY ")
                    }
                    withStyle(
                        SpanStyle(
                            color = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary,
                            fontWeight = FontWeight.ExtraBold
                        )
                    ) {
                        append("BROWSER")
                    }
                }

                Text(
                    text = brandTitle,
                    fontSize = 22.sp,
                    letterSpacing = 0.9.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("ntp_brand_big_pill")
                )
            }

            Spacer(Modifier.height(8.dp))

            // Tier 3: Centered "MADE IN INDIA" Tagline Badge Pill
            Row(
                modifier = Modifier
                    .height(26.dp)
                    .clip(BansifyTokens.FullShape)
                    .background(badgeBg, BansifyTokens.FullShape)
                    .border(1.dp, badgeBorder, BansifyTokens.FullShape)
                    .padding(horizontal = 14.dp)
                    .testTag("ntp_made_in_india_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF9933))
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(badgeText)
                    )
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF138808))
                    )
                }
                Text(
                    text = stringResource(R.string.home_tagline_india).uppercase(),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    color = badgeText,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Search Bar Row with:
 * - Left (outside the search bar pill): [com.bansify.browser.ui.components.FlowerSearchEnginePickerButton]
 *   showing the active search engine's multi-color vector logo (`ntp_search_engine_picker`).
 * - Center (`weight(1f)`): Search Bar Pill with magnifying glass search icon + concise
 *   `"Search <Engine>"` prompt (no `"or type URL"` suffix).
 * - Right (outside the search bar pill): Voice search Mic button (`ntp_mic_button`).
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

        // Center: Search Bar Pill with Search Icon inside on the left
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
                    "Search ${currentSearchEngine.displayName}"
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
    // null represents the "+ Add" tile at index 0, followed by all ShortcutEntity items
    val allItems: List<ShortcutEntity?> = remember(shortcuts) {
        buildList {
            add(null)
            addAll(shortcuts)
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
