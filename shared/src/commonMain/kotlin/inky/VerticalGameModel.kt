package inky

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Arcade vertical-climber game model for Inky.
 * Coordinate system: X in [0..WORLD_WIDTH], Y increases upward (0 = start floor, 10 px = 1 meter).
 * Era shifts: 0m..179m = MOLTEN, 180m..379m = ICE, 380m..519m = ORBIT, 520m+ = ASTEROID FIELD.
 */
class VerticalGameModel {
    companion object {
        const val WORLD_WIDTH = 960.0
        const val VIEW_HEIGHT = 540.0
        const val PX_PER_METER = 10.0
        const val ICE_ERA_METERS = 180
        const val ORBIT_ERA_METERS = 380
        const val ASTEROID_ERA_METERS = 520
        const val SECRET_ENDING_METERS = 750

        private const val GRAVITY = 1520.0
        private const val JUMP_VELOCITY = 760.0
        private const val SPRING_VELOCITY = 1280.0
        private const val MOVE_SPEED = 480.0
        private const val MOVE_ACCEL = 5800.0
        private const val MAX_STEP = 1.0 / 120.0
    }

    enum class Era { MOLTEN, ICE, ORBIT, ASTEROID }

    enum class State { READY, PLAYING, WARPING, GAME_OVER, SECRET_ENDING }

    class Platform(
        var x: Double,
        var y: Double,
        val width: Double,
        val variant: Int,
        val hasSpring: Boolean = false,
        val crumbling: Boolean = false,
        var crumbled: Boolean = false,
        val movingSpeed: Double = 0.0,
        var movingDir: Double = 1.0,
        var hasShard: Boolean = false,
        var shardCollected: Boolean = false,
        var hasFreezeCrystal: Boolean = false,
        var freezeCollected: Boolean = false,
        var hasCosmicBox: Boolean = false,
        var cosmicBoxCollected: Boolean = false,
        var springPulse: Double = 0.0,
        val baseY: Double = y,
        val bobAmp: Double = 0.0,
        val bobSpeed: Double = 2.4,
        val requiresSignal: Boolean = false,
        val hasAntenna: Boolean = false,
        var antennaTriggered: Boolean = false,
    )

    private val platforms = mutableListOf<Platform>()
    private val initials = CharArray(3) { 'A' }
    private var initialsCursor = 0

    private var state = State.READY
    private var playerX = WORLD_WIDTH * 0.5
    private var playerY = 72.0
    private var vx = 0.0
    private var vy = 0.0
    private var facing = 1
    private var moveDir = 0
    private var airJumps = 1
    private var landingSquash = 0.0

    private var cameraY = 0.0
    private var maxHeightPx = 0.0
    private var voidY = -140.0
    private var voidActive = false
    private var runTimeSeconds = 0.0

    private var score = 0
    private var shardsCollected = 0
    private var combo = 0
    private var comboTimer = 0.0
    private var freezeTimerSeconds = 0.0
    private var warpTimerSeconds = 0.0
    private var warpLandingSpawned = false
    private var cosmicBoxSpawned = false
    private var cosmicModeUnlocked = false
    private var orbitSignalActive = false
    private var screenShake = 0.0
    private var lastEvent = ""
    private var highestGeneratedY = 0.0
    private var platformCount = 0
    private var rng = Random(42)

    init {
        reset()
    }

    fun reset(startImmediately: Boolean = false) {
        state = if (startImmediately) State.PLAYING else State.READY
        playerX = WORLD_WIDTH * 0.5
        playerY = 72.0
        vx = 0.0
        vy = JUMP_VELOCITY * 0.85
        facing = 1
        moveDir = 0
        airJumps = 1
        landingSquash = 0.0
        cameraY = 0.0
        maxHeightPx = 0.0
        voidY = -28.0
        voidActive = true
        runTimeSeconds = 0.0
        score = 0
        shardsCollected = 0
        combo = 0
        comboTimer = 0.0
        freezeTimerSeconds = 0.0
        warpTimerSeconds = 0.0
        warpLandingSpawned = false
        cosmicBoxSpawned = false
        cosmicModeUnlocked = false
        orbitSignalActive = false
        screenShake = 0.0
        lastEvent = ""
        highestGeneratedY = 48.0
        platformCount = 0
        rng = Random((Random.nextInt() and 0x7fffffff) + 1)
        platforms.clear()
        // Safe starting floor
        platforms.add(Platform(x = WORLD_WIDTH * 0.5, y = 48.0, width = 320.0, variant = 2))
        generateUpTo(VIEW_HEIGHT * 2.5)
    }

