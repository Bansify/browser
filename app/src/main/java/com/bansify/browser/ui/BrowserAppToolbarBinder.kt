package com.bansify.browser.ui

import android.content.Context
import com.bansify.browser.browser.gecko.GeckoSessionRegistry
import com.bansify.browser.data.AddressBarPosition
import com.bansify.browser.data.BrowserOverlay
import com.bansify.browser.data.BrowserTab
import com.bansify.browser.data.ServiceId
import com.bansify.browser.data.SettingsSubScreen
import com.bansify.browser.ui.components.ChromeToolbarActions
import com.bansify.browser.viewmodel.BrowserViewModel
import com.bansify.browser.viewmodel.addActiveTabToNewGroup
import com.bansify.browser.viewmodel.closeTab
import com.bansify.browser.viewmodel.createNewTab
import com.bansify.browser.viewmodel.navigateHome
import com.bansify.browser.viewmodel.onThumbnailCaptured
import com.bansify.browser.viewmodel.openOverlay
import com.bansify.browser.viewmodel.openUrlInActiveTab
import com.bansify.browser.viewmodel.lockBrowserNow
import com.bansify.browser.viewmodel.setAppLockSettingsSheetVisible
import com.bansify.browser.viewmodel.setExtensionsToolbarSheetVisible
import com.bansify.browser.viewmodel.setFindInPageActive
import com.bansify.browser.viewmodel.setPageInfoVisible
import com.bansify.browser.viewmodel.setProfileSwitcherVisible
import com.bansify.browser.viewmodel.showSnackbar
import com.bansify.browser.viewmodel.toggleBookmarkForActiveTab
import com.bansify.browser.viewmodel.toggleDesktopSiteForActiveTab
import com.bansify.browser.viewmodel.updateFindQuery
import com.bansify.browser.viewmodel.updateSettings

/**
 * Builds the grouped [ChromeToolbarActions] callbacks for [BrowserAppMainScaffold] so the
 * scaffold stays focused on layout and transitions rather than inline callback wiring.
 */
internal fun buildChromeToolbarActions(
    context: Context,
    viewModel: BrowserViewModel,
    activeTab: BrowserTab,
    isBottomAddressBar: Boolean,
    onCaptureThumbnail: () -> Unit,
    onLaunchVoiceSearch: () -> Unit,
    onOpenReadingMode: () -> Unit
): ChromeToolbarActions = ChromeToolbarActions(
    onHomeClick = {
        onCaptureThumbnail()
        viewModel.navigateHome()
    },
    onAccountClick = {
        viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BANSIFY_ACCOUNT))
    },
    onProfileSwitcherClick = {
        viewModel.setProfileSwitcherVisible(true)
    },
    onProfileLongClick = {
        viewModel.setProfileSwitcherVisible(true)
    },
    onOmniboxClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
    onVoiceSearchClick = onLaunchVoiceSearch,
    onOpenMailClick = {
        viewModel.openOverlay(BrowserOverlay.Service(ServiceId.MAIL))
    },
    onDownloadChipClick = { viewModel.openOverlay(BrowserOverlay.Downloads) },
    onPageInfoClick = { viewModel.setPageInfoVisible(true) },
    onTabSwitcherClick = {
        if (!activeTab.isNewTab) {
            GeckoSessionRegistry.captureThumbnailAsync(activeTab.id) { bmp ->
                viewModel.onThumbnailCaptured(activeTab.id, bmp)
            }
        }
        viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito))
    },
    onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
    onNewIncognitoTabClick = { viewModel.createNewTab(isIncognito = true) },
    onCloseActiveTabClick = { viewModel.closeTab(activeTab.id) },
    onAddTabToNewGroupClick = { viewModel.addActiveTabToNewGroup() },
    onCopyUrl = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
    onPasteAndGo = { input -> viewModel.openUrlInActiveTab(input) },
    onToggleAddressBarPosition = {
        val nextPos = if (isBottomAddressBar) AddressBarPosition.TOP else AddressBarPosition.BOTTOM
        if (activeTab.isNewTab) {
            viewModel.updateSettings { it.copy(homeToolbarPosition = nextPos) }
            val message = if (nextPos == AddressBarPosition.BOTTOM) {
                "Home toolbar moved to bottom"
            } else {
                "Home toolbar moved to top"
            }
            viewModel.showSnackbar(message)
        } else {
            viewModel.updateSettings { it.copy(addressBarPosition = nextPos) }
            val message = if (nextPos == AddressBarPosition.BOTTOM) {
                "Address bar moved to bottom"
            } else {
                "Address bar moved to top"
            }
            viewModel.showSnackbar(message)
        }
    },
    onEditUrlClick = {
        val seed = if (activeTab.isNewTab) "" else activeTab.url
        viewModel.openOverlay(BrowserOverlay.Omnibox(seed))
    },
    onShareClick = {
        if (!activeTab.isNewTab) shareBrowserText(context, activeTab.title, activeTab.url)
    },
    onToggleBookmarkClick = { viewModel.toggleBookmarkForActiveTab() },
    onFindQueryChange = { query ->
        viewModel.updateFindQuery(query)
        GeckoSessionRegistry.findInPage(activeTab.id, query)
    },
    onFindNext = { forward ->
        GeckoSessionRegistry.findNext(activeTab.id, forward)
    },
    onCloseFindInPage = {
        GeckoSessionRegistry.clearFindMatches(activeTab.id)
        viewModel.setFindInPageActive(false)
    },
    onShieldClick = {
        viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BLOCKING_PERMISSIONS))
    },
    onSelectSearchEngine = { engine ->
        viewModel.updateSettings { it.copy(searchEngine = engine) }
    },
    onExtensionsClick = {
        viewModel.setExtensionsToolbarSheetVisible(true)
    },
    onOpenExtensionsManager = {
        viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
    },
    onBackClick = {
        GeckoSessionRegistry.goBack(activeTab.id)
    },
    onForwardClick = {
        GeckoSessionRegistry.goForward(activeTab.id)
    },
    onReloadOrStopClick = {
        if (activeTab.isLoading) {
            GeckoSessionRegistry.stopLoading(activeTab.id)
        } else {
            GeckoSessionRegistry.reload(
                activeTab.id,
                fallbackUrl = activeTab.url
            )
        }
    },
    onReaderModeClick = onOpenReadingMode,
    onToggleDesktopSiteClick = {
        val enabled = viewModel.toggleDesktopSiteForActiveTab()
        GeckoSessionRegistry.setDesktopSite(activeTab.id, enabled)
    },
    onShowSnackbar = { msg -> viewModel.showSnackbar(msg) },
    onOpenBrowserAlerts = {
        viewModel.openOverlay(BrowserOverlay.BrowserAlerts())
    },
    onAppLockClick = {
        if (viewModel.appLockState.value.isEnabled) {
            viewModel.lockBrowserNow()
        } else {
            viewModel.setAppLockSettingsSheetVisible(true)
        }
    }
)
