package com.bansify.browser.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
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
import androidx.compose.ui.graphics.Color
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
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.EmbeddedSearchEnginePickerButton
import com.bansify.browser.ui.components.IncognitoIcon
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.PlusJakartaSansFontFamily
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Editorial Home Brand Hero:
 * - Normal mode: Sculpted bold **"Bansify"** wordmark with signature theme accent period
 *   (monochrome in Simple theme) and clean **"Made in India · Made for the World"** tagline.
 * - Incognito mode: Focused concentric dark privacy emblem with **"Private Mode"** headline.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun Wordmark(
    isIncognito: Boolean,
    currentSearchEngine: SearchEngine = SearchEngine.GOOGLE,
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onVoiceSearchClick: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val primaryAccent = MaterialTheme.colorScheme.primary
    val titleColor = if (isDark || isIncognito) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onBackground
    }
    val taglineColor = if (isIncognito) {
        Color.White.copy(alpha = 0.68f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isDark) 0.78f else 0.82f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 24.dp)
            .testTag("ntp_brand_big_pill"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isIncognito) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(1.dp, Color(0xFFC2C0FF).copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFC2C0FF).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    IncognitoIcon(
                        size = 28.dp,
                        tint = Color(0xFFE6E4FF)
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.incognito_label),
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                letterSpacing = (-0.8).sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "History, cookies & site data won't stay on device",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 13.sp,
                color = taglineColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                modifier = Modifier.testTag("ntp_made_in_india_pill")
            )
        } else {
            val brandText = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        fontFamily = PlusJakartaSansFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = titleColor
                    )
                ) {
                    append("Bansify")
                }
                if (!isSimple) {
                    withStyle(
                        SpanStyle(
                            fontFamily = PlusJakartaSansFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = primaryAccent
                        )
                    ) {
                        append(".")
                    }
                }
            }

            Text(
                text = brandText,
                fontSize = 42.sp,
                letterSpacing = (-1.4).sp,
                lineHeight = 46.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Made in India · Made for the World",
                fontFamily = PlusJakartaSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
                letterSpacing = 0.35.sp,
                color = taglineColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.testTag("ntp_made_in_india_pill")
            )
        }
    }
}

/**
 * Compact interactive telemetry & quick-mode capsule strip beneath the Hero:
 * - Left capsule: Live Bansify Shield status (real blocked count + data saved), taps to Blocking settings.
 * - Right capsule: One-tap Private/Incognito tab launcher.
 */
