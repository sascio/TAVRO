// TAVRO secrets Slice B — test fake + hashPin vectors (LOCAL, sascio).
// Compile UNVERIFIED. Vectors are public SHA-256 constants, not secrets.
package com.tavro.core

/** In-memory fake honouring the fail-loud contract shape (no persistence). */
class FakeSecretStore : SecretStore {
    private val map = mutableMapOf<String, String>()
    override suspend fun get(key: String): String? = map[key]
    override suspend fun put(key: String, value: String?) {
        if (value == null) map.remove(key) else map[key] = value
    }
}

/**
 * Known-answer vectors every platform actual must reproduce exactly
 * (SHA-256 UTF-8 lowercase hex, no salt). Run on Android JVM + iOS sim:
 *   check(hashPin("") == EMPTY); check(hashPin("1234") == PIN_1234) ...
 */
object HashPinVectors {
    const val EMPTY = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    const val PIN_1234 = "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4"
    const val PIN_0000 = "9af15b336e6a9619928537df30b2e6a2376569fcf9d7e773eccede65606529a0"
}
