package id.couplemood

import android.app.Activity
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import com.google.android.gms.ads.AdError
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.FormError
import com.google.android.ump.UserMessagingPlatform

/** Android implementation; no SDK behavior is replaced in application builds. */
private class AndroidConsentClient(private val activity: Activity?) : ConsentClient {
    override val available
        get() = activity != null && !activity.isFinishing && !activity.isDestroyed

    private val consent
        get() = UserMessagingPlatform.getConsentInformation(activity!!)

    override val canRequestAds
        get() = consent.canRequestAds()

    override val privacyOptionsRequired
        get() =
            consent.privacyOptionsRequirementStatus ==
                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    private fun failure(error: FormError?): String? {
        if (error == null) return null
        Log.w("CoupleMoodAds", "consent_failed code=${error.errorCode}: ${error.message}")
        return "Persetujuan iklan belum tersedia (kode ${error.errorCode}). Coba lagi nanti."
    }

    override fun update(done: (String?) -> Unit) {
        consent.requestConsentInfoUpdate(
            activity!!,
            ConsentRequestParameters.Builder().build(),
            { done(null) },
            { done(failure(it)) },
        )
    }

    override fun showIfRequired(done: (String?) -> Unit) {
        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity!!) { done(failure(it)) }
    }

    override fun showPrivacyOptions(done: (String?) -> Unit) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity!!) { done(failure(it)) }
    }
}

@Composable
internal fun rememberAdsConsent(): AdsConsentState {
    val activity = LocalActivity.current
    val state = remember(activity) { AdsConsentState(AndroidConsentClient(activity)) }
    DisposableEffect(state) { onDispose { state.dispose() } }
    LaunchedEffect(state) { state.gather() }
    return state
}

internal fun adFailureText(failure: AdError, loading: Boolean = true): String {
    Log.w(
        "CoupleMoodAds",
        "ad_failed domain=${failure.domain} code=${failure.code}: ${failure.message}",
    )
    val reason =
        if (loading && failure.domain == "com.google.android.gms.ads")
            when (failure.code) {
                1 -> "Permintaan iklan ditolak. Periksa konfigurasi AdMob."
                2 -> "Koneksi ke layanan iklan gagal. Periksa internet."
                3 -> "Belum ada iklan tersedia saat ini. Coba lagi nanti."
                else -> "Iklan belum dapat dimuat. Coba lagi nanti."
            }
        else if (loading) "Iklan belum dapat dimuat. Coba lagi nanti."
        else "Iklan tidak dapat ditampilkan. Coba lagi nanti."
    return "$reason (kode ${failure.code})"
}
