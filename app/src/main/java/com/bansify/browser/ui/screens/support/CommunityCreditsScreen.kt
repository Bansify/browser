package com.bansify.browser.ui.screens.support

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.ContributorRankEntry
import com.bansify.browser.data.DiscoverImageCache
import com.bansify.browser.data.GitHubCommunityRepository
import com.bansify.browser.data.GitHubCommunitySnapshot
import com.bansify.browser.data.GitHubUserProfile
import com.bansify.browser.data.IssueReporterRankEntry
import com.bansify.browser.data.TopDiscussedIssue
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressiveHeaderScallopAction
import com.bansify.browser.ui.components.ExpressiveTopHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.components.expressiveCanvasColor
import com.bansify.browser.ui.components.expressiveCardColor
import com.bansify.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme
import com.bansify.browser.ui.theme.LocalIsSimpleTheme
import kotlinx.coroutines.launch

/**
 * Creator Spotlight (`@auroftech`) + Live GitHub Contributors & Issue Reporters Leaderboard.
 */
@Composable
fun CommunityCreditsScreen(
    onBack: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val canvasBg = expressiveCanvasColor()
    val activePastel = BansifyPastelPalette.Purple

    var snapshot by remember { mutableStateOf(GitHubCommunityRepository.loadCachedSnapshot(context)) }
    var isLoading by remember { mutableStateOf(snapshot == null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Contributors, 1 = Issues & Comments

    fun refreshLeaderboard(force: Boolean) {
        scope.launch {
            isLoading = true
            errorMessage = null
            GitHubCommunityRepository.fetchCommunitySnapshot(context, forceRefresh = force)
                .onSuccess { data ->
                    snapshot = data
                    isLoading = false
                }
                .onFailure { err ->
                    isLoading = false
                    if (snapshot == null) {
                        errorMessage = err.message?.takeIf { it.isNotBlank() }
                            ?: "Unable to load GitHub leaderboard right now."
                    }
                }
        }
    }

    LaunchedEffect(Unit) {
        refreshLeaderboard(force = false)
    }

    val creatorRank = remember(snapshot) {
        snapshot?.contributors
            ?.firstOrNull { it.isCreator }
            ?.rank
    }
    val creatorContributions = remember(snapshot) {
        snapshot?.contributors
            ?.firstOrNull { it.isCreator }
            ?.contributions
    }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    if (!isSimple) {
                        drawAmbientSettingsCanvas(
                            isDark = isDark,
                            primaryPastel = activePastel,
                            includeTopGradientWash = true
                        )
                    }
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("community_credits_screen"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ExpressiveTopHeader(
                title = stringResource(R.string.community_credits_title),
                onBack = onBack,
                backTestTag = "community_credits_back_button",
                actions = {
                    ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.community_credits_refresh),
                        onClick = { refreshLeaderboard(force = true) },
                        pastel = activePastel,
                        modifier = Modifier.testTag("community_credits_refresh_button")
                    )
                }
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .stepScrollSound(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Creator Hero Card (@auroftech)
                item(key = "creator_hero_card") {
                    CreatorSpotlightCard(
                        profile = snapshot?.creator,
                        rank = creatorRank,
                        contributions = creatorContributions,
                        onOpenProfile = {
                            onOpenUrl(snapshot?.creator?.htmlUrl ?: GitHubCommunityRepository.CREATOR_PROFILE_URL)
                        }
                    )
                }

                // 2. Segmented Full-Pill Switcher (Contributors | Issues & Comments)
                item(key = "community_tab_switcher") {
                    CommunitySegmentedTabs(
                        selectedIndex = selectedTab,
                        contributorsCount = snapshot?.contributors?.size ?: 0,
                        reportersCount = snapshot?.topIssueReporters?.size ?: 0,
                        onSelect = { selectedTab = it }
                    )
                }

                if (isLoading && snapshot == null) {
                    item(key = "community_loading") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = expressiveCardColor(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.4.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = stringResource(R.string.community_credits_loading),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else if (errorMessage != null && snapshot == null) {
                    item(key = "community_error") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = expressiveCardColor(),
                            border = BorderStroke(
                                1.dp,
                                MaterialTheme.colorScheme.error.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = errorMessage.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(
                                        onClick = {
                                            BansifyFeedback.click()
                                            refreshLeaderboard(force = true)
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("Retry", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                        }
                                    }
                                    Surface(
                                        onClick = {
                                            BansifyFeedback.click()
                                            onOpenUrl(GitHubCommunityRepository.REPO_URL)
                                        },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text("Open GitHub", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val data = snapshot
                    if (selectedTab == 0) {
                        val contributors = data?.contributors.orEmpty()
                        val maxContributions = contributors.maxOfOrNull { it.contributions }?.coerceAtLeast(1) ?: 1

                        item(key = "contributors_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ExpressiveSettingsSectionTitle(stringResource(R.string.community_contributors_heading))
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                            }
                        }

                        if (contributors.isEmpty()) {
                            item(key = "contributors_empty") {
                                EmptyLeaderboardCard(
                                    text = "No contributors returned from GitHub yet.",
                                    onOpenGitHub = { onOpenUrl(GitHubCommunityRepository.REPO_URL) }
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = contributors,
                                key = { _, item -> "contributor_${item.login}" }
                            ) { index, entry ->
                                ContributorRankCard(
                                    index = index,
                                    totalCount = contributors.size,
                                    entry = entry,
                                    maxContributions = maxContributions,
                                    onClick = { onOpenUrl(entry.htmlUrl) }
                                )
                            }
                        }
                    } else {
                        val reporters = data?.topIssueReporters.orEmpty()
                        val topIssues = data?.topDiscussedIssues.orEmpty()

                        item(key = "issues_summary_strip") {
                            IssuesSummaryMetricsRow(
                                totalIssues = data?.totalIssuesCount ?: 0,
                                totalComments = data?.totalCommentsCount ?: 0,
                                totalReporters = reporters.size
                            )
                        }

                        item(key = "issue_reporters_heading") {
                            ExpressiveSettingsSectionTitle(stringResource(R.string.community_issue_reporters_heading))
                        }

                        if (reporters.isEmpty()) {
                            item(key = "issue_reporters_empty") {
                                EmptyLeaderboardCard(
                                    text = "No public GitHub issues found yet.",
                                    onOpenGitHub = { onOpenUrl(GitHubCommunityRepository.ISSUES_URL) }
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = reporters,
                                key = { _, item -> "reporter_${item.login}" }
                            ) { index, entry ->
                                IssueReporterRankCard(
                                    index = index,
                                    totalCount = reporters.size,
                                    entry = entry,
                                    onClick = { onOpenUrl(entry.htmlUrl) }
                                )
                            }
                        }

                        if (topIssues.isNotEmpty()) {
                            item(key = "top_discussed_heading") {
                                Spacer(modifier = Modifier.height(6.dp))
                                ExpressiveSettingsSectionTitle(stringResource(R.string.community_top_issues_heading))
                            }

                            itemsIndexed(
                                items = topIssues,
                                key = { _, item -> "issue_${item.number}" }
                            ) { index, issue ->
                                TopDiscussedIssueCard(
                                    index = index,
                                    totalCount = topIssues.size,
                                    issue = issue,
                                    onClick = { onOpenUrl(issue.htmlUrl) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreatorSpotlightCard(
    profile: GitHubUserProfile?,
    rank: Int?,
    contributions: Int?,
    onOpenProfile: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val displayName = profile?.name ?: GitHubCommunityRepository.CREATOR_USERNAME
    val login = profile?.login ?: GitHubCommunityRepository.CREATOR_USERNAME
    val bio = profile?.bio?.takeIf { it.isNotBlank() }
        ?: "Founder & Lead Developer of Bansify Browser."

    val borderBrush = if (isSimple) {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                BansifyPastelPalette.Purple.container.copy(alpha = if (isDark) 0.55f else 0.9f),
                BansifyPastelPalette.Peach.container.copy(alpha = if (isDark) 0.45f else 0.9f)
            )
        )
    }

    Surface(
        onClick = {
            BansifyFeedback.click()
            onOpenProfile()
        },
        shape = RoundedCornerShape(26.dp),
        color = expressiveCardColor(),
        border = BorderStroke(1.3.dp, borderBrush),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("community_creator_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isSimple || isDark) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        BansifyPastelPalette.Purple.container
                    }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Verified,
                            contentDescription = null,
                            tint = if (isSimple || isDark) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                BansifyPastelPalette.Purple.onContainer
                            },
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "CREATOR & FOUNDER",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                            color = if (isSimple || isDark) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                BansifyPastelPalette.Purple.onContainer
                            }
                        )
                    }
                }

                RankBadgePill(rank = rank ?: 1, isCreatorFallback = true)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                GitHubAvatarCircle(
                    avatarUrl = profile?.avatarUrl,
                    fallbackInitial = login.firstOrNull()?.uppercaseChar()?.toString() ?: "A",
                    size = 60.dp,
                    ringColor = MaterialTheme.colorScheme.primary
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = displayName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "@$login",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 17.sp
                    )
                }

                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = "Open GitHub profile",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (contributions != null && contributions > 0) {
                    CreatorStatChip(
                        icon = Icons.Outlined.Code,
                        label = "$contributions commits",
                        modifier = Modifier.weight(1f)
                    )
                }
                if (profile != null) {
                    CreatorStatChip(
                        icon = Icons.Outlined.Star,
                        label = "${profile.publicRepos} repos",
                        modifier = Modifier.weight(1f)
                    )
                    CreatorStatChip(
                        icon = Icons.Outlined.EmojiEvents,
                        label = "${profile.followers} followers",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatorStatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CommunitySegmentedTabs(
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
            val issuesTitle = if (reportersCount > 0) "Issues & Chat ($reportersCount)" else "Issues & Chat"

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
private fun ContributorRankCard(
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
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.isCreator) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "CREATOR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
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

@Composable
private fun IssuesSummaryMetricsRow(
    totalIssues: Int,
    totalComments: Int,
    totalReporters: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SummaryMetricTile(
            label = "Issues",
            value = totalIssues.toString(),
            pastel = BansifyPastelPalette.Peach,
            modifier = Modifier.weight(1f)
        )
        SummaryMetricTile(
            label = "Comments",
            value = totalComments.toString(),
            pastel = BansifyPastelPalette.Blue,
            modifier = Modifier.weight(1f)
        )
        SummaryMetricTile(
            label = "Reporters",
            value = totalReporters.toString(),
            pastel = BansifyPastelPalette.Mint,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SummaryMetricTile(
    label: String,
    value: String,
    pastel: com.bansify.browser.ui.components.BansifyPastelPair,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isSimple || isDark) {
            MaterialTheme.colorScheme.surfaceContainer
        } else {
            pastel.container.copy(alpha = 0.65f)
        },
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontFamily = FontFamily.Monospace,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = if (isSimple || isDark) MaterialTheme.colorScheme.onSurface else pastel.onContainer
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (isSimple || isDark) MaterialTheme.colorScheme.onSurfaceVariant else pastel.onContainer.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun IssueReporterRankCard(
    index: Int,
    totalCount: Int,
    entry: IssueReporterRankEntry,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        pastel = BansifyPastelPalette.Blue,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("issue_reporter_card_${entry.login}")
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
                ringColor = if (entry.rank <= 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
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
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.isCreator) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "CREATOR",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BugReport,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${entry.issuesCreated} issues (${entry.openIssues} open)",
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ChatBubbleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${entry.commentsReceived}",
                            fontSize = 11.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                contentDescription = "Open GitHub profile",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun TopDiscussedIssueCard(
    index: Int,
    totalCount: Int,
    issue: TopDiscussedIssue,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val stateContainer = when {
        issue.isOpen && (isSimple || isDark) -> MaterialTheme.colorScheme.primaryContainer
        issue.isOpen -> BansifyPastelPalette.Mint.container
        isSimple || isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        else -> BansifyPastelPalette.Purple.container
    }
    val stateContent = when {
        issue.isOpen && (isSimple || isDark) -> MaterialTheme.colorScheme.onPrimaryContainer
        issue.isOpen -> BansifyPastelPalette.Mint.onContainer
        isSimple || isDark -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> BansifyPastelPalette.Purple.onContainer
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        pastel = BansifyPastelPalette.Cyan,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("top_issue_card_${issue.number}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.click()
                    onClick()
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "#${issue.number}",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(shape = CircleShape, color = stateContainer) {
                    Text(
                        text = if (issue.isOpen) "OPEN" else "CLOSED",
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = stateContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${issue.commentsCount}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Text(
                text = issue.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GitHubAvatarCircle(
                    avatarUrl = issue.authorAvatarUrl,
                    fallbackInitial = issue.authorLogin.firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                    size = 20.dp,
                    ringColor = MaterialTheme.colorScheme.outlineVariant
                )
                Text(
                    text = "@${issue.authorLogin}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyLeaderboardCard(
    text: String,
    onOpenGitHub: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = expressiveCardColor(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                onClick = {
                    BansifyFeedback.click()
                    onOpenGitHub()
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 18.dp)
                ) {
                    Text("Open on GitHub", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun RankBadgePill(
    rank: Int,
    isCreatorFallback: Boolean = false
) {
    val (bg, fg) = when (rank) {
        1 -> Color(0xFFFEF3C7) to Color(0xFF92400E) // Gold
        2 -> Color(0xFFE5E7EB) to Color(0xFF374151) // Silver
        3 -> Color(0xFFFFEDD5) to Color(0xFF9A3412) // Bronze
        else -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = CircleShape,
        color = bg,
        border = if (rank in 1..3) BorderStroke(1.dp, fg.copy(alpha = 0.25f)) else null
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (rank in 1..3 || isCreatorFallback) {
                Icon(
                    imageVector = Icons.Outlined.EmojiEvents,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = "#$rank",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = fg
            )
        }
    }
}

@Composable
internal fun GitHubAvatarCircle(
    avatarUrl: String?,
    fallbackInitial: String,
    size: Dp,
    ringColor: Color
) {
    val context = LocalContext.current
    var bitmap by remember(avatarUrl) {
        mutableStateOf<Bitmap?>(DiscoverImageCache.peekMemory(avatarUrl))
    }

    LaunchedEffect(avatarUrl) {
        val url = avatarUrl?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (bitmap == null) {
            bitmap = DiscoverImageCache.load(context, url)
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer)
            .border(1.5.dp, ringColor.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null && !bmp.isRecycled) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "GitHub avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = fallbackInitial.take(1).uppercase(),
                fontSize = (size.value * 0.40f).sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}
