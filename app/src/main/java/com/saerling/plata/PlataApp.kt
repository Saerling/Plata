package com.saerling.plata

import android.app.Application
import com.saerling.plata.data.Repo

class PlataApp : Application() {
    /** Se crea al primer uso: si solo despierta el lector de notificaciones, no se carga nada de la interfaz. */
    val repo: Repo by lazy { Repo(this) }

    companion object {
        lateinit var instance: PlataApp
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
    }
}
