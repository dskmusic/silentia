package com.dskmusic.silentia.ui

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.FactoryPresets
import com.dskmusic.silentia.audio.LayerKind
import com.dskmusic.silentia.audio.PlayState
import com.dskmusic.silentia.audio.Preset
import com.dskmusic.silentia.data.Store
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ventana de presets: lista completa (fábrica + favoritos + del usuario) con búsqueda.
 * Preescuchar otro preset detiene primero cualquier sonido en curso y después suena el nuevo
 * con su fundido de entrada (nunca se mezclan dos preescuchas). Los presets del usuario se
 * pueden guardar, renombrar, eliminar y marcar favoritos desde aquí.
 */
@Composable
fun PresetsScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    val scope = rememberCoroutineScope()
    val factory = remember(p.tinnitusFreq) { FactoryPresets.all(p.tinnitusFreq) }
    var userPresets by remember { mutableStateOf<List<Preset>>(Store.loadUserPresets(ctx)) }
    var query by remember { mutableStateOf("") }
    var saveDlg by remember { mutableStateOf(false) }
    var renamePreset by remember { mutableStateOf<Preset?>(null) }
    var deletePreset by remember { mutableStateOf<Preset?>(null) }
    var nowPlayingId by remember { mutableStateOf(AudioController.lastPresetId) }
    var previewJob by remember { mutableStateOf<Job?>(null) }
    val state = AudioController.state.value

    fun stopAll() {
        previewJob?.cancel(); previewJob = null
        AudioController.stop(ctx)
        nowPlayingId = ""
    }

    fun preview(pr: Preset) {
        // Tocar el preset que está sonando (o en pausa) lo pausa/reanuda.
        if (nowPlayingId == pr.id && AudioController.state.value != PlayState.STOPPED) {
            AudioController.toggle(ctx); return
        }
        previewJob?.cancel()
        previewJob = scope.launch {
            if (AudioController.state.value != PlayState.STOPPED) {
                AudioController.stop(ctx)
                nowPlayingId = ""
                delay(350) // deja que el servicio pare del todo antes de arrancar el nuevo
            }
            applyPreset(ctx, pr)
            nowPlayingId = pr.id
            AudioController.play(ctx)
        }
    }

    // Nombres resueltos (localizados) una sola vez por composición, para poder buscar por ellos.
    val namedFactory = mutableListOf<Pair<Preset, String>>()
    for (pr in factory) namedFactory += pr to presetName(pr)
    val namedUser = mutableListOf<Pair<Preset, String>>()
    for (pr in userPresets) namedUser += pr to presetName(pr)
    val q = query.trim()
    fun matches(name: String) = q.isBlank() || name.contains(q, ignoreCase = true)
    val favNamed = (namedFactory + namedUser).filter { it.first.id in p.favorites && matches(it.second) }
    val factoryFiltered = namedFactory.filter { matches(it.second) }
    val userFiltered = namedUser.filter { matches(it.second) }
    val noneFound = q.isNotBlank() && favNamed.isEmpty() && factoryFiltered.isEmpty() && userFiltered.isEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.presets)) },
                navigationIcon = { BackButton { nav.pop() } },
                actions = {
                    if (state != PlayState.STOPPED) {
                        IconButton({ stopAll() }) { Icon(Icons.Default.Stop, stringResource(R.string.stop)) }
                    }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button({ saveDlg = true }, Modifier.fillMaxWidth(), enabled = AudioController.mixer.layers.isNotEmpty()) {
                Icon(Icons.Default.Add, null); Text(stringResource(R.string.save_preset), Modifier.padding(start = 8.dp))
            }
            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.presets_search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
            )
            if (noneFound) {
                Text(stringResource(R.string.presets_no_results), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (favNamed.isNotEmpty()) {
                Section(R.string.fav_title)
                favNamed.forEach { (pr, name) ->
                    PresetRow(pr, name,
                        current = nowPlayingId == pr.id, playing = state == PlayState.PLAYING,
                        fav = true, mine = pr.key == "user",
                        onPreview = { preview(pr) }, onFav = { p.setFavorite(pr.id, false) },
                        onEdit = { renamePreset = pr }, onDelete = { deletePreset = pr })
                }
            }
            if (factoryFiltered.isNotEmpty()) {
                Section(R.string.factory_presets)
                factoryFiltered.forEach { (pr, name) ->
                    PresetRow(pr, name,
                        current = nowPlayingId == pr.id, playing = state == PlayState.PLAYING,
                        fav = pr.id in p.favorites, mine = false,
                        onPreview = { preview(pr) }, onFav = { p.setFavorite(pr.id, pr.id !in p.favorites) },
                        onEdit = null, onDelete = null)
                }
            }
            Section(R.string.my_presets)
            if (userPresets.isEmpty()) {
                Text(stringResource(R.string.no_user_presets), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                userFiltered.forEach { (pr, name) ->
                    PresetRow(pr, name,
                        current = nowPlayingId == pr.id, playing = state == PlayState.PLAYING,
                        fav = pr.id in p.favorites, mine = true,
                        onPreview = { preview(pr) }, onFav = { p.setFavorite(pr.id, pr.id !in p.favorites) },
                        onEdit = { renamePreset = pr }, onDelete = { deletePreset = pr })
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
            text = { OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.preset_name)) }) },
            confirmButton = {
                Button({
                    val clean = name.trim()
                    val pr = Preset(Store.newId(), "user", clean, AudioController.mixer.layers, AudioController.mixer.eqGains.toList(), AudioController.mixer.masterTarget)
                    userPresets = userPresets + pr
                    Store.saveUserPresets(ctx, userPresets)
                    AudioController.lastPresetId = pr.id
                    AudioController.lastPresetLabel = clean
                    nowPlayingId = pr.id
                    saveDlg = false
                    Toast.makeText(ctx, ctx.getString(R.string.preset_saved_ok), Toast.LENGTH_SHORT).show()
                }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton({ saveDlg = false }) { Text(stringResource(R.string.cancel)) } },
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
                        if (AudioController.lastPresetId == pr.id) AudioController.lastPresetLabel = clean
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
                    if (nowPlayingId == pr.id) stopAll()
                    if (AudioController.lastPresetId == pr.id) { AudioController.lastPresetId = ""; AudioController.lastPresetLabel = null }
                    deletePreset = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deletePreset = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Fila de preset: tocarla preescucha; estrella = favorito; editar/borrar solo en los del usuario. */
@Composable
private fun PresetRow(
    pr: Preset, name: String, current: Boolean, playing: Boolean, fav: Boolean, mine: Boolean,
    onPreview: () -> Unit, onFav: () -> Unit, onEdit: (() -> Unit)?, onDelete: (() -> Unit)?,
) {
    var sub = if (pr.layers.size == 1) stringResource(R.string.preset_one_layer)
        else stringResource(R.string.preset_many_layers, pr.layers.size)
    if (current && playing) sub += " · " + stringResource(R.string.now_playing)
    val shown = current && playing
    val pulseAnim = rememberInfiniteTransition(label = "presetPulse")
    val pulse by pulseAnim.animateFloat(1f, 1.10f, infiniteRepeatable(tween(650, easing = LinearEasing), RepeatMode.Reverse), label = "pulse")
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onPreview),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).scale(if (shown) pulse else 1f).clip(CircleShape)
                    .background(if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (shown) Icons.Default.Pause else Icons.Default.PlayArrow,
                    stringResource(R.string.preview),
                    tint = if (current) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                )
            }
            Column(Modifier.weight(1f).padding(start = 10.dp, end = 4.dp)) {
                Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                if (pr.layers.any { it.kind == LayerKind.BINAURAL && it.enabled }) {
                    Text(stringResource(R.string.binaural_headphones), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            }
            IconButton(onFav) {
                Icon(
                    if (fav) Icons.Default.Star else Icons.Default.StarBorder,
                    stringResource(R.string.fav_title),
                    tint = if (fav) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (mine && onEdit != null) IconButton(onEdit) { Icon(Icons.Default.Edit, stringResource(R.string.rename)) }
            if (mine && onDelete != null) IconButton(onDelete) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
        }
    }
}
