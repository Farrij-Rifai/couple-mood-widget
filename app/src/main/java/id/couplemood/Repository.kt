package id.couplemood

import android.app.*
import android.content.*
import android.os.Build
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import androidx.work.*
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.messaging.*
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

private val Context.preferences by preferencesDataStore("couple-mood")

data class UiState(
    val loaded: Boolean = false,
    val status: String = "Memuat…",
    val connected: Boolean = false,
    val ready: Boolean = false,
    val invitation: String = "",
    val waitingSince: Long = 0,
    val session: String = "",
    val history: List<History> = emptyList(),
    val latest: History? = null,
    val reactions: Map<String, String> = emptyMap(),
    val slots: List<String> = listOf("01", "02", "03", "04"),
    val notifyMood: Boolean = true,
    val notifyReaction: Boolean = true,
    val demo: Boolean = false,
    val error: String = "",
    val notificationPermissionAsked: Boolean = false,
    val quota: MoodQuota = MoodQuota(),
    val registering: Boolean = false,
    val registrationError: String = "",
    val pairing: PairingProgress = PairingProgress(),
    val pairingError: String = "",
)

class MoodApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Repository.get(this)
    }
}

class Repository private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db = Room.databaseBuilder(context, MoodDatabase::class.java, "mood-v1.db").build()
    private val real = Engine(RoomSnapshot(db.snapshots(), 1))
    private val sample = Engine(RoomSnapshot(db.snapshots(), 2))
    private val partner = Engine(RoomSnapshot(db.snapshots(), 3))
    @Volatile
    private var prefs: androidx.datastore.preferences.core.Preferences = emptyPreferences()
    private val initialized = CompletableDeferred<Unit>()
    private val mutex = kotlinx.coroutines.sync.Mutex()
    @Volatile private var registering = false
    @Volatile private var registrationError = ""
    private val pairingSubmitting = AtomicBoolean(false)
    @Volatile private var pairingError = ""
    val ui = MutableStateFlow(UiState())
    val configured
        get() =
            FirebaseApp.getApps(context).isNotEmpty() && BuildConfig.RELAY.startsWith("https://")

    private val demo
        get() = BuildConfig.DEBUG && (prefs[booleanPreferencesKey("demo")] ?: false)

    private fun engine() = if (demo) sample else real

    init {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannels(
            listOf(
                NotificationChannel(
                    "mood",
                    "Mood pasangan",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
                NotificationChannel(
                    "reaction",
                    "Reaction pasangan",
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        )
        if (FirebaseApp.getApps(context).isNotEmpty()) {
            FirebaseAppCheck.getInstance()
                .installAppCheckProviderFactory(AppCheckProvider.factory())
        }
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(
                "mood-clean",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CleanupWorker>(12, TimeUnit.HOURS).build(),
            )
        scope.launch {
            try {
                prefs = context.preferences.data.first()
                real.clean()
                sample.clean()
                refresh()
                initialized.complete(Unit)
                schedule()
            } catch (e: Exception) {
                initialized.completeExceptionally(e)
                ui.value =
                    UiState(error = "Data lokal gagal dimuat. Tutup lalu buka kembali aplikasi.")
            }
        }
        registerDevice()
    }

    fun registerDevice() {
        scope.launch {
            initialized.await()
            mutex.lock()
            try {
                if (registering || !configured) return@launch
                registering = true
                registrationError = ""
                refresh()
            } finally {
                mutex.unlock()
            }
            try {
                // register() requires the FID metadata flag in AndroidManifest.xml.
                // A successful call invokes onRegistered(), including for an existing FID.
                withTimeout(45_000) { FirebaseMessaging.getInstance().register().await() }
            } catch (e: Exception) {
                if (e is CancellationException && e !is TimeoutCancellationException) throw e
                registrationError =
                    "Pendaftaran perangkat ke Firebase belum berhasil. Periksa internet dan Google Play services, lalu coba lagi."
            } finally {
                mutex.lock()
                try {
                    registering = false
                    refresh()
                } finally {
                    mutex.unlock()
                }
            }
        }
    }

    private suspend fun refresh(error: String = "") {
        val e = engine()
        e.clean()
        if (e.connected()) pairingError = ""
        val h = e.history()
        ui.value =
            UiState(
                true,
                e.status(),
                e.connected(),
                e.ready(),
                e.invitation(),
                e.waitingSince(),
                e.currentSession(),
                h,
                e.latest(),
                h.associate { it.id to e.reaction(it.id) },
                (prefs[stringPreferencesKey("slots")] ?: "01,02,03,04").split(','),
                prefs[booleanPreferencesKey("notifyMood")] ?: true,
                prefs[booleanPreferencesKey("notifyReaction")] ?: true,
                demo,
                error,
                prefs[booleanPreferencesKey("notificationPermissionAsked")] ?: false,
                e.moodQuota(),
                registering,
                registrationError,
                if (pairingSubmitting.get()) PairingProgress(PairingStage.PREPARING)
                else e.pairingProgress(),
                pairingError,
            )
    }

    fun action(block: suspend Repository.() -> Unit) {
        scope.launch {
            initialized.await()
            mutex.lock()
            try {
                block()
                if (demo) pumpDemo()
                refresh()
                // Sending must not wait for launcher/Glance rendering to succeed.
                schedule()
                scheduleWidgetUpdate(false)
            } catch (e: Exception) {
                refresh(e.message ?: "Operasi gagal. Coba lagi.")
            } finally {
                mutex.unlock()
            }
        }
    }

    fun dismiss() {
        ui.value = ui.value.copy(error = "")
    }

    fun invite() = action {
        require(demo || configured) { "Konfigurasi pengiriman belum tersedia" }
        engine().invite()
        pairingError = ""
        Unit
    }

    fun join(key: String) = pairingAction {
        require(demo || configured) { "Konfigurasi pengiriman belum tersedia" }
        require(!engine().pairingProgress().pending) {
            "Batalkan permintaan lama sebelum memakai key lain"
        }
        engine().join(key.trim())
    }

    fun retryPair() = pairingAction { engine().retryClaim() }

    private fun pairingAction(block: () -> Unit) {
        if (!pairingSubmitting.compareAndSet(false, true)) return
        pairingError = ""
        ui.update { it.copy(pairing = PairingProgress(PairingStage.PREPARING), pairingError = "") }
        scope.launch {
            try {
                initialized.await()
                mutex.withLock {
                    try {
                        block()
                        if (demo) pumpDemo()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        pairingError = e.message ?: "Pairing gagal. Periksa key dan coba lagi."
                    } finally {
                        pairingSubmitting.set(false)
                    }
                    refresh()
                    schedule()
                    scheduleWidgetUpdate(false)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pairingError = e.message ?: "Pairing gagal. Tutup lalu buka kembali aplikasi."
                ui.update {
                    it.copy(
                        pairing = PairingProgress(PairingStage.FAILED),
                        pairingError = pairingError,
                    )
                }
            } finally {
                pairingSubmitting.set(false)
            }
        }
    }

    fun send(mood: String, note: String) = action {
        engine().mood(mood, note)
        Unit
    }

    fun react(id: String, emoji: String) = action {
        engine().react(id, if (engine().reaction(id) == emoji) "" else emoji)
    }

    fun retry(id: String) = action { engine().retry(id) }

    fun rewardMood(resetAt: Long) = action {
        require(engine().grantMoodReward(resetAt)) {
            "Hadiah tidak ditambahkan karena kuota sudah pulih atau hadiah periode ini sudah diterima."
        }
    }

    fun disconnect(delete: Boolean) = action {
        engine().disconnect(delete)
        pairingError = ""
    }

    fun resend() = action {
        val last =
            engine().history().firstOrNull { it.own }
                ?: error("Kirim mood pertamamu terlebih dahulu")
        engine().mood(last.mood, last.note)
        Unit
    }

    fun clearHistory() = action { engine().clearHistory() }

    fun changeSlot(index: Int, mood: String) = action {
        val slots = ui.value.slots.toMutableList()
        require(index in 0..3 && mood in Catalog.moods.map { it.id })
        require(mood !in slots || slots[index] == mood) { "Pilih mood yang berbeda dari slot lain" }
        slots[index] = mood
        prefs =
            context.preferences.edit { it[stringPreferencesKey("slots")] = slots.joinToString(",") }
    }

    fun notification(kind: String, enabled: Boolean) = action {
        require(kind == "Mood" || kind == "Reaction")
        prefs = context.preferences.edit { it[booleanPreferencesKey("notify$kind")] = enabled }
    }

    fun notificationPermissionRequested() = action {
        prefs =
            context.preferences.edit {
                it[booleanPreferencesKey("notificationPermissionAsked")] = true
            }
    }

    fun demo() = action {
        require(BuildConfig.DEBUG)
        if (!sample.connected()) {
            sample.address("demo-host")
            partner.address("demo-peer")
            partner.join(sample.invite())
            pumpDemo()
        }
        prefs = context.preferences.edit { it[booleanPreferencesKey("demo")] = true }
    }

    fun leaveDemo() = action {
        prefs = context.preferences.edit { it[booleanPreferencesKey("demo")] = false }
    }

    fun sampleMood() = action {
        require(demo)
        partner.mood(Catalog.moods.random().id, "Semoga harimu menyenangkan 💛")
        Unit
    }

    fun sampleReaction() = action {
        require(demo)
        val id =
            partner.history().firstOrNull { !it.own }?.id ?: error("Kirim mood terlebih dahulu")
        partner.react(id, "❤️")
    }

    private fun pumpDemo() {
        repeat(3) {
            sample.pending().forEach { q ->
                partner.receive(q.payload)
                sample.delivered(q.id)
            }
            partner.pending().forEach { q ->
                sample.receive(q.payload)
                partner.delivered(q.id)
            }
        }
    }

    suspend fun address(fid: String) {
        initialized.await()
        mutex.lock()
        try {
            real.address(fid)
            registrationError = ""
            refresh()
            schedule()
        } finally {
            mutex.unlock()
        }
    }

    suspend fun incoming(payload: String, expedited: Boolean = false) {
        initialized.await()
        val event = real.receive(payload)
        if (event != null) notify(event)
        refresh()
        schedule()
        scheduleWidgetUpdate(expedited)
    }

    private fun scheduleWidgetUpdate(expedited: Boolean) {
        val work = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
        if (expedited && Build.VERSION.SDK_INT >= 31)
            work.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        WorkManager.getInstance(context)
            .enqueueUniqueWork("mood-widget-update", ExistingWorkPolicy.REPLACE, work.build())
    }

    suspend fun updateWidgets() {
        initialized.await()
        MoodWidget().updateAllWidgets(context)
    }

    private fun notify(event: Incoming) {
        if (event.kind !in listOf("mood", "reaction")) return
        val enabled =
            if (event.kind == "mood") prefs[booleanPreferencesKey("notifyMood")] ?: true
            else prefs[booleanPreferencesKey("notifyReaction")] ?: true
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!enabled || !manager.areNotificationsEnabled()) return
        val intent =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        try {
            manager.notify(
                event.kind.hashCode(),
                Notification.Builder(context, event.kind)
                    .setSmallIcon(R.drawable.ic_mood)
                    .setContentTitle(event.title)
                    .setContentText("Ketuk untuk membuka Couple Mood")
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
                    .setCategory(Notification.CATEGORY_MESSAGE)
                    .setContentIntent(intent)
                    .setAutoCancel(true)
                    .build(),
            )
        } catch (_: SecurityException) {}
    }

    private fun schedule() {
        if (!configured || real.pending().isEmpty()) return
        val work =
            OneTimeWorkRequestBuilder<SendWorker>()
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
        if (Build.VERSION.SDK_INT >= 31)
            work.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        WorkManager.getInstance(context)
            .enqueueUniqueWork("mood-send", ExistingWorkPolicy.APPEND_OR_REPLACE, work.build())
    }

    suspend fun drain(): Boolean {
        initialized.await()
        return try {
            drainPending()
        } finally {
            refresh()
        }
    }

    private suspend fun drainPending(): Boolean {
        if (!configured) return false
        if ((prefs[longPreferencesKey("nextSend")] ?: 0) > System.currentTimeMillis()) return true
        for (pending in real.pending()) {
            val proof =
                try {
                    FirebaseAppCheck.getInstance().getAppCheckToken(false).await().token
                } catch (_: Exception) {
                    return true
                }
            val q = real.pending().firstOrNull { it.id == pending.id } ?: continue
            val conn =
                URL(BuildConfig.RELAY + "/v1/messages").openConnection() as HttpsURLConnection
            try {
                conn.requestMethod = "POST"
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("X-Firebase-AppCheck", proof)
                conn.outputStream.use {
                    it.write(
                        obj(
                                "v" to 1,
                                "fid" to q.fid,
                                "ttlSeconds" to 86400,
                                "payload" to q.payload,
                                "priority" to
                                    if (q.kind in listOf("mood", "reaction")) "high" else "normal",
                            )
                            .toString()
                            .toByteArray()
                    )
                }
                when (conn.responseCode) {
                    200 -> real.delivered(q.id)
                    400,
                    403,
                    410,
                    413 -> real.failed(q.id)
                    else -> {
                        val seconds =
                            conn.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(0, 86400)
                                ?: 30
                        prefs =
                            context.preferences.edit {
                                it[longPreferencesKey("nextSend")] =
                                    System.currentTimeMillis() + seconds * 1000
                            }
                        return true
                    }
                }
            } catch (_: Exception) {
                return true
            } finally {
                conn.disconnect()
            }
        }
        return false
    }

    suspend fun widgetState(): UiState {
        initialized.await()
        refresh()
        return ui.value
    }

    suspend fun cleanup() {
        initialized.await()
        real.clean()
        sample.clean()
        refresh()
        MoodWidget().updateAllWidgets(context)
    }

    companion object {
        @android.annotation.SuppressLint("StaticFieldLeak")
        @Volatile
        private var instance: Repository? = null

        fun get(context: Context) =
            instance
                ?: synchronized(this) {
                    instance ?: Repository(context.applicationContext).also { instance = it }
                }
    }
}

// FID registration replaces legacy registration-token callbacks in Messaging SDK 25.1.2.
@android.annotation.SuppressLint("MissingFirebaseInstanceTokenRefresh")
class MessagingService : FirebaseMessagingService() {
    override fun onRegistered(fid: String) {
        runBlocking(Dispatchers.IO) { Repository.get(this@MessagingService).address(fid) }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val payload = message.data["payload"] ?: return
        runBlocking(Dispatchers.IO) {
            Repository.get(this@MessagingService)
                .incoming(payload, message.priority == RemoteMessage.PRIORITY_HIGH)
        }
    }
}

class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork() =
        withContext(Dispatchers.IO) {
            if (Repository.get(applicationContext).drain()) Result.retry() else Result.success()
        }
}

class CleanupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork() =
        withContext(Dispatchers.IO) {
            Repository.get(applicationContext).cleanup()
            Result.success()
        }
}

class WidgetUpdateWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {
    override suspend fun doWork() =
        withContext(Dispatchers.IO) {
            try {
                Repository.get(applicationContext).updateWidgets()
                Result.success()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Result.retry()
            }
        }
}
