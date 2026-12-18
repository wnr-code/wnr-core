/**
 * Nama File    : Pagination.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.0.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Helper paginasi yang tidak terikat ke bentuk response API tertentu.
 * Anda cukup memberi tahu cara mengambil satu halaman.
 *
 * Contoh (offset/paging biasa):
 * ```
 * val pager = Pager<User>(pageSize = 20) { page, size ->
 *     val res = api.getUsers(page, size)
 *     when (res) {
 *         is WnrResponse.Success -> Page(res.data.items, page, size, hasMore = res.data.hasNext)
 *         is WnrResponse.Error   -> throw IllegalStateException(res.message)
 *         WnrResponse.Loading    -> error("tidak mungkin")
 *     }
 * }
 *
 * pager.pages().collect { page -> tampilkan(page.items) }   // Flow, satu halaman per emisi
 * val semua: List<User> = pager.all(maxPages = 5)            // ambil berurutan
 * ```
 */

package com.wnr.core

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Satu halaman data. */
data class Page<T>(
    val items: List<T>,
    val page: Int,
    val size: Int,
    val hasMore: Boolean
) {
    val isEmpty: Boolean get() = items.isEmpty()
}

/**
 * Pengambil halaman berurutan.
 *
 * @param pageSize jumlah item per halaman (diteruskan ke [loader])
 * @param loader fungsi yang mengambil satu halaman (page dimulai dari 1)
 */
class Pager<T>(
    val pageSize: Int = 20,
    private val loader: suspend (page: Int, size: Int) -> Page<T>
) {
    init {
        require(pageSize > 0) { "pageSize harus > 0" }
    }

    /** Ambil satu halaman tertentu. */
    suspend fun page(page: Int): Page<T> {
        require(page >= 1) { "page dimulai dari 1" }
        return loader(page, pageSize)
    }

    /**
     * Aliran halaman sampai `hasMore == false` atau [maxPages] tercapai.
     * Pembatalan coroutine otomatis menghentikan pengambilan berikutnya.
     */
    fun pages(startPage: Int = 1, maxPages: Int = Int.MAX_VALUE): Flow<Page<T>> = flow {
        var current = startPage.coerceAtLeast(1)
        var fetched = 0
        while (true) {
            val loaded = loader(current, pageSize)
            emit(loaded)
            fetched++
            if (!loaded.hasMore || loaded.isEmpty || fetched >= maxPages) break
            current++
        }
    }

    /** Ambil semua item (hati-hati untuk dataset besar — gunakan [pages] untuk streaming). */
    suspend fun all(startPage: Int = 1, maxPages: Int = Int.MAX_VALUE): List<T> {
        val result = ArrayList<T>()
        pages(startPage, maxPages).collect { page -> result.addAll(page.items) }
        return result
    }
}
