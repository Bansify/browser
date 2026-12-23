package com.bansify.browser.util

import kotlinx.coroutines.CancellationException

/**
 * Cancellation- and JVM-error-safe counterpart to [kotlin.runCatching] for `suspend` blocks
 * and coroutine-backed calls (`AGENTS.md` §14).
 *
 * Always rethrows [CancellationException] so structured concurrency is preserved, and always
 * rethrows [VirtualMachineError] (e.g. `OutOfMemoryError`, `StackOverflowError`).
 */
inline fun <T> suspendRunCatching(block: () -> T): Result<T> {
    return try {
        Result.success(block())
    } catch (t: Throwable) {
        if (t is CancellationException) throw t
        if (t is VirtualMachineError) throw t
        Result.failure(t)
    }
}
