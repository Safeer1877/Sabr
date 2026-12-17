package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.filter.BlockCategory

data class ProtectionSettings(
    val isOn: Boolean,
    val protectedSinceEpochMillis: Long,
    val cooldownMinutes: Int,
    val blockSocialApps: Boolean,
    val useFamilyResolver: Boolean,
    val hardenedMode: Boolean,
) {
    val enabledCategories: Set<BlockCategory>
        get() = buildSet {
            add(BlockCategory.ADULT)
            add(BlockCategory.BYPASS)
            if (blockSocialApps) add(BlockCategory.SOCIAL)
        }

    companion object {
        fun protectedDefaults(nowEpochMillis: Long): ProtectionSettings = ProtectionSettings(
            isOn = true,
            protectedSinceEpochMillis = nowEpochMillis,
            cooldownMinutes = Cooldown.MINIMUM_MINUTES,
            blockSocialApps = false,
            useFamilyResolver = false,
            hardenedMode = false,
        )
    }
}

data class PendingChange(val target: ProtectionSettings, val session: CooldownSession)

data class ProtectionState(val settings: ProtectionSettings, val pendingChange: PendingChange?)

object ProtectionPolicy {

    fun weakens(from: ProtectionSettings, to: ProtectionSettings): Boolean =
        (from.isOn && !to.isOn) ||
            (from.blockSocialApps && !to.blockSocialApps) ||
            (from.useFamilyResolver && !to.useFamilyResolver) ||
            (from.hardenedMode && !to.hardenedMode) ||
            to.cooldownMinutes < from.cooldownMinutes

    fun sanitize(settings: ProtectionSettings): ProtectionSettings =
        settings.copy(cooldownMinutes = settings.cooldownMinutes.coerceAtLeast(Cooldown.MINIMUM_MINUTES))
}
