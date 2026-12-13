package com.dskmusic.silentia.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.data.DiaryEntry
import com.dskmusic.silentia.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun dayStart(millis: Long): Long {
    val c = Calendar.getInstance()
    c.timeInMillis = millis
    c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

private fun fmtDay(millis: Long, pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))

@Composable
fun DiaryScreen(nav: Nav) {
    val ctx = LocalContext.current
    val p = SilentiaApp.prefs
    val scope = rememberCoroutineScope()
    val entries = remember { mutableStateListOf<DiaryEntry>().apply { addAll(Store.loadDiary(ctx)) } }
    var editingId by remember { mutableStateOf<String?>(null) }
    var volume by remember { mutableIntStateOf(5) }
    var annoyance by remember { mutableIntStateOf(5) }
    var sleep by remember { mutableIntStateOf(5) }
    var note by remember { mutableStateOf("") }
    var month by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var selecting by remember { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var deleteOne by remember { mutableStateOf<DiaryEntry?>(null) }
    var deleteSelectedDlg by remember { mutableStateOf(false) }

    fun persist() = Store.saveDiary(ctx, entries.toList())

    fun resetForm() {
        editingId = null; volume = 5; annoyance = 5; sleep = 5; note = ""
    }

    fun saveEntry() {
        val today = dayStart(System.currentTimeMillis())
        val idx = entries.indexOfFirst { it.id == editingId }
        if (idx >= 0) {
            val old = entries[idx]
            entries[idx] = old.copy(volume = volume, annoyance = annoyance, sleep = sleep, note = note.trim())
        } else {
            val sameDay = entries.indexOfFirst { it.dateMillis == today }
            if (sameDay >= 0) {
                entries[sameDay] = entries[sameDay].copy(volume = volume, annoyance = annoyance, sleep = sleep, note = note.trim())
            } else {
                entries.add(0, DiaryEntry(Store.newId(), today, volume, annoyance, sleep, note.trim()))
            }
        }
        entries.sortByDescending { it.dateMillis }
        persist(); resetForm()
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Store.diaryCsv(entries).toByteArray()) } ?: error("open") }.isSuccess
            }
            Toast.makeText(ctx, ctx.getString(if (ok) R.string.saved_ok else R.string.err_generic, "silentia-diary.csv"), Toast.LENGTH_LONG).show()
        }
    }

    fun shareCsv() {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                val dir = File(ctx.cacheDir, "shared").apply { mkdirs() }
                File(dir, "silentia-diary.csv").apply { writeText(Store.diaryCsv(entries)) }
            }
            runCatching {
                val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.diary_share_csv)))
            }.onFailure { Toast.makeText(ctx, ctx.getString(R.string.err_generic), Toast.LENGTH_SHORT).show() }
        }
    }

    val days = if (month) 30 else 7
    val endDay = dayStart(System.currentTimeMillis())
    val startCal = Calendar.getInstance().apply { timeInMillis = endDay; add(Calendar.DAY_OF_YEAR, -(days - 1)) }
    val startDay = dayStart(startCal.timeInMillis)
    val dayList = (0 until days).map { i ->
        val c = Calendar.getInstance().apply { timeInMillis = startDay; add(Calendar.DAY_OF_YEAR, i) }
        dayStart(c.timeInMillis)
    }
    val inRange = entries.filter { it.dateMillis in startDay..endDay }
    val buckets = dayList.map { d ->
        val dayEntries = inRange.filter { it.dateMillis == d }
        val v = if (dayEntries.isEmpty()) null else dayEntries.map { it.volume }.average().toFloat()
        val a = if (dayEntries.isEmpty()) null else dayEntries.map { it.annoyance }.average().toFloat()
        d to (v to a)
    }
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val outline = MaterialTheme.colorScheme.outline

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.diary_title)) }, navigationIcon = { BackButton { nav.pop() } }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).hintedScroll(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Estadísticas locales (antes al pie de Inicio), arriba y centradas.
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (p.sessions > 0) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(if (p.sessions == 1) stringResource(R.string.stats_one_session) else stringResource(R.string.stats_sessions, p.sessions.toString()), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    if (p.playedMinutes >= 1f) Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(stringResource(R.string.stats_minutes, p.playedMinutes.toInt().toString()), Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceVariant) {
                        Text(
                            if (p.tinnitusFreq > 0) stringResource(R.string.stats_tone, fmtFreq(p.tinnitusFreq)) else stringResource(R.string.no_tone_set),
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1,
                        )
                    }
                }
            }
            Text(stringResource(R.string.diary_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LabeledSlider(stringResource(R.string.diary_volume), volume.toFloat(), 0f..10f, "$volume") { volume = it.toInt() }
                    LabeledSlider(stringResource(R.string.diary_annoyance), annoyance.toFloat(), 0f..10f, "$annoyance") { annoyance = it.toInt() }
                    LabeledSlider(stringResource(R.string.diary_sleep), sleep.toFloat(), 0f..10f, "$sleep") { sleep = it.toInt() }
                    OutlinedTextField(
                        note, { note = it }, Modifier.fillMaxWidth(), singleLine = false,
                        label = { Text(stringResource(R.string.diary_note)) },
                        placeholder = { Text(stringResource(R.string.diary_note_hint)) },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(::saveEntry, Modifier.weight(1f)) {
                            Icon(Icons.Default.Save, null); Text(stringResource(if (editingId != null) R.string.diary_save else R.string.diary_add), Modifier.padding(start = 8.dp), maxLines = 1)
                        }
                        if (editingId != null) OutlinedButton({ resetForm() }) { Text(stringResource(R.string.cancel)) }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Chip(!month, { month = false }) { Text(stringResource(R.string.range_week)) }
                Chip(month, { month = true }) { Text(stringResource(R.string.range_month)) }
                Box(Modifier.weight(1f))
                Text(stringResource(R.string.diary_entries_count, inRange.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    if (inRange.isEmpty()) {
                        Text(stringResource(R.string.diary_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
                            val w = size.width; val h = size.height
                            for (g in 0..3) {
                                val y = h * g / 3f
                                drawLine(outline.copy(alpha = 0.35f), Offset(0f, y), Offset(w, y), 1f)
                            }
                            val slot = w / buckets.size
                            val barW = (slot * 0.3f).coerceAtLeast(3f)
                            buckets.forEachIndexed { i, (_, av) ->
                                val base = h - 4f
                                av.first?.let { v ->
                                    val bh = ((v / 10f) * (h - 16f)).coerceAtLeast(4f)
                                    drawRoundRect(primary, Offset(i * slot + slot * 0.16f, base - bh), Size(barW, bh), CornerRadius(barW / 2, barW / 2))
                                }
                                av.second?.let { a ->
                                    val bh = ((a / 10f) * (h - 16f)).coerceAtLeast(4f)
                                    drawRoundRect(secondary, Offset(i * slot + slot * 0.16f + barW + 2f, base - bh), Size(barW, bh), CornerRadius(barW / 2, barW / 2))
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(fmtDay(startDay, "d MMM"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(fmtDay(endDay, "d MMM"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val avgV = inRange.map { it.volume }.average()
                        val avgA = inRange.map { it.annoyance }.average()
                        val avgS = inRange.map { it.sleep }.average()
                        Text(
                            averagesLine(avgV, avgA, avgS),
                            Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            OutlinedTextField(
                query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.search)) },
                leadingIcon = { Icon(Icons.Default.Search, null) },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({
                    selecting = !selecting
                    if (!selecting) selected.clear()
                }) { Text(stringResource(R.string.diary_select)) }
                if (selecting && selected.isNotEmpty()) {
                    Button({ deleteSelectedDlg = true }) {
                        Icon(Icons.Default.Delete, null); Text(stringResource(R.string.diary_delete_selected), Modifier.padding(start = 8.dp), maxLines = 1)
                    }
                }
                OutlinedButton({ csvLauncher.launch("silentia-diary.csv") }, enabled = entries.isNotEmpty()) {
                    Icon(Icons.Default.Download, null); Text(stringResource(R.string.diary_export_csv), Modifier.padding(start = 8.dp), maxLines = 1)
                }
                OutlinedButton(::shareCsv, enabled = entries.isNotEmpty()) {
                    Icon(Icons.Default.Share, null); Text(stringResource(R.string.diary_share_csv), Modifier.padding(start = 8.dp), maxLines = 1)
                }
            }

            val filtered = entries.filter { query.isBlank() || it.note.contains(query, ignoreCase = true) }
            if (filtered.isEmpty()) {
                Text(stringResource(R.string.diary_no_entries), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            filtered.forEach { e ->
                Card(
                    Modifier.fillMaxWidth().clickable {
                        if (selecting) {
                            if (e.id in selected) selected.remove(e.id) else selected.add(e.id)
                        } else {
                            editingId = e.id; volume = e.volume; annoyance = e.annoyance; sleep = e.sleep; note = e.note
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (selecting) Checkbox(e.id in selected, { on ->
                            if (on) selected.add(e.id) else selected.remove(e.id)
                        })
                        Column(Modifier.weight(1f)) {
                            Text(fmtDay(e.dateMillis, "EEE d MMM yyyy"), style = MaterialTheme.typography.titleSmall)
                            if (e.note.isNotBlank()) Text(e.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                MiniStat(stringResource(R.string.diary_volume_short), e.volume)
                                MiniStat(stringResource(R.string.diary_annoyance_short), e.annoyance)
                                MiniStat(stringResource(R.string.diary_sleep_short), e.sleep)
                            }
                        }
                        if (!selecting) IconButton({ deleteOne = e }) { Icon(Icons.Default.Delete, stringResource(R.string.delete)) }
                    }
                }
            }
            Box(Modifier.height(24.dp))
        }
    }

    deleteOne?.let { e ->
        AlertDialog(
            onDismissRequest = { deleteOne = null },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.diary_delete_body) + "\n" + fmtDay(e.dateMillis, "d MMM yyyy")) },
            confirmButton = {
                Button({
                    entries.removeAll { it.id == e.id }
                    if (editingId == e.id) resetForm()
                    persist(); deleteOne = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deleteOne = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (deleteSelectedDlg) {
        AlertDialog(
            onDismissRequest = { deleteSelectedDlg = false },
            title = { Text(stringResource(R.string.delete)) },
            text = { Text(stringResource(R.string.diary_delete_body)) },
            confirmButton = {
                Button({
                    entries.removeAll { it.id in selected.toSet() }
                    selected.clear(); selecting = false
                    persist(); deleteSelectedDlg = false
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton({ deleteSelectedDlg = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun MiniStat(label: String, value: Int) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Text("$value/10", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun averagesLine(avgV: Double, avgA: Double, avgS: Double): String {
    val f = "%.1f"
    return stringResource(R.string.diary_averages) + ": " +
        stringResource(R.string.diary_volume) + " " + f.format(avgV) + " · " +
        stringResource(R.string.diary_annoyance) + " " + f.format(avgA) + " · " +
        stringResource(R.string.diary_sleep) + " " + f.format(avgS)
}
