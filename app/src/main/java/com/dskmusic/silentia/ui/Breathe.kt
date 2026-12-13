package com.dskmusic.silentia.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.PlayState
import kotlinx.coroutines.delay
import kotlin.math.ceil

private data class Seg(val sec: Float, val to: Float, val label: Int)

private val patterns = listOf(
    listOf(Seg(5f, 1.25f, R.string.breath_in), Seg(5f, 1f, R.string.breath_out)),
    listOf(Seg(4f, 1.25f, R.string.breath_in), Seg(4f, 1.25f, R.string.breath_hold), Seg(4f, 1f, R.string.breath_out), Seg(4f, 1f, R.string.breath_hold)),
    listOf(Seg(4f, 1.25f, R.string.breath_in), Seg(7f, 1.25f, R.string.breath_hold), Seg(8f, 1f, R.string.breath_out)),
)
private val patternRes = listOf(R.string.pattern_coherent, R.string.pattern_box, R.string.pattern_478)

@Composable
fun BreatheScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableIntStateOf(R.string.breath_in) }
    var secondsLeft by remember { mutableIntStateOf(0) }
    var cycles by remember { mutableIntStateOf(0) }
    val scale = remember { Animatable(1f) }

    DisposableEffect(Unit) {
        onDispose { AudioController.mixer.breathLevel = 1f }
    }

    LaunchedEffect(p.breathPattern, running) {
        if (!running) return@LaunchedEffect
        cycles = 0
        val segs = patterns[p.breathPattern.coerceIn(0, 2)]
        while (true) {
            for (seg in segs) {
                phase = seg.label
                val start = scale.value
                val totalMs = (seg.sec * 1000).toInt()
                var elapsed = 0
                while (elapsed < totalMs) {
                    delay(50)
                    elapsed += 50
                    val f = (elapsed.toFloat() / totalMs).coerceIn(0f, 1f)
                    scale.snapTo(start + (seg.to - start) * f)
                    secondsLeft = ceil((totalMs - elapsed) / 1000f).toInt().coerceAtLeast(0)
                }
            }
            cycles++
        }
    }

    // Con la sincronización activa, el volumen sigue al círculo (solo mientras suena la mezcla).
    LaunchedEffect(scale.value, p.breathSync, AudioController.state.value) {
        if (p.breathSync && AudioController.state.value == PlayState.PLAYING && !AudioController.sleepRamp.value) {
            val f = ((scale.value - 1f) / 0.25f).coerceIn(0f, 1f)
            AudioController.mixer.breathLevel = 0.45f + 0.55f * f
        } else if (!AudioController.sleepRamp.value) {
            AudioController.mixer.breathLevel = 1f
        }
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.breathe_title)) }, navigationIcon = { BackButton { nav.pop() } }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.breathe_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                patternRes.forEachIndexed { i, res ->
                    Chip(p.breathPattern == i, { p.breathPattern = i }) { Text(stringResource(res), maxLines = 1) }
                }
            }
            Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(210.dp).scale(scale.value).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(phase), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                        if (running) Text("$secondsLeft", style = MaterialTheme.typography.headlineMedium)
                    }
                }
            }
            Button({ running = !running }, Modifier.fillMaxWidth()) {
                if (running) { Icon(Icons.Default.Pause, null); Text(stringResource(R.string.pause), Modifier.padding(start = 8.dp)) }
                else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.play), Modifier.padding(start = 8.dp)) }
            }
            if (cycles > 0) Text(stringResource(R.string.breathe_cycles, cycles), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            SwitchRow(R.string.breathe_sync, R.string.breathe_sync_hint, p.breathSync) { p.breathSync = it }
            Box(Modifier.height(24.dp))
        }
    }
}
