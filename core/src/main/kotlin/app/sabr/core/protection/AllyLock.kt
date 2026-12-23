package app.sabr.core.protection

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * A lock held by someone the user trusts.
 *
 * Sabr shows a code once; the user gives it to their ally and does not keep it. From then on,
 * weakening protection needs the ally's code before the normal countdown. Without the code the
 * change waits [LONG_WAIT_MINUTES] instead, so nobody is ever trapped (invariant N1). Only a
 * salted, slow hash of the code is stored.
 */
data class AllyLock(val salt: String, val hash: String) {

    fun accepts(code: String): Boolean =
        MessageDigest.isEqual(decoder.decode(hash), derive(normalize(code), decoder.decode(salt)))

    companion object {
        const val LONG_WAIT_MINUTES = 1_440
        private const val CODE_LENGTH = 8
        private const val GROUP = 4
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256
        private const val ITERATIONS = 60_000

        /** No 0/O, 1/I/L or 5/S, so a code read out over the phone is not misheard. */
        private const val ALPHABET = "ABCDEFGHJKMNPQRTUVWXYZ2346789"
        private val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        private val decoder: Base64.Decoder = Base64.getUrlDecoder()

        fun newCode(random: SecureRandom = SecureRandom()): String =
            (1..CODE_LENGTH).map {
                ALPHABET[
                    random.nextInt(
                        ALPHABET.length,
                    ),
                ]
            }.joinToString("").chunked(GROUP).joinToString("-")

        fun of(code: String, random: SecureRandom = SecureRandom()): AllyLock {
            val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
            return AllyLock(encoder.encodeToString(salt), encoder.encodeToString(derive(normalize(code), salt)))
        }

        fun parse(salt: String, hash: String): AllyLock? = AllyLock(salt, hash).takeIf {
            runCatching { decoder.decode(salt).size == SALT_BYTES && decoder.decode(hash).size == HASH_BITS / Byte.SIZE_BITS }
                .getOrDefault(false)
        }

        private fun normalize(code: String): String = code.uppercase().filter { it in ALPHABET }

        private fun derive(code: String, salt: ByteArray): ByteArray =
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(PBEKeySpec((code + PADDING).toCharArray(), salt, ITERATIONS, HASH_BITS))
                .encoded

        /** PBEKeySpec refuses an empty password; an empty code must simply be wrong. */
        private const val PADDING = "."
    }
}
