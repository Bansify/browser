package com.bansify.browser.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.ShortcutEntity
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.SiteAvatar
import com.bansify.browser.ui.components.bansifyPastelPair
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.companionPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

@Composable
internal fun Wordmark(isIncognito: Boolean) {
    val dark = LocalIsDarkBrowserTheme.current
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (isIncognito) {
            Text(
                text = stringResource(R.string.incognito_label),
                fontSize = 36.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-1.1).sp,
                color = if (dark) Color(0xFFC2C0FF) else Color(0xFF4B46C8),
                maxLines = 1
            )
        } else {
            val brandTitle = buildAnnotatedString {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold)) {
                    append("Bansify ")
                }
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium)) {
                    append("Browser")
                }
            }
            Text(
                text = brandTitle,
                fontSize = 32.sp,
                letterSpacing = (-0.9).sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.home_tagline_india),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun SearchPill(
    isIncognito: Boolean,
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
    val searchBadgeBg = if (isDark) {
        BansifyTokens.DarkContainerHighest
    } else {
        BansifyTokens.CardPurple
    }
    val searchBadgeTint = if (isDark) {
        BansifyTokens.CardPurple
    } else {
        BansifyTokens.OnCardPurple
    }
    val micBadgeBg = if (isDark) {
        BansifyTokens.DarkContainerHigh
    } else {
        BansifyTokens.LightContainerHigh
    }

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
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(searchBadgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = searchBadgeTint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(
                if (isIncognito) R.string.home_search_incognito else R.string.search_or_type_url
            ),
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

@Composable
internal fun ExpressiveBentoQuickTile(
    icon: ImageVector,
    label: String,
    badgeText: String,
    pastel: BansifyPastelPair,
    modifier: Modifier = Modifier,
    testTag: String = "",
    onClick: () -> Unit,
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val companion = companionPastelPair(pastel)
    val tileShape = RoundedCornerShape(20.dp)
    val tileBorder = if (isDark) pastel.container.copy(alpha = 0.24f) else pastel.onContainer.copy(alpha = 0.14f)
    val emblemFill = if (isDark) BansifyTokens.DarkContainerHighest else pastel.container
    val emblemTint = if (isDark) pastel.container else pastel.onContainer
    val metricColor = if (isDark) pastel.container else pastel.onContainer

    Surface(
        shape = tileShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .clip(tileShape)
            .border(1.dp, tileBorder, tileShape)
            .clickable {
                BansifyFeedback.click()
                onClick()
            }
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawPath(
                        path = buildWaveRibbonPath(
                            width = size.width,
                            height = size.height,
                            startXRatio = 0.25f,
                            crestRatio = 0.42f
                        ),
                        color = if (isDark) companion.container.copy(alpha = 0.08f) else companion.container.copy(alpha = 0.36f)
                    )
                    val cornerBloom = buildPolarFlowerPath(
                        cx = size.width - 10.dp.toPx(),
                        cy = 14.dp.toPx(),
                        baseRadius = 26.dp.toPx(),
                        amplitude = 4.dp.toPx(),
                        petals = 12,
                        phaseRad = 0.2f
                    )
                    drawPath(
                        path = cornerBloom,
                        color = if (isDark) pastel.container.copy(alpha = 0.11f) else pastel.container.copy(alpha = 0.56f)
                    )
                }
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(34.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flower = buildScallop12Path(size)
                            drawPath(path = flower, color = emblemFill)
                            drawPath(path = flower, color = tileBorder, style = Stroke(width = 1.dp.toPx()))
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = emblemTint,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                // Prominent, bold stat number / badge value so user sees actual numbers clearly
                Text(
                    text = badgeText,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    color = metricColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShortcutBentoCard(
    shortcuts: List<ShortcutEntity>,
    onOpenUrl: (String) -> Unit,
    onOpenService: (ServiceId) -> Unit = {},
    onAddClick: () -> Unit,
    onEditShortcut: (ShortcutEntity) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val cardBorder = if (isDark) {
        BansifyPastelPalette.Purple.container.copy(alpha = 0.20f)
    } else {
        BansifyPastelPalette.Purple.onContainer.copy(alpha = 0.10f)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, cardBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.home_most_visited),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onAddClick)
            ) {
                Text(
                    text = "Edit / Add",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        val serviceEntries = ServiceId.entries
        val maxUserShortcuts = (9 - serviceEntries.size).coerceAtLeast(0)
        val visibleShortcuts = shortcuts.take(maxUserShortcuts)
        val totalTiles = serviceEntries.size + visibleShortcuts.size
        val totalSlots = totalTiles + 1
        val rowsCount = (totalSlots + 4) / 5

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (rowIdx in 0 until rowsCount) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (colIdx in 0 until 5) {
                        val itemIndex = rowIdx * 5 + colIdx
                        if (itemIndex < serviceEntries.size) {
                            val service = serviceEntries[itemIndex]
                            val pastel = service.pastel()
                            val tileBorder = if (isDark) pastel.container.copy(alpha = 0.25f) else pastel.onContainer.copy(alpha = 0.14f)
                            val iconTint = if (isDark) pastel.container else pastel.onContainer
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        BansifyFeedback.click()
                                        onOpenService(service)
                                    }
                                    .testTag("ntp_service_${service.name.lowercase()}_tile")
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (isDark) BansifyTokens.DarkContainerHighest else pastel.container.copy(alpha = 0.65f)
                                        )
                                        .border(1.dp, tileBorder, RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = service.icon(),
                                        contentDescription = stringResource(service.labelRes()),
                                        tint = iconTint,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(service.labelRes()),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else if (itemIndex < totalTiles) {
                            val shortcutIndex = itemIndex - serviceEntries.size
                            val shortcut = visibleShortcuts[shortcutIndex]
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
                                    modifier = Modifier.size(50.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    SiteAvatar(
                                        title = shortcut.title.ifBlank { shortcut.url.hostLabel() },
                                        url = shortcut.url,
                                        accentColor = shortcut.accentColor,
                                        size = 44.dp
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = shortcut.title.ifBlank { shortcut.url.hostLabel() },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else if (itemIndex == totalTiles) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable(onClick = onAddClick)
                                    .padding(vertical = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.save),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Add",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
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

