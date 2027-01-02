package id.couplemood

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun demoSharesMoodAndPersistsHistory() {
        compose.waitUntil(15000) {
            compose
                .onAllNodesWithText("Coba mode demo di satu HP →")
                .fetchSemanticsNodes()
                .isNotEmpty() ||
                compose.onAllNodesWithText("DARI PASANGANMU").fetchSemanticsNodes().isNotEmpty()
        }
        if (
            compose
                .onAllNodesWithText("Coba mode demo di satu HP →")
                .fetchSemanticsNodes()
                .isNotEmpty()
        ) {
            compose
                .onNodeWithTag("main-list")
                .performScrollToNode(hasText("Coba mode demo di satu HP →"))
            compose.onNodeWithText("Coba mode demo di satu HP →").performClick()
        }
        compose.waitUntil(15000) {
            compose.onAllNodesWithText("DARI PASANGANMU").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("main-list").performScrollToNode(hasTestTag("send-01"))
        compose.onNodeWithTag("send-01").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasText("Simulasikan mood pasangan"))
        compose.onNodeWithText("Simulasikan mood pasangan").performClick()
        val repo = Repository.get(compose.activity)
        compose.waitUntil(15000) { repo.ui.value.latest != null }
        compose
            .onNodeWithTag("main-list")
            .performScrollToNode(hasText("Simulasikan reaction pasangan"))
        compose.onNodeWithText("Simulasikan reaction pasangan").performClick()
        compose.waitUntil(15000) { repo.ui.value.reactions.values.contains("❤️") }
        compose.onNodeWithText("Riwayat").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasText("✓ Simulasi terkirim"))
        compose.onAllNodesWithText("✓ Simulasi terkirim").onFirst().assertIsDisplayed()
        val ids = repo.ui.value.history.map { it.id }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(15000) { repo.ui.value.loaded }
        assertTrue(repo.ui.value.demo)
        assertEquals(ids, repo.ui.value.history.map { it.id })
    }

    @Test
    fun preferencesAreIndependentAndUpdateBeforeNextAction() {
        val repo = Repository.get(compose.activity)
        compose.waitUntil(15000) { repo.ui.value.loaded }
        repo.notification("Mood", false)
        repo.notification("Reaction", true)
        repo.changeSlot(0, "05")
        compose.waitUntil(15000) {
            !repo.ui.value.notifyMood &&
                repo.ui.value.notifyReaction &&
                repo.ui.value.slots[0] == "05"
        }
        compose.activityRule.scenario.recreate()
        assertFalse(repo.ui.value.notifyMood)
        assertTrue(repo.ui.value.notifyReaction)
        assertEquals("05", repo.ui.value.slots[0])
        repo.notification("Mood", true)
        repo.changeSlot(0, "01")
        compose.waitUntil(15000) { repo.ui.value.notifyMood && repo.ui.value.slots[0] == "01" }
    }

    @Test
    fun roomSnapshotEncryptsAndReloads() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, MoodDatabase::class.java).build()
        try {
            val store = RoomSnapshot(db.snapshots(), 99)
            store.write("{\"secret\":\"private-test-value\"}")
            assertFalse(db.snapshots().read(99)!!.encrypted.contains("private-test-value"))
            assertEquals(
                "{\"secret\":\"private-test-value\"}",
                RoomSnapshot(db.snapshots(), 99).read(),
            )
        } finally {
            db.close()
        }
    }

    @Test
    fun settingsOffersBothWidgetSizesAndCanCancelBeforeRequestingLauncher() {
        compose.waitUntil(15000) { Repository.get(compose.activity).ui.value.loaded }
        compose.onNodeWithText("Pengaturan").performClick()
        compose.onNodeWithTag("main-list").performScrollToNode(hasText("Tambahkan Widget"))
        compose.onNodeWithText("Tambahkan Widget").performClick()
        compose.onNodeWithText("Pilih ukuran widget").assertIsDisplayed()
        compose.onNodeWithText("Persegi · 2×2").assertIsDisplayed()
        compose.onNodeWithText("Memanjang · 4×1").assertIsDisplayed()
        compose.onNodeWithText("Batal").performClick()
        compose.onNodeWithText("Pilih ukuran widget").assertDoesNotExist()
        compose.onNodeWithText("Tambahkan Widget").assertIsDisplayed()
    }
}
