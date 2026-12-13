package com.sa2010sl

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ============================================================================
// 1. PALET WARNA SOFT B (BABY BLUE)
// ============================================================================
object SoftBColors {
    val MainBackground = Color(0xFFF0F7FF)   // Putih kebiruan adem
    val PrimaryButton = Color(0xFFA8D8FF)    // Biru Muda
    val SecondaryButton = Color(0xFFB5F0D6)  // Mint
    val WarningButton = Color(0xFFFFC9B5)    // Peach Soft (tanpa merah menyala)
    val TextPrimary = Color(0xFF4A5A6A)      // Abu Kebiruan (bukan hitam pekat)
    val TextMuted = Color(0xFF7B8D9E)        // Abu Kebiruan lembut
    val BubbleChild = Color(0xFFFFFFFF)      // Gelembung Anak: Putih
    val BubblePlayer = Color(0xFFA8D8FF)     // Gelembung Pemain: Biru Muda
    val StatTrack = Color(0xFFDCEBFA)        // Jalur bar statistik
    val GoldSoft = Color(0xFFFFE599)         // Koin Bintang pastel
    val ShadowColor = Color(0x264A5A6A)      // Bayangan mengambang lembut
}

// ============================================================================
// 2. MODEL DATA GAME (FASE UMUR, EKSPRESI, CHAT, & STATISTIK)
// ============================================================================
enum class AgePhase(val label: String, val ageRange: String, val requiredGrowth: Int) {
    BAYI("Bayi", "0 - 1 Tahun", 100),
    BALITA("Balita", "2 - 5 Tahun", 100),
    ANAK_SD("Anak SD", "6 - 12 Tahun", 100),
    REMAJA("Remaja", "13 - 17 Tahun", 100),
    DEWASA("Dewasa", "18+ Tahun", 100);

    fun nextPhase(): AgePhase? {
        val values = entries
        return if (ordinal + 1 < values.size) values[ordinal + 1] else null
    }
}

enum class ChildExpression {
    NORMAL,
    SENANG,
    LAPAR,
    LESU_KRITIS,
    SAKIT_PARAH
}

enum class ActionType {
    MAKAN, MANDI, MAIN, TIDUR, OBAT, NGOBROL
}

data class ChatChoice(
    val text: String,
    val affectionDelta: Int,
    val growthDelta: Int,
    val coinReward: Int,
    val childReaction: String
)

data class ChatScenario(
    val id: Int,
    val phaseFilter: AgePhase?, // null = berlaku untuk semua umur
    val childPrompt: String,
    val choices: List<ChatChoice>
)

data class ChatMessage(
    val id: Long,
    val text: String,
    val isFromChild: Boolean,
    val timestampText: String
)

// Bank Pertanyaan & Obrolan Anak
object ChatRepository {
    val scenarios = listOf(
        ChatScenario(
            id = 1,
            phaseFilter = null,
            childPrompt = "Tadi aku mimpi buruk... gelap banget...",
            choices = listOf(
                ChatChoice("Sini peluk, ada aku di sini", 15, 8, 10, "Hehe... hangat. Makasih ya udah nemenin aku!"),
                ChatChoice("Mimpi doang kok, tenang ya", 5, 2, 3, "Iya sih... tapi tadi kaget dikit."),
                ChatChoice("Bobo lagi yuk, aku temenin", 12, 6, 8, "Oke! Jangan pergi dulu ya sebelum aku merem.")
            )
        ),
        ChatScenario(
            id = 2,
            phaseFilter = null,
            childPrompt = "Menurutmu, hari ini aku udah jadi anak yang baik belum?",
            choices = listOf(
                ChatChoice("Banget! Aku bangga sama kamu", 16, 10, 12, "Yeay! Besok aku bakal berusaha lebih baik lagi!"),
                ChatChoice("Lumayan, jangan lupa mandi ya", 8, 4, 5, "Hehe siap! Nanti aku mandi kok."),
                ChatChoice("Yang penting kamu sehat terus", 12, 6, 8, "Iya! Aku bakal jaga kesehatan.")
            )
        ),
        ChatScenario(
            id = 3,
            phaseFilter = AgePhase.BAYI,
            childPrompt = "Aaa... uuu... *menggapai tanganmu sambil menguap*",
            choices = listOf(
                ChatChoice("Pegang tangan mungilnya lembut", 15, 8, 10, "*Tersenyum lebar dan menggenggam jarimu erat*"),
                ChatChoice("Nyanyikan lagu nina bobo pelan", 14, 7, 10, "*Matanya mulai meredup nyaman mendengar suaramu*")
            )
        ),
        ChatScenario(
            id = 4,
            phaseFilter = AgePhase.BALITA,
            childPrompt = "Kenapa awan di langit warnanya putih kayak kapas?",
            choices = listOf(
                ChatChoice("Biar langitnya empuk buat tempat tidur burung!", 15, 8, 10, "Wah! Pasti burung-burungnya bobo nyenyak ya!"),
                ChatChoice("Itu kumpulan uap air yang berkumpul di atas", 10, 6, 8, "Ooh gitu! Keren banget ya alam semesta.")
            )
        ),
        ChatScenario(
            id = 5,
            phaseFilter = AgePhase.ANAK_SD,
            childPrompt = "Tadi di sekolah temanku bawa bekal lucu banget, aku juga pengen...",
            choices = listOf(
                ChatChoice("Besok kita buat bekal spesial bareng!", 16, 10, 12, "Serius?! Aku mau bentuk beruang ya!"),
                ChatChoice("Yang penting makanannya bergizi ya", 6, 3, 5, "Iya sih, tapi sekali-kali lucu boleh kan?")
            )
        ),
        ChatScenario(
            id = 6,
            phaseFilter = AgePhase.REMAJA,
            childPrompt = "Kadang aku bingung nanti kalau udah dewasa mau jadi apa...",
            choices = listOf(
                ChatChoice("Pelan-pelan aja, eksplor hal yang kamu suka", 16, 10, 15, "Makasih udah nggak maksa aku. Rasanya lega banget."),
                ChatChoice("Yang penting rajin belajar dari sekarang", 7, 4, 6, "Iya, aku lagi coba atur jadwal belajarku kok.")
            )
        ),
        ChatScenario(
            id = 7,
            phaseFilter = AgePhase.DEWASA,
            childPrompt = "Makasih ya udah ngerawat aku dari kecil sampai sekarang...",
            choices = listOf(
                ChatChoice("Merawatmu adalah kebahagiaan terbesarku", 20, 10, 20, "Aku bakal selalu ingat semua kebaikan dan perhatianmu!"),
                ChatChoice("Sekarang giliranmu melangkah meraih mimpi", 18, 10, 20, "Siap! Doakan langkahku selalu lancar ya.")
            )
        )
    )
}

// ============================================================================
// 3. ACTIVITY UTAMA & NAVIGASI LAYAR
// ============================================================================
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = SoftBColors.MainBackground
                ) {
                    LangkahKecilApp()
                }
            }
        }
    }
}

