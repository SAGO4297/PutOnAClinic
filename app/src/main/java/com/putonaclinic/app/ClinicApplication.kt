package com.putonaclinic.app

import android.app.Application

class ClinicApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.cloudSync.start()
    }
}
