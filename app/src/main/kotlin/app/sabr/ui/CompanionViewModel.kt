package app.sabr.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import app.sabr.appContainer
import app.sabr.core.journey.Entry
import app.sabr.core.journey.Journey
import app.sabr.core.journey.Moment
import app.sabr.core.journey.MomentKind
import app.sabr.core.journey.Trigger
import app.sabr.core.practice.BeadPlace
import app.sabr.core.practice.Hope
import app.sabr.core.practice.Practice
import app.sabr.core.practice.PracticeDay
import app.sabr.core.practice.SavedKind
import app.sabr.core.practice.hopingFor
import app.sabr.core.prayer.City
import app.sabr.core.prayer.PrayerSettings
import app.sabr.ui.screens.StepOfNow
import app.sabr.widget.SabrWidget
import java.time.Instant
import java.time.LocalDate

/** Prayer and Heart: the parts of Sabr that have nothing to do with blocking. */
class CompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val journeys = application.appContainer.journeys
    private val practices = application.appContainer.practice
    val reminders = application.appContainer.reminders
    val prayers = application.appContainer.prayers
    val reflections = application.appContainer.reflections
    val journey = journeys.value
    val practice = practices.value
    private var lastBeadAt = 0L

    fun pickCity(city: City) = prayers.save(PrayerSettings(city, remind = prayers.settings.value?.remind ?: false))

    fun remind(isOn: Boolean) {
        prayers.settings.value?.let { prayers.save(it.copy(remind = isOn)) }
    }

    fun record(kind: MomentKind, trigger: Trigger? = null) =
        journeys.update { it.with(Moment(Instant.now(), kind, trigger)) }

    fun changeJourney(change: Journey.() -> Journey) = journeys.update(change)

    fun write(entry: Entry) = journeys.update { it.write(entry) }

    val eraseJourney: () -> Unit = journeys::erase

    /** The welcome sets up the [hopes], and asks for no protection. A phone that was guarded before stays guarded. */
    fun finishWelcome(hopes: Set<Hope>) {
        practices.update { it.hopingFor(hopes) }
        val container = getApplication<Application>().appContainer
        container.protection.welcome(wasFiltering = container.starter.hasVpnConsent())
        if (container.protection.shouldProtect()) container.starter.start()
    }

    fun visit() {
        practices.update { it.visit(today()) }
        reminders.opened()
        SabrWidget.refresh(getApplication())
    }

    /** Something was offered on Home. Only a change is written. */
    fun offer(now: StepOfNow) {
        val habits = practice.value.habits
        if (habits.offer(now.step, now.part, today()) == habits) return
        practices.update { it.copy(habits = it.habits.offer(now.step, now.part, today())) }
    }

    fun take(now: StepOfNow) = practices.update { it.copy(habits = it.habits.take(now.step, now.part, today())) }

    /** The next bead of the string on the Heart page. */
    fun nextBead() {
        val seconds = secondsSinceLastBead()
        practices.update { practice ->
            val next = practice.beads.next()
            practice.copy(beads = next).count(today(), reflections.at(next).key, seconds = seconds)
        }
    }

    /** A remembrance said anywhere else, such as while waiting. */
    fun countDhikr(key: String) {
        val seconds = secondsSinceLastBead()
        practices.update { it.count(today(), key, seconds = seconds) }
    }

    /** Stays with [index] from now on, or goes back to the three after the prayer when it is null. */
    fun chooseDhikr(index: Int?) = practices.update {
        // Whoever taps what they already have must not lose their place in the round.
        val isSame = if (index == null) !it.beads.isOwn else it.beads.isOwn && it.beads.remembrance == index
        if (isSame) it else it.copy(beads = BeadPlace(index ?: 0, isOwn = index != null))
    }

    fun changeToday(edit: PracticeDay.() -> PracticeDay) = practices.update { it.change(today(), edit) }

    fun changePractice(change: Practice.() -> Practice) = practices.update(change)

    fun toggleSaved(kind: SavedKind, id: Int) =
        practices.update { it.toggleSaved(kind, id, System.currentTimeMillis()) }

    private fun secondsSinceLastBead(): Int {
        val now = SystemClock.elapsedRealtime()
        val seconds = if (lastBeadAt == 0L) 0 else ((now - lastBeadAt) / MILLIS_PER_SECOND).toInt()
        lastBeadAt = now
        return seconds
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1_000L
    }
}

/** Today in the user's own time zone, as the record counts days. */
fun today(): Long = LocalDate.now().toEpochDay()
