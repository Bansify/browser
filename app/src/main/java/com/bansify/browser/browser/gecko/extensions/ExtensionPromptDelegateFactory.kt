package com.bansify.browser.browser.gecko.extensions

import com.bansify.browser.browser.gecko.ExtensionManager
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * Creates the [WebExtensionController.PromptDelegate] enforcing mandatory user consent on
 * user-triggered installs/updates/optional permissions while silently approving pre-declared
 * [ExtensionManager.DEFAULT_EXTENSIONS] during first-launch auto-seeding.
 */
internal class ExtensionPromptDelegateFactory(
    private val validator: ExtensionPackageValidator,
    private val consumeAutoApproveIfMatches: (WebExtension) -> ExtensionManager.DefaultExtensionSpec?,
    private val onShowPrompt: (ExtensionManager.PendingInstallPrompt) -> Unit,
    private val onDismissPrompt: (cancelled: Boolean) -> Unit
) {
    fun create(): WebExtensionController.PromptDelegate =
        object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>,
                dataCollectionPermissions: Array<out String>
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                consumeAutoApproveIfMatches(extension)?.let { spec ->
                    result.complete(
                        WebExtension.PermissionPromptResponse(
                            true, // isPermissionsGranted
                            spec.defaultAllowPrivateBrowsing,
                            false // isTechnicalAndInteractionDataGranted (privacy-first default)
                        )
                    )
                    return result
                }
                val meta = extension.metaData
                val extName = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
                val combinedPerms = combinePermissions(permissions, origins, dataCollectionPermissions)
                onShowPrompt(
                    ExtensionManager.PendingInstallPrompt(
                        id = extension.id,
                        name = extName,
                        version = meta?.version.orEmpty(),
                        description = meta?.description.orEmpty(),
                        permissions = combinedPerms,
                        sourceLabel = meta?.creatorName?.takeIf { it.isNotBlank() } ?: "Mozilla Add-ons / XPI",
                        installUri = extension.location,
                        onConfirm = {
                            onDismissPrompt(false)
                            result.complete(
                                WebExtension.PermissionPromptResponse(
                                    true, // isPermissionsGranted
                                    false, // isPrivateBrowsingAllowed (secure default OFF)
                                    false // isTechnicalAndInteractionDataGranted (privacy-first default)
                                )
                            )
                        },
                        onCancel = {
                            onDismissPrompt(true)
                            result.complete(
                                WebExtension.PermissionPromptResponse(
                                    false,
                                    false,
                                    false
                                )
                            )
                        }
                    )
                )
                return result
            }

            override fun onUpdatePrompt(
                updatedExtension: WebExtension,
                newPermissions: Array<out String>,
                newOrigins: Array<out String>,
                newDataCollectionPermissions: Array<out String>
            ): GeckoResult<AllowOrDeny> = buildAllowDenyPrompt(
                extension = updatedExtension,
                titleSuffix = " (Update)",
                sourceLabel = "Extension update",
                permissions = newPermissions,
                origins = newOrigins,
                dataCollectionPermissions = newDataCollectionPermissions
            )

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>,
                dataCollectionPermissions: Array<out String>
            ): GeckoResult<AllowOrDeny> = buildAllowDenyPrompt(
                extension = extension,
                titleSuffix = " (Additional permissions)",
                sourceLabel = "Optional permission request",
                permissions = permissions,
                origins = origins,
                dataCollectionPermissions = dataCollectionPermissions
            )
        }

    private fun buildAllowDenyPrompt(
        extension: WebExtension,
        titleSuffix: String,
        sourceLabel: String,
        permissions: Array<out String>,
        origins: Array<out String>,
        dataCollectionPermissions: Array<out String>
    ): GeckoResult<AllowOrDeny> {
        val result = GeckoResult<AllowOrDeny>()
        val meta = extension.metaData
        val extName = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
        onShowPrompt(
            ExtensionManager.PendingInstallPrompt(
                id = extension.id,
                name = "$extName$titleSuffix",
                version = meta?.version.orEmpty(),
                description = meta?.description.orEmpty(),
                permissions = combinePermissions(permissions, origins, dataCollectionPermissions),
                sourceLabel = sourceLabel,
                installUri = extension.location,
                onConfirm = {
                    onDismissPrompt(false)
                    result.complete(AllowOrDeny.ALLOW)
                },
                onCancel = {
                    onDismissPrompt(true)
                    result.complete(AllowOrDeny.DENY)
                }
            )
        )
        return result
    }

    private fun combinePermissions(
        permissions: Array<out String>,
        origins: Array<out String>,
        dataCollectionPermissions: Array<out String>
    ): List<String> = (permissions.toList() + origins.toList() + dataCollectionPermissions.toList())
        .map { validator.formatPermissionLabel(it) }
        .distinct()
}
