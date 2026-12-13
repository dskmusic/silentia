package com.dskmusic.silentia.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.dskmusic.silentia.Nav
import com.dskmusic.silentia.R
import com.dskmusic.silentia.Screen

private val topics = listOf(
    R.string.help_tinnitus_t to R.string.help_tinnitus_b,
    R.string.help_mixer_t to R.string.help_mixer_b,
    R.string.help_pitch_t to R.string.help_pitch_b,
    R.string.help_binaural_t to R.string.help_binaural_b,
    R.string.help_timer_t to R.string.help_timer_b,
    R.string.help_breathe_t to R.string.help_breathe_b,
    R.string.help_diary_t to R.string.help_diary_b,
    R.string.help_export_t to R.string.help_export_b,
    R.string.help_safety_t to R.string.help_safety_b,
    R.string.help_backup_t to R.string.help_backup_b,
    R.string.help_privacy_t to R.string.help_privacy_b,
)

@Composable
fun HelpScreen(nav: Nav) {
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.help)) }, navigationIcon = { BackButton { nav.pop() } }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).hintedScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Aviso médico arriba del todo (antes vivía en Inicio y lo despejaba).
            Card(shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Default.Shield, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text(stringResource(R.string.disclaimer_title), style = MaterialTheme.typography.titleSmall)
                        Text(stringResource(R.string.disclaimer_body), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Text(stringResource(R.string.help_intro), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            topics.forEachIndexed { i, (t, b) -> HelpCard(stringResource(t), stringResource(b), startOpen = i == 0) }
            Button({ nav.push(Screen.Tutorial) }, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text(stringResource(R.string.replay_tutorial)) }
            Text(stringResource(R.string.help_footer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 32.dp))
        }
    }
}

@Composable
private fun HelpCard(title: String, body: String, startOpen: Boolean) {
    var open by remember { mutableStateOf(startOpen) }
    Card(
        Modifier.fillMaxWidth().animateContentSize().clickable { open = !open },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null)
            }
            if (open) Text(body, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
