package inky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MovementControlTest {
    @Test
    fun standsStillWithoutInput() {
        val game = GameModel()
        game.advance(2.0)
        assertEquals(0.0, game.getDistance())
    }

    @Test
    fun rightMovesForwardAndLeftMovesBack() {
        val game = GameModel()
        game.setMoveDirection(1)
        game.advance(2.0)
        val afterRight = game.getDistance()
        assertTrue(game.getScreenX() > 0.1)
        assertTrue(game.getCameraDistance() > 0.0)
        assertEquals(1, game.getFacing())

        game.setMoveDirection(-1)
        game.advance(1.0)
        assertTrue(game.getDistance() < afterRight)
        assertEquals(-1, game.getFacing())
    }

    @Test
    fun cannotWalkPastLeftEdge() {
        val game = GameModel()
        game.setMoveDirection(-1)
        game.advance(2.0)
        assertEquals(0.0, game.getDistance())
        assertEquals(0.1, game.getScreenX(), 1e-9)
    }

    @Test
    fun releasingStopsWithInertia() {
        val game = GameModel()
        game.setMoveDirection(1)
        game.advance(1.0)
        game.setMoveDirection(0)
        game.advance(1.0)
        assertEquals(0.0, game.getRunSpeed())
    }
}
