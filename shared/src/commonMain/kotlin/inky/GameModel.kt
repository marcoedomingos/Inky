package inky

import kotlin.math.floor
import kotlin.math.roundToInt

class GameModel {
    companion object {
        const val WHITE_VOID_DURATION = 18.0
        const val MOLTEN_ERA_DURATION = 20.0
        const val FALLING_DURATION = 3.0
        const val ICE_AGE_DURATION = 30.0
        const val REVEAL_DURATION = 24.0
        const val MEMORY_TOTAL = 8

        private const val MAX_STEP = 0.05
        private const val JUMP_DURATION = 1.35
        /** Gravity in jump-heights per second², tuned so a full jump peaks at 1.0 and lasts [JUMP_DURATION]. */
        private const val GRAVITY = 8.0 / (JUMP_DURATION * JUMP_DURATION)
        private const val JUMP_VELOCITY = GRAVITY * JUMP_DURATION / 2.0
        private const val SHORT_HOP_CUT = 0.45
        private const val ENTRY_SCREEN_X = 0.1
        private const val RUN_SCREEN_X = 0.32
        private const val RUN_SCREEN_PER_UNIT = 0.4
        private const val FOLLOW_SCREEN_X = 0.45
        /** Distance Inky must walk forward through the White Void to reach the Molten Era on his own. */
        const val VOID_EXIT_DISTANCE = 6.0
        /** Memory triggers in the White Void; each one found paints more of the Molten Era into the void. */
        private val VOID_TRIGGER_POSITIONS = doubleArrayOf(1.2, 2.8, 4.4)
        private const val VOID_REVEAL_SPEED = 0.6
        private const val VOID_SCREEN_PER_UNIT = 0.4
        private const val FALL_GRAVITY_MULTIPLIER = 1.0
        private const val JUMP_BUFFER = 0.15
        private const val RUN_ACCELERATION = 8.0
        private const val RUN_DECELERATION = 12.0
        private const val SQUASH_DECAY = 6.0
        private const val FALLING_TIME_SCALE = 0.4
        private const val GEYSER_TIME = 18.5
        /** Level layout, in level units measured from where Inky enters each era (1 unit = 1 s at full speed). */
        const val MOLTEN_LENGTH = 14.0
        const val ICE_LENGTH = 22.0
        const val HAZARD_WIDTH = 0.8
        const val MEMORY_PICKUP_RADIUS = 0.35
        private val MOLTEN_GAPS = doubleArrayOf(3.5, 7.0, 10.5)
        private val ICE_GAPS = doubleArrayOf(3.0, 7.0, 11.0, 15.0, 19.0)
        private val MEMORY_POSITIONS = doubleArrayOf(1.5, 4.5, 6.0, 8.5, 10.0, 13.0, 17.0, 20.5)
        private val REVEAL_LINES = arrayOf(
            "YOU ARE EARTH. MEMBER #3 OF CLOUD9.",
            "Mars: Finally! You're back! We were starting to think you'd stay stuck down there forever.",
            "Earth: I remember the lava, the water, the ice… who put 'Inky' in my head?",
            "Uranus: That wasn't 'Inky.' My signal got cut off. I wrote: 'Keep going forward, STINKY.'",
            "Earth: …Why do you keep calling me that?",
            "Uranus: After four billion years of your 'Uranus' jokes, you earned it.",
            "All planets: Cloud9 — Celestial, Living Orbs United as Deities. A celebratory chime and burst of starlight!",
        )
    }

    enum class Phase {
        WHITE_VOID,
        MOLTEN_ERA,
        FALLING,
        ICE_AGE,
        REVEAL,
        RESULTS,
        GAME_OVER,
    }

    private val collectedMemories = BooleanArray(MEMORY_TOTAL)
    private val initials = CharArray(3) { 'A' }

