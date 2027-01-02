package id.couplemood

import org.junit.Assert.*
import org.junit.Test

class EngineTest {
    var now = 1800000000000L

    fun engine(fid: String) = Engine(MemorySnapshot(), { now }).also { it.address(fid) }

    fun transfer(a: Engine, b: Engine) {
        a.pending().forEach { q ->
            b.receive(q.payload)
            a.delivered(q.id)
        }
    }

    fun pair(): Pair<Engine, Engine> {
        val a = engine("host-address")
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        transfer(a, b)
        assertTrue(a.connected())
        assertTrue(b.connected())
        return a to b
    }

    @Test
    fun firstClaimWinsAndRetriesSurviveRestart() {
        val store = MemorySnapshot()
        val a = Engine(store, { now })
        a.address("host-address")
        val key = a.invite()
        val b = engine("peer-address")
        val c = engine("third-address")
        b.join(key)
        c.join(key)
        transfer(b, a)
        transfer(c, a)
        val restart = Engine(store, { now })
        restart.pending().forEach { q ->
            if (q.fid == "peer-address") b.receive(q.payload) else c.receive(q.payload)
        }
        assertTrue(b.connected())
        assertFalse(c.connected())
        now += DAY * 2
        b.let { assertTrue(it.connected()) }
        assertTrue(restart.connected())
    }

    @Test
    fun canceledJoinIgnoresLateConfirmation() {
        val a = engine("host-address")
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        b.disconnect(false)
        transfer(a, b)
        assertFalse(b.connected())
    }

    @Test
    fun expiresInvitationAndValidatesKey() {
        val a = engine("host-address")
        val key = a.invite()
        now += DAY + 1
        assertThrows(IllegalArgumentException::class.java) { engine("peer-address").join(key) }
        assertThrows(IllegalArgumentException::class.java) { a.join("invalid") }
    }

    @Test
    fun deduplicatesAndKeepsNewestMoodWithReorderedDelivery() {
        val (a, b) = pair()
        a.mood("01", "halo 💛")
        now += 1001
        a.mood("02", "")
        val list = a.pending().reversed()
        list.forEach {
            b.receive(it.payload)
            b.receive(it.payload)
        }
        assertEquals(2, b.history().size)
        assertEquals("02", b.latest()!!.mood)
    }

    @Test
    fun reactionBeforeMoodAndRemovalAreOrdered() {
        val (a, b) = pair()
        a.mood("01", "")
        transfer(a, b)
        val id = a.history().single().id
        b.react(id, "❤️")
        b.react(id, "")
        b.pending().reversed().forEach { a.receive(it.payload) }
        assertEquals("", a.reaction(id))
    }

    @Test
    fun notesAndSlotsFollowProductLimits() {
        val (a, _) = pair()
        a.mood("01", "💛".repeat(100))
        now += 1001
        assertThrows(IllegalArgumentException::class.java) { a.mood("01", "a".repeat(101)) }
        assertThrows(IllegalArgumentException::class.java) { a.mood("01", "line\nline") }
        assertEquals(16, Catalog.moods.size)
    }

    @Test
    fun queueExpiresAndRetryKeepsIdentity() {
        val (a, _) = pair()
        a.mood("01", "")
        val q = a.pending().single()
        now += DAY + 1
        assertTrue(a.pending().isEmpty())
        assertEquals("failed", a.history().single().status)
        a.retry(q.id)
        assertEquals(q.id, a.pending().single().id)
    }

    @Test
    fun disconnectClearsQueueAndRejectsOldSession() {
        val (a, b) = pair()
        b.mood("01", "")
        val old = b.pending().single().payload
        a.disconnect(true)
        assertFalse(a.connected())
        assertNull(a.latest())
        assertNull(a.receive(old))
        assertTrue(a.history().isEmpty())
    }

