package com.dskmusic.silentia.audio

import java.util.UUID

/** Un preset de fábrica ([key] conocida, nombre en recursos) o del usuario ([name] libre). */
data class Preset(
    val id: String,
    val key: String,
    val name: String? = null,
    val layers: List<SoundLayer>,
    val eq: List<Float> = listOf(0f, 0f, 0f, 0f, 0f),
    val master: Float = 0.7f,
)

/** Valores sensatos al añadir una capa nueva de cada tipo. */
object LayerDefaults {
    fun create(kind: LayerKind, profileFreq: Float, notchWidth: Float = 200f): SoundLayer {
        val id = UUID.randomUUID().toString()
        val f = profileFreq.takeIf { it > 0f } ?: 4000f
        return when (kind) {
            LayerKind.NOISE -> SoundLayer(id, kind, color = 1, volume = 0.6f)
            LayerKind.NOTCH -> SoundLayer(id, kind, freq = f, width = notchWidth, volume = 0.55f)
            LayerKind.TONE -> SoundLayer(id, kind, freq = f, volume = 0.5f)
            LayerKind.BINAURAL -> SoundLayer(id, kind, freq = 200f, freq2 = 10f, volume = 0.5f)
            LayerKind.ISOCHRONIC -> SoundLayer(id, kind, freq = 200f, freq2 = 10f, volume = 0.5f)
            LayerKind.AMNOISE -> SoundLayer(id, kind, color = 0, freq2 = 0.8f, volume = 0.55f)
            LayerKind.NATURE -> SoundLayer(id, kind, nature = 0, volume = 0.6f)
            LayerKind.DRONE -> SoundLayer(id, kind, freq = 110f, volume = 0.5f)
            LayerKind.ZEN -> SoundLayer(id, kind, freq = 220f, volume = 0.5f)
            LayerKind.RESET -> SoundLayer(id, kind, freq = f, volume = 0.5f)
        }
    }
}

/** Presets de fábrica: se construyen en cada arranque con la frecuencia del perfil ya resuelta. */
object FactoryPresets {
    private fun l(id: String, kind: LayerKind, color: Int = 1, nature: Int = 0, freq: Float = 4000f, freq2: Float = 10f, width: Float = 200f, volume: Float = 0.6f, lowHz: Float = 18000f) =
        SoundLayer(id, kind, color = color, nature = nature, freq = freq, freq2 = freq2, width = width, volume = volume, lowHz = lowHz)

    fun all(profileFreq: Float): List<Preset> {
        val f = profileFreq.takeIf { it > 0f } ?: 4000f
        return listOf(
            Preset("factory-sleep", "sleep", layers = listOf(
                l("fs1", LayerKind.NOISE, color = 1, volume = 0.5f, lowHz = 4000f),
                l("fs2", LayerKind.NATURE, nature = 2, volume = 0.35f),
                l("fs3", LayerKind.DRONE, freq = 110f, volume = 0.25f),
            ), eq = listOf(-2f, 0f, 0f, -2f, -4f), master = 0.55f),
            Preset("factory-focus", "focus", layers = listOf(
                l("ff1", LayerKind.NOISE, color = 1, volume = 0.45f),
                l("ff2", LayerKind.ZEN, freq = 220f, volume = 0.3f),
            ), master = 0.6f),
            Preset("factory-relax", "relax", layers = listOf(
                l("fr1", LayerKind.NATURE, nature = 0, volume = 0.6f),
                l("fr2", LayerKind.ZEN, freq = 220f, volume = 0.25f),
            ), master = 0.6f),
            Preset("factory-mask-day", "mask_day", layers = listOf(
                l("fm1", LayerKind.NOISE, color = 1, volume = 0.55f),
                l("fm2", LayerKind.NOTCH, freq = f, width = 300f, volume = 0.5f),
                l("fm3", LayerKind.NOISE, color = 2, volume = 0.3f, lowHz = 1200f),
            ), eq = listOf(0f, 0f, 0f, 1f, 2f), master = 0.65f),
            Preset("factory-mask-night", "mask_night", layers = listOf(
                l("fn1", LayerKind.NOISE, color = 1, volume = 0.5f, lowHz = 2500f),
                l("fn2", LayerKind.NATURE, nature = 2, volume = 0.4f),
                l("fn3", LayerKind.DRONE, freq = 110f, volume = 0.2f),
            ), eq = listOf(-1f, 0f, 0f, -2f, -3f), master = 0.45f),
            Preset("factory-rain", "rain", layers = listOf(
                l("fra1", LayerKind.NATURE, nature = 0, volume = 0.7f),
                l("fra2", LayerKind.NATURE, nature = 4, volume = 0.35f),
            ), master = 0.6f),
            Preset("factory-waves", "waves", layers = listOf(
                l("fw1", LayerKind.NATURE, nature = 2, volume = 0.7f),
                l("fw2", LayerKind.NATURE, nature = 3, volume = 0.25f),
            ), master = 0.6f),
        )
    }
}
