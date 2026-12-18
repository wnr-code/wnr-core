/**
 * Nama File    : JsonSyntax.kt
 * Versi        : v1.0.0 (baru di wnr-core 2.3.0)
 * Dibuat Oleh  : wnr-code (https://github.com/wnr-code)
 *
 * Deskripsi    :
 * Validator sintaks JSON yang KETAT (RFC 8259), tanpa dependensi.
 *
 * Catatan audit (2026-12), D-03:
 * `JsonParser.isValidJson` dulu memakai `Gson.JsonParser.parseString`, dan Gson
 * bersifat **lenient**: `{nama:"Ani"}` (tanpa tanda kutip), `{'a':1}` (kutip
 * tunggal), angka berawalan nol, hingga teks setelah dokumen (`{"a":1} xyz`)
 * semuanya dianggap "valid". Akibatnya `JsonValidator`/`isValidJson` memberi
 * jawaban salah, dan `WnrResponse.parse` bisa mencoba mem-parse data rusak.
 *
 * Validator ini menolak semua bentuk di atas dan tidak memakai Gson sama sekali,
 * sehingga bisa diuji tanpa dependensi eksternal.
 */

package com.wnr.core

object JsonSyntax {

    /** Batas kedalaman agar input jahat (`[[[[…`) tidak menghabiskan stack. */
    const val MAX_DEPTH: Int = 512

    /** `true` bila [text] adalah **satu** nilai JSON yang valid dan utuh. */
    fun isValid(text: String): Boolean {
        if (text.isEmpty()) return false
        val parser = Parser(text)
        return try {
            parser.skipWhitespace()
            parser.parseValue(0)
            parser.skipWhitespace()
            parser.atEnd()
        } catch (_: InvalidJson) {
            false
        } catch (_: StackOverflowError) {
            false
        }
    }

    private class InvalidJson : RuntimeException(null, null, false, false)

    private class Parser(private val s: String) {
        private var i = 0

        fun atEnd() = i >= s.length

        fun skipWhitespace() {
            while (i < s.length) {
                when (s[i]) {
                    ' ', '\t', '\n', '\r' -> i++
                    else -> return
                }
            }
        }

        fun parseValue(depth: Int) {
            if (depth > MAX_DEPTH) throw InvalidJson()
            if (atEnd()) throw InvalidJson()
            when (val c = s[i]) {
                '{' -> parseObject(depth)
                '[' -> parseArray(depth)
                '"' -> parseString()
                't' -> expectLiteral("true")
                'f' -> expectLiteral("false")
                'n' -> expectLiteral("null")
                else -> if (c == '-' || c in '0'..'9') parseNumber() else throw InvalidJson()
            }
        }

        private fun parseObject(depth: Int) {
            i++ // '{'
            skipWhitespace()
            if (!atEnd() && s[i] == '}') { i++; return }
            while (true) {
                skipWhitespace()
                if (atEnd() || s[i] != '"') throw InvalidJson()   // kunci WAJIB string
                parseString()
                skipWhitespace()
                if (atEnd() || s[i] != ':') throw InvalidJson()
                i++
                skipWhitespace()
                parseValue(depth + 1)
                skipWhitespace()
                if (atEnd()) throw InvalidJson()
                when (s[i]) {
                    ',' -> { i++; continue }
                    '}' -> { i++; return }
                    else -> throw InvalidJson()
                }
            }
        }

        private fun parseArray(depth: Int) {
            i++ // '['
            skipWhitespace()
            if (!atEnd() && s[i] == ']') { i++; return }
            while (true) {
                skipWhitespace()
                parseValue(depth + 1)
                skipWhitespace()
                if (atEnd()) throw InvalidJson()
                when (s[i]) {
                    ',' -> { i++; continue }
                    ']' -> { i++; return }
                    else -> throw InvalidJson()
                }
            }
        }

        private fun parseString() {
            i++ // '"' pembuka
            while (i < s.length) {
                val c = s[i]
                when {
                    c == '"' -> { i++; return }
                    c == '\\' -> {
                        i++
                        if (atEnd()) throw InvalidJson()
                        when (s[i]) {
                            '"', '\\', '/', 'b', 'f', 'n', 'r', 't' -> i++
                            'u' -> {
                                if (i + 4 >= s.length) throw InvalidJson()
                                for (k in 1..4) {
                                    if (s[i + k].digitToIntOrNull(16) == null) throw InvalidJson()
                                }
                                i += 5
                            }
                            else -> throw InvalidJson()
                        }
                    }
                    c.code < 0x20 -> throw InvalidJson()      // kontrol mentah tidak boleh
                    else -> i++
                }
            }
            throw InvalidJson()                              // string tidak ditutup
        }

        private fun parseNumber() {
            if (s[i] == '-') {
                i++
                if (atEnd()) throw InvalidJson()
            }
            if (atEnd()) throw InvalidJson()
            // Bagian bulat: 0 atau [1-9][0-9]*  (nol di depan ditolak)
            if (s[i] == '0') {
                i++
            } else if (s[i] in '1'..'9') {
                while (!atEnd() && s[i].isAsciiDigit()) i++
            } else {
                throw InvalidJson()
            }
            // Pecahan
            if (!atEnd() && s[i] == '.') {
                i++
                if (atEnd() || !s[i].isAsciiDigit()) throw InvalidJson()
                while (!atEnd() && s[i].isAsciiDigit()) i++
            }
            // Eksponen
            if (!atEnd() && (s[i] == 'e' || s[i] == 'E')) {
                i++
                if (!atEnd() && (s[i] == '+' || s[i] == '-')) i++
                if (atEnd() || !s[i].isAsciiDigit()) throw InvalidJson()
                while (!atEnd() && s[i].isAsciiDigit()) i++
            }
        }

        private fun expectLiteral(literal: String) {
            if (i + literal.length > s.length) throw InvalidJson()
            if (!s.regionMatches(i, literal, 0, literal.length)) throw InvalidJson()
            i += literal.length
        }
    }

    private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'
}
