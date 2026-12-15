package com.bansify.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.CommunityReportApi
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

private data class HomeCommunityAction(
    val id: String,
    val labelRes: Int,
    val icon: ImageVector,
    val pastel: BansifyPastelPair,
    val onClick: () -> Unit
)

/**
 * Compact Bansify Services–style dock card at the bottom of the Home screen.
 *
 * Provides quick one-tap launchers to the full-screen Bug Report, Feature / Feedback,
 * Public Web Reports (`browser.bansify.com/reports`), and Help & Support screens without
 * cluttering the Home screen with inline form inputs.
 */
@Composable
fun HomeReportFeedbackCard(
    onOpenBugReport: () -> Unit,
    onOpenFeatureFeedback: () -> Unit,
    onOpenPublicReports: (String) -> Unit,
    onOpenHelpSupport: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val cardContainer = when {
        isSimple -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> BansifyTokens.DarkContainer
        else -> BansifyTokens.LightContainer
    }
    val cardBorder = when {
        isSimple -> MaterialTheme.colorScheme.outlineVariant
        isDark -> BansifyTokens.CardBlue.copy(alpha = 0.20f)
        else -> BansifyTokens.OnCardBlue.copy(alpha = 0.10f)
    }
    val labelColor = when {
        isSimple -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> BansifyTokens.DarkOnSurfaceVariant
        else -> BansifyTokens.LightOnSurfaceVariant
    }
    val dockShape = RoundedCornerShape(24.dp)

    val actions = listOf(
        HomeCommunityAction(
            id = "bug_report",
            labelRes = R.string.home_report_kind_bug,
            icon = Icons.Outlined.BugReport,
            pastel = BansifyPastelPalette.Rose,
            onClick = onOpenBugReport
        ),
        HomeCommunityAction(
            id = "feature_idea",
            labelRes = R.string.home_report_kind_feature,
            icon = Icons.Outlined.Lightbulb,
            pastel = BansifyPastelPalette.Peach,
            onClick = onOpenFeatureFeedback
        ),
        HomeCommunityAction(
            id = "public_reports",
            labelRes = R.string.home_report_public_tracker,
            icon = Icons.Outlined.Forum,
            pastel = BansifyPastelPalette.Blue,
            onClick = { onOpenPublicReports(CommunityReportApi.PUBLIC_REPORTS_URL) }
        ),
        HomeCommunityAction(
            id = "help_support",
            labelRes = R.string.home_report_help_label,
            icon = Icons.AutoMirrored.Outlined.HelpOutline,
            pastel = BansifyPastelPalette.Cyan,
            onClick = onOpenHelpSupport
        )
    )

    Surface(
        shape = dockShape,
        color = cardContainer,
        modifier = modifier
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
                            BansifyTokens.CardBlue.copy(alpha = 0.34f)
                        }
                        drawPath(
                            path = buildWaveRibbonPath(
                                width = size.width,
                                height = size.height,
                                startXRatio = 0.36f,
                                crestRatio = 0.30f
                            ),
                            color = waveColor
                        )
                    }
                }
            )
            .testTag("home_report_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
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
                val label = stringResource(action.labelRes)

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 64.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            BansifyFeedback.click()
                            action.onClick()
                        }
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .testTag("ntp_community_${action.id}_tile"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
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
                            imageVector = action.icon,
                            contentDescription = label,
                            tint = iconTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = label,
                        color = labelColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 84.dp)
                    )
                }
            }
        }
    }
}
