package com.dskmusic.silentia.audio

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ExportCancelled : Exception()

/**
 * Renderizado sin conexión de la mezcla actual.
 *
 * Se sintetiza primero a un WAV temporal (con fundidos o con el cruce de bucle ya aplicado) y,
 * si el formato es M4A, se codifica ese WAV con MediaCodec (AAC). MP3/OGG no se ofrecen: no hay
 * un codificador nativo sin conexión fiable en Android y nombrar un AAC como .mp3 sería un fraude.
 */
object Exporter {
    const val FORMAT_WAV = "wav"
    const val FORMAT_M4A = "m4a"
    val DURATIONS_MIN = listOf(1, 5, 10, 20, 30, 60, 120, 240, 480)

    fun estimateBytes(format: String, minutes: Int, bitrateKbps: Int): Long {
        val sec = minutes * 60L
        return if (format == FORMAT_WAV) sec * SAMPLE_RATE * 4L else sec * bitrateKbps * 1000L / 8L
    }

    fun freeBytes(dir: File): Long = runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(0L)

    fun humanSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024) return String.format(java.util.Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024) return String.format(java.util.Locale.US, "%.1f MB", mb)
        return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun sanitizeName(name: String): String {
        val s = name.trim().replace(Regex("[^\\p{L}\\p{N} _-]"), "-").trim(' ', '-', '_')
        return (s.ifBlank { "Silentia-mezcla" }).take(60)
    }

    class Result(val file: File, val format: String, val displayName: String)

    private fun wavHeader(frames: Long): ByteArray {
        val dataSize = frames * 4
        val bb = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray(Charsets.US_ASCII))
        bb.putInt((36 + dataSize).toInt())
        bb.put("WAVE".toByteArray(Charsets.US_ASCII))
        bb.put("fmt ".toByteArray(Charsets.US_ASCII))
        bb.putInt(16); bb.putShort(1); bb.putShort(2)
        bb.putInt(SAMPLE_RATE); bb.putInt(SAMPLE_RATE * 4); bb.putShort(4); bb.putShort(16)
        bb.put("data".toByteArray(Charsets.US_ASCII))
        bb.putInt(dataSize.toInt())
        return bb.array()
    }

    /** Escribe PCM16 en un WAV con cabecera diferida (se reescribe al cerrar con el tamaño real). */
    private class WavWriter(file: File) {
        private val raf = RandomAccessFile(file, "rw")
        private val bytes = ByteArray(4096 * 4)
        private val bb: ByteBuffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var frames = 0L; private set

        init {
            raf.setLength(0)
            raf.write(ByteArray(44))
        }

        fun write(shorts: ShortArray, count: Int) {
            bb.clear()
            for (i in 0 until count) bb.putShort(shorts[i])
            raf.write(bytes, 0, bb.position())
            frames += count / 2
        }

        fun finish() {
            raf.seek(0)
            raf.write(wavHeader(frames))
            raf.close()
        }

        fun abort() = runCatching { raf.close() }
    }

    /** Cruce de bucle: mezcla el final con el principio y trunca el extra (archivo sin corte al repetirse). */
    private fun applyLoopCrossfade(file: File, totalFrames: Long, loopFrames: Long) {
        val raf = RandomAccessFile(file, "rw")
        try {
            val head = ByteArray((loopFrames * 4).toInt())
            val tail = ByteArray((loopFrames * 4).toInt())
            raf.seek(44); raf.readFully(head)
            raf.seek(44 + totalFrames * 4); raf.readFully(tail)
            val hb = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)
            val tb = ByteBuffer.wrap(tail).order(ByteOrder.LITTLE_ENDIAN)
            val out = ByteBuffer.allocate(head.size).order(ByteOrder.LITTLE_ENDIAN)
            val n = loopFrames.toInt()
            for (i in 0 until n) {
                val g = (i + 0.5f) / loopFrames
                val ang = g * (Math.PI / 2).toFloat()
                val cl = kotlin.math.cos(ang.toDouble()).toFloat()
                val sl = kotlin.math.sin(ang.toDouble()).toFloat()
                out.putShort(0, (hb.getShort(i * 4) * cl + tb.getShort(i * 4) * sl).toInt().coerceIn(-32768, 32767).toShort())
                out.putShort(2, (hb.getShort(i * 4 + 2) * cl + tb.getShort(i * 4 + 2) * sl).toInt().coerceIn(-32768, 32767).toShort())
            }
            raf.seek(44); raf.write(out.array())
            raf.setLength(44 + totalFrames * 4)
            raf.seek(0); raf.write(wavHeader(totalFrames))
        } finally {
            raf.close()
        }
    }

    /**
     * Renderiza la mezcla. [progress] va de 0 a 1 (la síntesis cubre 0–0,7 y la codificación 0,7–1).
     * Lanza [ExportCancelled] si [cancelled] pasa a true; cualquier otro fallo, su excepción.
     */
    fun render(
        ctx: Context,
        layers: List<SoundLayer>,
        eq: List<Float>,
        master: Float,
        ceiling: Float,
        minutes: Int,
        format: String,
        bitrateKbps: Int,
        fadeInSec: Float,
        fadeOutSec: Float,
        loopPerfect: Boolean,
        baseName: String,
        progress: (Float) -> Unit,
        cancelled: () -> Boolean,
    ): Result {
        require(minutes in 1..480)
        val dir = File(ctx.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val safe = sanitizeName(baseName)
        val temp = File(dir, ".tmp-$safe.wav").apply { if (exists()) delete() }
        val mixer = SynthMixer().apply {
            this.layers = layers
            this.eqGains = eq.toFloatArray()
            this.masterTarget = master
            this.ceiling = ceiling
            reset()
        }
        val totalFrames = minutes * 60L * SAMPLE_RATE
        val loopFrames = if (loopPerfect) minOf(SAMPLE_RATE.toLong(), totalFrames / 10) else 0L
        val renderFrames = totalFrames + loopFrames
        val fadeInFrames = if (loopPerfect) 0L else (fadeInSec.coerceIn(0f, 30f) * SAMPLE_RATE).toLong()
        val fadeOutFrames = if (loopPerfect) 0L else (fadeOutSec.coerceIn(0f, 600f) * SAMPLE_RATE).toLong()
        try {
            val writer = WavWriter(temp)
            try {
                val chunk = 4096
                val fbuf = FloatArray(chunk * 2)
                val sbuf = ShortArray(chunk * 2)
                var done = 0L
                while (done < renderFrames) {
                    if (cancelled()) throw ExportCancelled()
                    val n = minOf(chunk.toLong(), renderFrames - done).toInt()
                    mixer.render(n, fbuf, fadeInFrames, fadeOutFrames, renderFrames)
                    for (i in 0 until n * 2) sbuf[i] = (fbuf[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    writer.write(sbuf, n * 2)
                    done += n
                    progress((done.toFloat() / renderFrames) * 0.7f)
                }
                writer.finish()
            } catch (t: Throwable) {
                writer.abort()
                throw t
            }
            if (loopFrames > 0) applyLoopCrossfade(temp, totalFrames, loopFrames)
            val ext = if (format == FORMAT_WAV) "wav" else "m4a"
            val finalFile = File(dir, "$safe.$ext")
            if (format == FORMAT_WAV) {
                if (finalFile.exists()) finalFile.delete()
                if (!temp.renameTo(finalFile)) temp.copyTo(finalFile, overwrite = true).also { temp.delete() }
                return Result(finalFile, FORMAT_WAV, finalFile.name)
            }
            try {
                encodeM4a(temp, finalFile, bitrateKbps, { p -> progress(0.7f + p * 0.3f) }, cancelled)
            } finally {
                temp.delete()
            }
            return Result(finalFile, FORMAT_M4A, finalFile.name)
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    private fun encodeM4a(wav: File, out: File, bitrateKbps: Int, progress: (Float) -> Unit, cancelled: () -> Boolean) {
        if (out.exists()) out.delete()
        val totalFrames = ((wav.length() - 44).coerceAtLeast(0)) / 4
        val muxer = MediaMuxer(out.absolutePath, 0) // 0 = OutputFormat.MPEG_4 (la constante no está en los stubs de API 36)
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 2).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateKbps.coerceIn(32, 320) * 1000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384 * 2)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        var track = -1
        var muxStarted = false
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val raf = RandomAccessFile(wav, "r")
            try {
                raf.seek(44)
                val chunkFrames = 4096
                val chunkBytes = ByteArray(chunkFrames * 4)
                var wavFrames = 0L
                var inputDone = false
                var outputDone = false
                val info = MediaCodec.BufferInfo()
                while (!outputDone) {
                    if (cancelled()) throw ExportCancelled()
                    if (!inputDone) {
                        val idx = codec.dequeueInputBuffer(10000)
                        if (idx >= 0) {
                            val buf = codec.getInputBuffer(idx)!!
                            buf.clear()
                            val remaining = totalFrames - wavFrames
                            if (remaining <= 0) {
                                codec.queueInputBuffer(idx, 0, 0, wavFrames * 1_000_000L / SAMPLE_RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val want = minOf(chunkFrames.toLong(), remaining).toInt()
                                raf.readFully(chunkBytes, 0, want * 4)
                                buf.put(chunkBytes, 0, want * 4)
                                codec.queueInputBuffer(idx, 0, want * 4, wavFrames * 1_000_000L / SAMPLE_RATE, 0)
                                wavFrames += want
                                if (totalFrames > 0) progress((wavFrames.toFloat() / totalFrames).coerceIn(0f, 1f))
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 10000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (!muxStarted) {
                                track = muxer.addTrack(codec.outputFormat)
                                muxer.start()
                                muxStarted = true
                            }
                        }
                        outIdx >= 0 -> {
                            val ob = codec.getOutputBuffer(outIdx)!!
                            if (info.size > 0) {
                                ob.position(info.offset); ob.limit(info.offset + info.size)
                                muxer.writeSampleData(track, ob, info)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                        }
                    }
                }
            } finally {
                raf.close()
            }
        } finally {
            runCatching { codec.stop() }
            runCatching { codec.release() }
            if (muxStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
        if (!out.exists() || out.length() == 0L) error("empty m4a")
    }

    /** Copia el archivo a Música/Silentia (MediaStore en Android 10+; carpeta propia en anteriores). */
    fun saveToMusic(ctx: Context, file: File): Uri? {
        val mime = if (file.extension.equals("wav", true)) "audio/wav" else "audio/mp4"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, file.name)
                put(MediaStore.Audio.Media.MIME_TYPE, mime)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "Music/Silentia")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            ctx.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            ctx.contentResolver.update(uri, values, null, null)
            return uri
        }
        val destDir = File(ctx.getExternalFilesDir(null), "Music/Silentia").apply { mkdirs() }
        val dest = File(destDir, file.name)
        file.copyTo(dest, overwrite = true)
        runCatching {
            MediaScannerConnection.scanFile(ctx, arrayOf(dest.absolutePath), arrayOf(mime)) { _, _ -> }
        }
        return Uri.fromFile(dest)
    }

    fun shareIntent(ctx: Context, file: File): Intent {
        val mime = if (file.extension.equals("wav", true)) "audio/wav" else "audio/mp4"
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }
}
