package com.bansify.browser.ui.screens

import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.screens.settings.drawSearchBarFluidArt
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.launch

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
 * Chrome-style centered hero header placed between the top header bar and the search bar:
 * - Primary title: **"Bansify Browser"** in uniform size and crisp Chrome-style white (`Color.White` in dark/incognito).
 * - Subtitle tagline: **"Made In India ❤️ Made For World"** as clean plain text directly underneath (no pill).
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
    val titleColor = if (isDark || isIncognito) {
        Color.White
    } else {
        BansifyTokens.LightOnSurface
    }
    val taglineColor = if (isDark || isIncognito) {
        Color.White.copy(alpha = 0.78f)
    } else {
        BansifyTokens.LightOnSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 18.dp, bottom = 14.dp)
            .testTag("ntp_brand_big_pill"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Bansify Browser",
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 34.sp,
            letterSpacing = (-0.9).sp,
            color = titleColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Made In India ❤️ Made For World",
            fontFamily = PlusJakartaSansFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.5.sp,
            letterSpacing = 0.3.sp,
            color = taglineColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.testTag("ntp_made_in_india_pill")
        )
    }
}

/**
 * Search Bar Row at the top of the Home Page, sized at `44.dp` height and aligned 1:1
 * with the `44.dp` header icons above it (`HomeTopStatusBar`):
 * - Left (outside pill): Search Engine Flower Button (`44.dp`, `ntp_search_engine_picker`)
 * - Center (`weight(1f)`): Sleek `44.dp` Search Bar Pill with magnifying glass search icon + `"Search"` prompt
 * - Right (outside pill): Microphone Flower Button (`44.dp`, `ntp_mic_button`)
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
    val isSimple = LocalIsSimpleTheme.current
    val surface = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val pillBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.26f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.14f)
    }
    val searchIconTint = when {
        isIncognito -> Color(0xFFC2C0FF)
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> BansifyTokens.DarkPrimary
        else -> BansifyTokens.LightPrimary
    }
    val micPastel = BansifyPastelPalette.Purple
    val micFill = when {
        isIncognito -> Color(0xFF3A3846)
        isSimple -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> BansifyTokens.DarkContainerHighest
        else -> micPastel.container.copy(alpha = 0.85f)
    }
    val micStroke = when {
        isIncognito -> Color.White.copy(alpha = 0.16f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> micPastel.container.copy(alpha = 0.28f)
        else -> micPastel.onContainer.copy(alpha = 0.14f)
    }
    val micTint = when {
        isIncognito -> Color(0xFFC2C0FF)
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> micPastel.container
        else -> micPastel.onContainer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Left (outside pill): 44.dp Search Engine Button matching header icons
        com.bansify.browser.ui.components.FlowerSearchEnginePickerButton(
            currentEngine = currentSearchEngine,
            onSelectEngine = onSelectSearchEngine,
            size = 44.dp,
            isIncognito = isIncognito,
            testTag = "ntp_search_engine_picker"
        )

        // Center: Sleek 44.dp Search Bar Pill matching the 44.dp flanking icons
        Row(
            modifier = Modifier
                .weight(1f)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(surface)
                .border(1.dp, pillBorder, RoundedCornerShape(22.dp))
                .then(
                    if (isSimple || isIncognito) {
                        Modifier
                    } else {
                        Modifier.drawBehind { drawSearchBarFluidArt(isDark = isDark) }
                    }
                )
                .clickable {
                    BansifyFeedback.click()
                    onSearchClick()
                }
                .testTag("ntp_search_bar")
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = searchIconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = if (isIncognito) {
                    stringResource(R.string.home_search_incognito)
                } else {
                    "Search"
                },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Right (outside pill): 44.dp Mic Button matching header icons
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .then(
                    if (isSimple) {
                        Modifier
                            .background(micFill, CircleShape)
                            .border(1.dp, micStroke, CircleShape)
                    } else {
                        Modifier
                    }
                )
                .clickable {
                    BansifyFeedback.click()
                    onVoiceSearchClick()
                }
                .testTag("ntp_mic_button"),
            contentAlignment = Alignment.Center
        ) {
            if (!isSimple) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val flowerPath = buildScallop12Path(this.size)
                    drawPath(path = flowerPath, color = micFill)
                    drawPath(
                        path = flowerPath,
                        color = micStroke,
                        style = Stroke(width = 1.1.dp.toPx())
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.Mic,
                contentDescription = stringResource(R.string.cd_voice_search),
                tint = micTint,
                modifier = Modifier.size(20.dp)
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
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.20f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant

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
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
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
                }
            )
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
                val fill = when {
                    isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
                    isDark -> BansifyTokens.DarkContainerHighest
                    else -> action.pastel.container.copy(alpha = 0.85f)
                }
                val stroke = if (isDark) {
                    action.pastel.container.copy(alpha = 0.28f)
                } else {
                    action.pastel.onContainer.copy(alpha = 0.14f)
                }
                val iconTint = when {
                    isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
                    isDark -> action.pastel.container
                    else -> action.pastel.onContainer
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
                        modifier = Modifier
                            .size(42.dp)
                            .then(if (isSimple) Modifier.clip(CircleShape).background(fill) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!isSimple) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val flowerPath = buildScallop12Path(this.size)
                                drawPath(path = flowerPath, color = fill)
                                drawPath(
                                    path = flowerPath,
                                    color = stroke,
                                    style = Stroke(width = 1.1.dp.toPx())
                                )
                            }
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
 * Bansify Apps Dock Card placed below Quick Shortcuts, with NO section heading above it.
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
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.20f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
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
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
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
                }
            )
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
                val fill = when {
                    isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
                    isDark -> BansifyTokens.DarkContainerHighest
                    else -> pastel.container.copy(alpha = 0.85f)
                }
                val stroke = if (isDark) {
                    pastel.container.copy(alpha = 0.28f)
                } else {
                    pastel.onContainer.copy(alpha = 0.14f)
                }
                val iconTint = when {
                    isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
                    isDark -> pastel.container
                    else -> pastel.onContainer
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
                        modifier = Modifier
                            .size(42.dp)
                            .then(if (isSimple) Modifier.clip(CircleShape).background(fill) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!isSimple) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val flowerPath = buildScallop12Path(this.size)
                                drawPath(path = flowerPath, color = fill)
                                drawPath(
                                    path = flowerPath,
                                    color = stroke,
                                    style = Stroke(width = 1.1.dp.toPx())
                                )
                            }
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
            val filesFill = when {
                isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
                isDark -> BansifyTokens.DarkContainerHighest
                else -> filesPastel.container.copy(alpha = 0.85f)
            }
            val filesStroke = if (isDark) {
                filesPastel.container.copy(alpha = 0.28f)
            } else {
                filesPastel.onContainer.copy(alpha = 0.14f)
            }
            val filesTint = when {
                isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
                isDark -> filesPastel.container
                else -> filesPastel.onContainer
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
                    modifier = Modifier
                        .size(42.dp)
                        .then(if (isSimple) Modifier.clip(CircleShape).background(filesFill) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isSimple) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flowerPath = buildScallop12Path(this.size)
                            drawPath(path = flowerPath, color = filesFill)
                            drawPath(
                                path = flowerPath,
                                color = filesStroke,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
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
 * Website Shortcuts Dock Card placed FIRST directly below the Search Bar:
 * - Fixed at a maximum of 3 rows per page (5 columns per row = 15 tiles per page, including `+ Add`).
 * - When total items exceed 3 rows (>15 tiles), automatically enables horizontal sliding via
 *   [HorizontalPager] with centered animated dot indicators at the bottom of the card.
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
    val isSimple = LocalIsSimpleTheme.current
    val accent = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val cardContainer = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.20f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.10f)
    }
    val labelColor = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val activeDotColor = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val inactiveDotColor = if (isSimple) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    } else if (isDark) {
        BansifyTokens.DarkOnSurfaceVariant.copy(alpha = 0.35f)
    } else {
        BansifyTokens.LightOnSurfaceVariant.copy(alpha = 0.30f)
    }
    val dockShape = RoundedCornerShape(24.dp)

    val columnsPerRow = 5
    val maxRowsPerPage = 3
    val itemsPerPage = columnsPerRow * maxRowsPerPage // 15 tiles per page (3 rows x 5 columns)

    // All ShortcutEntity items first, followed by null representing the "+ Add" tile
    val allItems: List<ShortcutEntity?> = remember(shortcuts) {
        buildList {
            addAll(shortcuts)
            add(null)
        }
    }
    val pages: List<List<ShortcutEntity?>> = remember(allItems) {
        allItems.chunked(itemsPerPage).ifEmpty { listOf(listOf(null)) }
    }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { pages.size })
    val coroutineScope = rememberCoroutineScope()

    Surface(
        shape = dockShape,
        color = cardContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(dockShape)
            .border(1.dp, cardBorder, dockShape)
            .then(
                if (isSimple) {
                    Modifier
                } else {
                    Modifier.drawBehind {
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
                }
            )
            .testTag("ntp_most_visited_section")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 14.dp)
                .testTag("ntp_most_visited_row"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (pages.size <= 1) {
                ShortcutPageGrid(
                    pageItems = pages.first(),
                    columnsPerRow = columnsPerRow,
                    fixedRows = maxRowsPerPage,
                    isDark = isDark,
                    accent = accent,
                    labelColor = labelColor,
                    onOpenUrl = onOpenUrl,
                    onAddClick = onAddClick,
                    onEditShortcut = onEditShortcut
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(232.dp)
                        .testTag("ntp_shortcuts_pager"),
                    verticalAlignment = Alignment.Top
                ) { pageIndex ->
                    ShortcutPageGrid(
                        pageItems = pages[pageIndex],
                        columnsPerRow = columnsPerRow,
                        fixedRows = maxRowsPerPage,
                        isDark = isDark,
                        accent = accent,
                        labelColor = labelColor,
                        onOpenUrl = onOpenUrl,
                        onAddClick = onAddClick,
                        onEditShortcut = onEditShortcut
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Centered animated dot indicators when shortcuts span multiple 3-row pages
                Row(
                    modifier = Modifier
                        .testTag("ntp_shortcuts_pager_dots")
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(pages.size) { index ->
                        val isSelected = pagerState.currentPage == index
                        val dotWidth by animateDpAsState(
                            targetValue = if (isSelected) 20.dp else 7.dp,
                            label = "shortcut_page_dot_width"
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
                                .testTag("ntp_shortcut_page_dot_$index")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutPageGrid(
    pageItems: List<ShortcutEntity?>,
    columnsPerRow: Int,
    fixedRows: Int,
    isDark: Boolean,
    accent: Color,
    labelColor: Color,
    onOpenUrl: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit
) {
    val rows = remember(pageItems, columnsPerRow) {
        pageItems.chunked(columnsPerRow)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        for (rowIndex in 0 until fixedRows) {
            val rowItems = rows.getOrNull(rowIndex).orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (rowItems.isEmpty()) {
                    Spacer(modifier = Modifier.fillMaxSize())
                } else {
                    rowItems.forEach { shortcut ->
                        if (shortcut == null) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onAddClick)
                                    .padding(vertical = 2.dp)
                                    .testTag("ntp_add_shortcut_tile"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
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
                                    lineHeight = 14.sp,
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
                                    .height(68.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .combinedClickable(
                                        onClick = { onOpenUrl(shortcut.url) },
                                        onLongClick = { onEditShortcut(shortcut) }
                                    )
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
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
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = labelColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    val emptySlots = columnsPerRow - rowItems.size
                    repeat(emptySlots) {
                        Spacer(modifier = Modifier.weight(1f))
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
