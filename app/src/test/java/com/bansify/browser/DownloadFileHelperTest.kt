package com.bansify.browser

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.bansify.browser.browser.DownloadFileHelper
import com.bansify.browser.data.DownloadEntity
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DownloadFileHelperTest {

    @Test
    fun `resolveStorageMimeType maps generic MIME types using file extension`() {
        assertEquals("video/mp4", DownloadFileHelper.resolveStorageMimeType("tiktok.mp4", "application/octet-stream"))
        assertEquals("video/mp4", DownloadFileHelper.resolveStorageMimeType("clip.m4v", ""))
        assertEquals("video/webm", DownloadFileHelper.resolveStorageMimeType("clip.webm", "*/*"))
        assertEquals("video/x-matroska", DownloadFileHelper.resolveStorageMimeType("movie.mkv", "binary/octet-stream"))
        assertEquals("video/quicktime", DownloadFileHelper.resolveStorageMimeType("video.mov", "application/download"))
        assertEquals("audio/mpeg", DownloadFileHelper.resolveStorageMimeType("track.mp3", "application/octet-stream"))
    }

    @Test
    fun `resolveStorageMimeType preserves concrete server MIME and avoids wildcard`() {
        assertEquals("video/mp4", DownloadFileHelper.resolveStorageMimeType("stream.bin", "video/mp4; codecs=avc1"))
        assertEquals("application/pdf", DownloadFileHelper.resolveStorageMimeType("doc.bin", "application/pdf"))
        assertEquals("application/octet-stream", DownloadFileHelper.resolveStorageMimeType("mystery.unknownext123", ""))
        assertEquals("application/octet-stream", DownloadFileHelper.resolveStorageMimeType("mystery.unknownext123", "*/*"))
    }

    @Test
    fun `isLocalMediaUri recognizes content and file URIs only`() {
        assertTrue(DownloadFileHelper.isLocalMediaUri("content://media/external/downloads/42"))
        assertTrue(DownloadFileHelper.isLocalMediaUri("FILE:///storage/emulated/0/Download/video.mp4"))
        assertFalse(DownloadFileHelper.isLocalMediaUri("https://example.com/video.mp4"))
        assertFalse(DownloadFileHelper.isLocalMediaUri("http://example.com/video.mp4"))
        assertFalse(DownloadFileHelper.isLocalMediaUri("bansify://dom-video"))
        assertFalse(DownloadFileHelper.isLocalMediaUri(""))
        assertFalse(DownloadFileHelper.isLocalMediaUri(null))
    }

    @Test
    fun `resolveReadableDownload rejects unreadable stale content URI`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val staleRow = DownloadEntity(
            id = 1L,
            fileName = "nonexistent_tiktok_video_12345.mp4",
            url = "https://example.com/video.mp4",
            mimeType = "video/mp4",
            localPath = "content://downloads/all_downloads/999999",
            managerId = -1L
        )

        val resolved = DownloadFileHelper.resolveReadableDownload(
            context = context,
            downloadManager = null,
            row = staleRow,
            isUriReadable = { _, _ -> false }
        )
        assertNull(resolved)
    }

    @Test
    fun `resolveReadableDownload returns content URI when readable`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uriString = "content://downloads/public_downloads/77"
        val row = DownloadEntity(
            id = 2L,
            fileName = "tiktok.mp4",
            url = "https://example.com/tiktok.mp4",
            mimeType = "video/mp4",
            sizeBytes = 4096L,
            localPath = uriString,
            managerId = -1L
        )

        val resolved = DownloadFileHelper.resolveReadableDownload(
            context = context,
            downloadManager = null,
            row = row,
            isUriReadable = { _, uri -> uri == Uri.parse(uriString) }
        )
        assertNotNull(resolved)
        assertEquals(Uri.parse(uriString), resolved?.uri)
        assertEquals(uriString, resolved?.localPath)
        assertEquals(4096L, resolved?.sizeBytes)
    }

    @Test
    fun `isHtmlWrapperContent distinguishes HTML pages from MP4 bytes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val htmlFile = File(context.cacheDir, "fake_video.mp4").apply {
            writeBytes(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "<!DOCTYPE html><html><body>Login</body></html>".toByteArray())
        }
        val mp4File = File(context.cacheDir, "real_video.mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18) + "ftypmp42".toByteArray())
        }
        try {
            assertTrue(DownloadFileHelper.isHtmlWrapperContent(context, Uri.fromFile(htmlFile)))
            assertFalse(DownloadFileHelper.isHtmlWrapperContent(context, Uri.fromFile(mp4File)))
        } finally {
            htmlFile.delete()
            mp4File.delete()
        }
    }
}
