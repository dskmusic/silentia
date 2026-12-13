package com.dskmusic.silentia

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dskmusic.silentia.audio.AudioController
import com.dskmusic.silentia.audio.LayerDefaults
import com.dskmusic.silentia.audio.LayerKind
import com.dskmusic.silentia.audio.PlayState
import com.dskmusic.silentia.data.Store
import com.dskmusic.silentia.ui.BackupImportHost
import com.dskmusic.silentia.ui.BackupState
import com.dskmusic.silentia.ui.BreatheScreen
import com.dskmusic.silentia.ui.CalibrationScreen
import com.dskmusic.silentia.ui.CenterNoticeCard
import com.dskmusic.silentia.ui.DiaryScreen
import com.dskmusic.silentia.ui.ExportScreen
import com.dskmusic.silentia.ui.HelpScreen
import com.dskmusic.silentia.ui.HomeScreen
import com.dskmusic.silentia.ui.MixerScreen
import com.dskmusic.silentia.ui.PitchScreen
import com.dskmusic.silentia.ui.PresetsScreen
import com.dskmusic.silentia.ui.SettingsScreen
import com.dskmusic.silentia.ui.SilentiaTheme
import com.dskmusic.silentia.ui.TutorialScreen

sealed interface Screen {
    data object Home : Screen
    data object Mixer : Screen
    data object Presets : Screen
    data object Pitch : Screen
    data object Breathe : Screen
    data object Diary : Screen
    data object Export : Screen
    data object Settings : Screen
    data object Help : Screen
    data object Tutorial : Screen
    data object Calibration : Screen
}

class Nav(initial: Screen) {
    val stack = mutableStateListOf(initial)
    val current get() = stack.last()
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(s: Screen) { stack[stack.lastIndex] = s }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

class MainActivity : ComponentActivity() {
    private val incoming = mutableStateOf<Uri?>(null)

    /** Aplica el idioma elegido en Ajustes (automático = el del sistema). */
    override fun attachBaseContext(base: android.content.Context) {
        val lang = base.getSharedPreferences("silentia", MODE_PRIVATE).getInt("lang", 0)
        if (lang == 0) {
            java.util.Locale.setDefault(android.content.res.Resources.getSystem().configuration.locales[0])
            super.attachBaseContext(base)
            return
        }
        val loc = java.util.Locale(if (lang == 1) "es" else "en")
        java.util.Locale.setDefault(loc)
        val cfg = android.content.res.Configuration(base.resources.configuration)
        cfg.setLocale(loc)
        super.attachBaseContext(base.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Foto de un .silentia abierto desde el explorador; si el sistema recrea la actividad, se ignora.
        if (savedInstanceState == null) incoming.value = backupFrom(intent)
        setContent { SilentiaTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Root(incoming) } } }
    }

    override fun onStart() { super.onStart(); SilentiaApp.visible = true }
    override fun onStop() { super.onStop(); SilentiaApp.visible = false }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        backupFrom(intent)?.let { incoming.value = it }
    }

    private fun backupFrom(intent: Intent?): Uri? {
        val i = intent ?: return null
        return if (i.action == Intent.ACTION_VIEW) i.data else null
    }
}