    private var phase = Phase.WHITE_VOID
    private var phaseElapsed = 0.0
    private var runTimeSeconds = 0.0
    private var height = 0.0
    private var verticalVelocity = 0.0
    private var airborne = false
    private var jumpHeld = false
    private var jumpBufferRemaining = 0.0
    private var runSpeed = 0.0
    private var distance = 0.0
    private var phaseStartDistance = 0.0
    private var landingSquash = 0.0
    private var moveDirection = 0
    private var facing = 1
    private var lives = 3
    private var score = 0
    private var collectedMemoryCount = 0
    private val foundVoidTriggers = BooleanArray(VOID_TRIGGER_POSITIONS.size)
    private var foundVoidTriggerCount = 0
    private var moltenReveal = 0.0
    private var revealIndex = 0
    private var initialsCursor = 0
    private var waterHat = false
    private var snowPileBuilt = false
    private var snowLandingAchieved = false

    fun advance(seconds: Double) {
        if (!seconds.isFinite() || seconds <= 0.0) return

        var remaining = seconds
        while (remaining > 0.0 && phase != Phase.RESULTS && phase != Phase.GAME_OVER) {
            val step = minOf(MAX_STEP, remaining)
            remaining -= step
            advanceStep(step)
        }
    }

    fun pressSpace() {
        when (phase) {
            Phase.FALLING -> snowPileBuilt = true
            Phase.REVEAL -> {
                revealIndex++
                if (revealIndex >= REVEAL_LINES.size) {
                    phase = Phase.RESULTS
                    phaseElapsed = 0.0
                }
            }
            Phase.RESULTS, Phase.GAME_OVER -> resetRun()
            Phase.WHITE_VOID, Phase.MOLTEN_ERA, Phase.ICE_AGE -> {
                jumpHeld = true
                if (!tryJump()) jumpBufferRemaining = JUMP_BUFFER
            }
        }
    }

    /** Releasing the jump input early while rising cuts the jump short (variable jump height). */
    fun releaseSpace() {
        jumpHeld = false
        if (airborne && verticalVelocity > 0.0) verticalVelocity *= SHORT_HOP_CUT
    }

    /** Directional input from the player: -1 = left held, 1 = right held, 0 = none (or both). */
    fun setMoveDirection(direction: Int) {
        moveDirection = direction.coerceIn(-1, 1)
        if (moveDirection != 0) facing = moveDirection
    }

    fun getMoveDirection(): Int = moveDirection

    /** 1 when Inky faces right, -1 when he faces left. */
    fun getFacing(): Int = facing

    fun continueFromVoid() {
        if (phase != Phase.WHITE_VOID) return
        resetBody()
        moltenReveal = 1.0
        changePhase(Phase.MOLTEN_ERA)
    }

    private fun tryJump(): Boolean {
        if (airborne) return false
        airborne = true
        jumpBufferRemaining = 0.0
        verticalVelocity = JUMP_VELOCITY
        landingSquash = maxOf(landingSquash, 0.35)
        return true
    }

    private fun stepBody(seconds: Double, running: Boolean) {
        val target = if (running) moveDirection.toDouble() else 0.0
        runSpeed = if (runSpeed < target) {
            minOf(target, runSpeed + RUN_ACCELERATION * seconds)
        } else {
            maxOf(target, runSpeed - RUN_DECELERATION * seconds)
        }
        distance += runSpeed * seconds
        if (distance < phaseStartDistance) {
            distance = phaseStartDistance
            if (runSpeed < 0.0) runSpeed = 0.0
        }
        landingSquash = maxOf(0.0, landingSquash - SQUASH_DECAY * seconds * landingSquash - seconds * 0.2)
        jumpBufferRemaining = maxOf(0.0, jumpBufferRemaining - seconds)

        if (!airborne) {
            if (jumpBufferRemaining > 0.0) tryJump()
            return
        }
        val gravity = if (verticalVelocity < 0.0) GRAVITY * FALL_GRAVITY_MULTIPLIER else GRAVITY
        val previousVelocity = verticalVelocity
        verticalVelocity -= gravity * seconds
        height += (previousVelocity + verticalVelocity) * 0.5 * seconds
        if (height <= 0.0) {
            landingSquash = (-verticalVelocity / JUMP_VELOCITY).coerceIn(0.2, 1.0)
            height = 0.0
            verticalVelocity = 0.0
            airborne = false
            if (jumpBufferRemaining > 0.0) tryJump()
        }
    }

    private fun resetBody() {
        height = 0.0
        verticalVelocity = 0.0
        airborne = false
        jumpHeld = false
        jumpBufferRemaining = 0.0
        landingSquash = 0.0
    }

