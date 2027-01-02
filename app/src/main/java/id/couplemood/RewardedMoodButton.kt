package id.couplemood

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

private class GoogleRewardedClient(private val activity: Activity) : RewardedClient {
    override fun load(loaded: (RewardedPlacement) -> Unit, failed: (String) -> Unit) {
        MobileAds.initialize(activity.applicationContext) {
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) {
                    failed("Iklan dibatalkan karena layar sudah ditutup.")
                    return@runOnUiThread
                }
                RewardedAd.load(
                    activity,
                    BuildConfig.REWARDED,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdFailedToLoad(failure: LoadAdError) {
                            failed(adFailureText(failure, AdPlacement.REWARDED))
                        }

                        override fun onAdLoaded(ad: RewardedAd) {
                            AdsDiagnostics.loaded(AdPlacement.REWARDED)
                            loaded(
                                object : RewardedPlacement {
                                    override fun show(
                                        earned: () -> Unit,
                                        closed: () -> Unit,
                                        failed: (String) -> Unit,
                                    ) {
                                        ad.fullScreenContentCallback =
                                            object : FullScreenContentCallback() {
                                                override fun onAdDismissedFullScreenContent() {
                                                    closed()
                                                }

                                                override fun onAdFailedToShowFullScreenContent(
                                                    failure: AdError
                                                ) {
                                                    failed(
                                                        adFailureText(
                                                            failure,
                                                            AdPlacement.REWARDED,
                                                            loading = false,
                                                        )
                                                    )
                                                }
                                            }
                                        ad.show(activity) { earned() }
                                    }
                                }
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun RewardedMoodButton(resetAt: Long, repo: Repository, consent: AdsConsentState) {
    val activity = LocalActivity.current ?: return
    val flow =
        remember(activity, repo, consent) {
            RewardedFlow(
                GoogleRewardedClient(activity),
                eligible = { period ->
                    consent.canRequestAds &&
                        !activity.isFinishing &&
                        !activity.isDestroyed &&
                        repo.ui.value.connected &&
                        repo.ui.value.quota.at(System.currentTimeMillis()).let {
                            it.canWatchAd && it.resetAt == period
                        }
                },
                grant = { repo.rewardMood(it) },
            )
        }
    DisposableEffect(flow) { onDispose { flow.dispose() } }
    Column {
        if (!consent.canRequestAds) {
            Text(if (consent.busy) "Menyiapkan persetujuan iklan…" else consent.error)
            TextButton(onClick = { consent.gather() }, enabled = !consent.busy) {
                Text("Coba siapkan iklan lagi")
            }
        }
        OutlinedButton(
            enabled = !flow.busy && consent.canRequestAds,
            onClick = { flow.start(resetAt) },
        ) {
            Text(if (flow.busy) "Menyiapkan iklan…" else "Tonton iklan · +2 kiriman")
        }
        if (flow.error.isNotEmpty()) Text(flow.error)
    }
}
