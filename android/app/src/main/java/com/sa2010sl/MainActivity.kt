package com.sa2010sl

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.sa2010sl.audio.AudioConvertException
import com.sa2010sl.audio.AudioExport
import com.sa2010sl.audio.AudioFileInfo
import com.sa2010sl.audio.FileVoiceConverter
import com.sa2010sl.audio.SavedAudio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/** Keadaan laman "Konversi File". Disimpan di Activity agar tetap ada saat pindah tab. */
class FileConvertState {
    var uri by mutableStateOf<Uri?>(null)
    var info by mutableStateOf<AudioFileInfo?>(null)
    var converting by mutableStateOf(false)
    var progress by mutableStateOf(0f)
    var error by mutableStateOf<String?>(null)

    var resultFile by mutableStateOf<File?>(null)
    var resultPersona by mutableStateOf("")
    var resultSource by mutableStateOf("")
    var resultDurationMs by mutableStateOf(0L)

    var isPlaying by mutableStateOf(false)
    var playPosMs by mutableStateOf(0)

    var saving by mutableStateOf(false)
    var savedAudio by mutableStateOf<SavedAudio?>(null)

    var job: Job? = null
}

class MainActivity : ComponentActivity() {

    private var isServiceRunning = false

    private val fileState = FileConvertState()
    private var resultPlayer: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFF2CF7B),
                    background = Color(0xFF161B28),
                    surface = Color(0xFF232A3E),
                    onBackground = Color(0xFFECE5D8),
                    onSurface = Color(0xFFECE5D8)
                )
            ) {
                VoiceChangerScreen()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Jangan biarkan hasil konversi terus terputar saat aplikasi ditinggalkan.
        try {
            resultPlayer?.let { if (it.isPlaying) it.pause() }
        } catch (_: Exception) {
        }
        fileState.isPlaying = false
    }

    override fun onDestroy() {
        releaseResultPlayer()
        super.onDestroy()
    }

    // ======================================================================
    // Layar utama
    // ======================================================================

    @Composable
    fun VoiceChangerScreen() {
        var isActive by remember { mutableStateOf(isServiceRunning) }
        var isTestMode by remember { mutableStateOf(false) }
        var isRecordingNote by remember { mutableStateOf(false) }
        var isPlayingNote by remember { mutableStateOf(false) }
        var selectedPersona by remember { mutableStateOf("Neutral") }
        var pendingAction by remember { mutableStateOf("call") }
        var page by rememberSaveable { mutableStateOf(0) }

        val scope = rememberCoroutineScope()

        val permissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            val micGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
            if (micGranted) {
                if (pendingAction == "note") {
                    if (isActive) {
                        isActive = false
                        isTestMode = false
                        stopVoiceService()
                    }
                    isPlayingNote = false
                    isRecordingNote = startNoteRecording(selectedPersona)
                } else {
                    if (isRecordingNote) {
                        isRecordingNote = false
                        stopNoteRecording()
                    }
                    isActive = startVoiceService(selectedPersona)
                }
            } else {
                Toast.makeText(
                    this@MainActivity,
                    "Izin mikrofon wajib diaktifkan agar pengubah suara bekerja",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        val pickLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    fileState.error = null
                    try {
                        val info = withContext(Dispatchers.IO) {
                            FileVoiceConverter.probe(this@MainActivity, uri)
                        }
                        fileState.uri = uri
                        fileState.info = info
                    } catch (e: AudioConvertException) {
                        fileState.error = e.message
                    } catch (e: Exception) {
                        fileState.error = "File tidak dapat dibaca: ${e.message}"
                    }
                }
            }
        }

        // Pembaruan posisi pemutar hasil konversi
        LaunchedEffect(fileState.isPlaying) {
            while (fileState.isPlaying) {
                fileState.playPosMs = try {
                    resultPlayer?.currentPosition ?: 0
                } catch (_: Exception) {
                    0
                }
                delay(200)
            }
        }

        // ---------------- Aksi Studio Live ----------------

        val onPersonaSelect: (String) -> Unit = { p ->
            selectedPersona = p
            if (isActive) updatePersona(p)
            if (isRecordingNote) updateNotePersona(p)
        }

        val onToggleCall: () -> Unit = {
            if (!isActive) {
                val hasMicPermission = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                if (hasMicPermission) {
                    if (isRecordingNote) {
                        isRecordingNote = false
                        stopNoteRecording()
                    }
                    isActive = startVoiceService(selectedPersona)
                } else {
                    pendingAction = "call"
                    val neededPermissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permissionLauncher.launch(neededPermissions.toTypedArray())
                }
            } else {
                isActive = false
                isTestMode = false
                stopVoiceService()
            }
        }

        val onToggleTest: () -> Unit = {
            if (!isActive) {
                Toast.makeText(
                    this@MainActivity,
                    "Nyalakan tombol ON dulu untuk tes langsung",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                isTestMode = !isTestMode
                setTestMode(isTestMode)
                val msg = if (isTestMode) {
                    "Mode tes aktif (disarankan pakai headset)"
                } else {
                    "Mode tes dimatikan"
                }
                Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
            }
        }

        val onToggleRecord: () -> Unit = {
            if (!isRecordingNote) {
                val hasMicPermission = ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED

                if (hasMicPermission) {
                    if (isActive) {
                        isActive = false
                        isTestMode = false
                        stopVoiceService()
                    }
                    isPlayingNote = false
                    isRecordingNote = startNoteRecording(selectedPersona)
                } else {
                    pendingAction = "note"
                    val neededPermissions = mutableListOf(Manifest.permission.RECORD_AUDIO)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        neededPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    permissionLauncher.launch(neededPermissions.toTypedArray())
                }
            } else {
                isRecordingNote = false
                stopNoteRecording()
                Toast.makeText(
                    this@MainActivity,
                    "Rekaman tersimpan! Tekan Putar untuk mendengar.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        val onTogglePlayNote: () -> Unit = play@{
            if (isRecordingNote) {
                Toast.makeText(
                    this@MainActivity,
                    "Hentikan rekaman dulu sebelum memutar",
                    Toast.LENGTH_SHORT
                ).show()
                return@play
            }
            val file = NoteAudioService.getLatestVoiceNoteFile(this@MainActivity)
            if (!file.exists() || file.length() <= 44L) {
                Toast.makeText(
                    this@MainActivity,
                    "Belum ada rekaman Voice Note",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                isPlayingNote = !isPlayingNote
                if (isPlayingNote) {
                    playNotePreview()
                } else {
                    stopNotePreview()
                }
            }
        }

        val onShareNote: () -> Unit = {
            if (isRecordingNote) {
                Toast.makeText(
                    this@MainActivity,
                    "Tekan Stop Rekam terlebih dahulu sebelum mengirim",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                shareVoiceNoteToWhatsApp()
            }
        }

        // ---------------- Aksi Konversi File ----------------

        val onPickFile: () -> Unit = {
            pickLauncher.launch(arrayOf("audio/*", "application/ogg"))
        }

        val onConvert: () -> Unit = {
            val uri = fileState.uri
            val info = fileState.info
            if (uri != null && info != null && !fileState.converting) {
                val persona = selectedPersona
                fileState.error = null
                fileState.progress = 0f
                fileState.converting = true
                fileState.job = scope.launch {
                    val work = File(cacheDir, "convert_work.wav")
                    try {
                        val durationMs = FileVoiceConverter.convert(
                            this@MainActivity, uri, persona, work
                        ) { p -> fileState.progress = p }

                        releaseResultPlayer()
                        val dest = File(cacheDir, "convert_result.wav")
                        dest.delete()
                        if (!work.renameTo(dest)) {
                            work.copyTo(dest, overwrite = true)
                            work.delete()
                        }

                        fileState.resultFile = dest
                        fileState.resultPersona = persona
                        fileState.resultSource = info.name
                        fileState.resultDurationMs = durationMs
                        fileState.savedAudio = null
                        fileState.playPosMs = 0
                        prepareResultPlayer(dest)

                        Toast.makeText(
                            this@MainActivity,
                            "Konversi selesai! Tekan Putar Hasil untuk mendengar.",
                            Toast.LENGTH_SHORT
                        ).show()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: AudioConvertException) {
                        fileState.error = e.message
                    } catch (e: Exception) {
                        fileState.error = "Gagal mengonversi: ${e.message}"
                    } finally {
                        fileState.converting = false
                    }
                }
            }
        }

        val onCancelConvert: () -> Unit = {
            fileState.job?.cancel()
            Toast.makeText(this@MainActivity, "Konversi dibatalkan", Toast.LENGTH_SHORT).show()
        }

        val onTogglePlayResult: () -> Unit = {
            val mp = resultPlayer
            if (mp == null) {
                Toast.makeText(this@MainActivity, "Belum ada hasil konversi", Toast.LENGTH_SHORT).show()
            } else {
                try {
                    if (fileState.isPlaying) {
                        mp.pause()
                        fileState.isPlaying = false
                    } else {
                        mp.start()
                        fileState.isPlaying = true
                    }
                } catch (e: Exception) {
                    fileState.isPlaying = false
                    Toast.makeText(this@MainActivity, "Gagal memutar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        val onSeekResult: (Int) -> Unit = { ms ->
            fileState.playPosMs = ms
            try {
                resultPlayer?.seekTo(ms)
            } catch (_: Exception) {
            }
        }

        val onSaveResult: () -> Unit = {
            scope.launch {
                val saved = ensureResultSaved()
                if (saved != null) {
                    Toast.makeText(
                        this@MainActivity,
                        "Tersimpan di ${saved.location}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }

        val onShareResult: () -> Unit = {
            scope.launch {
                val saved = ensureResultSaved()
                if (saved != null) shareAudio(saved)
            }
        }

        // ---------------- Tampilan ----------------

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = GI.NightTop
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                GenshinBackground()

                Column(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                    AppHeader()

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (page == 0) {
                            StudioPage(
                                selectedPersona = selectedPersona,
                                onPersonaSelect = onPersonaSelect,
                                isActive = isActive,
                                isTestMode = isTestMode,
                                isRecordingNote = isRecordingNote,
                                isPlayingNote = isPlayingNote,
                                onToggleCall = onToggleCall,
                                onToggleTest = onToggleTest,
                                onToggleRecord = onToggleRecord,
                                onTogglePlay = onTogglePlayNote,
                                onShare = onShareNote
                            )
                        } else {
                            FileConvertPage(
                                selectedPersona = selectedPersona,
                                onPersonaSelect = onPersonaSelect,
                                state = fileState,
                                onPick = onPickFile,
                                onConvert = onConvert,
                                onCancel = onCancelConvert,
                                onTogglePlay = onTogglePlayResult,
                                onSeek = onSeekResult,
                                onSave = onSaveResult,
                                onShare = onShareResult
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                    }

                    GenshinTabBar(
                        selected = page,
                        labels = listOf("Studio Live", "Konversi File"),
                        onSelect = { page = it }
                    )
                }
            }
        }
    }

    // ======================================================================
    // Konversi File: pemutar, simpan, bagikan
    // ======================================================================

    private fun prepareResultPlayer(file: File) {
        releaseResultPlayer()
        var mp: MediaPlayer? = null
        try {
            mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener {
                fileState.isPlaying = false
                fileState.playPosMs = 0
            }
            mp.prepare()
            resultPlayer = mp
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                mp?.release()
            } catch (_: Exception) {
            }
            resultPlayer = null
            Toast.makeText(this, "Gagal menyiapkan pemutar: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun releaseResultPlayer() {
        try {
            resultPlayer?.release()
        } catch (_: Exception) {
        }
        resultPlayer = null
        fileState.isPlaying = false
    }

    /** Simpan hasil ke folder Music (sekali saja); dipakai tombol Simpan dan Bagikan. */
    private suspend fun ensureResultSaved(): SavedAudio? {
        fileState.savedAudio?.let { return it }
        val file = fileState.resultFile ?: return null
        if (fileState.saving) return null

        fileState.saving = true
        return try {
            val name = FileVoiceConverter.outputName(fileState.resultSource, fileState.resultPersona)
            val saved = withContext(Dispatchers.IO) { AudioExport.saveWav(this@MainActivity, file, name) }
            fileState.savedAudio = saved
            saved
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Gagal menyimpan: ${e.message}", Toast.LENGTH_LONG).show()
            null
        } finally {
            fileState.saving = false
        }
    }

    private fun shareAudio(saved: SavedAudio) {
        try {
            val uri = saved.uri ?: FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                saved.file ?: return
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Kirim hasil suara ke..."))
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Gagal membagikan file: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    // ======================================================================
    // CallAudioService Helpers
    // ======================================================================

    private fun startVoiceService(persona: String): Boolean {
        return try {
            val intent = Intent(this, CallAudioService::class.java).apply {
                action = CallAudioService.ACTION_START
                putExtra(CallAudioService.EXTRA_PERSONA, persona)
            }
            ContextCompat.startForegroundService(this, intent)
            isServiceRunning = true
            true
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Gagal memulai service: ${e.message}", Toast.LENGTH_LONG).show()
            isServiceRunning = false
            false
        }
    }

    private fun stopVoiceService() {
        try {
            val intent = Intent(this, CallAudioService::class.java).apply {
                action = CallAudioService.ACTION_STOP
            }
            startService(intent)
            isServiceRunning = false
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updatePersona(persona: String) {
        try {
            val intent = Intent(this, CallAudioService::class.java).apply {
                action = CallAudioService.ACTION_SET_PERSONA
                putExtra(CallAudioService.EXTRA_PERSONA, persona)
            }
            startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun setTestMode(enabled: Boolean) {
        try {
            val intent = Intent(this, CallAudioService::class.java).apply {
                action = CallAudioService.ACTION_SET_TEST_MODE
                putExtra(CallAudioService.EXTRA_TEST_MODE, enabled)
            }
            startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // ======================================================================
    // NoteAudioService Helpers
    // ======================================================================

    private fun startNoteRecording(persona: String): Boolean {
        return try {
            val intent = Intent(this, NoteAudioService::class.java).apply {
                action = NoteAudioService.ACTION_START_RECORD
                putExtra(NoteAudioService.EXTRA_PERSONA, persona)
            }
            ContextCompat.startForegroundService(this, intent)
            true
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Gagal mulai merekam: ${e.message}", Toast.LENGTH_LONG).show()
            false
        }
    }

    private fun stopNoteRecording() {
        try {
            val intent = Intent(this, NoteAudioService::class.java).apply {
                action = NoteAudioService.ACTION_STOP_RECORD
            }
            startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateNotePersona(persona: String) {
        try {
            val intent = Intent(this, NoteAudioService::class.java).apply {
                action = NoteAudioService.ACTION_SET_PERSONA
                putExtra(NoteAudioService.EXTRA_PERSONA, persona)
            }
            startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun playNotePreview() {
        try {
            val intent = Intent(this, NoteAudioService::class.java).apply {
                action = NoteAudioService.ACTION_PLAY_NOTE
            }
            startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun stopNotePreview() {
        try {
            val intent = Intent(this, NoteAudioService::class.java).apply {
                action = NoteAudioService.ACTION_STOP_PLAY
            }
            startService(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun shareVoiceNoteToWhatsApp() {
        val file = NoteAudioService.getLatestVoiceNoteFile(this)
        if (!file.exists() || file.length() <= 44L) {
            Toast.makeText(
                this,
                "Rekam Voice Note dulu sebelum dibagikan",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        try {
            val uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "audio/wav"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(shareIntent, "Kirim Voice Note ke..."))
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Gagal membagikan file: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
}

// ==========================================================================
// Tema Genshin: warna
// ==========================================================================

private object GI {
    // Langit malam
    val NightTop = Color(0xFF161B28)
    val NightMid = Color(0xFF232A3E)
    val NightBottom = Color(0xFF323A52)

    // Kertas krem ala menu Teyvat
    val Parchment = Color(0xFFECE5D8)
    val ParchmentDeep = Color(0xFFE0D8C6)
    val ParchmentLine = Color(0xFFCBC0A8)

    // Biru-abu tua (teks, tombol)
    val Slate = Color(0xFF4A5366)
    val SlateDeep = Color(0xFF3B4255)
    val SlateMuted = Color(0xFF7A8294)

    // Emas
    val Gold = Color(0xFFD3BC8E)
    val GoldBright = Color(0xFFF2CF7B)
    val GoldDeep = Color(0xFFB59A62)

    val Teal = Color(0xFF2E9C86)
    val Danger = Color(0xFFC2574B)
    val Neutral = Color(0xFF9AA3B5)

    // Elemen
    val Anemo = Color(0xFF74C2A8)
    val Geo = Color(0xFFF0B232)
    val Electro = Color(0xFFB380E6)
    val Dendro = Color(0xFFA5C83B)
    val Hydro = Color(0xFF4CC2F1)
    val Pyro = Color(0xFFEF7938)
    val Cryo = Color(0xFF9FD6E3)
}

private class PersonaInfo(val code: String, val label: String, val element: Color)

private val malePersonas = listOf(
    PersonaInfo("MV1", "Natural", GI.Anemo),
    PersonaInfo("MV2", "Berwibawa", GI.Geo),
    PersonaInfo("MV3", "Ramah", GI.Pyro),
    PersonaInfo("MV4", "Jernih", GI.Hydro)
)

private val femalePersonas = listOf(
    PersonaInfo("FV1", "Feminin", GI.Electro),
    PersonaInfo("FV2", "Lembut", GI.Cryo),
    PersonaInfo("FV3", "Ceria", GI.Dendro),
    PersonaInfo("FV4", "Kalem", GI.Anemo)
)

private fun describePersona(code: String): String {
    val p = (malePersonas + femalePersonas).firstOrNull { it.code.equals(code, ignoreCase = true) }
    return if (p != null) "${p.code} · ${p.label}" else "Neutral · Suara asli"
}

// ==========================================================================
// Gambar dasar: berlian, kilau, latar bintang
// ==========================================================================

private fun DrawScope.drawDiamond(center: Offset, radius: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + radius * 0.7f, center.y)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - radius * 0.7f, center.y)
        close()
    }
    drawPath(p, color)
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val k = radius * 0.2f
    val p = Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + k, center.y - k)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + k, center.y + k)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - k, center.y + k)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - k, center.y - k)
        close()
    }
    drawPath(p, color)
}

@Composable
private fun DiamondIcon(color: Color, iconSize: Dp = 8.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        drawDiamond(center, this.size.minDimension / 2f, color)
    }
}

@Composable
private fun SparkleIcon(color: Color, iconSize: Dp = 16.dp) {
    Canvas(modifier = Modifier.size(iconSize)) {
        drawSparkle(center, this.size.minDimension / 2f, color)
    }
}

private class Star(val x: Float, val y: Float, val scale: Float, val phase: Float)

@Composable
private fun GenshinBackground() {
    val transition = rememberInfiniteTransition(label = "stars")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart),
        label = "twinkle"
    )
    val stars = remember {
        val r = kotlin.random.Random(2010)
        List(34) { Star(r.nextFloat(), r.nextFloat(), 0.4f + r.nextFloat() * 0.9f, r.nextFloat()) }
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(GI.NightTop, GI.NightMid, GI.NightBottom)))

        // Ornamen kompas besar di belakang judul
        val c = Offset(size.width * 0.5f, size.height * 0.16f)
        val base = size.width * 0.62f
        drawCircle(GI.Gold.copy(alpha = 0.07f), radius = base, center = c, style = Stroke(1.5.dp.toPx()))
        drawCircle(GI.Gold.copy(alpha = 0.05f), radius = base * 0.82f, center = c, style = Stroke(1.dp.toPx()))
        for (i in 0 until 24) {
            rotate(i * 15f, pivot = c) {
                drawLine(
                    GI.Gold.copy(alpha = 0.07f),
                    Offset(c.x, c.y - base),
                    Offset(c.x, c.y - base * 0.94f),
                    1.5.dp.toPx()
                )
            }
        }

        // Bintang berkelip
        for (s in stars) {
            val twinkle = 0.5f + 0.5f * sin(((phase + s.phase) * 2f * PI).toFloat())
            drawSparkle(
                Offset(s.x * size.width, s.y * size.height),
                7.dp.toPx() * s.scale,
                GI.GoldBright.copy(alpha = 0.10f + 0.55f * twinkle)
            )
        }
    }
}

// ==========================================================================
// Komponen UI
// ==========================================================================

@Composable
private fun AppHeader() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 4.dp, start = 20.dp, end = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SparkleIcon(GI.GoldBright, 16.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = GI.Parchment)) { append("CALL VOICE ") }
                    withStyle(SpanStyle(color = GI.GoldBright)) { append("CHANGER") }
                },
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                letterSpacing = 1.5.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false)
            )
            Spacer(modifier = Modifier.width(10.dp))
            SparkleIcon(GI.GoldBright, 16.dp)
        }
        Text(
            text = "For WhatsApp & Telegram Calls & Voice Notes",
            fontSize = 11.sp,
            color = GI.Gold.copy(alpha = 0.85f),
            textAlign = TextAlign.Center
        )
        OrnamentDivider(modifier = Modifier.padding(horizontal = 36.dp, vertical = 6.dp))
    }
}

@Composable
private fun OrnamentDivider(modifier: Modifier = Modifier, color: Color = GI.Gold) {
    Canvas(modifier = modifier.fillMaxWidth().height(10.dp)) {
        val cy = size.height / 2f
        val cx = size.width / 2f
        val gap = 12.dp.toPx()
        val sw = 1.dp.toPx()
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, color), startX = 0f, endX = cx - gap),
            Offset(0f, cy), Offset(cx - gap, cy), sw
        )
        drawLine(
            Brush.horizontalGradient(listOf(color, Color.Transparent), startX = cx + gap, endX = size.width),
            Offset(cx + gap, cy), Offset(size.width, cy), sw
        )
        drawDiamond(Offset(cx, cy), 4.dp.toPx(), color)
        drawDiamond(Offset(cx - gap * 0.75f, cy), 2.dp.toPx(), color)
        drawDiamond(Offset(cx + gap * 0.75f, cy), 2.dp.toPx(), color)
    }
}

@Composable
private fun GenshinCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(GI.Parchment)
            .border(1.5.dp, GI.Gold, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DiamondIcon(GI.GoldDeep, 8.dp)
            Text(
                text = title,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = GI.Slate,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false)
            )
            DiamondIcon(GI.GoldDeep, 8.dp)
        }
        OrnamentDivider(modifier = Modifier.padding(top = 6.dp, bottom = 10.dp), color = GI.GoldDeep)
        content()
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontFamily = FontFamily.Serif,
        color = GI.SlateMuted,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun GIButton(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = GI.Slate,
    content: Color = GI.Parchment,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = Color(0xFFD2CBBB),
            disabledContentColor = Color(0xFF9A9FAC)
        ),
        border = BorderStroke(1.dp, if (enabled) GI.Gold else GI.ParchmentLine),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun PersonaChip(
    code: String,
    label: String,
    element: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) GI.Slate else GI.ParchmentDeep)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) GI.GoldBright else GI.ParchmentLine,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DiamondIcon(element, 9.dp)
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = code,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (selected) GI.Parchment else GI.Slate
            )
        }
        Text(
            text = label,
            fontSize = 10.sp,
            maxLines = 1,
            color = if (selected) GI.Gold else GI.SlateMuted
        )
    }
}

