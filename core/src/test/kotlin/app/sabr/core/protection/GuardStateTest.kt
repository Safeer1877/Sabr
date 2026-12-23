package app.sabr.core.protection

import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class GuardStateTest {

    private val signer = HmacTestSigner(ByteArray(32) { 7 })
    private val codec = SignedStateCodec(signer)
    private val full = GuardSettings(
        hideShortVideos = true,
        checkBrowsers = true,
        shieldLevel = ShieldLevel.STRICT,
        pausedApps = setOf("com.instagram.android", "com.example.game"),
        pauseAtPrayer = true,
        night = NightWindow(1_320, 300),
    )

    @Test
    fun `every way of giving up a guard waits, and every way of adding one is instant`() {
        val lesser = listOf(
            full.copy(hideShortVideos = false),
            full.copy(checkBrowsers = false),
            full.copy(shieldLevel = ShieldLevel.STANDARD),
            full.copy(shieldLevel = ShieldLevel.OFF),
            full.copy(pausedApps = setOf("com.example.game")),
            full.copy(pauseAtPrayer = false),
            full.copy(night = null),
            full.copy(night = NightWindow(1_320, 240)),
            full.copy(night = NightWindow(1_380, 360)),
        )
        lesser.forEach { assertTrue("$it", full.weakens(it)) }
        assertFalse(full.weakens(full))
        assertFalse(full.weakens(full.copy(night = NightWindow(1_260, 360), pausedApps = full.pausedApps + "a.b")))
        assertFalse(GuardSettings().weakens(full))
    }

    @Test
    fun `the guard and ally survive the signed store`() {
        val settings = ProtectionSettings.protectedDefaults(5).copy(guard = full, allyLock = AllyLock.of("ABCD-2346"))
        val state = ProtectionState(settings, null)
        assertEquals(StoredState.Valid(state), codec.decode(codec.encode(state)))
    }

    @Test
    fun `states saved by 0_1_3 still decode, with the guard off`() {
        val bytes = "sabr-state-2|true|1700000000000|30|true|false|false|example.com".toByteArray()
        val encoder = Base64.getUrlEncoder().withoutPadding()
        val stored = encoder.encodeToString(bytes) + "." + encoder.encodeToString(signer.sign(bytes))
        val settings = (codec.decode(stored) as StoredState.Valid).state.settings
        assertEquals(setOf("example.com"), settings.allowedHosts)
        assertEquals(GuardSettings(), settings.guard)
        assertEquals(null, settings.allyLock)
    }

    @Test
    fun `bad package names and empty night windows are dropped`() {
        val clean = full.copy(
            pausedApps = setOf("com.ok.app", "a|b", "x,y.z", "plain"),
            night = NightWindow(5, 5),
        ).sanitized()
        assertEquals(setOf("com.ok.app"), clean.pausedApps)
        assertEquals(null, clean.night)
    }

    @Test
    fun `unverified settings check for explicit content`() {
        val guard = ProtectionSettings.fullyProtected(0, isDeviceOwner = false).guard
        assertTrue(guard.checkBrowsers)
        assertEquals(ShieldLevel.STANDARD, guard.shieldLevel)
    }
}
