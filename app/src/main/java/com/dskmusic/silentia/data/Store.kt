package com.dskmusic.silentia.data

import android.content.Context
import com.dskmusic.silentia.audio.LayerKind
import com.dskmusic.silentia.audio.Preset
import com.dskmusic.silentia.audio.SoundLayer
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Entrada del diario de acúfeno (todo local). [dateMillis] es el inicio del día. */
data class DiaryEntry(
    val id: String,
    val dateMillis: Long,
    val volume: Int,       // 0..10 percibido
    val annoyance: Int,    // 0..10
    val sleep: Int,        // 0..10 calidad de sueño de la noche anterior
    val note: String = "",
)

/** Mezcla en curso: capas + EQ + maestro guardados entre sesiones. */
data class CurrentMix(
    val layers: List<SoundLayer>,
    val eq: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val master: Float = 0.7f,
)

/**
 * Persistencia local en SharedPreferences como JSON (org.json, sin dependencias nuevas).
 * Aquí viven presets del usuario, diario y mezcla actual: nada sale del dispositivo
 * salvo el respaldo .silentia o el CSV que exporte el usuario.
 */
object Store {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("silentia_data", Context.MODE_PRIVATE)

    fun newId(): String = UUID.randomUUID().toString()

    // ---------- capas / presets ----------
    fun layerToJson(l: SoundLayer): JSONObject = JSONObject().apply {
        put("id", l.id); put("kind", l.kind.name); put("color", l.color); put("nature", l.nature)
        put("freq", l.freq.toDouble()); put("freq2", l.freq2.toDouble()); put("width", l.width.toDouble())
        put("pan", l.pan.toDouble()); put("volume", l.volume.toDouble())
        put("low", l.lowHz.toDouble()); put("high", l.highHz.toDouble()); put("enabled", l.enabled)
    }

    fun layerFromJson(o: JSONObject): SoundLayer? = runCatching {
        SoundLayer(
            id = o.optString("id").ifBlank { newId() },
            kind = runCatching { LayerKind.valueOf(o.optString("kind")) }.getOrDefault(LayerKind.NOISE),
            color = o.optInt("color", 1),
            nature = o.optInt("nature", 0),
            freq = o.optDouble("freq", 4000.0).toFloat(),
            freq2 = o.optDouble("freq2", 10.0).toFloat(),
            width = o.optDouble("width", 200.0).toFloat(),
            pan = o.optDouble("pan", 0.0).toFloat(),
            volume = o.optDouble("volume", 0.6).toFloat(),
            lowHz = o.optDouble("low", 18000.0).toFloat(),
            highHz = o.optDouble("high", 20.0).toFloat(),
            enabled = o.optBoolean("enabled", true),
        )
    }.getOrNull()

    fun layersToJson(layers: List<SoundLayer>): JSONArray = JSONArray().apply { layers.forEach { put(layerToJson(it)) } }

    fun layersFromJson(a: JSONArray?): List<SoundLayer> {
        if (a == null) return emptyList()
        val out = ArrayList<SoundLayer>()
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { layerFromJson(it) }?.let { out.add(it) }
        return out
    }

    fun presetToJson(p: Preset): JSONObject = JSONObject().apply {
        put("id", p.id); put("key", p.key); put("name", p.name ?: JSONObject.NULL)
        put("layers", layersToJson(p.layers))
        put("eq", JSONArray().apply { p.eq.forEach { put(it.toDouble()) } })
        put("master", p.master.toDouble())
    }

    fun presetFromJson(o: JSONObject): Preset? = runCatching {
        Preset(
            id = o.optString("id").ifBlank { newId() },
            key = o.optString("key", "user"),
            name = if (o.isNull("name")) null else o.optString("name").ifBlank { null },
            layers = layersFromJson(o.optJSONArray("layers")),
            eq = o.optJSONArray("eq")?.let { a -> List(5) { i -> a.optDouble(i, 0.0).toFloat() } } ?: listOf(0f, 0f, 0f, 0f, 0f),
            master = o.optDouble("master", 0.7).toFloat(),
        )
    }.getOrNull()

    fun loadUserPresets(ctx: Context): MutableList<Preset> {
        val a = runCatching { JSONArray(sp(ctx).getString("userPresets", "[]")) }.getOrDefault(JSONArray())
        val out = ArrayList<Preset>()
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { presetFromJson(it) }?.let { out.add(it) }
        return out
    }

    fun saveUserPresets(ctx: Context, list: List<Preset>) {
        val a = JSONArray().apply { list.forEach { put(presetToJson(it)) } }
        sp(ctx).edit().putString("userPresets", a.toString()).apply()
    }

    // ---------- diario ----------
    fun entryToJson(e: DiaryEntry): JSONObject = JSONObject().apply {
        put("id", e.id); put("date", e.dateMillis); put("vol", e.volume)
        put("ann", e.annoyance); put("sleep", e.sleep); put("note", e.note)
    }

    fun entryFromJson(o: JSONObject): DiaryEntry? = runCatching {
        DiaryEntry(
            id = o.optString("id").ifBlank { newId() },
            dateMillis = o.optLong("date", 0L),
            volume = o.optInt("vol", 0).coerceIn(0, 10),
            annoyance = o.optInt("ann", 0).coerceIn(0, 10),
            sleep = o.optInt("sleep", 0).coerceIn(0, 10),
            note = o.optString("note", ""),
        )
    }.getOrNull()

    fun loadDiary(ctx: Context): MutableList<DiaryEntry> {
        val a = runCatching { JSONArray(sp(ctx).getString("diary", "[]")) }.getOrDefault(JSONArray())
        val out = ArrayList<DiaryEntry>()
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { entryFromJson(it) }?.let { out.add(it) }
        return out.sortedByDescending { it.dateMillis }.toMutableList()
    }

    fun saveDiary(ctx: Context, list: List<DiaryEntry>) {
        val a = JSONArray().apply { list.forEach { put(entryToJson(it)) } }
        sp(ctx).edit().putString("diary", a.toString()).apply()
    }

    // ---------- mezcla actual ----------
    fun loadCurrent(ctx: Context): CurrentMix? {
        val s = sp(ctx).getString("current", null) ?: return null
        val o = runCatching { JSONObject(s) }.getOrNull() ?: return null
        return CurrentMix(
            layers = layersFromJson(o.optJSONArray("layers")),
            eq = o.optJSONArray("eq")?.let { a -> List(5) { i -> a.optDouble(i, 0.0).toFloat() } } ?: listOf(0f, 0f, 0f, 0f, 0f),
            master = o.optDouble("master", 0.7).toFloat(),
        )
    }

    fun saveCurrent(ctx: Context, mix: CurrentMix) {
        val o = JSONObject().apply {
            put("layers", layersToJson(mix.layers))
            put("eq", JSONArray().apply { mix.eq.forEach { put(it.toDouble()) } })
            put("master", mix.master.toDouble())
        }
        sp(ctx).edit().putString("current", o.toString()).apply()
    }

    /** CSV del diario para exportar/compartir (fechas ISO locales, notas entrecomilladas). */
    fun diaryCsv(entries: List<DiaryEntry>): String {
        val df = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val sb = StringBuilder("date,volume,annoyance,sleep,note\n")
        for (e in entries.sortedBy { it.dateMillis }) {
            sb.append(df.format(java.util.Date(e.dateMillis))).append(',')
                .append(e.volume).append(',').append(e.annoyance).append(',').append(e.sleep).append(',')
                .append('"').append(e.note.replace("\"", "\"\"")).append("\"\n")
        }
        return sb.toString()
    }
}
