package com.bansify.browser

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.bansify.browser.data.GitHubCommunityRepository
import com.bansify.browser.ui.components.MenuRowHitTarget
import com.bansify.browser.ui.components.resolveMenuHitKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubCommunityAndMenuHitTest {

    @Test
    fun parseCreatorProfile_fallsBackToLoginWhenNameAndBioAreNull() {
        val raw = """
            {
              "login": "auroftech",
              "name": null,
              "avatar_url": "https://avatars.githubusercontent.com/u/1?v=4",
              "bio": null,
              "html_url": "https://github.com/auroftech",
              "public_repos": 12,
              "followers": 34
            }
        """.trimIndent()

        val profile = GitHubCommunityRepository.parseCreatorProfile(raw)
        assertNotNull(profile)
        assertEquals("auroftech", profile!!.login)
        assertEquals("auroftech", profile.name)
        assertEquals("", profile.bio)
        assertEquals(12, profile.publicRepos)
        assertEquals(34, profile.followers)
    }

    @Test
    fun parseContributors_sortsDescendingExcludesBotsAndFlagsCreator() {
        val raw = """
            [
              {"login": "dependabot[bot]", "type": "Bot", "contributions": 999, "avatar_url": "", "html_url": ""},
              {"login": "alice", "type": "User", "contributions": 25, "avatar_url": "a", "html_url": "https://github.com/alice"},
              {"login": "auroftech", "type": "User", "contributions": 140, "avatar_url": "b", "html_url": "https://github.com/auroftech"},
              {"login": "bob", "type": "User", "contributions": 40, "avatar_url": "c", "html_url": "https://github.com/bob"}
            ]
        """.trimIndent()

        val ranked = GitHubCommunityRepository.parseContributors(raw)
        assertEquals(3, ranked.size)
        assertEquals(1, ranked[0].rank)
        assertEquals("auroftech", ranked[0].login)
        assertTrue(ranked[0].isCreator)
        assertEquals(2, ranked[1].rank)
        assertEquals("bob", ranked[1].login)
        assertFalse(ranked[1].isCreator)
        assertEquals(3, ranked[2].rank)
        assertEquals("alice", ranked[2].login)
    }

    @Test
    fun parseIssuesSummary_excludesPullRequestsAndRanksReportersAndIssues() {
        val raw = """
            [
              {
                "number": 10,
                "title": "PR should be excluded",
                "state": "open",
                "comments": 99,
                "pull_request": {"url": "https://api.github.com/repos/Bansify/browser/pulls/10"},
                "user": {"login": "pr-user", "avatar_url": "", "html_url": ""}
              },
              {
                "number": 1,
                "title": "External links",
                "state": "closed",
                "comments": 7,
                "user": {"login": "reporterA", "avatar_url": "u1", "html_url": "https://github.com/reporterA"}
              },
              {
                "number": 2,
                "title": "Dark mode dimming",
                "state": "open",
                "comments": 12,
                "user": {"login": "reporterA", "avatar_url": "u1", "html_url": "https://github.com/reporterA"}
              },
              {
                "number": 3,
                "title": "Feature request",
                "state": "open",
                "comments": 2,
                "user": {"login": "reporterB", "avatar_url": "u2", "html_url": "https://github.com/reporterB"}
              }
            ]
        """.trimIndent()

        val summary = GitHubCommunityRepository.parseIssuesSummary(raw)
        assertEquals(3, summary.totalIssues)
        assertEquals(21, summary.totalComments)
        assertEquals(2, summary.reporters.size)

        val topReporter = summary.reporters[0]
        assertEquals(1, topReporter.rank)
        assertEquals("reporterA", topReporter.login)
        assertEquals(2, topReporter.issuesCreated)
        assertEquals(1, topReporter.openIssues)
        assertEquals(1, topReporter.closedIssues)
        assertEquals(19, topReporter.commentsReceived)

        assertEquals(2, summary.topIssues[0].number)
        assertEquals(12, summary.topIssues[0].commentsCount)
    }

    @Test
    fun resolveMenuHitKey_respectsExactBoundsAndDisabledRows() {
        val menuBounds = Rect(left = 100f, top = 50f, right = 348f, bottom = 300f)
        val targets = mapOf(
            "menu_new_tab" to MenuRowHitTarget(
                bounds = Rect(100f, 90f, 348f, 134f),
                enabled = true,
                onAction = {}
            ),
            "menu_share" to MenuRowHitTarget(
                bounds = Rect(100f, 140f, 348f, 184f),
                enabled = false,
                onAction = {}
            ),
            "menu_settings" to MenuRowHitTarget(
                bounds = Rect(100f, 200f, 348f, 244f),
                enabled = true,
                onAction = {}
            )
        )

        // Inside enabled row
        assertEquals("menu_new_tab", resolveMenuHitKey(Offset(200f, 110f), menuBounds, targets))
        assertEquals("menu_settings", resolveMenuHitKey(Offset(320f, 220f), menuBounds, targets))

        // Outside menu horizontally / vertically returns null (never clamps to a wrong row)
        assertNull(resolveMenuHitKey(Offset(99f, 110f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(360f, 220f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(200f, 20f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(200f, 350f), menuBounds, targets))

        // Gap between rows returns null
        assertNull(resolveMenuHitKey(Offset(200f, 137f), menuBounds, targets))

        // Disabled row returns null
        assertNull(resolveMenuHitKey(Offset(200f, 160f), menuBounds, targets))

        // Missing menu bounds returns null
        assertNull(resolveMenuHitKey(Offset(200f, 110f), null, targets))
    }
}
