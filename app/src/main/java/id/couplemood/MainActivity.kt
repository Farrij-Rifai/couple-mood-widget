package id.couplemood

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.android.gms.ads.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private val Gold = Color(0xFFE2C48D)
private val Surface = Color(0xFF1C2029)
private val Muted = Color(0xFFADB0BD)
private val Palette =
    darkColorScheme(
        primary = Gold,
        onPrimary = Color(0xFF272016),
        background = Color(0xFF101218),
        surface = Surface,
        secondary = Color(0xFFC1B2EF),
        onSurface = Color(0xFFF4F0E9),
    )

fun displayTime(at: Long): String =
    Instant.ofEpochMilli(at)
        .atZone(ZoneId.systemDefault())
        .format(
            DateTimeFormatter.ofPattern("dd MMM · HH.mm", java.util.Locale.forLanguageTag("id"))
        )

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { MaterialTheme(colorScheme = Palette) { MoodApp(Repository.get(this)) } }
    }
}

@Composable
private fun MoodApp(repo: Repository) {
    val state by repo.ui.collectAsState()
    val adsConsent = rememberAdsConsent()
    var page by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    LaunchedEffect(page) { listState.scrollToItem(0) }
    var slot by remember { mutableIntStateOf(-1) }
    var note by remember { mutableStateOf(false) }
    var reset by remember { mutableStateOf(false) }
    var erase by remember { mutableStateOf(false) }
    var deletePeer by remember { mutableStateOf(false) }
    val snack = remember { SnackbarHostState() }
    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = LocalContext.current
    val lifecycle = (LocalActivity.current as? LifecycleOwner)?.lifecycle
    var quotaNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle, state.quota.resetAt) {
        lifecycle?.repeatOnLifecycle(Lifecycle.State.STARTED) {
            quotaNow = System.currentTimeMillis()
            while (state.quota.resetAt > quotaNow) {
                delay(1000)
                quotaNow = System.currentTimeMillis()
            }
        }
    }
    val quota = state.quota.at(quotaNow)
    LaunchedEffect(
        lifecycle,
        state.loaded,
        state.connected,
        state.demo,
        state.notificationPermissionAsked,
    ) {
        lifecycle?.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (
                state.loaded &&
                    state.connected &&
                    !state.demo &&
                    !state.notificationPermissionAsked &&
                    Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                        PackageManager.PERMISSION_GRANTED
            ) {
                repo.notificationPermissionRequested()
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    LaunchedEffect(state.error) {
        if (state.error.isNotEmpty()) {
            snack.showSnackbar(state.error)
            repo.dismiss()
        }
    }
    Scaffold(
        containerColor = Palette.background,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF161920)) {
                listOf("♡" to "Mood", "◷" to "Riwayat", "⚙" to "Pengaturan").forEachIndexed { i, p
                    ->
                    NavigationBarItem(
                        selected = page == i,
                        onClick = { page = i },
                        icon = { Text(p.first, fontSize = 25.sp) },
                        label = { Text(p.second) },
                    )
                }
            }
        },
    ) { inset ->
        LazyColumn(
            Modifier.fillMaxSize().padding(inset).testTag("main-list"),
            state = listState,
            contentPadding = PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            "COUPLE MOOD",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Gold,
                            letterSpacing = 3.sp,
                        )
                        Text(
                            when (page) {
                                0 -> "Dekat, lewat rasa."
                                1 -> "Cerita kecil kita."
                                else -> "Ruang untuk kita."
                            },
                            fontSize = 27.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    Text("✦", color = Gold, fontSize = 32.sp)
                }
            }
            if (state.demo)
                item {
                    Surface(shape = RoundedCornerShape(14.dp), color = Color(0xFF312D40)) {
                        Text(
                            "MODE DEMO · Pasangan disimulasikan di HP ini",
                            Modifier.padding(14.dp),
                            fontSize = 12.sp,
                            color = Color(0xFFD6C8FF),
                        )
                    }
                }
            if (!state.loaded) item { CircularProgressIndicator(color = Gold) }
            when (page) {
                0 -> {
                    if (!state.connected) {
                        item { PairingCard(state, repo) }
                    } else {
                        item { PartnerCard(state) }
                        item {
                            Panel {
                                Text(
                                    "Sisa kuota mood: ${quota.remaining}",
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Dasar ${quota.baseRemaining}/2 · Tambahan iklan ${quota.bonusRemaining}/2",
                                    color = Muted,
                                    fontSize = 13.sp,
                                )
                                if (quota.resetAt > 0) {
                                    val seconds =
                                        ((quota.resetAt - quotaNow + 999) / 1000).coerceAtLeast(0)
                                    Text(
                                        "Kuota dasar pulih dalam %02d:%02d"
                                            .format(
                                                java.util.Locale.ROOT,
                                                seconds / 60,
                                                seconds % 60,
                                            ),
                                        color = Muted,
                                        fontSize = 13.sp,
                                    )
                                } else
                                    Text(
                                        "2 kiriman per 30 menit sejak kiriman pertama.",
                                        color = Muted,
                                        fontSize = 13.sp,
                                    )
                                if (quota.canWatchAd)
                                    RewardedMoodButton(quota.resetAt, repo, adsConsent)
                                if (quota.rewardClaimed)
                                    Text(
                                        "Hadiah iklan periode ini sudah diterima. Maksimal 4 mood per periode.",
                                        color = Muted,
                                        fontSize = 12.sp,
                                    )
                            }
                        }
                        item {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text(
                                        "Bagaimana rasamu?",
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        "Satu ketukan untuk menyapa.",
                                        color = Muted,
                                        fontSize = 13.sp,
                                    )
                                }
                                TextButton(
                                    onClick = { note = true },
                                    enabled = quota.remaining > 0,
                                ) {
                                    Text("+ Catatan")
                                }
                            }
                        }
                        item {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                state.slots.forEachIndexed { i, id ->
                                    MoodButton(
                                        Catalog.get(id),
                                        Modifier.weight(1f),
                                        onClick = { repo.send(id, "") },
                                        onLongClick = { slot = i },
                                        enabled = quota.remaining > 0,
                                    )
                                }
                            }
                        }
                        item {
                            Text(
                                "Tahan mood untuk mengganti pilihan slot.",
                                color = Muted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        item {
                            TextButton(
                                onClick = { repo.resend() },
                                enabled = quota.remaining > 0,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Kirim Ulang Status")
                            }
                        }
                        item {
                            InfoCard(
                                "Privat, untuk kalian berdua",
                                "Catatan dan reaction hanya tampil di aplikasi. Mood terbaru pasangan hadir di layar utama lewat widget.",
                            )
                        }
                        if (state.demo)
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { repo.sampleMood() },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Simulasikan mood pasangan")
                                    }
                                    OutlinedButton(
                                        onClick = { repo.sampleReaction() },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text("Simulasikan reaction pasangan")
                                    }
                                }
                            }
                        if (Build.VERSION.SDK_INT >= 33)
                            item {
                                TextButton(
                                    onClick = {
                                        context.startActivity(
                                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                .putExtra(
                                                    Settings.EXTRA_APP_PACKAGE,
                                                    context.packageName,
                                                )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text("Atur izin notifikasi HP")
                                }
                            }
                    }
                }
                1 -> {
                    item {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("30 hari terakhir", color = Muted)
                            TextButton(
                                onClick = { erase = true },
                                enabled = state.history.isNotEmpty(),
                            ) {
                                Text("Hapus riwayat")
                            }
                        }
                    }
                    if (state.history.isEmpty())
                        item {
                            InfoCard(
                                "Belum ada cerita",
                                "Mood dan reaction kalian akan tersimpan di sini selama 30 hari.",
                            )
                        }
                    items(state.history, key = { it.id }) { h ->
                        HistoryCard(
                            h,
                            state.reactions[h.id].orEmpty(),
                            state.demo,
                            h.session == state.session,
                            repo,
                        )
                    }
                    item { HistoryBanner(adsConsent) }
                }
                else -> {
                    item { InfoCard("Hubungan kalian", state.status) }
                    item {
                        Panel {
                            Text("Notifikasi", fontWeight = FontWeight.SemiBold, fontSize = 19.sp)
                            SettingSwitch("Mood pasangan", state.notifyMood) {
                                repo.notification("Mood", it)
                                if (it && Build.VERSION.SDK_INT >= 33)
                                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            SettingSwitch("Reaction pasangan", state.notifyReaction) {
                                repo.notification("Reaction", it)
                                if (it && Build.VERSION.SDK_INT >= 33)
                                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                    }
                    item { PrivacyOptions(adsConsent) }
                    item { AdDiagnosticsCard(adsConsent) }
                    item {
                        Panel {
                            Text("Pembaruan di latar belakang", fontWeight = FontWeight.SemiBold)
                            Text(
                                "Izinkan notifikasi agar mood pasangan segera memberi kabar. Jika pembaruan terlambat, periksa pembatasan baterai Couple Mood di pengaturan HP.",
                                color = Muted,
                                fontSize = 13.sp,
                            )
                            TextButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(
                                                Settings.EXTRA_APP_PACKAGE,
                                                context.packageName,
                                            )
                                    )
                                }
                            ) {
                                Text("Pengaturan notifikasi HP")
                            }
                            TextButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                    )
                                }
                            ) {
                                Text("Pengaturan baterai")
                            }
                        }
                    }
                    item { Panel { WidgetInstallCard() } }
                    if (state.connected || state.invitation.isNotEmpty() || state.waitingSince > 0)
                        item {
                            OutlinedButton(
                                onClick = { reset = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Putus atau batalkan pairing", color = Color(0xFFFFB3AA))
                            }
                        }
                    if (state.demo)
                        item {
                            TextButton(
                                onClick = { repo.leaveDemo() },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Keluar dari mode demo")
                            }
                        }
                    item {
                        Text(
                            "COUPLE MOOD  /  ${BuildConfig.VERSION_NAME}\nDua orang. Satu ruang berbagi rasa.",
                            color = Muted,
                            fontSize = 12.sp,
                            lineHeight = 21.sp,
                        )
                    }
                }
            }
            item { Spacer(Modifier.height(8.dp)) }
        }
    }
    if (slot >= 0)
        AlertDialog(
            onDismissRequest = { slot = -1 },
            title = { Text("Ganti slot ${slot+1}") },
            text = {
                LazyColumn {
                    items(Catalog.moods) { m ->
                        TextButton(
                            onClick = {
                                repo.changeSlot(slot, m.id)
                                slot = -1
                            },
                            enabled = m.id !in state.slots || state.slots[slot] == m.id,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("${m.emoji}  ${m.name}", fontSize = 18.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { slot = -1 }) { Text("Selesai") } },
        )
    if (note)
        NoteDialog(
            state.slots,
            onDismiss = { note = false },
            onSend = { id, text ->
                repo.send(id, text)
                note = false
            },
        )
    if (reset)
        AlertDialog(
            onDismissRequest = { reset = false },
            title = { Text("Putus pairing?") },
            text = {
                Column {
                    Text(
                        "Widget dan antrean pasangan ini akan dikosongkan. Salinan di HP pasangan mungkin masih tersimpan."
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(deletePeer, { deletePeer = it })
                        Text("Hapus riwayat pasangan di HP ini")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        repo.disconnect(deletePeer)
                        reset = false
                    }
                ) {
                    Text("Putus")
                }
            },
            dismissButton = { TextButton(onClick = { reset = false }) { Text("Kembali") } },
        )
    if (erase)
        AlertDialog(
            onDismissRequest = { erase = false },
            title = { Text("Hapus riwayat lokal?") },
            text = { Text("Pairing tetap aktif. Riwayat di HP pasangan tetap tersimpan.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        repo.clearHistory()
                        erase = false
                    }
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = { TextButton(onClick = { erase = false }) { Text("Kembali") } },
        )
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = Surface,
        shape = RoundedCornerShape(26.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

@Composable
private fun InfoCard(title: String, text: String) {
    Panel {
        Text(title, fontWeight = FontWeight.SemiBold)
        Text(text, color = Muted, fontSize = 14.sp, lineHeight = 22.sp)
    }
}

@Composable
private fun PartnerCard(state: UiState) {
    val mood = state.latest?.let { Catalog.get(it.mood) }
    Surface(
        shape = RoundedCornerShape(30.dp),
        color = Surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.background(
                    Brush.radialGradient(listOf(Color(0xFF414035), Surface), radius = 650f)
                )
                .padding(25.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("DARI PASANGANMU", fontSize = 11.sp, letterSpacing = 2.sp, color = Gold)
            Box(
                Modifier.size(144.dp)
                    .border(2.dp, Gold.copy(alpha = .6f), CircleShape)
                    .background(Gold.copy(alpha = .05f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(mood?.emoji ?: "♡", fontSize = 78.sp, color = Gold)
            }
            Text(mood?.name ?: "Belum ada mood", fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
            Text(
                state.latest?.let { "Diperbarui ${displayTime(it.at)}" }
                    ?: "Mood pertama pasangan akan hadir di sini.",
                color = Muted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
            )
            Text("●  ${state.status}", color = Color(0xFFB0D7B3), fontSize = 12.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MoodButton(
    m: Mood,
    modifier: Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    enabled: Boolean = true,
) {
    Column(
        modifier
            .testTag("send-${m.id}")
            .background(Surface, RoundedCornerShape(22.dp))
            .combinedClickable(onClick = { if (enabled) onClick() }, onLongClick = onLongClick)
            .padding(vertical = 19.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            m.emoji,
            fontSize = 32.sp,
            color = if (enabled) Color.Unspecified else Muted.copy(alpha = .5f),
        )
        Text(m.name, color = Muted, fontSize = 10.sp, maxLines = 1)
    }
}

@Composable
private fun PairingCard(state: UiState, repo: Repository) {
    var key by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    var tick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.pairing) {
        do {
            tick = System.currentTimeMillis()
            if (!state.pairing.pending) break
            delay(1000)
        } while (true)
    }
    val progress = state.pairing.at(tick)
    val locked = progress.busy || progress.pending
    Panel {
        Text("♡", color = Gold, fontSize = 65.sp)
        Text("Mulai dari berdua.", fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "Bagikan key privat ke pasangan, atau tempel key yang kamu terima.",
            color = Muted,
            lineHeight = 22.sp,
        )
        Text(state.status, color = Gold)
        if (progress.message.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            ) {
                if (progress.busy)
                    CircularProgressIndicator(
                        Modifier.size(22.dp),
                        color = Gold,
                        strokeWidth = 2.dp,
                    )
                Text(progress.message, color = if (progress.busy) Gold else Muted)
            }
        }
        if (state.pairingError.isNotBlank())
            Text(
                state.pairingError,
                color = Color(0xFFFFB3AA),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        if (!state.ready && repo.configured) {
            Text(
                when {
                    state.registrationError.isNotBlank() -> state.registrationError
                    state.registering -> "Mendaftarkan perangkat ke Firebase…"
                    else -> "Menunggu identitas perangkat dari Firebase."
                },
                color = Muted,
                fontSize = 13.sp,
            )
            TextButton(onClick = { repo.registerDevice() }, enabled = !state.registering) {
                Text(
                    if (state.registering) "Sedang mendaftar…" else "Coba daftarkan perangkat lagi"
                )
            }
        }
        if (state.invitation.isNotBlank()) {
            Text("Key siap dibagikan · berlaku 24 jam", fontSize = 12.sp, color = Muted)
            Button(
                onClick = {
                    (context.getSystemService(ClipboardManager::class.java)).setPrimaryClip(
                        ClipData.newPlainText("Key privat Couple Mood", state.invitation)
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Salin key privat")
            }
        }
        OutlinedButton(
            onClick = { repo.invite() },
            enabled = state.ready && !locked,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (state.invitation.isEmpty()) "Buat key pasangan" else "Buat key baru")
        }
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            enabled = !locked,
            isError = state.pairingError.isNotBlank(),
            label = { Text("Tempel key pasangan") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3,
        )
        Button(
            onClick = { repo.join(key) },
            enabled = key.isNotBlank() && state.ready && !locked,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (progress.busy) "Menghubungkan…" else "Hubungkan pasangan")
        }
        if (progress.pending) {
            TextButton(onClick = { repo.retryPair() }, enabled = progress.canRetry(tick)) {
                Text(
                    if (progress.canRetry(tick)) "Coba lagi"
                    else
                        "Coba lagi dalam ${((PAIRING_RETRY_MILLIS - (tick - progress.since) + 999) / 1000).coerceIn(0, 30)} detik"
                )
            }
            TextButton(onClick = { repo.disconnect(false) }) { Text("Batalkan pairing") }
        }
        if (!repo.configured && !state.demo) {
            Text("Pengiriman belum diaktifkan pada build ini.", color = Muted, fontSize = 12.sp)
            if (BuildConfig.DEBUG)
                TextButton(onClick = { repo.demo() }) { Text("Coba mode demo di satu HP →") }
        }
    }
}

@Composable
private fun NoteDialog(
    slots: List<String>,
    onDismiss: () -> Unit,
    onSend: (String, String) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(slots.first()) }
    val length = text.codePointCount(0, text.length)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Titip sedikit cerita") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    slots.forEach { id ->
                        TextButton(
                            onClick = { selected = id },
                            border = if (selected == id) BorderStroke(1.dp, Gold) else null,
                        ) {
                            Text(Catalog.get(id).emoji, fontSize = 27.sp)
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("Catatan opsional") },
                    supportingText = { Text("$length / 100 karakter") },
                    isError = length > 100,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSend(selected, text) },
                enabled = length <= 100 && !text.contains('\n') && !text.contains('\r'),
            ) {
                Text("Kirim")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Kembali") } },
    )
}

@Composable
private fun HistoryCard(
    h: History,
    reaction: String,
    demo: Boolean,
    active: Boolean,
    repo: Repository,
) {
    val mood = Catalog.get(h.mood)
    Panel {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(mood.emoji, fontSize = 38.sp)
            Column(Modifier.weight(1f)) {
                Text(mood.name, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${if(h.own)"Kamu" else "Pasangan"} · ${displayTime(h.at)}",
                    color = Muted,
                    fontSize = 11.sp,
                )
            }
        }
        if (h.note.isNotEmpty()) Text(h.note, fontSize = 15.sp, lineHeight = 23.sp)
        if (h.own) {
            val label =
                when (h.status) {
                    "sent" -> if (demo) "✓ Simulasi terkirim" else "✓ Diterima untuk diteruskan"
                    "failed" -> "✕ Gagal dikirim"
                    "canceled" -> "Dibatalkan saat putus pairing"
                    else -> "⏳ Menunggu pengiriman"
                }
            Text(
                label,
                color = if (h.status == "failed") Color(0xFFFFB3AA) else Muted,
                fontSize = 12.sp,
                modifier = Modifier.semantics { contentDescription = label },
            )
            if (h.status == "failed" && active)
                TextButton(onClick = { repo.retry(h.id) }) { Text("Coba lagi") }
            if (reaction.isNotEmpty()) Text("$reaction dari pasangan", fontSize = 15.sp)
        } else if (active) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Catalog.reactions.forEach { e ->
                    TextButton(
                        onClick = { repo.react(h.id, e) },
                        contentPadding = PaddingValues(4.dp),
                        modifier = Modifier.width(42.dp),
                        border = if (e == reaction) BorderStroke(1.dp, Gold) else null,
                    ) {
                        Text(e, fontSize = 22.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
private fun HistoryBanner(consent: AdsConsentState) {
    val activity = LocalActivity.current
    var view by remember { mutableStateOf<AdView?>(null) }
    var error by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (!consent.canRequestAds) {
            Text(
                if (consent.busy) "Menyiapkan persetujuan iklan…" else consent.error,
                color = Muted,
                fontSize = 12.sp,
            )
            if (!consent.busy)
                TextButton(onClick = { consent.gather() }) { Text("Coba siapkan iklan lagi") }
        } else if (activity != null) {
            Text("IKLAN", fontSize = 9.sp, color = Muted, letterSpacing = 2.sp)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val adWidth = maxWidth.value.toInt().coerceAtLeast(1)
                val adContext = LocalContext.current
                val orientation = LocalConfiguration.current.orientation
                val adSize =
                    remember(adWidth, adContext, orientation) {
                        AdSize.getLargeAnchoredAdaptiveBannerAdSize(adContext, adWidth)
                    }
                key(attempt, adSize) {
                    AndroidView(
                        factory = { ctx ->
                            AdView(ctx).apply {
                                val banner = this
                                adUnitId = BuildConfig.BANNER
                                setAdSize(adSize)
                                adListener =
                                    object : AdListener() {
                                        override fun onAdLoaded() {
                                            if (view === banner) {
                                                error = ""
                                                AdsDiagnostics.loaded(AdPlacement.BANNER)
                                            }
                                        }

                                        override fun onAdFailedToLoad(failure: LoadAdError) {
                                            if (view === banner)
                                                error = adFailureText(failure, AdPlacement.BANNER)
                                        }
                                    }
                                view = banner
                                MobileAds.initialize(ctx.applicationContext) {
                                    activity.runOnUiThread {
                                        if (
                                            view === banner &&
                                                !activity.isDestroyed &&
                                                !activity.isFinishing &&
                                                consent.canRequestAds
                                        )
                                            banner.loadAd(AdRequest.Builder().build())
                                    }
                                }
                            }
                        },
                        onRelease = { banner ->
                            if (view === banner) view = null
                            banner.destroy()
                        },
                        modifier = Modifier.fillMaxWidth().height(adSize.height.dp),
                    )
                }
            }
            if (error.isNotEmpty()) {
                Text(error, color = Muted, fontSize = 12.sp)
                TextButton(
                    onClick = {
                        error = ""
                        attempt++
                    }
                ) {
                    Text("Coba muat iklan lagi")
                }
            }
        }
    }
}

@Composable
private fun PrivacyOptions(consent: AdsConsentState) {
    if (consent.privacyOptionsRequired) {
        TextButton(
            onClick = { consent.showPrivacyOptions() },
            enabled = !consent.busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Pilihan privasi iklan")
        }
    }
}