// ============================================================================
// 4. LOGIKA UTAMA & STATE GAME (ANTI-SPAM, WAKTU NYATA HP, & UI)
// ============================================================================
@Composable
fun LangkahKecilApp() {
    val scope = rememberCoroutineScope()

    // Status Setup Awal (Penamaan Anak)
    var isGameStarted by remember { mutableStateOf(false) }
    var childName by remember { mutableStateOf("Mochi") }

    // 5 Statistik Utama Anak (0..100)
    var kenyang by remember { mutableFloatStateOf(75f) }
    var bersih by remember { mutableFloatStateOf(80f) }
    var energi by remember { mutableFloatStateOf(80f) }
    var kasihSayang by remember { mutableFloatStateOf(70f) }
    var poinTumbuh by remember { mutableIntStateOf(0) }

    // Fase Umur & Ekonomi (Koin Bintang)
    var currentPhase by remember { mutableStateOf(AgePhase.BAYI) }
    var starCoins by remember { mutableIntStateOf(60) } // Modal awal cukup untuk 1x darurat RS

    // Ekspresi & Animasi Karakter
    var expression by remember { mutableStateOf(ChildExpression.NORMAL) }
    var isWearingTowel by remember { mutableStateOf(false) }
    var floatingBubbleText by remember { mutableStateOf("Halo! Senang bertemu denganmu~") }
    var showFloatingBubble by remember { mutableStateOf(true) }

    // Pelacak Anti-Spam Aksi
    var consecutiveEatWithoutBath by remember { mutableIntStateOf(0) }
    var consecutivePlayWithoutSleep by remember { mutableIntStateOf(0) }

    // Sistem Waktu Nyata HP (Real-time + Simulasi Jam untuk Pengujian)
    var lastCareTimestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var simulatedExtraHours by remember { mutableFloatStateOf(0f) }
    var elapsedHours by remember { mutableFloatStateOf(0f) }
    var isSickState by remember { mutableStateOf(false) }     // Jam >= 20
    var isHospitalState by remember { mutableStateOf(false) } // Jam >= 24

    // Overlay Adegan Khusus
    var isBathingScene by remember { mutableStateOf(false) }
    var isSleepingScene by remember { mutableStateOf(false) }
    var isChatOpen by remember { mutableStateOf(false) }
    var showAgeUpModal by remember { mutableStateOf(false) }
    var isWatchingAd by remember { mutableStateOf(false) }

    // Sistem Chat & Pertanyaan
    val chatMessages = remember {
        mutableStateListOf(
            ChatMessage(1L, "Halo! Aku senang kamu ada di sini.", true, "Baru saja")
        )
    }
    var activeScenario by remember { mutableStateOf<ChatScenario?>(ChatRepository.scenarios.first()) }
    var hasUnreadMessage by remember { mutableStateOf(true) }

    // Animasi Loncat Karakter ala Blue Archive
    val hopOffset = remember { Animatable(0f) }
    fun triggerCharacterHop() {
        scope.launch {
            hopOffset.snapTo(0f)
            hopOffset.animateTo(
                targetValue = -18f,
                animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing)
            )
            hopOffset.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        }
    }

    // Helper menampilkan gelembung chat di atas kepala anak dengan efek pop
    fun showHeadBubble(message: String) {
        scope.launch {
            showFloatingBubble = false
            delay(60)
            floatingBubbleText = message
            showFloatingBubble = true
            triggerCharacterHop()
        }
    }

    // Evaluasi Ekspresi Otomatis berdasarkan Kondisi & Waktu
    fun updateExpressionFromState() {
        val nextExp = when {
            isSickState || elapsedHours >= 20f -> ChildExpression.SAKIT_PARAH
            elapsedHours >= 15f || kenyang < 20f || energi < 15f -> ChildExpression.LESU_KRITIS
            elapsedHours >= 7f || kenyang < 45f -> ChildExpression.LAPAR
            kenyang >= 75f && bersih >= 75f && kasihSayang >= 75f -> ChildExpression.SENANG
            else -> ChildExpression.NORMAL
        }
        if (nextExp != expression) {
            expression = nextExp
            triggerCharacterHop()
        }
    }

    // Cek Syarat Naik Umur (Anti-Instan)
    fun checkAgeUpEligibility() {
        val next = currentPhase.nextPhase()
        if (poinTumbuh >= currentPhase.requiredGrowth) {
            if (bersih >= 70f && kasihSayang >= 60f && !isSickState && expression != ChildExpression.LESU_KRITIS) {
                if (next != null) {
                    showAgeUpModal = true
                }
            } else if (bersih < 70f) {
                showHeadBubble("Poin tumbuhku penuh, tapi aku masih kotor (Bersih < 70)...")
            } else if (kasihSayang < 60f) {
                showHeadBubble("Aku mau tumbuh besar, tapi ajak aku ngobrol/main dulu (Kasih Sayang < 60)...")
            }
        }
    }

    // Loop Waktu Nyata HP (Berjalan terus mengecek selisih waktu nyata + simulasi)
    LaunchedEffect(isGameStarted, lastCareTimestamp, simulatedExtraHours, isHospitalState) {
        if (!isGameStarted || isHospitalState) return@LaunchedEffect
        while (true) {
            val realDiffMillis = System.currentTimeMillis() - lastCareTimestamp
            val realHours = realDiffMillis / (1000f * 60f * 60f)
            val totalHours = realHours + simulatedExtraHours
            elapsedHours = totalHours

            // Terapkan efek waktu sesuai GDD Bagian 7
            when {
                totalHours >= 24f -> {
                    // 24 Jam: Kondisi Darurat Soft (Rumah Sakit)
                    isHospitalState = true
                    isSickState = true
                    expression = ChildExpression.SAKIT_PARAH
                }
                totalHours >= 20f -> {
                    // 20 Jam: Kondisi Sakit (Menolak makan, wajib obat)
                    if (!isSickState) {
                        isSickState = true
                        showHeadBubble("Perutku sakit banget... nggak kuat makan...")
                    }
                    kenyang = (kenyang - 0.15f).coerceAtLeast(5f)
                    energi = (energi - 0.15f).coerceAtLeast(10f)
                }
                totalHours >= 15f -> {
                    // 15 Jam: Kondisi Kritis
                    kenyang = (kenyang - 0.12f).coerceAtLeast(12f)
                    energi = (energi - 0.12f).coerceAtLeast(15f)
                    kasihSayang = (kasihSayang - 0.1f).coerceAtLeast(20f)
                    if (expression != ChildExpression.LESU_KRITIS) {
                        showHeadBubble("Lemas banget... tolong perhatikan aku...")
                    }
                }
                totalHours >= 7f -> {
                    // 7 - 9 Jam: Kondisi Lapar
                    kenyang = (kenyang - 0.08f).coerceAtLeast(25f)
                    if (expression != ChildExpression.LAPAR) {
                        showHeadBubble("Laper...")
                    }
                }
                else -> {
                    // 0 - 7 Jam: Kondisi Aman (penurunan perlahan alami)
                    kenyang = (kenyang - 0.02f).coerceAtLeast(0f)
                    kasihSayang = (kasihSayang - 0.01f).coerceAtLeast(0f)
                }
            }
            updateExpressionFromState()
            delay(1000L)
        }
    }

    // Reset waktu saat pemain melakukan aksi perawatan aktif
    fun resetTensionTimer() {
        lastCareTimestamp = System.currentTimeMillis()
        simulatedExtraHours = 0f
        elapsedHours = 0f
    }

    // Memicu skenario chat baru secara berkala
    fun triggerNewChatScenario() {
        val eligible = ChatRepository.scenarios.filter {
            it.phaseFilter == null || it.phaseFilter == currentPhase
        }
        val picked = eligible.randomOrNull() ?: ChatRepository.scenarios.first()
        activeScenario = picked
        chatMessages.add(
            ChatMessage(
                id = System.currentTimeMillis(),
                text = picked.childPrompt,
                isFromChild = true,
                timestampText = "Baru saja"
            )
        )
        hasUnreadMessage = true
    }

    // Handler 6 Tombol Aksi Utama
    fun handleAction(action: ActionType) {
        if (isHospitalState || isBathingScene || isSleepingScene) return

        when (action) {
            ActionType.MAKAN -> {
                // Aturan Jam ke-20: Menolak makan jika sakit
                if (isSickState) {
                    showHeadBubble("Perutku sakit... kasih Obat dulu sebelum makan ya...")
                    return
                }
                // Anti-spam makan tanpa mandi
                if (consecutiveEatWithoutBath >= 2 || bersih < 25f) {
                    bersih = (bersih - 10f).coerceAtLeast(0f)
                    showHeadBubble("Badanku lengket banget! Mandi dulu dong, poin tumbuh nggak masuk nih...")
                    updateExpressionFromState()
                    return
                }

                isWearingTowel = false
                kenyang = (kenyang + 25f).coerceAtMost(100f)
                bersih = (bersih - 8f).coerceAtLeast(0f)
                poinTumbuh += 5
                starCoins += 3
                consecutiveEatWithoutBath++
                resetTensionTimer()
                showHeadBubble("Nyam nyam~ Enak sekali! (+5 Poin Tumbuh)")
                updateExpressionFromState()
                checkAgeUpEligibility()
            }

            ActionType.MANDI -> {
                // Adegan Sensor Kamar Mandi (Aman & Lucu)
                scope.launch {
                    isBathingScene = true
                    delay(2600L)
                    isBathingScene = false
                    isWearingTowel = true
                    bersih = 100f
                    poinTumbuh += 3
                    starCoins += 2
                    consecutiveEatWithoutBath = 0
                    resetTensionTimer()
                    showHeadBubble("Byur~ Segar dan wangi! Handuknya hangat~ (+3 Poin Tumbuh)")
                    updateExpressionFromState()
                    checkAgeUpEligibility()
                }
            }

            ActionType.MAIN -> {
                if (isSickState) {
                    showHeadBubble("Aku lagi sakit, belum kuat main... kasih Obat dulu ya.")
                    return
                }
                // Anti-spam main tanpa tidur
                if (consecutivePlayWithoutSleep >= 2 || energi < 25f) {
                    energi = (energi - 12f).coerceAtLeast(0f)
                    kasihSayang = (kasihSayang - 5f).coerceAtLeast(0f)
                    showHeadBubble("Capek banget... aku mau bobo dulu, jangan diajak main terus...")
                    updateExpressionFromState()
                    return
                }

                isWearingTowel = false
                kasihSayang = (kasihSayang + 20f).coerceAtMost(100f)
                energi = (energi - 18f).coerceAtLeast(0f)
                bersih = (bersih - 12f).coerceAtLeast(0f)
                poinTumbuh += 5
                starCoins += 4
                consecutivePlayWithoutSleep++
                resetTensionTimer()
                showHeadBubble("Yeay! Main bareng kamu seru banget! (+5 Poin Tumbuh)")
                if (!hasUnreadMessage && (0..100).random() < 45) {
                    triggerNewChatScenario()
                }
                updateExpressionFromState()
                checkAgeUpEligibility()
            }

            ActionType.TIDUR -> {
                scope.launch {
                    isSleepingScene = true
                    delay(2200L)
                    isSleepingScene = false
                    isWearingTowel = false
                    energi = 100f
                    poinTumbuh += 3
                    starCoins += 2
                    consecutivePlayWithoutSleep = 0
                    resetTensionTimer()
                    showHeadBubble("Hoaaam~ Tidurku nyenyak banget! (+3 Poin Tumbuh)")
                    updateExpressionFromState()
                    checkAgeUpEligibility()
                }
            }

            ActionType.OBAT -> {
                if (!isSickState && expression != ChildExpression.LESU_KRITIS) {
                    showHeadBubble("Aku lagi sehat kok! Nggak perlu minum obat~")
                    return
                }
                isSickState = false
                kenyang = maxOf(kenyang, 55f)
                energi = maxOf(energi, 60f)
                resetTensionTimer()
                showHeadBubble("Pahit dikit, tapi perutku udah enakan! Makasih ya~")
                updateExpressionFromState()
            }

            ActionType.NGOBROL -> {
                hasUnreadMessage = false
                if (activeScenario == null) {
                    triggerNewChatScenario()
                    hasUnreadMessage = false
                }
                isChatOpen = true
            }
        }
    }

    // ========================================================================
    // TAMPILAN ANTARMUKA (PORTRAIT)
    // ========================================================================
    if (!isGameStarted) {
        NamingWelcomeScreen(
            initialName = childName,
            onStartGame = { chosenName ->
                childName = chosenName.ifBlank { "Mochi" }
                kenyang = 80f
                bersih = 85f
                energi = 85f
                kasihSayang = 75f
                poinTumbuh = 0
                currentPhase = AgePhase.BAYI
                isSickState = false
                isHospitalState = false
                isWearingTowel = false
                resetTensionTimer()
                isGameStarted = true
                showHeadBubble("Halo! Namaku $childName. Tolong rawat aku ya!")
            }
        )
        return
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBColors.MainBackground)
            .statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // ----------------------------------------------------------------
            // BAGIAN ATAS: BAR STATISTIK & INDIKATOR UMUR / FASE + WAKTU HP
            // ----------------------------------------------------------------
            TopHudSection(
                childName = childName,
                phase = currentPhase,
                poinTumbuh = poinTumbuh,
                kenyang = kenyang,
                bersih = bersih,
                energi = energi,
                kasihSayang = kasihSayang,
                starCoins = starCoins,
                elapsedHours = elapsedHours,
                onFastForwardHours = { addHours ->
                    simulatedExtraHours += addHours
                }
            )

            // ----------------------------------------------------------------
            // BAGIAN TENGAH: KARAKTER ANAK & GELEMBUNG CHAT DI ATAS KEPALA
            // ----------------------------------------------------------------
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                // Lingkaran latar lembut di belakang karakter
                Box(
                    modifier = Modifier
                        .size(250.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.9f),
                                    SoftBColors.PrimaryButton.copy(alpha = 0.18f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Gelembung Chat Mengambang di Atas Kepala Anak (Pop-in Animation)
                    AnimatedVisibility(
                        visible = showFloatingBubble,
                        enter = scaleIn(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeIn(tween(180)),
                        exit = scaleOut(tween(120)) + fadeOut(tween(120))
                    ) {
                        ChildHeadChatBubble(text = floatingBubbleText)
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Karakter Anak (1 Pose Dasar + 5 Ekspresi Fade 0.3s + Lompatan Blue Archive)
                    Box(
                        modifier = Modifier
                            .offset(y = hopOffset.value.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                triggerCharacterHop()
                                val tapLines = listOf(
                                    "Hehe, geli tau~",
                                    "Aku senang kamu perhatiin aku!",
                                    "Ada apa? Mau main bareng?",
                                    "Hmm~ hangat rasanya!"
                                )
                                showHeadBubble(tapLines.random())
                            }
                    ) {
                        Crossfade(
                            targetState = expression,
                            animationSpec = tween(durationMillis = 300), // Transisi fade 0.3 detik
                            label = "expression_crossfade"
                        ) { currentExp ->
                            ChildCharacterCanvas(
                                phase = currentPhase,
                                expression = currentExp,
                                isWearingTowel = isWearingTowel,
                                modifier = Modifier.size(220.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Label Kondisi & Fase Kecil di Bawah Kaki Karakter
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.85f),
                        shadowElevation = 2.dp
                    ) {
                        val conditionLabel = when (expression) {
                            ChildExpression.NORMAL -> "Kondisi: Tenang & Nyaman"
                            ChildExpression.SENANG -> "Kondisi: Sangat Bahagia ✨"
                            ChildExpression.LAPAR -> "Kondisi: Mulai Lapar 🍼"
                            ChildExpression.LESU_KRITIS -> "Kondisi: Lesu / Kritis ⚠️"
                            ChildExpression.SAKIT_PARAH -> "Kondisi: Sakit Perut (Butuh Obat) 💊"
                        }
                        Text(
                            text = conditionLabel,
                            color = SoftBColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // ----------------------------------------------------------------
            // BAGIAN BAWAH: 6 TOMBOL AKSI KAPSUL (PILL) DENGAN BAYANGAN HALUS
            // ----------------------------------------------------------------
            BottomActionGrid(
                isSick = isSickState,
                hasUnreadChat = hasUnreadMessage,
                onActionClick = { handleAction(it) }
            )
        }

        // ====================================================================
        // OVERLAY 1: ADEGAN SENSOR KAMAR MANDI (AMAN & LUCU)
        // ====================================================================
        AnimatedVisibility(
            visible = isBathingScene,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(250))
        ) {
            BathroomCensoredOverlay(childName = childName)
        }

        // ====================================================================
        // OVERLAY 2: ADEGAN TIDUR NYENYAK
        // ====================================================================
        AnimatedVisibility(
            visible = isSleepingScene,
            enter = fadeIn(tween(250)),
            exit = fadeOut(tween(250))
        ) {
            SleepingCozyOverlay(childName = childName)
        }

        // ====================================================================
        // OVERLAY 3: LAYAR CHAT WHATSAPP-STYLE (TANYA JAWAB EMPATIK)
        // ====================================================================
        AnimatedVisibility(
            visible = isChatOpen,
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.95f),
            exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.95f)
        ) {
            WhatsAppChatOverlay(
                childName = childName,
                phase = currentPhase,
                expression = expression,
                messages = chatMessages,
                activeScenario = activeScenario,
                onSelectChoice = { choice ->
                    chatMessages.add(
                        ChatMessage(
                            id = System.currentTimeMillis(),
                            text = choice.text,
                            isFromChild = false,
                            timestampText = "Baru saja"
                        )
                    )
                    kasihSayang = (kasihSayang + choice.affectionDelta).coerceAtMost(100f)
                    poinTumbuh += choice.growthDelta
                    starCoins += choice.coinReward
                    activeScenario = null
                    resetTensionTimer()

                    scope.launch {
                        delay(450L)
                        chatMessages.add(
                            ChatMessage(
                                id = System.currentTimeMillis() + 1,
                                text = choice.childReaction,
                                isFromChild = true,
                                timestampText = "Baru saja"
                            )
                        )
                        updateExpressionFromState()
                        checkAgeUpEligibility()
                    }
                },
                onRequestNewTopic = {
                    triggerNewChatScenario()
                    hasUnreadMessage = false
                },
                onClose = {
                    isChatOpen = false
                }
            )
        }

        // ====================================================================
        // OVERLAY 4: MODAL NAIK UMUR (ANTI-INSTAN)
        // ====================================================================
        if (showAgeUpModal) {
            val nextPhase = currentPhase.nextPhase()
            if (nextPhase != null) {
                AgeUpCelebrationModal(
                    childName = childName,
                    oldPhase = currentPhase,
                    newPhase = nextPhase,
                    onConfirm = {
                        currentPhase = nextPhase
                        poinTumbuh = 0
                        starCoins += 25
                        showAgeUpModal = false
                        triggerNewChatScenario()
                        showHeadBubble("Wah! Sekarang aku sudah masuk fase ${nextPhase.label}!")
                    }
                )
            }
        }

        // ====================================================================
        // OVERLAY 5: SISTEM RUMAH SAKIT VERSI SOFT (JAM KE-24)
        // ====================================================================
        if (isHospitalState) {
            SoftHospitalOverlay(
                childName = childName,
                starCoins = starCoins,
                isWatchingAd = isWatchingAd,
                onPayWithCoins = {
                    if (starCoins >= 50) {
                        starCoins -= 50
                        poinTumbuh /= 2 // Poin tumbuh berkurang setengah sesuai GDD
                        isHospitalState = false
                        isSickState = false
                        kenyang = 65f
                        bersih = 75f
                        energi = 75f
                        kasihSayang = 65f
                        resetTensionTimer()
                        showHeadBubble("Makasih udah nyelamatin aku... aku janji bakal jaga kesehatan.")
                    }
                },
                onWatchAdRescue = {
                    scope.launch {
                        isWatchingAd = true
                        delay(3000L) // Simulasi menonton iklan 1x
                        isWatchingAd = false
                        poinTumbuh /= 2
                        isHospitalState = false
                        isSickState = false
                        kenyang = 65f
                        bersih = 75f
                        energi = 75f
                        kasihSayang = 65f
                        resetTensionTimer()
                        showHeadBubble("Syukurlah aku udah boleh pulang dari Rumah Sakit~")
                    }
                },
                onFosterCareNewGame = {
                    // Dititipkan ke Panti / dirawat orang lain -> mulai baru dengan anak baru
                    isHospitalState = false
                    isSickState = false
                    isGameStarted = false
                }
            )
        }
    }
}

// ============================================================================
// 5. KOMPONEN UI: LAYAR PENAMAAN ANAK DI AWAL PERMAINAN
// ============================================================================
@Composable
fun NamingWelcomeScreen(
    initialName: String,
    onStartGame: (String) -> Unit
) {
    var nameInput by remember { mutableStateOf(initialName) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBColors.MainBackground)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(32.dp), ambientColor = SoftBColors.ShadowColor)
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ChildCharacterCanvas(
                phase = AgePhase.BAYI,
                expression = ChildExpression.SENANG,
                isWearingTowel = false,
                modifier = Modifier.size(140.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Langkah Kecil",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = SoftBColors.TextPrimary
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Rawat buah hatimu dengan lembut dari bayi hingga dewasa. Siapa nama yang ingin kamu berikan?",
                fontSize = 14.sp,
                color = SoftBColors.TextMuted,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = nameInput,
                onValueChange = { if (it.length <= 16) nameInput = it },
                singleLine = true,
                shape = CircleShape,
                placeholder = { Text("Ketik nama anak...", color = SoftBColors.TextMuted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SoftBColors.PrimaryButton,
                    unfocusedBorderColor = SoftBColors.StatTrack,
                    focusedTextColor = SoftBColors.TextPrimary,
                    unfocusedTextColor = SoftBColors.TextPrimary,
                    focusedContainerColor = SoftBColors.MainBackground,
                    unfocusedContainerColor = SoftBColors.MainBackground
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(22.dp))

            SoftBouncyPillButton(
                text = "Mulai Merawat",
                backgroundColor = SoftBColors.PrimaryButton,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                onClick = { onStartGame(nameInput.trim()) }
            )
        }
    }
}

// ============================================================================
// 6. KOMPONEN UI: BAGIAN ATAS (BAR STAT & INDIKATOR FASE / WAKTU)
// ============================================================================
@Composable
fun TopHudSection(
    childName: String,
    phase: AgePhase,
    poinTumbuh: Int,
    kenyang: Float,
    bersih: Float,
    energi: Float,
    kasihSayang: Float,
    starCoins: Int,
    elapsedHours: Float,
    onFastForwardHours: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(28.dp), ambientColor = SoftBColors.ShadowColor)
            .clip(RoundedCornerShape(28.dp))
            .background(Color.White)
            .padding(14.dp)
    ) {
        // Baris 1: Nama, Fase Umur, & Koin Bintang
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = SoftBColors.PrimaryButton.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = phase.label,
                        color = SoftBColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = childName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SoftBColors.TextPrimary
                    )
                    Text(
                        text = phase.ageRange,
                        fontSize = 11.sp,
                        color = SoftBColors.TextMuted
                    )
                }
            }

            // Koin Bintang (Untuk biaya darurat RS)
            Surface(
                shape = CircleShape,
                color = SoftBColors.GoldSoft.copy(alpha = 0.55f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "★", color = Color(0xFFD49B00), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "$starCoins Koin",
                        color = SoftBColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Baris 2: Bar Poin Tumbuh (Syarat Naik Umur)
        val growthProgress by animateFloatAsState(
            targetValue = (poinTumbuh.toFloat() / phase.requiredGrowth).coerceIn(0f, 1f),
            animationSpec = tween(450),
            label = "growth_bar"
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Poin Tumbuh",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = SoftBColors.TextPrimary
            )
            Text(
                text = "$poinTumbuh / ${phase.requiredGrowth} (Syarat Naik: Bersih ≥70, Sayang ≥60)",
                fontSize = 10.sp,
                color = SoftBColors.TextMuted
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape)
                .background(SoftBColors.StatTrack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(growthProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(SoftBColors.PrimaryButton, SoftBColors.SecondaryButton)
                        )
                    )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Baris 3: 4 Statistik Utama (Kenyang, Bersih, Energi, Kasih Sayang)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmoothStatPill(
                label = "Kenyang",
                value = kenyang,
                fillColor = SoftBColors.PrimaryButton,
                modifier = Modifier.weight(1f)
            )
            SmoothStatPill(
                label = "Bersih",
                value = bersih,
                fillColor = SoftBColors.SecondaryButton,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SmoothStatPill(
                label = "Energi",
                value = energi,
                fillColor = Color(0xFFC7CEEA),
                modifier = Modifier.weight(1f)
            )
            SmoothStatPill(
                label = "Sayang",
                value = kasihSayang,
                fillColor = SoftBColors.WarningButton,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Baris 4: Indikator Waktu Nyata HP + Tombol Uji Cepat Waktu (+4j / +8j)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(SoftBColors.MainBackground)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val formattedHours = String.format("%.1f", elapsedHours)
            Text(
                text = "⏱ Waktu Tanpa Rawat: $formattedHours Jam",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (elapsedHours >= 15f) Color(0xFFD96B43) else SoftBColors.TextPrimary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MiniTimeChip(label = "+4j") { onFastForwardHours(4f) }
                MiniTimeChip(label = "+8j") { onFastForwardHours(8f) }
            }
        }
    }
}

@Composable
fun SmoothStatPill(
    label: String,
    value: Float,
    fillColor: Color,
    modifier: Modifier = Modifier
) {
    // Animasi geser perlahan saat bar stat naik / turun
    val animatedProgress by animateFloatAsState(
        targetValue = (value / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "stat_$label"
    )
    val barColor = if (value < 30f) SoftBColors.WarningButton else fillColor

    Column(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = SoftBColors.TextPrimary
            )
            Text(
                text = "${value.toInt()}%",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = SoftBColors.TextMuted
            )
        }
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(9.dp)
                .clip(CircleShape)
                .background(SoftBColors.StatTrack)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor)
            )
        }
    }
}