    fun enterInitial(character: Char) {
        if (phase != Phase.RESULTS || !character.isLetterOrDigit()) return
        initials[initialsCursor] = character.uppercaseChar()
        initialsCursor = (initialsCursor + 1) % initials.size
    }

    fun deleteInitial() {
        if (phase != Phase.RESULTS) return
        initialsCursor = (initialsCursor + initials.size - 1) % initials.size
        initials[initialsCursor] = 'A'
    }

    private fun advanceStep(realStep: Double) {
        when (phase) {
            Phase.WHITE_VOID -> {
                stepBody(realStep, running = true)
                phaseElapsed += realStep
                findVoidTriggers()
                val target = foundVoidTriggerCount.toDouble() / VOID_TRIGGER_POSITIONS.size
                moltenReveal = minOf(target, moltenReveal + VOID_REVEAL_SPEED * realStep)
                if (phaseWalked() >= VOID_EXIT_DISTANCE && foundVoidTriggerCount == VOID_TRIGGER_POSITIONS.size) {
                    continueFromVoid()
                }
            }
            Phase.MOLTEN_ERA -> {
                advanceRunner(realStep)
                phaseElapsed += realStep
                if (isInHazard(MOLTEN_GAPS) && !isAirborne()) {
                    retryCurrentPhase()
                } else if (phaseWalked() >= MOLTEN_LENGTH) {
                    waterHat = true
                    resetBody()
                    changePhase(Phase.FALLING)
                }
            }
            Phase.FALLING -> {
                runTimeSeconds += realStep
                stepBody(realStep, running = false)
                phaseElapsed += realStep * FALLING_TIME_SCALE
                if (phaseElapsed >= FALLING_DURATION) {
                    if (snowPileBuilt) {
                        snowLandingAchieved = true
                        landingSquash = 1.0
                        changePhase(Phase.ICE_AGE)
                    } else {
                        retryCurrentPhase()
                    }
                }
            }
            Phase.ICE_AGE -> {
                advanceRunner(realStep)
                phaseElapsed += realStep
                collectAvailableMemories()
                if (isInHazard(ICE_GAPS) && !isAirborne()) {
                    retryCurrentPhase()
                } else if (phaseWalked() >= ICE_LENGTH) {
                    changePhase(Phase.REVEAL)
                }
            }
            Phase.REVEAL -> {
                phaseElapsed += realStep
                if (phaseElapsed >= REVEAL_DURATION) {
                    phase = Phase.RESULTS
                    phaseElapsed = 0.0
                }
            }
            Phase.RESULTS, Phase.GAME_OVER -> Unit
        }
    }

    private fun advanceRunner(seconds: Double) {
        runTimeSeconds += seconds
        stepBody(seconds, running = true)
    }

    private fun findVoidTriggers() {
        val x = phaseWalked()
        for (i in VOID_TRIGGER_POSITIONS.indices) {
            if (!foundVoidTriggers[i] && kotlin.math.abs(x - VOID_TRIGGER_POSITIONS[i]) <= MEMORY_PICKUP_RADIUS) {
                foundVoidTriggers[i] = true
                foundVoidTriggerCount++
            }
        }
    }

    private fun collectAvailableMemories() {
        val x = phaseWalked()
        for (i in MEMORY_POSITIONS.indices) {
            if (!collectedMemories[i] && kotlin.math.abs(x - MEMORY_POSITIONS[i]) <= MEMORY_PICKUP_RADIUS) {
                collectedMemories[i] = true
                collectedMemoryCount++
                score += 100
            }
        }
    }

    private fun isInHazard(hazardStarts: DoubleArray): Boolean {
        val x = phaseWalked()
        return hazardStarts.any { x >= it && x < it + HAZARD_WIDTH }
    }

    private fun retryCurrentPhase() {
        lives--
        resetBody()
        runSpeed = 0.0
        snowPileBuilt = false
        // Back to the start of the current level; collected memories are kept.
        distance = phaseStartDistance
        if (lives <= 0) {
            phase = Phase.GAME_OVER
            phaseElapsed = 0.0
        } else {
            phaseElapsed = 0.0
        }
    }

