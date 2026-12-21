package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.SearchEngine
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.FlowerSearchEnginePickerButton
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalAppFontStyle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import com.bansify.browser.ui.theme.resolveDisplayFontFamily
import com.bansify.browser.ui.theme.resolveHeroBrandFontFamily

internal data class HomeDefaultBookmarkItem(
    val title: String,
    val url: String
)

/**
 * External section header row placed outside above each Home card
 * (`Home Shortcuts`, `Bookmarks`, `Bansify Services`, `Quick Access`).
 */
@Composable
internal fun HomeCardSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    headerTestTag: String? = null,
    actionTestTag: String? = null
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val titleColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> BansifyTokens.DarkOnSurfaceVariant
        else -> BansifyTokens.LightOnSurfaceVariant
    }
    val actionColor = when {
        isSimple -> MaterialTheme.colorScheme.primary
        isDark -> BansifyTokens.DarkPrimary
        else -> BansifyTokens.LightPrimary
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 22.dp, end = 16.dp, bottom = 6.dp)
            .then(if (headerTestTag != null) Modifier.testTag(headerTestTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = resolveDisplayFontFamily(LocalAppFontStyle.current),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = titleColor,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!actionLabel.isNullOrBlank() && onActionClick != null) {
            Text(
                text = actionLabel,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = resolveDisplayFontFamily(LocalAppFontStyle.current),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = actionColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable {
                        BansifyFeedback.click()
                        onActionClick()
                    }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
                    .then(if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier)
            )
        }
    }
}

/**
 * Clean, card-free hero brand header on the Home Page:
 * - Renders **"Bansify Browser"** in crisp larger Title Case (`SpaceGroteskFontFamily`)
 *   with generous vertical breathing space above and below (no container card or border).
 * - Preserves the **"Made In India ❤️ Made For World"** tagline directly underneath.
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
    val titleColor = when {
        isIncognito -> Color.White
        isSimple -> MaterialTheme.colorScheme.onSurface
        isDark -> Color.White
        else -> BansifyTokens.LightOnSurface
    }
    val taglineColor = when {
        isIncognito -> Color.White.copy(alpha = 0.74f)
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> Color.White.copy(alpha = 0.76f)
        else -> BansifyTokens.LightOnSurfaceVariant
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("ntp_brand_big_pill")
    ) {
        val brandFontSize = when {
            maxWidth < 330.dp -> 26.sp
            maxWidth < 380.dp -> 29.5.sp
            else -> 33.sp
        }
        val topGap = when {
            maxWidth < 340.dp -> 24.dp
            maxWidth < 420.dp -> 30.dp
            else -> 36.dp
        }
        val bottomGap = when {
            maxWidth < 340.dp -> 18.dp
            maxWidth < 420.dp -> 22.dp
            else -> 26.dp
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = topGap, bottom = bottomGap),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Bansify Browser",
                fontFamily = resolveHeroBrandFontFamily(LocalAppFontStyle.current),
                fontWeight = FontWeight.Bold,
                fontSize = brandFontSize,
                letterSpacing = (-0.6).sp,
                color = titleColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Made In India ❤️ Made For World",
                fontFamily = resolveDisplayFontFamily(LocalAppFontStyle.current),
                fontWeight = FontWeight.SemiBold,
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
 * Clean single unified Search Bar capsule on the Home Page:
 * - Zero internal fluid/wave pattern inside the pill.
 * - Left *inside* the pill: Plain circle Search Engine switcher (`useFlowerShape = false`, soft circle background)
 * - Middle *inside* the pill: `"Search With Bansify Browser"` prompt tapping directly to the Omnibox
 * - Right *inside* the pill: Plain circle Voice Microphone button (soft circle background, no flower shape)
 */
@Composable
internal fun SearchPill(
    isIncognito: Boolean,
    currentSearchEngine: SearchEngine = SearchEngine.GOOGLE,
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val surface = when {
        isIncognito -> Color(0xFF282633)
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerLow
        isSimple -> Color.White
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val pillBorder = when {
        isIncognito -> Color.White.copy(alpha = 0.14f)
        isSimple -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f)
        isDark -> BansifyTokens.CardPurple.copy(alpha = 0.24f)
        else -> BansifyTokens.OnCardPurple.copy(alpha = 0.12f)
    }
    val placeholderColor = when {
        isIncognito -> Color.White.copy(alpha = 0.72f)
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> BansifyTokens.DarkOnSurfaceVariant
        else -> BansifyTokens.LightOnSurfaceVariant
    }
    val micPastel = BansifyPastelPalette.Purple
    val micCircleBg = when {
        isIncognito -> Color(0xFF3A3846)
        isSimple -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.65f else 0.85f)
        isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> micPastel.container.copy(alpha = 0.45f)
    }
    val micTint = when {
        isIncognito -> Color(0xFFC2C0FF)
        isSimple -> MaterialTheme.colorScheme.primary
        isDark -> micPastel.container
        else -> micPastel.onContainer
    }

    val pillShape = RoundedCornerShape(26.dp)
    Surface(
        shape = pillShape,
        color = surface,
        shadowElevation = if (isSimple && !isDark) 3.dp else if (isSimple) 1.dp else 0.dp,
        tonalElevation = if (isSimple && isDark) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(52.dp)
            .border(1.dp, pillBorder, pillShape)
            .clip(pillShape)
            .clickable {
                BansifyFeedback.click()
                onSearchClick()
            }
            .testTag("ntp_search_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowerSearchEnginePickerButton(
                currentEngine = currentSearchEngine,
                onSelectEngine = onSelectSearchEngine,
                size = 40.dp,
                isIncognito = isIncognito,
                useFlowerShape = false,
                testTag = "ntp_search_engine_picker"
            )

            Spacer(Modifier.width(10.dp))

            Text(
                text = if (isIncognito) {
                    stringResource(R.string.home_search_incognito)
                } else {
                    stringResource(R.string.home_search_with_bansify)
                },
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = placeholderColor,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(micCircleBg, CircleShape)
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
