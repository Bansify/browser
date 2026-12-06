package com.bansify.browser.ui.screens.support

import android.content.Context
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BugReportContributionScreen(
    settings: BrowserSettings,
    activeTabUrl: String,
    adBlockedCount: Long,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvas = if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val activePastel = BansifyPastelPalette.Rose

    val prefs = remember { context.getSharedPreferences("bansify_support_store", Context.MODE_PRIVATE) }
    val contributions = remember {
        mutableStateListOf<SavedBugContribution>().apply { addAll(loadBugContributions(prefs)) }
    }

    val initialUrl = remember(activeTabUrl) {
        if (activeTabUrl.startsWith("http://") || activeTabUrl.startsWith("https://")) activeTabUrl else ""
    }

    var contributionType by rememberSaveable { mutableStateOf("Bug / Issue Report") }
    var severity by rememberSaveable { mutableStateOf("Medium") }
    var issueTitle by rememberSaveable { mutableStateOf("") }
    var affectedUrl by rememberSaveable { mutableStateOf(initialUrl) }
    var stepsToReproduce by rememberSaveable { mutableStateOf("") }
    var attachDiagnostics by rememberSaveable { mutableStateOf(true) }
    var lastSubmitted by remember { mutableStateOf<SavedBugContribution?>(null) }

    val contributionTypes = remember {
        listOf("Bug / Issue Report", "Broken Website", "Adblock Filter Miss", "UI / Layout Glitch", "FOSS / Translation Contribution")
    }
    val severities = remember { listOf("Low", "Medium", "High", "Critical") }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvas)
                .drawBehind {
                    drawAmbientSettingsCanvas(isDark = isDark, primaryPastel = activePastel, includeTopGradientWash = true)
                }
                .stepScrollSound()
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("bug_report_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "bug_report_header") {
                ExpressivePastelHeroHeader(
                    title = "Report bug & contribute",
                    subtitle = "Every bug report, broken site alert, or adblock filter miss helps improve Bansify Browser for everyone.",
                    icon = Icons.Outlined.BugReport,
                    pastel = activePastel,
                    badgeText = "CONTRIBUTION",
                    onBack = onBack,
                    inScrollableList = true
                )
                Spacer(Modifier.height(10.dp))
            }

            item(key = "bug_report_type_card") {
                ExpressiveSettingsSectionTitle("Contribution type & impact")
                ExpressiveGroupedCard(index = 0, totalCount = 3, pastel = activePastel) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "Select contribution category", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            contributionTypes.forEach { type ->
                                val selected = type == contributionType
                                val bg = if (selected) {
                                    if (isDark) activePastel.container else activePastel.onContainer
                                } else {
                                    if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHigh
                                }
                                val fg = if (selected) {
                                    if (isDark) activePastel.onContainer else Color.White
                                } else {
                                    onSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(BansifyTokens.FullShape)
                                        .background(bg)
                                        .clickable {
                                            BansifyFeedback.selection()
                                            contributionType = type
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp)
                                ) {
                                    Text(text = type, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        Text(text = "Severity / Priority", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            severities.forEach { level ->
                                val selected = level == severity
                                val bg = if (selected) {
                                    if (isDark) BansifyPastelPalette.Purple.container else BansifyPastelPalette.Purple.onContainer
                                } else {
                                    if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHigh
                                }
                                val fg = if (selected) {
                                    if (isDark) BansifyPastelPalette.Purple.onContainer else Color.White
                                } else {
                                    onSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(BansifyTokens.FullShape)
                                        .background(bg)
                                        .clickable {
                                            BansifyFeedback.selection()
                                            severity = level
                                        }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = level, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            item(key = "bug_report_fields_card") {
                ExpressiveGroupedCard(index = 1, totalCount = 3, pastel = activePastel) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = issueTitle,
                            onValueChange = { issueTitle = it },
                            label = { Text("Issue summary / contribution title") },
                            placeholder = { Text("e.g., Video player fullscreen button not responding on site") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("bug_report_title_input")
                        )
                        OutlinedTextField(
                            value = affectedUrl,
                            onValueChange = { affectedUrl = it },
                            label = { Text("Affected website URL (optional)") },
                            placeholder = { Text("https://example.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("bug_report_url_input")
                        )
                        OutlinedTextField(
                            value = stepsToReproduce,
                            onValueChange = { stepsToReproduce = it },
                            label = { Text("Steps to reproduce & expected behavior") },
                            placeholder = { Text("1. Open URL\n2. Tap button...\nExpected: Page loads cleanly without layout shift") },
                            minLines = 4,
                            maxLines = 8,
                            modifier = Modifier.fillMaxWidth().testTag("bug_report_steps_input")
                        )
                    }
                }
            }

            item(key = "bug_report_diagnostics_toggle") {
                ExpressiveGroupedCard(index = 2, totalCount = 3, pastel = activePastel) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                BansifyFeedback.selection()
                                attachDiagnostics = !attachDiagnostics
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(text = "Attach browser & WebView diagnostic metadata", color = onSurface, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Includes Android ${Build.VERSION.RELEASE}, ${Build.MODEL}, ${config.densityDpi} DPI & AdBlock ($adBlockedCount blocked)",
                                color = onVariant,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        BansifyPillSwitch(checked = attachDiagnostics, onCheckedChange = { attachDiagnostics = it })
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            item(key = "bug_report_submit_cta") {
                val primaryBg = if (isDark) BansifyTokens.DarkPrimaryContainer else BansifyTokens.LightPrimary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(BansifyTokens.FullShape)
                        .background(primaryBg)
                        .clickable {
                            BansifyFeedback.click()
                            val cleanTitle = issueTitle.trim().ifBlank { "$contributionType ($severity)" }
                            val cleanSteps = stepsToReproduce.trim().ifBlank { "Reported via Bansify in-app contribution tool." }
                            val entry = saveBugContribution(
                                prefs = prefs,
                                contributionType = contributionType,
                                severity = severity,
                                title = cleanTitle,
                                affectedUrl = affectedUrl.trim(),
                                steps = cleanSteps,
                                attachDiagnostics = attachDiagnostics,
                                settings = settings,
                                densityDpi = config.densityDpi,
                                adBlockedCount = adBlockedCount
                            )
                            contributions.add(0, entry)
                            lastSubmitted = entry
                            issueTitle = ""
                            stepsToReproduce = ""
                            onShowSnackbar("Contribution ${entry.id} recorded! Thank you for helping improve Bansify.")
                        }
                        .testTag("bug_report_submit_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(imageVector = Icons.Outlined.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(text = "Submit Report & Contribution", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            lastSubmitted?.let { submitted ->
                item(key = "bug_report_submitted_card") {
                    SupportSubmittedPayloadCard(
                        icon = Icons.Outlined.Verified,
                        headerTitle = "Contributor Report ${submitted.id}",
                        shareSubject = "Bansify Bug Report ${submitted.id}: ${submitted.title}",
                        jsonPayload = submitted.jsonPayload,
                        isDark = isDark,
                        context = context,
                        onShowSnackbar = onShowSnackbar
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (contributions.isNotEmpty()) {
                item(key = "bug_report_history_title") {
                    ExpressiveSettingsSectionTitle("Your contributions (${contributions.size})")
                }
                items(count = contributions.size, key = { idx -> contributions[idx].id }) { idx ->
                    val item = contributions[idx]
                    ExpressiveGroupedCard(index = idx, totalCount = contributions.size, pastel = activePastel) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "${item.title} • [${item.severity}]", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(text = "${item.id} • ${item.timestamp}", color = onVariant, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            if (item.affectedUrl.isNotBlank()) {
                                Text(
                                    text = item.affectedUrl,
                                    color = if (isDark) activePastel.container else activePastel.onContainer,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Text(text = item.steps, color = onVariant, fontSize = 12.5.sp)
                        }
                    }
                }
            }
        }
    }
}
