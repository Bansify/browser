package com.bansify.browser

import com.bansify.browser.sync.SyncApi
import com.bansify.browser.sync.SyncApiException
import com.bansify.browser.sync.SyncErrorKind
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncErrorHandlingTest {

    @Test
    fun parseErrorPayload_extractsJsonErrorAndMessage() {
        val ex = SyncApi.parseErrorPayload(
            code = 503,
            text = """{"error":"auth_service_unavailable","message":"Bansify Accounts is temporarily unavailable."}""",
            prefix = "Sync API"
        )
        assertEquals(503, ex.statusCode)
        assertEquals("auth_service_unavailable", ex.errorCode)
        assertTrue(ex.message.contains("auth_service_unavailable"))
        assertTrue(ex.message.contains("503"))
    }

    @Test
    fun parseErrorPayload_handlesHtmlOrPlainTextWithoutLeakingBody() {
        val ex = SyncApi.parseErrorPayload(
            code = 403,
            text = "<html><body>Just a moment...</body></html>",
            prefix = "Sync API"
        )
        assertEquals(403, ex.statusCode)
        assertEquals(null, ex.errorCode)
        assertTrue(ex.message.contains("HTTP 403"))
    }

    @Test
    fun classifySyncError_distinguishesAllFailureKinds() {
        assertEquals(
            SyncErrorKind.AUTH_EXPIRED,
            SyncApi.classifySyncError(SyncApiException(401, "unauthorized", "401")).kind
        )
        assertEquals(
            SyncErrorKind.AUTH_UNAVAILABLE,
            SyncApi.classifySyncError(SyncApiException(503, "auth_service_unavailable", "503")).kind
        )
        assertEquals(
            SyncErrorKind.FORBIDDEN,
            SyncApi.classifySyncError(SyncApiException(403, "forbidden", "403")).kind
        )
        assertEquals(
            SyncErrorKind.RATE_LIMITED,
            SyncApi.classifySyncError(SyncApiException(429, "rate_limited", "429")).kind
        )
        assertEquals(
            SyncErrorKind.PAYLOAD_TOO_LARGE,
            SyncApi.classifySyncError(SyncApiException(413, "payload_too_large", "413")).kind
        )
        assertEquals(
            SyncErrorKind.SERVER_ERROR,
            SyncApi.classifySyncError(SyncApiException(500, "server_error", "500")).kind
        )
        assertEquals(
            SyncErrorKind.NETWORK_ERROR,
            SyncApi.classifySyncError(IOException("Unable to resolve host")).kind
        )
        assertEquals(
            SyncErrorKind.NO_CATEGORIES,
            SyncApi.classifySyncError(IllegalArgumentException("No sync category enabled")).kind
        )
    }

    @Test
    fun chunkPushPayloads_splitsLargeCollectionsWithinServerLimits() {
        val bookmarks = List(1205) { i ->
            SyncApi.PushBookmark("bm_$i", "https://example.com/$i", "Title $i", "", false, i.toLong())
        }
        val tabs = List(450) { i ->
            SyncApi.PushTab("tab_$i", "https://example.com/t/$i", "Tab $i", i, false, i.toLong())
        }
        val creds = List(10) { i ->
            SyncApi.PushCredential("cr_$i", "https://example.com", "user$i", "e2e2:x", "iv", false, i.toLong())
        }

        val chunks = SyncApi.chunkPushPayloads(bookmarks, tabs, creds)
        assertEquals(3, chunks.size)
        assertEquals(500, chunks[0].bookmarks.size)
        assertEquals(500, chunks[1].bookmarks.size)
        assertEquals(205, chunks[2].bookmarks.size)
        assertEquals(200, chunks[0].tabs.size)
        assertEquals(200, chunks[1].tabs.size)
        assertEquals(50, chunks[2].tabs.size)
        assertEquals(10, chunks[0].credentials.size)
        assertTrue(chunks[1].credentials.isEmpty())
    }

    @Test
    fun chunkPushPayloads_returnsSingleEmptyChunkWhenAllEmpty() {
        val chunks = SyncApi.chunkPushPayloads(emptyList(), emptyList(), emptyList())
        assertEquals(1, chunks.size)
        assertTrue(chunks[0].bookmarks.isEmpty())
        assertTrue(chunks[0].tabs.isEmpty())
        assertTrue(chunks[0].credentials.isEmpty())
    }
}
