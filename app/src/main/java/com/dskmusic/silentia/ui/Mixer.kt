package com.dskmusic.silentia.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.Screen
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.FactoryPresets
import com.dskmusic.silentia.audio.LayerDefaults
import com.dskmusic.silentia.audio.LayerKind
import com.dskmusic.silentia.audio.PlayState
import com.dskmusic.silentia.audio.Preset
import com.dskmusic.silentia.audio.SoundLayer
import com.dskmusic.silentia.data.Store
import kotlin.math.ln

/** Resource del nombre de un preset de fábrica (null = preset del usuario). */
fun presetNameRes(key: String): Int? = when (key) {
    "sleep" -> R.string.preset_sleep
    "focus" -> R.string.preset_focus
    "relax" -> R.string.preset_relax
    "mask_day" -> R.string.preset_mask_day
    "mask_night" -> R.string.preset_mask_night
    "rain" -> R.string.preset_rain
    "waves" -> R.string.preset_waves
    "deep_sleep" -> R.string.preset_deep_sleep
    "night_rain" -> R.string.preset_night_rain
    "sea_wind" -> R.string.preset_sea_wind
    "forest" -> R.string.preset_forest
    "fireplace" -> R.string.preset_fireplace
    "far_storm" -> R.string.preset_far_storm
    "zen_garden" -> R.string.preset_zen_garden
    "binaural_alpha" -> R.string.preset_binaural_alpha
    "mask_office" -> R.string.preset_mask_office
    else -> null
}

@Composable
fun presetName(pr: Preset): String =
    pr.name ?: presetNameRes(pr.key)?.let { stringResource(it) } ?: stringResource(R.string.app_name)

/** Aplica un preset al mezclador compartido (sin tocar el estado local de la pantalla). */
fun applyPreset(ctx: Context, pr: Preset) {
    val eq = List(5) { i -> pr.eq.getOrElse(i) { 0f } }
    AudioController.configure(ctx, pr.layers, eq, pr.master)
    AudioController.lastPresetId = pr.id
    AudioController.lastPresetLabel = pr.name ?: presetNameRes(pr.key)?.let { ctx.getString(it) }
}

fun kindNameRes(kind: LayerKind): Int = when (kind) {
    LayerKind.NOISE -> R.string.kind_noise
    LayerKind.NOTCH -> R.string.kind_notch
    LayerKind.TONE -> R.string.kind_tone
    LayerKind.BINAURAL -> R.string.kind_binaural
    LayerKind.ISOCHRONIC -> R.string.kind_isochronic
    LayerKind.AMNOISE -> R.string.kind_amnoise
    LayerKind.NATURE -> R.string.kind_nature
    LayerKind.DRONE -> R.string.kind_drone
    LayerKind.ZEN -> R.string.kind_zen
    LayerKind.RESET -> R.string.kind_reset
}

fun kindIcon(kind: LayerKind): ImageVector = when (kind) {
    LayerKind.NOISE -> Icons.Default.GraphicEq
    LayerKind.NOTCH -> Icons.Default.Tune
    LayerKind.TONE -> Icons.Default.PlayArrow
    LayerKind.BINAURAL -> Icons.Default.SwapHoriz
    LayerKind.ISOCHRONIC -> Icons.Default.Loop
    LayerKind.AMNOISE -> Icons.Default.GraphicEq
    LayerKind.NATURE -> Icons.Default.Landscape
    LayerKind.DRONE -> Icons.Default.LibraryMusic
    LayerKind.ZEN -> Icons.Default.AutoAwesome
    LayerKind.RESET -> Icons.Default.Refresh
}

private val noiseColorRes = listOf(R.string.noise_white, R.string.noise_pink, R.string.noise_brown, R.string.noise_blue, R.string.noise_grey, R.string.noise_green)
private val natureRes = listOf(R.string.nature_rain, R.string.nature_storm, R.string.nature_waves, R.string.nature_wind, R.string.nature_stream, R.string.nature_fire, R.string.nature_crickets)
private val beatRes = listOf(R.string.beat_delta, R.string.beat_theta, R.string.beat_alpha, R.string.beat_beta)
private val beatValues = listOf(2f, 6f, 10f, 18f)

