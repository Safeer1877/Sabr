package app.sabr.journey

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.sabr.core.journey.Journey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executor
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The private journal. It is encrypted with a key that never leaves the phone's secure hardware, is
 * kept out of backups, and can be erased in one tap. Nobody but the user ever sees it.
 */
class JourneyStore(context: Context, private val writer: Executor, private val onFailed: (Throwable) -> Unit) {

    private val file = File(context.noBackupFilesDir, "journey")
    private val mutableJourney = MutableStateFlow(load())
    val journey: StateFlow<Journey> = mutableJourney.asStateFlow()

    fun update(change: (Journey) -> Journey) {
        val changed = change(mutableJourney.value)
        mutableJourney.value = changed
        writer.execute { runCatching { save(changed) }.onFailure(onFailed) }
    }

    /** Removes the journal and its key, so no copy of the file can ever be read again. */
    fun erase() {
        mutableJourney.value = Journey()
        writer.execute {
            runCatching {
                file.delete()
                keyStore().deleteEntry(KEY_ALIAS)
            }.onFailure(onFailed)
        }
    }

    private fun load(): Journey {
        if (!file.exists()) return Journey()
        return runCatching { Journey.decode(String(decrypt(file.readBytes()))) }.onFailure(onFailed).getOrNull() ?: Journey()
    }

    private fun save(journey: Journey) {
        val next = File(file.path + ".new")
        next.writeBytes(encrypt(journey.encode().toByteArray()))
        check(next.renameTo(file)) { "Could not replace the journal" }
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(
            TRANSFORMATION,
        ).apply { init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey()) }
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun decrypt(stored: ByteArray): ByteArray {
        val key = checkNotNull(existingKey()) { "The journal key is gone" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, stored, 0, IV_BYTES))
        return cipher.doFinal(stored, IV_BYTES, stored.size - IV_BYTES)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun existingKey(): SecretKey? = keyStore().getKey(KEY_ALIAS, null) as? SecretKey

    private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
        init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
    }.generateKey()

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "sabr.journey"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}