    private fun changePhase(nextPhase: Phase) {
        phase = nextPhase
        phaseElapsed = 0.0
        phaseStartDistance = distance
        if (nextPhase == Phase.REVEAL) revealIndex = 0
    }

    private fun resetRun() {
        phase = Phase.WHITE_VOID
        phaseElapsed = 0.0
        runTimeSeconds = 0.0
        resetBody()
        runSpeed = 0.0
        distance = 0.0
        phaseStartDistance = 0.0
        lives = 3
        score = 0
        collectedMemoryCount = 0
        revealIndex = 0
        initialsCursor = 0
        waterHat = false
        snowPileBuilt = false
        snowLandingAchieved = false
        facing = 1
        collectedMemories.fill(false)
        foundVoidTriggers.fill(false)
        foundVoidTriggerCount = 0
        moltenReveal = 0.0
    }

    fun getNarration(): String = when (phase) {
        Phase.WHITE_VOID -> when {
            foundVoidTriggerCount == 0 && phaseElapsed < 3.0 -> "Keep going forward… …inky."
            foundVoidTriggerCount == 0 -> "Inky? Okay, weird name. Could be worse."
            foundVoidTriggerCount == 1 -> "Whoa. Ground. Rock. I'm starting to remember."
            foundVoidTriggerCount == 2 -> "A sky… a night sky. Something's warming up down there."
            else -> "It's all coming back. Hot. Molten. Keep going!"
        }
        Phase.MOLTEN_ERA -> when {
            phaseWalked() < 3.0 -> "Yep, definitely remember this. Hot. Very bad."
            phaseWalked() < MOLTEN_LENGTH - 2.5 -> "Jump the cooling rock ledges!"
            else -> "Dead end… wait. Is that water? On a lava floor?"
        }
        Phase.FALLING -> when {
            phaseElapsed < 0.65 -> "WOOO—free hat! Best ride ever!"
            phaseElapsed < 1.4 -> "Wait a second. What goes up… must come down."
            phaseElapsed < 2.2 -> "HOLD ON—who is this Newton guy?!"
            else -> "TAP SPACE TO PILE SNOW!"
        }
        Phase.ICE_AGE -> if (phaseElapsed < 3.0) {
            "Phew! Where did all that snow even come from?"
        } else {
            "Dodge frost boulders and icicles. Collect every Memory Orb!"
        }
        Phase.REVEAL -> REVEAL_LINES[minOf(revealIndex, REVEAL_LINES.lastIndex)]
        Phase.RESULTS -> "Type three initials, then press SPACE to play again."
        Phase.GAME_OVER -> "The memories can wait. Press SPACE to try again."
    }

    fun getPhase(): Phase = phase

    private fun screenSpeed(): Double = if (phase == Phase.WHITE_VOID) VOID_SCREEN_PER_UNIT else RUN_SCREEN_PER_UNIT

    /** Distance Inky walks from the entry spot before the camera starts following him. */
    private fun followSpan(): Double = (FOLLOW_SCREEN_X - ENTRY_SCREEN_X) / screenSpeed()

    private fun isRunningPhase(): Boolean =
        phase == Phase.WHITE_VOID || phase == Phase.MOLTEN_ERA || phase == Phase.ICE_AGE

    private fun phaseWalked(): Double = maxOf(0.0, distance - phaseStartDistance)

    /**
     * Horizontal position of Inky as a fraction of the screen width. He walks across a still screen until he
     * reaches the follow point; from there the camera scrolls continuously with him (a classic side-scroller).
     */
    fun getScreenX(): Double = if (isRunningPhase()) {
        ENTRY_SCREEN_X + minOf(phaseWalked(), followSpan()) * screenSpeed()
    } else {
        RUN_SCREEN_X
    }

    /** World offset of the camera; it only moves when Inky walks past the follow point, never on its own. */
    fun getCameraDistance(): Double = if (isRunningPhase()) {
        phaseStartDistance + maxOf(0.0, phaseWalked() - followSpan())
    } else {
        phaseStartDistance
    }

    fun getPhaseElapsed(): Double = phaseElapsed

    /** How much of the Molten Era has been remembered into view: 0 = pure white void, 1 = fully molten. */
    fun getMoltenReveal(): Double = when (phase) {
        Phase.WHITE_VOID -> moltenReveal
        Phase.MOLTEN_ERA -> 1.0
        else -> 0.0
    }

