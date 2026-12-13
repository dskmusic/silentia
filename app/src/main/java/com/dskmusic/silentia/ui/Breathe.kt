package com.dskmusic.silentia.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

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
    var progress by remember { mutableFloatStateOf(0f) } // avance de la fase actual (0..1), para el arco
    val scale = remember { Animatable(1f) }
    // Órbita lenta de puntitos alrededor del círculo: vida tranquila incluso en pausa.
    val orbit = rememberInfiniteTransition(label = "breathOrbit")
    val orbitDeg by orbit.animateFloat(0f, 360f, infiniteRepeatable(tween(30000, easing = LinearEasing)), label = "orbitDeg")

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
                progress = 0f
                val start = scale.value
                val totalMs = (seg.sec * 1000).toInt()
                var elapsed = 0
                while (elapsed < totalMs) {
                    delay(50)
                    elapsed += 50
                    val f = (elapsed.toFloat() / totalMs).coerceIn(0f, 1f)
                    progress = f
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                patternRes.forEachIndexed { i, res ->
                    Chip(p.breathPattern == i, { p.breathPattern = i }) { Text(stringResource(res), maxLines = 1) }
                }
            }
            val primary = MaterialTheme.colorScheme.primary
            Box(Modifier.fillMaxWidth().height(340.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(320.dp)) {
                    val c = center
                    val rad = size.minDimension / 2f
                    val p = ((scale.value - 1f) / 0.25f).coerceIn(0f, 1f)
                    val ringScale = 0.96f + 0.10f * p
                    // Halo suave detrás del círculo.
                    drawCircle(
                        brush = Brush.radialGradient(listOf(primary.copy(alpha = 0.20f), Color.Transparent), center = c, radius = rad * 0.62f),
                        radius = rad * 0.62f, center = c,
                    )
                    // Anillos que se expanden y contraen al ritmo de la fase.
                    listOf(0.20f, 0.12f, 0.07f).forEachIndexed { i, a ->
                        drawCircle(primary.copy(alpha = a), radius = rad * (0.80f + 0.07f * i) * ringScale, center = c, style = Stroke(width = 2.dp.toPx()))
                    }
                    // Puntitos en órbita lenta alrededor del círculo.
                    for (i in 0 until 12) {
                        val ang = (orbitDeg + i * 30f) * (PI / 180f).toFloat()
                        val r = rad * 0.955f
                        drawCircle(primary.copy(alpha = 0.35f), radius = 3.dp.toPx(), center = Offset(c.x + cos(ang) * r, c.y + sin(ang) * r))
                    }
                    // Arco de avance de la fase actual.
                    if (progress > 0f) {
                        val inset = rad * 0.88f
                        drawArc(
                            primary, startAngle = -90f, sweepAngle = 360f * progress, useCenter = false,
                            topLeft = Offset(c.x - inset, c.y - inset), size = Size(inset * 2f, inset * 2f),
                            style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                        )
                    }
                }
                Box(
                    Modifier.size(210.dp).scale(scale.value).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(primary.copy(alpha = 0.38f), MaterialTheme.colorScheme.primaryContainer)))
                        .border(2.dp, primary.copy(alpha = 0.45f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(stringResource(phase), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onPrimaryContainer, textAlign = TextAlign.Center)
                        if (running) Text("$secondsLeft", style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            Button(
                { if (running) { progress = 0f; secondsLeft = 0 }; running = !running },
                Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(18.dp),
            ) {
                if (running) { Icon(Icons.Default.Pause, null); Text(stringResource(R.string.pause), Modifier.padding(start = 8.dp)) }
                else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.play), Modifier.padding(start = 8.dp)) }
            }
            if (cycles > 0) Text(stringResource(R.string.breathe_cycles, cycles), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            SwitchRow(R.string.breathe_sync, R.string.breathe_sync_hint, p.breathSync) { p.breathSync = it }
            Box(Modifier.height(24.dp))
        }
    }
}
