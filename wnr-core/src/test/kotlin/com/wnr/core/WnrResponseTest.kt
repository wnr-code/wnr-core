package com.wnr.core

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Test

class WnrResponseTest {

    @Test
    fun `state helper bekerja untuk success`() {
        val res: WnrResponse<Int> = WnrResponse.Success(42)

        assertTrue(res.isSuccess())
        assertTrue(!res.isError())
        assertTrue(!res.isLoading())
        assertEquals(42, res.getOrNull())
        assertEquals(42, res.getOrThrow())
        assertNull(res.throwableOrNull())
    }

    @Test
    fun `state helper bekerja untuk error`() {
        val cause = IllegalStateException("boom")
        val res: WnrResponse<Int> = WnrResponse.Error(500, "Server error", cause)

        assertTrue(res.isError())
        assertNull(res.getOrNull())
        assertEquals(cause, res.throwableOrNull())

        val thrown = runCatching { res.getOrThrow() }.exceptionOrNull()
        assertTrue(thrown is IllegalStateException)
        assertEquals(cause, thrown?.cause)
    }

    @Test
    fun `loading tidak punya data`() {
        val res: WnrResponse<Int> = WnrResponse.Loading

        assertTrue(res.isLoading())
        assertNull(res.getOrNull())
        assertTrue(runCatching { res.getOrThrow() }.isFailure)
    }

    @Test
    fun `map hanya mengubah isi success`() {
        val success: WnrResponse<Int> = WnrResponse.Success(10)
        assertEquals(WnrResponse.Success(20), success.map { it * 2 })

        val error: WnrResponse<Int> = WnrResponse.Error(400, "bad")
        val mapped = error.map { it * 2 }
        assertTrue(mapped is WnrResponse.Error)
        assertEquals(400, (mapped as WnrResponse.Error).code)

        val loading: WnrResponse<Int> = WnrResponse.Loading
        assertTrue(loading.map { it * 2 } is WnrResponse.Loading)
    }

    @Test
    fun `fold memilih cabang yang tepat`() {
        val success: WnrResponse<String> = WnrResponse.Success("ok")
        val text = success.fold(
            onSuccess = { "S:$it" },
            onError = { code, msg -> "E:$code:$msg" },
            onLoading = { "L" }
        )
        assertEquals("S:ok", text)

        val error: WnrResponse<String> = WnrResponse.Error(404, "not found")
        val errorText = error.fold(
            onSuccess = { "S:$it" },
            onError = { code, msg -> "E:$code:$msg" },
            onLoading = { "L" }
        )
        assertEquals("E:404:not found", errorText)
    }
}
