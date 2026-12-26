package com.bansify.browser.ui.screens.support

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.GitHubCommunityRepository
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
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
 * Dual Creator cards (`@BansifyOfficial` and Pawan Kumar Meena / `@PawanGothwaad`)
 * plus live GitHub Contributors & Issue Reporters leaderboard.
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
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Contributors, 1 = Issue Reporters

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
                backTestTag = "community_credits_back_button"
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
                item(key = "creators_section_heading") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        ExpressiveSettingsSectionTitle("Creators")
                        TextButton(
                            onClick = { refreshLeaderboard(force = true) },
                            modifier = Modifier.testTag("community_credits_refresh_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = stringResource(R.string.community_credits_refresh))
                        }
                    }
                }

                item(key = "creator_card_bansify") {
                    CreatorProfileCard(
                        displayName = snapshot?.creator?.name?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.CREATOR_USERNAME,
                        username = snapshot?.creator?.login?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.CREATOR_USERNAME,
                        bio = snapshot?.creator?.bio?.takeIf { it.isNotBlank() }
                            ?: "Official creator of Bansify Browser.",
                        avatarUrl = snapshot?.creator?.avatarUrl,
                        fallbackInitial = "B",
                        pastel = BansifyPastelPalette.Purple,
                        testTag = "community_creator_card_bansify",
                        onClick = {
                            onOpenUrl(snapshot?.creator?.htmlUrl ?: GitHubCommunityRepository.CREATOR_PROFILE_URL)
                        }
                    )
                }

                item(key = "creator_card_pawan") {
                    CreatorProfileCard(
                        displayName = snapshot?.manager?.name?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.MANAGER_DISPLAY_NAME,
                        username = snapshot?.manager?.login?.takeIf { it.isNotBlank() }
                            ?: GitHubCommunityRepository.MANAGER_USERNAME,
                        bio = snapshot?.manager?.bio?.takeIf { it.isNotBlank() }
                            ?: "Creator of Bansify Browser.",
                        avatarUrl = snapshot?.manager?.avatarUrl,
                        fallbackInitial = "P",
                        pastel = BansifyPastelPalette.Peach,
                        testTag = "community_creator_card_pawan",
                        onClick = {
                            onOpenUrl(snapshot?.manager?.htmlUrl ?: GitHubCommunityRepository.MANAGER_PROFILE_URL)
                        }
                    )
                }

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
                                    text = "No public GitHub issue reporters found yet.",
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
                    }
                }
            }
        }
    }
}
