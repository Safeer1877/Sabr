package app.sabr.protection

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.sabr.core.protection.StateSigner
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

class KeystoreStateSigner : StateSigner {

    private val keyStore: KeyStore by lazy { KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) } }

    @Synchronized
    override fun sign(data: ByteArray): ByteArray = mac(existingKey() ?: generateKey()).doFinal(data)

    @Synchronized
    override fun verify(data: ByteArray, signature: ByteArray): Boolean {
        val key = existingKey() ?: return false
        return MessageDigest.isEqual(mac(key).doFinal(data), signature)
    }

    private fun existingKey(): SecretKey? = keyStore.getKey(KEY_ALIAS, null) as? SecretKey

    private fun generateKey(): SecretKey = KeyGenerator.getInstance(
        KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
        KEYSTORE_PROVIDER,
    )
        .apply {
            init(
                KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(KEY_SIZE_BITS)
                    .build(),
            )
        }
        .generateKey()

    private fun mac(key: SecretKey): Mac = Mac.getInstance(MAC_ALGORITHM).apply { init(key) }

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "sabr.protection-state"
        const val MAC_ALGORITHM = "HmacSHA256"
        const val KEY_SIZE_BITS = 256
    }
}
