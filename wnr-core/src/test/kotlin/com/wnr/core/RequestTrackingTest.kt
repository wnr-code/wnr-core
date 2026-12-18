package com.wnr.core

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import okhttp3.Request
import org.junit.After
import org.junit.Before
import org.junit.Test

class RequestTrackingTest {

    @Before
    fun setUp() {
        RequestHistoryTracker.clear()
        WnrCoreConfig.duplicateWindowMs = 1_000L
        WnrCoreConfig.debugMode = false
    }

    @After
    fun tearDown() {
        RequestHistoryTracker.clear()
        WnrCoreConfig.duplicateWindowMs = 1_500L
    }

    @Test
    fun `fingerprint sama dianggap duplikat di dalam jendela waktu`() {
        RequestHistoryTracker.add("abc", now = 10_000L)

        assertTrue(RequestHistoryTracker.exists("abc", windowMs = 1_000L, now = 10_500L))
        assertFalse(RequestHistoryTracker.exists("abc", windowMs = 1_000L, now = 11_500L))
        assertFalse(RequestHistoryTracker.exists("lain", windowMs = 1_000L, now = 10_100L))
    }

    @Test
    fun `request yang gagal bisa dihapus agar bisa diulang`() {
        RequestHistoryTracker.add("abc")
        assertTrue(RequestHistoryTracker.exists("abc"))

        RequestHistoryTracker.remove("abc")
        assertFalse(RequestHistoryTracker.exists("abc"))
    }

    @Test
    fun `fingerprint mengabaikan header volatil`() {
        val a = Request.Builder()
            .url("https://api.example.com/users")
            .header("Authorization", "Bearer satu")
            .header("Date", "Mon, 01 Jan 2026 00:00:00 GMT")
            .build()

        val b = Request.Builder()
            .url("https://api.example.com/users")
            .header("Authorization", "Bearer dua")
            .header("Date", "Tue, 02 Jan 2026 00:00:00 GMT")
            .build()

        assertEquals(RequestFingerprint.from(a), RequestFingerprint.from(b))
    }

    @Test
    fun `fingerprint berbeda untuk url berbeda`() {
        val a = Request.Builder().url("https://api.example.com/users").get().build()
        val b = Request.Builder().url("https://api.example.com/posts").get().build()

        assertTrue(RequestFingerprint.from(a) != RequestFingerprint.from(b))
        assertTrue(RequestFingerprint.isSameRequest(a, a))
    }

    @Test
    fun `hmac berbeda dari sha biasa dan stabil`() {
        val request = Request.Builder().url("https://api.example.com/x").get().build()
        val plain = RequestFingerprint.from(request)
        val withKey = RequestFingerprint.from(request, hmacKey = "rahasia")

        assertTrue(plain != withKey)
        assertEquals(withKey, RequestFingerprint.from(request, hmacKey = "rahasia"))
    }

    @Test
    fun `persen download aman saat ukuran tidak diketahui`() {
        assertEquals(-1, DownloadHelper.percentOf(100, -1))
        assertEquals(-1, DownloadHelper.percentOf(100, 0))
        assertEquals(50, DownloadHelper.percentOf(50, 100))
        assertEquals(100, DownloadHelper.percentOf(200, 100))
    }

    @Test
    fun `token authorization dinormalisasi`() {
        assertEquals("Bearer abc", TokenAuthInterceptor.authorizationValue("abc"))
        assertEquals("Bearer abc", TokenAuthInterceptor.authorizationValue("Bearer abc"))
    }
}
