package com.dskmusic.silentia.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/** Frecuencia de muestreo única de todo el motor (reproducción y render). */
const val SAMPLE_RATE = 44100

enum class LayerKind { NOISE, NOTCH, TONE, BINAURAL, ISOCHRONIC, AMNOISE, NATURE, DRONE, ZEN, RESET }

/**
 * Parámetros inmutables de una capa. La UI trabaja con copias ([copy]) en una lista de estado;
 * el motor lee la lista publicada en [SynthMixer.layers] (volátil), así nunca hay carreras.
 */
data class SoundLayer(
    val id: String,
    val kind: LayerKind,
    val color: Int = 1,          // NOISE: 0 blanco 1 rosa 2 marrón 3 azul 4 gris 5 verde · AMNOISE: 0 rosa 1 blanco 2 marrón
    val nature: Int = 0,         // NATURE: 0 lluvia 1 tormenta 2 olas 3 viento 4 arroyo 5 fuego 6 grillos
    val freq: Float = 4000f,     // tono/muesca/reseteo; portadora en binaural/isocrónico; raíz en drone/zen
    val freq2: Float = 10f,      // batido (binaural) o ritmo de modulación (isocrónico/AM)
    val width: Float = 200f,     // ancho de la muesca en Hz
    val pan: Float = 0f,         // -1 izquierda … 1 derecha
    val volume: Float = 0.7f,
    val lowHz: Float = 18000f,   // paso bajo (18000 ≈ desactivado)
    val highHz: Float = 20f,     // paso alto (20 ≈ desactivado)
    val enabled: Boolean = true,
)

/** Biquad RBJ con estado; los coeficientes se recalculan solo cuando cambian los parámetros. */
class Filter {
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f
    private var a1 = 0f; private var a2 = 0f
    private var x1 = 0f; private var x2 = 0f; private var y1 = 0f; private var y2 = 0f

    fun process(x: Float): Float {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }

    private fun norm(nb0: Float, nb1: Float, nb2: Float, na0: Float, na1: Float, na2: Float) {
        b0 = nb0 / na0; b1 = nb1 / na0; b2 = nb2 / na0; a1 = na1 / na0; a2 = na2 / na0
    }

    private fun base(freq: Float, q: Float): Pair<Float, Float> {
        val f = freq.coerceIn(10f, 20000f)
        val w = (2.0 * PI * f / SAMPLE_RATE).toFloat()
        val c = cos(w.toDouble()).toFloat()
        val alpha = (sin(w.toDouble()) / (2.0 * q)).toFloat()
        return c to alpha
    }