    @Test
    fun historyExpiresAndSameMoodCanBeSentAgain() {
        val (a, b) = pair()
        a.mood("01", "")
        transfer(a, b)
        assertThrows(IllegalArgumentException::class.java) { a.mood("01", "") }
        now += 1001
        a.mood("01", "")
        transfer(a, b)
        assertEquals(2, b.history().size)
        now += 30 * DAY + 1
        b.clean()
        assertTrue(b.history().isEmpty())
        assertNull(b.latest())
    }

    @Test
    fun simultaneousClaimantsAndLostConfirmation() {
        val a = engine("host-address")
        val b = engine("peer-address")
        val c = engine("third-address")
        val invitation = a.invite()
        b.join(invitation)
        c.join(invitation)
        val bc = b.pending().single()
        val cc = c.pending().single()
        val pool = java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            val one = pool.submit { a.receive(bc.payload) }
            val two = pool.submit { a.receive(cc.payload) }
            one.get()
            two.get()
            val responses = a.pending()
            responses.filter { it.fid == "peer-address" }.forEach { b.receive(it.payload) }
            responses.filter { it.fid == "third-address" }.forEach { c.receive(it.payload) }
            assertTrue(b.connected() xor c.connected())
            val winner = if (b.connected()) b else c
            val claim = if (b.connected()) bc else cc
            now += 2 * DAY
            a.receive(claim.payload)
            a.pending()
                .filter {
                    it.fid == claim.fid ||
                        it.fid == if (winner === b) "peer-address" else "third-address"
                }
                .forEach { winner.receive(it.payload) }
            assertTrue(winner.connected())
        } finally {
            pool.shutdownNow()
        }
    }

    @Test
    fun confirmationRetryAfterRestartAndInvitationExpiry() {
        val store = MemorySnapshot()
        val a = Engine(store, { now })
        a.address("host-address")
        val b = engine("peer-address")
        b.join(a.invite())
        val claim = b.pending().single()
        transfer(b, a)
        a.pending().forEach { a.delivered(it.id) }
        val restarted = Engine(store, { now })
        now += 2 * DAY
        restarted.receive(claim.payload)
        transfer(restarted, b)
        assertTrue(b.connected())
    }

    @Test
    fun reactionReachesOwnerBeforeReferencedMoodIsDelivered() {
        val (a, b) = pair()
        a.mood("01", "")
        val mood = a.pending().single()
        b.receive(mood.payload)
        b.react(a.history().single().id, "🤗")
        transfer(b, a)
        assertEquals("🤗", a.reaction(a.history().single().id))
    }

    @Test
    fun clearHistoryPreservesWidgetAndDuplicateSuppression() {
        val (a, b) = pair()
        a.mood("01", "")
        val packet = a.pending().single()
        b.receive(packet.payload)
        b.clearHistory()
        b.receive(packet.payload)
        assertTrue(b.history().isEmpty())
        assertEquals("01", b.latest()!!.mood)
    }

    @Test
    fun thirdClientDoesNotAcquireSessionFromOtherConfirmation() {
        val a = engine("host-address")
        val b = engine("peer-address")
        val c = engine("third-address")
        val invite = a.invite()
        b.join(invite)
        c.join(invite)
        transfer(b, a)
        val confirmation = a.pending().single()
        assertNull(c.receive(confirmation.payload))
        assertFalse(c.connected())
    }

    @Test
    fun hundredFourByteCodePointsFitTransportAndChangedSlotsKeepIds() {
        val (a, b) = pair()
        a.mood("01", "💛".repeat(100))
        val q = a.pending().single()
        assertTrue(q.payload.length + 9 <= 4096)
        transfer(a, b)
        assertEquals("💛".repeat(100), b.history().single().note)
        assertEquals("01", b.latest()!!.mood)
    }

    @Test
    fun addressChangeRetargetsQueuedMessagesAndSurvivesRestart() {
        val store = MemorySnapshot()
        val a = Engine(store, { now }).also { it.address("host-address") }
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        transfer(a, b)
        a.mood("01", "Masih offline")
        val queued = a.pending().single()
        b.address("new-peer-address")
        transfer(b, a)
        val restored = Engine(store, { now }).pending().single()
        assertEquals(queued.id, restored.id)
        assertEquals(queued.payload, restored.payload)
        assertEquals("new-peer-address", restored.fid)
    }

    @Test
    fun expiredHistoryAlsoRemovesUndeliveredPayloadAfterManualRetry() {
        val store = MemorySnapshot()
        val a = Engine(store, { now }).also { it.address("host-address") }
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        transfer(a, b)
        a.mood("01", "Catatan lama")
        val packet = a.pending().single()
        now += 29 * DAY
        a.retry(packet.id)
        now += DAY + 1
        a.clean()
        assertTrue(a.history().isEmpty())
        assertFalse(store.read().contains(packet.payload))
        assertTrue(a.pending().isEmpty())
    }

    @Test
    fun moodBeforePairingConfirmationSurvivesRestartAndIsNotDuplicated() {
        val a = engine("host-address")
        val store = MemorySnapshot()
        val b = Engine(store, { now }).also { it.address("peer-address") }
        b.join(a.invite())
        transfer(b, a)
        val confirmation = a.pending().single()
        a.mood("01", "Pesan pertama")
        val mood = a.pending().first { it.kind == "mood" }
        assertNull(b.receive(mood.payload))
        assertNull(b.receive(mood.payload))
        assertTrue(b.history().isEmpty())
        val restarted = Engine(store, { now })
        assertEquals("mood", restarted.receive(confirmation.payload)?.kind)
        assertTrue(restarted.connected())
        assertEquals("Pesan pertama", restarted.history().single().note)
        assertEquals("01", restarted.latest()!!.mood)
        assertNull(restarted.receive(mood.payload))
        assertEquals(1, restarted.history().size)
    }

    @Test
    fun reorderedMoodsBeforeConfirmationKeepNewestWidget() {
        val a = engine("host-address")
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        val confirmation = a.pending().single()
        a.mood("01", "pertama")
        now += 1001
        a.mood("02", "kedua")
        a.pending().filter { it.kind == "mood" }.reversed().forEach { b.receive(it.payload) }
        b.receive(confirmation.payload)
        assertEquals(2, b.history().size)
        assertEquals("02", b.latest()!!.mood)
    }

    @Test
    fun disconnectBeforeConfirmationCannotLeaveTheJoinerConnected() {
        val a = engine("host-address")
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        val confirmation = a.pending().single()
        a.disconnect(false)
        b.receive(a.pending().single().payload)
        b.receive(confirmation.payload)
        assertFalse(b.connected())
        assertNull(b.latest())
    }

    @Test
    fun canceledJoinDiscardsMoodReceivedBeforeConfirmation() {
        val a = engine("host-address")
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        val confirmation = a.pending().single()
        a.mood("01", "")
        b.receive(a.pending().first { it.kind == "mood" }.payload)
        b.disconnect(false)
        b.receive(confirmation.payload)
        assertFalse(b.connected())
        assertTrue(b.history().isEmpty())
        assertNull(b.latest())
    }

    @Test
    fun olderMoodDoesNotReplaceTheNewestNotification() {
        val (a, b) = pair()
        a.mood("01", "older")
        now += 1001
        a.mood("02", "newer")
        val packets = a.pending()
        assertNotNull(b.receive(packets[1].payload))
        assertNull(b.receive(packets[0].payload))
        assertEquals(2, b.history().size)
        assertEquals("02", b.latest()!!.mood)
    }

    @Test
    fun addressChangeBeforeConfirmationUpdatesThePairedDestination() {
        val a = engine("host-address")
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        val confirmation = a.pending().single()
        a.address("new-host-address")
        b.receive(a.pending().first { it.kind == "address" }.payload)
        b.receive(confirmation.payload)
        b.mood("01", "balasan")
        assertEquals("new-host-address", b.pending().single().fid)
    }

    @Test
    fun bufferedMoodExpiresAndIsRemovedFromStorage() {
        val a = engine("host-address")
        val store = MemorySnapshot()
        val b = Engine(store, { now }).also { it.address("peer-address") }
        b.join(a.invite())
        transfer(b, a)
        val confirmation = a.pending().single()
        a.mood("01", "")
        val payload = a.pending().first { it.kind == "mood" }.payload
        b.receive(payload)
        assertTrue(store.read().contains(payload))
        now += DAY
        b.clean()
        assertFalse(store.read().contains(payload))
        assertNull(b.receive(confirmation.payload))
        assertTrue(b.connected())
        assertTrue(b.history().isEmpty())
    }

    @Test
    fun quotaResetsAtExactlyThirtyMinutesNotOneHour() {
        val (a, _) = pair()
        val first = now
        exhaustBase(a)
        assertEquals(first + 30 * 60 * 1000L, a.moodQuota().resetAt)
        now = first + 30 * 60 * 1000L - 1
        assertEquals(0, a.moodQuota().remaining)
        now++
        assertEquals(2, a.moodQuota().remaining)
        a.mood("03", "periode baru")
        assertEquals(now + 30 * 60 * 1000L, a.moodQuota().resetAt)
    }

    @Test
    fun legacyHourQuotaMigratesFromOriginalFirstSendAndPreservesBonus() {
        val store = MemorySnapshot()
        val first = now
        store.write(
            obj(
                    "moodQuota" to
                        obj(
                            "base" to 0,
                            "bonus" to 1,
                            "resetAt" to first + 60 * 60 * 1000L,
                            "rewardClaimed" to true,
                        )
                )
                .toString()
        )
        now += 20 * 60 * 1000L
        val a = Engine(store, { now })
        assertEquals(first + 30 * 60 * 1000L, a.moodQuota().resetAt)
        assertEquals(1, a.moodQuota().remaining)
        assertTrue(a.moodQuota().rewardClaimed)
        a.clean()
        assertEquals(a.moodQuota(), Engine(store, { now }).moodQuota())
        now = first + 30 * 60 * 1000L
        assertEquals(MoodQuota(), a.moodQuota())
    }

    @Test
    fun legacyQuotaOlderThanThirtyMinutesIsImmediatelyAvailable() {
        val store = MemorySnapshot()
        store.write(
            obj(
                    "moodQuota" to
                        obj(
                            "base" to 0,
                            "bonus" to 0,
                            "resetAt" to now + 20 * 60 * 1000L,
                            "rewardClaimed" to true,
                        )
                )
                .toString()
        )
        assertEquals(MoodQuota(), Engine(store, { now }).moodQuota())
    }

    @Test
    fun thirtyMinuteDurationIsPersistedWithoutShorteningAgainAfterRestart() {
        val store = MemorySnapshot()
        val a = Engine(store, { now }).also { it.address("host-address") }
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        transfer(a, b)
        a.mood("01", "")
        val expected = now + 30 * 60 * 1000L
        now += 10 * 60 * 1000L
        val restored = Engine(store, { now })
        assertEquals(expected, restored.moodQuota().resetAt)
        restored.mood("02", "")
        assertEquals(expected, Engine(store, { now }).moodQuota().resetAt)
    }

    private fun exhaustBase(a: Engine) {
        a.mood("01", "")
        now += 1001
        a.mood("02", "")
        now += 1001
    }

    @Test
    fun moodQuotaStartsAtFirstSendEvenIfOneAllowanceIsUnused() {
        val (a, _) = pair()
        assertEquals(MoodQuota(), a.moodQuota())
        val first = now
        a.mood("01", "")
        assertEquals(1, a.moodQuota().remaining)
        assertEquals(first + MOOD_QUOTA_PERIOD_MILLIS, a.moodQuota().resetAt)
        now = first + MOOD_QUOTA_PERIOD_MILLIS - 1
        assertEquals(1, a.moodQuota().remaining)
        now++
        assertEquals(MoodQuota(), a.moodQuota())
        a.mood("02", "")
        assertEquals(1, a.moodQuota().remaining)
        assertEquals(now + MOOD_QUOTA_PERIOD_MILLIS, a.moodQuota().resetAt)
    }

    @Test
    fun secondSendDoesNotRestartQuotaTimerAndThirdNeedsReward() {
        val (a, _) = pair()
        val first = now
        a.mood("01", "")
        now += MOOD_QUOTA_PERIOD_MILLIS / 2
        a.mood("02", "")
        now += 1001
        assertEquals(first + MOOD_QUOTA_PERIOD_MILLIS, a.moodQuota().resetAt)
        assertThrows(IllegalArgumentException::class.java) { a.mood("03", "") }
        assertEquals(2, a.history().size)
        assertTrue(a.moodQuota().canWatchAd)
    }

    @Test
    fun rewardAddsExactlyTwoOncePerPeriodAndCannotStack() {
        val (a, _) = pair()
        assertFalse(a.grantMoodReward(0))
        a.mood("01", "")
        assertFalse(a.grantMoodReward(a.moodQuota().resetAt))
        now += 1001
        a.mood("02", "")
        val period = a.moodQuota().resetAt
        assertTrue(a.grantMoodReward(period))
        assertEquals(2, a.moodQuota().bonusRemaining)
        assertFalse(a.grantMoodReward(period))
        repeat(2) {
            now += 1001
            a.mood("03", "")
        }
        now += 1001
        assertThrows(IllegalArgumentException::class.java) { a.mood("04", "") }
        assertFalse(a.moodQuota().canWatchAd)
        assertFalse(a.grantMoodReward(period))
        assertEquals(4, a.history().size)
        assertEquals(period, a.moodQuota().resetAt)
    }

    @Test
    fun expiredBonusDoesNotCarryOverAndOldAdCallbackCannotRewardNewPeriod() {
        val (a, _) = pair()
        exhaustBase(a)
        val oldPeriod = a.moodQuota().resetAt
        assertTrue(a.grantMoodReward(oldPeriod))
        now = oldPeriod
        assertEquals(MoodQuota(), a.moodQuota())
        exhaustBase(a)
        assertFalse(a.grantMoodReward(oldPeriod))
        assertTrue(a.grantMoodReward(a.moodQuota().resetAt))
        assertEquals(2, a.moodQuota().remaining)
    }

    @Test
    fun quotaAndRewardPersistAfterRestartAndRePairing() {
        val store = MemorySnapshot()
        val a = Engine(store, { now }).also { it.address("host-address") }
        val b = engine("peer-address")
        b.join(a.invite())
        transfer(b, a)
        transfer(a, b)
        exhaustBase(a)
        val period = a.moodQuota().resetAt
        assertTrue(a.grantMoodReward(period))
        val restored = Engine(store, { now })
        assertEquals(a.moodQuota(), restored.moodQuota())
        restored.disconnect(false)
        val c = engine("another-peer")
        c.join(restored.invite())
        transfer(c, restored)
        transfer(restored, c)
        assertEquals(2, restored.moodQuota().bonusRemaining)
        assertFalse(restored.grantMoodReward(period))
    }

    @Test
    fun retriesAndReactionsDoNotConsumeMoodAllowance() {
        val (a, b) = pair()
        val id = a.mood("01", "")
        val quota = a.moodQuota()
        a.failed(id)
        a.retry(id)
        assertEquals(quota, a.moodQuota())
        transfer(a, b)
        b.react(id, "❤️")
        assertEquals(MoodQuota(), b.moodQuota())
        assertEquals(quota, a.moodQuota())
    }

    @Test
    fun invalidNotesAndCooldownDoNotSpendQuotaAndClockRollbackDoesNotRefillIt() {
        val (a, _) = pair()
        assertThrows(IllegalArgumentException::class.java) { a.mood("01", "x".repeat(101)) }
        assertEquals(2, a.moodQuota().remaining)
        a.mood("01", "")
        assertThrows(IllegalArgumentException::class.java) { a.mood("02", "") }
        assertEquals(1, a.moodQuota().remaining)
        now -= MOOD_QUOTA_PERIOD_MILLIS
        assertEquals(1, a.moodQuota().remaining)
    }
}
