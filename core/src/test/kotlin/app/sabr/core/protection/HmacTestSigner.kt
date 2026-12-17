package app.sabr.core.protection

import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class HmacTestSigner(key: ByteArray) : StateSigner {
    private val keySpec = SecretKeySpec(key, "HmacSHA256")

    override fun sign(data: ByteArray): ByteArray = Mac.getInstance("HmacSHA256").apply { init(keySpec) }.doFinal(data)

    override fun verify(data: ByteArray, signature: ByteArray): Boolean = MessageDigest.isEqual(sign(data), signature)
}