@Composable
fun MiniTimeChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(SoftBColors.PrimaryButton.copy(alpha = 0.55f))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = SoftBColors.TextPrimary
        )
    }
}

// ============================================================================
// 7. GELEMBUNG CHAT DI ATAS KEPALA ANAK (UJUNG MEMBULAT + EKOR KECIL)
// ============================================================================
@Composable
fun ChildHeadChatBubble(text: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .shadow(6.dp, RoundedCornerShape(24.dp), ambientColor = SoftBColors.ShadowColor)
                .clip(RoundedCornerShape(24.dp))
                .background(SoftBColors.BubbleChild)
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Text(
                text = text,
                color = SoftBColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
        // Ekor kecil membulat di bawah gelembung
        Canvas(modifier = Modifier.size(width = 18.dp, height = 9.dp)) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                quadraticTo(size.width * 0.65f, size.height, size.width * 0.5f, size.height)
                quadraticTo(size.width * 0.35f, size.height, 0f, 0f)
                close()
            }
            drawPath(path = path, color = SoftBColors.BubbleChild)
        }
    }
}

// ============================================================================
// 8. BAGIAN BAWAH: 6 TOMBOL AKSI KAPSUL + ANIMASI MEMBAL (0.9 -> 1.05 -> 1.0)
// ============================================================================
@Composable
fun BottomActionGrid(
    isSick: Boolean,
    hasUnreadChat: Boolean,
    onActionClick: (ActionType) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Baris 1: Makan, Mandi, Main
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ActionPillItem(
                label = "Makan",
                action = ActionType.MAKAN,
                color = if (isSick) SoftBColors.WarningButton else SoftBColors.PrimaryButton,
                modifier = Modifier.weight(1f),
                onClick = { onActionClick(ActionType.MAKAN) }
            )
            ActionPillItem(
                label = "Mandi",
                action = ActionType.MANDI,
                color = SoftBColors.SecondaryButton,
                modifier = Modifier.weight(1f),
                onClick = { onActionClick(ActionType.MANDI) }
            )
            ActionPillItem(
                label = "Main",
                action = ActionType.MAIN,
                color = SoftBColors.PrimaryButton,
                modifier = Modifier.weight(1f),
                onClick = { onActionClick(ActionType.MAIN) }
            )
        }

        // Baris 2: Tidur, Obat, Ngobrol
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ActionPillItem(
                label = "Tidur",
                action = ActionType.TIDUR,
                color = SoftBColors.SecondaryButton,
                modifier = Modifier.weight(1f),
                onClick = { onActionClick(ActionType.TIDUR) }
            )
            ActionPillItem(
                label = "Obat",
                action = ActionType.OBAT,
                color = if (isSick) SoftBColors.WarningButton else SoftBColors.SecondaryButton,
                badgeText = if (isSick) "Wajib!" else null,
                modifier = Modifier.weight(1f),
                onClick = { onActionClick(ActionType.OBAT) }
            )
            ActionPillItem(
                label = "Ngobrol",
                action = ActionType.NGOBROL,
                color = SoftBColors.PrimaryButton,
                badgeText = if (hasUnreadChat) "1 Pesan" else null,
                modifier = Modifier.weight(1f),
                onClick = { onActionClick(ActionType.NGOBROL) }
            )
        }
    }
}

