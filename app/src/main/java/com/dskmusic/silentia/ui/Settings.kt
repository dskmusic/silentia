package com.dskmusic.silentia.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dskmusic.silentia.BuildConfig
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.Screen
import com.dskmusic.silentia.SilentiaApp
import com.dskmusic.silentia.audio.ReminderScheduler

private val accents = listOf(0xFF00BFA5, 0xFF00B0FF, 0xFF7C4DFF, 0xFF00E676, 0xFFFFC400, 0xFFFF5252, 0xFFFF4081, 0xFFFF6E40).map { it.toInt() }

@Composable
fun SettingsScreen(nav: Nav) {
    val p = SilentiaApp.prefs
    val ctx = LocalContext.current
    var accentDialog by remember { mutableStateOf(false) }
    var timeDlg by remember { mutableStateOf(false) }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.settings)) }, navigationIcon = { BackButton { nav.pop() } }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).hintedScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Section(R.string.language)
            Row(Modifier.horizontalScrollCompat(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(stringResource(R.string.lang_auto), "Español", "English").forEachIndexed { i, label ->
                    Chip(p.lang == i, { if (p.lang != i) { p.lang = i; (ctx as? android.app.Activity)?.recreate() } }) { Text(label, maxLines = 1) }
                }
            }
            Section(R.string.theme)
            val themes = listOf(R.string.theme_auto, R.string.theme_light, R.string.theme_dark, R.string.theme_oled)
            Row(Modifier.horizontalScrollCompat(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                themes.forEachIndexed { i, r -> Chip(p.theme == i, { p.theme = i }) { Text(stringResource(r), maxLines = 1) } }
            }
            Section(R.string.accent)
            Row(Modifier.horizontalScrollCompat(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                accents.forEach { c -> ColorSwatch(c) { p.accent = c } }
                OutlinedButton({ accentDialog = true }) { Text(stringResource(R.string.custom)) }
            }
            HorizontalDivider()
            Section(R.string.sec_safety)
            Text(stringResource(R.string.calib_current, (p.safeCeiling * 100).toInt()), style = MaterialTheme.typography.bodyMedium)
            OutlinedButton({ nav.push(Screen.Calibration) }, Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Shield, null); Text(stringResource(R.string.calib_title), Modifier.padding(start = 8.dp))
            }
            Text(stringResource(R.string.disclaimer_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LabeledSlider(stringResource(R.string.fadein_label), p.fadeInSec, 1f..5f, "%.1f s".format(p.fadeInSec)) { p.fadeInSec = it }
            Text(stringResource(R.string.fadein_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            HorizontalDivider()
            Section(R.string.sec_playback)
            SwitchRow(R.string.hint_scroll, R.string.hint_scroll_hint, p.hintScroll) { p.hintScroll = it }
            SwitchRow(R.string.reminder_label, R.string.reminder_hint, p.reminderOn) {
                p.reminderOn = it
                ReminderScheduler.reschedule(ctx)
            }
            OutlinedButton({ timeDlg = true }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.reminder_time, "%02d:%02d".format(p.reminderHour, p.reminderMin)))
            }
            OutlinedButton({ nav.push(Screen.Tutorial) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.replay_tutorial)) }
            OutlinedButton({ nav.push(Screen.Help) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.help)) }
            HorizontalDivider()
            Section(R.string.export_defaults)
            Row(Modifier.horizontalScrollCompat(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(p.exportFormat == 0, { p.exportFormat = 0 }) { Text("WAV", maxLines = 1) }
                Chip(p.exportFormat == 1, { p.exportFormat = 1 }) { Text("M4A (AAC)", maxLines = 1) }
                if (p.exportFormat == 1) {
                    listOf(128, 192, 256).forEachIndexed { i, kb ->
                        Chip(p.exportQuality == i, { p.exportQuality = i }) { Text("$kb kbps", maxLines = 1) }
                    }
                }
            }
            HorizontalDivider()
            Section(R.string.backup_title)
            BackupSection()
            HorizontalDivider()
            Section(R.string.about)
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val link = MaterialTheme.colorScheme.primary
                AppLogo(88.dp)
                AppTitle(34.sp, animate = false)
                Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.privacy_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Text(stringResource(R.string.licenses_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({
                        try { ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$DSK_MAIL")), DSK_MAIL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { android.widget.Toast.makeText(ctx, DSK_MAIL, android.widget.Toast.LENGTH_LONG).show() }
                    }) { Icon(Icons.Default.Email, DSK_MAIL, tint = link) }
                    IconButton({ try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(DSK_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { } }) { Icon(Icons.Default.Language, "DSK", tint = link) }
                }
                AttributionFooter()
            }
            Box(Modifier.height(24.dp))
        }
    }
    if (accentDialog) ColorPickerDialog(p.accent, { accentDialog = false }) { p.accent = it; accentDialog = false }
    if (timeDlg) {
        var h by remember { mutableIntStateOf(p.reminderHour) }
        var m by remember { mutableIntStateOf(p.reminderMin) }
        AlertDialog(
            onDismissRequest = { timeDlg = false },
            title = { Text(stringResource(R.string.reminder_label)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeStepper("HH", h, { h = it }) { "%02d".format(it) }
                    TimeStepper("MM", m, { m = it }) { "%02d".format(it) }
                }
            },
            confirmButton = {
                Button({
                    p.reminderHour = h; p.reminderMin = m
                    ReminderScheduler.reschedule(ctx)
                    timeDlg = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton({ timeDlg = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun TimeStepper(label: String, value: Int, onChange: (Int) -> Unit, format: (Int) -> String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        IconButton({ onChange(if (label == "HH") (value + 23) % 24 else (value + 59) % 60) }) { Icon(Icons.Default.Remove, null) }
        Text(format(value), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        IconButton({ onChange(if (label == "HH") (value + 1) % 24 else (value + 1) % 60) }) { Icon(Icons.Default.Add, null) }
    }
}