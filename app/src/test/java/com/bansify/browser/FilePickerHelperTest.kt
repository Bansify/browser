package com.bansify.browser

import android.net.Uri
import com.bansify.browser.browser.gecko.FilePickerHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FilePickerHelperTest {

    @Test
    fun normalizeAcceptTypes_imageOnlyShowsCameraPhotoAndPhotosAndHidesFilesAndVideo() {
        val spec = FilePickerHelper.normalizeAcceptTypes(arrayOf("image/*"))
        assertFalse(spec.acceptsAny)
        assertEquals(listOf("image/*"), spec.mimeTypes)
        assertTrue(spec.showCameraPhoto)
        assertFalse(spec.showCameraVideo)
        assertTrue(spec.showPhotosVideos)
        assertFalse(spec.showFiles)
        assertEquals(FilePickerHelper.VisualMediaMode.IMAGE_ONLY, spec.visualMediaMode)
    }

    @Test
    fun normalizeAcceptTypes_pdfOnlyHidesCameraAndPhotosAndKeepsSpecificMime() {
        val spec = FilePickerHelper.normalizeAcceptTypes(arrayOf(".pdf"))
        assertFalse(spec.acceptsAny)
        assertEquals(listOf("application/pdf"), spec.mimeTypes)
        assertEquals(listOf(".pdf"), spec.extensions)
        assertFalse(spec.showCameraPhoto)
        assertFalse(spec.showCameraVideo)
        assertFalse(spec.showPhotosVideos)
        assertTrue(spec.showFiles)
        assertFalse(spec.documentMimeTypes.contains("*/*"))
        assertEquals(FilePickerHelper.VisualMediaMode.NONE, spec.visualMediaMode)
    }

    @Test
    fun normalizeAcceptTypes_commaSeparatedImagesNeverCollapsesToWildcard() {
        val spec = FilePickerHelper.normalizeAcceptTypes(arrayOf("image/png, .jpg"))
        assertFalse(spec.acceptsAny)
        assertEquals(listOf("image/png", "image/jpeg"), spec.mimeTypes)
        assertEquals(listOf(".jpg"), spec.extensions)
        assertTrue(spec.showCameraPhoto)
        assertTrue(spec.showPhotosVideos)
        assertFalse(spec.showFiles)
        assertFalse(spec.documentMimeTypes.contains("*/*"))
    }

    @Test
    fun normalizeAcceptTypes_emptyAndUnknownExtensionBehavior() {
        val any = FilePickerHelper.normalizeAcceptTypes(null)
        assertTrue(any.acceptsAny)
        assertTrue(any.showCameraPhoto)
        assertTrue(any.showCameraVideo)
        assertTrue(any.showPhotosVideos)
        assertTrue(any.showFiles)

        val unknownExt = FilePickerHelper.normalizeAcceptTypes(arrayOf(".xyz"))
        assertFalse(unknownExt.acceptsAny)
        assertEquals(listOf(".xyz"), unknownExt.extensions)
        assertTrue(unknownExt.showFiles)
        assertFalse(unknownExt.showCameraPhoto)
        assertFalse(unknownExt.showPhotosVideos)
    }

    @Test
    fun resolveSelection_respectsSingleAndMultipleWithDeduplication() {
        val u1 = Uri.parse("content://example/1")
        val u2 = Uri.parse("content://example/2")
        val u3 = Uri.parse("content://example/1")

        assertEquals(listOf(u1), FilePickerHelper.resolveSelection(listOf(u1, u2, u3), allowMultiple = false))
        assertEquals(listOf(u1, u2), FilePickerHelper.resolveSelection(listOf(u1, u2, u3), allowMultiple = true))
        assertTrue(FilePickerHelper.resolveSelection(emptyList(), allowMultiple = true).isEmpty())
    }

    @Test
    fun singleShotPromptGuard_preventsDuplicateLaunchAndDoubleCompletion() {
        val guard = FilePickerHelper.SingleShotPromptGuard()
        val id = 42L

        assertTrue(guard.tryMarkLaunched(id))
        assertFalse(guard.tryMarkLaunched(id))
        assertTrue(guard.isLaunched(id))

        assertTrue(guard.tryMarkCompleted(id))
        assertFalse(guard.tryMarkCompleted(id))
        assertTrue(guard.isCompleted(id))
        assertFalse(guard.tryMarkLaunched(id))

        guard.reset(id)
        assertFalse(guard.isCompleted(id))
        assertTrue(guard.tryMarkLaunched(id))
    }

    @Test
    fun matchesAcceptSpec_filtersRecentUploadsByMimeAndExtension() {
        val imageSpec = FilePickerHelper.normalizeAcceptTypes(arrayOf("image/*"))
        assertTrue(FilePickerHelper.matchesAcceptSpec("image/jpeg", "photo.jpg", imageSpec))
        assertFalse(FilePickerHelper.matchesAcceptSpec("application/pdf", "doc.pdf", imageSpec))

        val pdfSpec = FilePickerHelper.normalizeAcceptTypes(arrayOf(".pdf"))
        assertTrue(FilePickerHelper.matchesAcceptSpec("application/octet-stream", "invoice.pdf", pdfSpec))
        assertFalse(FilePickerHelper.matchesAcceptSpec("image/png", "pic.png", pdfSpec))
    }
}
