package app.sabr.core.protection

import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.cooldown.MonotonicInstant
import app.sabr.core.dns.DomainName
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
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
        add(settings.allowedHosts.filter { DomainName.parse(it)?.value == it }.sorted().joinToString(LIST_SEPARATOR))
        val guard = settings.guard.sanitized()
        add(guard.hideShortVideos.toString())
        add(guard.checkBrowsers.toString())
        add(guard.shieldLevel.name)
        add(guard.pausedApps.sorted().joinToString(LIST_SEPARATOR))
        add(guard.pauseAtPrayer.toString())
        add(guard.night?.let { "${it.startMinute}$LIST_SEPARATOR${it.endMinute}" }.orEmpty())
        add(settings.allyLock?.let { "${it.salt}$LIST_SEPARATOR${it.hash}" }.orEmpty())
        add(guard.uncheckedApps.sorted().joinToString(LIST_SEPARATOR))
        add(guard.dayMinutes?.toString().orEmpty())
        add(guard.holdsDoor.toString())
    }

    private fun deserialize(text: String): ProtectionState? {
        val fields = text.split(FIELD_SEPARATOR)
        val layout = when (fields.firstOrNull()) {
            FORMAT_VERSION -> Layout(SETTINGS_FIELD_COUNT)
            PICTURE_APPS_FORMAT_VERSION -> Layout(PICTURE_APPS_SETTINGS_FIELD_COUNT)
            GUARD_FORMAT_VERSION -> Layout(GUARD_SETTINGS_FIELD_COUNT)
            ALLOWLIST_FORMAT_VERSION -> Layout(ALLOWLIST_SETTINGS_FIELD_COUNT)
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
        allowedHosts = if (layout.hasAllowlist) listFrom(fields[start + ALLOWLIST_FIELD]).toSet() else emptySet(),
        guard = if (layout.hasGuard) guardAt(fields, start, layout) else GuardSettings(),
        allyLock = if (layout.hasGuard) allyFrom(fields[start + ALLY_FIELD]) else null,
    )

    private fun guardAt(fields: List<String>, start: Int, layout: Layout): GuardSettings {
        val values = fields.listIterator(start + GUARD_FIELD)
        return GuardSettings(
            hideShortVideos = values.next().toBooleanStrict(),
            checkBrowsers = values.next().toBooleanStrict(),
            shieldLevel = ShieldLevel.valueOf(values.next()),
            pausedApps = listFrom(values.next()).toSet(),
            pauseAtPrayer = values.next().toBooleanStrict(),
            night = nightFrom(values.next()),
            uncheckedApps = if (layout.hasUncheckedApps) {
                listFrom(
                    fields[start + UNCHECKED_APPS_FIELD],
                ).toSet()
            } else {
                emptySet()
            },
            dayMinutes = if (layout.hasDoor) fields[start + DAY_MINUTES_FIELD].ifEmpty { null }?.toInt() else null,
            holdsDoor = layout.hasDoor && fields[start + DOOR_FIELD].toBooleanStrict(),
        )
    }

    private fun nightFrom(field: String): NightWindow? {
        val (start, end) = listFrom(field).ifEmpty { return null }.map(String::toInt)
        return NightWindow(start, end)
    }

    private fun allyFrom(field: String): AllyLock? {
        val (salt, hash) = listFrom(field).ifEmpty { return null }
        return requireNotNull(AllyLock.parse(salt, hash)) { "Damaged ally lock" }
    }

    private fun listFrom(field: String): List<String> = field.split(LIST_SEPARATOR).filter { it.isNotEmpty() }

    /** Field positions for one format version: settings, then an optional pending target and session. */
    private class Layout(val settingsFieldCount: Int) {
        val settingsEnd = 1 + settingsFieldCount
        val sessionStart = settingsEnd + settingsFieldCount
        val pendingEnd = sessionStart + SESSION_FIELD_COUNT
        val hasAllowlist = settingsFieldCount > ALLOWLIST_FIELD
        val hasGuard = settingsFieldCount > ALLY_FIELD
        val hasUncheckedApps = settingsFieldCount > UNCHECKED_APPS_FIELD
        val hasDoor = settingsFieldCount > DOOR_FIELD
    }

    private companion object {
        /**
         * Version 2 added the allowlist, version 3 the in-app guard and ally lock, version 4 the
         * apps left out of the picture check, version 5 the time for a day and the door. Older states
         * still decode.
         */
        const val FORMAT_VERSION = "sabr-state-5"
        const val PICTURE_APPS_FORMAT_VERSION = "sabr-state-4"
        const val GUARD_FORMAT_VERSION = "sabr-state-3"
        const val ALLOWLIST_FORMAT_VERSION = "sabr-state-2"
        const val LEGACY_FORMAT_VERSION = "sabr-state-1"
        const val FIELD_SEPARATOR = "|"
        const val LIST_SEPARATOR = ","
        const val SIGNATURE_SEPARATOR = '.'
        const val SETTINGS_FIELD_COUNT = 17
        const val PICTURE_APPS_SETTINGS_FIELD_COUNT = 15
        const val GUARD_SETTINGS_FIELD_COUNT = 14
        const val ALLOWLIST_SETTINGS_FIELD_COUNT = 7
        const val LEGACY_SETTINGS_FIELD_COUNT = 6
        const val SESSION_FIELD_COUNT = 3
        const val ALLOWLIST_FIELD = 6
        const val GUARD_FIELD = 7
        const val ALLY_FIELD = 13
        const val UNCHECKED_APPS_FIELD = 14
        const val DAY_MINUTES_FIELD = 15
        const val DOOR_FIELD = 16
        val encoder: Base64.Encoder = Base64.getUrlEncoder().withoutPadding()
        val decoder: Base64.Decoder = Base64.getUrlDecoder()
    }
}
