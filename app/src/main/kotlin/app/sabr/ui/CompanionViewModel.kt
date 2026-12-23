package app.sabr.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import app.sabr.appContainer
import app.sabr.core.journey.Moment
import app.sabr.core.journey.MomentKind
import app.sabr.core.journey.Trigger
import app.sabr.core.prayer.City
import app.sabr.core.prayer.PrayerSettings
import java.time.Instant

/** Prayer and Heart: the parts of Sabr that have nothing to do with blocking. */
class CompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val journeys = application.appContainer.journeys
    val prayers = application.appContainer.prayers
    val reflections = application.appContainer.reflections
    val journey = journeys.journey

    fun pickCity(city: City) = prayers.save(PrayerSettings(city, remind = prayers.settings.value?.remind ?: false))

    fun remind(isOn: Boolean) {
        prayers.settings.value?.let { prayers.save(it.copy(remind = isOn)) }
    }

    fun record(kind: MomentKind, trigger: Trigger? = null) =
        journeys.update { it.with(Moment(Instant.now(), kind, trigger)) }

    fun saveIntention(text: String) = journeys.update { it.withIntention(text) }

    fun eraseJourney() = journeys.erase()
}