@Composable
fun ActionPillItem(
    label: String,
    action: ActionType,
    color: Color,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    onClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .scale(scale.value)
                .shadow(6.dp, CircleShape, ambientColor = SoftBColors.ShadowColor)
                .clip(CircleShape)
                .background(color)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    // Animasi UI Kunci Rasa Soft: 0.9 -> 1.05 -> 1.0
                    scope.launch {
                        scale.animateTo(0.9f, tween(70))
                        scale.animateTo(1.05f, tween(110))
                        scale.animateTo(1.0f, tween(90))
                    }
                    onClick()
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            PastelActionIcon(action = action, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                color = SoftBColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Badge Notifikasi Kapsul ("1 Pesan" / "Wajib!")
        if (badgeText != null) {
            Surface(
                shape = CircleShape,
                color = SoftBColors.WarningButton,
                shadowElevation = 3.dp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-4).dp, y = (-6).dp)
            ) {
                Text(
                    text = badgeText,
                    color = SoftBColors.TextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
fun SoftBouncyPillButton(
    text: String,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }

    Box(
        modifier = modifier
            .scale(scale.value)
            .shadow(if (enabled) 6.dp else 0.dp, CircleShape, ambientColor = SoftBColors.ShadowColor)
            .clip(CircleShape)
            .background(if (enabled) backgroundColor else SoftBColors.StatTrack)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                scope.launch {
                    scale.animateTo(0.9f, tween(70))
                    scale.animateTo(1.05f, tween(110))
                    scale.animateTo(1.0f, tween(90))
                }
                onClick()
            }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) SoftBColors.TextPrimary else SoftBColors.TextMuted,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
    }
}

