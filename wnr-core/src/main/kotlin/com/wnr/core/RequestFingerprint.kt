/**
 * Nama File    : RequestFingerprint.kt
 * Versi        : v2.1.1-AuditFix
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Pembuat fingerprint unik dari HTTP request (SHA-256 / HMAC-SHA256).
 *
 * Catatan audit (2026-12):
 * - Header volatil (Date, Host, Content-Length, User-Agent bawaan, Authorization)
 *   dikeluarkan dari hash agar dua request "sama" tidak dianggap berbeda hanya
 *   karena token/timestamp berubah.
 * - Body yang tidak bisa dibaca (streaming/one-shot) tidak membuat proses gagal.
 * - Charset eksplisit UTF-8 agar hash konsisten di semua platform.
 */

package com.wnr.core

import okhttp3.Request
import okio.Buffer
import java.io.File
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object RequestFingerprint {

    /**
     * Header yang selalu diabaikan karena berubah tiap request dan bukan bagian
     * dari "identitas" permintaan.
     */
    private val VOLATILE_HEADERS = setOf(
        "date", "host", "content-length", "connection", "accept-encoding",
        "user-agent", "authorization", "cookie", "x-request-id", "traceparent"
    )

    /**
     * Generate fingerprint dari HTTP request.
     *
     * @param includeHeaders bila diisi, hanya header tersebut yang ikut dihash
     * @param hmacKey bila diisi, memakai HMAC-SHA256
     */
    fun from(
        request: Request,
        includeHeaders: Set<String>? = null,
        hmacKey: String? = null
    ): String {
        val raw = buildRawData(request, includeHeaders)
        return if (hmacKey != null) hmacSha256(raw, hmacKey) else sha256(raw)
    }

    /** Cek apakah dua request identik berdasarkan fingerprint. */
    fun isSameRequest(
        req1: Request,
        req2: Request,
        includeHeaders: Set<String>? = null
    ): Boolean = from(req1, includeHeaders) == from(req2, includeHeaders)

    /** Simpan fingerprint ke file log (debug/audit). */
    fun saveFingerprintToLog(
        fingerprint: String,
        tag: String = "REQUEST",
        fileName: String = System.getProperty("user.home") + "/wnr_fingerprint.log"
    ) {
        File(fileName).appendText("[${tag.uppercase()}] 🧬 $fingerprint\n")
    }

    private fun buildRawData(request: Request, includeHeaders: Set<String>? = null): String {
        return buildString {
            append("URL:").append(request.url).append('\n')
            append("METHOD:").append(request.method).append('\n')

            request.headers.forEach { (key, value) ->
                val lower = key.lowercase()
                val allowed = when {
                    includeHeaders != null -> lower in includeHeaders.map { it.lowercase() }
                    else -> lower !in VOLATILE_HEADERS
                }
                if (allowed) append("HEADER:").append(lower).append(':').append(value).append('\n')
            }

            val body = request.body
            if (body != null) {
                append("BODY:")
                append(
                    try {
                        if (body.isOneShot() || body.isDuplex()) {
                            "<stream>"
                        } else {
                            val buffer = Buffer()
                            body.writeTo(buffer)
                            buffer.readUtf8()
                        }
                    } catch (_: Exception) {
                        "<unreadable>"
                    }
                )
            }
        }
    }

    private fun sha256(input: String): String =
        MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8)).toHex()

    private fun hmacSha256(input: String, key: String): String {
        val secret = SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA256")
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(secret)
        return mac.doFinal(input.toByteArray(Charsets.UTF_8)).toHex()
    }

    private fun ByteArray.toHex(): String =
        joinToString("") { "%02x".format(it) }
}