    fun setMoveDirection(dir: Int) {
        moveDir = dir.coerceIn(-1, 1)
        if (moveDir != 0) facing = moveDir
    }

    fun pressSpace() {
        if (state == State.READY) {
            state = State.PLAYING
            vy = JUMP_VELOCITY
            lastEvent = "BOUNCE"
            return
        }
        if (state == State.GAME_OVER || state == State.SECRET_ENDING) {
            reset(startImmediately = true)
            return
        }
        if (airJumps > 0) {
            airJumps--
            vy = max(vy, JUMP_VELOCITY * 0.94)
            landingSquash = 0.32
            screenShake = max(screenShake, 0.12)
            lastEvent = "DOUBLE_JUMP"
        }
    }

    fun dash() {
        if (state != State.PLAYING) return
        vx = facing * MOVE_SPEED * 1.95
        vy = max(vy, 160.0)
        screenShake = max(screenShake, 0.18)
        lastEvent = "DASH"
    }

    fun enterInitial(ch: Char) {
        if ((state != State.GAME_OVER && state != State.SECRET_ENDING) || !ch.isLetterOrDigit()) return
        initials[initialsCursor] = ch.uppercaseChar()
        initialsCursor = (initialsCursor + 1) % initials.size
    }

    fun deleteInitial() {
        if (state != State.GAME_OVER && state != State.SECRET_ENDING) return
        initialsCursor = (initialsCursor + initials.size - 1) % initials.size
        initials[initialsCursor] = 'A'
    }

    fun consumeEvent(): String {
        val e = lastEvent
        lastEvent = ""
        return e
    }

    fun advance(seconds: Double) {
        if (!seconds.isFinite() || seconds <= 0.0) return
        if (state == State.WARPING) {
            warpTimerSeconds = max(0.0, warpTimerSeconds - seconds)
            // Smooth ease-out deceleration during the final 0.65s so Inky glides out of warp onto a visible platform!
            val speed = if (warpTimerSeconds > 0.65) {
                2300.0
            } else {
                val frac = (warpTimerSeconds / 0.65).coerceIn(0.0, 1.0)
                380.0 + 1920.0 * frac * frac
            }
            playerY += speed * seconds
            maxHeightPx = max(maxHeightPx, playerY)
            cameraY = max(0.0, playerY - VIEW_HEIGHT * 0.45)
            screenShake = if (warpTimerSeconds > 0.65) 0.30 else 0.30 * (warpTimerSeconds / 0.65)
            // Spawn the real landing platform ahead of Inky right as he begins decelerating
            if (!warpLandingSpawned && warpTimerSeconds <= 0.65) {
                warpLandingSpawned = true
                platforms.clear()
                val landY = playerY + 340.0
                highestGeneratedY = landY
                platforms.add(Platform(x = playerX.coerceIn(140.0, WORLD_WIDTH - 140.0), y = landY, width = 200.0, variant = 2))
                generateUpTo(landY + VIEW_HEIGHT * 2.0)
                voidY = cameraY - 90.0
            }
            if (warpTimerSeconds <= 0.0) {
                cosmicModeUnlocked = true
                score += 2000
                voidY = cameraY - 72.0
                vy = 260.0
                airJumps = 1
                state = State.PLAYING
                lastEvent = "BOUNCE"
            }
            return
        }
        if (state != State.PLAYING) return
        var rem = seconds
        while (rem > 0.0 && state == State.PLAYING) {
            val dt = min(MAX_STEP, rem)
            rem -= dt
            step(dt)
        }
    }

    fun triggerSecretEndingPreview() {
        maxHeightPx = SECRET_ENDING_METERS * PX_PER_METER
        score = 12850
        state = State.SECRET_ENDING
    }

