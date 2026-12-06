package com.bansify.browser.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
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
import com.bansify.browser.ui.screens.settings.BansifyTokens

@Composable
internal fun OnboardingStepBody(
    step: Int,
    stepIndicatorText: String,
    defaultBrowserHeld: Boolean,
    settings: BrowserSettings,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    accent: Color,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val heroIcon: ImageVector = when (step) {
        0 -> Icons.Outlined.Language
        1 -> Icons.Outlined.CheckCircle
        2 -> Icons.Outlined.Shield
        else -> Icons.Outlined.AccountCircle
    }
    val heroBadgeBg: Color = when (step) {
        0 -> BansifyTokens.CardPurple
        1 -> BansifyTokens.CardMint
        2 -> BansifyTokens.CardBlue
        else -> BansifyTokens.CardCyan
    }
    val heroBadgeFg: Color = when (step) {
        0 -> BansifyTokens.OnCardPurple
        1 -> BansifyTokens.OnCardMint
        2 -> BansifyTokens.OnCardBlue
        else -> BansifyTokens.OnCardCyan
    }

    Box(
        modifier = Modifier
            .size(56.dp)
            .background(heroBadgeBg, BansifyTokens.BadgeShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = heroIcon,
            contentDescription = null,
            tint = heroBadgeFg,
            modifier = Modifier.size(28.dp)
        )
    }

    Spacer(Modifier.height(20.dp))

    if (step == 0) {
        Text(
            text = stringResource(R.string.onboarding_welcome_brand),
            color = accent,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
    }

    Text(
        text = when (step) {
            0 -> stringResource(R.string.onboarding_welcome_title)
            1 -> stringResource(R.string.onboarding_default_title)
            2 -> stringResource(R.string.onboarding_privacy_title)
            else -> stringResource(R.string.onboarding_account_title)
        },
        color = onSurface,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        fontWeight = FontWeight.Medium
    )

    Spacer(Modifier.height(8.dp))

    Text(
        text = stepIndicatorText,
        color = onVariant,
        fontSize = 13.sp
    )

    Spacer(Modifier.height(14.dp))

    Text(
        text = when (step) {
            0 -> stringResource(R.string.onboarding_welcome_body)
            1 -> stringResource(R.string.onboarding_default_body)
            2 -> stringResource(R.string.onboarding_privacy_body)
            else -> stringResource(R.string.onboarding_account_body)
        },
        color = onVariant,
        fontSize = 14.sp,
        lineHeight = 20.sp
    )

    if (step == 1 && defaultBrowserHeld) {
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(container, BansifyTokens.CardShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(BansifyTokens.CardMint, BansifyTokens.BadgeShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = BansifyTokens.OnCardMint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.onboarding_default_already_set),
                color = onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }

    if (step == 2) {
        Spacer(Modifier.height(20.dp))
        OnboardingPrivacyRow(
            icon = Icons.Outlined.Block,
            badge = BansifyTokens.CardPurple,
            onBadge = BansifyTokens.OnCardPurple,
            title = stringResource(R.string.onboarding_privacy_adblock_title),
            subtitle = stringResource(R.string.onboarding_privacy_adblock_sub),
            checked = settings.adBlockEnabled,
            container = container,
            onSurface = onSurface,
            onVariant = onVariant,
            testTag = "onboarding_switch_adblock",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(adBlockEnabled = enabled) }
            }
        )
        Spacer(Modifier.height(8.dp))
        OnboardingPrivacyRow(
            icon = Icons.Outlined.Lock,
            badge = BansifyTokens.CardMint,
            onBadge = BansifyTokens.OnCardMint,
            title = stringResource(R.string.onboarding_privacy_https_title),
            subtitle = stringResource(R.string.onboarding_privacy_https_sub),
            checked = settings.httpsFirstEnabled,
            container = container,
            onSurface = onSurface,
            onVariant = onVariant,
            testTag = "onboarding_switch_https",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(httpsFirstEnabled = enabled) }
            }
        )
        Spacer(Modifier.height(8.dp))
        OnboardingPrivacyRow(
            icon = Icons.Outlined.VisibilityOff,
            badge = BansifyTokens.CardBlue,
            onBadge = BansifyTokens.OnCardBlue,
            title = stringResource(R.string.onboarding_privacy_dnt_title),
            subtitle = stringResource(R.string.onboarding_privacy_dnt_sub),
            checked = settings.doNotTrackEnabled,
            container = container,
            onSurface = onSurface,
            onVariant = onVariant,
            testTag = "onboarding_switch_dnt",
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(doNotTrackEnabled = enabled) }
            }
        )
    }

    if (step == 3) {
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(container, BansifyTokens.CardShape)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(BansifyTokens.CardPeach, BansifyTokens.BadgeShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = BansifyTokens.OnCardPeach,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = stringResource(R.string.onboarding_account_history_note),
                color = onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
internal fun OnboardingPrivacyRow(
    icon: ImageVector,
    badge: Color,
    onBadge: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    container: Color,
    onSurface: Color,
    onVariant: Color,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, BansifyTokens.CardShape)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(badge, BansifyTokens.BadgeShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = onBadge,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = onVariant,
                fontSize = 13.sp
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
