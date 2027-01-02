package id.couplemood

import org.junit.Assert.*
import org.junit.Test

class AdFlowsTest {
    private class ConsentFake : ConsentClient {
        override var available = true
        override var canRequestAds = false
        override var privacyOptionsRequired = false
        var updates = 0
        var forms = 0
        var privacyForms = 0
        var updateCallback: (String?) -> Unit = {}
        var formCallback: (String?) -> Unit = {}
        var privacyCallback: (String?) -> Unit = {}
        var immediateFailure: String? = null

        override fun update(done: (String?) -> Unit) {
            updates++
            updateCallback = done
            immediateFailure?.let(done)
        }

        override fun showIfRequired(done: (String?) -> Unit) {
            forms++
            formCallback = done
        }

        override fun showPrivacyOptions(done: (String?) -> Unit) {
            privacyForms++
            privacyCallback = done
        }
    }

    private class AdFake : RewardedPlacement {
        var shows = 0
        var earned: () -> Unit = {}
        var closed: () -> Unit = {}
        var failed: (String) -> Unit = {}

        override fun show(earned: () -> Unit, closed: () -> Unit, failed: (String) -> Unit) {
            shows++
            this.earned = earned
            this.closed = closed
            this.failed = failed
        }
    }

    private class RewardedFake : RewardedClient {
        var loads = 0
        var loaded: (RewardedPlacement) -> Unit = {}
        var failed: (String) -> Unit = {}

        override fun load(loaded: (RewardedPlacement) -> Unit, failed: (String) -> Unit) {
            loads++
            this.loaded = loaded
            this.failed = failed
        }
    }

    @Test
    fun consentSuccessEnablesAdsOnlyAfterSdkAllowsThem() {
        val sdk = ConsentFake()
        val state = AdsConsentState(sdk)
        state.gather()
        assertFalse(state.canRequestAds)
        assertTrue(state.busy)
        sdk.updateCallback(null)
        assertEquals(1, sdk.forms)
        assertFalse(state.canRequestAds)
        sdk.canRequestAds = true
        sdk.privacyOptionsRequired = true
        sdk.formCallback(null)
        assertTrue(state.canRequestAds)
        assertTrue(state.privacyOptionsRequired)
        assertFalse(state.busy)
        assertEquals("", state.error)
    }

    @Test
    fun synchronousConsentFailureIsNotErasedAndCanBeRetried() {
        val sdk = ConsentFake().apply { immediateFailure = "consent code 3" }
        val state = AdsConsentState(sdk)
        state.gather()
        assertEquals("consent code 3", state.error)
        assertFalse(state.canRequestAds)
        assertFalse(state.busy)
        sdk.immediateFailure = null
        state.gather()
        assertEquals(2, sdk.updates)
        assertTrue(state.busy)
    }

    @Test
    fun cachedConsentRemainsUsableIfRefreshFails() {
        val sdk = ConsentFake().apply { canRequestAds = true }
        val state = AdsConsentState(sdk)
        state.gather()
        assertTrue(state.canRequestAds)
        sdk.updateCallback("network unavailable")
        assertTrue(state.canRequestAds)
        assertEquals("network unavailable", state.error)
        assertFalse(state.busy)
    }

    @Test
    fun consentFormFailureDoesNotBypassConsent() {
        val sdk = ConsentFake()
        val state = AdsConsentState(sdk)
        state.gather()
        sdk.updateCallback(null)
        sdk.formCallback("form unavailable")
        assertFalse(state.canRequestAds)
        assertEquals("form unavailable", state.error)
        assertFalse(state.busy)
    }

    @Test
    fun consentIsNotRequestedTwiceWhileBusyAndDisposedCallbacksAreIgnored() {
        val sdk = ConsentFake()
        val state = AdsConsentState(sdk)
        state.gather()
        state.gather()
        assertEquals(1, sdk.updates)
        state.dispose()
        sdk.canRequestAds = true
        sdk.updateCallback(null)
        assertEquals(0, sdk.forms)
        assertFalse(state.canRequestAds)
        state.gather()
        assertEquals(1, sdk.updates)
    }

    @Test
    fun privacyOptionsUpdateTheAdGateAfterRevocation() {
        val sdk =
            ConsentFake().apply {
                canRequestAds = true
                privacyOptionsRequired = true
            }
        val state = AdsConsentState(sdk)
        state.gather()
        sdk.updateCallback(null)
        sdk.formCallback(null)
        state.showPrivacyOptions()
        state.showPrivacyOptions()
        assertEquals(1, sdk.privacyForms)
        sdk.canRequestAds = false
        sdk.privacyCallback(null)
        assertFalse(state.canRequestAds)
        assertFalse(state.busy)
    }

