package inky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhysicsTest {
    @Test
    fun fullJumpRisesToApexThenFallsUnderGravity() {
        val game = GameModel()
        game.pressSpace()
        assertTrue(game.getVerticalVelocity() > 0.0)
        game.advance(0.675)
        assertEquals(1.0, game.getJumpHeight(), 0.02)
        game.advance(0.3)
        assertTrue(game.getVerticalVelocity() < 0.0)
        game.advance(0.4)
        assertFalse(game.isAirborne())
        assertEquals(0.0, game.getJumpHeight())
        assertTrue(game.getLandingSquash() > 0.0)
    }

    @Test
    fun releasingEarlyGivesShorterHop() {
        val game = GameModel()
        game.pressSpace()
        game.advance(0.1)
        game.releaseSpace()
        var peak = 0.0
        repeat(40) {
            game.advance(0.025)
            peak = maxOf(peak, game.getJumpHeight())
        }
        assertTrue(peak < 0.6, "peak was $peak")
    }

    @Test
    fun pressJustBeforeLandingIsBuffered() {
        val game = GameModel()
        game.pressSpace()
        game.advance(1.28)
        game.pressSpace()
        game.advance(0.1)
        assertTrue(game.isAirborne())
        assertTrue(game.getVerticalVelocity() > 0.0)
    }

    @Test
    fun runnerAcceleratesWithInertia() {
        val game = GameModel()
        assertEquals(0.0, game.getRunSpeed())
        game.setMoveDirection(1)
        game.advance(0.05)
        assertTrue(game.getRunSpeed() in 0.1..0.9)
        game.advance(1.0)
        assertEquals(1.0, game.getRunSpeed())
        assertTrue(game.getDistance() > 0.0)
    }
}
