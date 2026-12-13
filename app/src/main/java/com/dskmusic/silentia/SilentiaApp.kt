package com.dskmusic.silentia

import android.app.Application
import com.dskmusic.silentia.settings.Prefs

class SilentiaApp : Application() {
    companion object {
        lateinit var prefs: Prefs
        /** La actividad está en pantalla (para avisar solo si el usuario está en otra app). */
        @Volatile var visible = false
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
    }

    /** La síntesis es ligera y sin estado pesado; si el sistema pide memoria, solo se para la preescucha. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        runCatching { com.dskmusic.silentia.audio.TonePlayer.stop() }
    }
}