@Composable
private fun PersonaSelector(selected: String, onSelect: (String) -> Unit) {
    GenshinCard(title = "Pilih Profil Suara") {
        SectionLabel("Male Variations")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            malePersonas.forEach { p ->
                PersonaChip(
                    code = p.code,
                    label = p.label,
                    element = p.element,
                    selected = selected.equals(p.code, ignoreCase = true),
                    modifier = Modifier.weight(1f)
                ) { onSelect(p.code) }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SectionLabel("Female Variations")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            femalePersonas.forEach { p ->
                PersonaChip(
                    code = p.code,
                    label = p.label,
                    element = p.element,
                    selected = selected.equals(p.code, ignoreCase = true),
                    modifier = Modifier.weight(1f)
                ) { onSelect(p.code) }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        PersonaChip(
            code = "Neutral",
            label = "Suara asli",
            element = GI.Neutral,
            selected = selected == "Neutral",
            modifier = Modifier.fillMaxWidth()
        ) { onSelect("Neutral") }
    }
}

/** Tombol ON/OFF bulat berhias cincin emas; berputar pelan dan bersinar saat aktif. */
@Composable
private fun OrbButton(active: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "orb")
    val spin by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "spin"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1400), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .size(132.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f

            if (active) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(GI.GoldBright.copy(alpha = 0.55f * pulse), Color.Transparent),
                        center = center,
                        radius = r
                    ),
                    radius = r
                )
            }

            // Cincin luar + berlian berputar
            drawCircle(GI.GoldDeep, radius = r * 0.90f, style = Stroke(2.dp.toPx()))
            rotate(if (active) spin else 0f) {
                for (i in 0 until 8) {
                    rotate(i * 45f) {
                        drawDiamond(Offset(center.x, center.y - r * 0.90f), 5.dp.toPx(), GI.GoldDeep)
                    }
                }
            }

            // Lingkaran dalam
            val inner = r * 0.70f
            drawCircle(
                brush = Brush.radialGradient(
                    if (active) listOf(GI.GoldBright, GI.GoldDeep) else listOf(Color(0xFF5E687E), GI.SlateDeep),
                    center = center,
                    radius = inner
                ),
                radius = inner
            )
            drawCircle(GI.Gold, radius = inner, style = Stroke(1.5.dp.toPx()))
            drawSparkle(Offset(center.x, center.y - inner * 0.62f), 6.dp.toPx(), Color.White.copy(alpha = 0.7f))
        }

        Text(
            text = if (active) "ON" else "OFF",
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            color = if (active) GI.SlateDeep else GI.Parchment
        )
    }
}

