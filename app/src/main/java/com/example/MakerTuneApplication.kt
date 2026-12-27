package com.example

import android.app.Application
import com.example.core.data.AppPreferencesRepository
import com.example.core.data.FirmwareProfileRepository

class AppContainer(application: Application) {
    val preferencesRepository = AppPreferencesRepository(application)
    val firmwareProfileRepository = FirmwareProfileRepository(application)
}

class MakerTuneApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