@Composable
private fun Root(incoming: androidx.compose.runtime.MutableState<Uri?>) {
    val ctx = LocalContext.current
    val activity = ctx as? Activity

    // Mezcla inicial: la guardada entre sesiones o una lluvia suave por defecto.
    remember {
        val p = SilentiaApp.prefs
        val cur = Store.loadCurrent(ctx)
        val layers = if (cur?.layers.isNullOrEmpty()) {
            listOf(LayerDefaults.create(LayerKind.NATURE, p.tinnitusFreq))
        } else cur!!.layers
        AudioController.configure(ctx, layers, cur?.eq ?: listOf(0f, 0f, 0f, 0f, 0f), cur?.master ?: p.masterVolume, save = false)
        true
    }

    val nav = remember { Nav(if (SilentiaApp.prefs.tutorialDone) Screen.Home else Screen.Tutorial) }
    var sleepMode by remember { mutableStateOf(false) }
    var exitDlg by remember { mutableStateOf(false) }

    fun setSleep(on: Boolean) {
        if (on && AudioController.state.value == PlayState.STOPPED) AudioController.play(ctx)
        sleepMode = on
    }

    // Modo sueño: brillo mínimo y pantalla encendida mientras suena (se restaura al salir).
    LaunchedEffect(sleepMode) {
        val w = activity?.window
        if (w != null) {
            if (sleepMode) {
                w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                w.attributes = w.attributes.apply { screenBrightness = 0.02f }
            } else {
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                w.attributes = w.attributes.apply { screenBrightness = -1f }
            }
        }
    }

    // Copia .silentia abierta desde otra app: se ofrece importar (la valida Backup al hacerlo).
    incoming.value?.let { uri ->
        LaunchedEffect(uri) {
            incoming.value = null
            BackupState.pending = uri
        }
    }

    // Permiso de notificaciones (Android 13+): solo para los controles en segundo plano.
    val perm = android.Manifest.permission.POST_NOTIFICATIONS
    fun missing() = android.os.Build.VERSION.SDK_INT >= 33 && activity != null &&
        androidx.core.content.ContextCompat.checkSelfPermission(activity, perm) != android.content.pm.PackageManager.PERMISSION_GRANTED
    var notifDlg by remember { mutableStateOf(missing()) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { }
    if (notifDlg) {
        AlertDialog(
            onDismissRequest = { notifDlg = false },
            title = { Text(stringResource(R.string.notif_title)) },
            text = { Text(stringResource(R.string.notif_body)) },
            confirmButton = {
                Button({
                    notifDlg = false
                    val asked = SilentiaApp.prefs.notifAsked
                    if (asked && activity != null && !activity.shouldShowRequestPermissionRationale(perm)) {
                        activity.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, activity.packageName))
                    } else { SilentiaApp.prefs.notifAsked = true; launcher.launch(perm) }
                }) { Text(stringResource(R.string.notif_allow)) }
            },
            dismissButton = { TextButton({ notifDlg = false }) { Text(stringResource(R.string.notif_later)) } },
        )
    }
    if (exitDlg) {
        AlertDialog(
            onDismissRequest = { exitDlg = false },
            title = { Text(stringResource(R.string.exit_title)) },
            text = { Text(stringResource(R.string.exit_body)) },
            confirmButton = { Button({ exitDlg = false; activity?.finish() }) { Text(stringResource(R.string.exit_btn)) } },
            dismissButton = { TextButton({ exitDlg = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    // Aviso centrado a nivel de pantalla (sin Snackbar): se desvanece solo a los ~2,4 s.
    val notice = AudioController.notice.value
    LaunchedEffect(notice) {
        if (notice != null) {
            kotlinx.coroutines.delay(2400)
            AudioController.notice.value = null
        }
    }

    // Atrás deshace la navegación paso a paso; en modo sueño sale del modo sueño; en inicio confirma la salida.
    BackHandler(true) {
        when {
            sleepMode -> setSleep(false)
            nav.current == Screen.Tutorial -> {
                SilentiaApp.prefs.tutorialDone = true
                if (nav.stack.size > 1) nav.pop() else nav.replace(Screen.Home)
            }
            nav.stack.size > 1 -> nav.pop()
            else -> exitDlg = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        when (nav.current) {
            Screen.Home -> HomeScreen(nav) { setSleep(true) }
            Screen.Mixer -> MixerScreen(nav) { setSleep(true) }
            Screen.Presets -> PresetsScreen(nav)
            Screen.Pitch -> PitchScreen(nav)
            Screen.Breathe -> BreatheScreen(nav)
            Screen.Diary -> DiaryScreen(nav)
            Screen.Export -> ExportScreen(nav)
            Screen.Settings -> SettingsScreen(nav)
            Screen.Help -> HelpScreen(nav)
            Screen.Calibration -> CalibrationScreen(nav)
            Screen.Tutorial -> TutorialScreen(onDone = {
                SilentiaApp.prefs.tutorialDone = true
                if (nav.stack.size > 1) nav.pop() else nav.replace(Screen.Home)
            })
        }
        BackupImportHost()
        if (notice != null) {
            Box(Modifier.align(Alignment.Center).fillMaxWidth()) { CenterNoticeCard(notice) }
        }
        if (sleepMode) {
            SleepOverlay(
                remainingSec = AudioController.remainingSec.intValue,
                playing = AudioController.state.value == PlayState.PLAYING,
                onToggle = { AudioController.toggle(ctx) },
                onExit = { setSleep(false) },
            )
        }
    }
}

@Composable
private fun SleepOverlay(remainingSec: Int, playing: Boolean, onToggle: () -> Unit, onExit: () -> Unit) {
    val dim = Color(0xFF666666)
    Box(
        Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onExit),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Text(
                if (remainingSec >= 0) fmtRem(remainingSec) else "∞",
                fontSize = 52.sp, color = dim, textAlign = TextAlign.Center,
            )
            OutlinedButton(
                onToggle,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = dim),
            ) {
                if (playing) { Icon(Icons.Default.Pause, null); Text(stringResource(R.string.pause), Modifier.padding(start = 8.dp)) }
                else { Icon(Icons.Default.PlayArrow, null); Text(stringResource(R.string.play), Modifier.padding(start = 8.dp)) }
            }
            Text(stringResource(R.string.sleep_hint), fontSize = 13.sp, color = Color(0xFF444444), textAlign = TextAlign.Center)
        }
    }
}

private fun fmtRem(sec: Int): String {
    val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
