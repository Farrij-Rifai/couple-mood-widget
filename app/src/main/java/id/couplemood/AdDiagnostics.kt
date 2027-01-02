package id.couplemood

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

internal enum class AdPlacement(val label: String) {
    BANNER("Banner riwayat"),
    REWARDED("Video berhadiah");

    val unitId: String
        get() = if (this == BANNER) BuildConfig.BANNER else BuildConfig.REWARDED
}

internal data class AdFailure(
    val placement: AdPlacement,
    val domain: String,
    val code: Int,
    val sdkMessage: String,
    val loading: Boolean,
    val responseId: String? = null,
    val adapters: List<String> = emptyList(),
) {
    val noFill: Boolean
        get() = loading && domain == "com.google.android.gms.ads" && code == 3

    val userMessage: String
        get() {
            val reason =
                if (noFill) "AdMob belum menyediakan iklan untuk permintaan ini. Coba lagi nanti."
                else if (!loading) "Iklan tidak dapat ditampilkan. Coba lagi nanti."
                else if (domain == "com.google.android.gms.ads")
                    when (code) {
                        1 -> "Permintaan iklan ditolak. Periksa konfigurasi AdMob."
                        2 -> "Koneksi ke layanan iklan gagal. Periksa internet."
                        else -> "Iklan belum dapat dimuat. Coba lagi nanti."
                    }
                else "Iklan belum dapat dimuat. Coba lagi nanti."
            return "$reason (kode $code)"
        }

    fun details(): String =
        buildString {
                appendLine("Format: ${placement.label}")
                appendLine("Ad unit: ${placement.unitId}")
                appendLine("Tahap: ${if (loading) "load" else "show"}")
                appendLine("Domain: $domain; kode: $code")
                appendLine("Pesan SDK: $sdkMessage")
                appendLine("Response ID: ${responseId ?: "tidak tersedia"}")
                adapters.forEach { appendLine(it) }
            }
            .trimEnd()
}

/** In-memory diagnostics only; never includes consent strings or adapter credentials. */
internal object AdsDiagnostics {
    private val state = MutableStateFlow<Map<AdPlacement, AdFailure>>(emptyMap())
    val failures = state.asStateFlow()

    fun failed(failure: AdFailure) {
        state.update { it + (failure.placement to failure) }
    }

    fun loaded(placement: AdPlacement) {
        state.update { it - placement }
    }
}

@Composable
internal fun AdDiagnosticsCard(consent: AdsConsentState) {
    val failures by AdsDiagnostics.failures.collectAsState()
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    val mode =
        if (BuildConfig.BANNER.startsWith("ca-app-pub-3940256099942544/")) "Unit uji Google"
        else "ID AdMob produksi"
    Card {
        Column(Modifier.padding(16.dp)) {
            Text("Diagnosis iklan")
            Text(mode)
            if (failures.isEmpty()) Text("Tidak ada kegagalan iklan aktif yang tercatat.")
            failures.values.forEach { failure ->
                Text("${failure.placement.label}: ${failure.userMessage}")
            }
            if (failures.values.any { it.noFill })
                Text(
                    "Jika terus berulang, pemilik aplikasi perlu memeriksa status aplikasi dan penayangan di AdMob."
                )
            TextButton(
                onClick = {
                    val report = buildString {
                        appendLine(
                            "Couple Mood ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                        )
                        appendLine("Iklan: $mode; SDK: ${MobileAds.getVersion()}")
                        appendLine("Consent mengizinkan request: ${consent.canRequestAds}")
                        appendLine("Banner: ${BuildConfig.BANNER}")
                        appendLine("Rewarded: ${BuildConfig.REWARDED}")
                        failures.values.forEach {
                            appendLine()
                            appendLine(it.details())
                        }
                    }
                    context
                        .getSystemService(ClipboardManager::class.java)
                        .setPrimaryClip(
                            ClipData.newPlainText("Diagnosis iklan Couple Mood", report)
                        )
                    copied = true
                }
            ) {
                Text(if (copied) "Diagnosis tersalin · Salin lagi" else "Salin diagnosis iklan")
            }
        }
    }
}