    fun getWarpTimerSeconds(): Double = warpTimerSeconds

    private fun step(dt: Double) {
        runTimeSeconds += dt
        screenShake = max(0.0, screenShake - dt * 3.5)
        landingSquash = max(0.0, landingSquash - dt * 4.5)
        if (comboTimer > 0.0) {
            comboTimer = max(0.0, comboTimer - dt)
            if (comboTimer == 0.0) combo = 0
        }
        val frozen = freezeTimerSeconds > 0.0
        if (frozen) {
            freezeTimerSeconds = max(0.0, freezeTimerSeconds - dt)
        }

        // Horizontal movement with crisp stop-on-release deceleration
        val era = getEra()
        val speedMult = (if (frozen) 1.30 else 1.0) * (if (era == Era.ICE) 1.08 else 1.0)
        val baseAccel = if (moveDir == 0) (if (era == Era.ICE) 2600.0 else 6800.0) else (if (era == Era.ICE) 2400.0 else MOVE_ACCEL)
        val accel = baseAccel * (if (frozen) 1.30 else 1.0)
        val targetVx = moveDir * MOVE_SPEED * speedMult
        vx = if (vx < targetVx) min(targetVx, vx + accel * dt) else max(targetVx, vx - accel * dt)
        playerX += vx * dt
        if (playerX < -24.0) playerX = WORLD_WIDTH + 24.0
        if (playerX > WORLD_WIDTH + 24.0) playerX = -24.0

        // Move gliding & thruster-bobbing platforms + decay spring animations (paused cleanly while Time Freeze is active)
        if (!frozen) {
            for (p in platforms) {
                if (p.springPulse > 0.0) p.springPulse = max(0.0, p.springPulse - dt * 2.8)
                if (p.bobAmp > 0.0 && (!p.requiresSignal || orbitSignalActive)) {
                    p.y = p.baseY + kotlin.math.sin(runTimeSeconds * p.bobSpeed + p.baseY * 0.02) * p.bobAmp
                }
                if (p.movingSpeed > 0.0) {
                    p.x += p.movingDir * p.movingSpeed * dt
                    val half = p.width * 0.5 + 36.0
                    if (p.x < half) {
                        p.x = half
                        p.movingDir = 1.0
                    } else if (p.x > WORLD_WIDTH - half) {
                        p.x = WORLD_WIDTH - half
                        p.movingDir = -1.0
                    }
                }
            }
        }

        // Vertical physics: crisp rise, subtle apex hang, snappy 1.32x fall gravity (0.82x in Cloud9 updraft)
        val prevY = playerY
        val fallMult = when {
            vy < -40.0 -> 1.32
            abs(vy) <= 110.0 -> 0.82
            else -> 1.0
        }
        val inSpace = era == Era.ORBIT || era == Era.ASTEROID
        val grav = GRAVITY * fallMult * (if (inSpace) 0.82 else 1.0)
        vy = max(-1080.0, vy - grav * dt)
        playerY += vy * dt

        // Landing on platforms (tight swept one-way collision matching visual rock edges)
        if (vy <= 0.0) {
            for (p in platforms) {
                if (p.crumbled) continue
                val halfW = p.width * 0.5 + 4.0
                if (abs(playerX - p.x) <= halfW && prevY >= p.y - 4.0 && playerY <= p.y + 2.0) {
                    playerY = p.y
                    airJumps = 1
                    if (p.hasAntenna && !p.antennaTriggered) {
                        p.antennaTriggered = true
                        orbitSignalActive = true
                        score += 200
                        screenShake = max(screenShake, 0.25)
                        lastEvent = "SIGNAL"
                    }
                    if (p.crumbling) {
                        p.crumbled = true
                        vy = JUMP_VELOCITY * 1.04
                        landingSquash = 0.52
                        screenShake = max(screenShake, 0.22)
                        lastEvent = "CRUMBLE"
                    } else if (p.hasSpring) {
                        p.springPulse = 1.0
                        vy = SPRING_VELOCITY
                        landingSquash = 0.65
                        screenShake = max(screenShake, 0.35)
                        combo++
                        comboTimer = 3.2
                        val eraMult = if (cosmicModeUnlocked) 4 else if (era == Era.ASTEROID) 3 else if (era == Era.ORBIT) 2 else 1
                        score += 150 * combo.coerceAtMost(5) * eraMult
                        lastEvent = "SPRING"
                    } else {
                        vy = JUMP_VELOCITY
                        landingSquash = 0.44
                        lastEvent = "BOUNCE"
                    }
                    break
                }
            }
        }

        // Collect floating Memory Shards & rare Time-Freeze Crystals (aligned to Inky's visual body center)
        val bodyCenterY = playerY + 34.0
        for (p in platforms) {
            if (p.hasShard && !p.shardCollected) {
                if (abs(playerX - p.x) < 34.0 && abs(bodyCenterY - (p.y + 42.0)) < 36.0) {
                    p.shardCollected = true
                    shardsCollected++
                    combo++
                    comboTimer = 3.5
                    val eraMult = if (cosmicModeUnlocked) 4 else if (era == Era.ASTEROID) 3 else if (era == Era.ORBIT) 2 else 1
                    score += 100 * combo.coerceAtMost(5) * eraMult
                    screenShake = max(screenShake, 0.22)
                    lastEvent = "SHARD"
                }
            }
            if (p.hasFreezeCrystal && !p.freezeCollected) {
                if (abs(playerX - p.x) < 38.0 && abs(bodyCenterY - (p.y + 46.0)) < 38.0) {
                    p.freezeCollected = true
                    freezeTimerSeconds = 1.8
                    voidY -= 38.0
                    vy = max(vy, JUMP_VELOCITY * 1.15)
                    combo++
                    comboTimer = 4.0
                    score += 250
                    screenShake = max(screenShake, 0.40)
                    lastEvent = "FREEZE"
                }
            }
            if (p.hasCosmicBox && !p.cosmicBoxCollected) {
                if (abs(playerX - p.x) < 44.0 && abs(bodyCenterY - (p.y + 48.0)) < 44.0) {
                    p.cosmicBoxCollected = true
                    state = State.WARPING
                    warpTimerSeconds = 2.0
                    vy = 2400.0
                    screenShake = 0.70
                    lastEvent = "COSMIC_WARP"
                    return
                }
            }
        }

        // Height & smooth upward camera tracking
        if (playerY > maxHeightPx) {
            val gained = playerY - maxHeightPx
            maxHeightPx = playerY
            score += (gained * 0.25).roundToInt()
        }
        val desiredCam = max(0.0, maxHeightPx - VIEW_HEIGHT * 0.52)
        cameraY += (desiredCam - cameraY) * (1.0 - kotlin.math.exp(-9.0 * dt))

        // Rising Void climbs steadily from the bottom and accelerates at high altitude (paused during Time Freeze!)
        if (voidActive && !frozen) {
            val meters = getHeightMeters()
            val riseSpeed = (62.0 + meters * 0.28).coerceAtMost(245.0)
            voidY = max(voidY + riseSpeed * dt, cameraY - 58.0)
        }

        // Generate platforms ahead & prune far below
        generateUpTo(cameraY + VIEW_HEIGHT * 2.0)
        platforms.removeAll { it.y < cameraY - 220.0 }

        // Check fall into the rising void (triggers cleanly right at the glowing Void rim)
        // If Inky already unlocked Cosmic Overdrive via the Cosmic Box, falling reveals the Secret Ending!
        if (playerY <= voidY + 6.0 || playerY < cameraY - 60.0) {
            if (cosmicModeUnlocked) {
                score += 5000
                state = State.SECRET_ENDING
                screenShake = 0.65
                lastEvent = "SECRET_ENDING"
            } else {
                state = State.GAME_OVER
                screenShake = 0.85
                lastEvent = "GAME_OVER"
            }
        }
    }

