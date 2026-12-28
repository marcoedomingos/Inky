package inky

object CharacterAnimation {
    const val COLUMNS = 5
    const val FRAME_SIZE = 160
    const val FOOT_BASELINE_PX = 145

    private const val IDLE_FRAME_SECONDS = 0.14
    private const val WALK_FRAME_SECONDS = 0.12
    private val IDLE_FRAMES = intArrayOf(0, 1, 2, 3, 4, 5, 6, 6, 7, 8, 9, 8, 7, 6, 5)
    private val WALK_FRAMES = intArrayOf(10, 11, 22, 23, 24, 15)
    private const val JUMP_FIRST_FRAME = 16
    private const val JUMP_FRAME_COUNT = 9

    /** Exact Y pixel of the top of Inky's crown in each of the 25 160×160 atlas frames. */
    private val HEAD_TOP_Y = intArrayOf(
        38, 38, 38, 40, 45,
        48, 47, 45, 44, 44,
        43, 46, 51, 59, 59,
        43, 29, 29, 33, 47,
        34, 45, 44, 40, 38,
    )

    /** Exact X pixel of Inky's crown center in each of the 25 160×160 atlas frames. */
    private val HEAD_CENTER_X = intArrayOf(
        76, 75, 76, 76, 75,
        75, 76, 77, 75, 75,
        77, 76, 75, 79, 78,
        76, 75, 74, 74, 76,
        80, 78, 75, 77, 75,
    )

    private val JUMP_HEAD_TOP_Y = intArrayOf(
        17, 37, 44, 50, 54,
        55, 69, 48, 29, 21,
        21, 19, 14, 10, 14,
        15, 17, 15, 19, 22,
        20, 22, 17, 17, 17,
    )

    private val JUMP_HEAD_CENTER_X = intArrayOf(
        72, 75, 75, 75, 75,
        75, 76, 69, 68, 67,
        68, 68, 72, 72, 68,
        69, 68, 71, 72, 72,
        72, 72, 72, 72, 72,
    )

    private val FALL_HEAD_TOP_Y = intArrayOf(
        17, 24, 29, 26, 31,
        34, 37, 28, 21, 22,
        22, 21, 21, 15, 12,
        15, 11, 9, 9, 9,
        10, 11, 11, 11, 8,
    )

    private val FALL_HEAD_CENTER_X = intArrayOf(
        72, 76, 77, 75, 76,
        73, 75, 72, 70, 70,
        71, 70, 69, 73, 74,
        75, 76, 78, 79, 78,
        78, 79, 80, 80, 80,
    )

    const val SNOW_LAND_DURATION = 1.15

    enum class SpriteSheet {
        BASE,
        JUMP,
        FALL,
        SNOW_LAND,
    }

    /** Which 5×5 sprite atlas to draw for the current gameplay state. Normal jumps use [SpriteSheet.BASE]. */
    @kotlin.jvm.JvmOverloads
    fun sheetFor(
        phase: GameModel.Phase,
        airborne: Boolean,
        fallingProgress: Double = 0.0,
        phaseElapsed: Double = 0.0,
        didLandOnSnow: Boolean = false,
        runSpeed: Double = 0.0,
    ): SpriteSheet = when {
        phase == GameModel.Phase.FALLING -> if (fallingProgress < 0.48) SpriteSheet.JUMP else SpriteSheet.FALL
        phase == GameModel.Phase.ICE_AGE && didLandOnSnow && !airborne &&
            phaseElapsed in 0.0..SNOW_LAND_DURATION && kotlin.math.abs(runSpeed) < 0.05 -> SpriteSheet.SNOW_LAND
        else -> SpriteSheet.BASE
    }

