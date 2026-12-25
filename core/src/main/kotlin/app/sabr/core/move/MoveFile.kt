package app.sabr.core.move

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.Normalizer
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** What came out of a file that someone chose. */
sealed interface Opened {
    data class Content(val text: String) : Opened

    data object WrongPassword : Opened

    /** Not a file that Sabr wrote, or one from a newer Sabr. */
    data object Unknown : Opened
}

/**
 * The file in which Sabr moves to another phone. It is closed with a password that only the user knows,
 * so it may lie anywhere. Sabr for Android and Sabr for iPhone open each other's files.
 *
 * It holds the mark, a version, how often the password was stretched (PBKDF2 with HMAC-SHA-256), the salt,
 * the nonce, and then the content under AES-256-GCM, which also covers everything before it.
 */
object MoveFile {
    const val SHORTEST_PASSWORD = 8
    const val MOST_BYTES = 40_000_000

    private const val VERSION: Byte = 1
    private const val ITERATIONS = 600_000
    private const val MOST_ITERATIONS = 5_000_000
    private const val SALT_BYTES = 16
    private const val NONCE_BYTES = 12
    private const val KEY_BITS = 256
    private const val TAG_BITS = 128
    private val mark = "SABRMOVE".toByteArray()
    private val headBytes = mark.size + 1 + Int.SIZE_BYTES + SALT_BYTES + NONCE_BYTES

    fun seal(text: String, password: String, random: SecureRandom = SecureRandom()): ByteArray {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val nonce = ByteArray(NONCE_BYTES).also(random::nextBytes)
        val head = ByteBuffer.allocate(headBytes).put(mark).put(VERSION).putInt(ITERATIONS).put(salt).put(nonce).array()
        return head + cipher(Cipher.ENCRYPT_MODE, password, head).doFinal(text.toByteArray())
    }

    fun open(file: ByteArray, password: String): Opened {
        if (!isOurs(file)) return Opened.Unknown
        val head = file.copyOf(headBytes)
        return try {
            Opened.Content(
                String(cipher(Cipher.DECRYPT_MODE, password, head).doFinal(file, headBytes, file.size - headBytes)),
            )
        } catch (_: GeneralSecurityException) {
            Opened.WrongPassword
        }
    }

    private fun isOurs(file: ByteArray): Boolean =
        file.size > headBytes && file.copyOf(mark.size).contentEquals(mark) && file[mark.size] == VERSION &&
            iterations(file) in 1..MOST_ITERATIONS

    private fun iterations(head: ByteArray): Int = ByteBuffer.wrap(head, mark.size + 1, Int.SIZE_BYTES).getInt()

    private fun cipher(mode: Int, password: String, head: ByteArray): Cipher {
        val salt = head.copyOfRange(headBytes - NONCE_BYTES - SALT_BYTES, headBytes - NONCE_BYTES)
        val nonce = head.copyOfRange(headBytes - NONCE_BYTES, headBytes)
        val spec = PBEKeySpec(plain(password).toCharArray(), salt, iterations(head), KEY_BITS)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, nonce))
            updateAAD(head)
        }
    }

    /** Letters of any language become the same plain characters on every phone before they are stretched. */
    private fun plain(password: String): String {
        val same = Normalizer.normalize(password.trim(), Normalizer.Form.NFC)
        return MessageDigest.getInstance("SHA-256").digest(same.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
