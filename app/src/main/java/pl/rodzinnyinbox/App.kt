package pl.rodzinnyinbox

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager
import pl.rodzinnyinbox.ingestion.AppWorkerFactory
import pl.rodzinnyinbox.notifications.NotificationChannels

class App : Application(), Configuration.Provider {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationChannels.createAll(this)
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(AppWorkerFactory(container))
            .build()
}
