package id.couplemood

import org.junit.Assert.*
import org.junit.Test

class PairingProgressTest {
    private var now = 1_800_000_000_000L
    private val host = Engine(MemorySnapshot()) { now }.also { it.address("host") }
    private val store = MemorySnapshot()
    private val joiner = Engine(store) { now }.also { it.address("joiner") }

    private fun submit() {
        joiner.join(host.invite())
    }

    private fun accept() {
        val claim = joiner.pending().single()
        host.receive(claim.payload)
        joiner.delivered(claim.id)
    }

    @Test
    fun queuedAndWaitingProgressSurviveRestartUntilConfirmation() {
        submit()
        assertEquals(PairingStage.QUEUED, joiner.pairingProgress().stage)
        assertTrue(joiner.pairingProgress().busy)
        assertEquals(PairingStage.QUEUED, Engine(store) { now }.pairingProgress().stage)
        accept()
        val restarted = Engine(store) { now }
        assertEquals(PairingStage.WAITING, restarted.pairingProgress().stage)
        assertTrue(restarted.pairingProgress().busy)
        restarted.receive(host.pending().single().payload)
        assertEquals(PairingStage.CONNECTED, restarted.pairingProgress().stage)
        assertFalse(restarted.pairingProgress().busy)
        assertFalse(restarted.pairingProgress().pending)
    }

    @Test
    fun thirtySecondBoundaryStopsSpinnerAndAllowsRetryWithoutChangingRequest() {
        submit()
        val claim = joiner.pending().single()
        now += PAIRING_RETRY_MILLIS - 1
        assertTrue(joiner.pairingProgress().at(now).busy)
        assertFalse(joiner.pairingProgress().canRetry(now))
        now++
        assertEquals(PairingStage.DELAYED, joiner.pairingProgress().at(now).stage)
        assertFalse(joiner.pairingProgress().at(now).busy)
        assertTrue(joiner.pairingProgress().canRetry(now))
        joiner.retryClaim()
        assertEquals(claim.id, joiner.pending().single().id)
        assertEquals(claim.payload, joiner.pending().single().payload)
        assertTrue(joiner.pairingProgress().at(now).busy)
        assertFalse(joiner.pairingProgress().canRetry(now))
    }

    @Test
    fun permanentDeliveryFailureStopsSpinnerAndKeepsRetryCooldown() {
        submit()
        joiner.failed(joiner.pending().single().id)
        assertEquals(PairingStage.FAILED, joiner.pairingProgress().stage)
        assertFalse(joiner.pairingProgress().busy)
        assertFalse(joiner.pairingProgress().canRetry(now))
        now += PAIRING_RETRY_MILLIS
        assertTrue(joiner.pairingProgress().canRetry(now))
        joiner.retryClaim()
        assertEquals(PairingStage.QUEUED, joiner.pairingProgress().stage)
    }

    @Test
    fun lateConfirmationStillConnectsAfterWaitingTimeout() {
        submit()
        accept()
        now += PAIRING_RETRY_MILLIS
        assertEquals(PairingStage.DELAYED, joiner.pairingProgress().at(now).stage)
        joiner.receive(host.pending().single().payload)
        assertEquals(PairingStage.CONNECTED, joiner.pairingProgress().stage)
    }

    @Test
    fun rejectionAndCancellationEndLoadingAndDoNotRetry() {
        val key = host.invite()
        val winner =
            Engine(MemorySnapshot()) { now }
                .also {
                    it.address("winner")
                    it.join(key)
                }
        host.receive(winner.pending().single().payload)
        joiner.join(key)
        host.receive(joiner.pending().single().payload)
        joiner.receive(host.pending().first { it.fid == "joiner" }.payload)
        assertEquals(PairingStage.REJECTED, joiner.pairingProgress().stage)
        assertFalse(joiner.pairingProgress().busy)
        assertFalse(joiner.pairingProgress().canRetry(now + DAY))
        joiner.disconnect(false)
        assertEquals(PairingStage.IDLE, joiner.pairingProgress().stage)
        assertFalse(joiner.pairingProgress().pending)
    }

    @Test
    fun canceledAttemptIgnoresLateConfirmationAndExpiredQueueShowsFailure() {
        submit()
        accept()
        val result = host.pending().single().payload
        joiner.disconnect(false)
        joiner.receive(result)
        assertEquals(PairingStage.IDLE, joiner.pairingProgress().stage)

        host.disconnect(false)
        submit()
        now += DAY
        assertEquals(PairingStage.FAILED, joiner.pairingProgress().stage)
        assertFalse(joiner.pairingProgress().at(now).busy)
    }
}
