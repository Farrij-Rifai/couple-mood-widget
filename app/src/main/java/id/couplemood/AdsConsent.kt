package id.couplemood

import android.app.Activity
import android.util.Log
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.LoadAdError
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

internal fun adFailureText(
    failure: AdError,
    placement: AdPlacement,
    loading: Boolean = true,
): String {
    val response = (failure as? LoadAdError)?.responseInfo
    val report =
        AdFailure(
            placement = placement,
            domain = failure.domain,
            code = failure.code,
            sdkMessage = failure.message,
            loading = loading,
            responseId = response?.responseId,
            // Deliberately omit adapter credentials and ResponseInfo.responseExtras.
            adapters =
                response?.adapterResponses.orEmpty().map { adapter ->
                    val error = adapter.adError
                    "Adapter: ${adapter.adapterClassName}; ${adapter.latencyMillis} ms; " +
                        (error?.let { "${it.domain}/${it.code}: ${it.message}" } ?: "tanpa error")
                },
        )
    AdsDiagnostics.failed(report)
    Log.w("CoupleMoodAds", report.details())
    return report.userMessage
}
