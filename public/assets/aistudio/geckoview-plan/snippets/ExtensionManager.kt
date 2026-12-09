package com.bansify.browser.browser.gecko

import android.net.Uri
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension

/**
 * ExtensionManager skeleton (task 3.1) — WebExtensionController wrapper.
 * All operations never throw; results via callback with Result<T>.
 */
object ExtensionManager {

    private const val TAG = "ExtensionManager"

    private val _extensions = MutableStateFlow<List<WebExtension>>(emptyList())
    val extensions: StateFlow<List<WebExtension>> = _extensions.asStateFlow()

    @Volatile
    private var runtime: GeckoRuntime? = null

    /** Bind to runtime (call after GeckoRuntimeProvider.get succeeded). */
    fun bind(runtime: GeckoRuntime) {
        this.runtime = runtime
        // Observe installed extensions
        runtime.webExtensionController.getExtensions()
            .accept { list -> _extensions.value = list ?: emptyList() }
            .exceptionally { e ->
                Log.e(TAG, "getExtensions failed", e)
                _extensions.value = emptyList()
                null
            }
        refresh()
    }

    fun refresh() {
        val rt = runtime ?: return
        rt.webExtensionController.getExtensions()
            .accept { list -> _extensions.value = list ?: emptyList() }
            .exceptionally { null }
    }

    /** Install from https:// or file:// URI. Confirmed by caller (UI dialog). */
    fun install(uri: String, onResult: (Result<WebExtension>) -> Unit) {
        val rt = runtime
        if (rt == null) {
            onResult(Result.failure(IllegalStateException("Firefox engine not started")))
            return
        }
        rt.webExtensionController.install(uri)
            .accept { ext ->
                Log.i(TAG, "installed: ${ext?.id}")
                refresh()
                onResult(Result.success(ext))
            }
            .exceptionally { e ->
                Log.e(TAG, "install failed: $uri", e)
                onResult(Result.failure(e ?: RuntimeException("Install failed")))
                null
            }
    }

    /** Install .xpi from content Uri — copy to cache first (caller does copy). */
    fun installFromFile(fileUri: Uri, onResult: (Result<WebExtension>) -> Unit) {
        install("file://${fileUri.path}", onResult)
    }

    fun uninstall(extension: WebExtension, onResult: (Result<Unit>) -> Unit) {
        extension.uninstall()
            .accept {
                refresh()
                onResult(Result.success(Unit))
            }
            .exceptionally { e ->
                onResult(Result.failure(e ?: RuntimeException("Uninstall failed")))
                null
            }
    }

    fun setEnabled(extension: WebExtension, enabled: Boolean, onResult: (Result<Boolean>) -> Unit) {
        extension.setEnabled(enabled)
            .accept { ok ->
                refresh()
                onResult(Result.success(ok))
            }
            .exceptionally { e ->
                onResult(Result.failure(e ?: RuntimeException("Toggle failed")))
                null
            }
    }
}