// ============================================================================
// 9. IKON BULAT & LUCU (BOTOL SUSU, BEBEK KARET PASTEL, DLL.)
// ============================================================================
@Composable
fun PastelActionIcon(action: ActionType, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        when (action) {
            ActionType.MAKAN -> {
                // Mangkok bulat hangat + uap lucu
                drawArc(
                    color = Color.White,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(w * 0.12f, h * 0.25f),
                    size = Size(w * 0.76f, h * 0.65f)
                )
                drawRoundRect(
                    color = Color(0xFFFFD8A8),
                    topLeft = Offset(w * 0.22f, h * 0.45f),
                    size = Size(w * 0.56f, h * 0.14f),
                    cornerRadius = CornerRadius(12f, 12f)
                )
            }
            ActionType.MANDI -> {
                // Bebek karet kuning pastel bulat
                drawOval(
                    color = Color(0xFFFFF099),
                    topLeft = Offset(w * 0.15f, h * 0.42f),
                    size = Size(w * 0.68f, h * 0.45f)
                )
                drawCircle(
                    color = Color(0xFFFFF099),
                    radius = w * 0.22f,
                    center = Offset(w * 0.62f, h * 0.34f)
                )
                // Paruh orange pastel
                drawOval(
                    color = Color(0xFFFFB58A),
                    topLeft = Offset(w * 0.76f, h * 0.31f),
                    size = Size(w * 0.18f, h * 0.11f)
                )
                drawCircle(
                    color = SoftBColors.TextPrimary,
                    radius = w * 0.035f,
                    center = Offset(w * 0.66f, h * 0.30f)
                )
            }
            ActionType.MAIN -> {
                // Bola pantai / bintang bulat pastel
                drawCircle(
                    color = Color.White,
                    radius = w * 0.38f,
                    center = Offset(w * 0.5f, h * 0.5f)
                )
                drawCircle(
                    color = SoftBColors.WarningButton,
                    radius = w * 0.16f,
                    center = Offset(w * 0.5f, h * 0.5f)
                )
            }
            ActionType.TIDUR -> {
                // Bulan sabit pastel
                drawCircle(
                    color = Color(0xFFFFF3B0),
                    radius = w * 0.36f,
                    center = Offset(w * 0.48f, h * 0.5f)
                )
                drawCircle(
                    color = SoftBColors.SecondaryButton,
                    radius = w * 0.28f,
                    center = Offset(w * 0.63f, h * 0.42f)
                )
            }
            ActionType.OBAT -> {
                // Kapsul obat bulat lembut
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.18f, h * 0.28f),
                    size = Size(w * 0.64f, h * 0.44f),
                    cornerRadius = CornerRadius(24f, 24f)
                )
                drawRoundRect(
                    color = Color(0xFFFFA896),
                    topLeft = Offset(w * 0.5f, h * 0.28f),
                    size = Size(w * 0.32f, h * 0.44f),
                    cornerRadius = CornerRadius(24f, 24f)
                )
            }
            ActionType.NGOBROL -> {
                // Gelembung chat bulat dengan 3 titik
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.14f, h * 0.2f),
                    size = Size(w * 0.72f, h * 0.55f),
                    cornerRadius = CornerRadius(20f, 20f)
                )
                drawCircle(SoftBColors.TextPrimary, w * 0.045f, Offset(w * 0.35f, h * 0.47f))
                drawCircle(SoftBColors.TextPrimary, w * 0.045f, Offset(w * 0.50f, h * 0.47f))
                drawCircle(SoftBColors.TextPrimary, w * 0.045f, Offset(w * 0.65f, h * 0.47f))
            }
        }
    }
}

