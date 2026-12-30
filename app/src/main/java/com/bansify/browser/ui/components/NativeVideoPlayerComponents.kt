package com.bansify.browser.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import java.util.Locale

internal val VideoBoostAmber = Color(0xFFFFB74D)

/**
 * Floating pill badge shown at the bottom-end of a web page when an HTML5 `<video>` element is
 * detected, allowing one-tap launch into the Bansify Native Video Player.
 */
@Composable
fun FloatingNativeVideoPill(
    video: DetectedWebVideo,
    onOpenNativePlayer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val pastel = BansifyPastelPalette.Purple
    val pillBg = if (isDark) BansifyTokens.DarkContainerHigh.copy(alpha = 0.96f) else BansifyTokens.LightContainer.copy(alpha = 0.96f)
    val pillBorder = if (isDark) pastel.container.copy(alpha = 0.35f) else pastel.onContainer.copy(alpha = 0.18f)
    val badgeBg = if (isDark) BansifyTokens.DarkPrimary else BansifyTokens.LightPrimary
    val badgeFg = if (isDark) BansifyTokens.DarkOnPrimary else BansifyTokens.LightOnPrimary

    Surface(
        shape = BansifyTokens.FullShape,
        color = pillBg,
        shadowElevation = 10.dp,
        modifier = modifier
            .border(1.dp, pillBorder, BansifyTokens.FullShape)
            .testTag("native_video_floating_pill")
    ) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clickable {
                    BansifyFeedback.click()
                    onOpenNativePlayer()
                }
                .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.SmartDisplay,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = stringResource(R.string.native_video_play_pill),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isDark) Color.White else Color(0xFF1A1822)
            )
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable {
                        BansifyFeedback.click()
                        onDismiss()
                    }
                    .testTag("native_video_pill_dismiss"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_native_video_close),
                    tint = if (isDark) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
internal fun PlayerQuickChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String,
    highlightColor: Color = BansifyTokens.DarkPrimary
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        active -> highlightColor.copy(alpha = 0.24f)
        focused -> Color.White.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.13f)
    }
    val borderColor = when {
        focused -> Color.White
        active -> highlightColor.copy(alpha = 0.85f)
        else -> Color.White.copy(alpha = 0.14f)
    }
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(if (focused) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(999.dp))
            .clickable {
                BansifyFeedback.selection()
                onClick()
            }
            .padding(horizontal = 11.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) highlightColor else Color.White,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = if (active) highlightColor else Color.White,
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun TransportCircleButton(
    icon: ImageVector,
    label: String?,
    contentDescription: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    val sizeDp = if (isPrimary) 70.dp else 56.dp
    val bg = if (isPrimary) BansifyTokens.DarkPrimary else Color.White.copy(alpha = 0.16f)
    val fg = if (isPrimary) BansifyTokens.DarkOnPrimary else Color.White
    Surface(
        shape = CircleShape,
        color = bg,
        shadowElevation = if (isPrimary) 10.dp else 0.dp,
        modifier = Modifier
            .size(sizeDp)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .border(
                width = if (focused) 2.5.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = CircleShape
            )
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = fg,
                modifier = Modifier.size(if (isPrimary) 38.dp else 26.dp)
            )
            if (!label.isNullOrBlank()) {
                Text(
                    text = label,
                    color = fg.copy(alpha = 0.92f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
internal fun NativeVideoErrorCard(
    canOpenExternally: Boolean,
    onRetry: () -> Unit,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF1A1B22).copy(alpha = 0.96f),
        modifier = modifier
            .padding(horizontal = 24.dp)
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .testTag("native_video_error_card")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = VideoBoostAmber,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = "Video couldn't be played here",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "The stream may require the web player or an external video app.",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.5.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BansifyTokens.DarkPrimary,
                        contentColor = BansifyTokens.DarkOnPrimary
                    ),
                    modifier = Modifier.testTag("native_video_retry_button")
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry")
                }
                if (canOpenExternally) {
                    OutlinedButton(onClick = onOpenExternal) {
                        Icon(Icons.Outlined.OpenInNew, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open app", color = Color.White)
                    }
                } else {
                    OutlinedButton(onClick = onClose) {
                        Text("Close", color = Color.White)
                    }
                }
            }
        }
    }
}

internal fun formatVideoDurationMs(ms: Int): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