    fun lp(freq: Float, q: Float = 0.7071f) {
        val (c, a) = base(freq, q)
        norm((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + a, -2 * c, 1 - a)
    }

    fun hp(freq: Float, q: Float = 0.7071f) {
        val (c, a) = base(freq, q)
        // OJO: el término central del paso alto RBJ es -(1+cos), no -(1-cos): con el signo
        // cambiado el filtro se convierte en un integrador inestable (ganancia continua enorme).
        norm((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + a, -2 * c, 1 - a)
    }

    fun notch(freq: Float, q: Float) {
        val (c, a) = base(freq, q.coerceIn(0.4f, 40f))
        norm(1f, -2 * c, 1f, 1 + a, -2 * c, 1 - a)
    }

    fun peak(freq: Float, gainDb: Float, q: Float = 0.9f) {
        val (c, a) = base(freq, q)
        val bigA = 10f.pow(gainDb.coerceIn(-15f, 15f) / 40f)
        norm(1 + a * bigA, -2 * c, 1 - a * bigA, 1 + a / bigA, -2 * c, 1 - a / bigA)
    }

    fun bp(freq: Float, q: Float = 0.8f) {
        val (c, a) = base(freq, q)
        val w = (2.0 * PI * freq.coerceIn(10f, 20000f) / SAMPLE_RATE)
        val s = (sin(w) / 2).toFloat()
        norm(s, 0f, -s, 1 + a, -2 * c, 1 - a)
    }
}

/**
 * Generador procedural por capa: estado de filtrado del ruido, osciladores y autómatas de
 * naturaleza/reseteo. Se usa en un único hilo (reproducción o render, nunca ambos a la vez
 * sobre el mismo mezclador), por eso no hace falta sincronizar nada dentro.
 */
class Generator(seed: Long) {
    private val rng = java.util.Random(seed)
    private var sampleCount = 0L

    // Ruido rosa (Paul Kellet) y marrón.
    private var pk0 = 0f; private var pk1 = 0f; private var pk2 = 0f; private var pk3 = 0f; private var pk4 = 0f; private var pk5 = 0f
    private var brownLast = 0f
    private var prevWhite = 0f
    private val greyHp = Filter().apply { hp(250f) }
    private val greyLp = Filter().apply { lp(9000f) }
    private val greenBp = Filter().apply { bp(800f, 0.7f) }

    // Osciladores y modulación.
    private var ph1 = 0.0; private var ph2 = 0.0; private var phMod = 0.0
    private var isoGate = 0f

    // Muesca y filtros por capa (L/R).
    private val notch = Filter()
    private var lastNotchF = -1f; private var lastNotchQ = -1f
    private val lpL = Filter(); private val lpR = Filter()
    private val hpL = Filter(); private val hpR = Filter()
    private var lastLow = -1f; private var lastHigh = -1f

    // Suavizado de volumen/pan para que mover deslizadores no haga clics.
    private var smVol = 0f; private var smPan = 0f; private var smInit = false

    // Naturaleza.
    private var swellPh = rng.nextDouble() * 6.28
    private var dropCountdown = 0L; private var dropPh = 0.0; private var dropFreq = 1800f; private var dropRemain = 0L; private var dropAge = 0L
    private var thunderCountdown = (SAMPLE_RATE * 6).toLong(); private var thunderPh = 0.0; private var thunderRemain = 0L
    private var crackleRemain = 0L; private var crackleEnv = 0f
    private var windCounter = 0
    private val windBp = Filter().apply { bp(600f) }
    private var rainLp = 0f; private var wavesLp = 0f; private var streamHp = 0f; private var fireLp = 0f
    private var cricketEnv = 0f

    // Drone: parciales raíz, quinta, octava, octava desafinada cálida y quinta aguda.
    private val dronePh = DoubleArray(5)
    private val droneRatios = floatArrayOf(1f, 1.5f, 2f, 2.003f, 3.01f)

    // Zen: nota de escala pentatónica que cambia al azar con portamento.
    private var zenFreq = 220f; private var zenTarget = 220f; private var zenCountdown = SAMPLE_RATE.toLong(); private var zenPh = 0.0; private var zenEnv = 0f
    private val zenScale = floatArrayOf(1f, 9f / 8f, 5f / 4f, 3f / 2f, 5f / 3f, 2f, 9f / 4f, 5f / 2f, 3f)

    // Reajuste coordinado: ráfagas cortas en frecuencias cercanas a la del perfil, en orden barajado.
    private val resetFactors = floatArrayOf(0.85f, 0.92f, 1f, 1.08f, 1.16f)
    private var resetOrder = intArrayOf(0, 1, 2, 3, 4)
    private var resetIdx = 0
    private var resetOn = false
    private var resetTimer = 0L
    private var resetFreq = 4000f
    private var resetPh = 0.0
    private var resetPos = 0L

    private fun white(): Float = rng.nextFloat() * 2f - 1f

    private fun pink(w: Float): Float {
        pk0 = 0.99886f * pk0 + w * 0.0555179f
        pk1 = 0.99332f * pk1 + w * 0.0750759f
        pk2 = 0.96900f * pk2 + w * 0.1538520f
        pk3 = 0.86650f * pk3 + w * 0.3104856f
        pk4 = 0.55000f * pk4 + w * 0.6495147f
        pk5 = -0.7616f * pk5 - w * 0.4162194f
        return (pk0 + pk1 + pk2 + pk3 + pk4 + pk5 + w * 0.5362f) * 0.35f
    }

    /** Ruido de color 0 blanco, 1 rosa, 2 marrón, 3 azul, 4 gris, 5 verde. Todo sale como mono. */
    private fun noiseColor(idx: Int): Float {
        val w = white()
        return when (idx.coerceIn(0, 5)) {
            0 -> w * 0.35f
            1 -> pink(w)
            2 -> { brownLast = (brownLast + 0.02f * w) / 1.02f; brownLast * 3.2f }
            3 -> { val b = (w - prevWhite) * 0.28f; prevWhite = w; b }
            4 -> greyLp.process(greyHp.process(w)) * 0.45f
            else -> greenBp.process(w) * 1.5f
        }
    }

    private fun droplet(gain: Float, freqMin: Float, freqMax: Float, gapMaxSec: Float): Float {
        if (--dropCountdown <= 0) {
            dropCountdown = (SAMPLE_RATE * (0.04f + rng.nextFloat() * gapMaxSec)).toLong()
            dropFreq = freqMin + rng.nextFloat() * (freqMax - freqMin)
            dropRemain = (SAMPLE_RATE * 0.035f).toLong()
            dropPh = 0.0
            dropAge = 0L
        }
        if (dropRemain <= 0) return 0f
        dropRemain--
        dropAge++
        dropPh += 2.0 * PI * dropFreq / SAMPLE_RATE
        val env = dropRemain / (SAMPLE_RATE * 0.035f)
        // ataque suave de 4 ms: sin él el primer paso del seno suena a clic
        val attack = (dropAge.toFloat() / (SAMPLE_RATE * 0.004f)).coerceAtMost(1f)
        return (sin(dropPh) * env * attack * gain).toFloat()
    }

    /** Sonidos de naturaleza sintetizados (mono). 0 lluvia 1 tormenta 2 olas 3 viento 4 arroyo 5 fuego 6 grillos. */
    private fun natureSample(type: Int): Float {
        return when (type.coerceIn(0, 6)) {
            0 -> { // lluvia: rosa brillante con gotitas
                val p = pink(white())
                rainLp += 0.35f * (p - rainLp)
                rainLp * 0.8f + droplet(0.22f, 1100f, 2900f, 0.35f)
            }
            1 -> { // tormenta: marrón con oleaje lento y truenos lejanos ocasionales
                swellPh += 2.0 * PI * 0.05 / SAMPLE_RATE
                var v = noiseColor(2) * (0.7f + 0.3f * sin(swellPh).toFloat())
                if (--thunderCountdown <= 0) {
                    thunderCountdown = (SAMPLE_RATE * (7f + rng.nextFloat() * 18f)).toLong()
                    thunderRemain = (SAMPLE_RATE * 3f).toLong()
                    thunderPh = 0.0
                }
                if (thunderRemain > 0) {
                    thunderRemain--
                    val left = thunderRemain / (SAMPLE_RATE * 3f)
                    thunderPh += 2.0 * PI * (55f + 80f * left) / SAMPLE_RATE
                    v += (sin(thunderPh) * left * left * 0.55f).toFloat()
                }
                v * 0.9f
            }
            2 -> { // olas: rosa cuyo brillo y volumen respiran en oleadas
                swellPh += 2.0 * PI * 0.07 / SAMPLE_RATE
                val a = 0.02f + 0.28f * (0.5f + 0.5f * sin(swellPh).toFloat())
                wavesLp += a * (pink(white()) - wavesLp)
                wavesLp * (0.45f + 0.55f * (0.5f + 0.5f * sin(swellPh * 0.63 + 1.7).toFloat())) * 1.6f
            }
            3 -> { // viento: blanco en banda móvil lenta
                if (++windCounter >= 512) {
                    windCounter = 0
                    val t = sampleCount / SAMPLE_RATE.toFloat()
                    val c = 520f + 340f * sin((t * 0.05f * 2f * PI.toFloat())).toFloat() + 180f * sin((t * 0.13f * 2f * PI.toFloat())).toFloat()
                    windBp.bp(c.coerceIn(220f, 1400f), 0.6f)
                }
                val gust = 0.5f + 0.5f * sin((sampleCount / SAMPLE_RATE.toFloat() * 0.03f * 2f * PI.toFloat()))
                windBp.process(white()) * (0.35f + 0.65f * gust) * 1.6f
            }
            4 -> { // arroyo: rosa con agudos y chispas de agua frecuentes y quedas
                val p = pink(white())
                streamHp += 0.08f * (p - streamHp)
                (p - streamHp) * -0.9f + droplet(0.12f, 1800f, 3800f, 0.12f)
            }
            5 -> { // fuego: marrón grave con crujidos aleatorios
                val b = noiseColor(2)
                fireLp += 0.08f * (b - fireLp)
                var v = fireLp * 0.9f
                if (rng.nextFloat() < 0.0006f) {
                    crackleRemain = (SAMPLE_RATE * (0.004f + rng.nextFloat() * 0.03f)).toLong()
                    crackleEnv = 0.6f + rng.nextFloat() * 0.4f
                }
                if (crackleRemain > 0) {
                    crackleRemain--
                    crackleEnv *= 0.94f
                    v += white() * crackleEnv * 0.45f
                }
                v
            }
            else -> { // grillos: pulsos agudos en chirridos con pausas
                val t = sampleCount / SAMPLE_RATE.toFloat()
                val active = (t % 2.3f) < 1.35f
                val pulse = ((t * 17f) % 1f) < 0.55f
                val target = if (active && pulse) 1f else 0f
                cricketEnv += 0.06f * (target - cricketEnv)
                ph1 += 2.0 * PI * 4300.0 / SAMPLE_RATE
                ((sin(ph1) * 0.20f + sin(ph1 * 2.0) * 0.05f) * cricketEnv).toFloat()
            }
        }
    }

    /** Siguiente muestra de la capa en [dst] (estéreo entrelazado, 2 valores), con pan y filtros aplicados. */
    fun next(p: SoundLayer, dst: FloatArray) {
        sampleCount++
        val volTarget = if (p.enabled) p.volume.coerceIn(0f, 1.5f) else 0f
        if (!smInit) { smVol = volTarget; smPan = p.pan.coerceIn(-1f, 1f); smInit = true }
        smVol += (volTarget - smVol) * 0.015f
        smPan += (p.pan.coerceIn(-1f, 1f) - smPan) * 0.015f
        var l = 0f; var r = 0f
        when (p.kind) {
            LayerKind.NOISE -> { val m = noiseColor(p.color); l = m; r = m }
            LayerKind.AMNOISE -> {
                val src = when (p.color.coerceIn(0, 2)) { 0 -> 1; 1 -> 0; else -> 2 }
                val m = noiseColor(src)
                phMod += 2.0 * PI * p.freq2.coerceIn(0.05f, 40f) / SAMPLE_RATE
                if (phMod > 2.0 * PI) phMod -= 2.0 * PI
                val g = 0.22f + 0.78f * (0.5f + 0.5f * sin(phMod).toFloat())
                l = m * g; r = m * g
            }
            LayerKind.NOTCH -> {
                val q = (p.freq / p.width.coerceAtLeast(20f)).coerceIn(0.4f, 40f)
                if (abs(p.freq - lastNotchF) > 0.5f || abs(q - lastNotchQ) > 0.01f) {
                    notch.notch(p.freq, q); lastNotchF = p.freq; lastNotchQ = q
                }
                val y = notch.process(noiseColor(1)); l = y; r = y
            }
            LayerKind.TONE -> {
                ph1 += 2.0 * PI * p.freq.coerceIn(20f, 18000f) / SAMPLE_RATE
                if (ph1 > 2.0 * PI) ph1 -= 2.0 * PI
                val v = sin(ph1).toFloat() * 0.7f; l = v; r = v
            }
            LayerKind.BINAURAL -> {
                val carrier = p.freq.coerceIn(40f, 2000f)
                ph1 += 2.0 * PI * carrier / SAMPLE_RATE
                ph2 += 2.0 * PI * (carrier + p.freq2.coerceIn(0.5f, 40f)) / SAMPLE_RATE
                if (ph1 > 2.0 * PI) ph1 -= 2.0 * PI
                if (ph2 > 2.0 * PI) ph2 -= 2.0 * PI
                l = sin(ph1).toFloat() * 0.6f; r = sin(ph2).toFloat() * 0.6f
            }
            LayerKind.ISOCHRONIC -> {
                ph1 += 2.0 * PI * p.freq.coerceIn(40f, 2000f) / SAMPLE_RATE
                phMod += 2.0 * PI * p.freq2.coerceIn(0.5f, 40f) / SAMPLE_RATE
                if (ph1 > 2.0 * PI) ph1 -= 2.0 * PI
                if (phMod > 2.0 * PI) phMod -= 2.0 * PI
                val raw = if (sin(phMod) > 0) 1f else 0f
                isoGate += (raw - isoGate) * 0.06f
                val v = sin(ph1).toFloat() * (0.06f + 0.8f * isoGate); l = v; r = v
            }
            LayerKind.NATURE -> { val m = natureSample(p.nature); l = m; r = m }
            LayerKind.DRONE -> {
                phMod += 2.0 * PI * 0.07 / SAMPLE_RATE
                if (phMod > 2.0 * PI) phMod -= 2.0 * PI
                val gains = floatArrayOf(0.42f, 0.24f, 0.18f, 0.10f, 0.07f)
                var sum = 0f
                for (i in 0..4) {
                    dronePh[i] += 2.0 * PI * p.freq.coerceIn(30f, 1000f) * droneRatios[i] / SAMPLE_RATE
                    if (dronePh[i] > 2.0 * PI) dronePh[i] -= 2.0 * PI
                    sum += sin(dronePh[i]).toFloat() * gains[i]
                }
                val v = sum * (0.85f + 0.15f * sin(phMod).toFloat()); l = v; r = v
            }
            LayerKind.ZEN -> {
                if (--zenCountdown <= 0) {
                    zenCountdown = (SAMPLE_RATE * (1.4f + rng.nextFloat() * 2.6f)).toLong()
                    zenTarget = p.freq.coerceIn(80f, 1000f) * zenScale[rng.nextInt(zenScale.size)]
                }
                zenFreq += (zenTarget - zenFreq) * 0.0008f
                val ending = zenCountdown < SAMPLE_RATE * 0.35f
                zenEnv += ((if (ending) 0.18f else 0.85f) - zenEnv) * 0.0015f
                zenPh += 2.0 * PI * zenFreq / SAMPLE_RATE
                ph2 += 2.0 * PI * p.freq.coerceIn(80f, 1000f) / SAMPLE_RATE
                if (zenPh > 2.0 * PI) zenPh -= 2.0 * PI
                if (ph2 > 2.0 * PI) ph2 -= 2.0 * PI
                val v = ((sin(zenPh) + 0.35f * sin(zenPh * 2.0)).toFloat() * zenEnv * 0.4f) + sin(ph2).toFloat() * 0.12f
                l = v; r = v
            }
            LayerKind.RESET -> {
                if (--resetTimer <= 0) {
                    if (resetOn) {
                        resetOn = false; resetTimer = (SAMPLE_RATE * 0.18f).toLong()
                    } else {
                        resetOn = true; resetTimer = (SAMPLE_RATE * 0.12f).toLong(); resetPos = 0
                        if (resetIdx >= resetOrder.size) {
                            for (i in resetOrder.lastIndex downTo 1) {
                                val j = rng.nextInt(i + 1)
                                val t = resetOrder[i]; resetOrder[i] = resetOrder[j]; resetOrder[j] = t
                            }
                            resetIdx = 0
                        }
                        resetFreq = p.freq.coerceIn(200f, 16000f) * resetFactors[resetOrder[resetIdx++]]
                    }
                }
                var v = 0f
                if (resetOn) {
                    resetPos++
                    resetPh += 2.0 * PI * resetFreq / SAMPLE_RATE
                    if (resetPh > 2.0 * PI) resetPh -= 2.0 * PI
                    val frac = (resetPos / (SAMPLE_RATE * 0.12f)).coerceIn(0f, 1f)
                    v = (sin(resetPh) * sin(PI * frac.toDouble()) * 0.65).toFloat()
                }
                l = v; r = v
            }
        }
        if (abs(p.lowHz - lastLow) > 0.5f) { lpL.lp(p.lowHz); lpR.lp(p.lowHz); lastLow = p.lowHz }
        if (abs(p.highHz - lastHigh) > 0.5f) { hpL.hp(p.highHz); hpR.hp(p.highHz); lastHigh = p.highHz }
        l = lpL.process(hpL.process(l))
        r = lpR.process(hpR.process(r))
        val ang = (smPan + 1f) * (PI.toFloat() / 4f)
        dst[0] = l * cos(ang.toDouble()).toFloat() * smVol
        dst[1] = r * sin(ang.toDouble()).toFloat() * smVol
    }
}

/**
 * Mezclador: suma las capas con el volumen maestro suavizado, aplica la EQ de 5 bandas y un
 * limitador suave con techo de seguridad. Lo llama un solo hilo a la vez (reproducción o render).
 */
class SynthMixer {
    @Volatile var layers: List<SoundLayer> = emptyList()
    @Volatile var eqGains: FloatArray = FloatArray(5)   // dB en 60, 250, 1k, 4k, 10k
    @Volatile var masterTarget: Float = 0.7f
    @Volatile var breathLevel: Float = 1f               // multiplicador de la respiración sincronizada
    @Volatile var ceiling: Float = 0.85f                // techo del limitador (calibración)
    @Volatile var ducked: Boolean = false               // otra app pide paso: baja el volumen

    private val gens = HashMap<String, Generator>()
    private var cachedSnapshot: List<SoundLayer>? = null
    private var cachedGens: List<Generator> = emptyList()
    private val scratch = FloatArray(2)
    private val eqL = Array(5) { Filter() }
    private val eqR = Array(5) { Filter() }
    private var eqApplied = FloatArray(5) { Float.NaN }
    private var masterSm = 0f
    private var posFrames = 0L

    fun reset() {
        gens.clear()
        cachedSnapshot = null
        cachedGens = emptyList()
        posFrames = 0L
        masterSm = 0f
        eqApplied = FloatArray(5) { Float.NaN }
    }

    private fun ensureEq() {
        val g = eqGains
        if (g.size != 5 || g.contentEquals(eqApplied)) return
        val bands = floatArrayOf(60f, 250f, 1000f, 4000f, 10000f)
        for (i in 0..4) { eqL[i].peak(bands[i], g[i]); eqR[i].peak(bands[i], g[i]) }
        eqApplied = g.copyOf()
    }

    private fun limit(x: Float, start: Float, range: Float): Float {
        val ax = abs(x)
        if (ax <= start) return x
        val y = start + range * tanh(((ax - start) / range).toDouble()).toFloat()
        return if (x < 0) -y else y
    }

    /**
     * Rellena [dst] (estéreo entrelazado) con [frames] muestras.
     * Fundidos por posición absoluta: entrada suave al empezar y salida al acercarse a [totalFrames] (0 = sin fin).
     */
    fun render(frames: Int, dst: FloatArray, fadeInFrames: Long, fadeOutFrames: Long, totalFrames: Long) {
        ensureEq()
        val snapshot = layers
        val hasEq = eqApplied.any { abs(it) > 0.01f }
        // La lista de generadores se reutiliza mientras sea la misma lista de capas (sin alocar por bloque).
        val gl: List<Generator> = if (snapshot === cachedSnapshot) {
            cachedGens
        } else {
            val built = ArrayList<Generator>(snapshot.size)
            for (layer in snapshot) {
                val key = layer.id + "|" + layer.kind.name
                built.add(gens.getOrPut(key) { Generator(987654321L + layer.id.hashCode() * 31L + layer.kind.ordinal.toLong()) })
            }
            cachedSnapshot = snapshot
            cachedGens = built
            built
        }
        val ceil = ceiling.coerceIn(0.05f, 0.98f)
        val limStart = ceil * 0.8f
        val limRange = (ceil * 0.2f).coerceAtLeast(0.001f)
        var i = 0
        while (i < frames) {
            var sumL = 0f; var sumR = 0f
            for (j in snapshot.indices) {
                gl[j].next(snapshot[j], scratch)
                sumL += scratch[0]; sumR += scratch[1]
            }
            masterSm += (masterTarget.coerceIn(0f, 1.5f) - masterSm) * 0.004f
            var fade = 1f
            if (fadeInFrames > 0) fade = minOf(fade, (posFrames.toFloat() / fadeInFrames).coerceIn(0f, 1f))
            if (totalFrames > 0 && fadeOutFrames > 0) {
                val rem = (totalFrames - posFrames).toFloat()
                if (rem < fadeOutFrames) fade = minOf(fade, (rem / fadeOutFrames).coerceIn(0f, 1f))
            }
            var gain = masterSm * breathLevel.coerceIn(0f, 1.5f) * fade
            if (ducked) gain *= 0.35f
            var l = sumL * gain; var r = sumR * gain
            if (hasEq) for (k in 0..4) { l = eqL[k].process(l); r = eqR[k].process(r) }
            dst[i * 2] = limit(l, limStart, limRange)
            dst[i * 2 + 1] = limit(r, limStart, limRange)
            posFrames++
            i++
        }
    }

    /** ¿Debe salir el aviso de volumen alto? Lo consulta el servicio según el volumen maestro. */
    fun highVolumeRisk(): Boolean = masterTarget > 0.8f
}

