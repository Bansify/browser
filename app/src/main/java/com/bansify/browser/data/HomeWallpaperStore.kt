package com.bansify.browser.data

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * Curated, calm gradient backdrop presets for the Home / New Tab screen.
 */
enum class HomeWallpaperPreset(
    val label: String,
    val lightColors: List<Long>,
    val darkColors: List<Long>
) {
    NONE(
        label = "Theme default",
        lightColors = emptyList(),
        darkColors = emptyList()
    ),
    OCEAN(
        label = "Ocean",
        lightColors = listOf(0xFFE0F2FEL, 0xFFBAE6FDL, 0xFFF0F9FFL),
        darkColors = listOf(0xFF0C1A2BL, 0xFF0F2942L, 0xFF0A141FL)
    ),
    AURORA(
        label = "Aurora",
        lightColors = listOf(0xFFEDE9FEL, 0xFFCFFAFEL, 0xFFF5F3FFL),
        darkColors = listOf(0xFF1A1033L, 0xFF0F2933L, 0xFF111322L)
    ),
    SUNSET(
        label = "Sunset",
        lightColors = listOf(0xFFFFEDD5L, 0xFFFCE7F3L, 0xFFFFF7EDL),
        darkColors = listOf(0xFF2B1418L, 0xFF2E1A2BL, 0xFF18111CL)
    ),
    FOREST(
        label = "Forest",
        lightColors = listOf(0xFFDCFCE7L, 0xFFCCFBF1L, 0xFFF0FDF4L),
        darkColors = listOf(0xFF0D1F17L, 0xFF0D2624L, 0xFF0A1612L)
    ),
    ROSE(
        label = "Rose",
        lightColors = listOf(0xFFFFE4E6L, 0xFFF3E8FFL, 0xFFFFF1F2L),
        darkColors = listOf(0xFF2A121CL, 0xFF20132BL, 0xFF150E17L)
    ),
    MIDNIGHT(
        label = "Midnight",
        lightColors = listOf(0xFFE2E8F0L, 0xFFCBD5E1L, 0xFFF1F5F9L),
        darkColors = listOf(0xFF090D16L, 0xFF111827L, 0xFF1E293BL)
    )
}

data class HomeWallpaperConfig(
    val preset: HomeWallpaperPreset = HomeWallpaperPreset.NONE,
    val customImagePath: String? = null,
    val dimPercent: Int = DEFAULT_DIM_PERCENT
) {
    val hasCustomImage: Boolean
        get() = !customImagePath.isNullOrBlank()

    val isActive: Boolean
        get() = hasCustomImage || preset != HomeWallpaperPreset.NONE

    companion object {
        const val DEFAULT_DIM_PERCENT = 35
    }
}

/**
 * Device-local store for the Home / New Tab wallpaper preset, custom picked photo
 * (copied and downsampled into internal storage via zero-permission Android Photo Picker),
 * and scrim dim intensity. Excluded from cloud backup & device transfer.
 */
class HomeWallpaperStore(context: Context? = null) {

    private val appContext = context?.applicationContext
    private val prefs: SharedPreferences? = appContext?.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _config = MutableStateFlow(load())
    val config: StateFlow<HomeWallpaperConfig> = _config.asStateFlow()

    fun selectPreset(preset: HomeWallpaperPreset) {
        val next = _config.value.copy(preset = preset, customImagePath = null)
        deleteCustomFile()
        persistAndEmit(next)
    }

    fun setDimPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 80)
        val next = _config.value.copy(dimPercent = clamped)
        persistAndEmit(next)
    }

    fun reset() {
        deleteCustomFile()
        persistAndEmit(HomeWallpaperConfig())
    }

    suspend fun importCustomWallpaper(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val ctx = appContext ?: return@withContext false
        val targetFile = File(ctx.filesDir, WALLPAPER_FILE_NAME)
        val success = runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false

            val sampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_EDGE_PX)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = ctx.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching false

            val scaled = scaleDownIfNeeded(decoded, MAX_EDGE_PX)
            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 84, out)
            }
            if (scaled !== decoded) decoded.recycle()
            scaled.recycle()
            true
        }.getOrDefault(false)

        if (success && targetFile.exists()) {
            persistAndEmit(
                _config.value.copy(
                    preset = HomeWallpaperPreset.NONE,
                    customImagePath = targetFile.absolutePath
                )
            )
            true
        } else {
            false
        }
    }

    private fun load(): HomeWallpaperConfig {
        val store = prefs ?: return HomeWallpaperConfig()
        return runCatching {
            val presetName = store.getString(KEY_PRESET, HomeWallpaperPreset.NONE.name)
            val preset = runCatching {
                HomeWallpaperPreset.valueOf(presetName.orEmpty())
            }.getOrDefault(HomeWallpaperPreset.NONE)
            val rawPath = store.getString(KEY_CUSTOM_PATH, null)?.takeIf { it.isNotBlank() }
            val validPath = rawPath?.takeIf { File(it).exists() }
            val dim = store.getInt(KEY_DIM_PERCENT, HomeWallpaperConfig.DEFAULT_DIM_PERCENT)
                .coerceIn(0, 80)
            HomeWallpaperConfig(
                preset = if (validPath != null) HomeWallpaperPreset.NONE else preset,
                customImagePath = validPath,
                dimPercent = dim
            )
        }.getOrDefault(HomeWallpaperConfig())
    }

    private fun persistAndEmit(next: HomeWallpaperConfig) {
        _config.value = next
        val store = prefs ?: return
        runCatching {
            store.edit()
                .putString(KEY_PRESET, next.preset.name)
                .putString(KEY_CUSTOM_PATH, next.customImagePath)
                .putInt(KEY_DIM_PERCENT, next.dimPercent)
                .apply()
        }
    }

    private fun deleteCustomFile() {
        val ctx = appContext ?: return
        runCatching {
            val file = File(ctx.filesDir, WALLPAPER_FILE_NAME)
            if (file.exists()) file.delete()
        }
    }

    companion object {
        const val PREFS_NAME = "bansify_home_wallpaper_prefs"
        const val WALLPAPER_FILE_NAME = "home_wallpaper.jpg"
        private const val KEY_PRESET = "preset"
        private const val KEY_CUSTOM_PATH = "custom_path"
        private const val KEY_DIM_PERCENT = "dim_percent"
        private const val MAX_EDGE_PX = 1600

        internal fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
            var sample = 1
            var maxDim = maxOf(width, height)
            while (maxDim / 2 >= maxEdge) {
                sample *= 2
                maxDim /= 2
            }
            return sample.coerceAtLeast(1)
        }

        private fun scaleDownIfNeeded(source: Bitmap, maxEdge: Int): Bitmap {
            val largest = maxOf(source.width, source.height)
            if (largest <= maxEdge) return source
            val ratio = maxEdge.toFloat() / largest.toFloat()
            val targetW = (source.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }
    }
}
