package com.dskmusic.silentia.data

import android.content.Context
import com.dskmusic.silentia.BuildConfig
import com.dskmusic.silentia.audio.Preset
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Copia de seguridad `.silentia`: un ZIP con `manifest.json`, `settings.json` (ajustes tipados)
 * y `data.json` (presets del usuario, diario y mezcla actual). No va cifrado.
 * Al importar se suma: lo que ya existe (mismo id) se conserva intacto.
 */
object Backup {
    const val EXT = "silentia"
    private const val FORMAT = 1
    private val idRe = Regex("[A-Za-z0-9_-]{1,80}")
    /** Ajustes que no se copian entre móviles (el tutorial se repite; el permiso ya se pidió). */
    private val skipKeys = setOf("tutorialDone", "notifAsked", "sessions", "playedMin")

    class Result(val added: Int, val skipped: Int, val settings: Boolean)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("silentia", Context.MODE_PRIVATE)

    fun export(ctx: Context, out: OutputStream, onProgress: (Float) -> Unit = {}) {
        val data = JSONObject().apply {
            put("userPresets", JSONArray().apply { Store.loadUserPresets(ctx).forEach { put(Store.presetToJson(it)) } })
            put("diary", JSONArray().apply { Store.loadDiary(ctx).forEach { put(Store.entryToJson(it)) } })
            val cur = Store.loadCurrent(ctx)
            if (cur != null) put("current", JSONObject().apply {
                put("layers", Store.layersToJson(cur.layers))
                put("eq", JSONArray().apply { cur.eq.forEach { put(it.toDouble()) } })
                put("master", cur.master.toDouble())
            }) else put("current", JSONObject.NULL)
        }
        ZipOutputStream(out.buffered()).use { z ->
            fun text(name: String, s: String) { z.putNextEntry(ZipEntry(name)); z.write(s.toByteArray()); z.closeEntry() }
            text("manifest.json", JSONObject().apply {
                put("app", "silentia"); put("format", FORMAT)
                put("version", BuildConfig.VERSION_NAME); put("created", System.currentTimeMillis())
            }.toString())
            text("settings.json", settingsJson(ctx).toString())
            text("data.json", data.toString())
            onProgress(1f)
        }
    }

    private fun settingsJson(ctx: Context): JSONObject {
        val o = JSONObject()
        for ((k, v) in prefs(ctx).all) {
            if (k in skipKeys) continue
            val wrap = JSONObject()
            when (v) {
                is Boolean -> { wrap.put("t", "b"); wrap.put("v", v) }
                is Int -> { wrap.put("t", "i"); wrap.put("v", v) }
                is Long -> { wrap.put("t", "l"); wrap.put("v", v) }
                is Float -> { wrap.put("t", "f"); wrap.put("v", v.toDouble()) }
                is String -> { wrap.put("t", "s"); wrap.put("v", v) }
                is Set<*> -> {
                    wrap.put("t", "ss")
                    wrap.put("v", JSONArray().apply { v.filterIsInstance<String>().forEach { put(it) } })
                }
                else -> continue
            }
            o.put(k, wrap)
        }
        return o
    }

    /** Importa sumando. Con [withSettings] restaura también ajustes y mezcla actual (la UI reinicia la actividad). */
    fun import(ctx: Context, input: InputStream, withSettings: Boolean): Result {
        var added = 0; var skipped = 0; var settings = false; var checked = false
        var dataText: String? = null
        ZipInputStream(input.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name
                if (e.isDirectory || name.contains("..") || name.startsWith("/") || name.contains("\\")) continue
                if (name == "manifest.json") {
                    val m = runCatching { JSONObject(z.readBytes().decodeToString()) }.getOrNull()
                    if (m?.optString("app") != "silentia") error("not a Silentia backup")
                    checked = true; continue
                }
                if (!checked) error("not a Silentia backup")
                when (name) {
                    "settings.json" -> {
                        val text = z.readBytes().decodeToString()
                        if (withSettings) { applySettings(ctx, text); settings = true }
                    }
                    "data.json" -> dataText = z.readBytes().decodeToString()
                }
            }
        }
        if (!checked) error("not a Silentia backup")
        dataText?.let { text ->
            val data = runCatching { JSONObject(text) }.getOrNull() ?: return Result(added, skipped, settings)
            // Presets del usuario: se suman por id.
            val presets = Store.loadUserPresets(ctx)
            val presetIds = presets.map { it.id }.toMutableSet()
            val newPresets = ArrayList<Preset>()
            val pa = data.optJSONArray("userPresets")
            if (pa != null) for (i in 0 until pa.length()) {
                val p = pa.optJSONObject(i)?.let { Store.presetFromJson(it) } ?: continue
                if (!idRe.matches(p.id)) continue
                if (p.id in presetIds) { skipped++ } else { newPresets.add(p); presetIds.add(p.id); added++ }
            }
            if (newPresets.isNotEmpty()) Store.saveUserPresets(ctx, presets + newPresets)
            // Diario: igual, por id.
            val diary = Store.loadDiary(ctx)
            val diaryIds = diary.map { it.id }.toMutableSet()
            val newEntries = ArrayList<DiaryEntry>()
            val da = data.optJSONArray("diary")
            if (da != null) for (i in 0 until da.length()) {
                val e = da.optJSONObject(i)?.let { Store.entryFromJson(it) } ?: continue
                if (!idRe.matches(e.id)) continue
                if (e.id in diaryIds) { skipped++ } else { newEntries.add(e); diaryIds.add(e.id); added++ }
            }
            if (newEntries.isNotEmpty()) Store.saveDiary(ctx, (diary + newEntries).sortedByDescending { it.dateMillis })
            // Mezcla actual solo si se restauran ajustes.
            if (withSettings && !data.isNull("current")) {
                val c = data.optJSONObject("current")
                if (c != null) {
                    Store.saveCurrent(ctx, CurrentMix(
                        layers = Store.layersFromJson(c.optJSONArray("layers")),
                        eq = c.optJSONArray("eq")?.let { a -> List(5) { i -> a.optDouble(i, 0.0).toFloat() } } ?: listOf(0f, 0f, 0f, 0f, 0f),
                        master = c.optDouble("master", 0.7).toFloat(),
                    ))
                }
            }
        }
        return Result(added, skipped, settings)
    }

    private fun applySettings(ctx: Context, text: String) {
        val o = JSONObject(text)
        val ed = prefs(ctx).edit()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k in skipKeys) continue
            val wrap = o.optJSONObject(k) ?: continue
            when (wrap.optString("t")) {
                "b" -> ed.putBoolean(k, wrap.optBoolean("v"))
                "i" -> ed.putInt(k, wrap.optInt("v"))
                "l" -> ed.putLong(k, wrap.optLong("v"))
                "f" -> ed.putFloat(k, wrap.optDouble("v").toFloat())
                "s" -> ed.putString(k, wrap.optString("v"))
                "ss" -> {
                    val a = wrap.optJSONArray("v") ?: JSONArray()
                    ed.putStringSet(k, (0 until a.length()).map { a.optString(it) }.toSet())
                }
            }
        }
        ed.apply()
    }
}
