package com.dskmusic.silentia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.Screen
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.FactoryPresets
import com.dskmusic.silentia.audio.PlayState

private fun fmtRemaining(sec: Int): String {
    if (sec < 0) return ""
    val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun HomeCard(icon: ImageVector, title: Int, hint: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier.fillMaxWidth().heightIn(min = 104.dp).clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.Center) {
            Icon(icon, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.primary)
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun HomeScreen(nav: Nav, onSleepMode: () -> Unit) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    val state = AudioController.state.value
    val remaining = AudioController.remainingSec.intValue
    var timerDlg by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // El temporizador se lee al arrancar la reproducción: si suena algo, se reinicia para aplicarlo ya.
    fun applyTimer(min: Int, fadeSec: Int) {
        p.timerMin = min; p.fadeOutSec = fadeSec
        timerDlg = false
        AudioController.notice.value = ctx.getString(R.string.timer_applied)
        when (state) {
            PlayState.PLAYING -> scope.launch { AudioController.stop(ctx); delay(350); AudioController.play(ctx) }
            PlayState.PAUSED -> AudioController.stop(ctx)
            PlayState.STOPPED -> Unit
        }
    }

    Box(Modifier.fillMaxSize().systemBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppLogo(92.dp)
            AppTitle(40.sp, animate = false)
            Text(stringResource(R.string.tagline), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)

            // El aviso médico vive arriba del todo en Ayuda (para despejar el inicio).

            // Estado de la reproducción (también controlable desde aquí).
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Box {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Column(Modifier.padding(end = 48.dp)) {
                            if (state == PlayState.STOPPED) {
                                Text(stringResource(R.string.nothing_playing), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                Text(stringResource(R.string.now_playing), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                val label = AudioController.lastPresetLabel
                                if (!label.isNullOrBlank()) Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp), maxLines = 2)
                                if (remaining >= 0) Text(fmtRemaining(remaining), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button({ AudioController.toggle(ctx) }, Modifier.weight(1f)) {
                                if (state == PlayState.PLAYING) { Icon(Icons.Default.Pause, null); Text(stringResource(R.string.pause), Modifier.padding(start = 8.dp)) }
                                else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.play), Modifier.padding(start = 8.dp)) }
                            }
                            OutlinedButton({ AudioController.stop(ctx) }, enabled = state != PlayState.STOPPED) {
                                Icon(Icons.Default.Stop, null); Text(stringResource(R.string.stop), Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                    IconButton({ timerDlg = true }, Modifier.align(Alignment.TopEnd).padding(2.dp)) {
                        Icon(Icons.Default.Timer, stringResource(R.string.timer_title), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // Terapias rápidas de un toque.
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val factory = FactoryPresets.all(p.tinnitusFreq)
                OutlinedButton({
                    factory.firstOrNull { it.key == "mask_day" }?.let { applyPreset(ctx, it) }
                    AudioController.play(ctx)
                }, Modifier.weight(1f)) { Text(stringResource(R.string.therapy_mask_short), maxLines = 1) }
                OutlinedButton({
                    factory.firstOrNull { it.key == "sleep" }?.let { applyPreset(ctx, it) }
                    p.timerMin = -2
                    AudioController.play(ctx)
                }, Modifier.weight(1f)) { Text(stringResource(R.string.therapy_sleep_short), maxLines = 1) }
                OutlinedButton({
                    factory.firstOrNull { it.key == "rain" }?.let { applyPreset(ctx, it) }
                    AudioController.play(ctx)
                }, Modifier.weight(1f)) { Text(stringResource(R.string.therapy_relax_short), maxLines = 1) }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeCard(Icons.Default.Layers, R.string.home_mixer, R.string.home_mixer_hint, Modifier.weight(1f)) { nav.push(Screen.Mixer) }
                HomeCard(Icons.Default.GraphicEq, R.string.home_pitch, R.string.home_pitch_hint, Modifier.weight(1f)) { nav.push(Screen.Pitch) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeCard(Icons.Default.Psychology, R.string.home_breathe, R.string.home_breathe_hint, Modifier.weight(1f)) { nav.push(Screen.Breathe) }
                HomeCard(Icons.Default.ViewList, R.string.home_diary, R.string.home_diary_hint, Modifier.weight(1f)) { nav.push(Screen.Diary) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HomeCard(Icons.Default.Download, R.string.home_export, R.string.home_export_hint, Modifier.weight(1f)) { nav.push(Screen.Export) }
                HomeCard(Icons.Default.Bedtime, R.string.home_sleep, R.string.sleep_hint, Modifier.weight(1f)) { onSleepMode() }
            }

            // Estadísticas locales.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (p.sessions > 0) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(if (p.sessions == 1) stringResource(R.string.stats_one_session) else stringResource(R.string.stats_sessions, p.sessions.toString()), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                }
                if (p.playedMinutes >= 1f) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(stringResource(R.string.stats_minutes, p.playedMinutes.toInt().toString()), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium)
                }
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text(
                        if (p.tinnitusFreq > 0) stringResource(R.string.stats_tone, fmtFreq(p.tinnitusFreq)) else stringResource(R.string.no_tone_set),
                        Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
            Text(stringResource(R.string.privacy_short), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            AttributionFooter()
        }
        // Botones flotantes encima del contenido con scroll (después, para que reciban los toques).
        Row(Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 4.dp)) {
            IconButton({ nav.push(Screen.Help) }, Modifier.padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))) { Icon(Icons.AutoMirrored.Filled.HelpOutline, stringResource(R.string.help)) }
            IconButton({ nav.push(Screen.Settings) }, Modifier.padding(2.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f))) { Icon(Icons.Default.Settings, stringResource(R.string.settings)) }
        }
    }

    if (timerDlg) {
        var selectedMin by remember(p.timerMin) { mutableIntStateOf(p.timerMin) }
        var fadeVal by remember(p.fadeOutSec) { mutableFloatStateOf(p.fadeOutSec.toFloat()) }
        AlertDialog(
            onDismissRequest = { timerDlg = false },
            title = { Text(stringResource(R.string.timer_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(selectedMin == 0, { selectedMin = 0 }) { Text(stringResource(R.string.timer_none), maxLines = 1) }
                        listOf(5, 10, 15, 30, 45, 60).forEach { m ->
                            Chip(selectedMin == m, { selectedMin = m }) { Text(stringResource(R.string.minutes_short, m), maxLines = 1) }
                        }
                        Chip(selectedMin == -2, { selectedMin = -2 }) { Text(stringResource(R.string.timer_sleep_until), maxLines = 1) }
                    }
                    LabeledSlider(stringResource(R.string.timer_fadeout), fadeVal, 0f..120f, "${fadeVal.toInt()} s") { fadeVal = it }
                }
            },
            confirmButton = { Button({ applyTimer(selectedMin, fadeVal.toInt()) }) { Text(stringResource(R.string.ok)) } },
            dismissButton = { TextButton({ timerDlg = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Frecuencia legible: entera si basta, si no con un decimal. */
fun fmtFreq(f: Float): String =
    if (f >= 100f) String.format("%.0f", f) else String.format(java.util.Locale.US, "%.1f", f)
