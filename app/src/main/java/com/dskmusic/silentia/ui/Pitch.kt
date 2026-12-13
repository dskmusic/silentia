package com.dskmusic.silentia.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.Screen
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.LayerKind
import com.dskmusic.silentia.audio.TonePlayer
import kotlinx.coroutines.delay
import kotlin.math.ln

private const val KIDS_GAIN = 0.16f        // en modo niños la preescucha nunca pasa de aquí
private const val KIDS_SWEEP_MAX = 12000f

@Composable
fun PitchScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    var kids by remember { mutableStateOf(p.pitchKids) }
    var freq by remember { mutableFloatStateOf(if (p.tinnitusFreq > 0) p.tinnitusFreq else 4000f) }
    var previewVol by remember { mutableFloatStateOf(0.25f) }
    var playing by remember { mutableStateOf(false) }
    var sweeping by remember { mutableStateOf(false) }
    var adultConfirm by remember { mutableStateOf(false) }

    fun stopAll() {
        sweeping = false; playing = false
        TonePlayer.stop()
    }

    DisposableEffect(Unit) { onDispose { TonePlayer.stop() } }

    // Barrido del modo niños: el tono sube despacio hasta que el niño toca "¡ese es!".
    LaunchedEffect(sweeping) {
        if (sweeping) {
            TonePlayer.startTone(freq, KIDS_GAIN)
            while (sweeping) {
                delay(40)
                freq = (freq * 1.0035f).coerceAtMost(KIDS_SWEEP_MAX)
                TonePlayer.setFreq(freq)
                if (freq >= KIDS_SWEEP_MAX) { sweeping = false; TonePlayer.stop() }
            }
        }
    }

    // En manual, la preescucha sigue los cambios de frecuencia/volumen sin reiniciarse.
    LaunchedEffect(freq, previewVol, playing, kids) {
        if (playing && !sweeping) {
            TonePlayer.setFreq(freq)
            TonePlayer.setGain(if (kids) KIDS_GAIN else previewVol)
        }
    }

    fun togglePlay() {
        if (playing || sweeping) stopAll()
        else {
            sweeping = false
            TonePlayer.startTone(freq, if (kids) KIDS_GAIN else previewVol)
            playing = true
        }
    }

    fun saveProfile() {
        p.tinnitusFreq = freq
        Toast.makeText(ctx, ctx.getString(if (kids) R.string.kids_saved_ok else R.string.pitch_saved_ok), Toast.LENGTH_SHORT).show()
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.pitch_title)) }, navigationIcon = { BackButton { nav.pop() } }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(!kids, {
                    if (kids) { kids = false; p.pitchKids = false; stopAll() }
                }) {
                    Icon(Icons.Default.Person, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.pitch_mode_adult), Modifier.padding(start = 6.dp), maxLines = 1)
                }
                Chip(kids, {
                    if (!kids) { kids = true; p.pitchKids = true; stopAll() }
                }) {
                    Icon(Icons.Default.Face, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.pitch_mode_kids), Modifier.padding(start = 6.dp), maxLines = 1)
                }
            }

            if (kids) {
                KidsPitch(
                    freq = freq,
                    sweeping = sweeping,
                    playing = playing,
                    onSweepStart = {
                        freq = 300f
                        playing = false
                        sweeping = true
                    },
                    onSweepStop = { stopAll() },
                    onTogglePlay = { togglePlay() },
                    onAdjust = { factor -> freq = (freq * factor).coerceIn(100f, 16000f) },
                    onSave = { adultConfirm = true },
                )
            } else {
                AdultPitch(
                    freq = freq,
                    onFreq = { freq = it.coerceIn(100f, 16000f) },
                    previewVol = previewVol,
                    onPreviewVol = { previewVol = it },
                    playing = playing || sweeping,
                    savedHere = kotlin.math.abs(p.tinnitusFreq - freq) < 0.5f,
                    onTogglePlay = { togglePlay() },
                    onSave = { saveProfile() },
                    onUseNotch = {
                        saveProfile()
                        AudioController.pendingAddKind = LayerKind.NOTCH
                        nav.replace(Screen.Mixer)
                    },
                )
            }
            Box(Modifier.padding(bottom = 24.dp))
        }
    }

    if (adultConfirm) {
        AlertDialog(
            onDismissRequest = { adultConfirm = false },
            title = { Text(stringResource(R.string.kids_adult_t)) },
            text = { Text(stringResource(R.string.kids_adult_b) + "\n" + fmtFreq(freq) + " Hz") },
            confirmButton = {
                Button({ saveProfile(); adultConfirm = false }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton({ adultConfirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun AdultPitch(
    freq: Float,
    onFreq: (Float) -> Unit,
    previewVol: Float,
    onPreviewVol: (Float) -> Unit,
    playing: Boolean,
    savedHere: Boolean,
    onTogglePlay: () -> Unit,
    onSave: () -> Unit,
    onUseNotch: () -> Unit,
) {
    Text(stringResource(R.string.pitch_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.pitch_freq), style = MaterialTheme.typography.labelLarge)
                Box(Modifier.weight(1f))
                Text("${fmtFreq(freq)} Hz", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                if (savedHere) Icon(Icons.Default.Check, stringResource(R.string.pitch_saved_ok), Modifier.padding(start = 8.dp), tint = MaterialTheme.colorScheme.primary)
            }
            LogFreqSlider(stringResource(R.string.pitch_freq), freq, 100f, 16000f, "${fmtFreq(freq)} Hz") { onFreq(it) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(-100f, -10f, -1f, 1f, 10f, 100f).forEach { d ->
                    OutlinedButton({ onFreq(freq + d) }) { Text(if (d > 0) "+${d.toInt()}" else "${d.toInt()}", maxLines = 1) }
                }
                OutlinedButton({ onFreq(freq * 2f) }) { Text("×2", maxLines = 1) }
                OutlinedButton({ onFreq(freq / 2f) }) { Text("÷2", maxLines = 1) }
            }
            LabeledSlider(stringResource(R.string.pitch_preview_volume), previewVol, 0f..0.5f, "${(previewVol * 100).toInt()}%") { onPreviewVol(it) }
            Button(onTogglePlay, Modifier.fillMaxWidth()) {
                if (playing) { Icon(Icons.Default.Stop, null); Text(stringResource(R.string.stop), Modifier.padding(start = 8.dp)) }
                else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.play), Modifier.padding(start = 8.dp)) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1000f, 2000f, 3000f, 4000f, 5000f, 6000f, 8000f, 10000f, 12000f).forEach { f ->
                    Chip(kotlin.math.abs(freq - f) < 1f, { onFreq(f) }) { Text(fmtFreq(f), maxLines = 1) }
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onSave, Modifier.fillMaxWidth()) { Icon(Icons.Default.Check, null); Text(stringResource(R.string.pitch_save), Modifier.padding(start = 8.dp)) }
        OutlinedButton(onUseNotch, Modifier.fillMaxWidth()) {
            Icon(Icons.Default.GraphicEq, null); Text(stringResource(R.string.pitch_use_notch), Modifier.padding(start = 8.dp))
        }
    }
    Text(stringResource(R.string.pitch_safety), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(stringResource(R.string.pitch_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun KidsPitch(
    freq: Float,
    sweeping: Boolean,
    playing: Boolean,
    onSweepStart: () -> Unit,
    onSweepStop: () -> Unit,
    onTogglePlay: () -> Unit,
    onAdjust: (Float) -> Unit,
    onSave: () -> Unit,
) {
    Text(stringResource(R.string.kids_title), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.kids_intro), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    // La nave sube con la frecuencia en una pantalla grande y fácil de tocar.
    val ratio = (ln((freq.coerceIn(300f, KIDS_SWEEP_MAX) / 300f).toDouble()) / ln((KIDS_SWEEP_MAX / 300f).toDouble())).toFloat().coerceIn(0f, 1f)
    Box(
        Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(150.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)))
        // Estrellas fijas del cielo del cohete.
        Box(Modifier.size(7.dp).align(Alignment.TopStart).offset(x = 42.dp, y = 30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.85f)))
        Box(Modifier.size(5.dp).align(Alignment.TopStart).offset(x = 96.dp, y = 64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.6f)))
        Box(Modifier.size(6.dp).align(Alignment.TopEnd).offset(x = (-52.dp), y = 44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.75f)))
        Box(Modifier.size(5.dp).align(Alignment.BottomStart).offset(x = 64.dp, y = (-36.dp)).clip(CircleShape).background(Color.White.copy(alpha = 0.55f)))
        Box(Modifier.size(7.dp).align(Alignment.BottomEnd).offset(x = (-88.dp), y = (-58.dp)).clip(CircleShape).background(Color.White.copy(alpha = 0.7f)))
        Icon(
            Icons.Default.RocketLaunch, null,
            Modifier.size(110.dp).offset(y = (-ratio * 64f).dp),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
    Text("${fmtFreq(freq)} Hz", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    // Escala grave→agudo: la marca sube con la frecuencia, para ver de un vistazo dónde va el pitido.
    BoxWithConstraints(Modifier.fillMaxWidth().height(34.dp)) {
        Box(Modifier.fillMaxWidth().height(10.dp).align(Alignment.Center).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
        val markerX = (maxWidth * ratio - 13.dp).coerceAtLeast(0.dp)
        Box(Modifier.size(26.dp).align(Alignment.CenterStart).offset(x = markerX).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        Box(Modifier.size(10.dp).align(Alignment.CenterStart).offset(x = markerX + 8.dp).clip(CircleShape).background(Color.White))
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.kids_lower), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(stringResource(R.string.kids_higher), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (sweeping) {
        Button(onSweepStop, Modifier.fillMaxWidth().height(76.dp)) {
            Text(stringResource(R.string.kids_stop), fontSize = 20.sp, maxLines = 1)
        }
    } else {
        Button(onSweepStart, Modifier.fillMaxWidth().height(76.dp)) {
            Icon(Icons.Default.PlayArrow, null, Modifier.size(32.dp))
            Text(stringResource(R.string.kids_sweep), Modifier.padding(start = 10.dp), fontSize = 20.sp, maxLines = 1)
        }
    }
    Text(stringResource(R.string.kids_fine_hint), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton({ onAdjust(1f / 1.02f) }, Modifier.weight(1f).height(72.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
            Icon(Icons.Default.ChevronLeft, null, Modifier.size(28.dp))
            Text(stringResource(R.string.kids_lower), Modifier.padding(start = 4.dp), fontSize = 17.sp, maxLines = 1)
        }
        OutlinedButton({ onAdjust(1.02f) }, Modifier.weight(1f).height(72.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.kids_higher), Modifier.padding(end = 4.dp), fontSize = 17.sp, maxLines = 1)
            Icon(Icons.Default.ChevronRight, null, Modifier.size(28.dp))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onTogglePlay, Modifier.weight(1f).height(56.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
            if (playing) { Icon(Icons.Default.Stop, null); Text(stringResource(R.string.stop), Modifier.padding(start = 8.dp), maxLines = 1) }
            else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.play), Modifier.padding(start = 8.dp), maxLines = 1) }
        }
        Button(onSave, Modifier.weight(1f).height(56.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)) {
            Icon(Icons.Default.Check, null); Text(stringResource(R.string.kids_save), Modifier.padding(start = 8.dp), maxLines = 1)
        }
    }
    Text(stringResource(R.string.kids_volume_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    Text(stringResource(R.string.kids_adult_stay), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}