// ============================================================================
// 10. KARAKTER ANAK (1 POSE DASAR + 5 FASE UMUR + 5 EKSPRESI + HANDUK MANDI)
// ============================================================================
@Composable
fun ChildCharacterCanvas(
    phase: AgePhase,
    expression: ChildExpression,
    isWearingTowel: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f

        // Proporsi menyesuaikan 5 Fase Umur (Bayi -> Dewasa)
        val headRadius = when (phase) {
            AgePhase.BAYI -> w * 0.26f
            AgePhase.BALITA -> w * 0.24f
            AgePhase.ANAK_SD -> w * 0.22f
            AgePhase.REMAJA -> w * 0.20f
            AgePhase.DEWASA -> w * 0.19f
        }
        val headCenterY = when (phase) {
            AgePhase.BAYI -> h * 0.44f
            AgePhase.BALITA -> h * 0.40f
            AgePhase.ANAK_SD -> h * 0.36f
            AgePhase.REMAJA -> h * 0.33f
            AgePhase.DEWASA -> h * 0.31f
        }
        val bodyTopY = headCenterY + headRadius * 0.85f
        val bodyHeight = h * 0.88f - bodyTopY
        val bodyWidth = headRadius * 1.45f

        val skinColor = Color(0xFFFFE9DC)
        val hairColor = Color(0xFF6B7B8C) // Abu-biru hangat lembut
        val outfitColor = when (phase) {
            AgePhase.BAYI -> Color(0xFFA8D8FF)
            AgePhase.BALITA -> Color(0xFFB5F0D6)
            AgePhase.ANAK_SD -> Color(0xFF9AC8F5)
            AgePhase.REMAJA -> Color(0xFFC5D8F8)
            AgePhase.DEWASA -> Color(0xFF8FBCE6)
        }

        // Bayangan lembut di lantai bawah kaki
        drawOval(
            color = SoftBColors.ShadowColor,
            topLeft = Offset(cx - bodyWidth * 0.65f, h * 0.86f),
            size = Size(bodyWidth * 1.3f, h * 0.06f)
        )

        // Rambut Belakang (untuk fase lebih besar)
        if (phase.ordinal >= AgePhase.ANAK_SD.ordinal) {
            drawRoundRect(
                color = hairColor,
                topLeft = Offset(cx - headRadius * 1.08f, headCenterY - headRadius * 0.3f),
                size = Size(headRadius * 2.16f, headRadius * 1.45f),
                cornerRadius = CornerRadius(40f, 40f)
            )
        }

        // Badan & Pakaian (atau Handuk Putih Hangat setelah Mandi)
        drawRoundRect(
            color = if (isWearingTowel) Color.White else outfitColor,
            topLeft = Offset(cx - bodyWidth / 2f, bodyTopY),
            size = Size(bodyWidth, bodyHeight),
            cornerRadius = CornerRadius(48f, 48f)
        )
        if (isWearingTowel) {
            // Garis lipatan handuk mint lembut
            drawLine(
                color = SoftBColors.SecondaryButton,
                start = Offset(cx - bodyWidth * 0.42f, bodyTopY + bodyHeight * 0.25f),
                end = Offset(cx + bodyWidth * 0.42f, bodyTopY + bodyHeight * 0.25f),
                strokeWidth = 6f,
                cap = StrokeCap.Round
            )
        } else {
            // Kerah pakaian bulat lucu
            drawArc(
                color = Color.White,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - headRadius * 0.35f, bodyTopY - 4f),
                size = Size(headRadius * 0.7f, headRadius * 0.35f)
            )
        }

        // Tangan Bulat Chibi di Samping Badan (1 Pose Dasar Tenang)
        drawCircle(
            color = skinColor,
            radius = headRadius * 0.22f,
            center = Offset(cx - bodyWidth * 0.56f, bodyTopY + bodyHeight * 0.45f)
        )
        drawCircle(
            color = skinColor,
            radius = headRadius * 0.22f,
            center = Offset(cx + bodyWidth * 0.56f, bodyTopY + bodyHeight * 0.45f)
        )

        // Kepala Bulat Chibi
        drawCircle(
            color = skinColor,
            radius = headRadius,
            center = Offset(cx, headCenterY)
        )

        // Poni Rambut Bulat Lembut (atau Handuk Kepala jika baru mandi)
        if (isWearingTowel) {
            drawArc(
                color = Color.White,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - headRadius * 1.05f, headCenterY - headRadius * 1.15f),
                size = Size(headRadius * 2.1f, headRadius * 1.35f)
            )
        } else {
            drawArc(
                color = hairColor,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - headRadius * 1.03f, headCenterY - headRadius * 1.06f),
                size = Size(headRadius * 2.06f, headRadius * 1.25f)
            )
            // Jambul lucu di atas kepala untuk Bayi & Balita
            if (phase == AgePhase.BAYI || phase == AgePhase.BALITA) {
                drawCircle(
                    color = hairColor,
                    radius = headRadius * 0.22f,
                    center = Offset(cx + headRadius * 0.12f, headCenterY - headRadius * 1.05f)
                )
            }
        }

        // Rona Pipi Lembut
        val cheekColor = if (expression == ChildExpression.SAKIT_PARAH) {
            Color(0xFFFF9E8A).copy(alpha = 0.7f)
        } else {
            Color(0xFFFFB5C2).copy(alpha = 0.55f)
        }
        drawOval(
            color = cheekColor,
            topLeft = Offset(cx - headRadius * 0.65f, headCenterY + headRadius * 0.14f),
            size = Size(headRadius * 0.32f, headRadius * 0.18f)
        )
        drawOval(
            color = cheekColor,
            topLeft = Offset(cx + headRadius * 0.33f, headCenterY + headRadius * 0.14f),
            size = Size(headRadius * 0.32f, headRadius * 0.18f)
        )

        // ====================================================================
        // 5 EKSPRESI BERBEDA (NORMAL, SENANG, LAPAR, LESU/KRITIS, SAKIT PARAH)
        // ====================================================================
        val eyeOffsetX = headRadius * 0.40f
        val eyeY = headCenterY + headRadius * 0.04f

        when (expression) {
            ChildExpression.NORMAL -> {
                // Mata bulat lembut + kilau putih
                drawCircle(SoftBColors.TextPrimary, headRadius * 0.11f, Offset(cx - eyeOffsetX, eyeY))
                drawCircle(SoftBColors.TextPrimary, headRadius * 0.11f, Offset(cx + eyeOffsetX, eyeY))
                drawCircle(Color.White, headRadius * 0.04f, Offset(cx - eyeOffsetX - 3f, eyeY - 3f))
                drawCircle(Color.White, headRadius * 0.04f, Offset(cx + eyeOffsetX - 3f, eyeY - 3f))
                // Senyum tipis lembut
                drawArc(
                    color = SoftBColors.TextPrimary,
                    startAngle = 15f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(cx - headRadius * 0.16f, headCenterY + headRadius * 0.22f),
                    size = Size(headRadius * 0.32f, headRadius * 0.20f),
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
            }

            ChildExpression.SENANG -> {
                // Mata melengkung bahagia (^ ^)
                drawArc(
                    color = SoftBColors.TextPrimary,
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(cx - eyeOffsetX - headRadius * 0.13f, eyeY - headRadius * 0.08f),
                    size = Size(headRadius * 0.26f, headRadius * 0.22f),
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
                drawArc(
                    color = SoftBColors.TextPrimary,
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    topLeft = Offset(cx + eyeOffsetX - headRadius * 0.13f, eyeY - headRadius * 0.08f),
                    size = Size(headRadius * 0.26f, headRadius * 0.22f),
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
                // Mulut tertawa ceria
                drawArc(
                    color = Color(0xFFFF8FA3),
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = true,
                    topLeft = Offset(cx - headRadius * 0.20f, headCenterY + headRadius * 0.22f),
                    size = Size(headRadius * 0.40f, headRadius * 0.28f)
                )
            }

            ChildExpression.LAPAR -> {
                // Mata berkaca-kaca bulat
                drawCircle(SoftBColors.TextPrimary, headRadius * 0.12f, Offset(cx - eyeOffsetX, eyeY))
                drawCircle(SoftBColors.TextPrimary, headRadius * 0.12f, Offset(cx + eyeOffsetX, eyeY))
                drawCircle(Color.White, headRadius * 0.055f, Offset(cx - eyeOffsetX - 3f, eyeY - 3f))
                drawCircle(Color.White, headRadius * 0.055f, Offset(cx + eyeOffsetX - 3f, eyeY - 3f))
                // Mulut bulat kecil "o" lapar
                drawOval(
                    color = Color(0xFFFF9AA2),
                    topLeft = Offset(cx - headRadius * 0.12f, headCenterY + headRadius * 0.26f),
                    size = Size(headRadius * 0.24f, headRadius * 0.18f)
                )
            }

            ChildExpression.LESU_KRITIS -> {
                // Mata sayu setengah tertutup + keringat dingin
                drawLine(
                    color = SoftBColors.TextPrimary,
                    start = Offset(cx - eyeOffsetX - headRadius * 0.12f, eyeY),
                    end = Offset(cx - eyeOffsetX + headRadius * 0.12f, eyeY + 4f),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = SoftBColors.TextPrimary,
                    start = Offset(cx + eyeOffsetX - headRadius * 0.12f, eyeY + 4f),
                    end = Offset(cx + eyeOffsetX + headRadius * 0.12f, eyeY),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
                // Tetes keringat biru muda
                drawCircle(
                    color = SoftBColors.PrimaryButton,
                    radius = headRadius * 0.07f,
                    center = Offset(cx + headRadius * 0.72f, headCenterY - headRadius * 0.18f)
                )
                // Mulut lurus lemas
                drawLine(
                    color = SoftBColors.TextPrimary,
                    start = Offset(cx - headRadius * 0.14f, headCenterY + headRadius * 0.34f),
                    end = Offset(cx + headRadius * 0.14f, headCenterY + headRadius * 0.34f),
                    strokeWidth = 5f,
                    cap = StrokeCap.Round
                )
            }

            ChildExpression.SAKIT_PARAH -> {
                // Plester kompres demam di dahi
                drawRoundRect(
                    color = SoftBColors.PrimaryButton,
                    topLeft = Offset(cx - headRadius * 0.32f, headCenterY - headRadius * 0.42f),
                    size = Size(headRadius * 0.64f, headRadius * 0.18f),
                    cornerRadius = CornerRadius(12f, 12f)
                )
                // Mata > < menahan sakit perut
                drawLine(SoftBColors.TextPrimary, Offset(cx - eyeOffsetX - 10f, eyeY - 8f), Offset(cx - eyeOffsetX + 8f, eyeY), 5f, StrokeCap.Round)
                drawLine(SoftBColors.TextPrimary, Offset(cx - eyeOffsetX + 8f, eyeY), Offset(cx - eyeOffsetX - 10f, eyeY + 8f), 5f, StrokeCap.Round)
                drawLine(SoftBColors.TextPrimary, Offset(cx + eyeOffsetX + 10f, eyeY - 8f), Offset(cx + eyeOffsetX - 8f, eyeY), 5f, StrokeCap.Round)
                drawLine(SoftBColors.TextPrimary, Offset(cx + eyeOffsetX - 8f, eyeY), Offset(cx + eyeOffsetX + 10f, eyeY + 8f), 5f, StrokeCap.Round)
                // Mulut meringis bergelombang
                drawArc(
                    color = SoftBColors.TextPrimary,
                    startAngle = 195f,
                    sweepAngle = 150f,
                    useCenter = false,
                    topLeft = Offset(cx - headRadius * 0.18f, headCenterY + headRadius * 0.28f),
                    size = Size(headRadius * 0.36f, headRadius * 0.18f),
                    style = Stroke(width = 5f, cap = StrokeCap.Round)
                )
            }
        }
    }
}

// ============================================================================
// 11. ADEGAN KHUSUS: KAMAR MANDI SENSOR (AMAN), TIDUR, CHAT WHATSAPP, & RS SOFT
// ============================================================================
@Composable
fun BathroomCensoredOverlay(childName: String) {
    val infiniteTransition = rememberInfiniteTransition(label = "bath_anim")
    val bubbleFloat by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = -25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "bubble_float"
    )

    // Layar langsung berubah menjadi kamar mandi kosong dengan gelembung air & bebek karet
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFE3F4FF)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            ChildHeadChatBubble(text = "Byur~ Byur~ Airnya hangat sekali! 🫧")
            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .size(240.dp)
                    .shadow(8.dp, RoundedCornerShape(36.dp), ambientColor = SoftBColors.ShadowColor)
                    .clip(RoundedCornerShape(36.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    // Air mandi pastel di bagian bawah
                    drawRoundRect(
                        color = SoftBColors.PrimaryButton.copy(alpha = 0.6f),
                        topLeft = Offset(0f, h * 0.52f),
                        size = Size(w, h * 0.48f),
                        cornerRadius = CornerRadius(24f, 24f)
                    )
                    // Gelembung sabun mengambang
                    drawCircle(Color.White.copy(alpha = 0.85f), 22f, Offset(w * 0.28f, h * 0.45f + bubbleFloat))
                    drawCircle(Color.White.copy(alpha = 0.85f), 16f, Offset(w * 0.72f, h * 0.38f - bubbleFloat))
                    drawCircle(SoftBColors.SecondaryButton, 14f, Offset(w * 0.55f, h * 0.28f + bubbleFloat))

                    // Bebek Karet Kuning Pastel mengapung
                    drawOval(
                        color = Color(0xFFFFF099),
                        topLeft = Offset(w * 0.35f, h * 0.46f + bubbleFloat * 0.3f),
                        size = Size(w * 0.30f, h * 0.20f)
                    )
                    drawCircle(
                        color = Color(0xFFFFF099),
                        radius = w * 0.10f,
                        center = Offset(w * 0.56f, h * 0.42f + bubbleFloat * 0.3f)
                    )
                    drawOval(
                        color = Color(0xFFFFB58A),
                        topLeft = Offset(w * 0.63f, h * 0.40f + bubbleFloat * 0.3f),
                        size = Size(w * 0.09f, h * 0.05f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "$childName sedang mandi...",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = SoftBColors.TextPrimary
            )
        }
    }
}

@Composable
fun SleepingCozyOverlay(childName: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFDCEBFA)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ChildHeadChatBubble(text = "Zzz... Selamat malam... 🌙")
            Spacer(modifier = Modifier.height(16.dp))
            PastelActionIcon(action = ActionType.TIDUR, modifier = Modifier.size(120.dp))
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "$childName sedang tidur nyenyak...",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = SoftBColors.TextPrimary
            )
        }
    }
}

