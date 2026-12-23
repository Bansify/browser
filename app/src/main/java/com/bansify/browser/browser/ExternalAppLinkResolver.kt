package com.bansify.browser.browser

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import java.util.Locale

enum class ExternalAppLinkKind {
    CUSTOM_SCHEME,
    INTENT_URI,
    APP_LINK
}

data class ExternalAppCandidate(
    val uriString: String,
    val kind: ExternalAppLinkKind,
    val displayTarget: String,
    val appLabel: String,
    val packageName: String?,
    val launchIntent: Intent,
    val fallbackUrl: String? = null,
    val marketFallbackPackage: String? = null
)

private val BLOCKED_EXTERNAL_SCHEMES = setOf(
    "javascript",
    "file",
    "content",
    "data",
    "blob",
    "about",
    "vbscript"
)

private val INTERNAL_WEB_SCHEMES = setOf(
    "http",
    "https",
    "about",
    "data",
    "blob",
    "moz-extension",
    "javascript",
    "resource",
    "chrome",
    "view-source"
)

private val NON_APP_HANDLER_PACKAGES = setOf(
    "android",
    "com.android.internal.app",
    "com.google.android.resolver"
)

private fun queryGenericBrowserPackages(pm: PackageManager, selfPackage: String): Set<String> {
    val probeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://nonexistent.bansify.invalid/")).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
    }
    val matches = queryIntentActivitiesCompat(pm, probeIntent)
    return buildSet {
        add(selfPackage)
        addAll(NON_APP_HANDLER_PACKAGES)
        matches.forEach { info ->
            val pkg = info.activityInfo?.packageName
            if (!pkg.isNullOrBlank()) add(pkg)
        }
    }
}

private fun queryIntentActivitiesCompat(pm: PackageManager, intent: Intent): List<ResolveInfo> {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
    }.getOrDefault(emptyList())
}

private fun resolvePackageDisplayLabel(
    pm: PackageManager,
    resolveInfo: ResolveInfo?,
    packageName: String?,
    fallback: String
): String {
    val fromResolve = runCatching { resolveInfo?.loadLabel(pm)?.toString()?.trim() }.getOrNull()
    if (!fromResolve.isNullOrBlank()) return fromResolve
    val cleanPkg = packageName?.trim().orEmpty()
    if (cleanPkg.isNotBlank()) {
        val fromAppInfo = runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(cleanPkg, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(cleanPkg, 0)
            }
            pm.getApplicationLabel(appInfo).toString().trim()
        }.getOrNull()
        if (!fromAppInfo.isNullOrBlank()) return fromAppInfo
        return cleanPkg
    }
    return fallback
}

internal fun isBlockedExternalScheme(scheme: String): Boolean {
    return scheme.isBlank() || scheme.lowercase(Locale.US) in BLOCKED_EXTERNAL_SCHEMES
}

internal fun isHttpOrHttpsUrl(url: String?): Boolean {
    val clean = url?.trim().orEmpty()
    return clean.startsWith("http://", ignoreCase = true) ||
        clean.startsWith("https://", ignoreCase = true)
}

