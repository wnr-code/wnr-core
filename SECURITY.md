# 🔐 Kebijakan Keamanan

## Melaporkan kerentanan

**Jangan** membuka issue publik untuk masalah keamanan.

Gunakan **private security advisory**:
<https://github.com/wnr-code/wnr-core/security/advisories/new>

Sertakan: versi yang terdampak, cara reproduksi, dampak, dan saran perbaikan bila ada.
Balasan pertama biasanya dalam 1–3 hari.

## Versi yang didukung

| Versi | Dukungan |
|---|---|
| 2.3.x | ✅ aktif |
| 2.1.x, 2.2.x | ⚠️ hanya perbaikan kritis |
| < 2.1 | ❌ tidak didukung |

## Yang sudah ditangani

Redaksi data sensitif di log (`Logger.redactUrl` / `redactJson`, sejak 2.3.0) dan pemisahan
kredensial pada penggabungan request (`getCoalesced`, sejak 2.3.1) — lihat
[`CHANGELOG.md`](CHANGELOG.md).

## Yang masih terbuka (jujur)

Daftar lengkap ada di [`docs/AUDIT-FUNGSIONAL.md`](docs/AUDIT-FUNGSIONAL.md) §6. Yang paling
relevan untuk keamanan:

1. `TokenAuthInterceptor` menyimpan token **statis global** — dua pengguna dalam satu proses
   saling menimpa. Untuk multi-user, buat interceptor sendiri per client.
2. `CircuitBreaker` bersifat global (bukan per-host).
3. Belum ada rate limit bawaan per-akun; `RateLimitInterceptor` menghitung per proses.
