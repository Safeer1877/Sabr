package app.sabr.core.protection

import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.cooldown.MonotonicInstant
import java.util.Base64

interface StateSigner {
    fun sign(data: ByteArray): ByteArray
    fun verify(data: ByteArray, signature: ByteArray): Boolean
}

sealed interface StoredState {
    data object Missing : StoredState
    data object Tampered : StoredState
    data class Valid(val state: ProtectionState) : StoredState
}

class SignedStateCodec(private val signer: StateSigner) {

    fun encode(state: ProtectionState): String {
        val payload = serialize(state).toByteArray(Charsets.UTF_8)
        return encoder.encodeToString(payload) + SIGNATURE_SEPARATOR + encoder.encodeToString(signer.sign(payload))
    }

    fun decode(stored: String?): StoredState {
        if (stored.isNullOrEmpty()) return StoredState.Missing
        val state = runCatching {
            val payload = decoder.decode(stored.substringBefore(SIGNATURE_SEPARATOR))
            val signature = decoder.decode(stored.substringAfter(SIGNATURE_SEPARATOR, missingDelimiterValue = ""))
            if (signature.isEmpty() || !signer.verify(payload, signature)) {
                null
            } else {
                deserialize(
                    String(payload, Charsets.UTF_8),
                )
            }
        }.getOrNull()
        return state?.let(StoredState::Valid) ?: StoredState.Tampered
    }

    private fun serialize(state: ProtectionState): String {
        val settings = state.settings
        val fields = buildList {
            add(FORMAT_VERSION)
            add(settings.isOn.toString())
            add(settings.protectedSinceEpochMillis.toString())
            add(settings.cooldownMinutes.toString())
            add(settings.blockSocialApps.toString())
            add(settings.useFamilyResolver.toString())
            add(settings.hardenedMode.toString())
            state.pendingChange?.let { pending ->
                add(pending.target.isOn.toString())
                add(pending.target.protectedSinceEpochMillis.toString())
                add(pending.target.cooldownMinutes.toString())
                add(pending.target.blockSocialApps.toString())
                add(pending.target.useFamilyResolver.toString())
                add(pending.target.hardenedMode.toString())
                add(pending.session.startedAt.elapsedMillis.toString())
                add(pending.session.startedAt.bootCount.toString())
                add(pending.session.durationMillis.toString())
            }
        }
        return fields.joinToString(FIELD_SEPARATOR)
    }

    private fun deserialize(text: String): ProtectionState? {
        val fields = text.split(FIELD_SEPARATOR)
        if (fields.firstOrNull() != FORMAT_VERSION) return null
        if (fields.size != SETTINGS_END && fields.size != PENDING_END) return null
        val settings = settingsAt(fields, 1)
        val pending = if (fields.size == PENDING_END) {
            PendingChange(
                target = settingsAt(fields, SETTINGS_END),
                session = CooldownSession(
                    startedAt = MonotonicInstant(fields[SESSION_START].toLong(), fields[SESSION_START + 1].toInt()),
                    durationMillis = fields[SESSION_START + 2].toLong(),
                ),
            )
        } else {
            null
        }
        return ProtectionState(settings, pending)
    }

    private fun settingsAt(fields: List<String>, start: Int): ProtectionSettings = ProtectionSettings(
        isOn = fields[start].toBooleanStrict(),
        protectedSinceEpochMillis = fields[start + 1].toLong(),
        cooldownMinutes = fields[start + 2].toInt(),
        blockSocialApps = fields[start + 3].toBooleanStrict(),
        useFamilyResolver = fields[start + 4].toBooleanStrict(),
        hardenedMode = fields[start + 5].toBooleanStrict(),
    )

    private companion object {
        const val FORMAT_VERSION = "sabr-state-1"
        const val FIELD_SEPARATOR = "|"
        const val SIGNATURE_SEPARATOR = '.'
        const val SETTINGS_FIELD_COUNT = 6
        const val SETTINGS_END = 1 + SETTINGS_FIELD_COUNT
        const val SESSION_START = SETTINGS_END + SETTINGS_FIELD_COUNT
        const val SESSION_FIELD_COUNT = 3
        const val PENDING_END = SESSION_START + SESSION_FIELD_COUNT
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        val decoder: Base64.Decoder = Base64.getUrlDecoder()
    }
}
