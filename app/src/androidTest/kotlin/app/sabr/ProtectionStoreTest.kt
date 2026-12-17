package app.sabr

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.cooldown.MonotonicInstant
import app.sabr.core.protection.PendingChange
import app.sabr.core.protection.ProtectionSettings
import app.sabr.core.protection.ProtectionState
import app.sabr.core.protection.ProtectionStateMachine
import app.sabr.core.protection.SignedStateCodec
import app.sabr.core.protection.StoredState
import app.sabr.protection.KeystoreStateSigner
import app.sabr.protection.ProtectionRepository
import app.sabr.protection.SharedPreferencesStateStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

/**
 * The signed settings against the real Android Keystore: a save survives a fresh process view
 * of the store, and losing the Keystore key (as some OS updates and resets do) turns the state
 * into the strongest settings instead of the onboarding defaults.
 */
@RunWith(AndroidJUnit4::class)
class ProtectionStoreTest {

    private val context = TestEnvironment.context
    private val now = 1_700_000_000_000L

    private fun freshStore() = SharedPreferencesStateStore(context, SignedStateCodec(KeystoreStateSigner()))

    private fun repository(store: SharedPreferencesStateStore) = ProtectionRepository(
        store = store,
        machine = ProtectionStateMachine(TestEnvironment.container.clock),
        wallClock = { now },
        isDeviceOwner = { false },
        writer = { it.run() },
        onSaveFailed = { throw AssertionError("save failed", it) },
    )

    /** Puts back what the app itself had stored, so later tests and the reboot test see no change. */
    @After
    fun restoreTheAppsOwnState() {
        when (val stored = TestEnvironment.container.protection.state.value) {
            is StoredState.Valid -> freshStore().save(stored.state)
            else -> context.getSharedPreferences(
                PREFERENCES_FILE,
                Context.MODE_PRIVATE,
            ).edit().remove(STATE_KEY).commit()
        }
    }

    @Test
    fun aSavedStateIsReadBackByAFreshStoreWithTheRealKeystore() {
        val settings = ProtectionSettings.protectedDefaults(now).copy(
            cooldownMinutes = 30,
            blockSocialApps = true,
            allowedHosts = setOf("web.archive.org"),
        )
        val pending = PendingChange(settings.copy(isOn = false), CooldownSession(MonotonicInstant(42, 7), 1_800_000))
        listOf(ProtectionState(settings, null), ProtectionState(settings, pending)).forEach { state ->
            freshStore().save(state)
            assertEquals(StoredState.Valid(state), freshStore().load())
        }
    }

    @Test
    fun losingTheKeystoreKeyGivesTheStrongestSettingsNotTheDefaults() {
        freshStore().save(ProtectionState(ProtectionSettings.protectedDefaults(now).copy(cooldownMinutes = 60), null))
        KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }.deleteEntry(KEY_ALIAS)

        val store = freshStore()
        assertEquals(StoredState.Tampered, store.load())
        val protection = repository(store).currentProtection().settings
        assertEquals(
            ProtectionSettings.fullyProtected(protection.protectedSinceEpochMillis, isDeviceOwner = false),
            protection,
        )
        assertTrue(protection.isOn)
        assertEquals(60, protection.cooldownMinutes)
    }

    @Test
    fun turningOnAfterKeyLossKeepsTheStrongestSettings() {
        freshStore().save(ProtectionState(ProtectionSettings.protectedDefaults(now), null))
        KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }.deleteEntry(KEY_ALIAS)

        val store = freshStore()
        repository(store).turnOn()
        val reloaded = store.load() as StoredState.Valid
        assertEquals(60, reloaded.state.settings.cooldownMinutes)
    }

    private companion object {
        const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        const val KEY_ALIAS = "sabr.protection-state"
        const val PREFERENCES_FILE = "protection"
        const val STATE_KEY = "signed_state"
    }
}
