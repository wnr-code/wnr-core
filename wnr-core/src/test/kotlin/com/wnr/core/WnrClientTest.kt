package com.wnr.core

import com.wnr.annotations.GET
import com.wnr.builder.WnrClientBuilder
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Before
import org.junit.Test

/**
 * Test integrasi HTTP memakai MockWebServer (tanpa jaringan internet).
 * Butuh dependensi `mockwebserver` yang sudah dideklarasikan di build.gradle.kts.
 */
class WnrClientTest {

    private lateinit var server: MockWebServer

    interface TestApi {
        @GET("/hello")
        suspend fun hello(): WnrResponse<String>

        @GET("/hello")
        fun helloBlocking(): WnrResponse<String>
    }

    interface FlowApi {
        @GET("/stream")
        fun stream(): kotlinx.coroutines.flow.Flow<WnrResponse<String>>
    }

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()

        WnrCoreConfig.enableLogging = false
        WnrCoreConfig.rejectDuplicateRequest = false
        WnrCoreConfig.enableRetry = false
        WnrCoreConfig.defaultHeaders.clear()
        WnrCoreConfig.circuitBreakerEnabled = false
        CircuitBreaker.forceReset()
    }

    @After
    fun tearDown() {
        server.shutdown()
        WnrCoreConfig.enableRetry = true
        WnrCoreConfig.circuitBreakerEnabled = true
        WnrCoreConfig.defaultHeaders.clear()
    }

    private fun newClient(): WnrClient =
        WnrClient.Builder()
            .baseUrl(server.url("/").toString())
            .enableLogging(false)
            .build()

    @Test
    fun `get mengembalikan body saat sukses`(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

        val response = newClient().get("/ping")

        assertTrue(response is WnrResponse.Success)
        val body = (response as WnrResponse.Success<String>).data
        assertEquals("""{"ok":true}""", body)
        assertEquals("/ping", server.takeRequest().path)
    }

    @Test
    fun `kode error http dikembalikan sebagai WnrResponse Error`(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(404).setBody("tidak ada"))

        val response = newClient().get("/hilang")

        assertTrue(response is WnrResponse.Error)
        assertEquals(404, (response as WnrResponse.Error).code)
    }

    @Test
    fun `post mengirim body json`(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":9}"""))

        val response = newClient().post("/users", """{"name":"Ani"}""")

        assertTrue(response is WnrResponse.Success)
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("""{"name":"Ani"}""", recorded.body.readUtf8())
    }

    @Test
    fun `header default ikut terkirim`(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        WnrCoreConfig.defaultHeaders["X-App"] = "wnr-core"

        newClient().get("/ping")

        assertEquals("wnr-core", server.takeRequest().getHeader("X-App"))
    }

    @Test
    fun `kelas error koneksi menjadi kode -1`(): Unit = runBlocking {
        server.shutdown() // port mati

        val response = newClient().get("/whatever")

        assertTrue(response is WnrResponse.Error)
        assertEquals(-1, (response as WnrResponse.Error).code)
    }

    @Test
    fun `proxy anotasi mendukung suspend fun`(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"msg":"hai"}"""))
        val api = WnrClientBuilder.build<TestApi>(server.url("/").toString())

        val response = api.hello()

        assertTrue(response is WnrResponse.Success)
        assertEquals("""{"msg":"hai"}""", (response as WnrResponse.Success<String>).data)
        assertEquals("/hello", server.takeRequest().path)
    }

    @Test
    fun `proxy anotasi mendukung fungsi blocking`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("halo"))
        val api = WnrClientBuilder.build<TestApi>(server.url("/").toString())

        val response = api.helloBlocking()

        assertTrue(response is WnrResponse.Success)
        assertEquals("halo", (response as WnrResponse.Success<String>).data)
    }

    @Test
    fun `flow mengirim satu emisi`(): Unit = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("flow"))
        val api = WnrClientBuilder.build<FlowApi>(server.url("/").toString())

        val response = api.stream().first()

        assertTrue(response is WnrResponse.Success)
        assertEquals("flow", (response as WnrResponse.Success<String>).data)
    }
}