    /** Level positions of the White Void memory triggers. */
    fun getVoidTriggerPositions(): DoubleArray =
        if (phase == Phase.WHITE_VOID) VOID_TRIGGER_POSITIONS.copyOf() else DoubleArray(0)

    fun isVoidTriggerFound(index: Int): Boolean = index in foundVoidTriggers.indices && foundVoidTriggers[index]

    fun getFoundVoidTriggers(): Int = foundVoidTriggerCount

    /** Inky's position inside the current level, in level units from its start. */
    fun getLevelX(): Double = if (isRunningPhase()) phaseWalked() else 0.0

    /** Level position of the exit (void marker, geyser, finish ridge); 0 when the phase has no walkable level. */
    fun getLevelLength(): Double = when (phase) {
        Phase.WHITE_VOID -> VOID_EXIT_DISTANCE
        Phase.MOLTEN_ERA -> MOLTEN_LENGTH
        Phase.ICE_AGE -> ICE_LENGTH
        else -> 0.0
    }

    /** Level positions where hazards (lava gaps or ice obstacles) start; each is [HAZARD_WIDTH] wide. */
    fun getHazardStarts(): DoubleArray = when (phase) {
        Phase.MOLTEN_ERA -> MOLTEN_GAPS.copyOf()
        Phase.ICE_AGE -> ICE_GAPS.copyOf()
        else -> DoubleArray(0)
    }

    /** Level positions of the Memory Orbs placed in the Ice Age. */
    fun getMemoryPositions(): DoubleArray = if (phase == Phase.ICE_AGE) MEMORY_POSITIONS.copyOf() else DoubleArray(0)

    /** Converts a level position into a screen-width fraction using the current camera. */
    fun levelToScreenX(levelX: Double): Double = if (isRunningPhase()) {
        ENTRY_SCREEN_X + (levelX - (getCameraDistance() - phaseStartDistance)) * screenSpeed()
    } else {
        RUN_SCREEN_X
    }

    fun getPhaseDuration(): Double = when (phase) {
        Phase.WHITE_VOID -> 0.0
        Phase.MOLTEN_ERA -> 0.0
        Phase.FALLING -> FALLING_DURATION
        Phase.ICE_AGE -> 0.0
        Phase.REVEAL -> REVEAL_DURATION
        Phase.RESULTS, Phase.GAME_OVER -> 0.0
    }

    fun getRunTimeSeconds(): Double = runTimeSeconds

    fun getLives(): Int = lives

    fun getScore(): Int = score

    fun getCollectedMemories(): Int = collectedMemoryCount

    fun isMemoryCollected(index: Int): Boolean = index in collectedMemories.indices && collectedMemories[index]

    fun getMemoryPercent(): Int = (collectedMemoryCount * 100.0 / MEMORY_TOTAL).roundToInt()

    fun isAirborne(): Boolean = airborne

    /** 0 at take-off, 0.5 at the apex, 1 when about to land; derived from the current vertical velocity. */
    fun getJumpProgress(): Double = if (airborne) {
        ((JUMP_VELOCITY - verticalVelocity) / (2.0 * JUMP_VELOCITY)).coerceIn(0.0, 1.0)
    } else {
        0.0
    }

    /** Height above the ground in jump-heights (1.0 is the apex of a full jump). */
    fun getJumpHeight(): Double = height

    /** Vertical velocity in jump-heights per second; positive is upward. */
    fun getVerticalVelocity(): Double = verticalVelocity

    /** Signed running speed (-1 full speed left, 0 standing, 1 full speed right) with acceleration and inertia. */
    fun getRunSpeed(): Double = runSpeed

    /** Distance travelled in the current run, in seconds-at-full-speed units. */
    fun getDistance(): Double = distance

    /** Squash-and-stretch impulse, 0..1, set on take-off and landing and decaying quickly. */
    fun getLandingSquash(): Double = landingSquash

    fun isJumpHeld(): Boolean = jumpHeld

    fun hasWaterHat(): Boolean = waterHat

    fun isSnowPileBuilt(): Boolean = snowPileBuilt

    fun didLandOnSnow(): Boolean = snowLandingAchieved

    fun getInitials(): String = initials.concatToString()
}