package com.holoskirmish.app

import android.app.Application
import com.holoskirmish.app.di.allAppModules
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class HoloSkirmishApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@HoloSkirmishApp)
            modules(allAppModules)
        }
    }
}