private fun freqToLog(f: Float, min: Float, max: Float): Float {
    val x = ln((f.coerceIn(min, max) / min).toDouble()) / ln((max / min).toDouble())
    return (x * 1000).toFloat().coerceIn(0f, 1000f)
}

private fun logToFreq(v: Float, min: Float, max: Float): Float {
    val x = (v / 1000f).coerceIn(0f, 1f)
    return min * ((max / min).toDouble().pow(x)).toFloat()
}

private fun Double.pow(x: Float): Double = Math.pow(this, x.toDouble())

@Composable
fun LogFreqSlider(label: String, value: Float, min: Float, max: Float, valueText: String, onChange: (Float) -> Unit) {
    LabeledSlider(label, freqToLog(value, min, max), 0f..1000f, valueText) { onChange(logToFreq(it, min, max)) }
}

@Composable
fun MixerScreen(nav: Nav, onSleepMode: () -> Unit) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    val layers = remember { mutableStateListOf<SoundLayer>().apply { addAll(AudioController.mixer.layers) } }
    val eq = remember { mutableStateListOf<Float>().apply { addAll(List(5) { i -> AudioController.mixer.eqGains.getOrElse(i) { 0f } }) } }
    var master by remember { mutableFloatStateOf(AudioController.mixer.masterTarget) }
    var userPresets by remember { mutableStateOf<List<Preset>>(Store.loadUserPresets(ctx)) }
    var saveDlg by remember { mutableStateOf(false) }
    var addDlg by remember { mutableStateOf(false) }
    var renamePreset by remember { mutableStateOf<Preset?>(null) }
    var deletePreset by remember { mutableStateOf<Preset?>(null) }
    var unfavPreset by remember { mutableStateOf<Preset?>(null) }
    var removeLayer by remember { mutableStateOf<SoundLayer?>(null) }
    val factory = remember(p.tinnitusFreq) { FactoryPresets.all(p.tinnitusFreq) }
    val state = AudioController.state.value

    fun syncFrom(pr: Preset) {
        layers.clear(); layers.addAll(pr.layers)
        eq.clear(); eq.addAll(List(5) { i -> pr.eq.getOrElse(i) { 0f } })
        master = pr.master
    }

    // Cada cambio de la mezcla se publica en el motor y se guarda como mezcla actual.
    LaunchedEffect(layers.toList(), eq.toList(), master) {
        AudioController.configure(ctx, layers.toList(), eq.toList(), master)
        p.masterVolume = master
    }
    // Capa pedida desde el buscador de tono ("usar en muesca").
    LaunchedEffect(Unit) {
        AudioController.pendingAddKind?.let { kind ->
            if (layers.size < 8) layers.add(LayerDefaults.create(kind, p.tinnitusFreq, p.notchWidth))
            AudioController.pendingAddKind = null
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.mixer_title)) }, navigationIcon = { BackButton { nav.pop() } }) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
                // Play protagonista con su texto; parar/exportar/dormir como iconos con descripción (no lo aplastan).
                Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button({ AudioController.toggle(ctx) }, Modifier.weight(1f)) {
                        if (state == PlayState.PLAYING) { Icon(Icons.Default.Pause, null); Text(stringResource(R.string.pause), Modifier.padding(start = 8.dp), maxLines = 1) }
                        else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.play), Modifier.padding(start = 8.dp), maxLines = 1) }
                    }
                    OutlinedButton({ AudioController.stop(ctx) }, enabled = state != PlayState.STOPPED, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                        Icon(Icons.Default.Stop, stringResource(R.string.stop))
                    }
                    OutlinedButton({ nav.push(Screen.Export) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                        Icon(Icons.Default.Download, stringResource(R.string.export_short))
                    }
                    IconButton(onSleepMode) { Icon(Icons.Default.Bedtime, stringResource(R.string.home_sleep)) }
                }
            }
        },
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).hintedScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Section(R.string.presets)
            // Fila deslizable de una sola línea: con 16 presets no ocupan media pantalla.
            Row(Modifier.horizontalScrollCompat(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                factory.forEach { pr ->
                    Chip(AudioController.lastPresetId == pr.id, {
                        applyPreset(ctx, pr); syncFrom(pr)
                    }) { Text(presetName(pr), maxLines = 1) }
                }
            }
            val favs = (factory + userPresets).filter { it.id in p.favorites }
            if (favs.isNotEmpty()) {
                Section(R.string.fav_title)
                Row(Modifier.horizontalScrollCompat(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    favs.forEach { pr ->
                        Chip(AudioController.lastPresetId == pr.id && pr.key != "user", {
                            applyPreset(ctx, pr); syncFrom(pr)
                        }) {
                            Icon(if (pr.id in p.favorites) Icons.Default.Star else Icons.Default.StarBorder, null, Modifier.size(16.dp))
                            Text(presetName(pr), Modifier.padding(start = 4.dp), maxLines = 1)
                        }
                    }
                }
            }
            Section(R.string.my_presets)
            if (userPresets.isEmpty()) {
                Text(stringResource(R.string.no_user_presets), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            userPresets.forEach { pr ->
                val fav = pr.id in p.favorites
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(presetName(pr), Modifier.weight(1f).padding(end = 8.dp), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        IconButton({
                            if (fav) unfavPreset = pr else p.setFavorite(pr.id, true)
                        }) { Icon(if (fav) Icons.Default.Star else Icons.Default.StarBorder, stringResource(R.string.fav_title), tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                        IconButton({ renamePreset = pr }) { Icon(Icons.Default.Edit, stringResource(R.string.rename)) }
                        IconButton({ deletePreset = pr }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                        TextButton({
                            applyPreset(ctx, pr); syncFrom(pr); AudioController.play(ctx)
                        }) { Text(stringResource(R.string.play), maxLines = 1) }
                    }
                }
            }
            OutlinedButton({ saveDlg = true }, Modifier.fillMaxWidth(), enabled = layers.isNotEmpty()) {
                Icon(Icons.Default.Add, null); Text(stringResource(R.string.save_preset), Modifier.padding(start = 8.dp))
            }

            if (layers.any { it.kind == LayerKind.BINAURAL && it.enabled }) {
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Default.VolumeUp, null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.binaural_headphones), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.weight(1f)) { Section(R.string.layers) }
                Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                    Text("${layers.size}/8", Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
                OutlinedButton({ addDlg = true }, enabled = layers.size < 8) {
                    Icon(Icons.Default.Add, null); Text(stringResource(R.string.add_layer), Modifier.padding(start = 6.dp), maxLines = 1)
                }
            }
            if (layers.isEmpty()) {
                Text(stringResource(R.string.no_layers), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            layers.forEachIndexed { idx, layer ->
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(kindIcon(layer.kind), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(kindNameRes(layer.kind)), Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
                            Switch(layer.enabled, { v -> layers[idx] = layer.copy(enabled = v) })
                            IconButton({ removeLayer = layer }) { Icon(Icons.Default.Remove, stringResource(R.string.delete)) }
                        }
                        when (layer.kind) {
                            LayerKind.NOISE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                noiseColorRes.forEachIndexed { ci, res ->
                                    Chip(layer.color == ci, { layers[idx] = layer.copy(color = ci) }) { Text(stringResource(res), maxLines = 1) }
                                }
                            }
                            LayerKind.AMNOISE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(R.string.noise_pink, R.string.noise_white, R.string.noise_brown).forEachIndexed { ci, res ->
                                    Chip(layer.color == ci, { layers[idx] = layer.copy(color = ci) }) { Text(stringResource(res), maxLines = 1) }
                                }
                            }
                            LayerKind.NOTCH -> {
                                LogFreqSlider(stringResource(R.string.layer_freq), layer.freq, 200f, 16000f, "${fmtFreq(layer.freq)} Hz") { v -> layers[idx] = layer.copy(freq = v) }
                                LabeledSlider(stringResource(R.string.layer_width), layer.width, 40f..1200f, "${layer.width.toInt()} Hz", onDone = { p.notchWidth = layer.width }) { v -> layers[idx] = layer.copy(width = v) }
                            }
                            LayerKind.TONE -> LogFreqSlider(stringResource(R.string.layer_freq), layer.freq, 100f, 16000f, "${fmtFreq(layer.freq)} Hz") { v -> layers[idx] = layer.copy(freq = v) }
                            LayerKind.BINAURAL -> {
                                LogFreqSlider(stringResource(R.string.layer_carrier), layer.freq, 80f, 1000f, "${fmtFreq(layer.freq)} Hz") { v -> layers[idx] = layer.copy(freq = v) }
                                Text(stringResource(R.string.layer_beat), style = MaterialTheme.typography.labelLarge)
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    beatRes.forEachIndexed { bi, res ->
                                        Chip(kotlin.math.abs(layer.freq2 - beatValues[bi]) < 0.1f, { layers[idx] = layer.copy(freq2 = beatValues[bi]) }) { Text(stringResource(res), maxLines = 1) }
                                    }
                                }
                            }
                            LayerKind.ISOCHRONIC -> {
                                LogFreqSlider(stringResource(R.string.layer_carrier), layer.freq, 80f, 1000f, "${fmtFreq(layer.freq)} Hz") { v -> layers[idx] = layer.copy(freq = v) }
                                LabeledSlider(stringResource(R.string.layer_rate), layer.freq2, 1f..30f, "${layer.freq2.toInt()} Hz") { v -> layers[idx] = layer.copy(freq2 = v) }
                            }
                            LayerKind.NATURE -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                natureRes.forEachIndexed { ni, res ->
                                    Chip(layer.nature == ni, { layers[idx] = layer.copy(nature = ni) }) { Text(stringResource(res), maxLines = 1) }
                                }
                            }
                            LayerKind.DRONE -> LogFreqSlider(stringResource(R.string.layer_root), layer.freq, 55f, 440f, "${fmtFreq(layer.freq)} Hz") { v -> layers[idx] = layer.copy(freq = v) }
                            LayerKind.ZEN -> LogFreqSlider(stringResource(R.string.layer_root), layer.freq, 110f, 880f, "${fmtFreq(layer.freq)} Hz") { v -> layers[idx] = layer.copy(freq = v) }
                            LayerKind.RESET -> LogFreqSlider(stringResource(R.string.layer_freq), layer.freq, 300f, 16000f, "${fmtFreq(layer.freq)} Hz") { v -> layers[idx] = layer.copy(freq = v) }
                        }
                        LabeledSlider(stringResource(R.string.layer_volume), layer.volume, 0f..1f, "${(layer.volume * 100).toInt()}%") { v -> layers[idx] = layer.copy(volume = v) }
                        val panText = when {
                            layer.pan < -0.05f -> "L ${(-layer.pan * 100).toInt()}"
                            layer.pan > 0.05f -> "R ${(layer.pan * 100).toInt()}"
                            else -> "C"
                        }
                        LabeledSlider(stringResource(R.string.layer_pan), layer.pan, -1f..1f, panText) { v -> layers[idx] = layer.copy(pan = v) }
                        LogFreqSlider(stringResource(R.string.layer_lowpass), layer.lowHz, 80f, 18000f, if (layer.lowHz >= 17900f) stringResource(R.string.filter_off) else "${fmtFreq(layer.lowHz)} Hz") { v -> layers[idx] = layer.copy(lowHz = v) }
                        LogFreqSlider(stringResource(R.string.layer_highpass), layer.highHz, 20f, 8000f, if (layer.highHz <= 21f) stringResource(R.string.filter_off) else "${fmtFreq(layer.highHz)} Hz") { v -> layers[idx] = layer.copy(highHz = v) }
                    }
                }
            }
            if (layers.size >= 8) Text(stringResource(R.string.max_layers), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Section(R.string.eq_title)
            Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    val bands = listOf("60 Hz", "250 Hz", "1 kHz", "4 kHz", "10 kHz")
                    bands.forEachIndexed { bi, name ->
                        LabeledSlider(name, eq[bi], -12f..12f, "%+.0f dB".format(eq[bi])) { v -> eq[bi] = v }
                    }
                    TextButton({ for (i in eq.indices) eq[i] = 0f }) { Text(stringResource(R.string.eq_reset)) }
                }
            }
            LabeledSlider(stringResource(R.string.master_volume), master, 0f..1f, "${(master * 100).toInt()}%") { v -> master = v }

            Section(R.string.timer_title)
            Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Chip(p.timerMin == 0, { p.timerMin = 0 }) { Text(stringResource(R.string.timer_none), maxLines = 1) }
                        listOf(5, 10, 15, 30, 45, 60).forEach { m ->
                            Chip(p.timerMin == m, { p.timerMin = m }) { Text(stringResource(R.string.minutes_short, m), maxLines = 1) }
                        }
                        Chip(p.timerMin == -2, { p.timerMin = -2 }) { Text(stringResource(R.string.timer_sleep_until), maxLines = 1) }
                    }
                    LabeledSlider(stringResource(R.string.timer_fadeout), p.fadeOutSec.toFloat(), 0f..120f, "${p.fadeOutSec} s") { v -> p.fadeOutSec = v.toInt() }
                }
            }
            Column(Modifier.padding(bottom = 24.dp)) {}
        }
    }

    if (saveDlg) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saveDlg = false },
            title = { Text(stringResource(R.string.save_preset)) },
            text = {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.preset_name)) })
            },
            confirmButton = {
                Button({
                    val pr = Preset(Store.newId(), "user", name.trim(), layers.toList(), eq.toList(), master)
                    userPresets = userPresets + pr
                    Store.saveUserPresets(ctx, userPresets)
                    AudioController.lastPresetId = pr.id
                    AudioController.lastPresetLabel = pr.name
                    saveDlg = false
                    Toast.makeText(ctx, ctx.getString(R.string.preset_saved_ok), Toast.LENGTH_SHORT).show()
                }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton({ saveDlg = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (addDlg) {
        AlertDialog(
            onDismissRequest = { addDlg = false },
            title = { Text(stringResource(R.string.add_layer)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LayerKind.entries.forEach { kind ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(kindIcon(kind), null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                stringResource(kindNameRes(kind)),
                                Modifier.padding(start = 12.dp),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                            IconButton({
                                layers.add(LayerDefaults.create(kind, p.tinnitusFreq, p.notchWidth))
                                addDlg = false
                            }) { Icon(Icons.Default.Add, stringResource(R.string.add)) }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton({ addDlg = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    renamePreset?.let { pr ->
        var name by remember(pr.id) { mutableStateOf(pr.name ?: "") }
        AlertDialog(
            onDismissRequest = { renamePreset = null },
            title = { Text(stringResource(R.string.rename)) },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.preset_name)) }) },
            confirmButton = {
                Button({
                    val clean = name.trim()
                    if (clean.isNotBlank()) {
                        userPresets = userPresets.map { if (it.id == pr.id) it.copy(name = clean) else it }
                        Store.saveUserPresets(ctx, userPresets)
                    }
                    renamePreset = null
                }, enabled = name.isNotBlank()) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ renamePreset = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    deletePreset?.let { pr ->
        AlertDialog(
            onDismissRequest = { deletePreset = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.delete_preset_body) + "\n" + presetName(pr)) },
            confirmButton = {
                Button({
                    userPresets = userPresets.filter { it.id != pr.id }
                    Store.saveUserPresets(ctx, userPresets)
                    p.setFavorite(pr.id, false)
                    if (AudioController.lastPresetId == pr.id) { AudioController.lastPresetId = ""; AudioController.lastPresetLabel = null }
                    deletePreset = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deletePreset = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    unfavPreset?.let { pr ->
        AlertDialog(
            onDismissRequest = { unfavPreset = null },
            title = { Text(stringResource(R.string.fav_title)) },
            text = { Text(stringResource(R.string.unfav_confirm_body) + "\n" + presetName(pr)) },
            confirmButton = {
                Button({ p.setFavorite(pr.id, false); unfavPreset = null }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ unfavPreset = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    removeLayer?.let { target ->
        AlertDialog(
            onDismissRequest = { removeLayer = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.remove_layer_confirm_body)) },
            confirmButton = {
                Button({
                    layers.removeAll { it.id == target.id }
                    removeLayer = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ removeLayer = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}
