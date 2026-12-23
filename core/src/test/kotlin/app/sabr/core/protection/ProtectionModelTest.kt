package app.sabr.core.protection

import app.sabr.core.cooldown.Cooldown
import app.sabr.core.cooldown.CooldownSession
import app.sabr.core.cooldown.MonotonicClock
import app.sabr.core.cooldown.MonotonicInstant
import app.sabr.core.guard.GuardSettings
import app.sabr.core.guard.NightWindow
import app.sabr.core.guard.ShieldLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Model-based tests for invariant S2 ("weakening always waits").
 *
 * A simulated device keeps a true time that never resets, plus Android's view of it
 * (elapsedRealtime, which restarts at zero on every boot, and a boot counter). Thousands of
 * random event sequences (requests, completes, cancels, time passing, reboots, process death
 * through the signed store) run against [ProtectionStateMachine], and after every step the test
 * checks the invariants against the true time rather than against the machine's own clock.
 */
class ProtectionModelTest {

    @Test
    fun `no event sequence weakens protection before the full countdown has really elapsed`() {
        repeat(SEQUENCES) { run(Random(SEED + it), bootCountKnown = true) }
    }

    @Test
    fun `an unknown boot count of minus one still cannot shorten the countdown`() {
        repeat(SEQUENCES) { run(Random(SEED + it), bootCountKnown = false) }
    }

    @Test
    fun `any single character change to a stored state is rejected or decodes to the same state`() {
        val random = Random(SEED)
        val codec = SignedStateCodec(HmacTestSigner(ByteArray(KEY_BYTES) { 3 }))
        repeat(STORED_STATES) {
            val state = randomState(random)
            val stored = codec.encode(state)
            assertEquals(StoredState.Valid(state), codec.decode(stored))
            for (index in stored.indices) {
                val replacement = STORED_ALPHABET.random(random)
                if (replacement == stored[index]) continue
                val edited = stored.substring(0, index) + replacement + stored.substring(index + 1)
                val decoded = codec.decode(edited)
                assertTrue(
                    "edit at $index gave $decoded",
                    decoded == StoredState.Tampered || decoded == StoredState.Valid(state),
                )
            }
            assertEquals(StoredState.Tampered, codec.decode(stored.dropLast(1)))
            assertEquals(StoredState.Tampered, codec.decode(stored.substringBefore('.')))
        }
    }

    @Test
    fun `a state from another key is never accepted even when the payload is identical`() {
        val random = Random(SEED)
        val mine = SignedStateCodec(HmacTestSigner(ByteArray(KEY_BYTES) { 1 }))
        val theirs = SignedStateCodec(HmacTestSigner(ByteArray(KEY_BYTES) { 2 }))
        repeat(STORED_STATES) {
            val state = randomState(random)
            assertEquals(StoredState.Tampered, mine.decode(theirs.encode(state)))
            assertNotEquals(mine.encode(state), theirs.encode(state))
        }
    }

    private fun run(random: Random, bootCountKnown: Boolean) {
        val device = SimulatedDevice(bootCountKnown)
        val machine = ProtectionStateMachine(device)
        val codec = SignedStateCodec(HmacTestSigner(ByteArray(KEY_BYTES) { 9 }))
        var state = ProtectionState(ProtectionSettings.protectedDefaults(0), null)
        var pendingStartedAtTrueMillis = 0L
        var allyAgreed = false
        repeat(STEPS) {
            val before = state
            when (random.nextInt(EVENT_KINDS)) {
                0, 1 -> {
                    val target = randomSettings(random)
                    val agreed = random.nextBoolean()
                    state = when (val outcome = machine.request(state, target, agreed)) {
                        is ChangeOutcome.Applied -> outcome.state.also {
                            assertEquals(ProtectionPolicy.sanitize(target), it.settings)
                        }
                        is ChangeOutcome.CooldownStarted -> outcome.state.also {
                            pendingStartedAtTrueMillis = device.trueMillis
                            allyAgreed = agreed
                        }
                    }
                }
                2 -> state = machine.completePending(state)
                3 -> state = machine.cancelPending(state)
                4 -> device.advance(random.nextLong(0, MAX_ADVANCE_MILLIS))
                5 -> device.advance(random.nextLong(0, LONG_ADVANCE_MILLIS))
                6 -> device.reboot(random)
                else -> state = (codec.decode(codec.encode(state)) as StoredState.Valid).state
            }
            if (ProtectionPolicy.weakens(before.settings, state.settings)) {
                val waited = device.trueMillis - pendingStartedAtTrueMillis
                val needsLongWait = before.settings.allyLock != null && !allyAgreed
                val required = Cooldown.minutesToMillis(
                    if (needsLongWait) AllyLock.LONG_WAIT_MINUTES else before.settings.cooldownMinutes,
                )
                assertTrue("weakened after $waited ms of $required ms", waited >= required)
                assertEquals(before.pendingChange?.target, state.settings)
            }
            assertTrue(state.settings.cooldownMinutes >= Cooldown.MINIMUM_MINUTES)
        }
    }