@Composable
private fun GoldProgressBar(progress: Float, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.height(12.dp)) {
        val h = size.height
        val corner = CornerRadius(h / 2f, h / 2f)
        drawRoundRect(color = GI.SlateDeep.copy(alpha = 0.25f), cornerRadius = corner)
        val w = size.width * progress.coerceIn(0f, 1f)
        if (w > 0f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(GI.GoldDeep, GI.GoldBright)),
                size = Size(max(w, h), h),
                cornerRadius = corner
            )
        }
    }
}

@Composable
private fun GenshinTabBar(selected: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF141824))
            .drawBehind {
                drawLine(GI.Gold.copy(alpha = 0.6f), Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
            }
    ) {
        labels.forEachIndexed { i, label ->
            val sel = i == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(i) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (sel) DiamondIcon(GI.GoldBright, 9.dp) else Spacer(modifier = Modifier.height(9.dp))
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = label,
                    fontFamily = FontFamily.Serif,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 13.sp,
                    color = if (sel) GI.GoldBright else Color(0xFF8E96AB)
                )
            }
        }
    }
}

// ==========================================================================
// Laman 1: Studio Live (panggilan langsung + voice note)
// ==========================================================================

@Composable
private fun StudioPage(
    selectedPersona: String,
    onPersonaSelect: (String) -> Unit,
    isActive: Boolean,
    isTestMode: Boolean,
    isRecordingNote: Boolean,
    isPlayingNote: Boolean,
    onToggleCall: () -> Unit,
    onToggleTest: () -> Unit,
    onToggleRecord: () -> Unit,
    onTogglePlay: () -> Unit,
    onShare: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PersonaSelector(selected = selectedPersona, onSelect = onPersonaSelect)

        GenshinCard(title = "1. Live Call Mode") {
            OrbButton(active = isActive, onClick = onToggleCall)

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = if (isActive) "Live voice changer active" else "Tap to activate call mode",
                fontSize = 13.sp,
                color = if (isActive) GI.Teal else GI.SlateMuted
            )

            Spacer(modifier = Modifier.height(12.dp))

            GIButton(
                text = if (isTestMode) "Stop Live Test" else "Live Test (Hear Yourself)",
                container = if (isTestMode) GI.Teal else GI.Slate,
                onClick = onToggleTest
            )
        }

        GenshinCard(title = "2. Voice Note Preview & Share") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GIButton(
                    text = if (isRecordingNote) "Stop Rekam" else "Rekam Note",
                    modifier = Modifier.weight(1f),
                    container = if (isRecordingNote) GI.Danger else GI.Slate,
                    onClick = onToggleRecord
                )
                GIButton(
                    text = if (isPlayingNote) "Stop Putar" else "Putar Hasil",
                    modifier = Modifier.weight(1f),
                    container = if (isPlayingNote) GI.Teal else GI.Slate,
                    onClick = onTogglePlay
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            GIButton(
                text = "Kirim Voice Note ke WhatsApp",
                modifier = Modifier.fillMaxWidth(),
                container = GI.Teal,
                onClick = onShare
            )
        }
    }
}

