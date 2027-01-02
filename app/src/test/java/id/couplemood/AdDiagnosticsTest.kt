package id.couplemood

import org.junit.Assert.*
import org.junit.Test

class AdDiagnosticsTest {
    private val failure =
        AdFailure(
            placement = AdPlacement.REWARDED,
            domain = "com.google.android.gms.ads",
            code = 3,
            sdkMessage = "No fill.",
            loading = true,
            responseId = "test-response",
        )

    @Test
    fun fullscreenAndOtherProviderCodesAreNotMisdiagnosedAsNoFill() {
        assertTrue(failure.noFill)
        assertFalse(failure.copy(loading = false).noFill)
        assertFalse(failure.copy(domain = "another.adapter").noFill)
        assertFalse(failure.copy(code = 2).noFill)
        assertTrue(failure.userMessage.contains("AdMob belum menyediakan"))
        assertTrue(failure.copy(loading = false).userMessage.contains("tidak dapat ditampilkan"))
        assertFalse(
            failure.copy(domain = "another.adapter").userMessage.contains("AdMob belum menyediakan")
        )
    }

    @Test
    fun reportPreservesProviderEvidenceAndDistinguishesAdUnits() {
        val details = failure.details()
        assertTrue(details.contains(BuildConfig.REWARDED))
        assertTrue(details.contains("test-response"))
        assertTrue(details.contains("No fill."))
        val banner = failure.copy(placement = AdPlacement.BANNER, responseId = null)
        assertTrue(banner.details().contains(BuildConfig.BANNER))
        assertTrue(banner.details().contains("Response ID: tidak tersedia"))
        assertNotEquals(failure.details(), banner.details())
    }

    @Test
    fun successfulLoadDoesNotEraseTheOtherFormatsFailure() {
        try {
            AdsDiagnostics.failed(failure)
            val banner = failure.copy(placement = AdPlacement.BANNER)
            AdsDiagnostics.failed(banner)
            assertEquals(2, AdsDiagnostics.failures.value.size)
            AdsDiagnostics.loaded(AdPlacement.BANNER)
            assertEquals(mapOf(AdPlacement.REWARDED to failure), AdsDiagnostics.failures.value)
            AdsDiagnostics.loaded(AdPlacement.REWARDED)
            assertTrue(AdsDiagnostics.failures.value.isEmpty())
        } finally {
            AdsDiagnostics.loaded(AdPlacement.BANNER)
            AdsDiagnostics.loaded(AdPlacement.REWARDED)
        }
    }
}
