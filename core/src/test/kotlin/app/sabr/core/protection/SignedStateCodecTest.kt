package app.sabr.core.protection

import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.cooldown.MonotonicInstant
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class SignedStateCodecTest {

    private val codec = SignedStateCodec(HmacTestSigner(ByteArray(32) { 7 }))
    private val settings = ProtectionSettings.protectedDefaults(1_700_000_000_000)
    private val withPending = ProtectionState(
        settings,
        PendingChange(settings.copy(isOn = false), CooldownSession(MonotonicInstant(123_456, 9), 420_000)),
    )

    @Test
    fun `state round trips with and without a pending change`() {
        val plain = ProtectionState(settings.copy(blockSocialApps = true, cooldownMinutes = 30), null)
        assertEquals(StoredState.Valid(plain), codec.decode(codec.encode(plain)))
        assertEquals(StoredState.Valid(withPending), codec.decode(codec.encode(withPending)))
    }

    @Test
    fun `nothing stored is reported as missing`() {
        assertEquals(StoredState.Missing, codec.decode(null))
        assertEquals(StoredState.Missing, codec.decode(""))
    }

    @Test
    fun `an edited payload is rejected`() {
        val encoded = codec.encode(ProtectionState(settings, null))
        val payload = String(Base64.getUrlDecoder().decode(encoded.substringBefore('.')))
        val forged = Base64.getUrlEncoder().withoutPadding().encodeToString(
            payload.replace("|true|", "|false|").toByteArray(),
        )
        assertEquals(StoredState.Tampered, codec.decode(forged + "." + encoded.substringAfter('.')))
    }

    @Test
    fun `a state signed with another key is rejected`() {
        val other = SignedStateCodec(HmacTestSigner(ByteArray(32) { 8 }))
        assertEquals(
            StoredState.Tampered,
            codec.decode(other.encode(ProtectionState(settings.copy(isOn = false), null))),
        )
    }

    @Test
    fun `garbage and unsigned values are rejected`() {
        assertEquals(StoredState.Tampered, codec.decode("not-a-state"))
        assertEquals(
            StoredState.Tampered,
            codec.decode(codec.encode(ProtectionState(settings, null)).substringBefore('.')),
        )
        assertEquals(StoredState.Tampered, codec.decode("%%%.%%%"))
    }
}