// ==========================================================================
// Laman 2: Konversi File
// ==========================================================================

private fun formatTime(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(total / 60L, total % 60L)
}

private fun formatSize(bytes: Long): String = when {
    bytes <= 0L -> ""
    bytes < 1024L * 1024L -> "%.0f KB".format(bytes / 1024f)
    else -> "%.1f MB".format(bytes / (1024f * 1024f))
}

private fun codecLabel(mime: String): String = when (mime.lowercase()) {
    "audio/mpeg" -> "MP3"
    "audio/mp4a-latm" -> "AAC/M4A"
    "audio/vorbis" -> "OGG"
    "audio/opus" -> "OPUS"
    "audio/flac" -> "FLAC"
    "audio/raw" -> "WAV"
    "audio/3gpp", "audio/amr-wb" -> "AMR"
    else -> mime.substringAfter('/').uppercase()
}

@Composable
private fun FileConvertPage(
    selectedPersona: String,
    onPersonaSelect: (String) -> Unit,
    state: FileConvertState,
    onPick: () -> Unit,
    onConvert: () -> Unit,
    onCancel: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Int) -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        PersonaSelector(selected = selectedPersona, onSelect = onPersonaSelect)

        // ---- 1. Pilih file ----
        GenshinCard(title = "1. Pilih File Suara") {
            val info = state.info
            if (info == null) {
                Text(
                    text = "Belum ada file dipilih.\nDukungan: MP3, WAV, OGG, M4A/AAC, FLAC, OPUS",
                    fontSize = 12.sp,
                    color = GI.SlateMuted,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = info.name,
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = GI.Slate,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                val parts = listOfNotNull(
                    if (info.mime.isNotEmpty()) codecLabel(info.mime) else null,
                    if (info.sampleRate > 0) "%.1f kHz".format(info.sampleRate / 1000f) else null,
                    when (info.channels) {
                        0 -> null
                        1 -> "Mono"
                        2 -> "Stereo"
                        else -> "${info.channels} ch"
                    },
                    if (info.durationMs > 0L) formatTime(info.durationMs) else null,
                    formatSize(info.sizeBytes).ifEmpty { null }
                )
                Text(
                    text = parts.joinToString("  •  "),
                    fontSize = 12.sp,
                    color = GI.SlateMuted,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            GIButton(
                text = if (info == null) "Pilih File Suara" else "Ganti File",
                enabled = !state.converting,
                onClick = onPick
            )
        }

        // ---- 2. Konversi ----
        GenshinCard(title = "2. Konversi") {
            Text(text = "Suara hasil memakai profil", fontSize = 12.sp, color = GI.SlateMuted)
            Text(
                text = describePersona(selectedPersona),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = GI.Slate
            )
            if (selectedPersona == "Neutral") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Neutral tidak mengubah suara. Pilih MV atau FV di atas.",
                    fontSize = 11.sp,
                    color = GI.GoldDeep,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (state.converting) {
                GoldProgressBar(progress = state.progress, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Mengonversi… ${(state.progress * 100f).toInt()}%",
                    fontSize = 12.sp,
                    color = GI.Slate
                )
                Spacer(modifier = Modifier.height(10.dp))
                GIButton(text = "Batalkan", container = GI.Danger, onClick = onCancel)
            } else {
                GIButton(
                    text = "Mulai Konversi",
                    modifier = Modifier.fillMaxWidth(),
                    container = GI.Teal,
                    enabled = state.uri != null,
                    onClick = onConvert
                )
            }

            state.error?.let { msg ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    color = GI.Danger,
                    textAlign = TextAlign.Center
                )
            }
        }

        // ---- 3. Hasil ----
        if (state.resultFile != null) {
            GenshinCard(title = "3. Hasil Konversi") {
                Text(
                    text = state.resultSource,
                    fontSize = 12.sp,
                    color = GI.SlateMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = describePersona(state.resultPersona),
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = GI.Slate
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    GIButton(
                        text = if (state.isPlaying) "Jeda" else "Putar Hasil",
                        container = if (state.isPlaying) GI.Teal else GI.Slate,
                        onClick = onTogglePlay
                    )
                    Text(
                        text = "${formatTime(state.playPosMs.toLong())} / ${formatTime(state.resultDurationMs)}",
                        fontSize = 13.sp,
                        color = GI.Slate
                    )
                }

                val dur = max(state.resultDurationMs, 1L).toFloat()
                Slider(
                    value = state.playPosMs.toFloat().coerceIn(0f, dur),
                    onValueChange = { onSeek(it.toInt()) },
                    valueRange = 0f..dur,
                    modifier = Modifier.fillMaxWidth(),
                    colors = SliderDefaults.colors(
                        thumbColor = GI.GoldDeep,
                        activeTrackColor = GI.Slate,
                        inactiveTrackColor = GI.ParchmentLine
                    )
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GIButton(
                        text = if (state.saving) "Menyimpan…" else "Simpan",
                        modifier = Modifier.weight(1f),
                        container = GI.Gold,
                        content = GI.SlateDeep,
                        enabled = !state.saving,
                        onClick = onSave
                    )
                    GIButton(
                        text = "Bagikan",
                        modifier = Modifier.weight(1f),
                        container = GI.Teal,
                        enabled = !state.saving,
                        onClick = onShare
                    )
                }

                state.savedAudio?.let { saved ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Tersimpan di ${saved.location}",
                        fontSize = 11.sp,
                        color = GI.Teal,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
