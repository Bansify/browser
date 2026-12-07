package com.bansify.browser

import com.bansify.browser.updater.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun `newer patch version wins`() {
        assertEquals(1, UpdateChecker.compareVersions("1.0.153", "1.0.152"))
        assertEquals(-1, UpdateChecker.compareVersions("1.0.151", "1.0.152"))
    }

    @Test
    fun `equal versions compare to zero`() {
        assertEquals(0, UpdateChecker.compareVersions("1.0.152", "1.0.152"))
    }

    @Test
    fun `numeric order beats string order`() {
        // "1.0.99" must be older than "1.0.100" even though "99" sorts after "100" as text.
        assertEquals(-1, UpdateChecker.compareVersions("1.0.99", "1.0.100"))
    }

    @Test
    fun `missing segments are treated as zero`() {
        assertEquals(0, UpdateChecker.compareVersions("1.0", "1.0.0"))
        assertEquals(1, UpdateChecker.compareVersions("1.1", "1.0.9"))
    }

    @Test
    fun `pre-release suffix is older than the final release of the same numbers`() {
        // A beta user must still be offered the final 1.0.152.
        assertEquals(-1, UpdateChecker.compareVersions("1.0.152-beta", "1.0.152"))
        assertEquals(1, UpdateChecker.compareVersions("1.0.152", "1.0.152-beta"))
        assertEquals(0, UpdateChecker.compareVersions("1.0.152-beta", "1.0.152-beta"))
        assertEquals(1, UpdateChecker.compareVersions("1.0.153-rc1", "1.0.152-beta"))
    }
}