@Composable
internal fun HomeStatusPillsRow(
    adBlockEnabled: Boolean,
    adBlockedCount: Long,
    adBlockedBytesSaved: Long,
    onShieldClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val primary = MaterialTheme.colorScheme.primary

    val shieldBg = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
        adBlockEnabled && isDark -> primary.copy(alpha = 0.14f)
        adBlockEnabled -> primary.copy(alpha = 0.10f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val shieldBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
        adBlockEnabled -> primary.copy(alpha = if (isDark) 0.30f else 0.22f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }
    val shieldIconTint = when {
        !adBlockEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isSimple -> MaterialTheme.colorScheme.onSurface
        else -> primary
    }

    val shieldLabel = remember(adBlockEnabled, adBlockedCount, adBlockedBytesSaved) {
        when {
            !adBlockEnabled -> "Shield off"
            adBlockedCount > 0L && adBlockedBytesSaved >= 1024L ->
                "${formatCompactCount(adBlockedCount)} blocked · ${formatCompactBytes(adBlockedBytesSaved)}"
            adBlockedCount > 0L ->
                "${formatCompactCount(adBlockedCount)} trackers blocked"
            else -> "Shield active"
        }
    }

    val privateBg = if (isSimple) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.85f else 0.92f)
    }
    val privateBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.65f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(CircleShape)
                .background(shieldBg)
                .border(0.8.dp, shieldBorder, CircleShape)
                .clickable {
                    BansifyFeedback.click()
                    onShieldClick()
                }
                .testTag("ntp_shield_pill")
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Shield,
                contentDescription = null,
                tint = shieldIconTint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = shieldLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(CircleShape)
                .background(privateBg)
                .border(0.8.dp, privateBorder, CircleShape)
                .clickable {
                    BansifyFeedback.click()
                    onNewIncognitoTabClick()
                }
                .testTag("ntp_incognito_pill")
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IncognitoIcon(
                size = 15.dp,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Private",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

/**
 * Unified 56.dp Floating Command Dock anchored cleanly at the bottom of the Home Screen:
 * - Left: Embedded circular search-engine selector with multi-color brand vector icon (`ntp_search_engine_picker`).
 * - Center (`weight(1f)`): Spacious tappable Omnibox prompt (`ntp_search_bar`).
 * - Right: Integrated QR Scanner button (`ntp_qr_button`) + accent-tinted Voice Search button (`ntp_mic_button`).
 */
@Composable
internal fun SearchPill(
    isIncognito: Boolean,
    currentSearchEngine: SearchEngine = SearchEngine.GOOGLE,
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onQrScannerClick: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val primary = MaterialTheme.colorScheme.primary

    val dockSurface = when {
        isIncognito -> Color(0xFF282732)
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHigh
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> MaterialTheme.colorScheme.surface
    }
    val dockBorder = when {
        isIncognito -> Color(0xFFC2C0FF).copy(alpha = 0.24f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.7f else 0.9f)
        isDark -> primary.copy(alpha = 0.28f)
        else -> primary.copy(alpha = 0.20f)
    }
    val promptColor = if (isIncognito) {
        Color.White.copy(alpha = 0.68f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val qrIconTint = if (isIncognito) {
        Color.White.copy(alpha = 0.76f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val micWellBg = when {
        isIncognito -> Color(0xFFC2C0FF).copy(alpha = 0.16f)
        isSimple -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.75f)
        isDark -> primary.copy(alpha = 0.20f)
        else -> primary.copy(alpha = 0.13f)
    }
    val micTint = when {
        isIncognito -> Color(0xFFD6D4FF)
        isSimple -> MaterialTheme.colorScheme.onSurface
        else -> primary
    }

    val dockShape = RoundedCornerShape(28.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = dockShape,
            color = dockSurface,
            shadowElevation = if (isDark || isIncognito) 6.dp else 4.dp,
            tonalElevation = if (isSimple) 0.dp else 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .height(56.dp)
                .border(1.dp, dockBorder, dockShape)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                EmbeddedSearchEnginePickerButton(
                    currentEngine = currentSearchEngine,
                    onSelectEngine = onSelectSearchEngine,
                    isIncognito = isIncognito,
                    testTag = "ntp_search_engine_picker"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            BansifyFeedback.click()
                            onSearchClick()
                        }
                        .testTag("ntp_search_bar")
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = if (isIncognito) {
                            stringResource(R.string.home_search_incognito)
                        } else {
                            "Search or type URL"
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = promptColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Embedded QR Scanner quick action
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            BansifyFeedback.click()
                            onQrScannerClick()
                        }
                        .testTag("ntp_qr_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.QrCodeScanner,
                        contentDescription = stringResource(R.string.qr_scanner_title),
                        tint = qrIconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Embedded Voice Search pill button
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(micWellBg)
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
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

/**
 * Compact inline section header shared by Shortcuts and Bansify Apps, with an optional
 * discreet "Customize" action tucked neatly on the trailing edge.
 */
@Composable
internal fun HomeSectionHeader(
    title: String,
    showCustomizeAction: Boolean = false,
    onCustomizeClick: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            fontFamily = PlusJakartaSansFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            maxLines = 1
        )

        if (showCustomizeAction) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        BansifyFeedback.click()
                        onCustomizeClick()
                    }
                    .testTag("ntp_customize_home_button")
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = "Customize home page",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Customize",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

/**
 * Sleek Horizontal Scrollable Tonal Pill Strip for Bansify Ecosystem Apps:
 * Mail, Drive, Accounts, Notes, Pay, and Files.
 * Uses horizontal pill chips to stay visually distinct from the squircle Website Shortcuts grid.
 */
@Composable
internal fun BansifyWorkspaceSuiteSection(
    onOpenService: (ServiceId) -> Unit,
    onOpenFiles: () -> Unit = {},
    showCustomizeAction: Boolean = false,
    onCustomizeHomeClick: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current

    val chipSurface = if (isSimple) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = if (isDark) 0.90f else 0.95f)
    }
    val chipBorder = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = if (isSimple) 0.75f else if (isDark) 0.36f else 0.55f
    )

    val services = remember {
        listOf(
            ServiceId.MAIL,
            ServiceId.DRIVE,
            ServiceId.ACCOUNTS,
            ServiceId.NOTES,
            ServiceId.PAY
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
    ) {
        HomeSectionHeader(
            title = "BANSIFY APPS",
            showCustomizeAction = showCustomizeAction,
            onCustomizeClick = onCustomizeHomeClick
        )
        Spacer(modifier = Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(services, key = { it.name }) { service ->
                val pastel = service.pastel()
                val badgeBg = when {
                    isSimple -> MaterialTheme.colorScheme.surfaceContainerHighest
                    isDark -> pastel.container.copy(alpha = 0.22f)
                    else -> pastel.container.copy(alpha = 0.90f)
                }
                val iconTint = when {
                    isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
                    isDark -> pastel.container
                    else -> pastel.onContainer
                }
                val shape = RoundedCornerShape(16.dp)

                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(shape)
                        .background(chipSurface)
                        .border(0.8.dp, chipBorder, shape)
                        .clickable {
                            BansifyFeedback.click()
                            onOpenService(service)
                        }
                        .testTag("ntp_service_${service.name.lowercase()}_tile")
                        .padding(start = 8.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = service.icon(),
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(service.labelRes()),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }

            item(key = "FILES") {
                val filesPastel = BansifyPastelPalette.Rose
                val badgeBg = when {
                    isSimple -> MaterialTheme.colorScheme.surfaceContainerHighest
                    isDark -> filesPastel.container.copy(alpha = 0.22f)
                    else -> filesPastel.container.copy(alpha = 0.90f)
                }
                val iconTint = when {
                    isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
                    isDark -> filesPastel.container
                    else -> filesPastel.onContainer
                }
                val shape = RoundedCornerShape(16.dp)

                Row(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(shape)
                        .background(chipSurface)
                        .border(0.8.dp, chipBorder, shape)
                        .clickable {
                            BansifyFeedback.click()
                            onOpenFiles()
                        }
                        .testTag("ntp_service_files_tile")
                        .padding(start = 8.dp, end = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(badgeBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Folder,
                            contentDescription = null,
                            tint = iconTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.service_files),
                        fontFamily = PlusJakartaSansFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Frameless, open 4-column Squircle Speed Dial directly on the Home canvas:
 * - Zero heavy outer box and zero wasted blank rows (dynamically sizes 1–3 rows).
 * - Automatically paginates horizontally via [HorizontalPager] when items exceed 12 tiles.
 * - Long-press any tile to edit or remove; tap the final `+` squircle to add a new shortcut.
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MostVisitedSingleRow(
    shortcuts: List<ShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onOpenService: (ServiceId) -> Unit = {},
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit,
    showCustomizeAction: Boolean = true,
    onCustomizeHomeClick: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val accent = MaterialTheme.colorScheme.primary
    val labelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f)
    val activeDotColor = accent
    val inactiveDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.30f)

    val columnsPerRow = 4
    val maxRowsPerPage = 3
    val itemsPerPage = columnsPerRow * maxRowsPerPage // 12 tiles per page (3 rows x 4 columns)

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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .testTag("ntp_most_visited_section"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HomeSectionHeader(
            title = "SHORTCUTS",
            showCustomizeAction = showCustomizeAction,
            onCustomizeClick = onCustomizeHomeClick
        )
        Spacer(modifier = Modifier.height(12.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("ntp_most_visited_row")
        ) {
            if (pages.size <= 1) {
                val dynamicRows = ((pages.first().size + columnsPerRow - 1) / columnsPerRow)
                    .coerceIn(1, maxRowsPerPage)
                ShortcutPageGrid(
                    pageItems = pages.first(),
                    columnsPerRow = columnsPerRow,
                    rowCount = dynamicRows,
                    isDark = isDark,
                    isSimple = isSimple,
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
                        .testTag("ntp_shortcuts_pager"),
                    verticalAlignment = Alignment.Top
                ) { pageIndex ->
                    ShortcutPageGrid(
                        pageItems = pages[pageIndex],
                        columnsPerRow = columnsPerRow,
                        rowCount = maxRowsPerPage,
                        isDark = isDark,
                        isSimple = isSimple,
                        accent = accent,
                        labelColor = labelColor,
                        onOpenUrl = onOpenUrl,
                        onAddClick = onAddClick,
                        onEditShortcut = onEditShortcut
                    )
                }
            }
        }

        if (pages.size > 1) {
            Spacer(modifier = Modifier.height(12.dp))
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
                        targetValue = if (isSelected) 20.dp else 6.dp,
                        label = "shortcut_page_dot_width"
                    )
                    Box(
                        modifier = Modifier
                            .width(dotWidth)
                            .height(6.dp)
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ShortcutPageGrid(
    pageItems: List<ShortcutEntity?>,
    columnsPerRow: Int,
    rowCount: Int,
    isDark: Boolean,
    isSimple: Boolean,
    accent: Color,
    labelColor: Color,
    onOpenUrl: (String) -> Unit,
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit
) {
    val rows = remember(pageItems, columnsPerRow) {
        pageItems.chunked(columnsPerRow)
    }
    val squircleShape = RoundedCornerShape(18.dp)
    val wellBg = if (isSimple) {
        MaterialTheme.colorScheme.surfaceContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (isDark) 0.78f else 0.92f)
    }
    val wellBorder = MaterialTheme.colorScheme.outlineVariant.copy(
        alpha = if (isSimple) 0.65f else if (isDark) 0.34f else 0.50f
    )
    val addWellBg = if (isSimple) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        accent.copy(alpha = if (isDark) 0.16f else 0.11f)
    }
    val addWellBorder = if (isSimple) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
    } else {
        accent.copy(alpha = if (isDark) 0.32f else 0.24f)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        for (rowIndex in 0 until rowCount) {
            val rowItems = rows.getOrNull(rowIndex).orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (rowItems.isEmpty()) {
                    Spacer(modifier = Modifier.fillMaxWidth().height(82.dp))
                } else {
                    rowItems.forEach { shortcut ->
                        if (shortcut == null) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        BansifyFeedback.click()
                                        onAddClick()
                                    }
                                    .padding(vertical = 3.dp)
                                    .testTag("ntp_add_shortcut_tile"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(squircleShape)
                                        .background(addWellBg)
                                        .border(0.8.dp, addWellBorder, squircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.home_add_shortcut),
                                        tint = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else accent,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.home_add_shortcut).firstWordLabel(),
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                                    .clip(RoundedCornerShape(16.dp))
                                    .combinedClickable(
                                        onClick = {
                                            BansifyFeedback.click()
                                            onOpenUrl(shortcut.url)
                                        },
                                        onLongClick = {
                                            BansifyFeedback.selection()
                                            onEditShortcut(shortcut)
                                        }
                                    )
                                    .padding(vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(squircleShape)
                                        .background(wellBg)
                                        .border(0.8.dp, wellBorder, squircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SiteAvatar(
                                        title = rawLabel,
                                        url = shortcut.url,
                                        accentColor = shortcut.accentColor,
                                        size = 34.dp
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = shortLabel,
                                    fontSize = 11.5.sp,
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

private fun formatCompactCount(count: Long): String = when {
    count >= 1_000_000L -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}

private fun formatCompactBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    else -> "${(bytes / 1024L).coerceAtLeast(1L)} KB"
}

internal fun String.hostLabel(): String =
    removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/').ifBlank { this }

internal fun String.initial(): String =
    hostLabel().take(1).uppercase().ifBlank { "?" }

/**
 * Extracts only the clean first word of a site or tab title so every icon tile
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
