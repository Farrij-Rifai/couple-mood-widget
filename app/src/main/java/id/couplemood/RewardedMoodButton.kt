package id.couplemood

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

@Composable
internal fun RewardedMoodButton(resetAt: Long, repo: Repository) {
    val activity = LocalActivity.current
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var active by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { active = false } }

    Column {
        OutlinedButton(
            enabled = !busy && activity != null,
            onClick = {
                val host = activity ?: return@OutlinedButton
                // Capture the period before loading: an old callback must never reward a new hour.
                val period = resetAt
                busy = true
                error = ""
                fun eligible(): Boolean =
                    active &&
                        !host.isFinishing &&
                        !host.isDestroyed &&
                        repo.ui.value.connected &&
                        repo.ui.value.quota.at(System.currentTimeMillis()).let {
                            it.canWatchAd && it.resetAt == period
                        }
                fun loadAd() {
                    if (!eligible()) {
                        busy = false
                        return
                    }
                    MobileAds.initialize(host) {
                        host.runOnUiThread {
                            if (!eligible()) {
                                busy = false
                                return@runOnUiThread
                            }
                            RewardedAd.load(
                                host,
                                BuildConfig.REWARDED,
                                AdRequest.Builder().build(),
                                object : RewardedAdLoadCallback() {
                                    override fun onAdFailedToLoad(failure: LoadAdError) {
                                        busy = false
                                        error =
                                            "Iklan belum tersedia. Coba lagi nanti; kuota tidak berubah."
                                    }

                                    override fun onAdLoaded(ad: RewardedAd) {
                                        if (!eligible()) {
                                            busy = false
                                            return
                                        }
                                        ad.fullScreenContentCallback =
                                            object : FullScreenContentCallback() {
                                                override fun onAdDismissedFullScreenContent() {
                                                    busy = false
                                                }

                                                override fun onAdFailedToShowFullScreenContent(
                                                    failure: AdError
                                                ) {
                                                    busy = false
                                                    error =
                                                        "Iklan tidak dapat ditampilkan. Coba lagi nanti."
                                                }
                                            }
                                        ad.show(host) { repo.rewardMood(period) }
                                    }
                                },
                            )
                        }
                    }
                }
                val consent = UserMessagingPlatform.getConsentInformation(host)
                consent.requestConsentInfoUpdate(
                    host,
                    ConsentRequestParameters.Builder().build(),
                    {
                        if (active && !host.isFinishing && !host.isDestroyed) {
                            UserMessagingPlatform.loadAndShowConsentFormIfRequired(host) {
                                if (consent.canRequestAds()) loadAd()
                                else {
                                    busy = false
                                    error = "Iklan belum dapat dimuat. Kuota akan pulih otomatis."
                                }
                            }
                        } else busy = false
                    },
                    {
                        if (consent.canRequestAds()) loadAd()
                        else {
                            busy = false
                            error = "Persetujuan iklan belum tersedia. Coba lagi nanti."
                        }
                    },
                )
            },
        ) {
            Text(if (busy) "Menyiapkan iklan…" else "Tonton iklan · +2 kiriman")
        }
        if (error.isNotEmpty()) Text(error)
    }
}
