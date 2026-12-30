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
        private const val RETREAT_SCREEN_X = 0.22
        private const val CAMERA_FOLLOW_RATE = 11.0
        private const val COYOTE_TIME = 0.12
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
        const val MOLTEN_LENGTH = 18.0
        /** Right past the geyser at [MOLTEN_LENGTH], an endless unjumpable river of lava blocks the path. */
        const val MOLTEN_LAVA_RIVER_START = MOLTEN_LENGTH + 0.32
        const val ICE_LENGTH = 22.0
        const val HAZARD_WIDTH = 0.8
        private const val POINT_HAZARD_WIDTH = 0.55
        const val MEMORY_PICKUP_RADIUS = 0.35
        private val MOLTEN_HAZARD_STARTS = doubleArrayOf(3.0, 6.0, 9.0, 12.0, 15.0)
        private val MOLTEN_HAZARD_WIDTHS = doubleArrayOf(
            HAZARD_WIDTH,
            POINT_HAZARD_WIDTH,
            HAZARD_WIDTH,
            POINT_HAZARD_WIDTH,
            HAZARD_WIDTH,
        )
        private val MOLTEN_HAZARD_KINDS = arrayOf(
            MoltenHazardKind.LAVA_CHASM,
            MoltenHazardKind.ROCK_SPIKES,
            MoltenHazardKind.LAVA_CHASM,
            MoltenHazardKind.LAVA_DRIP,
            MoltenHazardKind.LAVA_CHASM,
        )
        private val MOLTEN_CHASMS = doubleArrayOf(3.0, 9.0, 15.0)
        private val ICE_GAPS = doubleArrayOf(3.0, 7.0, 11.0, 15.0, 19.0)
        private val ICE_HAZARD_KINDS = arrayOf(
            IceHazardKind.CRYSTAL_SPIKES,
            IceHazardKind.ROLLING_SNOWBALL,
            IceHazardKind.ICICLE_CLUSTER,
            IceHazardKind.BLIZZARD_TORNADO,
            IceHazardKind.SPIKE_WHEEL,
        )
        private const val SPRING_TRIGGER_RADIUS = 0.22
        private const val SPRING_VELOCITY_MULTIPLIER = 1.06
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

    enum class MoltenHazardKind {
        LAVA_CHASM,
        ROCK_SPIKES,
        LAVA_DRIP,
    }

    enum class IceHazardKind {
        CRYSTAL_SPIKES,
        ROLLING_SNOWBALL,
        ICICLE_CLUSTER,
        BLIZZARD_TORNADO,
        SPIKE_WHEEL,
    }

    private val collectedMemories = BooleanArray(MEMORY_TOTAL)
    private val initials = CharArray(3) { 'A' }

    /** Active patrolling enemies that can be stomped from above to bounce, gain score/combo, and reset double-jump. */
    class Enemy(
        val phase: Phase,
        val minX: Double,
        val maxX: Double,
        val speed: Double,
        var x: Double,
        var dir: Double = 1.0,
        var alive: Boolean = true,
    )

    private val enemies = arrayOf(
        Enemy(Phase.MOLTEN_ERA, 4.3, 5.7, 0.85, 4.5, 1.0),
        Enemy(Phase.MOLTEN_ERA, 12.8, 14.5, 1.05, 13.4, 1.0),
        Enemy(Phase.ICE_AGE, 4.0, 6.2, 0.95, 4.8, 1.0),
        Enemy(Phase.ICE_AGE, 14.0, 15.8, 1.10, 14.6, 1.0),
        Enemy(Phase.ICE_AGE, 18.2, 19.8, 1.15, 19.0, -1.0),
    )

    private var stompCount = 0

    /** Small shard pickups arranged in jump arcs over hazards so every jump has a visible, rewarding path. */
    class ArcPickup(val phase: Phase, val x: Double, val height: Double, var collected: Boolean = false)

    private val arcPickups: List<ArcPickup> = buildList {
        val moltenArcs = doubleArrayOf(3.0, 9.0, 15.0)
        val iceArcs = doubleArrayOf(3.0, 7.0, 11.0, 15.0, 19.0)
        for ((phaseKind, starts) in listOf(Phase.MOLTEN_ERA to moltenArcs, Phase.ICE_AGE to iceArcs)) {
            for (s in starts) {
                for (i in 0 until 5) {
                    val t = i / 4.0
                    add(ArcPickup(phaseKind, s - 0.15 + t * 1.1, 0.25 + 0.55 * (1.0 - (2.0 * t - 1.0) * (2.0 * t - 1.0))))
                }
            }
        }
    }
    private var arcPickupCount = 0

    /** Floating blocks suspended above the path that Inky can jump up and bonk from underneath for bonus points! */
    class BonkBlock(
        val phase: Phase,
        val x: Double,
        val height: Double,
        var bonked: Boolean = false,
        var bumpElapsed: Double = Double.POSITIVE_INFINITY,
    )

    private val bonkBlocks = arrayOf(
        BonkBlock(Phase.MOLTEN_ERA, 5.0, 0.78),
        BonkBlock(Phase.MOLTEN_ERA, 11.4, 0.78),
        BonkBlock(Phase.ICE_AGE, 5.4, 0.78),
        BonkBlock(Phase.ICE_AGE, 13.8, 0.78),
    )
    private var bonkCount = 0

    private var phase = Phase.WHITE_VOID
    private var phaseElapsed = 0.0
    private var runTimeSeconds = 0.0
    private var height = 0.0
    private var verticalVelocity = 0.0
    private var airborne = false
    private var airJumpsRemaining = 1
    private var jumpHeld = false
    private var jumpBufferRemaining = 0.0
    private var coyoteRemaining = 0.0
    private var runSpeed = 0.0
    private var walkCycleSeconds = 0.0
    private var distance = 0.0
    private var cameraWorldX = 0.0
    private var phaseStartDistance = 0.0
    private var checkpointDistance = 0.0
    private var moltenPhaseStartDistance = 0.0
    private var stageOriginDistance = 0.0
    private var landingSquash = 0.0
    private var moveDirection = 0
    private var facing = 1
    private var lives = 3
    private var score = 0
    private var comboCount = 0
    private var lastScoreDelta = 0
    private var collectedMemoryCount = 0
    private val foundVoidTriggers = BooleanArray(VOID_TRIGGER_POSITIONS.size)
    private var foundVoidTriggerCount = 0
    private var moltenReveal = 0.0
    private var moltenGeyserActive = false
    private var revealIndex = 0
    private var initialsCursor = 0
    private var waterHat = false
    private var snowPileBuilt = false
    private var snowTaps = 0
    private var snowTapPuffElapsed = Double.POSITIVE_INFINITY
    private var landedSnowMountainHeight = 0.0
    private var snowLandingAchieved = false
    private var lastBouncedSpringIndex = -1
    private var screenShake = 0.0
    private var hitstopRemaining = 0.0
    private var hurtFlash = 0.0
    private var soulRespawnEnabled = false
    private var soulMode = false
    private var soulTargetDistance = 0.0
    private var soulCollapseElapsed = 0.0
    private val SOUL_COLLAPSE_DURATION = 5.5
    private var dashCooldown = 0.0
    private var dashRemaining = 0.0
    private var lavaWallLevelX = -1.8
    private var pickupBurstElapsed = Double.POSITIVE_INFINITY
    private var pickupBurstWorldX = 0.0
    private var pickupBurstHeight = 0.0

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
            Phase.FALLING -> {
                snowPileBuilt = true
                snowTaps = (snowTaps + 1).coerceAtMost(5)
                snowTapPuffElapsed = 0.0
                screenShake = maxOf(screenShake, 0.25)
            }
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

    /** Triggers a snappy forward air/ground dash on a short cooldown (Shift / K / X). */
    fun dash(): Boolean {
        if (soulMode || (phase != Phase.WHITE_VOID && phase != Phase.MOLTEN_ERA && phase != Phase.ICE_AGE)) return false
        if (dashCooldown > 0.0) return false
        dashCooldown = 1.1
        dashRemaining = 0.16
        runSpeed = facing * 2.6
        if (airborne) verticalVelocity = maxOf(verticalVelocity, 0.25)
        landingSquash = 0.35
        screenShake = maxOf(screenShake, 0.22)
        return true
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
        runSpeed = 0.0
        moltenReveal = 1.0
        changePhase(Phase.MOLTEN_ERA, resetStageOrigin = true)
    }

    private fun tryJump(): Boolean {
        if (airborne && coyoteRemaining <= 0.0) {
            if (airJumpsRemaining <= 0) return false
            airJumpsRemaining--
            verticalVelocity = JUMP_VELOCITY * 0.92
            jumpBufferRemaining = 0.0
            landingSquash = maxOf(landingSquash, 0.30)
            return true
        }
        airborne = true
        airJumpsRemaining = 1
        coyoteRemaining = 0.0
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
        if (distance < stageOriginDistance) {
            distance = stageOriginDistance
            if (runSpeed < 0.0) runSpeed = 0.0
        }
        walkCycleSeconds += kotlin.math.abs(runSpeed) * seconds

        if (running) {
            val forwardSpan = followSpan()
            val retreatSpan = (RETREAT_SCREEN_X - ENTRY_SCREEN_X) / screenSpeed()
            val desiredCamera = when {
                runSpeed > 1e-6 && distance - cameraWorldX > forwardSpan -> distance - forwardSpan
                runSpeed < -1e-6 && distance - cameraWorldX < retreatSpan -> distance - retreatSpan
                else -> cameraWorldX
            }.coerceAtLeast(stageOriginDistance)
            val blend = 1.0 - kotlin.math.exp(-CAMERA_FOLLOW_RATE * seconds)
            cameraWorldX += (desiredCamera - cameraWorldX) * blend
            // Hard-clamp so Inky never drifts off screen even during rapid acceleration.
            val maxLead = (0.56 - ENTRY_SCREEN_X) / screenSpeed()
            if (distance - cameraWorldX > maxLead) cameraWorldX = distance - maxLead
            if (cameraWorldX < stageOriginDistance) cameraWorldX = stageOriginDistance
            if (distance < cameraWorldX) cameraWorldX = distance
        }

        landingSquash = maxOf(0.0, landingSquash - SQUASH_DECAY * seconds * landingSquash - seconds * 0.2)
        jumpBufferRemaining = maxOf(0.0, jumpBufferRemaining - seconds)
        coyoteRemaining = maxOf(0.0, coyoteRemaining - seconds)

        val supportHeight = activePlatformSupportHeight()
        if (!airborne) {
            if (height > supportHeight) {
                airborne = true
                coyoteRemaining = COYOTE_TIME
                verticalVelocity = 0.0
            } else {
                height = supportHeight
                coyoteRemaining = COYOTE_TIME
                if (jumpBufferRemaining > 0.0) tryJump()
                return
            }
        }
        val gravity = if (verticalVelocity < 0.0) GRAVITY * FALL_GRAVITY_MULTIPLIER else GRAVITY
        val previousHeight = height
        val previousVelocity = verticalVelocity
        verticalVelocity -= gravity * seconds
        height += (previousVelocity + verticalVelocity) * 0.5 * seconds

        if (supportHeight > 0.0 && verticalVelocity <= 0.0 && previousHeight >= supportHeight - 0.04 && height <= supportHeight) {
            landingSquash = (-verticalVelocity / JUMP_VELOCITY).coerceIn(0.18, 0.75)
            height = supportHeight
            verticalVelocity = 0.0
            airborne = false
            airJumpsRemaining = 1
            if (jumpBufferRemaining > 0.0) tryJump()
            return
        }

        if (height <= 0.0) {
            landingSquash = (-verticalVelocity / JUMP_VELOCITY).coerceIn(0.2, 1.0)
            height = 0.0
            verticalVelocity = 0.0
            airborne = false
            airJumpsRemaining = 1
            if (jumpBufferRemaining > 0.0) tryJump()
        }
    }

    private fun activePlatformSupportHeight(): Double {
        val x = phaseWalked()
        if (phase == Phase.MOLTEN_ERA) {
            for (p in MoltenProps.PLATFORMS) {
                if (x >= p.startX && x <= p.endX) return p.jumpHeight
            }
            return 0.0
        }
        if (phase != Phase.ICE_AGE) return 0.0
        for (p in IceProps.PLATFORMS) {
            if (x >= p.startX && x <= p.endX) return p.jumpHeight
        }
        return 0.0
    }

    private fun stepPickups(realStep: Double) {
        val px = phaseWalked()
        for (p in arcPickups) {
            if (p.phase != phase || p.collected) continue
            if (kotlin.math.abs(px - p.x) < 0.2 && kotlin.math.abs(height - p.height) < 0.3) {
                p.collected = true
                arcPickupCount++
                score += 50
                lastScoreDelta = 50
            }
        }
        for (b in bonkBlocks) {
            if (b.bumpElapsed.isFinite()) b.bumpElapsed += realStep
            if (b.phase != phase || b.bonked) continue
            if (verticalVelocity > 0.0 && kotlin.math.abs(px - b.x) < 0.34 && height >= b.height - 0.16 && height <= b.height + 0.12) {
                b.bonked = true
                b.bumpElapsed = 0.0
                bonkCount++
                comboCount++
                val pts = 150 * comboCount.coerceAtMost(4)
                lastScoreDelta = pts
                score += pts
                verticalVelocity = -0.6
                screenShake = maxOf(screenShake, 0.28)
                pickupBurstWorldX = phaseStartDistance + b.x
                pickupBurstHeight = b.height + 0.15
                pickupBurstElapsed = 0.0
            }
        }
    }

    private fun stepEnemies(realStep: Double) {
        stepPickups(realStep)
        val playerX = phaseWalked()
        for (e in enemies) {
            if (e.phase != phase || !e.alive) continue
            e.x += e.dir * e.speed * realStep
            if (e.x <= e.minX) {
                e.x = e.minX
                e.dir = 1.0
            } else if (e.x >= e.maxX) {
                e.x = e.maxX
                e.dir = -1.0
            }
            if (soulRespawnEnabled && kotlin.math.abs(playerX - e.x) < 0.34) {
                if (verticalVelocity < 0.0 && height > 0.14) {
                    // Clean Mario-style stomp! Bounce, defeat, reset double-jump, boost combo!
                    e.alive = false
                    stompCount++
                    comboCount++
                    val pts = 200 * comboCount.coerceAtMost(4)
                    lastScoreDelta = pts
                    score += pts
                    verticalVelocity = JUMP_VELOCITY * 0.88
                    airborne = true
                    airJumpsRemaining = 1
                    landingSquash = 0.55
                    screenShake = maxOf(screenShake, 0.36)
                    hitstopRemaining = 0.045
                    pickupBurstWorldX = phaseStartDistance + e.x
                    pickupBurstHeight = 0.12
                    pickupBurstElapsed = 0.0
                } else if (height < 0.24 && dashRemaining <= 0.0) {
                    retryCurrentPhase()
                    return
                }
            }
        }
    }

    private fun checkIceSprings() {
        if (phase != Phase.ICE_AGE) return
        val x = phaseWalked()
        var nearAny = false
        for (i in IceProps.SPRING_POSITIONS.indices) {
            if (kotlin.math.abs(x - IceProps.SPRING_POSITIONS[i]) <= SPRING_TRIGGER_RADIUS) {
                nearAny = true
                if (lastBouncedSpringIndex != i && height < 0.25 && verticalVelocity <= 0.1) {
                    lastBouncedSpringIndex = i
                    airborne = true
                    verticalVelocity = JUMP_VELOCITY * SPRING_VELOCITY_MULTIPLIER
                    landingSquash = 0.65
                }
            }
        }
        if (!nearAny) lastBouncedSpringIndex = -1
    }

    private fun resetBody() {
        height = 0.0
        verticalVelocity = 0.0
        airborne = false
        airJumpsRemaining = 1
        jumpHeld = false
        jumpBufferRemaining = 0.0
        coyoteRemaining = 0.0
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
        if (pickupBurstElapsed.isFinite()) pickupBurstElapsed += realStep
        screenShake = maxOf(0.0, screenShake - realStep * 3.8)
        hurtFlash = maxOf(0.0, hurtFlash - realStep * 1.8)
        dashCooldown = maxOf(0.0, dashCooldown - realStep)
        if (dashRemaining > 0.0) {
            dashRemaining = maxOf(0.0, dashRemaining - realStep)
            runSpeed = facing * 2.6
        }
        if (hitstopRemaining > 0.0) {
            hitstopRemaining = maxOf(0.0, hitstopRemaining - realStep)
            return
        }
        if (soulMode) {
            // World time is frozen & collapsing; player must steer Inky's soul back to the checkpoint manually!
            soulCollapseElapsed += realStep
            if (soulCollapseElapsed >= SOUL_COLLAPSE_DURATION) {
                soulMode = false
                lives = 0
                phase = Phase.GAME_OVER
                phaseElapsed = 0.0
                screenShake = 1.0
                return
            }
            val dir = moveDirection.toDouble()
            val step = dir * 2.8 * realStep
            val maxD = maxOf(distance, soulTargetDistance) + 0.4
            distance = (distance + step).coerceIn(soulTargetDistance, maxD)
            val forwardSpan = followSpan()
            val retreatSpan = (RETREAT_SCREEN_X - ENTRY_SCREEN_X) / screenSpeed()
            val desiredCamera = when {
                distance - cameraWorldX > forwardSpan -> distance - forwardSpan
                distance - cameraWorldX < retreatSpan -> distance - retreatSpan
                else -> cameraWorldX
            }.coerceAtLeast(stageOriginDistance)
            cameraWorldX += (desiredCamera - cameraWorldX) * (1.0 - kotlin.math.exp(-CAMERA_FOLLOW_RATE * realStep))
            if (kotlin.math.abs(distance - soulTargetDistance) <= 0.16) {
                distance = soulTargetDistance
                soulMode = false
                soulCollapseElapsed = 0.0
                resetBody()
                runSpeed = 0.0
                screenShake = 0.28
            }
            return
        }
        when (phase) {
            Phase.WHITE_VOID -> {
                stepBody(realStep, running = true)
                phaseElapsed += realStep
                findVoidTriggers()
                val target = foundVoidTriggerCount.toDouble() / VOID_TRIGGER_POSITIONS.size
                moltenReveal = minOf(target, moltenReveal + VOID_REVEAL_SPEED * realStep)
                if (phaseWalked() >= VOID_EXIT_DISTANCE &&
                    foundVoidTriggerCount == VOID_TRIGGER_POSITIONS.size &&
                    moltenReveal >= 1.0 - 1e-6
                ) {
                    moltenReveal = 1.0
                    changePhase(Phase.MOLTEN_ERA, resetStageOrigin = false)
                }
            }
            Phase.MOLTEN_ERA -> {
                advanceRunner(realStep)
                stepPickups(realStep)
                phaseElapsed += realStep
                if (phaseWalked() >= 10.6 && checkpointDistance < phaseStartDistance + 10.6) {
                    checkpointDistance = phaseStartDistance + 10.6
                }
                if (isInMoltenHazard() && !isAirborne()) {
                    retryCurrentPhase()
                } else if (phaseWalked() >= MoltenProps.CLIMB_MEMORY_X - 0.35 && height >= 0.95) {
                    moltenGeyserActive = true
                    waterHat = true
                    pickupBurstWorldX = phaseStartDistance + MoltenProps.CLIMB_MEMORY_X
                    pickupBurstHeight = MoltenProps.CLIMB_MEMORY_HEIGHT
                    pickupBurstElapsed = 0.0
                    resetBody()
                    runSpeed = 0.0
                    snowTaps = 0
                    snowTapPuffElapsed = Double.POSITIVE_INFINITY
                    snowPileBuilt = false
                    screenShake = maxOf(screenShake, 0.65)
                    changePhase(Phase.FALLING, resetStageOrigin = false)
                }
            }
            Phase.FALLING -> {
                runTimeSeconds += realStep
                if (snowTapPuffElapsed.isFinite()) snowTapPuffElapsed += realStep
                phaseElapsed += realStep * FALLING_TIME_SCALE
                if (phaseElapsed >= FALLING_DURATION) {
                    if (snowPileBuilt) {
                        snowLandingAchieved = true
                        landedSnowMountainHeight = getSnowMountainHeight()
                        landingSquash = 1.0
                        screenShake = maxOf(screenShake, 0.72)
                        runSpeed = 0.0
                        changePhase(Phase.ICE_AGE, resetStageOrigin = false)
                    } else {
                        retryCurrentPhase()
                    }
                }
            }
            Phase.ICE_AGE -> {
                advanceRunner(realStep)
                stepPickups(realStep)
                phaseElapsed += realStep
                if (phaseWalked() >= 9.8 && checkpointDistance < phaseStartDistance + 9.8) {
                    checkpointDistance = phaseStartDistance + 9.8
                }
                checkIceSprings()
                collectAvailableMemories()
                if (isInHazard(ICE_GAPS) && !isAirborne() && height < 0.1) {
                    retryCurrentPhase()
                } else if (phaseWalked() >= ICE_LENGTH) {
                    changePhase(Phase.REVEAL, resetStageOrigin = false)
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
                pickupBurstWorldX = phaseStartDistance + VOID_TRIGGER_POSITIONS[i]
                pickupBurstHeight = 0.0
                pickupBurstElapsed = 0.0
                screenShake = maxOf(screenShake, 0.22)
            }
        }
    }

    private fun collectAvailableMemories() {
        val x = phaseWalked()
        for (i in MEMORY_POSITIONS.indices) {
            if (!collectedMemories[i] && kotlin.math.abs(x - MEMORY_POSITIONS[i]) <= MEMORY_PICKUP_RADIUS) {
                collectedMemories[i] = true
                collectedMemoryCount++
                comboCount++
                val points = 100 * comboCount.coerceAtMost(4)
                lastScoreDelta = points
                score += points
                pickupBurstWorldX = phaseStartDistance + MEMORY_POSITIONS[i]
                pickupBurstHeight = getMemoryOrbHeight(i)
                pickupBurstElapsed = 0.0
                screenShake = maxOf(screenShake, 0.28)
                hitstopRemaining = 0.03
            }
        }
    }

    private fun isInMoltenHazard(): Boolean {
        val x = phaseWalked()
        for (i in MOLTEN_HAZARD_STARTS.indices) {
            val start = MOLTEN_HAZARD_STARTS[i]
            if (x >= start && x < start + MOLTEN_HAZARD_WIDTHS[i]) return true
        }
        if (x >= MOLTEN_LAVA_RIVER_START && height < 0.08) return true
        return false
    }

    private fun isInHazard(hazardStarts: DoubleArray): Boolean {
        val x = phaseWalked()
        return hazardStarts.any { x >= it && x < it + HAZARD_WIDTH }
    }

    private fun retryCurrentPhase() {
        lives--
        comboCount = 0
        screenShake = 0.9
        hurtFlash = 1.0
        hitstopRemaining = 0.055
        resetBody()
        runSpeed = 0.0
        snowPileBuilt = false
        snowTaps = 0
        snowTapPuffElapsed = Double.POSITIVE_INFINITY
        lastBouncedSpringIndex = -1
        // Respawn at the latest checkpoint in the current level; collected memories are kept.
        val respawn = checkpointDistance.coerceAtLeast(phaseStartDistance)
        if (lives <= 0) {
            soulMode = false
            distance = respawn
            phase = Phase.GAME_OVER
            phaseElapsed = 0.0
        } else if (soulRespawnEnabled && phase != Phase.FALLING && kotlin.math.abs(distance - respawn) > 0.2) {
            // Enter frozen grayscale soul-guide mode; player must steer back before the world collapses.
            soulMode = true
            soulTargetDistance = respawn
            soulCollapseElapsed = 0.0
            phaseElapsed = phaseElapsed
        } else {
            soulMode = false
            distance = respawn
            if (phase != Phase.FALLING) {
                stageOriginDistance = phaseStartDistance
                cameraWorldX = (respawn - followSpan()).coerceAtLeast(phaseStartDistance)
                landedSnowMountainHeight = 0.0
            }
            phaseElapsed = 0.0
        }
    }

    private fun changePhase(nextPhase: Phase, resetStageOrigin: Boolean = true) {
        if (nextPhase == Phase.MOLTEN_ERA) {
            moltenPhaseStartDistance = distance
            lavaWallLevelX = -1.8
        }
        phase = nextPhase
        phaseElapsed = 0.0
        phaseStartDistance = distance
        checkpointDistance = distance
        if (resetStageOrigin) {
            stageOriginDistance = distance
            cameraWorldX = distance
        }
        if (nextPhase == Phase.REVEAL) revealIndex = 0
    }

    private fun resetRun() {
        phase = Phase.WHITE_VOID
        phaseElapsed = 0.0
        runTimeSeconds = 0.0
        resetBody()
        runSpeed = 0.0
        walkCycleSeconds = 0.0
        distance = 0.0
        cameraWorldX = 0.0
        phaseStartDistance = 0.0
        checkpointDistance = 0.0
        moltenPhaseStartDistance = 0.0
        stageOriginDistance = 0.0
        lives = 3
        score = 0
        comboCount = 0
        lastScoreDelta = 0
        collectedMemoryCount = 0
        revealIndex = 0
        initialsCursor = 0
        waterHat = false
        snowPileBuilt = false
        snowTaps = 0
        snowTapPuffElapsed = Double.POSITIVE_INFINITY
        landedSnowMountainHeight = 0.0
        snowLandingAchieved = false
        lastBouncedSpringIndex = -1
        facing = 1
        collectedMemories.fill(false)
        foundVoidTriggers.fill(false)
        foundVoidTriggerCount = 0
        moltenReveal = 0.0
        moltenGeyserActive = false
        soulMode = false
        soulCollapseElapsed = 0.0
        dashCooldown = 0.0
        dashRemaining = 0.0
        lavaWallLevelX = -1.8
        stompCount = 0
        arcPickupCount = 0
        for (p in arcPickups) p.collected = false
        bonkCount = 0
        for (b in bonkBlocks) {
            b.bonked = false
            b.bumpElapsed = Double.POSITIVE_INFINITY
        }
        for (e in enemies) {
            e.alive = true
            e.x = (e.minX + e.maxX) * 0.5
            e.dir = 1.0
        }
    }

    fun getNarration(): String = when (phase) {
        Phase.WHITE_VOID -> when {
            foundVoidTriggerCount == 0 && phaseElapsed < 3.0 -> "Keep going forward… …inky."
            foundVoidTriggerCount == 0 -> "Inky? Weird name. Nothing here… wait, a glowing crystal shard?"
            foundVoidTriggerCount == 1 -> "Whoa. Basalt rock… glowing fissures underfoot. I'm remembering."
            foundVoidTriggerCount == 2 -> "Cavern walls and stalactites… emerging right out of the void."
            else -> "Heat. Magma. An ancient volcanic cavern—it's all coming back!"
        }
        Phase.MOLTEN_ERA -> when {
            phaseWalked() < 3.0 -> "Yep, definitely remember this. Hot. Very bad."
            phaseWalked() < MOLTEN_LENGTH - 3.2 -> "Leap the bubbling lava, jagged spikes, and dripping magma!"
            else -> "A huge river of lava blocks the way… wait, ride that geyser jet!"
        }
        Phase.FALLING -> {
            val u = getFallingProgress()
            when {
                u < 0.36 -> "WOOO—blasted nearly into orbit! Free water hat!"
                u < 0.46 -> "Only stars up here… wait. What goes up…"
                u < 0.56 -> "HOLD ON—Newton's Law! Gravity!! I'm falling!!"
                !snowPileBuilt -> "TAP SPACE TO BUILD A SNOW MOUNTAIN BELOW!"
                getSnowMountainHeight() < 0.95 -> "KEEP TAPPING SPACE—PILE THAT SNOW MOUNTAIN HIGHER!"
                else -> "SNOW MOUNTAIN READY—BRACE FOR LANDING!"
            }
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

    private fun isWorldCameraPhase(): Boolean =
        isRunningPhase() || phase == Phase.FALLING || phase == Phase.REVEAL || phase == Phase.RESULTS || phase == Phase.GAME_OVER

    private fun phaseWalked(): Double = maxOf(0.0, distance - phaseStartDistance)

    private fun stageWalked(): Double = maxOf(0.0, distance - stageOriginDistance)

    /**
     * Horizontal position of Inky as a fraction of the screen width. Uses a smooth damped follow camera with a
     * comfortable central deadzone so direction changes and stops feel fluid rather than rigid.
     */
    fun getScreenX(): Double = if (isWorldCameraPhase()) {
        ENTRY_SCREEN_X + (distance - cameraWorldX) * screenSpeed()
    } else {
        RUN_SCREEN_X
    }

    /** World offset of the camera, smoothly tracking Inky across seamless era transitions. */
    fun getCameraDistance(): Double = if (isWorldCameraPhase()) {
        cameraWorldX
    } else {
        stageOriginDistance
    }

    /** Phase-continuous walk-cycle clock accumulated from Inky's actual running distance. */
    fun getWalkCycleSeconds(): Double = walkCycleSeconds

    /** World distance where the current phase began (used to lock level hazards to the world tile grid). */
    fun getPhaseStartDistance(): Double =
        if (phase == Phase.FALLING && !isFallingGroundIceAge()) moltenPhaseStartDistance else phaseStartDistance

    fun getPhaseElapsed(): Double = phaseElapsed

    /** How much of the Molten Era has been remembered into view: 0 = pure white void, 1 = fully molten. */
    fun getMoltenReveal(): Double = when (phase) {
        Phase.WHITE_VOID -> moltenReveal
        Phase.MOLTEN_ERA -> 1.0
        else -> 0.0
    }

    /** Level X of the current phase's mid-level checkpoint beacon. */
    fun getCheckpointLevelX(): Double = when (phase) {
        Phase.MOLTEN_ERA -> 10.6
        Phase.ICE_AGE -> 9.8
        else -> -1.0
    }

    /** True once the player has reached and activated the current phase's checkpoint beacon. */
    fun isCheckpointReached(): Boolean =
        (phase == Phase.MOLTEN_ERA || phase == Phase.ICE_AGE) &&
            checkpointDistance >= phaseStartDistance + getCheckpointLevelX() - 1e-6

    fun getAirJumpsRemaining(): Int = airJumpsRemaining

    /** True once the Molten Era Memory shard has triggered the geyser eruption. */
    fun isMoltenGeyserActive(): Boolean = moltenGeyserActive || phase == Phase.FALLING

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

    /** Level positions where hazards (lava chasms, spikes, lava drips, or ice obstacles) start. */
    fun getHazardStarts(): DoubleArray = when (phase) {
        Phase.MOLTEN_ERA -> MOLTEN_HAZARD_STARTS.copyOf()
        Phase.ICE_AGE -> ICE_GAPS.copyOf()
        else -> DoubleArray(0)
    }

    /** Level positions of open lava chasms that carve gaps into the Molten Era basalt ground. */
    fun getChasmStarts(): DoubleArray =
        if (phase == Phase.MOLTEN_ERA || (phase == Phase.FALLING && !isFallingGroundIceAge())) {
            MOLTEN_CHASMS.copyOf()
        } else {
            DoubleArray(0)
        }

    /** Level position where the endless unjumpable lava river starts, or +Infinity when absent. */
    fun getLavaRiverStart(): Double =
        if (phase == Phase.MOLTEN_ERA || (phase == Phase.FALLING && !isFallingGroundIceAge())) {
            MOLTEN_LAVA_RIVER_START
        } else {
            Double.POSITIVE_INFINITY
        }

    /** Normalized 0..1 progress through the geyser-orbit-Newton-fall sequence ([Phase.FALLING]). */
    fun getFallingProgress(): Double =
        if (phase == Phase.FALLING) (phaseElapsed / FALLING_DURATION).coerceIn(0.0, 1.0) else 0.0

    /**
     * Vertical camera altitude (0 = ground level, 1 = high in starry near-orbit with ground completely out of view)
     * during [Phase.FALLING].
     */
    fun getSkyAltitude(): Double {
        if (phase != Phase.FALLING) return 0.0
        val u = getFallingProgress()
        return when {
            u < 0.36 -> {
                val t = u / 0.36
                1.0 - (1.0 - t) * (1.0 - t)
            }
            u < 0.54 -> 1.0
            else -> {
                val s = ((u - 0.54) / 0.46).coerceIn(0.0, 1.0)
                (1.0 - s) * (1.0 - s) * (1.0 + 2.0 * s)
            }
        }
    }

    /** True once the off-screen ground beneath Inky has frozen from the Molten Era into the Ice Age. */
    fun isFallingGroundIceAge(): Boolean =
        phase == Phase.ICE_AGE || (phase == Phase.FALLING && getFallingProgress() >= 0.45)

    /** True while Inky has remembered Newton's Law and is plunging back toward the ground. */
    fun isPlungingFromOrbit(): Boolean = phase == Phase.FALLING && getFallingProgress() >= 0.54

    /**
     * Character foot Y position as a fraction of a 540 px virtual screen height during [Phase.FALLING],
     * matching ground level (416 / 540) at launch (u = 0) and touchdown (u = 1).
     */
    fun getFallingCharacterYFraction(): Double {
        val groundFrac = 416.0 / 540.0
        if (phase != Phase.FALLING) return groundFrac
        val u = getFallingProgress()
        val yPx = when {
            u < 0.36 -> 416.0 - 211.0 * kotlin.math.sin((u / 0.36) * (kotlin.math.PI / 2.0))
            u < 0.54 -> 205.0 - 18.0 * kotlin.math.sin(((u - 0.36) / 0.18) * kotlin.math.PI)
            else -> {
                val s = ((u - 0.54) / 0.46).coerceIn(0.0, 1.0)
                205.0 + (416.0 - 205.0) * s * s
            }
        }
        return yPx / 540.0
    }

    /**
     * Normalized 0..1 height of the Snow Mountain built by tapping Space during [Phase.FALLING]; remains > 0 at
     * the entry spot of [Phase.ICE_AGE] so Inky visibly runs off the snow mountain he landed on.
     */
    fun getSnowMountainHeight(): Double = when (phase) {
        Phase.FALLING -> when (snowTaps) {
            0 -> 0.0
            1 -> 0.50
            2 -> 0.66
            3 -> 0.80
            4 -> 0.91
            else -> 1.0
        }
        Phase.ICE_AGE -> landedSnowMountainHeight
        else -> 0.0
    }

    /** Hazard kind for the [index]-th Molten Era hazard in [getHazardStarts]. */
    fun getMoltenHazardKind(index: Int): MoltenHazardKind =
        MOLTEN_HAZARD_KINDS[index.coerceIn(0, MOLTEN_HAZARD_KINDS.lastIndex)]

    /** Hazard kind for the [index]-th Ice Age hazard in [getHazardStarts]. */
    fun getIceHazardKind(index: Int): IceHazardKind =
        ICE_HAZARD_KINDS[index.coerceIn(0, ICE_HAZARD_KINDS.lastIndex)]

    /** Height in jump-height units (0.0 for ground orbs, platform height for elevated orbs) of the [index]-th orb. */
    fun getMemoryOrbHeight(index: Int): Double {
        if (index !in MEMORY_POSITIONS.indices) return 0.0
        val x = MEMORY_POSITIONS[index]
        for (p in IceProps.PLATFORMS) {
            if (x >= p.startX && x <= p.endX) return p.jumpHeight
        }
        return 0.0
    }

    /**
     * Current 4-frame snow puff animation index (0..3), active when tapping Space to build the Snow Mountain or
     * immediately upon crashing down onto the Snow Mountain at the start of [Phase.ICE_AGE]; `-1` when inactive.
     */
    fun getSnowPuffFrame(): Int = when (phase) {
        Phase.FALLING -> IceProps.snowPuffFrame(snowTapPuffElapsed)
        Phase.ICE_AGE -> if (snowLandingAchieved && phaseWalked() < 0.8) IceProps.snowPuffFrame(phaseElapsed) else -1
        else -> -1
    }

    /** Width in level units of the [index]-th hazard in [getHazardStarts]. */
    fun getHazardWidth(index: Int): Double = when (phase) {
        Phase.MOLTEN_ERA -> MOLTEN_HAZARD_WIDTHS[index.coerceIn(0, MOLTEN_HAZARD_WIDTHS.lastIndex)]
        Phase.ICE_AGE -> HAZARD_WIDTH
        else -> 0.0
    }

    /** Level positions of the Memory Orbs placed in the Ice Age. */
    fun getMemoryPositions(): DoubleArray = if (phase == Phase.ICE_AGE) MEMORY_POSITIONS.copyOf() else DoubleArray(0)

    /** Converts a level position into a screen-width fraction using the current camera. */
    fun levelToScreenX(levelX: Double): Double = if (isWorldCameraPhase()) {
        ENTRY_SCREEN_X + (getPhaseStartDistance() + levelX - getCameraDistance()) * screenSpeed()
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

    fun getComboCount(): Int = comboCount

    fun getLastScoreDelta(): Int = lastScoreDelta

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

    /** Normalized 0..1 camera shake impulse, decaying quickly after impacts, launches, and pickups. */
    fun getScreenShake(): Double = screenShake

    /** Enables the frozen-world soul-guide respawn sequence (used by the interactive Web client). */
    fun setSoulRespawnEnabled(enabled: Boolean) {
        soulRespawnEnabled = enabled
    }

    /** True while time is frozen and the player is guiding Inky's soul back to the checkpoint. */
    fun isSoulMode(): Boolean = soulMode

    /** Normalized 0..1 progress of the world collapsing during soul mode. */
    fun getSoulCollapseProgress(): Double =
        if (soulMode) (soulCollapseElapsed / SOUL_COLLAPSE_DURATION).coerceIn(0.0, 1.0) else 0.0

    /** True while Inky is mid-dash (speed burst + brief lava-wall grace). */
    fun isDashing(): Boolean = dashRemaining > 0.0

    /** 0..1 dash readiness (1.0 = ready to dash). */
    fun getDashReadyFraction(): Double = (1.0 - dashCooldown / 1.1).coerceIn(0.0, 1.0)

    /** Active patrolling enemies in the current phase. */
    fun getEnemies(): List<Enemy> = enemies.filter { it.phase == phase && it.alive }

    fun getArcPickups(): List<ArcPickup> = arcPickups.filter { it.phase == phase && !it.collected }

    fun getArcPickupCount(): Int = arcPickupCount

    fun getBonkBlocks(): List<BonkBlock> = bonkBlocks.filter { it.phase == phase }

    fun getBonkCount(): Int = bonkCount

    fun getStompCount(): Int = stompCount

    /** Level X of the chasing molten lava wall during [Phase.MOLTEN_ERA] (Web time-attack mode). */
    fun getLavaWallLevelX(): Double = lavaWallLevelX

    /** Normalized 0..1 damage flash impulse when Inky loses a life. */
    fun getHurtFlash(): Double = hurtFlash

    /** 0..1 progress of the latest crystal/orb pickup sparkle burst, or -1 if inactive. */
    fun getPickupBurstProgress(): Double =
        if (pickupBurstElapsed.isFinite() && pickupBurstElapsed < 0.45) pickupBurstElapsed / 0.45 else -1.0

    /** World X (same coordinate space as [getCameraDistance]) of the latest pickup burst. */
    fun getPickupBurstWorldX(): Double = pickupBurstWorldX

    /** Jump-height elevation of the latest pickup burst. */
    fun getPickupBurstHeight(): Double = pickupBurstHeight
}