    /** Frame index (0..24) inside the atlas returned by [sheetFor]. */
    @kotlin.jvm.JvmOverloads
    fun sheetFrameIndex(
        phase: GameModel.Phase,
        airborne: Boolean,
        jumpProgress: Double,
        phaseElapsed: Double,
        presentationTimeSeconds: Double,
        runSpeed: Double = 1.0,
        walkCycleSeconds: Double = presentationTimeSeconds,
        fallingProgress: Double = (phaseElapsed / GameModel.FALLING_DURATION),
        didLandOnSnow: Boolean = false,
    ): Int {
        if (phase == GameModel.Phase.FALLING) {
            val u = if (fallingProgress.isFinite()) fallingProgress.coerceIn(0.0, 1.0) else 0.0
            return if (u < 0.48) {
                ((u / 0.48) * 24.0).toInt().coerceIn(0, 24)
            } else {
                // Skip round anticipation frames so the plunge immediately reads as a high-speed stretched fall.
                (14 + (((u - 0.48) / 0.52) * 10.0).toInt()).coerceIn(14, 24)
            }
        }
        if (phase == GameModel.Phase.ICE_AGE && didLandOnSnow && !airborne &&
            phaseElapsed in 0.0..SNOW_LAND_DURATION && kotlin.math.abs(runSpeed) < 0.05
        ) {
            return ((phaseElapsed / SNOW_LAND_DURATION) * 24.0).toInt().coerceIn(0, 24)
        }
        return frameIndex(phase, airborne, jumpProgress, phaseElapsed, presentationTimeSeconds, runSpeed, walkCycleSeconds)
    }

    @kotlin.jvm.JvmOverloads
    fun headCrownUpFraction(frame: Int, sheet: SpriteSheet = SpriteSheet.BASE): Double {
        val tops = when (sheet) {
            SpriteSheet.BASE, SpriteSheet.SNOW_LAND -> HEAD_TOP_Y
            SpriteSheet.JUMP -> JUMP_HEAD_TOP_Y
            SpriteSheet.FALL -> FALL_HEAD_TOP_Y
        }
        val f = frame.coerceIn(0, tops.lastIndex)
        return (FOOT_BASELINE_PX - tops[f]) / FRAME_SIZE.toDouble()
    }

    @kotlin.jvm.JvmOverloads
    fun headCrownRightFraction(frame: Int, sheet: SpriteSheet = SpriteSheet.BASE): Double {
        val xs = when (sheet) {
            SpriteSheet.BASE, SpriteSheet.SNOW_LAND -> HEAD_CENTER_X
            SpriteSheet.JUMP -> JUMP_HEAD_CENTER_X
            SpriteSheet.FALL -> FALL_HEAD_CENTER_X
        }
        val f = frame.coerceIn(0, xs.lastIndex)
        return (xs[f] - FRAME_SIZE / 2.0) / FRAME_SIZE.toDouble()
    }

    @kotlin.jvm.JvmOverloads
    fun frameIndex(
        phase: GameModel.Phase,
        airborne: Boolean,
        jumpProgress: Double,
        phaseElapsed: Double,
        presentationTimeSeconds: Double,
        runSpeed: Double = 1.0,
        walkCycleSeconds: Double = presentationTimeSeconds,
    ): Int {
        if (phase == GameModel.Phase.FALLING) {
            return jumpFrame(phaseElapsed / GameModel.FALLING_DURATION)
        }
        if (airborne) return jumpFrame(jumpProgress)

        return when (phase) {
            GameModel.Phase.RESULTS, GameModel.Phase.GAME_OVER, GameModel.Phase.REVEAL ->
                loopingFrame(IDLE_FRAMES, presentationTimeSeconds, IDLE_FRAME_SECONDS)

            GameModel.Phase.WHITE_VOID, GameModel.Phase.MOLTEN_ERA, GameModel.Phase.ICE_AGE ->
                if (kotlin.math.abs(runSpeed) < 0.05) {
                    loopingFrame(IDLE_FRAMES, presentationTimeSeconds, IDLE_FRAME_SECONDS)
                } else {
                    loopingFrame(WALK_FRAMES, walkCycleSeconds, WALK_FRAME_SECONDS)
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
