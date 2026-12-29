package com.tavro.core.gifts

import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

sealed class ReceiptVerificationResult {
    data class Verified(val receipt: SignedGiftReceipt) : ReceiptVerificationResult()
    data class Rejected(val reason: String) : ReceiptVerificationResult()
}

class Es256ReceiptVerifier(
    private val publicKeySpkiBase64: String,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    },
) {
    private val parsedPublicKey: PublicKey? by lazy {
        val clean = publicKeySpkiBase64.trim()
        if (clean.isEmpty()) return@lazy null
        runCatching {
            val der = Base64.getDecoder().decode(clean)
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(der))
        }.getOrNull()
    }

    fun verify(
        envelope: MintGiftReceiptEnvelope,
        expectedUserId: String,
        nowMs: Long,
        clockSkewToleranceMs: Long = MAX_CLOCK_SKEW_MS,
    ): ReceiptVerificationResult {
        val pubKey = parsedPublicKey
            ?: return ReceiptVerificationResult.Rejected("PUBLIC_KEY_MISSING")

        if (expectedUserId.isBlank()) {
            return ReceiptVerificationResult.Rejected("MISSING_USER_ID")
        }

        val payloadB64 = envelope.payloadB64.trim()
        val sigB64 = envelope.signatureB64.trim()
        if (payloadB64.isEmpty() || sigB64.isEmpty()) {
            return ReceiptVerificationResult.Rejected("EMPTY_RECEIPT")
        }
        // Bound decode/verify work before touching attacker-sized input
        // (tampered on-disk receipt or a hostile mint response). A real
        // ES256 signature is 64 raw bytes (~86 b64url chars) or a short
        // DER sequence; a real payload is far below the payload cap even
        // with many grants.
        if (payloadB64.length > MAX_PAYLOAD_B64_CHARS || sigB64.length > MAX_SIGNATURE_B64_CHARS) {
            return ReceiptVerificationResult.Rejected("RECEIPT_TOO_LARGE")
        }

        val rawSig = runCatching { Base64.getUrlDecoder().decode(sigB64) }.getOrNull()
            ?: return ReceiptVerificationResult.Rejected("INVALID_SIGNATURE_ENCODING")

        val derSig = if (rawSig.size == 64) {
            p1363ToDer(rawSig)
        } else {
            rawSig
        }

        val sigOk = runCatching {
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(pubKey)
                update(payloadB64.toByteArray(Charsets.US_ASCII))
                verify(derSig)
            }
        }.getOrDefault(false)

        if (!sigOk) {
            return ReceiptVerificationResult.Rejected("BAD_SIGNATURE")
        }

        val receipt = runCatching {
            val decoded = String(Base64.getUrlDecoder().decode(payloadB64), Charsets.UTF_8)
            json.decodeFromString<SignedGiftReceipt>(decoded)
        }.getOrNull() ?: return ReceiptVerificationResult.Rejected("MALFORMED_PAYLOAD")

        if (receipt.v != 1 || receipt.aud != "tavro") {
            return ReceiptVerificationResult.Rejected("UNSUPPORTED_CLAIMS")
        }
        if (receipt.sub != expectedUserId) {
            return ReceiptVerificationResult.Rejected("USER_MISMATCH")
        }
        // Envelope metadata must agree with the signed payload when both
        // sides carry it (mint always sets both from the same values;
        // legacy stored envelopes may lack kid/version and stay readable).
        val envelopeKid = envelope.kid.trim()
        if (envelopeKid.isNotEmpty() && receipt.kid.isNotEmpty() && envelopeKid != receipt.kid) {
            return ReceiptVerificationResult.Rejected("KID_MISMATCH")
        }
        if (envelope.entitlementVersion != 0 && envelope.entitlementVersion != receipt.ver) {
            return ReceiptVerificationResult.Rejected("VERSION_MISMATCH")
        }
        if (receipt.iatMs > nowMs + clockSkewToleranceMs) {
            return ReceiptVerificationResult.Rejected("ISSUED_IN_FUTURE")
        }
        if (receipt.expMs <= nowMs) {
            return ReceiptVerificationResult.Rejected("RECEIPT_EXPIRED")
        }

        return ReceiptVerificationResult.Verified(receipt)
    }

    companion object {
        const val MAX_CLOCK_SKEW_MS = 5 * 60 * 1000L
        const val MAX_PAYLOAD_B64_CHARS = 512_000
        const val MAX_SIGNATURE_B64_CHARS = 256

        /**
         * Converts WebCrypto / JWS IEEE P1363 raw 64-byte (r || s) ECDSA P-256 signature
         * into ASN.1 DER sequence bytes expected by `SHA256withECDSA`.
         */
        fun p1363ToDer(raw: ByteArray): ByteArray {
            require(raw.size == 64) { "Expected 64-byte P1363 P-256 signature, got ${raw.size}" }
            val r = toDerPositiveInt(raw.copyOfRange(0, 32))
            val s = toDerPositiveInt(raw.copyOfRange(32, 64))
            val contentLen = 2 + r.size + 2 + s.size
            val out = ByteArrayOutputStream(2 + contentLen)
            out.write(0x30)
            out.write(contentLen)
            out.write(0x02)
            out.write(r.size)
            out.write(r)
            out.write(0x02)
            out.write(s.size)
            out.write(s)
            return out.toByteArray()
        }

        private fun toDerPositiveInt(bytes: ByteArray): ByteArray {
            var offset = 0
            while (offset < bytes.size - 1 && bytes[offset] == 0.toByte()) {
                offset++
            }
            val needsLeadingZero = (bytes[offset].toInt() and 0x80) != 0
            val slicedLen = bytes.size - offset
            val out = ByteArray(if (needsLeadingZero) slicedLen + 1 else slicedLen)
            System.arraycopy(bytes, offset, out, if (needsLeadingZero) 1 else 0, slicedLen)
            return out
        }
    }
}