    @Test
    fun unavailableActivityDoesNotStartConsentRequests() {
        val sdk = ConsentFake().apply { available = false }
        val state = AdsConsentState(sdk)
        state.gather()
        state.showPrivacyOptions()
        assertEquals(0, sdk.updates)
        assertEquals(0, sdk.privacyForms)
        assertFalse(state.busy)
    }

    @Test
    fun rewardedLoadsShowsAndGrantsOnlyOnceAfterEarnedCallback() {
        val sdk = RewardedFake()
        val grants = mutableListOf<Long>()
        val flow = RewardedFlow(sdk, { true }, { grants.add(it) })
        val ad = AdFake()
        flow.start(123L)
        flow.start(123L)
        assertEquals(1, sdk.loads)
        assertTrue(flow.busy)
        sdk.loaded(ad)
        sdk.loaded(ad)
        assertEquals(1, ad.shows)
        assertTrue(grants.isEmpty())
        ad.earned()
        ad.earned()
        assertEquals(listOf(123L), grants)
        ad.closed()
        assertFalse(flow.busy)
    }

    @Test
    fun loadFailureResetsBusyAndAllowsManualRetryWithoutReward() {
        val sdk = RewardedFake()
        var grants = 0
        val flow = RewardedFlow(sdk, { true }, { grants++ })
        flow.start(123L)
        sdk.failed("no fill code 3")
        assertEquals(0, grants)
        assertFalse(flow.busy)
        assertEquals("no fill code 3", flow.error)
        flow.start(123L)
        assertEquals(2, sdk.loads)
        assertEquals("", flow.error)
    }

    @Test
    fun closingAdBeforeEarnedDoesNotGrantBonus() {
        val sdk = RewardedFake()
        var grants = 0
        val flow = RewardedFlow(sdk, { true }, { grants++ })
        val ad = AdFake()
        flow.start(123L)
        sdk.loaded(ad)
        ad.closed()
        assertEquals(0, grants)
        assertFalse(flow.busy)
    }

    @Test
    fun failedShowDoesNotGrantBonusAndAllowsRetry() {
        val sdk = RewardedFake()
        var grants = 0
        val flow = RewardedFlow(sdk, { true }, { grants++ })
        val ad = AdFake()
        flow.start(123L)
        sdk.loaded(ad)
        ad.failed("show failed")
        ad.earned()
        assertEquals(0, grants)
        assertEquals("show failed", flow.error)
        assertFalse(flow.busy)
        flow.start(123L)
        assertEquals(2, sdk.loads)
    }

    @Test
    fun expiredPeriodOrRevokedConsentDuringLoadPreventsShow() {
        val sdk = RewardedFake()
        var eligible = true
        val flow = RewardedFlow(sdk, { eligible }, { fail("Unexpected reward") })
        val ad = AdFake()
        flow.start(123L)
        eligible = false
        sdk.loaded(ad)
        assertEquals(0, ad.shows)
        assertFalse(flow.busy)
        flow.start(123L)
        assertEquals(1, sdk.loads)
    }

    @Test
    fun disposedScreenDoesNotShowLoadedAd() {
        val sdk = RewardedFake()
        val flow = RewardedFlow(sdk, { true }, { fail("Unexpected reward") })
        val ad = AdFake()
        flow.start(123L)
        flow.dispose()
        sdk.loaded(ad)
        assertEquals(0, ad.shows)
    }

    @Test
    fun oldDismissCallbackCannotFinishANewerLoad() {
        val sdk = RewardedFake()
        val flow = RewardedFlow(sdk, { true }, {})
        val ad = AdFake()
        flow.start(123L)
        sdk.loaded(ad)
        ad.closed()
        flow.start(123L)
        ad.closed()
        assertTrue(flow.busy)
        sdk.failed("network")
        assertFalse(flow.busy)
    }

    @Test
    fun mediatedRewardAfterDismissalCanStillBeGrantedOnce() {
        val sdk = RewardedFake()
        var grants = 0
        val flow = RewardedFlow(sdk, { true }, { grants++ })
        val ad = AdFake()
        flow.start(123L)
        sdk.loaded(ad)
        ad.closed()
        ad.earned()
        ad.earned()
        assertEquals(1, grants)
    }

    @Test
    fun rewardedFlowAndDomainRejectAnEarnedCallbackAfterThirtyMinuteBoundary() {
        val domain = EngineTest()
        val (engine, _) = domain.pair()
        engine.mood("01", "")
        domain.now += 1001
        engine.mood("02", "")
        val period = engine.moodQuota().resetAt
        val sdk = RewardedFake()
        val flow =
            RewardedFlow(sdk, { engine.moodQuota().canWatchAd }, { engine.grantMoodReward(it) })
        val ad = AdFake()
        flow.start(period)
        sdk.loaded(ad)
        domain.now = period
        ad.earned()
        ad.closed()
        assertEquals(MoodQuota(), engine.moodQuota())
    }
}
