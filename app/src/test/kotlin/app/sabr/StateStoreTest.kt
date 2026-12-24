package app.sabr

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.ProtectionState
import app.sabr.core.protection.SignedStateCodec
import app.sabr.core.protection.StateSigner
import app.sabr.core.protection.StoredState
import app.sabr.protection.SharedPreferencesStateStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class StateStoreTest {
    private val signer = StubbornSigner()
    private val store =
        SharedPreferencesStateStore(ApplicationProvider.getApplicationContext<Context>(), SignedStateCodec(signer))
    private val state = ProtectionState(ProtectionSettings.protectedDefaults(NOW), null)

    @Test
    fun `a key that is refused for a moment is not tampering`() {
        store.save(state)
        signer.refusals = 2
        assertEquals(StoredState.Valid(state), store.load())
    }

    @Test
    fun `settings that cannot be proven are never trusted`() {
        store.save(state)
        signer.refusals = Int.MAX_VALUE
        assertEquals(StoredState.Tampered, store.load())
    }

    private class StubbornSigner : StateSigner {
        var refusals = 0

        override fun sign(data: ByteArray): ByteArray = data.reversedArray()

        override fun verify(data: ByteArray, signature: ByteArray): Boolean {
            check(refusals-- <= 0) { "Not now" }
            return signature.contentEquals(data.reversedArray())
        }
    }

    private companion object {
        const val NOW = 1_800_000_000_000
    }
}
