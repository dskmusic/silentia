package com.dskmusic.silentia.settings

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf

/** Ajustes de la app (SharedPreferences) con estado de Compose para que la UI reaccione. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("silentia", Context.MODE_PRIVATE)

    private val _lang = mutableIntStateOf(sp.getInt("lang", 0))             // 0 automático (idioma del sistema), 1 español, 2 inglés
    private val _theme = mutableIntStateOf(sp.getInt("theme", 0))            // 0 auto, 1 claro, 2 oscuro, 3 OLED
    private val _accent = mutableIntStateOf(sp.getInt("accent", 0xFF00B0FF.toInt())) // azul del selector por defecto
    private val _tutorial = mutableStateOf(sp.getBoolean("tutorialDone", false))
    private val _hintScroll = mutableStateOf(sp.getBoolean("hintScroll", true))
    private val _master = mutableStateOf(sp.getFloat("masterVolume", 0.7f))
    private val _fadeInSec = mutableStateOf(sp.getFloat("fadeInSec", 2.5f))
    private val _safeCeiling = mutableStateOf(sp.getFloat("safeCeiling", 0.85f))
    private val _calibrated = mutableStateOf(sp.getBoolean("calibrated", false))
    private val _pitchKids = mutableStateOf(sp.getBoolean("pitchKids", false))     // buscador de tono en modo niños
    private val _tinnitusFreq = mutableStateOf(sp.getFloat("tinnitusFreq", 0f))   // 0 = aún sin fijar en el perfil
    private val _notchWidth = mutableStateOf(sp.getFloat("notchWidth", 200f))
    private val _timerMin = mutableIntStateOf(sp.getInt("timerMin", 0))           // 0 = sin temporizador, -2 = hasta que me duerma
    private val _fadeOutSec = mutableIntStateOf(sp.getInt("fadeOutSec", 30))
    private val _breathPattern = mutableIntStateOf(sp.getInt("breathPattern", 0)) // 0 coherente 5/5, 1 caja 4-4-4-4, 2 4-7-8
    private val _breathSync = mutableStateOf(sp.getBoolean("breathSync", false))
    private val _reminderOn = mutableStateOf(sp.getBoolean("reminderOn", false))
    private val _reminderHour = mutableIntStateOf(sp.getInt("reminderHour", 22))
    private val _reminderMin = mutableIntStateOf(sp.getInt("reminderMin", 0))
    private val _exportFormat = mutableIntStateOf(sp.getInt("exportFormat", 0))   // 0 WAV, 1 M4A (AAC)
    private val _exportQuality = mutableIntStateOf(sp.getInt("exportQuality", 1)) // índice de bitrate M4A
    private val _expMinutes = mutableIntStateOf(sp.getInt("expMinutes", 10))
    private val _expFadeIn = mutableStateOf(sp.getBoolean("expFadeIn", true))
    private val _expFadeOut = mutableStateOf(sp.getBoolean("expFadeOut", true))
    private val _expLoop = mutableStateOf(sp.getBoolean("expLoop", false))
    private val _sessions = mutableIntStateOf(sp.getInt("sessions", 0))
    private val _playedMin = mutableStateOf(sp.getFloat("playedMin", 0f))
    private val _recents = mutableStateOf(sp.getString("recents", "")!!.split(',').mapNotNull { it.toLongOrNull()?.toInt() })
    private val _favorites = mutableStateOf(sp.getString("favorites", "")!!.split(',').filter { it.isNotBlank() }.toSet())
    // Colapso de capas del mezclador: estado general (todas) + ajuste por capa (id -> colapsada).
    private val _layersCollapsedAll = mutableStateOf(sp.getBoolean("layersCollapsedAll", false))
    private val _layerCollapsedMap = mutableStateOf<Map<String, Boolean>>(
        sp.getString("layerCollapsed", "")!!.split(',').mapNotNull { part ->
            val kv = part.split('=')
            if (kv.size == 2 && kv[0].isNotBlank() && (kv[1] == "0" || kv[1] == "1")) kv[0] to (kv[1] == "1") else null
        }.toMap()
    )

    var lang: Int get() = _lang.intValue; set(v) { _lang.intValue = v; sp.edit().putInt("lang", v).apply() }
    var theme: Int get() = _theme.intValue; set(v) { _theme.intValue = v; sp.edit().putInt("theme", v).apply() }
    var accent: Int get() = _accent.intValue; set(v) { _accent.intValue = v; sp.edit().putInt("accent", v).apply() }
    var tutorialDone: Boolean get() = _tutorial.value; set(v) { _tutorial.value = v; sp.edit().putBoolean("tutorialDone", v).apply() }
    /** Pequeño rebote al entrar en una pantalla con scroll, para indicar que hay más contenido. */
    var hintScroll: Boolean get() = _hintScroll.value; set(v) { _hintScroll.value = v; sp.edit().putBoolean("hintScroll", v).apply() }
    /** Volumen maestro de la mezcla (0..1); el limitador seguro va encima de este valor. */
    var masterVolume: Float get() = _master.value; set(v) { _master.value = v; sp.edit().putFloat("masterVolume", v).apply() }
    /** Fundido de entrada obligatorio al iniciar cualquier reproducción (segundos). */
    var fadeInSec: Float get() = _fadeInSec.value; set(v) { _fadeInSec.value = v; sp.edit().putFloat("fadeInSec", v).apply() }
    /** Techo del limitador tras la calibración guiada (0.3..0.95); nadie puede pasar de aquí. */
    var safeCeiling: Float get() = _safeCeiling.value; set(v) { _safeCeiling.value = v; sp.edit().putFloat("safeCeiling", v).apply() }
    var calibrated: Boolean get() = _calibrated.value; set(v) { _calibrated.value = v; sp.edit().putBoolean("calibrated", v).apply() }
    var pitchKids: Boolean get() = _pitchKids.value; set(v) { _pitchKids.value = v; sp.edit().putBoolean("pitchKids", v).apply() }
    /** Frecuencia del acúfeno guardada en el perfil (pitch matching); 0 si aún no se ha fijado. */
    var tinnitusFreq: Float get() = _tinnitusFreq.value; set(v) { _tinnitusFreq.value = v; sp.edit().putFloat("tinnitusFreq", v).apply() }
    var notchWidth: Float get() = _notchWidth.value; set(v) { _notchWidth.value = v; sp.edit().putFloat("notchWidth", v).apply() }
    var timerMin: Int get() = _timerMin.intValue; set(v) { _timerMin.intValue = v; sp.edit().putInt("timerMin", v).apply() }
    var fadeOutSec: Int get() = _fadeOutSec.intValue; set(v) { _fadeOutSec.intValue = v; sp.edit().putInt("fadeOutSec", v).apply() }
    var breathPattern: Int get() = _breathPattern.intValue; set(v) { _breathPattern.intValue = v; sp.edit().putInt("breathPattern", v).apply() }
    var breathSync: Boolean get() = _breathSync.value; set(v) { _breathSync.value = v; sp.edit().putBoolean("breathSync", v).apply() }
    var reminderOn: Boolean get() = _reminderOn.value; set(v) { _reminderOn.value = v; sp.edit().putBoolean("reminderOn", v).apply() }
    var reminderHour: Int get() = _reminderHour.intValue; set(v) { _reminderHour.intValue = v; sp.edit().putInt("reminderHour", v).apply() }
    var reminderMin: Int get() = _reminderMin.intValue; set(v) { _reminderMin.intValue = v; sp.edit().putInt("reminderMin", v).apply() }
    var exportFormat: Int get() = _exportFormat.intValue; set(v) { _exportFormat.intValue = v; sp.edit().putInt("exportFormat", v).apply() }
    var exportQuality: Int get() = _exportQuality.intValue; set(v) { _exportQuality.intValue = v; sp.edit().putInt("exportQuality", v).apply() }
    var expMinutes: Int get() = _expMinutes.intValue; set(v) { _expMinutes.intValue = v; sp.edit().putInt("expMinutes", v).apply() }
    var expFadeIn: Boolean get() = _expFadeIn.value; set(v) { _expFadeIn.value = v; sp.edit().putBoolean("expFadeIn", v).apply() }
    var expFadeOut: Boolean get() = _expFadeOut.value; set(v) { _expFadeOut.value = v; sp.edit().putBoolean("expFadeOut", v).apply() }
    var expLoop: Boolean get() = _expLoop.value; set(v) { _expLoop.value = v; sp.edit().putBoolean("expLoop", v).apply() }
    var notifAsked: Boolean get() = sp.getBoolean("notifAsked", false); set(v) { sp.edit().putBoolean("notifAsked", v).apply() }
    /** Estadísticas de uso (solo local): sesiones terminadas y minutos reproducidos. */
    val sessions: Int get() = _sessions.intValue
    val playedMinutes: Float get() = _playedMin.value
    val recents: List<Int> get() = _recents.value
    val favorites: Set<String> get() = _favorites.value

    fun addSession(minutes: Float) {
        _sessions.intValue += 1
        _playedMin.value += minutes
        sp.edit().putInt("sessions", _sessions.intValue).putFloat("playedMin", _playedMin.value).apply()
    }

    fun addRecent(c: Int) {
        val l = (listOf(c) + _recents.value.filter { it != c }).take(12)
        _recents.value = l
        sp.edit().putString("recents", l.joinToString(",") { (it.toLong() and 0xFFFFFFFFL).toString() }).apply()
    }

    fun setFavorite(id: String, fav: Boolean) {
        val s = if (fav) _favorites.value + id else _favorites.value - id
        _favorites.value = s
        sp.edit().putString("favorites", s.joinToString(",")).apply()
    }

    /** Estado general de las capas (colapsadas todas) definido por el usuario. */
    var layersCollapsedAll: Boolean
        get() = _layersCollapsedAll.value
        set(v) { _layersCollapsedAll.value = v; sp.edit().putBoolean("layersCollapsedAll", v).apply() }

    /** Colapso efectivo de una capa: manda su ajuste propio si lo hay; si no, el general. */
    fun isLayerCollapsed(id: String): Boolean = _layerCollapsedMap.value[id] ?: _layersCollapsedAll.value

    fun setLayerCollapsed(id: String, collapsed: Boolean) {
        _layerCollapsedMap.value = _layerCollapsedMap.value + (id to collapsed)
        persistLayerCollapsed()
    }

    fun clearLayerCollapsed(id: String) {
        if (id in _layerCollapsedMap.value) {
            _layerCollapsedMap.value = _layerCollapsedMap.value - id
            persistLayerCollapsed()
        }
    }

    /** Contraer/expandir todas: fija el estado general y borra los ajustes por capa. */
    fun setAllLayersCollapsed(collapsed: Boolean) {
        layersCollapsedAll = collapsed
        _layerCollapsedMap.value = emptyMap()
        sp.edit().putString("layerCollapsed", "").apply()
    }

    private fun persistLayerCollapsed() {
        val s = _layerCollapsedMap.value.entries.joinToString(",") { "${it.key}=${if (it.value) "1" else "0"}" }
        sp.edit().putString("layerCollapsed", s).apply()
    }
}
