package com.voicetap

import android.app.Application
import timber.log.Timber

class VoiceTapApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        // Inicializar Timber para logs detalhados
        Timber.plant(Timber.DebugTree())

        Timber.d("=== VoiceTap Application Iniciado ===")
    }
}