@Composable
fun WhatsAppChatOverlay(
    childName: String,
    phase: AgePhase,
    expression: ChildExpression,
    messages: List<ChatMessage>,
    activeScenario: ChatScenario?,
    onSelectChoice: (ChatChoice) -> Unit,
    onRequestNewTopic: () -> Unit,
    onClose: () -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBColors.MainBackground)
    ) {
        // Header Chat Bergaya WhatsApp Soft B
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                .background(Color.White)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(SoftBColors.MainBackground),
                    contentAlignment = Alignment.Center
                ) {
                    ChildCharacterCanvas(
                        phase = phase,
                        expression = expression,
                        isWearingTowel = false,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = childName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = SoftBColors.TextPrimary
                    )
                    Text(
                        text = "● Online • Sedang bersamamu",
                        fontSize = 11.sp,
                        color = Color(0xFF4CAF82),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            SoftBouncyPillButton(
                text = "Kembali",
                backgroundColor = SoftBColors.SecondaryButton,
                onClick = onClose
            )
        }

        // Daftar Gelembung Pesan (Kiri = Putih dari Anak, Kanan = Biru Muda dari Pemain)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isFromChild) Arrangement.Start else Arrangement.End
                ) {
                    val bubbleShape = if (msg.isFromChild) {
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 4.dp)
                    } else {
                        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 4.dp)
                    }
                    Box(
                        modifier = Modifier
                            .shadow(4.dp, bubbleShape, ambientColor = SoftBColors.ShadowColor)
                            .clip(bubbleShape)
                            .background(if (msg.isFromChild) SoftBColors.BubbleChild else SoftBColors.BubblePlayer)
                            .padding(horizontal = 16.dp, vertical = 11.dp)
                    ) {
                        Text(
                            text = msg.text,
                            color = SoftBColors.TextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }
        }

        // Pilihan Jawaban Pemain (2-3 Tombol Kapsul Empatik)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color.White)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (activeScenario != null) {
                Text(
                    text = "Pilih balasanmu:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = SoftBColors.TextMuted
                )
                activeScenario.choices.forEach { choice ->
                    SoftBouncyPillButton(
                        text = choice.text,
                        backgroundColor = SoftBColors.PrimaryButton,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { onSelectChoice(choice) }
                    )
                }
            } else {
                SoftBouncyPillButton(
                    text = "Ajak Ngobrol Topik Baru 💬",
                    backgroundColor = SoftBColors.SecondaryButton,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRequestNewTopic
                )
            }
        }
    }
}

