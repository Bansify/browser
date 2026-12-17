package com.bansify.browser.browser.gecko

import com.bansify.browser.browser.GeckoEngineController
import com.bansify.browser.data.BrowserSettings
import com.bansify.browser.data.PasswordCrypto

/**
 * Isolated JavaScript bridge utilities for Mozilla [org.mozilla.geckoview.GeckoSession] tabs.
 *
 * Uses GeckoView DOM script evaluation alongside engine-independent helpers such as
 * [PasswordCrypto.buildFillCredentialJs].
 */
object GeckoJsBridge {

    /**
     * Fills a saved credential ([username], [plainPassword]) into the active login form
     * inside the GeckoView session for [tabId].
     */
    fun fillCredentialInTab(
        tabId: String,
        username: String,
        plainPassword: String
    ): Boolean {
        val managed = GeckoSessionRegistry.getManaged(tabId) ?: return false
        if (!managed.isIncognito) {
            val currentOrigin = PasswordCrypto.extractOrigin(managed._url.value)
            if (currentOrigin.startsWith("https://", ignoreCase = true) &&
                EngineCookieSyncBridge.fillCredentialInGecko(currentOrigin, username, plainPassword)
            ) {
                return true
            }
        }
        val session = managed.session
        val script = PasswordCrypto.buildFillCredentialJs(username, plainPassword).trim()
        if (script.isEmpty()) return false
        return runCatching {
            val jsUri = if (script.startsWith("javascript:", ignoreCase = true)) {
                script
            } else {
                "javascript:(function(){try{$script;}catch(_){}})();"
            }
            session.loadUri(jsUri)
            true
        }.getOrDefault(false)
    }

    /**
     * Applies the Bansify privacy hardening DOM script (Sec-GPC, Resist Fingerprinting when enabled)
     * to a GeckoView session after page load when JavaScript is enabled.
     */
    fun injectPrivacyDomHardeningIfEnabled(
        tabId: String,
        isDesktop: Boolean,
        settings: BrowserSettings
    ) {
        if (!settings.javascriptEnabled) return
        val enableGpc = settings.doNotTrackEnabled || settings.geckoEtpLevel != com.bansify.browser.data.GeckoEtpLevel.OFF
        if (!settings.geckoResistFingerprinting && !enableGpc) return
        val session = GeckoSessionRegistry.getSession(tabId) ?: return
        runCatching {
            val script = GeckoEngineController.buildEngineDomBridgeJs(
                isDesktop = isDesktop,
                resistFingerprinting = settings.geckoResistFingerprinting,
                globalPrivacyControl = enableGpc
            ).trim()
            if (script.isNotEmpty()) {
                session.loadUri("javascript:$script")
            }
        }
    }
}
