package inky

object CharacterAnimation {
    const val COLUMNS = 5
    const val FRAME_SIZE = 160

    private const val IDLE_FRAME_SECONDS = 0.14
    private const val WALK_FRAME_SECONDS = 0.12
    private val IDLE_FRAMES = intArrayOf(0, 1, 2, 3, 4, 5, 6, 6, 7, 8, 9, 8, 7, 6, 5)
    private val WALK_FRAMES = intArrayOf(10, 11, 12, 13, 14, 15)
    private const val JUMP_FIRST_FRAME = 16
    private const val JUMP_FRAME_COUNT = 9

    @kotlin.jvm.JvmOverloads
    fun frameIndex(
        phase: GameModel.Phase,
        airborne: Boolean,
        jumpProgress: Double,
        phaseElapsed: Double,
        presentationTimeSeconds: Double,
        runSpeed: Double = 1.0,
    ): Int {
        if (phase == GameModel.Phase.FALLING) {
            return jumpFrame(phaseElapsed / GameModel.FALLING_DURATION)
        }
        if (airborne) return jumpFrame(jumpProgress)

        return when (phase) {
            GameModel.Phase.RESULTS, GameModel.Phase.GAME_OVER, GameModel.Phase.REVEAL ->
                loopingFrame(IDLE_FRAMES, presentationTimeSeconds, IDLE_FRAME_SECONDS)

            GameModel.Phase.WHITE_VOID, GameModel.Phase.MOLTEN_ERA, GameModel.Phase.ICE_AGE -> if (kotlin.math.abs(runSpeed) < 0.05) {
                loopingFrame(IDLE_FRAMES, presentationTimeSeconds, IDLE_FRAME_SECONDS)
            } else {
                loopingFrame(WALK_FRAMES, presentationTimeSeconds, WALK_FRAME_SECONDS)
            }

            GameModel.Phase.FALLING -> error("Falling animation is selected above")
        }
    }

    private fun jumpFrame(progress: Double): Int {
        val normalized = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
        return JUMP_FIRST_FRAME + (normalized * (JUMP_FRAME_COUNT - 1)).toInt()
    }

    private fun loopingFrame(frames: IntArray, timeSeconds: Double, frameDuration: Double): Int {
        val normalizedTime = if (timeSeconds.isFinite()) timeSeconds.coerceAtLeast(0.0) else 0.0
        val index = (normalizedTime / frameDuration).toInt() % frames.size
        return frames[index]
    }
}