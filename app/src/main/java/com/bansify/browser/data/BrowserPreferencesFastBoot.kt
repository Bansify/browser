package com.bansify.browser.data

internal fun BrowserPreferences.writeFastBootCache(settings: BrowserSettings) {
    runCatching {
        bootCache.edit()
            .putBoolean("fast_boot_v2_complete", true)
            .putBoolean("onboarding_completed", settings.onboardingCompleted)
            .putString("gecko_etp_level", settings.geckoEtpLevel.name)
            .putBoolean("gecko_total_cookie_protection", settings.geckoTotalCookieProtection)
            .putBoolean("gecko_https_only_mode", settings.geckoHttpsOnlyMode)
            .putBoolean("gecko_resist_fingerprinting", settings.geckoResistFingerprinting)
            .putString("theme_mode", settings.themeMode.name)
            .putBoolean("force_dark_websites", settings.forceDarkWebsites)
            .putString("theme_style", settings.themeStyle.name)
            .putString("app_font_style", settings.appFontStyle.name)
            .putString("accent_palette", settings.accentPalette.name)
            .putString("device_form_factor", settings.deviceFormFactor.name)
            .putBoolean("follow_device_dpi", settings.followDeviceDpi)
            .putInt("custom_dpi", settings.customDpi)
            .putBoolean("use_dynamic_color", settings.useDynamicColor)
            .putString("address_bar_position", settings.addressBarPosition.name)
            .putString("home_toolbar_position", settings.homeToolbarPosition.name)
            .putString("search_bar_position", settings.searchBarPosition.name)
            .putBoolean("homepage_enabled", settings.homepageEnabled)
            .putBoolean("use_custom_homepage", settings.useCustomHomepage)
            .putString("custom_homepage_url", settings.customHomepageUrl)
            .putString("toolbar_shortcut", settings.toolbarShortcut.name)
            .putBoolean("open_external_new_tab", settings.openExternalLinksInNewTab)
            .putString("external_app_links_mode", settings.externalAppLinksMode.name)
            .putInt("auto_close_tabs_days", settings.autoCloseTabsDays)
            .putBoolean("expressive_pastel_cards", settings.expressivePastelCards)
            .putBoolean("compact_density", settings.compactDensity)
            .putBoolean("show_ntp_shortcuts", settings.showNtpShortcuts)
            .putBoolean("show_ntp_bookmarks", settings.showNtpBookmarks)
            .putBoolean("show_ntp_bansify_services", settings.showNtpBansifyServices)
            .putBoolean("show_ntp_discover", settings.showNtpDiscover)
            .putBoolean("ntp_defaults_v2_migrated", true)
            .putString("search_engine", settings.searchEngine.name)
            .putBoolean("search_suggestions_enabled", settings.searchSuggestionsEnabled)
            .putString("custom_search_name", settings.customSearchName)
            .putString("custom_search_template", settings.customSearchTemplate)
            .putString("safe_browsing", settings.safeBrowsingLevel.name)
            .putBoolean("https_first", settings.httpsFirstEnabled)
            .putBoolean("do_not_track", settings.doNotTrackEnabled)
            .putBoolean("strip_tracking_params", settings.stripTrackingParamsEnabled)
            .putString("third_party_cookies", settings.thirdPartyCookiePolicy.name)
            .putBoolean("lock_incognito_on_leave", settings.lockIncognitoOnLeave)
            .putBoolean("save_browsing_history", settings.saveBrowsingHistory)
            .putBoolean("save_search_history", settings.saveSearchHistory)
            .putBoolean("clear_data_on_exit_enabled", settings.clearDataOnExitEnabled)
            .putBoolean("clear_on_exit_history", settings.clearOnExitHistory)
            .putBoolean("clear_on_exit_cookies", settings.clearOnExitCookies)
            .putBoolean("clear_on_exit_cache", settings.clearOnExitCache)
            .putBoolean("clear_on_exit_tabs", settings.clearOnExitTabs)
            .putBoolean("save_form_data", settings.saveFormDataEnabled)
            .putBoolean("auto_save_passwords", settings.autoSavePasswords)
            .putString("never_save_origins", settings.neverSavePasswordOrigins.joinToString("\n"))
            .putBoolean("built_in_passkeys_enabled", settings.builtInPasskeysEnabled)
            .putBoolean("autofill_addresses", settings.autofillAddressesEnabled)
            .putBoolean("notifications_enabled", settings.notificationsEnabled)
            .putBoolean("download_notifications", settings.downloadNotificationsEnabled)
            .putBoolean("web_notification_sound", settings.webNotificationSoundEnabled)
            .putBoolean("web_notification_vibrate", settings.webNotificationVibrateEnabled)
            .putBoolean("quiet_notification_prompts", settings.quietNotificationPrompts)
            .putBoolean("update_notifications_enabled", settings.updateNotificationsEnabled)
            .putBoolean("background_report_checks_enabled", settings.backgroundReportChecksEnabled)
            .putBoolean("incognito_hide_notif_content", settings.incognitoHideNotificationContent)
            .putBoolean("javascript_enabled", settings.javascriptEnabled)
            .putBoolean("cookies_enabled", settings.cookiesEnabled)
            .putBoolean("popups_allowed", settings.popupsAllowed)
            .putBoolean("site_permission_prompts", settings.sitePermissionPromptsEnabled)
            .putBoolean("default_desktop_site", settings.defaultDesktopSite)
            .putBoolean("media_autoplay", settings.mediaAutoplayEnabled)
            .putInt("text_zoom_percent", settings.textZoomPercent)
            .putBoolean("force_enable_zoom", settings.forceEnableZoom)
            .putBoolean("simplified_view", settings.simplifiedViewEnabled)
            .putBoolean("ask_where_to_save", settings.askWhereToSaveDownloads)
            .putBoolean("background_media_playback", settings.backgroundMediaPlaybackEnabled)
            .putBoolean("pip_video_enabled", settings.pipVideoEnabled)
            .putBoolean("developer_mode_unlocked", settings.developerModeUnlocked)
            .putBoolean("developer_options_enabled", settings.developerOptionsEnabled)
            .putBoolean("show_dev_tools_in_menu", settings.showDeveloperToolsInMenu)
            .putBoolean("remote_debugging_enabled", settings.remoteDebuggingEnabled)
            .apply()
    }
}