internal fun resolveExternalAppCandidate(
    context: Context,
    uri: Uri,
    allowHttpAppLinks: Boolean
): ExternalAppCandidate? {
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (isBlockedExternalScheme(scheme)) return null
    val pm = context.packageManager
    val selfPkg = context.packageName

    if (scheme == "intent") {
        val parsed = runCatching {
            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
                flags = flags and (
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                    ).inv()
            }
        }.getOrNull() ?: return null

        val explicitPkg = parsed.`package`?.trim()?.takeIf { it.isNotBlank() }
        if (explicitPkg != null && explicitPkg.equals(selfPkg, ignoreCase = true)) return null
        val targetDataScheme = parsed.data?.scheme?.lowercase(Locale.US).orEmpty()
        if (targetDataScheme in BLOCKED_EXTERNAL_SCHEMES) return null

        val fallbackUrl = parsed.getStringExtra("browser_fallback_url")
            ?.trim()
            ?.takeIf { isHttpOrHttpsUrl(it) }

        val matches = queryIntentActivitiesCompat(pm, parsed)
            .filter { info ->
                val pkg = info.activityInfo?.packageName
                !pkg.isNullOrBlank() &&
                    !pkg.equals(selfPkg, ignoreCase = true) &&
                    pkg !in NON_APP_HANDLER_PACKAGES
            }
        val bestMatch = matches.firstOrNull()
        val resolvedPkg = bestMatch?.activityInfo?.packageName ?: explicitPkg
        val displayTarget = parsed.data?.let { dataUri ->
            val hostPart = dataUri.host.orEmpty()
            val schemePart = dataUri.scheme.orEmpty()
            if (hostPart.isNotBlank()) "$schemePart://$hostPart" else dataUri.toString()
        } ?: explicitPkg ?: uri.toString()

        val label = resolvePackageDisplayLabel(
            pm = pm,
            resolveInfo = bestMatch,
            packageName = resolvedPkg,
            fallback = displayTarget
        )
        return ExternalAppCandidate(
            uriString = uri.toString(),
            kind = ExternalAppLinkKind.INTENT_URI,
            displayTarget = displayTarget,
            appLabel = label,
            packageName = resolvedPkg,
            launchIntent = parsed,
            fallbackUrl = fallbackUrl,
            marketFallbackPackage = explicitPkg
        )
    }

    if (scheme !in INTERNAL_WEB_SCHEMES) {
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val matches = queryIntentActivitiesCompat(pm, viewIntent)
            .filter { info ->
                val pkg = info.activityInfo?.packageName
                !pkg.isNullOrBlank() &&
                    !pkg.equals(selfPkg, ignoreCase = true) &&
                    pkg !in NON_APP_HANDLER_PACKAGES
            }
        val bestMatch = matches.firstOrNull()
        val resolvedPkg = bestMatch?.activityInfo?.packageName
        val displayTarget = buildString {
            append(scheme)
            append("://")
            val host = uri.host?.trim().orEmpty()
            if (host.isNotBlank()) {
                append(host)
            } else {
                append(uri.schemeSpecificPart?.trim()?.take(42).orEmpty())
            }
        }.trimEnd(':')
        val label = resolvePackageDisplayLabel(
            pm = pm,
            resolveInfo = bestMatch,
            packageName = resolvedPkg,
            fallback = "$scheme app"
        )
        return ExternalAppCandidate(
            uriString = uri.toString(),
            kind = ExternalAppLinkKind.CUSTOM_SCHEME,
            displayTarget = displayTarget,
            appLabel = label,
            packageName = resolvedPkg,
            launchIntent = viewIntent,
            fallbackUrl = null,
            marketFallbackPackage = null
        )
    }

    if (!allowHttpAppLinks) return null

    val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
    }
    val genericBrowsers = queryGenericBrowserPackages(pm, selfPkg)
    val dedicatedAppMatches = queryIntentActivitiesCompat(pm, viewIntent)
        .filter { info ->
            val pkg = info.activityInfo?.packageName
            !pkg.isNullOrBlank() && pkg !in genericBrowsers
        }
    val bestApp = dedicatedAppMatches.firstOrNull() ?: return null
    val targetPkg = bestApp.activityInfo.packageName
    val targetedIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        setPackage(targetPkg)
    }
    val label = resolvePackageDisplayLabel(
        pm = pm,
        resolveInfo = bestApp,
        packageName = targetPkg,
        fallback = uri.host ?: targetPkg
    )
    return ExternalAppCandidate(
        uriString = uri.toString(),
        kind = ExternalAppLinkKind.APP_LINK,
        displayTarget = UrlUtils.extractDisplayHost(uri.toString()).ifBlank { uri.toString() },
        appLabel = label,
        packageName = targetPkg,
        launchIntent = targetedIntent,
        fallbackUrl = uri.toString(),
        marketFallbackPackage = null
    )
}

internal fun launchResolvedExternalApp(
    context: Context,
    candidate: ExternalAppCandidate,
    onFallbackUrl: (String) -> Unit,
    onError: (String) -> Unit
): Boolean {
    val launchIntent = Intent(candidate.launchIntent).apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    val launched = try {
        context.startActivity(launchIntent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: Exception) {
        false
    }
    if (launched) return true

    val fallback = candidate.fallbackUrl?.trim().orEmpty()
    if (isHttpOrHttpsUrl(fallback)) {
        onFallbackUrl(fallback)
        return true
    }

    val marketPkg = candidate.marketFallbackPackage?.trim().orEmpty()
    if (candidate.kind == ExternalAppLinkKind.INTENT_URI && marketPkg.isNotBlank()) {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$marketPkg")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val marketLaunched = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (marketLaunched) return true
    }

    val schemeLabel = Uri.parse(candidate.uriString).scheme?.lowercase(Locale.US).orEmpty()
    if (candidate.kind == ExternalAppLinkKind.CUSTOM_SCHEME && schemeLabel.isNotBlank()) {
        onError("No app installed to handle $schemeLabel links")
    } else {
        onError("No installed app can open this link")
    }
    return true
}

internal fun rewriteMobileHostToDesktop(rawUrl: String): String {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
    val host = uri.host ?: return rawUrl
    val lower = host.lowercase(Locale.US)
    val rewrittenHost = when {
        lower == "m.youtube.com" -> "www.youtube.com"
        lower == "m.facebook.com" -> "www.facebook.com"
        lower.contains(".m.") -> lower.replaceFirst(".m.", ".")
        lower.startsWith("m.") && lower.count { it == '.' } >= 2 -> lower.removePrefix("m.")
        lower.startsWith("mobile.") && lower.count { it == '.' } >= 2 -> lower.removePrefix("mobile.")
        else -> return rawUrl
    }
    return uri.buildUpon().encodedAuthority(
        if (uri.port != -1) "$rewrittenHost:${uri.port}" else rewrittenHost
    ).build().toString()
}

internal fun handleExternalBrowserScheme(
    context: Context,
    uri: Uri,
    onFallbackUrl: (String) -> Unit,
    onError: (String) -> Unit
): Boolean {
    val candidate = resolveExternalAppCandidate(
        context = context,
        uri = uri,
        allowHttpAppLinks = false
    ) ?: return false
    return launchResolvedExternalApp(
        context = context,
        candidate = candidate,
        onFallbackUrl = onFallbackUrl,
        onError = onError
    )
}
