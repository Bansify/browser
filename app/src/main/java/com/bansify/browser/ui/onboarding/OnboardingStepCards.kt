package com.bansify.browser.ui.onboarding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bansify.browser.R
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.feedback.BansifyFeedback
import com.bansify.browser.ui.components.BansifyPastelPair
import com.bansify.browser.ui.components.BansifyPastelPalette
import com.bansify.browser.ui.components.BansifyPillSwitch
import com.bansify.browser.ui.components.ExpressiveGroupedCard
import com.bansify.browser.ui.components.ExpressivePastelIconBadge

@Composable
internal fun OnboardingStepBody(
    step: Int,
    defaultBrowserHeld: Boolean,
    settings: BrowserSettings,
    isDark: Boolean,
    onSurface: Color,
    onVariant: Color,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val activePastel = stepPastelPair(step)
    val activePrivacyCount = listOf(
        settings.adBlockEnabled,
        settings.httpsFirstEnabled,
        settings.doNotTrackEnabled
    ).count { it }

    OnboardingExpressiveHeroCard(
        step = step,
        pastel = activePastel,
        isDark = isDark,
        defaultBrowserHeld = defaultBrowserHeld,
        activePrivacyCount = activePrivacyCount,
        onSurface = onSurface,
        onVariant = onVariant
    )

    Spacer(Modifier.height(8.dp))

    when (step) {
        0 -> {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                OnboardingFeatureHighlightCard(
                    index = 0,
                    totalCount = 3,
                    icon = Icons.Outlined.Block,
                    pastel = BansifyPastelPalette.Purple,
                    groupPastel = activePastel,
                    title = stringResource(R.string.onboarding_privacy_adblock_title),
                    subtitle = stringResource(R.string.onboarding_privacy_adblock_sub),
                    onSurface = onSurface,
                    onVariant = onVariant
                )
                OnboardingFeatureHighlightCard(
                    index = 1,
                    totalCount = 3,
                    icon = Icons.Outlined.Lock,
                    pastel = BansifyPastelPalette.Mint,
                    groupPastel = activePastel,
                    title = stringResource(R.string.onboarding_privacy_https_title),
                    subtitle = stringResource(R.string.onboarding_privacy_https_sub),
                    onSurface = onSurface,
                    onVariant = onVariant
                )
                OnboardingFeatureHighlightCard(
                    index = 2,
                    totalCount = 3,
                    icon = Icons.Outlined.AutoAwesome,
                    pastel = BansifyPastelPalette.Peach,
                    groupPastel = activePastel,
                    title = stringResource(R.string.appearance_title),
                    subtitle = "Material 3 Expressive themes, custom DPI & tactile audio-haptics.",
                    onSurface = onSurface,
                    onVariant = onVariant
                )
            }
        }

        1 -> {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                OnboardingFeatureHighlightCard(
                    index = 0,
                    totalCount = 2,
                    icon = Icons.Outlined.VerifiedUser,
                    pastel = BansifyPastelPalette.Mint,
                    groupPastel = activePastel,
                    title = stringResource(R.string.default_browser_title),
                    subtitle = stringResource(R.string.default_browser_description),
                    onSurface = onSurface,
                    onVariant = onVariant
                )
                OnboardingFeatureHighlightCard(
                    index = 1,
                    totalCount = 2,
                    icon = Icons.Outlined.CheckCircle,
                    pastel = if (defaultBrowserHeld) BansifyPastelPalette.Mint else BansifyPastelPalette.Cyan,
                    groupPastel = activePastel,
                    title = if (defaultBrowserHeld) {
                        stringResource(R.string.onboarding_default_already_set)
                    } else {
                        stringResource(R.string.onboarding_set_default)
                    },
                    subtitle = if (defaultBrowserHeld) {
                        stringResource(R.string.default_browser_already_default)
                    } else {
                        stringResource(R.string.default_browser_open_settings)
                    },
                    onSurface = onSurface,
                    onVariant = onVariant
                )
            }
        }

        2 -> {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                OnboardingExpressiveSwitchCard(
                    index = 0,
                    totalCount = 3,
                    icon = Icons.Outlined.Block,
                    pastel = BansifyPastelPalette.Purple,
                    groupPastel = activePastel,
                    title = stringResource(R.string.onboarding_privacy_adblock_title),
                    subtitle = stringResource(R.string.onboarding_privacy_adblock_sub),
                    checked = settings.adBlockEnabled,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    testTag = "onboarding_switch_adblock",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(adBlockEnabled = enabled) }
                    }
                )
                OnboardingExpressiveSwitchCard(
                    index = 1,
                    totalCount = 3,
                    icon = Icons.Outlined.Lock,
                    pastel = BansifyPastelPalette.Mint,
                    groupPastel = activePastel,
                    title = stringResource(R.string.onboarding_privacy_https_title),
                    subtitle = stringResource(R.string.onboarding_privacy_https_sub),
                    checked = settings.httpsFirstEnabled,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    testTag = "onboarding_switch_https",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(httpsFirstEnabled = enabled) }
                    }
                )
                OnboardingExpressiveSwitchCard(
                    index = 2,
                    totalCount = 3,
                    icon = Icons.Outlined.VisibilityOff,
                    pastel = BansifyPastelPalette.Blue,
                    groupPastel = activePastel,
                    title = stringResource(R.string.onboarding_privacy_dnt_title),
                    subtitle = stringResource(R.string.onboarding_privacy_dnt_sub),
                    checked = settings.doNotTrackEnabled,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    testTag = "onboarding_switch_dnt",
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(doNotTrackEnabled = enabled) }
                    }
                )
            }
        }

        else -> {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                OnboardingFeatureHighlightCard(
                    index = 0,
                    totalCount = 3,
                    icon = Icons.Outlined.Bookmarks,
                    pastel = BansifyPastelPalette.Cyan,
                    groupPastel = activePastel,
                    title = stringResource(R.string.bookmarks),
                    subtitle = stringResource(R.string.bookmarks_sign_in_to_sync),
                    onSurface = onSurface,
                    onVariant = onVariant
                )
                OnboardingFeatureHighlightCard(
                    index = 1,
                    totalCount = 3,
                    icon = Icons.Outlined.Key,
                    pastel = BansifyPastelPalette.Purple,
                    groupPastel = activePastel,
                    title = stringResource(R.string.autofill_passwords_title),
                    subtitle = "Encrypted credentials sync safely across your signed-in devices.",
                    onSurface = onSurface,
                    onVariant = onVariant
                )
                OnboardingFeatureHighlightCard(
                    index = 2,
                    totalCount = 3,
                    icon = Icons.Outlined.Shield,
                    pastel = BansifyPastelPalette.Peach,
                    groupPastel = activePastel,
                    title = stringResource(R.string.onboarding_account_history_note),
                    subtitle = "Browsing history stays strictly on your device for privacy.",
                    onSurface = onSurface,
                    onVariant = onVariant
                )
            }
        }
    }
}

@Composable
private fun OnboardingFeatureHighlightCard(
    index: Int,
    totalCount: Int,
    icon: ImageVector,
    pastel: BansifyPastelPair,
    groupPastel: BansifyPastelPair,
    title: String,
    subtitle: String,
    onSurface: Color,
    onVariant: Color
) {
    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        pastel = groupPastel,
        artSeed = index + totalCount * 3
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressivePastelIconBadge(
                icon = icon,
                pastel = pastel,
                size = 38.dp,
                iconSize = 19.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    color = onVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun OnboardingExpressiveSwitchCard(
    index: Int,
    totalCount: Int,
    icon: ImageVector,
    pastel: BansifyPastelPair,
    groupPastel: BansifyPastelPair,
    title: String,
    subtitle: String,
    checked: Boolean,
    onSurface: Color,
    onVariant: Color,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        pastel = groupPastel,
        artSeed = 7
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    BansifyFeedback.selection()
                    onCheckedChange(!checked)
                }
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressivePastelIconBadge(
                icon = icon,
                pastel = pastel,
                size = 38.dp,
                iconSize = 19.dp
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    color = onVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2
                )
            }
            Spacer(Modifier.width(10.dp))
            BansifyPillSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}
