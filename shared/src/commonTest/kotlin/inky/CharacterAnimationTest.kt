package inky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CharacterAnimationTest {
    @Test
    fun idleAndWalkAnimationsLoopThroughTheirFrames() {
        assertEquals(0, frame(GameModel.Phase.WHITE_VOID, phaseElapsed = 0.0, time = 0.0, runSpeed = 0.0))
        assertEquals(1, frame(GameModel.Phase.WHITE_VOID, phaseElapsed = 0.0, time = 0.14, runSpeed = 0.0))
        assertEquals(0, frame(GameModel.Phase.ICE_AGE, phaseElapsed = 5.0, time = 0.0, runSpeed = 0.0))
        assertEquals(10, frame(GameModel.Phase.WHITE_VOID, phaseElapsed = 0.0, time = 0.0, runSpeed = -1.0))
        assertEquals(10, frame(GameModel.Phase.MOLTEN_ERA, phaseElapsed = 0.0, time = 0.0))
        assertEquals(11, frame(GameModel.Phase.MOLTEN_ERA, phaseElapsed = 0.0, time = 0.12))
        assertEquals(10, frame(GameModel.Phase.MOLTEN_ERA, phaseElapsed = 0.0, time = 0.72))
    }

    @Test
    fun jumpFramesFollowSharedAirborneProgressAndReturnToWalking() {
        val game = GameModel()
        game.continueFromVoid()
        game.pressSpace()

        assertEquals(16, CharacterAnimation.frameIndex(
            game.getPhase(), game.isAirborne(), game.getJumpProgress(), game.getPhaseElapsed(), 0.0,
        ))

        game.advance(0.9)
        val airborneFrame = CharacterAnimation.frameIndex(
            game.getPhase(), game.isAirborne(), game.getJumpProgress(), game.getPhaseElapsed(), 0.0,
        )
        assertTrue(airborneFrame in 20..22)

        game.advance(0.5)
        assertFalse(game.isAirborne())
        assertEquals(10, CharacterAnimation.frameIndex(
            game.getPhase(), game.isAirborne(), game.getJumpProgress(), game.getPhaseElapsed(), 0.0,
        ))
    }

    @Test
    fun geyserFallUsesTheJumpFrames() {
        assertEquals(20, frame(GameModel.Phase.FALLING, phaseElapsed = 1.5, time = 0.0))
        assertEquals(24, frame(GameModel.Phase.FALLING, phaseElapsed = GameModel.FALLING_DURATION, time = 0.0))
    }

    private fun frame(
        phase: GameModel.Phase,
        phaseElapsed: Double,
        time: Double,
        runSpeed: Double = 1.0,
    ) = CharacterAnimation.frameIndex(
        phase = phase,
        airborne = false,
        jumpProgress = 0.0,
        phaseElapsed = phaseElapsed,
        presentationTimeSeconds = time,
        runSpeed = runSpeed,
    )
}