package app.unscroll.ui.components

import androidx.compose.ui.graphics.Color
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class ClemiLookTest {
    @Test
    fun theRipeStageIsTheUsualClemi() {
        assertEquals(
            ClemiLook(
                scale = 1f,
                body = Color(0xFFF5A524),
                mouth = ClemiMouth.MOOD,
                secondLeaf = true,
                shine = true,
                cheeks = true
            ),
            clemiLook(CLEMI_RIPE_STAGE)
        )
    }

    @Test
    fun itGrowsAndCheersUpStageByStage() {
        val looks = (0..CLEMI_RIPE_STAGE).map(::clemiLook)

        assertTrue(looks.zipWithNext().all { (a, b) -> a.scale < b.scale && a.body != b.body })
        assertEquals(ClemiMouth.SAD, looks.first().mouth)
    }
}
