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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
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
 * Compact Horizontal Brand Banner Card matching the size and shape of the dock cards below it:
 * - Left side: Circular Bansify Browser Icon
 * - Right side: Expressive "Bansify Browser" title and "Made in India" tagline underneath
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

    val cardContainer = if (isIncognito) {
        Color(0xFF211F2A)
    } else if (isDark) {
        BansifyTokens.DarkContainer
    } else {
        BansifyTokens.LightContainer
    }
    val cardBorder = if (isIncognito) {
        Color.White.copy(alpha = 0.14f)
    } else if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.22f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val badgeBg = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        pastel.container.copy(alpha = 0.72f)
    }
    val badgeBorder = if (isDark) {
        pastel.container.copy(alpha = 0.28f)
    } else {
        pastel.onContainer.copy(alpha = 0.14f)
    }
    val badgeText = if (isDark) {
        pastel.container
    } else {
        pastel.onContainer
    }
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
                    BansifyTokens.CardPurple.copy(alpha = 0.08f)
                } else {
                    BansifyTokens.CardPurple.copy(alpha = 0.45f)
                }
                drawPath(
                    path = buildWaveRibbonPath(
                        width = size.width,
                        height = size.height,
                        startXRatio = 0.36f,
                        crestRatio = 0.26f
                    ),
                    color = waveColor
                )
                val rightBloom = buildPolarFlowerPath(
                    cx = size.width - 20.dp.toPx(),
                    cy = size.height * 0.50f,
                    baseRadius = 26.dp.toPx(),
                    amplitude = 4.2.dp.toPx(),
                    petals = 12,
                    phaseRad = 0.22f
                )
                drawPath(
                    path = rightBloom,
                    color = if (isDark) companion.container.copy(alpha = 0.10f) else companion.container.copy(alpha = 0.50f)
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Circular Bansify Browser Logo Icon
            Surface(
                shape = CircleShape,
                color = if (isIncognito) Color(0xFF2E2B3C) else Color.White,
                shadowElevation = 4.dp,
                modifier = Modifier
                    .size(50.dp)
                    .border(1.2.dp, cardBorder, CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (isIncognito) Color(0xFF2E2B3C) else Color.White),
                    contentAlignment = Alignment.Center
                ) {
                    if (isIncognito) {
                        IncognitoIcon(
                            size = 26.dp,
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

            Spacer(Modifier.width(14.dp))

            // Right: "Bansify Browser" title + "Made in India" tagline
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isIncognito) {
                    Text(
                        text = stringResource(R.string.incognito_label),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = if (isDark) Color(0xFFC2C0FF) else Color(0xFF4B46C8),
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
                            append("Bansify ")
                        }
                        withStyle(
                            SpanStyle(
                                color = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        ) {
                            append("Browser")
                        }
                    }

                    Text(
                        text = brandTitle,
                        fontSize = 21.sp,
                        letterSpacing = (-0.5).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("ntp_brand_big_pill")
                    )
                }

                Row(
                    modifier = Modifier
                        .height(22.dp)
                        .clip(BansifyTokens.FullShape)
                        .background(badgeBg, BansifyTokens.FullShape)
                        .border(0.9.dp, badgeBorder, BansifyTokens.FullShape)
                        .padding(horizontal = 10.dp)
                        .testTag("ntp_made_in_india_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(badgeText)
                    )
                    Text(
                        text = stringResource(R.string.home_tagline_india).uppercase(),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                        color = badgeText,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Full-width Search Bar Pill with:
 * - Left (inside pill): [com.bansify.browser.ui.components.QuickSearchEngineBadgePicker] showing
 *   the active search engine's multi-color vector logo + dropdown arrow
 * - Center (inside pill): Search prompt (no redundant magnifying glass search icon)
 * - Right (inside pill): Voice search Mic button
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
    val micBadgeBg = if (isIncognito) {
        Color(0xFF3A3846)
    } else if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.78f)
    }
    val micTint = if (isIncognito) {
        Color(0xFFC2C0FF)
    } else if (isDark) {
        BansifyPastelPalette.Purple.container
    } else {
        BansifyPastelPalette.Purple.onContainer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(27.dp))
            .background(surface)
            .border(1.dp, pillBorder, RoundedCornerShape(27.dp))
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
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            ),
            color = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant,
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
                tint = micTint,
                modifier = Modifier.size(19.dp)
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
 * Most visited sites rendered inside the same Expressive Horizontal Dock Card style as
 * [QuickActionIconRow] with NO section heading above the card:
 * - Very FIRST item inside the row is the `+ Add` button (`ntp_add_shortcut_tile`)
 * - Followed by the shortcuts (by default: Google, GitHub, YouTube, Bansify)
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
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("ntp_most_visited_row"),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. First option inside the Most Visited row: "+ Add" button
            item(key = "shortcut_add_tile") {
                val addPastel = BansifyPastelPalette.Purple
                val fill = if (isDark) {
                    BansifyTokens.DarkContainerHighest
                } else {
                    addPastel.container.copy(alpha = 0.85f)
                }
                val stroke = if (isDark) {
                    addPastel.container.copy(alpha = 0.28f)
                } else {
                    addPastel.onContainer.copy(alpha = 0.14f)
                }

                Column(
                    modifier = Modifier
                        .width(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onAddClick)
                        .padding(vertical = 2.dp)
                        .testTag("ntp_add_shortcut_tile"),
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
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.home_add_shortcut),
                            tint = accent,
                            modifier = Modifier.size(19.dp)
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
            }

            // 2. Followed by the shortcuts (Google, GitHub, YouTube, Bansify)
            items(
                items = shortcuts,
                key = { shortcut -> "shortcut_${shortcut.id}" }
            ) { shortcut ->
                val rawLabel = shortcut.title.ifBlank { shortcut.url.hostLabel() }
                val shortLabel = rawLabel.firstWordLabel()
                val itemPastel = remember(shortcut.url) {
                    bansifyPastelPairForKey(shortcut.url.ifBlank { rawLabel })
                }
                val flowerFill = if (isDark) {
                    BansifyTokens.DarkContainerHighest
                } else {
                    itemPastel.container.copy(alpha = 0.85f)
                }
                val flowerStroke = if (isDark) {
                    itemPastel.container.copy(alpha = 0.28f)
                } else {
                    itemPastel.onContainer.copy(alpha = 0.14f)
                }

                Column(
                    modifier = Modifier
                        .width(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .combinedClickable(
                            onClick = { onOpenUrl(shortcut.url) },
                            onLongClick = { onEditShortcut(shortcut) }
                        )
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier.size(42.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flowerPath = buildScallop12Path(this.size)
                            drawPath(path = flowerPath, color = flowerFill)
                            drawPath(
                                path = flowerPath,
                                color = flowerStroke,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                        SiteAvatar(
                            title = rawLabel,
                            url = shortcut.url,
                            accentColor = shortcut.accentColor,
                            size = 26.dp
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
    }
}

/**
 * Open / Recent Tabs row at the bottom of the Home Page, rendered inside the same consistent
 * Expressive Horizontal Dock Card as the rows above with NO section heading:
 * - Each tab shows only its flower-badged icon + the first word of its title underneath.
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
    val cardContainer = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = if (isDark) {
        BansifyTokens.CardPurple.copy(alpha = 0.20f)
    } else {
        BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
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
                    BansifyTokens.CardPeach.copy(alpha = 0.07f)
                } else {
                    BansifyTokens.CardPeach.copy(alpha = 0.38f)
                }
                drawPath(
                    path = buildWaveRibbonPath(
                        width = size.width,
                        height = size.height,
                        startXRatio = 0.45f,
                        crestRatio = 0.28f
                    ),
                    color = waveColor
                )
            }
            .testTag("ntp_recent_tabs_section")
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("ntp_recent_tabs_row"),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(
                items = recentTabs,
                key = { _, tab -> "recent_tab_${tab.id}" }
            ) { index, tab ->
                RecentTabIconTile(
                    tab = tab,
                    cardIndex = index,
                    isDark = isDark,
                    labelColor = labelColor,
                    onClick = { onSelectTab(tab.id) },
                    onClose = { onCloseTab(tab.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentTabIconTile(
    tab: BrowserTab,
    cardIndex: Int,
    isDark: Boolean,
    labelColor: Color,
    onClick: () -> Unit,
    onClose: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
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
    val flowerFill = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        cardPastel.container.copy(alpha = 0.85f)
    }
    val flowerStroke = if (isDark) {
        cardPastel.container.copy(alpha = 0.28f)
    } else {
        cardPastel.onContainer.copy(alpha = 0.14f)
    }
    val iconTint = if (isDark) {
        cardPastel.container
    } else {
        cardPastel.onContainer
    }
    val rawTitle = remember(tab.title, tab.url, defaultTabTitle) {
        tab.title.ifBlank {
            if (tab.isNewTab) defaultTabTitle else tab.url.hostLabel()
        }
    }
    val firstWord = remember(rawTitle) { rawTitle.firstWordLabel() }

    Box {
        Column(
            modifier = Modifier
                .width(54.dp)
                .clip(RoundedCornerShape(14.dp))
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
                .padding(vertical = 2.dp)
                .testTag("ntp_recent_tab_${tab.id}"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(42.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(this.size)
                    drawPath(path = flowerPath, color = flowerFill)
                    drawPath(
                        path = flowerPath,
                        color = flowerStroke,
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                }
                when {
                    tab.isIncognito && tab.isNewTab -> {
                        IncognitoIcon(size = 19.dp, tint = iconTint)
                    }
                    tab.isNewTab -> {
                        NewTabHeaderBadge(
                            pastel = cardPastel,
                            isDark = isDark,
                            size = 26.dp
                        )
                    }
                    else -> {
                        SiteAvatar(
                            title = rawTitle,
                            url = tab.url,
                            favicon = tab.favicon,
                            size = 26.dp
                        )
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = firstWord,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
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
