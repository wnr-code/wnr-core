/**
 * Nama File    : AntiDuplicateInterceptor.kt
 * Versi        : v3.1.0-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 * Pengembang   : AEP
 *
 * Deskripsi    :
 * Interceptor anti double-submit berbasis fingerprint request.
 *
 * Catatan audit (2026-12), BUG yang diperbaiki:
 * 1. Dulu fingerprint disimpan SEBELUM request dikirim dan tidak pernah kedaluwarsa,
 *    akibatnya request yang sama tidak bisa dikirim lagi selamanya (dan retry selalu
 *    diblokir → request sukses pertama bisa berubah jadi error).
 * 2. Sekarang: fingerprint dicek hanya dalam jendela waktu `duplicateWindowMs`,
 *    disimpan SETELAH request berhasil dikirim, dan request yang sedang di-retry
 *    (tag `WnrClient.RetryMarker`) otomatis dilewatkan.
 */

package com.wnr.core

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

class AntiDuplicateInterceptor(
    private val usePersistent: Boolean = false
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()

        // Retry dari client yang sama tidak boleh dianggap duplikat.
        if (request.tag(WnrClient.RetryMarker::class.java) != null) {
            return chain.proceed(request)
        }

        // Audit 2.3.0 (D-01): body streaming/one-shot tidak bisa dibaca tanpa merusak
        // request, dan dulu semua body seperti itu memakai penanda sama sehingga dua
        // upload berbeda dianggap duplikat. Lebih aman: lewati dedupe, jangan blokir.
        val fingerprint = RequestFingerprint.fromOrNull(request)
        if (fingerprint == null) {
            if (WnrCoreConfig.debugMode || WnrCoreConfig.enableLogging) {
                Logger.log("ℹ️ [DUPLICATE CHECK SKIPPED] Body tidak bisa dibaca (streaming/one-shot)")
            }
            return chain.proceed(request)
        }

        val isDuplicate = if (usePersistent) {
            FingerprintDatabase.exists(fingerprint)
        } else {
            RequestHistoryTracker.exists(fingerprint)
        }

        if (isDuplicate) {
            if (WnrCoreConfig.debugMode || WnrCoreConfig.enableLogging) {
                Logger.log("🛑 [DUPLICATE BLOCKED] Request fingerprint sudah ada: $fingerprint")
            }
            throw IOException("🚫 Request diblokir (duplikat): $fingerprint")
        }

        val response = chain.proceed(request)

        // Audit 2.3.1 (F-05): dulu fingerprint hanya disimpan untuk respons 2xx.
        // Untuk POST non-idempoten, respons 5xx berarti server *mungkin* sudah
        // memproses request (side effect terjadi, lalu gagal merespons) — mengirim
        // ulang body yang sama bisa membuat data ganda. Sekarang 2xx/3xx/5xx dicatat.
        // 4xx tidak dicatat karena request ditolak tanpa efek samping.
        val completed = response.code !in 400..499
        if (completed) {
            if (usePersistent) FingerprintDatabase.save(fingerprint) else RequestHistoryTracker.add(fingerprint)
            if (WnrCoreConfig.debugMode) {
                Logger.log("✅ [PASSED] Request diteruskan: $fingerprint (kode ${response.code})")
            }
        } else if (WnrCoreConfig.debugMode) {
            Logger.log("⏭️ [NOT RECORDED] Respons ${response.code} — request dianggap tidak diproses server.")
        }

        return response
    }
}
