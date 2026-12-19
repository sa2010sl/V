package com.sa2010sl.audio

import android.content.ContentValues
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/** Ringkasan file suara yang dipilih pengguna. */
data class AudioFileInfo(
    val name: String,
    val sizeBytes: Long,
    val durationMs: Long,
    val sampleRate: Int,
    val channels: Int,
    val mime: String
)

/** Hasil penyimpanan ke perangkat. [uri] terisi di Android 10+ (MediaStore). */
data class SavedAudio(val uri: Uri?, val file: File?, val location: String)

/** Error yang pesannya aman ditampilkan langsung ke pengguna. */
class AudioConvertException(message: String) : Exception(message)

private const val CHUNK = 1024

/**
 * Mengubah file suara (mp3, wav, ogg, m4a/aac, flac, opus, ...) memakai [VoiceProcessor].
 *
 * Alur streaming, memori tetap kecil walau file panjang:
 * MediaExtractor -> MediaCodec (PCM) -> mono -> 44,1 kHz -> VoiceProcessor -> file WAV.
 */
object FileVoiceConverter {

    const val OUT_RATE = 44100
    private const val TIMEOUT_US = 10_000L

    /** Baca nama, ukuran, durasi, dan format. Melempar [AudioConvertException] jika bukan audio. */
    fun probe(context: Context, uri: Uri): AudioFileInfo {
        var name = "audio"
        var size = 0L
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null, null, null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val si = c.getColumnIndex(OpenableColumns.SIZE)
                    if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                    if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                }
            }
        } catch (_: Exception) {
        }

        val extractor = MediaExtractor()
        try {
            try {
                extractor.setDataSource(context, uri, null)
            } catch (e: Exception) {
                throw AudioConvertException("File tidak dapat dibuka: ${e.message}")
            }
            val track = findAudioTrack(extractor)
                ?: throw AudioConvertException("Tidak ditemukan trek audio di file ini")
            val f = extractor.getTrackFormat(track)
            val durationUs =
                if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) else 0L
            return AudioFileInfo(
                name = name,
                sizeBytes = size,
                durationMs = durationUs / 1000L,
                sampleRate = f.intOr(MediaFormat.KEY_SAMPLE_RATE, 0),
                channels = f.intOr(MediaFormat.KEY_CHANNEL_COUNT, 0),
                mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            )
        } finally {
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Konversi [uri] ke suara [persona], hasilnya WAV mono 16-bit 44,1 kHz di [output].
     * Mengembalikan durasi hasil (ms). Aman dibatalkan lewat coroutine; file setengah jadi dihapus.
     */
    suspend fun convert(
        context: Context,
        uri: Uri,
        persona: String,
        output: File,
        onProgress: (Float) -> Unit
    ): Long = withContext(Dispatchers.Default) {
        val processor = VoiceProcessor(OUT_RATE)
        processor.setPersona(persona)
        val latency = processor.outputLatency()

        val writer = WavWriter(output, OUT_RATE)
        var success = false
        try {
            val sink = ChunkSink(processor, writer, latency)
            decodeInto(context, uri, sink, { ensureActive() }, onProgress)
            if (sink.totalIn == 0L) {
                throw AudioConvertException("File audio kosong atau tidak dapat di-decode")
            }
            sink.finish()
            onProgress(1f)
            success = true
            sink.totalIn * 1000L / OUT_RATE
        } finally {
            writer.closeQuietly()
            if (!success) output.delete()
        }
    }

    /** Nama berkas hasil yang aman, tanpa ekstensi. Contoh: VC_MV2_rekaman_20261220_101500 */
    fun outputName(sourceName: String, persona: String): String {
        val base = sourceName.substringBeforeLast('.', sourceName)
            .replace(Regex("[^A-Za-z0-9_-]+"), "_")
            .trim('_')
            .take(40)
            .ifEmpty { "audio" }
        val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
            .format(java.util.Date())
        return "VC_${persona.uppercase()}_${base}_$stamp"
    }

    // ------------------------------------------------------------------
    // Decode
    // ------------------------------------------------------------------

    private fun findAudioTrack(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) return i
        }
        return null
    }

    private fun MediaFormat.intOr(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default

    private fun decodeInto(
        context: Context,
        uri: Uri,
        sink: ChunkSink,
        check: () -> Unit,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            try {
                extractor.setDataSource(context, uri, null)
            } catch (e: Exception) {
                throw AudioConvertException("File tidak dapat dibuka: ${e.message}")
            }
            val track = findAudioTrack(extractor)
                ?: throw AudioConvertException("Tidak ditemukan trek audio di file ini")
            extractor.selectTrack(track)

            val inFormat = extractor.getTrackFormat(track)
            val mime = inFormat.getString(MediaFormat.KEY_MIME)
                ?: throw AudioConvertException("Format audio tidak dikenali")
            val durationUs =
                if (inFormat.containsKey(MediaFormat.KEY_DURATION)) inFormat.getLong(MediaFormat.KEY_DURATION) else 0L

            val dec = try {
                MediaCodec.createDecoderByType(mime)
            } catch (e: Exception) {
                throw AudioConvertException("Format audio ($mime) belum didukung perangkat ini")
            }
            codec = dec
            try {
                dec.configure(inFormat, null, null, 0)
                dec.start()
            } catch (e: Exception) {
                throw AudioConvertException("Decoder gagal dijalankan: ${e.message}")
            }

            var sampleRate = inFormat.intOr(MediaFormat.KEY_SAMPLE_RATE, OUT_RATE)
            var channels = inFormat.intOr(MediaFormat.KEY_CHANNEL_COUNT, 1)
            var isFloat = false
            var stage: MonoStage? = null
            var lastReported = 0f

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false

            while (!outputDone) {
                check()

                if (!inputDone) {
                    val inIdx = dec.dequeueInputBuffer(TIMEOUT_US)
                    if (inIdx >= 0) {
                        val buf = dec.getInputBuffer(inIdx)
                        val size = if (buf != null) extractor.readSampleData(buf, 0) else -1
                        if (size < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = dec.dequeueOutputBuffer(info, TIMEOUT_US)
                when {
                    outIdx >= 0 -> {
                        if (info.size > 0) {
                            val out = dec.getOutputBuffer(outIdx)
                            if (out != null) {
                                out.position(info.offset)
                                out.limit(info.offset + info.size)
                                val s = stage ?: MonoStage(sampleRate, channels, isFloat, sink)
                                    .also { stage = it }
                                s.feed(out)
                            }
                        }
                        dec.releaseOutputBuffer(outIdx, false)

                        if (durationUs > 0L) {
                            val p = (info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 0.99f)
                            if (p - lastReported >= 0.005f) {
                                lastReported = p
                                onProgress(p)
                            }
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }

                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = dec.outputFormat
                        sampleRate = f.intOr(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = f.intOr(MediaFormat.KEY_CHANNEL_COUNT, channels)
                        isFloat = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        stage = null
                    }
                }
            }
        } finally {
            try {
                codec?.stop()
            } catch (_: Exception) {
            }
            try {
                codec?.release()
            } catch (_: Exception) {
            }
            try {
                extractor.release()
            } catch (_: Exception) {
            }
        }
    }

    // ------------------------------------------------------------------
    // PCM -> mono -> 44,1 kHz
    // ------------------------------------------------------------------

    private class MonoStage(
        inRate: Int,
        private val channels: Int,
        private val isFloat: Boolean,
        private val sink: ChunkSink
    ) {
        private val direct = inRate == OUT_RATE
        private val step = inRate.toDouble() / OUT_RATE

        // Turun sample rate (mis. 96 kHz -> 44,1 kHz): saring dulu agar tidak "aliasing".
        private val antiAlias =
            if (inRate > OUT_RATE) VoiceProcessor.BiQuadFilter.lowPass(OUT_RATE * 0.45f, 0.707f, inRate) else null

        private var mono = FloatArray(4096)
        private var pos = 0.0   // posisi keluaran berikutnya; indeks 0 = sampel terakhir chunk lalu
        private var prev = 0f

        fun feed(buf: ByteBuffer) {
            buf.order(ByteOrder.nativeOrder())
            val ch = channels.coerceAtLeast(1)
            val frames: Int
            if (isFloat) {
                val fb = buf.asFloatBuffer()
                frames = fb.remaining() / ch
                ensure(frames)
                for (f in 0 until frames) {
                    var sum = 0f
                    for (c in 0 until ch) sum += fb.get()
                    mono[f] = sum / ch
                }
            } else {
                val sb = buf.asShortBuffer()
                frames = sb.remaining() / ch
                ensure(frames)
                for (f in 0 until frames) {
                    var sum = 0f
                    for (c in 0 until ch) sum += sb.get() / 32768f
                    mono[f] = sum / ch
                }
            }
            if (frames == 0) return

            if (antiAlias != null) {
                for (i in 0 until frames) mono[i] = antiAlias.processSample(mono[i])
            }

            if (direct) {
                for (i in 0 until frames) sink.push(mono[i])
            } else {
                resample(frames)
            }
        }

        private fun ensure(frames: Int) {
            if (mono.size < frames) mono = FloatArray(frames)
        }

        /** Interpolasi linear streaming; posisi pecahan dibawa antar chunk. */
        private fun resample(n: Int) {
            while (pos < n) {
                val i = pos.toInt()
                val frac = (pos - i).toFloat()
                val a = if (i == 0) prev else mono[i - 1]
                val b = mono[i]
                sink.push(a + (b - a) * frac)
                pos += step
            }
            pos -= n
            prev = mono[n - 1]
        }
    }

    // ------------------------------------------------------------------
    // VoiceProcessor + tulis WAV
    // ------------------------------------------------------------------

    private class ChunkSink(
        private val processor: VoiceProcessor,
        private val writer: WavWriter,
        private val latency: Int
    ) {
        private val chunk = ShortArray(CHUNK)
        private var fill = 0
        private var skip = latency

        /** Jumlah sampel masukan asli (tanpa sampel hening tambahan). */
        var totalIn = 0L
            private set

        fun push(v: Float) {
            totalIn++
            put(v)
        }

        private fun put(v: Float) {
            chunk[fill++] = (v.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            if (fill == CHUNK) drain()
        }

        private fun drain() {
            if (fill == 0) return
            val input = if (fill == CHUNK) chunk else chunk.copyOf(fill)
            val out = processor.processAudio(input)
            var start = 0
            if (skip > 0) {
                start = min(skip, out.size)
                skip -= start
            }
            writer.write(out, start, out.size - start)
            fill = 0
        }

        /** Dorong hening sepanjang latensi agar ekor suara keluar, lalu rapikan header WAV. */
        fun finish() {
            repeat(latency + CHUNK) { put(0f) }
            drain()
            writer.finish(totalIn)
        }
    }

    private class WavWriter(private val file: File, private val sampleRate: Int) {
        private val raf = RandomAccessFile(file, "rw")
        private var dataBytes = 0L
        private var closed = false
        private var bytes = ByteArray(CHUNK * 2)

        init {
            raf.setLength(0)
            raf.write(ByteArray(44)) // header diisi saat selesai
        }

        fun write(samples: ShortArray, from: Int, count: Int) {
            if (count <= 0) return
            if (bytes.size < count * 2) bytes = ByteArray(count * 2)
            for (i in 0 until count) {
                val s = samples[from + i].toInt()
                bytes[2 * i] = s.toByte()
                bytes[2 * i + 1] = (s shr 8).toByte()
            }
            raf.write(bytes, 0, count * 2)
            dataBytes += count * 2L
        }

        /** Potong ke [totalSamples] sampel (panjang asli) dan tulis header WAV. */
        fun finish(totalSamples: Long) {
            val dataLen = min(dataBytes, totalSamples * 2L)
            raf.setLength(44L + dataLen)
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray(Charsets.US_ASCII))
            h.putInt((36L + dataLen).toInt())
            h.put("WAVE".toByteArray(Charsets.US_ASCII))
            h.put("fmt ".toByteArray(Charsets.US_ASCII))
            h.putInt(16)
            h.putShort(1)                       // PCM
            h.putShort(1)                       // mono
            h.putInt(sampleRate)
            h.putInt(sampleRate * 2)            // byte rate
            h.putShort(2)                       // block align
            h.putShort(16)                      // bit per sampel
            h.put("data".toByteArray(Charsets.US_ASCII))
            h.putInt(dataLen.toInt())
            raf.seek(0)
            raf.write(h.array())
            close()
        }

        fun closeQuietly() {
            try {
                close()
            } catch (_: Exception) {
            }
        }

        private fun close() {
            if (!closed) {
                closed = true
                raf.close()
            }
        }
    }
}

/** Menyimpan hasil konversi ke folder Music perangkat. */
object AudioExport {

    private const val FOLDER = "SA2010SL"

    @Throws(IOException::class)
    fun saveWav(context: Context, source: File, displayName: String): SavedAudio {
        val fileName = "$displayName.wav"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/x-wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/$FOLDER")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            val uri = resolver.insert(collection, values)
                ?: throw IOException("Tidak dapat membuat berkas di penyimpanan")
            try {
                val out = resolver.openOutputStream(uri)
                    ?: throw IOException("Tidak dapat menulis ke penyimpanan")
                out.use { o -> source.inputStream().use { it.copyTo(o) } }
                values.clear()
                values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw if (e is IOException) e else IOException(e.message, e)
            }
            return SavedAudio(uri, null, "Music/$FOLDER/$fileName")
        }

        // Android 9 ke bawah: folder khusus aplikasi (tanpa izin penyimpanan tambahan).
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val dir = File(base, FOLDER).apply { mkdirs() }
        val dest = File(dir, fileName)
        source.copyTo(dest, overwrite = true)
        return SavedAudio(null, dest, dest.absolutePath)
    }
}