internal fun BrowserPreferences.loadFastBootCache(): BrowserSettings = runCatching {
    val onboarding = runCatching { bootCache.getBoolean("onboarding_completed", false) }.getOrDefault(false)
    val geckoEtpLevel = runCatching { bootCache.getString("gecko_etp_level", null) }.getOrNull()
        ?.let { runCatching { GeckoEtpLevel.valueOf(it) }.getOrNull() }
        ?: GeckoEtpLevel.STANDARD
    val geckoTotalCookieProtection = runCatching { bootCache.getBoolean("gecko_total_cookie_protection", true) }.getOrDefault(true)
    val geckoHttpsOnlyMode = runCatching { bootCache.getBoolean("gecko_https_only_mode", false) }.getOrDefault(false)
    val geckoResistFingerprinting = runCatching { bootCache.getBoolean("gecko_resist_fingerprinting", false) }.getOrDefault(false)
    val themeMode = runCatching { bootCache.getString("theme_mode", null) }.getOrNull()
        ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
        ?: ThemeMode.SYSTEM
    val forceDarkWebsites = runCatching { bootCache.getBoolean("force_dark_websites", false) }.getOrDefault(false)
    val rawAccentPalette = runCatching { bootCache.getString("accent_palette", null) }.getOrNull()
    val themeStyle = runCatching { bootCache.getString("theme_style", null) }.getOrNull()
        ?.let { runCatching { BrowserThemeStyle.valueOf(it) }.getOrNull() }
        ?: if (rawAccentPalette == "SIMPLE") BrowserThemeStyle.SIMPLE else BrowserThemeStyle.EXPRESSIVE
    val appFontStyle = runCatching { bootCache.getString("app_font_style", null) }.getOrNull()
        ?.let { runCatching { AppFontStyle.valueOf(it) }.getOrNull() }
        ?: AppFontStyle.BANSIFY_EXPRESSIVE
    val accentPalette = rawAccentPalette
        ?.let { runCatching { AccentPalette.valueOf(it) }.getOrNull() }
        ?: AccentPalette.INDIGO
    val deviceFormFactor = runCatching { bootCache.getString("device_form_factor", null) }.getOrNull()
        ?.let { runCatching { DeviceFormFactor.valueOf(it) }.getOrNull() }
        ?: DeviceFormFactor.AUTO
    val followDeviceDpi = runCatching { bootCache.getBoolean("follow_device_dpi", true) }.getOrDefault(true)
    val customDpi = runCatching { bootCache.getInt("custom_dpi", 0) }.getOrDefault(0)
    val useDynamicColor = runCatching { bootCache.getBoolean("use_dynamic_color", true) }.getOrDefault(true)
    val addressBarPos = runCatching { bootCache.getString("address_bar_position", null) }.getOrNull()
        ?.let { runCatching { AddressBarPosition.valueOf(it) }.getOrNull() }
        ?: AddressBarPosition.TOP
    val homeToolbarPos = runCatching { bootCache.getString("home_toolbar_position", null) }.getOrNull()
        ?.let { runCatching { AddressBarPosition.valueOf(it) }.getOrNull() }
        ?: AddressBarPosition.TOP
    val searchBarPos = runCatching { bootCache.getString("search_bar_position", null) }.getOrNull()
        ?.let { runCatching { SearchBarPosition.valueOf(it) }.getOrNull() }
        ?: SearchBarPosition.BOTTOM
    val homepageEnabled = runCatching { bootCache.getBoolean("homepage_enabled", true) }.getOrDefault(true)
    val useCustomHomepage = runCatching { bootCache.getBoolean("use_custom_homepage", false) }.getOrDefault(false)
    val customHomepageUrl = runCatching { bootCache.getString("custom_homepage_url", null) }.getOrNull()
        ?: "https://www.google.com"
    val toolbarShortcut = runCatching { bootCache.getString("toolbar_shortcut", null) }.getOrNull()
        ?.let { runCatching { ToolbarShortcut.valueOf(it) }.getOrNull() }
        ?: ToolbarShortcut.NEW_TAB
    val openExternalLinksInNewTab = runCatching { bootCache.getBoolean("open_external_new_tab", true) }.getOrDefault(true)
    val externalAppLinksMode = runCatching { bootCache.getString("external_app_links_mode", null) }.getOrNull()
        ?.let { runCatching { ExternalAppLinksMode.valueOf(it) }.getOrNull() }
        ?: ExternalAppLinksMode.ALWAYS_ASK
    val autoCloseTabsDays = runCatching { bootCache.getInt("auto_close_tabs_days", 0) }.getOrDefault(0)
    val expressivePastel = runCatching { bootCache.getBoolean("expressive_pastel_cards", true) }.getOrDefault(true)
    val compact = runCatching { bootCache.getBoolean("compact_density", false) }.getOrDefault(false)
    val searchEngine = runCatching { bootCache.getString("search_engine", null) }.getOrNull()
        ?.let { runCatching { SearchEngine.valueOf(it) }.getOrNull() }
        ?: SearchEngine.GOOGLE
    val searchSuggestionsEnabled = runCatching { bootCache.getBoolean("search_suggestions_enabled", true) }.getOrDefault(true)
    val customSearchName = runCatching { bootCache.getString("custom_search_name", null) }.getOrNull() ?: ""
    val customSearchTemplate = runCatching { bootCache.getString("custom_search_template", null) }.getOrNull() ?: ""
    val safeBrowsingLevel = runCatching { bootCache.getString("safe_browsing", null) }.getOrNull()
        ?.let { runCatching { SafeBrowsingLevel.valueOf(it) }.getOrNull() }
        ?: SafeBrowsingLevel.STANDARD
    val httpsFirstEnabled = runCatching { bootCache.getBoolean("https_first", true) }.getOrDefault(true)
    val doNotTrackEnabled = runCatching { bootCache.getBoolean("do_not_track", true) }.getOrDefault(true)
    val stripTrackingParamsEnabled = runCatching { bootCache.getBoolean("strip_tracking_params", false) }.getOrDefault(false)
    val thirdPartyCookiePolicy = runCatching { bootCache.getString("third_party_cookies", null) }.getOrNull()
        ?.let { runCatching { ThirdPartyCookiePolicy.valueOf(it) }.getOrNull() }
        ?: ThirdPartyCookiePolicy.BLOCK_INCOGNITO
    val lockIncognitoOnLeave = runCatching { bootCache.getBoolean("lock_incognito_on_leave", false) }.getOrDefault(false)
    val saveBrowsingHistory = runCatching { bootCache.getBoolean("save_browsing_history", true) }.getOrDefault(true)
    val saveSearchHistory = runCatching { bootCache.getBoolean("save_search_history", true) }.getOrDefault(true)
    val ntpDefaultsV2Migrated = runCatching { bootCache.getBoolean("ntp_defaults_v2_migrated", false) }.getOrDefault(false)
    val showNtpShortcuts = runCatching { bootCache.getBoolean("show_ntp_shortcuts", true) }.getOrDefault(true)
    val showNtpBookmarks = if (ntpDefaultsV2Migrated) {
        runCatching { bootCache.getBoolean("show_ntp_bookmarks", false) }.getOrDefault(false)
    } else {
        false
    }
    val showNtpBansifyServices = runCatching { bootCache.getBoolean("show_ntp_bansify_services", true) }.getOrDefault(true)
    val showNtpDiscover = if (ntpDefaultsV2Migrated) {
        runCatching { bootCache.getBoolean("show_ntp_discover", false) }.getOrDefault(false)
    } else {
        false
    }
    val clearDataOnExitEnabled = runCatching { bootCache.getBoolean("clear_data_on_exit_enabled", false) }.getOrDefault(false)
    val clearOnExitHistory = runCatching { bootCache.getBoolean("clear_on_exit_history", true) }.getOrDefault(true)
    val clearOnExitCookies = runCatching { bootCache.getBoolean("clear_on_exit_cookies", true) }.getOrDefault(true)
    val clearOnExitCache = runCatching { bootCache.getBoolean("clear_on_exit_cache", true) }.getOrDefault(true)
    val clearOnExitTabs = runCatching { bootCache.getBoolean("clear_on_exit_tabs", false) }.getOrDefault(false)
    val saveFormDataEnabled = runCatching { bootCache.getBoolean("save_form_data", true) }.getOrDefault(true)
    val autoSavePasswords = runCatching { bootCache.getBoolean("auto_save_passwords", false) }.getOrDefault(false)
    val neverSavePasswordOrigins = runCatching { bootCache.getString("never_save_origins", null) }
        .getOrNull()
        ?.lineSequence()
        ?.map { it.trim().lowercase() }
        ?.filter { it.isNotBlank() }
        ?.toSet()
        .orEmpty()
    val builtInPasskeysEnabled = runCatching { bootCache.getBoolean("built_in_passkeys_enabled", true) }.getOrDefault(true)
    val autofillAddressesEnabled = runCatching { bootCache.getBoolean("autofill_addresses", true) }.getOrDefault(true)
    val notificationsEnabled = runCatching { bootCache.getBoolean("notifications_enabled", true) }.getOrDefault(true)
    val downloadNotificationsEnabled = runCatching { bootCache.getBoolean("download_notifications", true) }.getOrDefault(true)
    val webNotificationSoundEnabled = runCatching { bootCache.getBoolean("web_notification_sound", true) }.getOrDefault(true)
    val webNotificationVibrateEnabled = runCatching { bootCache.getBoolean("web_notification_vibrate", true) }.getOrDefault(true)
    val quietNotificationPrompts = runCatching { bootCache.getBoolean("quiet_notification_prompts", false) }.getOrDefault(false)
    val updateNotificationsEnabled = runCatching { bootCache.getBoolean("update_notifications_enabled", true) }.getOrDefault(true)
    val backgroundReportChecksEnabled = runCatching { bootCache.getBoolean("background_report_checks_enabled", false) }.getOrDefault(false)
    val incognitoHideNotificationContent = runCatching { bootCache.getBoolean("incognito_hide_notif_content", true) }.getOrDefault(true)
    val javascriptEnabled = runCatching { bootCache.getBoolean("javascript_enabled", true) }.getOrDefault(true)
    val cookiesEnabled = runCatching { bootCache.getBoolean("cookies_enabled", true) }.getOrDefault(true)
    val popupsAllowed = runCatching { bootCache.getBoolean("popups_allowed", false) }.getOrDefault(false)
    val sitePermissionPromptsEnabled = runCatching { bootCache.getBoolean("site_permission_prompts", true) }.getOrDefault(true)
    val defaultDesktopSite = runCatching { bootCache.getBoolean("default_desktop_site", false) }.getOrDefault(false)
    val mediaAutoplayEnabled = runCatching { bootCache.getBoolean("media_autoplay", true) }.getOrDefault(true)
    val textZoomPercent = runCatching { bootCache.getInt("text_zoom_percent", 100) }.getOrDefault(100).coerceIn(50, 200)
    val forceEnableZoom = runCatching { bootCache.getBoolean("force_enable_zoom", false) }.getOrDefault(false)
    val simplifiedViewEnabled = runCatching { bootCache.getBoolean("simplified_view", false) }.getOrDefault(false)
    val askWhereToSaveDownloads = runCatching { bootCache.getBoolean("ask_where_to_save", false) }.getOrDefault(false)
    val backgroundMediaPlaybackEnabled = runCatching { bootCache.getBoolean("background_media_playback", true) }.getOrDefault(true)
    val pipVideoEnabled = runCatching { bootCache.getBoolean("pip_video_enabled", true) }.getOrDefault(true)
    val developerModeUnlocked = runCatching { bootCache.getBoolean("developer_mode_unlocked", false) }.getOrDefault(false)
    val developerOptionsEnabled = runCatching { bootCache.getBoolean("developer_options_enabled", false) }.getOrDefault(false)
    val showDeveloperToolsInMenu = runCatching { bootCache.getBoolean("show_dev_tools_in_menu", false) }.getOrDefault(false)
    val remoteDebuggingEnabled = runCatching { bootCache.getBoolean("remote_debugging_enabled", false) }.getOrDefault(false)

    BrowserSettings(
        geckoEtpLevel = geckoEtpLevel,
        geckoTotalCookieProtection = geckoTotalCookieProtection,
        geckoHttpsOnlyMode = geckoHttpsOnlyMode,
        geckoResistFingerprinting = geckoResistFingerprinting,
        onboardingCompleted = onboarding,
        themeMode = themeMode,
        forceDarkWebsites = forceDarkWebsites,
        themeStyle = themeStyle,
        appFontStyle = appFontStyle,
        accentPalette = accentPalette,
        deviceFormFactor = deviceFormFactor,
        followDeviceDpi = followDeviceDpi,
        customDpi = customDpi,
        useDynamicColor = useDynamicColor,
        addressBarPosition = addressBarPos,
        homeToolbarPosition = homeToolbarPos,
        searchBarPosition = searchBarPos,
        homepageEnabled = homepageEnabled,
        useCustomHomepage = useCustomHomepage,
        customHomepageUrl = customHomepageUrl,
        toolbarShortcut = toolbarShortcut,
        openExternalLinksInNewTab = openExternalLinksInNewTab,
        externalAppLinksMode = externalAppLinksMode,
        autoCloseTabsDays = autoCloseTabsDays,
        expressivePastelCards = expressivePastel,
        compactDensity = compact,
        searchEngine = searchEngine,
        searchSuggestionsEnabled = searchSuggestionsEnabled,
        customSearchName = customSearchName,
        customSearchTemplate = customSearchTemplate,
        safeBrowsingLevel = safeBrowsingLevel,
        httpsFirstEnabled = httpsFirstEnabled,
        doNotTrackEnabled = doNotTrackEnabled,
        stripTrackingParamsEnabled = stripTrackingParamsEnabled,
        thirdPartyCookiePolicy = thirdPartyCookiePolicy,
        lockIncognitoOnLeave = lockIncognitoOnLeave,
        showNtpShortcuts = showNtpShortcuts,
        showNtpBookmarks = showNtpBookmarks,
        showNtpBansifyServices = showNtpBansifyServices,
        showNtpDiscover = showNtpDiscover,
        saveBrowsingHistory = saveBrowsingHistory,
        saveSearchHistory = saveSearchHistory,
        clearDataOnExitEnabled = clearDataOnExitEnabled,
        clearOnExitHistory = clearOnExitHistory,
        clearOnExitCookies = clearOnExitCookies,
        clearOnExitCache = clearOnExitCache,
        clearOnExitTabs = clearOnExitTabs,
        saveFormDataEnabled = saveFormDataEnabled,
        autoSavePasswords = autoSavePasswords,
        neverSavePasswordOrigins = neverSavePasswordOrigins,
        builtInPasskeysEnabled = builtInPasskeysEnabled,
        autofillAddressesEnabled = autofillAddressesEnabled,
        notificationsEnabled = notificationsEnabled,
        downloadNotificationsEnabled = downloadNotificationsEnabled,
        webNotificationSoundEnabled = webNotificationSoundEnabled,
        webNotificationVibrateEnabled = webNotificationVibrateEnabled,
        quietNotificationPrompts = quietNotificationPrompts,
        updateNotificationsEnabled = updateNotificationsEnabled,
        backgroundReportChecksEnabled = backgroundReportChecksEnabled,
        incognitoHideNotificationContent = incognitoHideNotificationContent,
        javascriptEnabled = javascriptEnabled,
        cookiesEnabled = cookiesEnabled,
        popupsAllowed = popupsAllowed,
        sitePermissionPromptsEnabled = sitePermissionPromptsEnabled,
        defaultDesktopSite = defaultDesktopSite,
        mediaAutoplayEnabled = mediaAutoplayEnabled,
        textZoomPercent = textZoomPercent,
        forceEnableZoom = forceEnableZoom,
        simplifiedViewEnabled = simplifiedViewEnabled,
        askWhereToSaveDownloads = askWhereToSaveDownloads,
        backgroundMediaPlaybackEnabled = backgroundMediaPlaybackEnabled,
        pipVideoEnabled = pipVideoEnabled,
        developerModeUnlocked = developerModeUnlocked,
        developerOptionsEnabled = developerOptionsEnabled,
        showDeveloperToolsInMenu = showDeveloperToolsInMenu,
        remoteDebuggingEnabled = remoteDebuggingEnabled
    )
}.getOrDefault(BrowserSettings())
