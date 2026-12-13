package com.dskmusic.silentia.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.TonePlayer

/** Calibración guiada: el techo del limitador queda a/bajo el nivel cómodo que elija el usuario. */
@Composable
fun CalibrationScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    var level by remember { mutableFloatStateOf(p.safeCeiling) }
    var playing by remember { mutableStateOf(false) }

    DisposableEffect(Unit) { onDispose { TonePlayer.stop() } }
    LaunchedEffect(level, playing) {
        if (playing) TonePlayer.setGain(level * 0.5f)
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.calib_title)) }, navigationIcon = { BackButton { nav.pop() } }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).hintedScroll(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(stringResource(R.string.calib_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.calib_current, (level * 100).toInt()), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    LabeledSlider(stringResource(R.string.calib_level), level, 0.3f..0.95f, "${(level * 100).toInt()}%") { level = it }
                    Button({
                        if (playing) { playing = false; TonePlayer.stop() }
                        else { TonePlayer.startNoise(level * 0.5f); playing = true }
                    }, Modifier.fillMaxWidth()) {
                        if (playing) { Icon(Icons.Default.Stop, null); Text(stringResource(R.string.stop), Modifier.padding(start = 8.dp)) }
                        else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.calib_play), Modifier.padding(start = 8.dp), maxLines = 1) }
                    }
                }
            }
            Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.calib_warning), style = MaterialTheme.typography.bodySmall)
                }
            }
            Button({
                TonePlayer.stop(); playing = false
                p.safeCeiling = level
                p.calibrated = true
                AudioController.mixer.ceiling = level
                Toast.makeText(ctx, ctx.getString(R.string.calib_saved_ok), Toast.LENGTH_SHORT).show()
                nav.pop()
            }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.calib_save)) }
            Box(Modifier.height(24.dp))
        }
    }
}
