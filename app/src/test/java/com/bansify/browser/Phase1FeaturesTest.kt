package com.bansify.browser

import com.bansify.browser.data.BrowserSettings
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase1FeaturesTest {

    @Test
    fun `useDynamicColor defaults to true in BrowserSettings`() {
        val settings = BrowserSettings()
        assertTrue(settings.useDynamicColor)
    }
}
