package com.wnr.core

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test

class RetryManagerTest {

    @Before
    fun setUp() {
        WnrCoreConfig.circuitBreakerDebugLog = false
        WnrCoreConfig.enableLogging = false
        WnrCoreConfig.enableRetry = true
        WnrCoreConfig.retryOnlyTransientErrors = true
        WnrCoreConfig.retryInitialDelay = 1L
    }

    @After
    fun tearDown() {
        WnrCoreConfig.enableRetry = true
        WnrCoreConfig.retryInitialDelay = 1000L
    }

    @Test
    fun `sukses di percobaan pertama tidak melakukan retry`(): Unit = runBlocking {
        var calls = 0
        val result = RetryManager(maxRetry = 3, initialDelay = 1).executeWithRetry {
            calls++
            WnrResponse.Success("ok")
        }

        assertEquals(1, calls)
        assertTrue(result is WnrResponse.Success)
    }

    @Test
    fun `gagal terus berhenti setelah maxRetry`(): Unit = runBlocking {
        var calls = 0
        val result = RetryManager(maxRetry = 3, initialDelay = 1).executeWithRetry<String> {
            calls++
            WnrResponse.Error(-1, "network down")
        }

        assertEquals(3, calls)
        assertTrue(result is WnrResponse.Error)
        assertEquals(-1, (result as WnrResponse.Error).code)
    }

    @Test
    fun `error 4xx tidak di-retry`(): Unit = runBlocking {
        var calls = 0
        val result = RetryManager(maxRetry = 5, initialDelay = 1).executeWithRetry<String> {
            calls++
            WnrResponse.Error(404, "not found")
        }

        assertEquals(1, calls, "404 tidak boleh di-retry")
        assertEquals(404, (result as WnrResponse.Error).code)
    }

    @Test
    fun `error 5xx di-retry sampai sukses`(): Unit = runBlocking {
        var calls = 0
        val result = RetryManager(maxRetry = 3, initialDelay = 1).executeWithRetry {
            calls++
            if (calls < 3) WnrResponse.Error(503, "unavailable") else WnrResponse.Success("akhirnya")
        }

        assertEquals(3, calls)
        assertEquals("akhirnya", (result as WnrResponse.Success).data)
    }

    @Test
    fun `enableRetry false membuat satu percobaan saja`(): Unit = runBlocking {
        WnrCoreConfig.enableRetry = false
        var calls = 0

        RetryManager(maxRetry = 4, initialDelay = 1).executeWithRetry<String> {
            calls++
            WnrResponse.Error(-1, "timeout")
        }

        assertEquals(1, calls)
    }

    @Test
    fun `predikat transient mengenali kode yang layak diulang`() {
        assertTrue(RetryManager.isTransientFailure(WnrResponse.Error<Any>(-1, "io")))
        assertTrue(RetryManager.isTransientFailure(WnrResponse.Error<Any>(408, "timeout")))
        assertTrue(RetryManager.isTransientFailure(WnrResponse.Error<Any>(429, "too many")))
        assertTrue(RetryManager.isTransientFailure(WnrResponse.Error<Any>(500, "server")))
        assertTrue(!RetryManager.isTransientFailure(WnrResponse.Error<Any>(401, "unauthorized")))
        assertTrue(!RetryManager.isTransientFailure(WnrResponse.Success("ok")))
    }
}
