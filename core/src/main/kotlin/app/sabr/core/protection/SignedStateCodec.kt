package app.sabr.core.protection

import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.cooldown.MonotonicInstant
import app.sabr.core.dns.DomainName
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
            addSettings(settings)
            state.pendingChange?.let { pending ->
                addSettings(pending.target)
                add(pending.session.startedAt.elapsedMillis.toString())
                add(pending.session.startedAt.bootCount.toString())
                add(pending.session.durationMillis.toString())
            }
        }
        return fields.joinToString(FIELD_SEPARATOR)
    }

    private fun MutableList<String>.addSettings(settings: ProtectionSettings) {
        add(settings.isOn.toString())
        add(settings.protectedSinceEpochMillis.toString())
        add(settings.cooldownMinutes.toString())
        add(settings.blockSocialApps.toString())
        add(settings.useFamilyResolver.toString())
        add(settings.hardenedMode.toString())
        add(settings.allowedHosts.filter { DomainName.parse(it)?.value == it }.sorted().joinToString(HOST_SEPARATOR))
    }

    private fun deserialize(text: String): ProtectionState? {
        val fields = text.split(FIELD_SEPARATOR)
        val layout = when (fields.firstOrNull()) {
            FORMAT_VERSION -> Layout(SETTINGS_FIELD_COUNT)
            LEGACY_FORMAT_VERSION -> Layout(LEGACY_SETTINGS_FIELD_COUNT)
            else -> return null
        }
        if (fields.size != layout.settingsEnd && fields.size != layout.pendingEnd) return null
        val settings = settingsAt(fields, 1, layout)
        val pending = if (fields.size == layout.pendingEnd) {
            val sessionStart = layout.sessionStart
            PendingChange(
                target = settingsAt(fields, layout.settingsEnd, layout),
                session = CooldownSession(
                    startedAt = MonotonicInstant(fields[sessionStart].toLong(), fields[sessionStart + 1].toInt()),
                    durationMillis = fields[sessionStart + 2].toLong(),
                ),
            )
        } else {
            null
        }
        return ProtectionState(settings, pending)
    }

    private fun settingsAt(fields: List<String>, start: Int, layout: Layout): ProtectionSettings = ProtectionSettings(
        isOn = fields[start].toBooleanStrict(),
        protectedSinceEpochMillis = fields[start + 1].toLong(),
        cooldownMinutes = fields[start + 2].toInt(),
        blockSocialApps = fields[start + 3].toBooleanStrict(),
        useFamilyResolver = fields[start + 4].toBooleanStrict(),
        hardenedMode = fields[start + 5].toBooleanStrict(),
        allowedHosts = if (layout.hasAllowlist) hostsFrom(fields[start + ALLOWLIST_FIELD]) else emptySet(),
    )

    private fun hostsFrom(field: String): Set<String> =
        if (field.isEmpty()) emptySet() else field.split(HOST_SEPARATOR).toSet()

    /** Field positions for one format version: settings, then an optional pending target and session. */
    private class Layout(val settingsFieldCount: Int) {
        val settingsEnd = 1 + settingsFieldCount
        val sessionStart = settingsEnd + settingsFieldCount
        val pendingEnd = sessionStart + SESSION_FIELD_COUNT
        val hasAllowlist = settingsFieldCount > ALLOWLIST_FIELD
    }

    private companion object {
        /** Version 2 adds the allowlist. Version 1 states (0.1.x) still decode, with an empty allowlist. */
        const val FORMAT_VERSION = "sabr-state-2"
        const val LEGACY_FORMAT_VERSION = "sabr-state-1"
        const val FIELD_SEPARATOR = "|"
        const val HOST_SEPARATOR = ","
        const val SIGNATURE_SEPARATOR = '.'
        const val SETTINGS_FIELD_COUNT = 7
        const val LEGACY_SETTINGS_FIELD_COUNT = 6
        const val SESSION_FIELD_COUNT = 3
        const val ALLOWLIST_FIELD = 6
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        val decoder: Base64.Decoder = Base64.getUrlDecoder()
    }
}
