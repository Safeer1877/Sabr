package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.dns.DomainName
import app.sabr.core.filter.BlockCategory
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.ShieldLevel

data class ProtectionSettings(
    val isOn: Boolean,
    val protectedSinceEpochMillis: Long,
    val cooldownMinutes: Int,
    val blockSocialApps: Boolean,
    val useFamilyResolver: Boolean,
    val hardenedMode: Boolean,
    /** Sites the user unlocked through the countdown; see [app.sabr.core.filter.Allowlist]. */
    val allowedHosts: Set<String> = emptySet(),
    val guard: GuardSettings = GuardSettings(),
    val allyLock: AllyLock? = null,
) {
    val enabledCategories: Set<BlockCategory>
        get() = buildSet {
            add(BlockCategory.ADULT)
            add(BlockCategory.BYPASS)
            if (blockSocialApps) add(BlockCategory.SOCIAL)
        }

    /** Whether protection was ever turned on. Whoever never did is not asked about it. */
    val hasBegun: Boolean get() = isOn || protectedSinceEpochMillis > 0

    companion object {
        /** After the welcome: nothing is guarded, because nobody asked for it yet. */
        fun notBegun(): ProtectionSettings = protectedDefaults(0).copy(isOn = false)

        fun protectedDefaults(nowEpochMillis: Long): ProtectionSettings = ProtectionSettings(
            isOn = true,
            protectedSinceEpochMillis = nowEpochMillis,
            cooldownMinutes = Cooldown.MINIMUM_MINUTES,
            blockSocialApps = false,
            useFamilyResolver = false,
            hardenedMode = false,
        )

        /**
         * What Sabr uses when its stored settings cannot be verified (invariant S2: anything
         * unverifiable is treated as fully protected). On, with the longest countdown, and
         * hardened mode kept while Sabr is still Device Owner, so the countdown that releases
         * it stays reachable (N1). Social blocking and the family resolver stay off: they
         * change what the user sees and who receives their lookups (P1), which only the user
         * may choose. The in-app checks for explicit content are on; they can only act if the
         * user has already given Sabr the accessibility permission.
         */
        fun fullyProtected(sinceEpochMillis: Long, isDeviceOwner: Boolean): ProtectionSettings = ProtectionSettings(
            isOn = true,
            protectedSinceEpochMillis = sinceEpochMillis,
            cooldownMinutes = Cooldown.MAXIMUM_MINUTES,
            blockSocialApps = false,
            useFamilyResolver = false,
            hardenedMode = isDeviceOwner,
            guard = GuardSettings(checkBrowsers = true, shieldLevel = ShieldLevel.STANDARD),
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
            to.cooldownMinutes < from.cooldownMinutes ||
            !from.allowedHosts.containsAll(to.allowedHosts) ||
            from.guard.weakens(to.guard) ||
            (from.allyLock != null && to.allyLock != from.allyLock)

    fun sanitize(settings: ProtectionSettings): ProtectionSettings = settings.copy(
        cooldownMinutes = settings.cooldownMinutes.coerceAtLeast(Cooldown.MINIMUM_MINUTES),
        allowedHosts = settings.allowedHosts.filterTo(HashSet()) { DomainName.parse(it)?.value == it },
        guard = settings.guard.sanitized(),
    )
}
