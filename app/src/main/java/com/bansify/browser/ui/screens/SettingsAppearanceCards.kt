package com.bansify.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.AccentPalette
import com.bansify.browser.data.BrowserThemeStyle
import com.bansify.browser.data.ThemeMode
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.screens.settings.BansifyTokens

@Composable
internal fun ThemeModeSelectionRow(
    selectedMode: ThemeMode,
    primaryColor: Color,
    onPrimaryColor: Color,
    onSurface: Color,
    onSelectMode: (ThemeMode) -> Unit
) {
    val tokens = BansifyTokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val modeCards = listOf(
            Triple(ThemeMode.LIGHT, stringResource(R.string.theme_light), Icons.Outlined.LightMode),
            Triple(ThemeMode.DARK, stringResource(R.string.theme_dark), Icons.Outlined.DarkMode),
            Triple(ThemeMode.SYSTEM, "System", Icons.Outlined.BrightnessAuto)
        )
        modeCards.forEach { (mode, label, modeIcon) ->
            val isSelected = selectedMode == mode
            val cardBg = if (isSelected) primaryColor else tokens.surfaceContainer()
            val contentColor = if (isSelected) onPrimaryColor else onSurface
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = cardBg,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { onSelectMode(mode) }
            ) {
                Column(
                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = modeIcon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp,
                        color = contentColor
                    )
                }
            }
        }
    }
}

internal fun expressivePreviewSwatches(palette: AccentPalette): List<Color> = when (palette) {
    AccentPalette.INDIGO -> listOf(Color(0xFF4B46C8), Color(0xFFC2C0FF), Color(0xFFE8D5FC))
    AccentPalette.CHROME -> listOf(Color(0xFF1A73E8), Color(0xFFEA4335), Color(0xFF34A853))
    AccentPalette.FIREFOX -> listOf(Color(0xFFFF9400), Color(0xFFE66000), Color(0xFF7542E5))
    AccentPalette.INDIAN -> listOf(Color(0xFFFF9933), Color(0xFF000080), Color(0xFF138808))
    AccentPalette.OCEAN -> listOf(Color(0xFF00687B), Color(0xFF55D6F4), Color(0xFFC2EFF8))
    AccentPalette.LAVENDER -> listOf(Color(0xFF6B3FA0), Color(0xFFD9B8FF), Color(0xFFE8D5FC))
    AccentPalette.MINT -> listOf(Color(0xFF1A7F42), Color(0xFF8CE5B1), Color(0xFFCDEFD8))
}

@Composable
internal fun ThemeStyleChoiceCard(
    style: BrowserThemeStyle,
    selected: Boolean,
    isDark: Boolean,
    isSimpleActive: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    onSurface: Color,
    onVariant: Color,
    previewAccents: List<Color>,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(22.dp)
    val cardBg = if (isSimpleActive) {
        MaterialTheme.colorScheme.surfaceContainer
    } else if (isDark) {
        BansifyTokens.DarkContainer
    } else {
        BansifyTokens.LightContainer
    }
    val borderColor = if (selected) {
        primaryColor
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val previewSurface = when {
        style == BrowserThemeStyle.SIMPLE && isDark -> Color(0xFF0B0E14)
        style == BrowserThemeStyle.SIMPLE -> Color(0xFFF1F4F9)
        isDark -> Color(0xFF1A1826)
        else -> previewAccents.last().copy(alpha = 0.55f)
    }
    val previewTileBg = when {
        style == BrowserThemeStyle.SIMPLE && isDark -> Color(0xFF19202D)
        style == BrowserThemeStyle.SIMPLE -> Color.White
        isDark -> previewAccents.first().copy(alpha = 0.30f)
        else -> Color.White.copy(alpha = 0.82f)
    }

    Surface(
        shape = cardShape,
        color = cardBg,
        modifier = modifier
            .clip(cardShape)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = borderColor,
                shape = cardShape
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(previewSurface)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(BansifyTokens.FullShape)
                            .background(previewTileBg)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        previewAccents.forEach { dot ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dot)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    repeat(3) { idx ->
                        val tileColor = if (style == BrowserThemeStyle.EXPRESSIVE) {
                            previewAccents[idx % previewAccents.size].copy(alpha = if (isDark) 0.36f else 0.72f)
                        } else {
                            previewTileBg
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(18.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(tileColor)
                                .then(
                                    if (style == BrowserThemeStyle.SIMPLE) {
                                        Modifier.border(
                                            0.75.dp,
                                            if (isDark) Color(0xFF2C3749) else Color(0xFFD6DEEA),
                                            RoundedCornerShape(6.dp)
                                        )
                                    } else Modifier
                                )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = style.displayName,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = style.subtitle,
                        fontSize = 11.sp,
                        color = onVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(if (selected) primaryColor else Color.Transparent)
                        .border(
                            width = 1.5.dp,
                            color = if (selected) primaryColor else onVariant.copy(alpha = 0.5f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Outlined.Check,
                            contentDescription = null,
                            tint = onPrimaryColor,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExpressiveColorPaletteCard(
    title: String,
    subtitle: String,
    pastelPair: BansifyPastelPair,
    swatchDots: List<Color>,
    isChosen: Boolean,
    primaryColor: Color,
    onPrimaryColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(22.dp)
    Surface(
        shape = cardShape,
        color = pastelPair.container,
        modifier = modifier
            .clip(cardShape)
            .then(
                if (isChosen) {
                    Modifier.border(2.dp, primaryColor, cardShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (isChosen) primaryColor else swatchDots.first()),
                contentAlignment = Alignment.Center
            ) {
                if (isChosen) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = null,
                        tint = onPrimaryColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = pastelPair.onContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        swatchDots.forEach { dot ->
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(dot)
                            )
                        }
                    }
                }
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = pastelPair.onContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
