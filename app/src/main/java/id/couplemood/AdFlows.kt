package id.couplemood

import androidx.compose.runtime.*

/** SDK boundary: tests drive the same consent state that gates real ad requests. */
internal interface ConsentClient {
    val available: Boolean
    val canRequestAds: Boolean
    val privacyOptionsRequired: Boolean

    fun update(done: (String?) -> Unit)

    fun showIfRequired(done: (String?) -> Unit)

    fun showPrivacyOptions(done: (String?) -> Unit)
}

@Stable
internal class AdsConsentState(private val client: ConsentClient) {
    var canRequestAds by mutableStateOf(false)
        private set

    var busy by mutableStateOf(false)
        private set

    var privacyOptionsRequired by mutableStateOf(false)
        private set

    var error by mutableStateOf("")
        private set

    private var active = true

    private fun usable() = active && client.available

    private fun refresh(failure: String? = null) {
        if (!usable()) return
        canRequestAds = client.canRequestAds
        privacyOptionsRequired = client.privacyOptionsRequired
        error =
            failure
                ?: if (!canRequestAds)
                    "Iklan belum dapat dimuat berdasarkan status privasi saat ini."
                else ""
    }

    private fun finish(failure: String?) {
        if (!usable()) return
        refresh(failure)
        busy = false
    }

    fun gather() {
        if (!usable() || busy) return
        busy = true
        error = ""
        client.update { failure ->
            if (usable()) {
                if (failure != null) finish(failure)
                else {
                    refresh()
                    client.showIfRequired(::finish)
                }
            }
        }
        // Cached consent is usable after update starts; don't erase a synchronous failure.
        if (busy) refresh()
    }

    fun showPrivacyOptions() {
        if (!usable() || busy || !privacyOptionsRequired) return
        busy = true
        client.showPrivacyOptions(::finish)
    }

    fun dispose() {
        active = false
    }
}

internal interface RewardedPlacement {
    fun show(earned: () -> Unit, closed: () -> Unit, failed: (String) -> Unit)
}

internal fun interface RewardedClient {
    fun load(loaded: (RewardedPlacement) -> Unit, failed: (String) -> Unit)
}

/** Controls one opt-in load/show attempt; only earned() can grant the captured period. */
@Stable
internal class RewardedFlow(
    private val client: RewardedClient,
    private val eligible: (Long) -> Boolean,
    private val grant: (Long) -> Unit,
) {
    var busy by mutableStateOf(false)
        private set

    var error by mutableStateOf("")
        private set

    private var active = true
    private var generation = 0

    fun start(period: Long) {
        if (!active || busy || !eligible(period)) return
        busy = true
        error = ""
        val attempt = ++generation
        var loadHandled = false
        fun finish(failure: String = "") {
            if (active && attempt == generation) {
                busy = false
                error = failure
            }
        }
        client.load(
            { ad ->
                if (!loadHandled) {
                    loadHandled = true
                    if (active && eligible(period)) {
                        var rewarded = false
                        var showFailed = false
                        ad.show(
                            earned = {
                                // Earned can follow dismissal for some mediated networks.
                                // The repository independently rejects expired/duplicate quota
                                // rewards.
                                if (!rewarded && !showFailed) {
                                    rewarded = true
                                    grant(period)
                                }
                            },
                            closed = { finish() },
                            failed = {
                                showFailed = true
                                finish(it)
                            },
                        )
                    } else finish()
                }
            },
            { failure ->
                if (!loadHandled) {
                    loadHandled = true
                    finish(failure)
                }
            },
        )
    }

    fun dispose() {
        active = false
    }
}
