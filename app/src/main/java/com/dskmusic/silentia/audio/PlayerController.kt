package com.dskmusic.silentia.audio

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.data.CurrentMix
import com.dskmusic.silentia.data.Store

enum class PlayState { STOPPED, PLAYING, PAUSED }

/**
 * Puente entre la UI y el servicio de reproducción (mismo proceso): guarda la mezcla publicada
 * en el mezclador y el estado visible (para repintar botones y la pantalla de inicio).
 */
object AudioController {
    val state = mutableStateOf(PlayState.STOPPED)
    val remainingSec = mutableIntStateOf(-1)          // -1 = sin temporizador
    val sleepRamp = mutableStateOf(false)
    val notice = mutableStateOf<String?>(null)        // tarjeta centrada de aviso (ver UI)
    var pendingAddKind: LayerKind? by mutableStateOf(null)  // capa pedida desde otra pantalla (pitch → mezclador)

    @Volatile var lastPresetId: String = ""
    @Volatile var lastPresetLabel: String? = null

    val mixer = SynthMixer()

    fun configure(ctx: Context, layers: List<SoundLayer>, eq: List<Float>, master: Float, save: Boolean = true) {
        mixer.layers = layers
        mixer.eqGains = eq.toFloatArray()
        mixer.masterTarget = master
        mixer.ceiling = SilentiaApp.prefs.safeCeiling
        if (save) Store.saveCurrent(ctx, CurrentMix(layers, eq, master))
    }

    fun play(ctx: Context) {
        mixer.ceiling = SilentiaApp.prefs.safeCeiling
        runCatching { ctx.startForegroundService(Intent(ctx, PlaybackService::class.java).setAction(PlaybackService.ACTION_PLAY)) }
            .onFailure { android.util.Log.e("Silentia", "start service", it) }
    }

    fun pause(ctx: Context) = send(ctx, PlaybackService.ACTION_PAUSE)
    fun stop(ctx: Context) = send(ctx, PlaybackService.ACTION_STOP)

    private fun send(ctx: Context, action: String) {
        runCatching { ctx.startService(Intent(ctx, PlaybackService::class.java).setAction(action)) }
    }

    fun toggle(ctx: Context) {
        when (state.value) {
            PlayState.PLAYING -> pause(ctx)
            else -> play(ctx)
        }
    }
}
