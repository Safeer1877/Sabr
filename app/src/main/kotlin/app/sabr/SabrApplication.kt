package app.sabr

import android.app.Application
import android.content.Context

class SabrApplication : Application() {

    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.onApplicationStarted()
    }
}

val Context.appContainer: AppContainer get() = (applicationContext as SabrApplication).container
