package inky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameModelTest {
    @Test
    fun voidIsSafeUntimedPracticeUntilExplicitlyContinued() {
        val game = GameModel()

        game.advance(GameModel.WHITE_VOID_DURATION * 5)

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())
        assertEquals(0.0, game.getRunTimeSeconds())
        assertEquals(3, game.getLives())
        assertEquals(0.0, game.getPhaseDuration())

        game.pressSpace()
        assertTrue(game.isAirborne())
        game.advance(1.4)
        assertFalse(game.isAirborne())
        game.pressSpace()
        assertTrue(game.isAirborne())

        game.continueFromVoid()

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
        assertFalse(game.isAirborne())
        assertEquals(0.0, game.getPhaseElapsed())
        assertEquals(0.0, game.getRunTimeSeconds())

        game.continueFromVoid()
        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
    }

    @Test
    fun ignoresInvalidTimeSteps() {
        val game = GameModel()
        game.advance(Double.NaN)
        game.advance(Double.POSITIVE_INFINITY)
        game.advance(-1.0)
        game.advance(0.0)

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())
        assertEquals(0.0, game.getPhaseElapsed())
    }

    @Test
    fun walkingIntoLavaGapRetriesFromLevelStart() {
        val game = GameModel()
        game.continueFromVoid()
        game.setMoveDirection(1)
        while (game.getLives() == 3) game.advance(0.02)

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
        assertEquals(2, game.getLives())
        assertEquals(0.0, game.getLevelX())
    }

    @Test
    fun standingStillIsSafeAndNothingHappensOnATimer() {
        val game = GameModel()
        game.continueFromVoid()
        game.advance(120.0)

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
        assertEquals(3, game.getLives())
    }

    @Test
    fun walkingForwardThroughTheVoidReachesTheExit() {
        val game = GameModel()
        game.setMoveDirection(1)
        game.advance(GameModel.VOID_EXIT_DISTANCE + 1.0)
        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
    }

    @Test
    fun voidGraduallyTurnsMoltenAsMemoryTriggersAreFound() {
        val game = GameModel()
        game.advance(30.0)
        assertEquals(0.0, game.getMoltenReveal())

        game.setMoveDirection(1)
        while (game.getFoundVoidTriggers() == 0) game.advance(0.02)
        game.setMoveDirection(0)
        game.advance(3.0)
        val partial = game.getMoltenReveal()
        assertTrue(partial > 0.3 && partial < 0.4)
        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())

        game.setMoveDirection(1)
        while (game.getPhase() == GameModel.Phase.WHITE_VOID) game.advance(0.02)
        assertEquals(3, game.getFoundVoidTriggers())
        assertEquals(1.0, game.getMoltenReveal())
    }

    @Test
    fun snowTapMakesTheLandingSafe() {
        val game = GameModel()
        game.continueFromVoid()
        walkLevelSafely(game)
        assertEquals(GameModel.Phase.FALLING, game.getPhase())
        assertTrue(game.hasWaterHat())
        assertEquals(3, game.getLives())

        game.pressSpace()
        game.advance(8.0)

        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase())
        assertTrue(game.didLandOnSnow())
        assertTrue(game.isSnowPileBuilt())
    }

    @Test
    fun replayResetsRunStateButPreservesInitials() {
        val game = GameModel()
        reachIceAge(game)
        walkLevelSafely(game)
        assertEquals(GameModel.Phase.REVEAL, game.getPhase())
        assertEquals(100, game.getMemoryPercent())
        game.advance(GameModel.REVEAL_DURATION)

        assertEquals(GameModel.Phase.RESULTS, game.getPhase())
        game.enterInitial('I')
        game.enterInitial('N')
        game.enterInitial('K')
        game.pressSpace()

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())
        assertEquals(3, game.getLives())
        assertEquals(0, game.getCollectedMemories())
        assertEquals("INK", game.getInitials())
    }

    private fun reachIceAge(game: GameModel) {
        game.continueFromVoid()
        walkLevelSafely(game)
        assertEquals(GameModel.Phase.FALLING, game.getPhase())
        game.pressSpace()
        game.advance(8.0)
        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase())
    }

    /** Holds right and jumps just before each hazard until the level's exit is reached. */
    private fun walkLevelSafely(game: GameModel) {
        val phase = game.getPhase()
        game.setMoveDirection(1)
        while (game.getPhase() == phase) {
            val x = game.getLevelX()
            if (!game.isAirborne() && game.getHazardStarts().any { it - x in 0.0..0.3 }) {
                game.pressSpace()
            }
            game.advance(0.02)
        }
        game.setMoveDirection(0)
    }
}