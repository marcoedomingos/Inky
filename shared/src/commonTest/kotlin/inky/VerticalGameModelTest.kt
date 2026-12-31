package inky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class VerticalGameModelTest {

    @Test
    fun readyToPlayingToGameOverAndInitialsWork() {
        val model = VerticalGameModel()
        assertEquals(VerticalGameModel.State.READY, model.getState())
        assertEquals(VerticalGameModel.Era.MOLTEN, model.getEra())

        model.pressSpace()
        assertEquals(VerticalGameModel.State.PLAYING, model.getState())

        // Advance long enough for the rising Void to catch an idle player
        var steps = 0
        while (model.getState() == VerticalGameModel.State.PLAYING && steps < 400) {
            model.advance(0.05)
            steps++
        }
        assertEquals(VerticalGameModel.State.GAME_OVER, model.getState())

        model.enterInitial('C')
        model.enterInitial('9')
        model.enterInitial('X')
        assertEquals("C9X", model.getInitials())

        // Press space to restart immediately
        model.pressSpace()
        assertEquals(VerticalGameModel.State.PLAYING, model.getState())
        assertEquals(0, model.getScore())
    }

    @Test
    fun eraThresholdsMatchIceOrbitAndAsteroidMilestones() {
        assertEquals(180, VerticalGameModel.ICE_ERA_METERS)
        assertEquals(380, VerticalGameModel.ORBIT_ERA_METERS)
        assertEquals(520, VerticalGameModel.ASTEROID_ERA_METERS)
        assertTrue(VerticalGameModel.ICE_ERA_METERS < VerticalGameModel.ORBIT_ERA_METERS)
    }
}