@Composable
fun AgeUpCelebrationModal(
    childName: String,
    oldPhase: AgePhase,
    newPhase: AgePhase,
    onConfirm: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBColors.TextPrimary.copy(alpha = 0.45f))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(32.dp))
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "🎉 Selamat! $childName Tumbuh Besar!",
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold,
                color = SoftBColors.TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            ChildCharacterCanvas(
                phase = newPhase,
                expression = ChildExpression.SENANG,
                isWearingTowel = false,
                modifier = Modifier.size(150.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Dari fase ${oldPhase.label} kini memasuki fase ${newPhase.label} (${newPhase.ageRange}). Terus rawat dengan penuh kasih sayang!",
                fontSize = 14.sp,
                color = SoftBColors.TextMuted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(20.dp))
            SoftBouncyPillButton(
                text = "Lanjutkan Merawat (+25 Koin)",
                backgroundColor = SoftBColors.SecondaryButton,
                modifier = Modifier.fillMaxWidth(),
                onClick = onConfirm
            )
        }
    }
}

// ============================================================================
// 12. SISTEM RUMAH SAKIT VERSI SOFT (JAM KE-24 - TANPA KUBURAN/NISAN)
// ============================================================================
@Composable
fun SoftHospitalOverlay(
    childName: String,
    starCoins: Int,
    isWatchingAd: Boolean,
    onPayWithCoins: () -> Unit,
    onWatchAdRescue: () -> Unit,
    onFosterCareNewGame: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFEAF4FF))
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(10.dp, RoundedCornerShape(32.dp), ambientColor = SoftBColors.ShadowColor)
                .clip(RoundedCornerShape(32.dp))
                .background(Color.White)
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = SoftBColors.WarningButton
            ) {
                Text(
                    text = "🏥 Perawatan Rumah Sakit (24 Jam)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = SoftBColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Ilustrasi Anak Tidur di Kasur Rumah Sakit Menggunakan Selimut Pastel
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(SoftBColors.MainBackground),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    // Kasur Rumah Sakit Soft
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(w * 0.14f, h * 0.56f),
                        size = Size(w * 0.72f, h * 0.28f),
                        cornerRadius = CornerRadius(28f, 28f)
                    )
                    // Bantal empuk
                    drawRoundRect(
                        color = SoftBColors.PrimaryButton.copy(alpha = 0.5f),
                        topLeft = Offset(w * 0.18f, h * 0.46f),
                        size = Size(w * 0.22f, h * 0.14f),
                        cornerRadius = CornerRadius(18f, 18f)
                    )
                    // Kepala anak tidur tenang
                    drawCircle(
                        color = Color(0xFFFFE9DC),
                        radius = h * 0.14f,
                        center = Offset(w * 0.30f, h * 0.48f)
                    )
                    // Mata terpejam damai
                    drawLine(
                        color = SoftBColors.TextPrimary,
                        start = Offset(w * 0.26f, h * 0.48f),
                        end = Offset(w * 0.33f, h * 0.48f),
                        strokeWidth = 4f,
                        cap = StrokeCap.Round
                    )
                    // Selimut hangat menutupi tubuh
                    drawRoundRect(
                        color = SoftBColors.SecondaryButton,
                        topLeft = Offset(w * 0.36f, h * 0.48f),
                        size = Size(w * 0.46f, h * 0.28f),
                        cornerRadius = CornerRadius(24f, 24f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "$childName kelelahan dan sedang dirawat di Rumah Sakit.",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = SoftBColors.TextPrimary,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Kamu masih bisa menjemput dan merawatnya kembali (Poin Tumbuh akan berkurang setengah).",
                fontSize = 13.sp,
                color = SoftBColors.TextMuted,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(18.dp))

            if (isWatchingAd) {
                Text(
                    text = "Sedang menayangkan iklan dukungan... mohon tunggu sebentar ✨",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = SoftBColors.TextPrimary,
                    textAlign = TextAlign.Center
                )
            } else {
                // Opsi 1: Bayar Biaya RS dengan Koin Bintang
                SoftBouncyPillButton(
                    text = "Jemput dengan 50 Koin (Koinmu: $starCoins)",
                    backgroundColor = SoftBColors.PrimaryButton,
                    enabled = starCoins >= 50,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onPayWithCoins
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Opsi 2: Tonton Iklan 1x sebagai penebus
                SoftBouncyPillButton(
                    text = "Tonton Iklan 1x (Gratis Tebus)",
                    backgroundColor = SoftBColors.SecondaryButton,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onWatchAdRescue
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Opsi 3: Titipkan ke Panti / Mulai Permainan Baru
                SoftBouncyPillButton(
                    text = "Titipkan ke Panti & Mulai Baru",
                    backgroundColor = SoftBColors.WarningButton,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onFosterCareNewGame
                )
            }
        }
    }
}