    private fun generateUpTo(targetY: Double) {
        while (highestGeneratedY < targetY) {
            platformCount++
            val meters = (highestGeneratedY / PX_PER_METER).toInt()
            val inAsteroidField = meters >= ASTEROID_ERA_METERS
            val gap = (84.0 + rng.nextDouble() * 44.0 + min(34.0, meters * 0.045)).coerceAtMost(162.0)
            highestGeneratedY += gap
            val minW = if (inAsteroidField) 86.0 else 104.0
            val width = (152.0 - min(58.0, meters * 0.06) + rng.nextDouble() * 30.0).coerceIn(minW, 190.0)
            val x = 90.0 + rng.nextDouble() * (WORLD_WIDTH - 180.0)
            val hasSpring = platformCount % (if (inAsteroidField) 8 else 6) == 0
            // Escalating difficulty: in the Asteroid Field (520m+), most platforms are one-step-only crumbling asteroids!
            val crumbling = !hasSpring && (
                (inAsteroidField && platformCount % 3 != 0) ||
                (!inAsteroidField && platformCount >= 4 && platformCount % 5 == 0)
            )
            val moving = !crumbling && meters >= 45 && platformCount % (if (inAsteroidField) 2 else 4) == 0
            val movingSpeed = if (moving) (75.0 + min(55.0, meters * 0.08) + rng.nextDouble() * 55.0) else 0.0
            val hasFreezeCrystal = !hasSpring && platformCount % 11 == 5
            val spawnCosmic = !cosmicBoxSpawned && !hasSpring && !hasFreezeCrystal && meters >= 480 && rng.nextDouble() < 0.14
            if (spawnCosmic) cosmicBoxSpawned = true
            val hasShard = !hasSpring && !hasFreezeCrystal && !spawnCosmic && platformCount % 3 == 0
            val isOrbitHover = meters >= ORBIT_ERA_METERS && !crumbling
            val hasAntenna = isOrbitHover && !hasSpring && !spawnCosmic && platformCount % 4 == 1
            val bobAmp = if (isOrbitHover && !hasAntenna) (if (inAsteroidField) 34.0 else 26.0) else 0.0
            val requiresSignal = bobAmp > 0.0 && platformCount % 2 == 0
            platforms.add(
                Platform(
                    x = x,
                    y = highestGeneratedY,
                    width = width,
                    variant = platformCount % 4,
                    hasSpring = hasSpring,
                    crumbling = crumbling,
                    movingSpeed = movingSpeed,
                    movingDir = if (rng.nextBoolean()) 1.0 else -1.0,
                    hasShard = hasShard,
                    hasFreezeCrystal = hasFreezeCrystal,
                    hasCosmicBox = spawnCosmic,
                    bobAmp = bobAmp,
                    requiresSignal = requiresSignal,
                    hasAntenna = hasAntenna,
                )
            )
        }
    }

