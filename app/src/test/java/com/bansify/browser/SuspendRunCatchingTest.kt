package com.bansify.browser

import com.bansify.browser.util.suspendRunCatching
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuspendRunCatchingTest {

    @Test
    fun returnsSuccessForNormalValue() {
        val result = suspendRunCatching { 42 }
        assertTrue(result.isSuccess)
        assertEquals(42, result.getOrNull())
    }

    @Test
    fun wrapsRegularExceptionInFailure() {
        val boom = IllegalStateException("network down")
        val result = suspendRunCatching<Int> { throw boom }
        assertTrue(result.isFailure)
        assertEquals(boom, result.exceptionOrNull())
    }

    @Test(expected = CancellationException::class)
    fun rethrowsCancellationException() {
        suspendRunCatching<Unit> { throw CancellationException("cancelled") }
    }

    @Test(expected = OutOfMemoryError::class)
    fun rethrowsVirtualMachineError() {
        suspendRunCatching<Unit> { throw OutOfMemoryError("oom") }
    }
}
