package app.sabr

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import app.sabr.system.Languages

class SabrApplication : Application() {

    val container: AppContainer by lazy { AppContainer(this) }

    /** The texts in the language chosen for Sabr, on an Android that does not take care of that itself. */
    private var spoken: Resources? = null

    override fun getResources(): Resources = spoken ?: super.getResources()

    override fun onCreate() {
        super.onCreate()
        lookUpLanguage()
        container.onApplicationStarted()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        speakChosenLanguage()
    }

    /** Notices, the widget and the tile speak the new language from now on, and not only when they next change. */
    fun speakChosenLanguage() {
        lookUpLanguage()
        container.onLanguageChanged()
    }

    private fun lookUpLanguage() {
        val overlay = Languages.overlay(this)
        if (overlay == null && spoken == null) return
        spoken = overlay?.let { createConfigurationContext(it).resources }
        // Numbers and dates follow the texts.
        LocaleList.setDefault(overlay?.locales ?: Languages.ofPhone(this))
    }
}

val Context.appContainer: AppContainer get() = (applicationContext as SabrApplication).container
