package app.sabr.protection

import android.content.Context
import androidx.core.content.edit
import app.sabr.core.protection.ProtectionState
import app.sabr.core.protection.SignedStateCodec
import app.sabr.core.protection.StoredState

interface StateStore {
    fun load(): StoredState
    fun save(state: ProtectionState)
}

class SharedPreferencesStateStore(context: Context, private val codec: SignedStateCodec) : StateStore {

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /**
     * On some phones the secure hardware refuses the key for a moment. That is not tampering, so it is
     * asked again before Sabr falls back to its strongest settings.
     */
    override fun load(): StoredState {
        repeat(TRIES - 1) {
            val stored = codec.decode(preferences.getString(KEY_STATE, null))
            if (stored != StoredState.Tampered) return stored
            Thread.sleep(PAUSE_MILLIS)
        }
        return codec.decode(preferences.getString(KEY_STATE, null))
    }

    override fun save(state: ProtectionState) {
        val encoded = codec.encode(state)
        preferences.edit(commit = true) { putString(KEY_STATE, encoded) }
        check(preferences.getString(KEY_STATE, null) == encoded) { "Could not save protection state" }
    }

    private companion object {
        const val FILE_NAME = "protection"
        const val KEY_STATE = "signed_state"
        const val TRIES = 3
        const val PAUSE_MILLIS = 80L
    }
}
