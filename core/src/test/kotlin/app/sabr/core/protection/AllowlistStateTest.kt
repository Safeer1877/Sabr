package app.sabr.core.protection

import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.cooldown.MonotonicInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class AllowlistStateTest {

    private val signer = HmacTestSigner(ByteArray(32) { 7 })
    private val codec = SignedStateCodec(signer)
    private val base = ProtectionSettings.protectedDefaults(1_700_000_000_000)

    @Test
    fun `adding an entry waits through the countdown and removing one is instant`() {
        val withArchive = base.copy(allowedHosts = setOf("web.archive.org"))
        assertTrue(ProtectionPolicy.weakens(base, withArchive))
        assertTrue(
            ProtectionPolicy.weakens(
                withArchive,
                withArchive.copy(allowedHosts = setOf("web.archive.org", "a.example")),
            ),
        )
        assertFalse(ProtectionPolicy.weakens(withArchive, base))
        assertFalse(ProtectionPolicy.weakens(withArchive, withArchive))
    }

    @Test
    fun `the allowlist round trips through the signed store, with and without a pending change`() {
        val settings = base.copy(allowedHosts = setOf("web.archive.org", "example.com"))
        val pending = PendingChange(
            settings.copy(allowedHosts = settings.allowedHosts + "news.example.org"),
            CooldownSession(MonotonicInstant(5, 1), 420_000),
        )
        listOf(ProtectionState(settings, null), ProtectionState(settings, pending)).forEach { state ->
            assertEquals(StoredState.Valid(state), codec.decode(codec.encode(state)))
        }
    }

    @Test
    fun `states saved by 0_1_x still decode, with an empty allowlist`() {
        val legacyPlain = "sabr-state-1|true|1700000000000|30|true|false|false"
        val legacyPending = "$legacyPlain|false|1700000000000|30|true|false|false|123456|9|1800000"
        assertEquals(
            StoredState.Valid(ProtectionState(base.copy(cooldownMinutes = 30, blockSocialApps = true), null)),
            codec.decode(signed(legacyPlain)),
        )
        val decoded = codec.decode(signed(legacyPending)) as StoredState.Valid
        assertEquals(false, decoded.state.pendingChange!!.target.isOn)
        assertEquals(emptySet<String>(), decoded.state.settings.allowedHosts)
    }

    @Test
    fun `invalid host strings are dropped by sanitize and never written`() {
        val dirty = base.copy(allowedHosts = setOf("ok.example", "bad|host", "a,b.example", "UPPER.example"))
        assertEquals(setOf("ok.example"), ProtectionPolicy.sanitize(dirty).allowedHosts)
        val decoded = codec.decode(codec.encode(ProtectionState(dirty, null))) as StoredState.Valid
        assertEquals(setOf("ok.example"), decoded.state.settings.allowedHosts)
    }

    @Test
    fun `unverified settings start with an empty allowlist`() {
        assertEquals(emptySet<String>(), ProtectionSettings.fullyProtected(0, false).allowedHosts)
    }

    private fun signed(payload: String): String {
        val bytes = payload.toByteArray()
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return encoder.encodeToString(bytes) + "." + encoder.encodeToString(signer.sign(bytes))
    }
}
