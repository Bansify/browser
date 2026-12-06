package com.bansify.browser.ui.screens.support

import android.content.Context
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.BuildConfig
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.feedback.stepScrollSound
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelHeroHeader
import com.bansify.browser.ui.components.LocalExpressiveSurfacePastel
import com.bansify.browser.ui.components.buildPolarFlowerPath
import com.bansify.browser.ui.components.buildScallop12Path
import com.bansify.browser.ui.components.buildWaveRibbonPath
import com.bansify.browser.ui.components.drawAmbientSettingsCanvas
import com.bansify.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.bansify.browser.ui.screens.settings.BansifyTokens
import com.bansify.browser.ui.theme.LocalIsDarkBrowserTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeedbackRatingScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvas = if (isDark) BansifyTokens.DarkBackground else BansifyTokens.LightBackground
    val container = if (isDark) BansifyTokens.DarkContainer else BansifyTokens.LightContainer
    val onSurface = if (isDark) BansifyTokens.DarkOnSurface else BansifyTokens.LightOnSurface
    val onVariant = if (isDark) BansifyTokens.DarkOnSurfaceVariant else BansifyTokens.LightOnSurfaceVariant
    val activePastel = BansifyPastelPalette.Peach

    val prefs = remember { context.getSharedPreferences("bansify_support_store", Context.MODE_PRIVATE) }
    val savedEntries = remember {
        mutableStateListOf<SavedFeedbackEntry>().apply { addAll(loadSavedFeedbackEntries(prefs)) }
    }

    var selectedStars by rememberSaveable { mutableIntStateOf(5) }
    var selectedCategory by rememberSaveable { mutableStateOf("UI & Design") }
    var feedbackMessage by rememberSaveable { mutableStateOf("") }
    var contactHandle by rememberSaveable { mutableStateOf("") }
    var includeDeviceMeta by rememberSaveable { mutableStateOf(true) }
    var lastSubmittedEntry by remember { mutableStateOf<SavedFeedbackEntry?>(null) }

    val categories = remember {
        listOf("UI & Design", "Speed & Performance", "Ad Blocker", "Tab Switcher", "Sync & Account", "Sound & Haptics", "Feature Request")
    }

    val ratingHeadline = when (selectedStars) {
        5 -> "5 ★ — Loved it! Fast, Private & Expressive"
        4 -> "4 ★ — Great browser experience"
        3 -> "3 ★ — Good, with room for polish"
        2 -> "2 ★ — Needs improvement"
        else -> "1 ★ — Encountered major issues"
    }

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
                .testTag("feedback_rating_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "feedback_header") {
                ExpressivePastelHeroHeader(
                    title = "Rate & send feedback",
                    subtitle = "Give Bansify Browser a star rating and share your feedback directly inside the app.",
                    icon = Icons.Outlined.RateReview,
                    pastel = activePastel,
                    badgeText = "$selectedStars / 5 ★",
                    onBack = onBack,
                    inScrollableList = true
                )
                Spacer(Modifier.height(10.dp))
            }

            item(key = "feedback_star_card") {
                val border = if (isDark) activePastel.container.copy(alpha = 0.25f) else activePastel.onContainer.copy(alpha = 0.14f)
                Surface(
                    shape = BansifyTokens.CardShape,
                    color = container,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(BansifyTokens.CardShape)
                        .border(1.dp, border, BansifyTokens.CardShape)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawPath(
                                    path = buildWaveRibbonPath(size.width, size.height, startXRatio = 0.28f, crestRatio = 0.35f),
                                    color = if (isDark) activePastel.container.copy(alpha = 0.10f) else activePastel.container.copy(alpha = 0.45f)
                                )
                                drawPath(
                                    path = buildPolarFlowerPath(
                                        cx = size.width - 24.dp.toPx(),
                                        cy = 24.dp.toPx(),
                                        baseRadius = 42.dp.toPx(),
                                        amplitude = 7.dp.toPx(),
                                        petals = 12,
                                        phaseRad = 0.25f
                                    ),
                                    color = if (isDark) activePastel.container.copy(alpha = 0.12f) else activePastel.container.copy(alpha = 0.65f)
                                )
                            }
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "How would you rate Bansify Browser?",
                            color = onSurface,
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (star in 1..5) {
                                val isFilled = star <= selectedStars
                                val starFill = if (isFilled) {
                                    if (isDark) activePastel.container else Color(0xFFFFB300)
                                } else {
                                    if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHigh
                                }
                                val starIconTint = if (isFilled) {
                                    if (isDark) activePastel.onContainer else Color.White
                                } else {
                                    onVariant
                                }
                                Box(
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clickable {
                                            BansifyFeedback.selection()
                                            selectedStars = star
                                        }
                                        .testTag("feedback_star_$star"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val flower = buildScallop12Path(size)
                                        drawPath(path = flower, color = starFill)
                                        drawPath(path = flower, color = border, style = Stroke(width = 1.2.dp.toPx()))
                                    }
                                    Icon(
                                        imageVector = if (isFilled) Icons.Filled.Star else Icons.Outlined.StarOutline,
                                        contentDescription = "$star stars",
                                        tint = starIconTint,
                                        modifier = Modifier.size(25.dp)
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(BansifyTokens.FullShape)
                                .background(if (isDark) BansifyTokens.DarkContainerHighest else activePastel.container.copy(alpha = 0.85f))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = ratingHeadline,
                                color = if (isDark) activePastel.container else activePastel.onContainer,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            item(key = "feedback_form_section") {
                ExpressiveSettingsSectionTitle("Your feedback details")
                ExpressiveGroupedCard(index = 0, totalCount = 2, pastel = activePastel) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(text = "What area is your feedback about?", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            categories.forEach { category ->
                                val selected = category == selectedCategory
                                val chipBg = if (selected) {
                                    if (isDark) activePastel.container else activePastel.onContainer
                                } else {
                                    if (isDark) BansifyTokens.DarkContainerHighest else BansifyTokens.LightContainerHigh
                                }
                                val chipFg = if (selected) {
                                    if (isDark) activePastel.onContainer else Color.White
                                } else {
                                    onSurface
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(BansifyTokens.FullShape)
                                        .background(chipBg)
                                        .clickable {
                                            BansifyFeedback.selection()
                                            selectedCategory = category
                                        }
                                        .padding(horizontal = 13.dp, vertical = 7.dp)
                                ) {
                                    Text(text = category, color = chipFg, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = feedbackMessage,
                            onValueChange = { feedbackMessage = it },
                            label = { Text("Write your feedback or suggestion") },
                            placeholder = { Text("Tell us what you love, what feels fast, or what we should improve...") },
                            minLines = 4,
                            maxLines = 7,
                            modifier = Modifier.fillMaxWidth().testTag("feedback_message_input")
                        )

                        OutlinedTextField(
                            value = contactHandle,
                            onValueChange = { contactHandle = it },
                            label = { Text("Email or GitHub / Telegram handle (optional)") },
                            placeholder = { Text("you@example.com or @username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("feedback_contact_input")
                        )
                    }
                }
            }

            item(key = "feedback_meta_toggle") {
                ExpressiveGroupedCard(index = 1, totalCount = 2, pastel = activePastel) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                BansifyFeedback.selection()
                                includeDeviceMeta = !includeDeviceMeta
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(text = "Include app version & device form-factor", color = onSurface, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            Text(
                                text = "Attaches v${BuildConfig.VERSION_NAME}, ${settings.deviceFormFactor.displayName} mode & Android ${Build.VERSION.RELEASE}",
                                color = onVariant,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        BansifyPillSwitch(checked = includeDeviceMeta, onCheckedChange = { includeDeviceMeta = it })
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            item(key = "feedback_submit_cta") {
                val primaryBg = if (isDark) BansifyTokens.DarkPrimaryContainer else BansifyTokens.LightPrimary
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(BansifyTokens.FullShape)
                        .background(primaryBg)
                        .clickable {
                            BansifyFeedback.click()
                            val cleanMsg = feedbackMessage.trim().ifBlank { "$selectedStars-star rating for $selectedCategory" }
                            val entry = saveFeedbackSubmission(
                                prefs = prefs,
                                stars = selectedStars,
                                category = selectedCategory,
                                message = cleanMsg,
                                contact = contactHandle.trim(),
                                includeMeta = includeDeviceMeta,
                                settings = settings
                            )
                            savedEntries.add(0, entry)
                            lastSubmittedEntry = entry
                            feedbackMessage = ""
                            onShowSnackbar("Thank you! Your $selectedStars★ feedback (${entry.id}) has been saved.")
                        }
                        .testTag("feedback_submit_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(imageVector = Icons.Outlined.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(text = "Submit $selectedStars★ Feedback", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(14.dp))
            }

            lastSubmittedEntry?.let { submitted ->
                item(key = "feedback_submitted_preview") {
                    SupportSubmittedPayloadCard(
                        icon = Icons.Outlined.CheckCircle,
                        headerTitle = "Feedback Queued (${submitted.id})",
                        shareSubject = "Bansify Browser Feedback ${submitted.id}",
                        jsonPayload = submitted.jsonPayload,
                        isDark = isDark,
                        context = context,
                        onShowSnackbar = onShowSnackbar
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }

            if (savedEntries.isNotEmpty()) {
                item(key = "feedback_history_title") {
                    ExpressiveSettingsSectionTitle("Your submitted feedback (${savedEntries.size})")
                }
                items(count = savedEntries.size, key = { idx -> savedEntries[idx].id }) { idx ->
                    val item = savedEntries[idx]
                    ExpressiveGroupedCard(index = idx, totalCount = savedEntries.size, pastel = activePastel) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "${"★".repeat(item.stars)} • ${item.category}", color = onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(text = "${item.id} • ${item.timestamp}", color = onVariant, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                            }
                            Text(text = item.message, color = onVariant, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
    }
}
