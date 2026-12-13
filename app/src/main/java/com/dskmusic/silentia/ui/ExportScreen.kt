package com.dskmusic.silentia.ui

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.ExportCancelled
import com.dskmusic.silentia.audio.Exporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ExportScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("Silentia-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())) }
    var formatIdx by remember { mutableIntStateOf(p.exportFormat.coerceIn(0, 1)) }
    var bitrateIdx by remember { mutableIntStateOf(p.exportQuality.coerceIn(0, 2)) }
    var minutes by remember { mutableIntStateOf(p.expMinutes) }
    var fadeIn by remember { mutableStateOf(p.expFadeIn) }
    var fadeOut by remember { mutableStateOf(p.expFadeOut) }
    var loop by remember { mutableStateOf(p.expLoop) }
    var progress by remember { mutableFloatStateOf(-1f) }
    var resultFile by remember { mutableStateOf<File?>(null) }
    val cancelFlag = remember { AtomicBoolean(false) }
    val bitrates = listOf(128, 192, 256)
    val format = if (formatIdx == 0) Exporter.FORMAT_WAV else Exporter.FORMAT_M4A
    val wavTooLong = format == Exporter.FORMAT_WAV && minutes > 60
    val estimate = Exporter.estimateBytes(format, minutes, bitrates[bitrateIdx])
    val layersCount = AudioController.mixer.layers.size
    val rendering = progress >= 0f

    fun startRender() {
        p.exportFormat = formatIdx; p.exportQuality = bitrateIdx; p.expMinutes = minutes
        p.expFadeIn = fadeIn; p.expFadeOut = fadeOut; p.expLoop = loop
        val dir = File(ctx.getExternalFilesDir(null), "exports").apply { mkdirs() }
        if (Exporter.freeBytes(dir) < estimate * 5 / 4 + 10L * 1024 * 1024) {
            Toast.makeText(ctx, ctx.getString(R.string.err_space), Toast.LENGTH_LONG).show()
            return
        }
        cancelFlag.set(false)
        resultFile = null
        progress = 0f
        val layers = AudioController.mixer.layers
        val eq = AudioController.mixer.eqGains.toList()
        val master = AudioController.mixer.masterTarget
        val ceiling = p.safeCeiling
        val fadeInSec = if (fadeIn) 2f else 0f
        val fadeOutSec = if (fadeOut) p.fadeOutSec.toFloat() else 0f
        // El render va en segundo plano, pero los Toast y el estado de la UI deben volver al hilo principal:
        // mostrar un Toast desde Dispatchers.Default tumba la app al terminar ("Can't toast...Looper").
        scope.launch {
            try {
                val res = withContext(Dispatchers.Default) {
                    val r = Exporter.render(
                        ctx, layers, eq, master, ceiling, minutes, format, bitrates[bitrateIdx],
                        fadeInSec, fadeOutSec, loop, name,
                        progress = { pf -> progress = pf },
                        cancelled = { cancelFlag.get() },
                    )
                    runCatching { Exporter.saveToMusic(ctx, r.file) }
                    r
                }
                resultFile = res.file
                progress = -1f
                AudioController.notice.value = ctx.getString(R.string.render_done)
                Toast.makeText(ctx, ctx.getString(R.string.saved_ok, res.file.name + " (" + Exporter.humanSize(res.file.length()) + ")"), Toast.LENGTH_LONG).show()
            } catch (e: ExportCancelled) {
                progress = -1f
                Toast.makeText(ctx, ctx.getString(R.string.render_cancelled), Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                android.util.Log.e("Silentia", "render failed", e)
                progress = -1f
                Toast.makeText(ctx, ctx.getString(R.string.render_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.export_title)) }, navigationIcon = { BackButton { nav.pop() } }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).hintedScroll(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.export_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.layers) + ": $layersCount" + (AudioController.lastPresetLabel?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(stringResource(R.string.export_file_name)) })
            Text(stringResource(R.string.export_format), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(formatIdx == 0, { formatIdx = 0 }) { Text("WAV", maxLines = 1) }
                Chip(formatIdx == 1, { formatIdx = 1 }) { Text("M4A (AAC)", maxLines = 1) }
            }
            Text(
                stringResource(if (formatIdx == 0) R.string.format_wav_hint else R.string.format_m4a_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (formatIdx == 1) {
                Text(stringResource(R.string.export_bitrate), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    bitrates.forEachIndexed { i, kb ->
                        Chip(bitrateIdx == i, { bitrateIdx = i }) { Text("$kb kbps", maxLines = 1) }
                    }
                }
            }
            Text(stringResource(R.string.export_formats_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.export_duration), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Exporter.DURATIONS_MIN.forEach { m ->
                    Chip(minutes == m, { minutes = m }, enabled = !(formatIdx == 0 && m > 60)) {
                        Text(
                            if (m < 60) stringResource(R.string.minutes_short, m) else stringResource(R.string.hours_short, (m / 60).toString()),
                            maxLines = 1,
                        )
                    }
                }
            }
            if (wavTooLong) Text(stringResource(R.string.exp_wav_cap), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            SwitchRow(R.string.export_fadein, null, fadeIn) { fadeIn = it }
            SwitchRow(R.string.export_fadeout, null, fadeOut) { fadeOut = it }
            SwitchRow(R.string.exp_loop, R.string.exp_loop_hint, loop) { loop = it }
            Text(stringResource(R.string.exp_estimate, Exporter.humanSize(estimate)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            if (rendering) {
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.rendering, (progress * 100).toInt()))
                        LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                        OutlinedButton({ cancelFlag.set(true) }) { Text(stringResource(R.string.cancel_render)) }
                    }
                }
            } else {
                Button(::startRender, Modifier.fillMaxWidth(), enabled = !wavTooLong && layersCount > 0 && name.isNotBlank()) {
                    Icon(Icons.Default.Download, null); Text(stringResource(R.string.render_btn), Modifier.padding(start = 8.dp))
                }
            }

            resultFile?.let { f ->
                Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.render_done), style = MaterialTheme.typography.titleMedium)
                        Text(f.name + " (" + Exporter.humanSize(f.length()) + ")", style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button({
                                runCatching { ctx.startActivity(Intent.createChooser(Exporter.shareIntent(ctx, f), ctx.getString(R.string.share))) }
                                    .onFailure { Toast.makeText(ctx, ctx.getString(R.string.err_generic), Toast.LENGTH_SHORT).show() }
                            }, Modifier.weight(1f)) {
                                Icon(Icons.Default.Share, null); Text(stringResource(R.string.share), Modifier.padding(start = 8.dp), maxLines = 1)
                            }
                            OutlinedButton({ resultFile = null }) {
                                Icon(Icons.Default.Close, null); Text(stringResource(R.string.close), Modifier.padding(start = 8.dp), maxLines = 1)
                            }
                        }
                    }
                }
            }
            Box(Modifier.height(24.dp))
        }
    }
}
