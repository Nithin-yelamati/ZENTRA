package com.nithinyelamati.zentra.protocol

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Pairing cryptography (PROTOCOL.md §4). Must reproduce communication/protocol/test-vectors.json. */
object ZentraCrypto {
    private val COMMIT_LABEL = "ZENTRA-PAIR-v1|commit".toByteArray(Charsets.US_ASCII)
    private val FP = Regex("^[0-9a-f]{64}$")
    private val random = SecureRandom()

    fun hex(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (b in bytes) {
            val v = b.toInt() and 0xff
            append("0123456789abcdef"[v ushr 4]).append("0123456789abcdef"[v and 0x0f])
        }
    }

    fun fingerprint(der: ByteArray): String = hex(MessageDigest.getInstance("SHA-256").digest(der))

    fun isFingerprint(s: String) = FP.matches(s)

    fun deviceId(fp: String) = fp.take(16)

    fun newNonce(): ByteArray = ByteArray(32).also { random.nextBytes(it) }

    fun b64u(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** 32-byte base64url nonce; rejects padding and non-canonical encodings. */
    fun nonceFromB64u(s: String): ByteArray? {
        val bytes = runCatching { Base64.getUrlDecoder().decode(s) }.getOrNull() ?: return null
        return bytes.takeIf { it.size == 32 && b64u(it) == s }
    }

    fun commitment(nC: ByteArray, fpC: String, fpS: String): String {
        require(isFingerprint(fpC) && isFingerprint(fpS)) { "fingerprints must be 64 lowercase hex chars" }
        val md = MessageDigest.getInstance("SHA-256")
        md.update(COMMIT_LABEL)
        md.update(nC)
        md.update(fpC.toByteArray(Charsets.US_ASCII))
        md.update(fpS.toByteArray(Charsets.US_ASCII))
        return hex(md.digest())
    }

    /** 6-digit short authentication string. */
    fun sas(nC: ByteArray, nS: ByteArray, fpC: String, fpS: String): String {
        require(isFingerprint(fpC) && isFingerprint(fpS)) { "fingerprints must be 64 lowercase hex chars" }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(nC + nS, "HmacSHA256"))
        val out = mac.doFinal("ZENTRA-SAS-v1|$fpC|$fpS".toByteArray(Charsets.US_ASCII))
        val n = ((out[0].toLong() and 0xff) shl 24) or ((out[1].toLong() and 0xff) shl 16) or
            ((out[2].toLong() and 0xff) shl 8) or (out[3].toLong() and 0xff)
        return (n % 1_000_000).toString().padStart(6, '0')
    }
}
