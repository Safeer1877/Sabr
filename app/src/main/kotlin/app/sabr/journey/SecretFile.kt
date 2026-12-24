package app.sabr.journey

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.security.KeyStore
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** How something is written as text, and what it is before anything was written. */
class SecretFormat<T>(val empty: T, val encode: (T) -> String, val decode: (String) -> T?)

/**
 * Something private that belongs to the user alone. It is encrypted with a key that never leaves the
 * phone's secure hardware, and is kept out of backups. The app sees every change at once; the file
 * follows on the [writer]'s thread, and changes in quick succession are written together.
 */
open class SecretFile<T>(
    context: Context,
    private val name: String,
    private val format: SecretFormat<T>,
    private val writer: Executor,
    private val onFailed: (Throwable) -> Unit,
) {
    private val file = File(context.noBackupFilesDir, name)
    private val keyAlias = "sabr.$name"
    private val isWaiting = AtomicBoolean()
    private val mutableValue = MutableStateFlow(load())
    val value: StateFlow<T> = mutableValue.asStateFlow()

    @Synchronized
    fun update(change: (T) -> T) {
        mutableValue.value = change(mutableValue.value)
        if (isWaiting.getAndSet(true)) return
        writer.execute {
            isWaiting.set(false)
            runCatching { save(mutableValue.value) }.onFailure(onFailed)
        }
    }

    /** Removes the file and its key, so no copy of it can ever be read again. */
    @Synchronized
    fun erase() {
        mutableValue.value = format.empty
        writer.execute {
            runCatching {
                file.delete()
                keyStore().deleteEntry(keyAlias)
            }.onFailure(onFailed)
        }
    }

    private fun load(): T {
        if (!file.exists()) return format.empty
        val text = runCatching { String(decrypt(file.readBytes())) }.onFailure(onFailed).getOrNull()
        return text?.let(format.decode) ?: format.empty
    }

    private fun save(value: T) {
        val next = File(file.path + ".new")
        next.writeBytes(encrypt(format.encode(value).toByteArray()))
        check(next.renameTo(file)) { "Could not replace the file $name" }
    }

    private fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, existingKey() ?: createKey())
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun decrypt(stored: ByteArray): ByteArray {
        val key = checkNotNull(existingKey()) { "The key of $name is gone" }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, stored, 0, IV_BYTES))
        return cipher.doFinal(stored, IV_BYTES, stored.size - IV_BYTES)
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun existingKey(): SecretKey? = keyStore().getKey(keyAlias, null) as? SecretKey

    private fun createKey(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
        init(
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
    }.generateKey()

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val IV_BYTES = 12
    }
}
