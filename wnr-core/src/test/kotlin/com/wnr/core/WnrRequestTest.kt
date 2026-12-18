package com.wnr.core

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class WnrRequestTest {

    private val base = "https://api.example.com"

    @Test
    fun `base url dan endpoint digabung tanpa garis miring ganda`() {
        val url = WnrRequest.get("/users", "$base/").buildUrl()
        assertEquals("https://api.example.com/users", url)
    }

    @Test
    fun `query di-encode dengan benar`() {
        val url = WnrRequest.get("/search", base)
            .addQuery("q", "kotlin android")
            .addQuery("page", "2")
            .buildUrl()

        assertEquals("https://api.example.com/search?q=kotlin%20android&page=2", url)
    }

    @Test
    fun `query ditambahkan dengan ampersand bila endpoint sudah punya query`() {
        val url = WnrRequest.get("/search?type=a", base)
            .addQuery("page", "3")
            .buildUrl()

        assertEquals("https://api.example.com/search?type=a&page=3", url)
    }

    @Test
    fun `path parameter menggantikan placeholder`() {
        val url = WnrRequest.get("/users/{id}/posts/{postId}", base)
            .addPathParam("id", "7")
            .addPathParam("postId", "99")
            .buildUrl()

        assertEquals("https://api.example.com/users/7/posts/99", url)
    }

    @Test
    fun `endpoint absolut dipakai apa adanya`() {
        val url = WnrRequest.get("https://cdn.example.com/file.zip", base).buildUrl()
        assertEquals("https://cdn.example.com/file.zip", url)
    }

    @Test
    fun `build menghasilkan okhttp request dengan method yang benar`() {
        val get = WnrRequest.get("/a", base).addHeader("X-Test", "1").build()
        assertEquals("GET", get.method)
        assertEquals("1", get.header("X-Test"))
        assertTrue(get.body == null)

        val post = WnrRequest.post("/a", base).body("""{"a":1}""").build()
        assertEquals("POST", post.method)
        assertTrue(post.body != null)

        val delete = WnrRequest.delete("/a", base).build()
        assertEquals("DELETE", delete.method)
    }
}
