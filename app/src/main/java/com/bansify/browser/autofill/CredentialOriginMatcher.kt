package com.bansify.browser.autofill

import android.content.Context
import java.util.Locale

/**
 * Pure matching helpers for system-wide Autofill & Credential Provider requests.
 *
 * Handles:
 * - Exact origin and `www.` / subdomain equivalence for websites (while rejecting public suffixes).
 * - Safe exact `androidapp://<packageName>` matching for native Android apps (zero TLD guessing
 *   so an unrelated app package can never receive a website password).
 * - Reading `never_save_origins` from the fast boot cache SharedPreferences.
 */
object CredentialOriginMatcher {

    const val ANDROID_APP_SCHEME = "androidapp://"
    private const val BOOT_CACHE_PREFS = "bansify_boot_cache"
    private const val KEY_NEVER_SAVE_ORIGINS = "never_save_origins"

    private val MULTI_PART_PUBLIC_SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "net.uk",
        "co.in", "net.in", "org.in", "gen.in", "firm.in", "ind.in", "ac.in", "gov.in",
        "com.au", "net.au", "org.au", "edu.au", "gov.au",
        "co.jp", "ne.jp", "or.jp", "ac.jp", "ed.jp", "go.jp",
        "com.br", "net.br", "org.br", "gov.br",
        "co.nz", "org.nz", "net.nz", "ac.nz",
        "co.za", "org.za", "net.za",
        "com.mx", "org.mx", "net.mx",
        "com.cn", "net.cn", "org.cn", "gov.cn",
        "com.tw", "org.tw", "net.tw",
        "com.hk", "org.hk", "net.hk",
        "com.sg", "org.sg", "net.sg",
        "co.kr", "or.kr", "ne.kr",
        "com.tr", "org.tr", "net.tr",
        "com.ar", "org.ar",
        "co.id", "or.id", "web.id",
        "com.my", "net.my", "org.my",
        "com.ph", "net.ph", "org.ph",
        "com.vn", "net.vn", "org.vn",
        "co.th", "or.th", "in.th",
        "github.io", "gitlab.io", "pages.dev", "workers.dev",
        "web.app", "firebaseapp.com", "vercel.app", "netlify.app",
        "appspot.com", "azurewebsites.net", "amazonaws.com", "cloudfront.net",
        "onrender.com", "herokuapp.com", "fly.dev", "railway.app",
        "glitch.me", "replit.app", "blogspot.com", "myshopify.com",
        "notion.site", "supabase.co", "r2.dev"
    )

    fun extractHost(originOrHost: String): String {
        val raw = originOrHost.trim().lowercase(Locale.US)
        if (raw.isBlank() || raw.startsWith(ANDROID_APP_SCHEME)) return ""
        val withoutScheme = raw.substringAfter("://", raw)
        val authority = withoutScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val withoutUser = authority.substringAfterLast('@')
        val host = if (withoutUser.startsWith("[")) {
            withoutUser.substringBefore(']') + "]"
        } else {
            withoutUser.substringBefore(':')
        }
        return host.trimEnd('.')
    }

    fun stripWww(host: String): String {
        val clean = host.trim().lowercase(Locale.US).trimEnd('.')
        return if (clean.startsWith("www.") && clean.length > 4) clean.removePrefix("www.") else clean
    }

    fun baseDomainForMatching(host: String): String {
        val clean = stripWww(host)
        if (clean.isBlank() || clean.startsWith("[")) return ""
        val labels = clean.split('.').filter { it.isNotBlank() }
        if (labels.size < 2) return ""
        if (labels.all { it.all(Char::isDigit) }) return clean // IPv4 literal must match exactly
        val lastTwo = "${labels[labels.size - 2]}.${labels.last()}"
        if (lastTwo in MULTI_PART_PUBLIC_SUFFIXES) {
            return if (labels.size >= 3) {
                "${labels[labels.size - 3]}.$lastTwo"
            } else {
                "" // Refuse matching across a bare public suffix (e.g. github.io / co.in)
            }
        }
        return lastTwo
    }

    fun matchesWebDomain(savedOrigin: String, webDomain: String): Boolean {
        val savedHost = stripWww(extractHost(savedOrigin))
        val targetHost = stripWww(extractHost(webDomain))
        if (savedHost.isBlank() || targetHost.isBlank()) return false
        if (savedHost == targetHost) return true

        val savedBase = baseDomainForMatching(savedHost)
        val targetBase = baseDomainForMatching(targetHost)
        return savedBase.isNotBlank() && savedBase == targetBase
    }

    fun matchScore(savedOrigin: String, webDomain: String?, packageName: String?): Int {
        val cleanOrigin = savedOrigin.trim().lowercase(Locale.US)
        if (!webDomain.isNullOrBlank()) {
            val savedHost = extractHost(cleanOrigin)
            val targetHost = extractHost(webDomain)
            if (savedHost.isBlank() || targetHost.isBlank()) return 0
            return when {
                savedHost == targetHost -> 3
                stripWww(savedHost) == stripWww(targetHost) -> 2
                matchesWebDomain(savedHost, targetHost) -> 1
                else -> 0
            }
        }
        val cleanPkg = packageName?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanPkg.isNotBlank() && cleanOrigin == "$ANDROID_APP_SCHEME$cleanPkg") {
            return 3
        }
        return 0
    }

    fun storageOriginForSave(webDomain: String?, packageName: String?): String {
        val host = webDomain?.let { extractHost(it) }.orEmpty()
        if (host.isNotBlank()) return "https://$host"
        val cleanPkg = packageName?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanPkg.isNotBlank() && !cleanPkg.contains('/')) {
            return "$ANDROID_APP_SCHEME$cleanPkg"
        }
        return ""
    }

    fun displayHost(savedOrigin: String): String {
        val raw = savedOrigin.trim()
        return when {
            raw.startsWith("https://", ignoreCase = true) -> raw.substring(8)
            raw.startsWith("http://", ignoreCase = true) -> raw.substring(7)
            raw.startsWith(ANDROID_APP_SCHEME, ignoreCase = true) -> raw.substring(ANDROID_APP_SCHEME.length)
            else -> raw
        }
    }

    fun readNeverSaveOrigins(context: Context): Set<String> {
        return runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(BOOT_CACHE_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_NEVER_SAVE_ORIGINS, null)
                .orEmpty()
            raw.lineSequence()
                .map { it.trim().lowercase(Locale.US) }
                .filter { it.isNotBlank() }
                .toSet()
        }.getOrDefault(emptySet())
    }

    fun isBlockedOrigin(candidateOrigin: String, blockedOrigins: Set<String>): Boolean {
        if (candidateOrigin.isBlank() || blockedOrigins.isEmpty()) return false
        val norm = candidateOrigin.trim().lowercase(Locale.US)
        if (norm in blockedOrigins) return true
        val candidateHost = stripWww(extractHost(norm))
        if (candidateHost.isBlank()) return false
        return blockedOrigins.any { blocked ->
            stripWww(extractHost(blocked)) == candidateHost
        }
    }
}
