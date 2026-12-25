package com.invi.app

import android.app.Application
import com.invi.app.core.AppContainer

class InviApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
