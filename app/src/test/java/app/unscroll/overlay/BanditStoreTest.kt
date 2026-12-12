package app.unscroll.overlay

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.unscroll.data.local.LocalRepository
import app.unscroll.data.local.db.UnscrollDatabase
import app.unscroll.data.local.model.BanditArm as StoredArm
import app.unscroll.data.local.model.InterventionShow
import app.unscroll.engine.bandit.BanditArm as EngineArm
import app.unscroll.engine.bandit.VariantSelector
import app.unscroll.engine.config.BanditConfig
import app.unscroll.engine.interventions.InterventionId
import app.unscroll.engine.time.FakeClock
import app.unscroll.overlay.cards.CardOutcome
import java.time.Instant
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BanditStoreTest {
    private val now = Instant.parse("2026-12-12T20:00:00Z")
    private val clock = FakeClock(now)
    private lateinit var db: UnscrollDatabase
    private lateinit var repo: LocalRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), UnscrollDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = LocalRepository(db, clock)
    }

    @After
    fun tearDown() = db.close()

    private fun store() = BanditStore(repo, VariantSelector(BanditConfig(noveltyWindow = 1), Random(3)), clock)

    @Test
    fun rewardIsSavedAndRestoredAfterARestart() = runTest {
        val first = store()
        first.reward(CardOutcome(InterventionId.STOPPING_POINT, "stop_a", helped = true))
        first.reward(CardOutcome(InterventionId.STOPPING_POINT, "stop_a", helped = false))
        first.reward(CardOutcome(InterventionId.STOPPING_POINT, "stop_a", helped = true))

        assertEquals(listOf(StoredArm(InterventionId.STOPPING_POINT, "stop_a", 3.0, 2.0)), repo.allBanditArms())

        val second = store()
        second.restore()
        assertEquals(
            listOf(EngineArm(InterventionId.STOPPING_POINT, "stop_a", alpha = 3, beta = 2)),
            second.selector.export().arms
        )
    }

    @Test
    fun recentVariantsAreRebuiltFromShowsOldestFirst() = runTest {
        repo.recordInterventionShow(InterventionShow(InterventionId.OPEN_PAUSE, "b", now.minusSeconds(10), false))
        repo.recordInterventionShow(InterventionShow(InterventionId.OPEN_PAUSE, "a", now.minusSeconds(60), false))

        val store = store()
        store.restore()

        assertEquals(mapOf(InterventionId.OPEN_PAUSE to listOf("a", "b")), store.selector.export().recent)
        // With a window of 1, the latest shown variant sits out.
        assertNotEquals("b", store.selector.pick(InterventionId.OPEN_PAUSE, listOf("a", "b", "c")))
    }
}