    fun getState(): State = state
    fun getPlayerX(): Double = playerX
    fun getPlayerY(): Double = playerY
    fun getHorizontalVelocity(): Double = vx
    fun getVerticalVelocity(): Double = vy
    fun getFacing(): Int = facing
    fun getLandingSquash(): Double = landingSquash
    fun getCameraY(): Double = cameraY
    fun getVoidY(): Double = voidY
    fun isVoidActive(): Boolean = voidActive
    fun getHeightMeters(): Int = (maxHeightPx / PX_PER_METER).toInt()
    fun getEra(): Era = when {
        getHeightMeters() >= ASTEROID_ERA_METERS -> Era.ASTEROID
        getHeightMeters() >= ORBIT_ERA_METERS -> Era.ORBIT
        getHeightMeters() >= ICE_ERA_METERS -> Era.ICE
        else -> Era.MOLTEN
    }
    fun isCosmicModeUnlocked(): Boolean = cosmicModeUnlocked
    fun getScore(): Int = score
    fun getShardsCollected(): Int = shardsCollected
    fun getCombo(): Int = combo
    fun getFreezeTimerSeconds(): Double = freezeTimerSeconds
    fun getRunTimeSeconds(): Double = runTimeSeconds
    fun getScreenShake(): Double = screenShake
    fun getPlatforms(): List<Platform> = platforms
    fun getInitials(): String = initials.concatToString()
    fun getInitialsCursor(): Int = initialsCursor
}
