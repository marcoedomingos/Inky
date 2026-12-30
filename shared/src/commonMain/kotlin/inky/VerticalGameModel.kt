package inky

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Arcade vertical-climber game model for the Cloud9 × JetBrains booth mini-game.
 * Coordinate system: X in [0..WORLD_WIDTH], Y increases upward (0 = start floor, 10 px = 1 meter).
 * Era shifts: 0m..499m = MOLTEN_ERA, 500m..999m = ICE_AGE, 1000m+ = CLOUD9_ORBIT.
 */
class VerticalGameModel {
    companion object {
        const val WORLD_WIDTH = 960.0
        const val VIEW_HEIGHT = 540.0
        const val PX_PER_METER = 10.0
        const val ICE_ERA_METERS = 180
        const val CLOUD9_ERA_METERS = 380

        private const val GRAVITY = 1520.0
        private const val JUMP_VELOCITY = 760.0
        private const val SPRING_VELOCITY = 1280.0
        private const val MOVE_SPEED = 480.0
        private const val MOVE_ACCEL = 5800.0
        private const val MAX_STEP = 1.0 / 120.0
    }

    enum class Era { MOLTEN, ICE, CLOUD9 }

    enum class State { READY, PLAYING, GAME_OVER }

    class Platform(
        var x: Double,
        val y: Double,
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
        if (state == State.GAME_OVER) {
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
        if (state != State.GAME_OVER || !ch.isLetterOrDigit()) return
        initials[initialsCursor] = ch.uppercaseChar()
        initialsCursor = (initialsCursor + 1) % initials.size
    }

    fun deleteInitial() {
        if (state != State.GAME_OVER) return
        initialsCursor = (initialsCursor + initials.size - 1) % initials.size
        initials[initialsCursor] = 'A'
    }

    fun consumeEvent(): String {
        val e = lastEvent
        lastEvent = ""
        return e
    }

    fun advance(seconds: Double) {
        if (!seconds.isFinite() || seconds <= 0.0 || state != State.PLAYING) return
        var rem = seconds
        while (rem > 0.0 && state == State.PLAYING) {
            val dt = min(MAX_STEP, rem)
            rem -= dt
            step(dt)
        }
    }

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

        // Per-era mechanic twists (not just a visual reskin!):
        // - Molten Era (0-179m): crisp grip + crumbling basalt
        // - Ice Age (180-379m): slippery low-friction horizontal slide (feather left/right!)
        // - Cloud9 Orbit (380m+): rising updraft wind (floaty 0.78x gravity) + 2x crystal score
        val era = getEra()
        val speedMult = (if (frozen) 1.30 else 1.0) * (if (era == Era.ICE) 1.10 else 1.0)
        val accel = (if (era == Era.ICE) 2200.0 else MOVE_ACCEL) * (if (frozen) 1.30 else 1.0)
        val targetVx = moveDir * MOVE_SPEED * speedMult
        vx = if (vx < targetVx) min(targetVx, vx + accel * dt) else max(targetVx, vx - accel * dt)
        playerX += vx * dt
        if (playerX < -24.0) playerX = WORLD_WIDTH + 24.0
        if (playerX > WORLD_WIDTH + 24.0) playerX = -24.0

        // Move gliding platforms (paused cleanly while Time Freeze is active)
        if (!frozen) {
            for (p in platforms) {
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

        // Vertical physics (Cloud9 Orbit has rising updraft wind = floaty 0.78x gravity)
        val prevY = playerY
        val grav = if (era == Era.CLOUD9) GRAVITY * 0.78 else GRAVITY
        vy -= grav * dt
        playerY += vy * dt

        // Landing on platforms (one-way from above, automatic crisp bounce!)
        if (vy <= 0.0) {
            for (p in platforms) {
                if (p.crumbled) continue
                val halfW = p.width * 0.5 + 16.0
                if (abs(playerX - p.x) <= halfW && prevY >= p.y - 6.0 && playerY <= p.y + 6.0) {
                    playerY = p.y
                    airJumps = 1
                    if (p.crumbling) {
                        p.crumbled = true
                        vy = JUMP_VELOCITY * 1.04
                        landingSquash = 0.48
                        screenShake = max(screenShake, 0.22)
                        lastEvent = "CRUMBLE"
                    } else if (p.hasSpring) {
                        vy = SPRING_VELOCITY
                        landingSquash = 0.65
                        screenShake = max(screenShake, 0.35)
                        combo++
                        comboTimer = 3.2
                        val eraMult = if (era == Era.CLOUD9) 2 else 1
                        score += 150 * combo.coerceAtMost(5) * eraMult
                        lastEvent = "SPRING"
                    } else {
                        vy = JUMP_VELOCITY
                        landingSquash = 0.42
                        lastEvent = "BOUNCE"
                    }
                    break
                }
            }
        }

        // Collect floating Memory Shards & rare Time-Freeze Crystals
        for (p in platforms) {
            if (p.hasShard && !p.shardCollected) {
                if (abs(playerX - p.x) < 38.0 && abs(playerY - (p.y + 48.0)) < 48.0) {
                    p.shardCollected = true
                    shardsCollected++
                    combo++
                    comboTimer = 3.5
                    val eraMult = if (era == Era.CLOUD9) 2 else 1
                    score += 100 * combo.coerceAtMost(5) * eraMult
                    screenShake = max(screenShake, 0.22)
                    lastEvent = "SHARD"
                }
            }
            if (p.hasFreezeCrystal && !p.freezeCollected) {
                if (abs(playerX - p.x) < 42.0 && abs(playerY - (p.y + 52.0)) < 52.0) {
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
        }

        // Height & smooth upward camera tracking
        if (playerY > maxHeightPx) {
            val gained = playerY - maxHeightPx
            maxHeightPx = playerY
            score += (gained * 0.25).roundToInt()
        }
        val desiredCam = max(0.0, maxHeightPx - VIEW_HEIGHT * 0.52)
        cameraY += (desiredCam - cameraY) * (1.0 - kotlin.math.exp(-9.0 * dt))

        // Rising Void climbs steadily from the bottom (paused cleanly during Time Freeze!)
        if (voidActive && !frozen) {
            val meters = getHeightMeters()
            val riseSpeed = (62.0 + meters * 0.22).coerceAtMost(210.0)
            voidY = max(voidY + riseSpeed * dt, cameraY - 58.0)
        }

        // Generate platforms ahead & prune far below
        generateUpTo(cameraY + VIEW_HEIGHT * 2.0)
        platforms.removeAll { it.y < cameraY - 220.0 }

        // Check fall into the rising void
        if (playerY < voidY - 12.0 || playerY < cameraY - 60.0) {
            state = State.GAME_OVER
            screenShake = 0.85
            lastEvent = "GAME_OVER"
        }
    }

    private fun generateUpTo(targetY: Double) {
        while (highestGeneratedY < targetY) {
            platformCount++
            val meters = (highestGeneratedY / PX_PER_METER).toInt()
            val gap = (84.0 + rng.nextDouble() * 44.0 + min(26.0, meters * 0.03)).coerceAtMost(148.0)
            highestGeneratedY += gap
            val width = (152.0 - min(44.0, meters * 0.04) + rng.nextDouble() * 34.0).coerceIn(104.0, 190.0)
            val x = 90.0 + rng.nextDouble() * (WORLD_WIDTH - 180.0)
            val hasSpring = platformCount % 6 == 0
            val crumbling = !hasSpring && platformCount >= 4 && platformCount % 5 == 0
            val moving = !crumbling && meters >= 45 && platformCount % 4 == 0
            val movingSpeed = if (moving) 75.0 + rng.nextDouble() * 65.0 else 0.0
            val hasFreezeCrystal = !hasSpring && platformCount % 11 == 5
            val hasShard = !hasSpring && !hasFreezeCrystal && platformCount % 3 == 0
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
                )
            )
        }
    }

    fun getState(): State = state
    fun getPlayerX(): Double = playerX
    fun getPlayerY(): Double = playerY
    fun getVerticalVelocity(): Double = vy
    fun getFacing(): Int = facing
    fun getLandingSquash(): Double = landingSquash
    fun getCameraY(): Double = cameraY
    fun getVoidY(): Double = voidY
    fun isVoidActive(): Boolean = voidActive
    fun getHeightMeters(): Int = (maxHeightPx / PX_PER_METER).toInt()
    fun getEra(): Era = when {
        getHeightMeters() >= CLOUD9_ERA_METERS -> Era.CLOUD9
        getHeightMeters() >= ICE_ERA_METERS -> Era.ICE
        else -> Era.MOLTEN
    }
    fun getScore(): Int = score
    fun getShardsCollected(): Int = shardsCollected
    fun getCombo(): Int = combo
    fun getFreezeTimerSeconds(): Double = freezeTimerSeconds
    fun getRunTimeSeconds(): Double = runTimeSeconds
    fun getScreenShake(): Double = screenShake
    fun getPlatforms(): List<Platform> = platforms
    fun getInitials(): String = initials.concatToString()
}
