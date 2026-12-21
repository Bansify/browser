package com.bansify.browser.ui.screens.support

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.ContributorRankEntry
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.expressiveCardColor
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme

@Composable
internal fun CreatorProfileCard(
    displayName: String,
    username: String,
    bio: String,
    avatarUrl: String?,
    fallbackInitial: String,
    pastel: BansifyPastelPair,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current

    val cardBrush = if (isSimple) {
        Brush.horizontalGradient(listOf(expressiveCardColor(), expressiveCardColor()))
    } else {
        Brush.horizontalGradient(
            listOf(
                pastel.container.copy(alpha = if (isDark) 0.16f else 0.42f),
                expressiveCardColor()
            )
        )
    }

    val borderColor = if (isSimple) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    } else {
        pastel.container.copy(alpha = if (isDark) 0.48f else 0.95f)
    }

    val accentColor = if (isSimple || isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        pastel.onContainer
    }

    Surface(
        onClick = {
            BansifyFeedback.click()
            onClick()
        },
        shape = RoundedCornerShape(24.dp),
        color = Color.Transparent,
        border = BorderStroke(1.2.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBrush)
                .padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GitHubAvatarCircle(
                avatarUrl = avatarUrl,
                fallbackInitial = fallbackInitial,
                size = 56.dp,
                ringColor = accentColor
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    RoleBadgePill(
                        label = "CREATOR",
                        icon = Icons.Outlined.Verified,
                        pastel = pastel,
                        compact = true
                    )
                }

                Text(
                    text = "@$username",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = bio,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 16.sp
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open $username GitHub profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
internal fun RoleBadgePill(
    label: String,
    icon: ImageVector? = null,
    pastel: BansifyPastelPair,
    compact: Boolean = false
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val bg = when {
        isSimple || isDark -> MaterialTheme.colorScheme.primaryContainer
        else -> pastel.container
    }
    val fg = when {
        isSimple || isDark -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> pastel.onContainer
    }
    Surface(shape = CircleShape, color = bg) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 7.dp else 10.dp,
                vertical = if (compact) 2.dp else 4.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(if (compact) 11.dp else 13.dp)
                )
            }
            Text(
                text = label,
                fontSize = if (compact) 8.5.sp else 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.55.sp,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun CommunitySegmentedTabs(
    selectedIndex: Int,
    contributorsCount: Int,
    reportersCount: Int,
    onSelect: (Int) -> Unit
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val contribTitle = if (contributorsCount > 0) "Contributors ($contributorsCount)" else "Contributors"
            val issuesTitle = if (reportersCount > 0) "Issues ($reportersCount)" else "Issues"

            listOf(contribTitle, issuesTitle).forEachIndexed { idx, label ->
                val selected = selectedIndex == idx
                Surface(
                    onClick = {
                        BansifyFeedback.selection()
                        onSelect(idx)
                    },
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    contentColor = if (selected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag(if (idx == 0) "community_tab_contributors" else "community_tab_issues")
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ContributorRankCard(
    index: Int,
    totalCount: Int,
    entry: ContributorRankEntry,
    maxContributions: Int,
    onClick: () -> Unit
) {
    val share = (entry.contributions.toFloat() / maxContributions.coerceAtLeast(1)).coerceIn(0.05f, 1f)
    val isTopThree = entry.rank <= 3

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        pastel = when (entry.rank) {
            1 -> BansifyPastelPalette.Peach
            2 -> BansifyPastelPalette.Blue
            3 -> BansifyPastelPalette.Mint
            else -> BansifyPastelPalette.Purple
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("contributor_card_${entry.login}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.click()
                    onClick()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RankBadgePill(rank = entry.rank)

            GitHubAvatarCircle(
                avatarUrl = entry.avatarUrl,
                fallbackInitial = entry.login.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                size = 44.dp,
                ringColor = if (isTopThree) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "@${entry.login}",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.isCreator || entry.isManager) {
                        RoleBadgePill(
                            label = "CREATOR",
                            pastel = if (entry.isCreator) BansifyPastelPalette.Purple else BansifyPastelPalette.Peach,
                            compact = true
                        )
                    }
                }

                LinearProgressIndicator(
                    progress = { share },
                    color = if (isTopThree) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                )
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = "${entry.contributions}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}
