// CE round20: verbatim move from :core commonMain/commonTest (zero-import/kotlin-test) @84cce23, unwired.
package com.tavro.core.network

/**
 * `application/x-www-form-urlencoded` body encoding, byte-for-byte
 * compatible with OkHttp's `FormBody.Builder.add` (the encoder the
 * RealDebrid client used before Networking Wave 2).
 *
 * OkHttp's form canonicalisation is NOT the same as
 * `java.net.URLEncoder` or Ktor's form builder, so this encoder is
 * pinned by tests instead of trusting either of those:
 * - space becomes `%20` (not `+` — that is URLEncoder, not FormBody),
 *   and a literal `+` becomes `%2B`
 * - `%` becomes `%25` (input is never treated as already-encoded)
 * - almost every punctuation character is percent-encoded
 *   (`! " # $ & ' ( ) , / : ; < = > ? @ [ \ ] ^ ` { | } ~`), so a
 *   magnet link's `:`/`?`/`&`/`=` and a hoster URL's `://` all go out
 *   encoded, exactly as FormBody sent them
 * - control characters (< 0x20), DEL (0x7F) and every non-ASCII
 *   character are percent-encoded as their UTF-8 bytes, uppercase hex
 * - only alphanumerics and `-`, `.`, `_`, `*` are copied literally
 *
 * The androidUnitTest suite compares this encoder against the real
 * OkHttp FormBody over every printable ASCII character, control and
 * non-ASCII samples, and realistic magnet/link values, so any drift
 * from FormBody fails CI rather than silently changing wire bytes.
 */
fun encodeFormComponent(value: String): String {
    val out = StringBuilder(value.length)
    for (byte in value.encodeToByteArray()) {
        val b = byte.toInt() and 0xFF
        when {
            b <= 0x20 || b == 0x7F || b >= 0x80 || b.toChar() in FORM_ENCODE_SET ->
                out.append('%')
                    .append(HEX_DIGITS[b shr 4])
                    .append(HEX_DIGITS[b and 0x0F])
            else -> out.append(b.toChar())
        }
    }
    return out.toString()
}

/** OkHttp `HttpUrl.FORM_ENCODE_SET` plus `+`/`%`, which FormBody always encodes. */
private const val FORM_ENCODE_SET = "!\"#\$&'(),/:;<=>?@[\\]^`{|}~+%"

private const val HEX_DIGITS = "0123456789ABCDEF"

/** Content type OkHttp's FormBody put on the wire (no charset parameter). */
const val FORM_CONTENT_TYPE = "application/x-www-form-urlencoded"

/**
 * Encodes [fields] as a form body, in order, `name=value` joined by `&` —
 * the exact bytes `FormBody.Builder` produced for the same pairs.
 */
fun encodeFormBody(fields: List<Pair<String, String>>): ByteArray =
    fields.joinToString("&") { (name, value) ->
        "${encodeFormComponent(name)}=${encodeFormComponent(value)}"
    }.encodeToByteArray()