    private class SimulatedDevice(private val bootCountKnown: Boolean) : MonotonicClock {
        var trueMillis = 0L
            private set
        private var elapsedSinceBoot = INITIAL_UPTIME_MILLIS
        private var bootCount = 1

        override fun now(): MonotonicInstant =
            MonotonicInstant(elapsedSinceBoot, if (bootCountKnown) bootCount else UNKNOWN_BOOT_COUNT)

        fun advance(millis: Long) {
            trueMillis += millis
            elapsedSinceBoot += millis
        }

        fun reboot(random: Random) {
            val bootTime = random.nextLong(MIN_BOOT_MILLIS, MAX_BOOT_MILLIS)
            trueMillis += bootTime
            elapsedSinceBoot = bootTime
            bootCount++
        }
    }

    private fun randomSettings(random: Random) = ProtectionSettings(
        isOn = random.nextBoolean(),
        protectedSinceEpochMillis = random.nextLong(0, Long.MAX_VALUE),
        cooldownMinutes = COOLDOWN_CHOICES.random(random),
        blockSocialApps = random.nextBoolean(),
        useFamilyResolver = random.nextBoolean(),
        hardenedMode = random.nextBoolean(),
        allowedHosts = HOST_POOL.filter { random.nextInt(HOST_ODDS) == 0 }.toSet(),
        guard = GuardSettings(
            hideShortVideos = random.nextBoolean(),
            checkBrowsers = random.nextBoolean(),
            shieldLevel = ShieldLevel.entries.random(random),
            pausedApps = APP_POOL.filter { random.nextBoolean() }.toSet(),
            pauseAtPrayer = random.nextBoolean(),
            night = NIGHT_POOL.random(random),
        ),
        allyLock = ALLY_POOL.random(random),
    )

    private fun randomState(random: Random) = ProtectionState(
        randomSettings(random),
        if (random.nextBoolean()) {
            PendingChange(
                randomSettings(random),
                CooldownSession(MonotonicInstant(random.nextLong(), random.nextInt()), random.nextLong()),
            )
        } else {
            null
        },
    )

    private companion object {
        const val SEED = 2_026
        const val SEQUENCES = 2_000
        const val STEPS = 200
        const val EVENT_KINDS = 8
        const val MAX_ADVANCE_MILLIS = 20 * 60_000L
        const val LONG_ADVANCE_MILLIS = 25 * 3_600_000L
        const val INITIAL_UPTIME_MILLIS = 3_600_000L
        const val MIN_BOOT_MILLIS = 5_000L
        const val MAX_BOOT_MILLIS = 120_000L
        const val UNKNOWN_BOOT_COUNT = -1
        const val KEY_BYTES = 32
        const val STORED_STATES = 200
        const val STORED_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.|="
        const val HOST_ODDS = 3
        val HOST_POOL = listOf("web.archive.org", "example.com", "news.example.org")
        val APP_POOL = listOf("com.instagram.android", "com.example.game")
        val NIGHT_POOL = listOf(null, NightWindow(1_320, 300), NightWindow(1_380, 240), NightWindow(0, 360))
        val ALLY_POOL = listOf(null, AllyLock.of("ABCD-2346"), AllyLock.of("WXYZ-7892"))
        val COOLDOWN_CHOICES = listOf(-5, 0, 1, 6, 7, 15, 30, 60, 61, Int.MAX_VALUE / 120_000)
    }
}
