package inky.web

import inky.CharacterAnimation
import inky.GameModel
import inky.IceProps
import inky.IceTileset
import inky.MoltenProps
import inky.MoltenTileset
import kotlinx.browser.document
import kotlinx.browser.window
import org.w3c.dom.CanvasRenderingContext2D
import org.w3c.dom.HTMLButtonElement
import org.w3c.dom.HTMLCanvasElement
import org.w3c.dom.HTMLElement
import org.w3c.dom.HTMLImageElement
import org.w3c.dom.events.Event
import org.w3c.dom.events.KeyboardEvent
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlin.js.asDynamic

private const val WIDTH = 960.0
private const val HEIGHT = 540.0
private const val GROUND_Y = 408.0

private val game = GameModel()
private lateinit var canvas: HTMLCanvasElement
private lateinit var context: CanvasRenderingContext2D
private lateinit var spriteSheet: HTMLImageElement
private lateinit var jumpSpriteSheet: HTMLImageElement
private lateinit var fallSpriteSheet: HTMLImageElement
private lateinit var snowLandSpriteSheet: HTMLImageElement
private lateinit var hurtSpriteSheet: HTMLImageElement
private lateinit var hurtBodyImage: HTMLImageElement
private lateinit var hurtEyesSheet: HTMLImageElement
private lateinit var moltenTiles: HTMLImageElement
private lateinit var moltenSky: HTMLImageElement
private lateinit var moltenRocks: HTMLImageElement
private lateinit var moltenLavaAnim: HTMLImageElement
private lateinit var moltenProps: HTMLImageElement
private lateinit var moltenGeyserAnim: HTMLImageElement
private lateinit var moltenPlatforms: HTMLImageElement
private lateinit var orbitSky: HTMLImageElement
private lateinit var iceTiles: HTMLImageElement
private lateinit var iceSky: HTMLImageElement
private lateinit var iceRocks: HTMLImageElement
private lateinit var iceProps: HTMLImageElement
private lateinit var iceSnowPuff: HTMLImageElement
private lateinit var thoughtBubble: HTMLImageElement
private var lastBubbleText = ""
private var bubbleOpenElapsed = 0.0
private lateinit var actionButton: HTMLButtonElement
private lateinit var continueButton: HTMLButtonElement
private lateinit var status: HTMLElement
private lateinit var initialsOutput: HTMLElement

private var previousFrame: Double? = null
private var presentationTime = 0.0
private var lastAnnouncedStatus = ""
private var leftHeld = false
private var rightHeld = false
private var wasAirborne = false
private var lastAirJumps = 1
private var doubleJumpRingElapsed = Double.POSITIVE_INFINITY
private var doubleJumpRingX = 0.0
private var doubleJumpRingY = 0.0
private var wasCheckpointReached = false
private var moltenCheckpointGlow = 0.0
private var lastLives = 3
private var lastScore = 0
private var lastPhase = GameModel.Phase.WHITE_VOID
private var audioCtx: dynamic = null

private data class LeaderboardEntry(val initials: String, val score: Int, val timeSeconds: Int)

private const val LEADERBOARD_KEY = "inky_cloud9_leaderboard_v1"

private fun loadLeaderboard(): MutableList<LeaderboardEntry> {
    return try {
        val raw = window.localStorage.getItem(LEADERBOARD_KEY) ?: return mutableListOf()
        val parsed = js("JSON.parse(raw)") as Array<dynamic>
        parsed.map {
            LeaderboardEntry(
                initials = (it.initials as? String) ?: "AAA",
                score = (it.score as? Number)?.toInt() ?: 0,
                timeSeconds = (it.timeSeconds as? Number)?.toInt() ?: 0,
            )
        }.sortedWith(compareByDescending<LeaderboardEntry> { it.score }.thenBy { it.timeSeconds })
            .take(5)
            .toMutableList()
    } catch (_: Throwable) {
        mutableListOf()
    }
}

private fun saveRunToLeaderboard(initials: String, score: Int, timeSeconds: Double) {
    val list = loadLeaderboard()
    list.add(LeaderboardEntry(initials.uppercase().padEnd(3, 'A').take(3), score, max(0, timeSeconds.toInt())))
    val top = list.sortedWith(compareByDescending<LeaderboardEntry> { it.score }.thenBy { it.timeSeconds }).take(5)
    try {
        val json = "[" + top.joinToString(",") {
            "{\"initials\":\"${it.initials}\",\"score\":${it.score},\"timeSeconds\":${it.timeSeconds}}"
        } + "]"
        window.localStorage.setItem(LEADERBOARD_KEY, json)
    } catch (_: Throwable) {
    }
}

private fun playTone(freqStart: Double, freqEnd: Double, duration: Double, type: String = "sine", volume: Double = 0.08) {
    try {
        if (audioCtx == null) {
            val ctor = window.asDynamic().AudioContext ?: window.asDynamic().webkitAudioContext ?: return
            audioCtx = js("new ctor()")
        }
        val ctx = audioCtx
        if (ctx.state == "suspended") ctx.resume()
        val now = ctx.currentTime as Double
        val osc = ctx.createOscillator()
        val gain = ctx.createGain()
        osc.type = type
        osc.frequency.setValueAtTime(freqStart, now)
        osc.frequency.exponentialRampToValueAtTime(freqEnd, now + duration)
        gain.gain.setValueAtTime(volume, now)
        gain.gain.exponentialRampToValueAtTime(0.001, now + duration)
        osc.connect(gain)
        gain.connect(ctx.destination)
        osc.start(now)
        osc.stop(now + duration)
    } catch (_: Throwable) {
    }
}

private fun updateDirection() {
    game.setMoveDirection((if (rightHeld) 1 else 0) - (if (leftHeld) 1 else 0))
}

private fun isLeft(event: KeyboardEvent) = event.key == "ArrowLeft" || event.code == "KeyA"

private fun isRight(event: KeyboardEvent) = event.key == "ArrowRight" || event.code == "KeyD"

fun main() {
    canvas = document.getElementById("game") as HTMLCanvasElement
    context = canvas.getContext("2d") as CanvasRenderingContext2D
    actionButton = document.getElementById("action") as HTMLButtonElement
    continueButton = document.getElementById("continue") as HTMLButtonElement
    status = document.getElementById("status") as HTMLElement
    initialsOutput = document.getElementById("initials") as HTMLElement
    spriteSheet = document.createElement("img") as HTMLImageElement
    spriteSheet.src = "drawable-nodpi/inky_sprites.png"
    jumpSpriteSheet = loadImg("drawable-nodpi/inky_jump_sprites.png")
    fallSpriteSheet = loadImg("drawable-nodpi/inky_fall_sprites.png")
    snowLandSpriteSheet = loadImg("drawable-nodpi/inky_snow_land_sprites.png")
    hurtSpriteSheet = loadImg("drawable-nodpi/inky_hurt_sprites.png")
    hurtBodyImage = loadImg("drawable-nodpi/inky_hurt_body.png")
    hurtEyesSheet = loadImg("drawable-nodpi/inky_hurt_eyes.png")
    moltenTiles = loadImg("drawable-nodpi/molten_tiles.png")
    moltenSky = loadImg("drawable-nodpi/molten_sky.png")
    moltenRocks = loadImg("drawable-nodpi/molten_rocks.png")
    moltenLavaAnim = loadImg("drawable-nodpi/molten_lava_anim.png")
    moltenProps = loadImg("drawable-nodpi/molten_props.png")
    moltenGeyserAnim = loadImg("drawable-nodpi/molten_geyser_anim.png")
    moltenPlatforms = loadImg("drawable-nodpi/molten_platforms.png")
    orbitSky = loadImg("drawable-nodpi/orbit_sky.png")
    iceTiles = loadImg("drawable-nodpi/ice_tiles.png")
    iceSky = loadImg("drawable-nodpi/ice_sky.png")
    iceRocks = loadImg("drawable-nodpi/ice_rocks.png")
    iceProps = loadImg("drawable-nodpi/ice_props.png")
    iceSnowPuff = loadImg("drawable-nodpi/ice_snow_puff.png")
    thoughtBubble = loadImg("drawable-nodpi/thought_bubble.png")

    actionButton.addEventListener("click", { _: Event -> act() })
    continueButton.addEventListener("click", { _: Event -> game.continueFromVoid() })
    canvas.addEventListener("pointerdown", { _: Event ->
        canvas.focus()
        act()
    })
    window.addEventListener("keydown", { event: Event -> onKeyDown(event as KeyboardEvent) })
    window.addEventListener("keyup", { event: Event ->
        val key = event as KeyboardEvent
        if (key.key == " " || key.code == "Space") game.releaseSpace()
        if (isLeft(key)) leftHeld = false
        if (isRight(key)) rightHeld = false
        updateDirection()
    })
    window.addEventListener("blur", { _: Event ->
        leftHeld = false
        rightHeld = false
        updateDirection()
    })
    window.addEventListener("pointerup", { _: Event -> game.releaseSpace() })
    document.addEventListener("visibilitychange", { _: Event -> previousFrame = null })
    game.setSoulRespawnEnabled(true)
    spriteSheet.onload = { _: Event -> render() }

    render()
    window.requestAnimationFrame(::frame)
}

private fun loadImg(src: String): HTMLImageElement =
    (document.createElement("img") as HTMLImageElement).also { it.src = src }

private fun act() {
    if (game.getPhase() == GameModel.Phase.RESULTS) {
        saveRunToLeaderboard(game.getInitials(), game.getScore(), game.getRunTimeSeconds())
    }
    game.pressSpace()
    render()
}

private fun onKeyDown(event: KeyboardEvent) {
    if (event.repeat) return
    when {
        isLeft(event) && game.getPhase() != GameModel.Phase.RESULTS -> {
            event.preventDefault()
            leftHeld = true
            updateDirection()
        }
        isRight(event) && game.getPhase() != GameModel.Phase.RESULTS -> {
            event.preventDefault()
            rightHeld = true
            updateDirection()
        }
        event.key == " " || event.code == "Space" -> {
            event.preventDefault()
            act()
        }
        event.key == "Enter" && game.getPhase() == GameModel.Phase.WHITE_VOID -> {
            event.preventDefault()
            game.continueFromVoid()
            render()
        }
        game.getPhase() == GameModel.Phase.RESULTS && event.key == "Backspace" -> {
            event.preventDefault()
            game.deleteInitial()
            render()
        }
        game.getPhase() == GameModel.Phase.RESULTS && event.key.length == 1 && event.key[0].isLetterOrDigit() -> {
            game.enterInitial(event.key[0])
            render()
        }
    }
}

private fun frame(timestamp: Double) {
    if (document.asDynamic().visibilityState == "visible") {
        val last = previousFrame
        previousFrame = timestamp
        if (last != null) {
            val delta = ((timestamp - last) / 1000.0).coerceIn(0.0, 0.05)
            presentationTime += delta
            bubbleOpenElapsed += delta
            if (doubleJumpRingElapsed.isFinite()) doubleJumpRingElapsed += delta
            game.advance(delta)
            val nowAirborne = game.isAirborne()
            if (!wasAirborne && nowAirborne) playTone(260.0, 520.0, 0.11, "sine", 0.07)
            if (wasAirborne && !nowAirborne) playTone(140.0, 65.0, 0.08, "triangle", 0.06)
            val nowAirJumps = game.getAirJumpsRemaining()
            if (nowAirborne && nowAirJumps < lastAirJumps) {
                playTone(420.0, 880.0, 0.13, "sine", 0.08)
                doubleJumpRingElapsed = 0.0
                doubleJumpRingX = WIDTH * game.getScreenX()
                doubleJumpRingY = GROUND_Y - game.getJumpHeight() * 100.0
            }
            lastAirJumps = nowAirJumps
            val nowCp = game.isCheckpointReached()
            if (!wasCheckpointReached && nowCp) {
                playTone(520.0, 780.0, 0.18, "triangle", 0.09)
            }
            wasCheckpointReached = nowCp
            moltenCheckpointGlow = if (game.getPhase() == GameModel.Phase.MOLTEN_ERA && nowCp) {
                (moltenCheckpointGlow + delta * 0.85).coerceAtMost(1.0)
            } else if (!nowCp) {
                0.0
            } else {
                moltenCheckpointGlow
            }
            wasAirborne = nowAirborne
            val nowScore = game.getScore()
            if (nowScore > lastScore) playTone(580.0, 1040.0, 0.18, "sine", 0.09)
            lastScore = nowScore
            val nowLives = game.getLives()
            if (nowLives < lastLives) playTone(220.0, 72.0, 0.24, "sawtooth", 0.09)
            lastLives = nowLives
            val nowPhase = game.getPhase()
            if (nowPhase != lastPhase && nowPhase == GameModel.Phase.FALLING) {
                playTone(180.0, 760.0, 0.45, "triangle", 0.10)
            }
            lastPhase = nowPhase
        }
        render()
    } else {
        previousFrame = null
    }
    window.requestAnimationFrame(::frame)
}

private fun render() {
    val shake = game.getScreenShake()
    context.save()
    if (shake > 0.01) {
        val amp = shake * shake * 9.0
        context.translate(sin(presentationTime * 58.0) * amp, kotlin.math.cos(presentationTime * 73.0) * amp * 0.7)
    }
    val soul = game.isSoulMode()
    val collapse = game.getSoulCollapseProgress()
    if (soul) {
        val bright = (0.62 - collapse * 0.28).coerceIn(0.28, 0.62)
        context.asDynamic().filter = "grayscale(100%) contrast(1.08) brightness($bright)"
        val jitter = collapse * collapse * 6.5
        context.translate(sin(presentationTime * 42.0) * jitter, kotlin.math.cos(presentationTime * 37.0) * jitter)
        // World tilts and sinks away into the void as it collapses!
        context.translate(WIDTH * 0.5, HEIGHT * 0.5)
        context.rotate(sin(presentationTime * 2.1) * 0.015 * collapse + collapse * 0.035)
        context.scale(1.0 - collapse * 0.06, 1.0 - collapse * 0.06)
        context.translate(-WIDTH * 0.5, -HEIGHT * 0.5 + collapse * collapse * 52.0)
    }
    drawWorld()
    drawCheckpointBeacon()
    drawDoubleJumpRing()
    drawPickupBurst()
    if (soul) {
        context.asDynamic().filter = "none"
        // Reset transform to draw crisp screen-space fracture cracks, tumbling debris, and countdown bar.
        context.restore()
        context.save()

        // 1. Tumbling rock/void debris chunks falling away from the collapsing world
        val debrisCount = (4 + (collapse * 22.0).toInt()).coerceAtMost(26)
        for (i in 0 until debrisCount) {
            val h1 = ((i * 2654435761L) xor 19L).toInt() and 0x7fffffff
            val h2 = ((i * 1597334677L) xor 47L).toInt() and 0x7fffffff
            val baseX = (h1 % WIDTH.toInt()).toDouble()
            val fallSpeed = 90.0 + (h2 % 180)
            val life = (presentationTime * (fallSpeed / 280.0) + (i * 0.17)) % 1.0
            val dy = -20.0 + life * (HEIGHT + 60.0)
            val sz = 8.0 + (h1 % 16) * (0.5 + collapse)
            context.save()
            context.translate(baseX + sin(presentationTime * 3.0 + i) * 12.0, dy)
            context.rotate(presentationTime * (1.2 + (i % 4) * 0.5) + i)
            context.fillStyle = "rgba(18,20,28,${0.45 + collapse * 0.45})"
            context.fillRect(-sz / 2.0, -sz / 2.0, sz, sz * 0.72)
            context.strokeStyle = "rgba(220,232,255,${0.25 * (1.0 - life)})"
            context.lineWidth = 1.2
            context.strokeRect(-sz / 2.0, -sz / 2.0, sz, sz * 0.72)
            context.restore()
        }

        // 2. Jagged fracture cracks spreading inward from the top & side borders
        val crackReach = 45.0 + collapse * 320.0
        context.strokeStyle = "rgba(6,8,14,${0.65 + collapse * 0.35})"
        context.lineWidth = 2.0 + collapse * 8.0
        for (c in 0 until 7) {
            val startX = 70.0 + c * 136.0
            context.beginPath()
            context.moveTo(startX, 0.0)
            context.lineTo(startX + (if (c % 2 == 0) 24.0 else -24.0), crackReach * 0.38)
            context.lineTo(startX + (if (c % 2 == 0) -14.0 else 18.0), crackReach * 0.72)
            context.lineTo(startX + (if (c % 2 == 0) 12.0 else -12.0), crackReach)
            context.stroke()
        }

        // 3. Closing dark collapse vignette pressing in from the screen edges
        val innerR = (480.0 * (1.0 - collapse * 0.72)).coerceAtLeast(90.0)
        val vig = context.createRadialGradient(WIDTH * 0.5, HEIGHT * 0.5, innerR * 0.45, WIDTH * 0.5, HEIGHT * 0.5, innerR + 180.0)
        vig.addColorStop(0.0, "rgba(0,0,0,0.0)")
        vig.addColorStop(1.0, "rgba(6,6,12,${0.55 + collapse * 0.42})")
        context.fillStyle = vig
        context.fillRect(0.0, 0.0, WIDTH, HEIGHT)

        // 4. Compact collapse countdown bar
        context.fillStyle = "rgba(12,12,20,0.86)"
        context.fillRect(320.0, 92.0, 320.0, 30.0)
        context.fillStyle = if (collapse > 0.72) "#ef4444" else "#e2e8f0"
        context.fillRect(326.0, 98.0, 308.0 * (1.0 - collapse), 18.0)
        context.asDynamic().textAlign = "center"
        context.font = "800 11px system-ui, sans-serif"
        context.fillStyle = "#0b0f19"
        context.fillText("REACH THE CHECKPOINT!", 480.0, 111.0)
    }
    context.restore()
    drawHud()
    updateControls()
}

private fun drawCheckpointBeacon() {
    val cpX = game.getCheckpointLevelX()
    if (cpX < 0.0) return
    val sx = levelPx(cpX)
    if (sx < -80.0 || sx > WIDTH + 80.0) return

    if (game.getPhase() == GameModel.Phase.MOLTEN_ERA) {
        val base = GROUND_Y + 26.0
        val unlitH = 118.0
        val litH = 148.0
        val g = moltenCheckpointGlow.coerceIn(0.0, 1.0)
        // Always draw the unlit stone brazier, then slowly fade the lit molten brazier & flame halo in as Inky passes!
        context.globalAlpha = 1.0
        drawProp(MoltenProps.BRAZIER_UNLIT, sx, base, unlitH)
        if (g > 0.01 && moltenProps.complete && moltenProps.naturalWidth > 0) {
            val s = MoltenProps.BRAZIER_LIT
            val dstW = litH * (s.width.toDouble() / s.height.toDouble())
            val bodySrcH = s.height * 0.74
            val flameSrcH = s.height * 0.26
            val bodyDstH = litH * 0.74
            val flameDstH = litH * 0.26

            // Solid lit stone pillar stays firmly planted.
            context.globalAlpha = g
            context.drawImage(
                moltenProps,
                s.x.toDouble(), (s.y + flameSrcH), s.width.toDouble(), bodySrcH,
                sx - dstW / 2.0, base - bodyDstH, dstW, bodyDstH,
            )

            // Flame dances independently with organic stretch, sway, and vertical flicker.
            val t = presentationTime * 9.0
            val flameScaleX = 0.90 + 0.14 * sin(t * 1.4)
            val flameScaleY = 0.88 + 0.20 * sin(t * 2.1 + 0.8)
            val flameSway = sin(t * 1.7) * 0.08
            val flameBob = sin(t * 2.6) * 2.5
            val fyPivot = base - bodyDstH + 6.0
            context.save()
            context.translate(sx, fyPivot + flameBob)
            context.rotate(flameSway)
            context.scale(flameScaleX, flameScaleY)
            context.drawImage(
                moltenProps,
                s.x.toDouble(), s.y.toDouble(), s.width.toDouble(), flameSrcH,
                -dstW / 2.0, -flameDstH, dstW, flameDstH,
            )
            context.restore()

            val flicker = 0.8 + 0.2 * sin(t)
            val fy = base - litH * 0.85
            val haloR = 52.0 * g * flicker
            val halo = context.createRadialGradient(sx, fy, 2.0, sx, fy, haloR)
            halo.addColorStop(0.0, "rgba(255,205,90,${0.48 * g})")
            halo.addColorStop(0.5, "rgba(255,128,28,${0.22 * g})")
            halo.addColorStop(1.0, "rgba(255,90,10,0.0)")
            context.fillStyle = halo
            context.beginPath()
            context.arc(sx, fy, haloR, 0.0, PI * 2.0)
            context.fill()
            for (k in 0 until 5) {
                val life = (presentationTime * 1.4 + k * 0.2) % 1.0
                val px = sx + sin(life * 6.0 + k * 2.0) * 8.0
                val py = fy - life * 54.0
                context.fillStyle = "rgba(255,205,100,${(1.0 - life) * g})"
                context.beginPath()
                context.arc(px, py, 2.2, 0.0, PI * 2.0)
                context.fill()
            }
            context.globalAlpha = 1.0
        }
        return
    }

    val active = game.isCheckpointReached()
    val poleTop = GROUND_Y - 76.0
    context.strokeStyle = if (active) "#a8f8ff" else "#64748b"
    context.lineWidth = 4.0
    context.beginPath()
    context.moveTo(sx, GROUND_Y + 4.0)
    context.lineTo(sx, poleTop)
    context.stroke()
    if (active) {
        val glow = context.createRadialGradient(sx, poleTop, 2.0, sx, poleTop, 30.0)
        glow.addColorStop(0.0, "rgba(130,245,255,0.65)")
        glow.addColorStop(1.0, "rgba(130,245,255,0.0)")
        context.fillStyle = glow
        context.beginPath()
        context.arc(sx, poleTop, 30.0, 0.0, PI * 2.0)
        context.fill()
    }
    context.fillStyle = if (active) "#7ef4ff" else "#94a3b8"
    context.beginPath()
    context.arc(sx, poleTop, 7.0, 0.0, PI * 2.0)
    context.fill()
}

private fun drawDoubleJumpRing() {
    if (!doubleJumpRingElapsed.isFinite() || doubleJumpRingElapsed >= 0.32) return
    val p = doubleJumpRingElapsed / 0.32
    val alpha = (1.0 - p).coerceIn(0.0, 1.0)
    context.strokeStyle = "rgba(220,248,255,${alpha * 0.85})"
    context.lineWidth = max(1.0, 3.5 * (1.0 - p))
    context.beginPath()
    context.ellipse(doubleJumpRingX, doubleJumpRingY, 16.0 + p * 34.0, 6.0 + p * 10.0, 0.0, 0.0, PI * 2.0)
    context.stroke()
}

private fun drawPickupBurst() {
    val p = game.getPickupBurstProgress()
    if (p < 0.0) return
    val levelX = game.getPickupBurstWorldX() - game.getPhaseStartDistance()
    val cx = levelPx(levelX)
    val cy = 370.0 - game.getPickupBurstHeight() * 100.0
    val alpha = (1.0 - p).coerceIn(0.0, 1.0)
    val rgb = if (game.getPhase() == GameModel.Phase.ICE_AGE) "150,240,255" else "255,198,92"
    context.strokeStyle = "rgba($rgb,$alpha)"
    context.lineWidth = max(1.0, 4.0 * (1.0 - p))
    context.beginPath()
    context.arc(cx, cy, 16.0 + p * 54.0, 0.0, PI * 2.0)
    context.stroke()
    context.fillStyle = "rgba($rgb,$alpha)"
    for (i in 0 until 8) {
        val ang = i * (PI * 2.0 / 8.0) + p * 0.6
        val px = cx + kotlin.math.cos(ang) * (10.0 + p * 64.0)
        val py = cy + sin(ang) * (10.0 + p * 64.0)
        val r = max(1.0, 3.5 * (1.0 - p))
        context.beginPath()
        context.arc(px, py, r, 0.0, PI * 2.0)
        context.fill()
    }
    val delta = game.getLastScoreDelta()
    if (delta > 0 && game.getPhase() == GameModel.Phase.ICE_AGE) {
        context.asDynamic().textAlign = "center"
        context.font = "900 18px system-ui, sans-serif"
        context.fillStyle = "rgba(255,232,128,$alpha)"
        context.fillText("+$delta", cx, cy - 18.0 - p * 36.0)
    }
}

private fun drawWorld() {
    context.clearRect(0.0, 0.0, WIDTH, HEIGHT)
    val phase = game.getPhase()
    val elapsed = game.getPhaseElapsed()
    val sky = when (phase) {
        GameModel.Phase.WHITE_VOID -> "#ffffff"
        GameModel.Phase.MOLTEN_ERA -> "#0e0a10"
        GameModel.Phase.FALLING, GameModel.Phase.ICE_AGE -> "#0a111e"
        GameModel.Phase.REVEAL, GameModel.Phase.RESULTS, GameModel.Phase.GAME_OVER -> "#081334"
    }
    context.fillStyle = sky
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)

    when (phase) {
        GameModel.Phase.WHITE_VOID -> {
            drawMoltenBackdrop(game.getMoltenReveal(), DoubleArray(0), Double.POSITIVE_INFINITY)
            drawVoidTriggers()
        }
        GameModel.Phase.MOLTEN_ERA -> {
            drawMoltenBackdrop(1.0, game.getChasmStarts(), game.getLavaRiverStart())
            drawMoltenPointHazards()
            drawMoltenClimbPlatforms()
            if (game.isMoltenGeyserActive()) {
                drawMoltenGeyser(levelPx(game.getLevelLength()), GROUND_Y, 1.0, true)
            }
        }
        GameModel.Phase.FALLING -> {
            drawFallingJourney()
        }
        GameModel.Phase.ICE_AGE -> {
            drawIceBackdrop()
            if (game.getSnowMountainHeight() > 0.0) {
                val sx = levelPx(0.0)
                if (sx > -220.0 && sx < WIDTH + 220.0) {
                    drawSnowMountain(sx, GROUND_Y + 4.0, game.getSnowMountainHeight())
                    val puff = game.getSnowPuffFrame()
                    if (puff >= 0) drawSnowPuff(sx, GROUND_Y + 10.0, 148.0, puff)
                }
            }
            drawIcePlatformsAndSprings()
            drawIceHazards()
            drawMemoryOrbs()
            drawExitFlag()
        }
        GameModel.Phase.REVEAL, GameModel.Phase.RESULTS, GameModel.Phase.GAME_OVER -> {
            drawStars()
            drawPlanets()
        }
    }

    if (phase != GameModel.Phase.REVEAL && phase != GameModel.Phase.RESULTS && phase != GameModel.Phase.GAME_OVER) {
        drawCharacter()
    }
    val hurt = game.getHurtFlash()
    if (hurt > 0.01) {
        context.fillStyle = "rgba(255,48,36,${hurt * 0.34})"
        context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    }
    if (phase == GameModel.Phase.RESULTS || phase == GameModel.Phase.GAME_OVER) drawEndCard()
    if (phase == GameModel.Phase.REVEAL) drawRevealTitle()
}

private fun drawSkyAndClouds(color: String) {
    val gradient = context.createLinearGradient(0.0, 0.0, 0.0, HEIGHT)
    gradient.addColorStop(0.0, color)
    gradient.addColorStop(1.0, "#e9f4f8")
    context.fillStyle = gradient
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    drawClouds()
}

private fun drawClouds() {
    context.fillStyle = "rgba(255,255,255,.72)"
    val drift = (presentationTime * 10.0) % (WIDTH + 220.0)
    for (index in 0..3) {
        val x = ((index * 255.0 + drift) % (WIDTH + 180.0)) - 100.0
        val y = 90.0 + (index % 2) * 55.0
        context.beginPath()
        context.ellipse(x, y, 52.0, 18.0, 0.0, 0.0, PI * 2.0)
        context.ellipse(x + 24.0, y - 10.0, 27.0, 23.0, 0.0, 0.0, PI * 2.0)
        context.ellipse(x + 48.0, y, 39.0, 15.0, 0.0, 0.0, PI * 2.0)
        context.fill()
    }
}

private fun drawHills(back: String, front: String) {
    context.fillStyle = back
    context.beginPath()
    context.moveTo(0.0, 385.0)
    context.lineTo(0.0, 270.0)
    context.lineTo(180.0, 215.0)
    context.lineTo(355.0, 335.0)
    context.lineTo(560.0, 205.0)
    context.lineTo(800.0, 320.0)
    context.lineTo(960.0, 250.0)
    context.lineTo(WIDTH, 430.0)
    context.closePath()
    context.fill()
    context.fillStyle = front
    context.beginPath()
    context.moveTo(0.0, 390.0)
    context.lineTo(190.0, 320.0)
    context.lineTo(370.0, 375.0)
    context.lineTo(610.0, 290.0)
    context.lineTo(810.0, 375.0)
    context.lineTo(WIDTH, 325.0)
    context.lineTo(WIDTH, 440.0)
    context.lineTo(0.0, 440.0)
    context.closePath()
    context.fill()
}

/**
 * Molten Era scenery: glowing volcanic cavern backdrop, stalactite cave frame, cavern props, and basalt ground.
 */
private fun drawMoltenBackdrop(reveal: Double, chasms: DoubleArray, riverStart: Double) {
    val sky = MoltenTileset.skyAlpha(reveal)
    val rocks = MoltenTileset.rocksAlpha(reveal)
    val ground = MoltenTileset.groundAlpha(reveal)
    val cameraPx = game.getCameraDistance() * 0.4 * WIDTH
    if (sky > 0.0) {
        context.globalAlpha = sky
        drawParallax(moltenSky, cameraPx * 0.12, 0.0)
    }
    if (rocks > 0.0) {
        context.globalAlpha = rocks
        drawParallax(moltenRocks, cameraPx * 0.40, 0.0)
    }
    if (chasms.isNotEmpty()) {
        context.globalAlpha = 1.0
        drawMoltenDecorations()
    }
    if (ground > 0.0) {
        context.globalAlpha = ground
        drawMoltenTiles(chasms, riverStart)
    }
    context.globalAlpha = 1.0
}

private fun drawFallingJourney() {
    val u = game.getFallingProgress()
    val altitude = game.getSkyAltitude()
    val worldDrop = altitude * 760.0
    val cameraPx = game.getCameraDistance() * 0.4 * WIDTH
    val iceGround = game.isFallingGroundIceAge()
    val ix = WIDTH * game.getScreenX()
    val iy = HEIGHT * game.getFallingCharacterYFraction()

    if (orbitSky.complete && orbitSky.naturalWidth > 0) {
        val winH = 425.0
        val maxSrcY = max(0.0, orbitSky.naturalHeight.toDouble() - winH)
        val srcY = (1.0 - altitude) * maxSrcY
        context.drawImage(orbitSky, 0.0, srcY, orbitSky.naturalWidth.toDouble(), winH, 0.0, 0.0, WIDTH, HEIGHT)
    } else {
        drawParallax(iceSky, cameraPx * 0.12, 0.0)
    }

    val starBoost = ((altitude - 0.25) / 0.75).coerceIn(0.0, 1.0)
    if (starBoost > 0.01) {
        for (i in 0 until 48) {
            val h1 = (i * 0x27d4eb2d) xor (i ushr 3)
            val h2 = (i * 0x165667b1) xor (h1 ushr 11)
            val sx = h1.mod(WIDTH.toInt()).toDouble()
            val sy = h2.mod(HEIGHT.toInt()).toDouble()
            val twinkle = 0.55 + 0.45 * sin(presentationTime * 3.2 + i * 1.7)
            context.globalAlpha = starBoost * twinkle * 0.9
            context.fillStyle = if (i % 3 == 0) "#b9e4ff" else "#ffffff"
            context.beginPath()
            context.arc(sx, sy, if (i % 7 == 0) 2.2 else 1.5, 0.0, PI * 2.0)
            context.fill()
        }
        context.globalAlpha = 1.0
    }

    if (!iceGround) {
        val moltenSkyAlpha = (1.0 - altitude * 2.1).coerceIn(0.0, 1.0)
        if (moltenSkyAlpha > 0.01) {
            context.globalAlpha = moltenSkyAlpha
            drawParallax(moltenSky, cameraPx * 0.12, 0.0)
            context.globalAlpha = 1.0
        }
        val moltenRocksAlpha = (1.0 - altitude * 3.6).coerceIn(0.0, 1.0)
        if (moltenRocksAlpha > 0.01) {
            context.globalAlpha = moltenRocksAlpha
            drawParallax(moltenRocks, cameraPx * 0.40, -worldDrop * 0.18)
            context.globalAlpha = 1.0
        }
        if (worldDrop < HEIGHT + 80.0) {
            context.save()
            context.translate(0.0, worldDrop)
            drawMoltenDecorations()
            drawMoltenTiles(game.getChasmStarts(), game.getLavaRiverStart())
            drawMoltenGeyser(ix, GROUND_Y, 1.4, true)
            context.restore()
        }
        if (u < 0.35) {
            context.globalAlpha = (1.0 - u / 0.35).coerceIn(0.0, 1.0)
            drawMoltenGeyser(ix, iy + 128.0, 0.95, false)
            context.globalAlpha = 1.0
        }
    } else {
        val iceSkyAlpha = ((0.72 - altitude) / 0.55).coerceIn(0.0, 1.0)
        if (iceSkyAlpha > 0.01) {
            context.globalAlpha = iceSkyAlpha
            drawParallax(iceSky, cameraPx * 0.12, altitude * 180.0)
            context.globalAlpha = 1.0
        }
        if (worldDrop < HEIGHT + 80.0) {
            context.save()
            context.translate(0.0, worldDrop)
            drawParallax(iceRocks, cameraPx * 0.38, -88.0)
            drawIceDecorations()
            drawIceTiles()
            if (game.getSnowMountainHeight() > 0.0) {
                drawSnowMountain(ix, GROUND_Y + 4.0, game.getSnowMountainHeight())
            }
            val puff = game.getSnowPuffFrame()
            if (puff >= 0) drawSnowPuff(ix, GROUND_Y + 8.0, 130.0, puff)
            context.restore()
        }
        if (game.isPlungingFromOrbit()) {
            // New fall sprite sheet includes its own speed streaks, so skip overlapping WATER_PLUME.
        }
    }

    if (u in 0.38..0.64) {
        if (u < 0.58) {
            context.globalAlpha = sin(((u - 0.38) / 0.20) * PI).coerceIn(0.0, 1.0)
            drawIceProp(IceProps.NEWTON_EXCLAMATION, ix, iy - 82.0, 68.0)
            context.globalAlpha = 1.0
        }
        val appleT = (u - 0.38) / 0.26
        val appleX = ix + 48.0 + appleT * 14.0
        val appleY = if (appleT < 0.35) {
            -20.0 + (appleT / 0.35) * (iy - 26.0)
        } else {
            val s = (appleT - 0.35) / 0.65
            (iy - 46.0) + s * s * 320.0
        }
        context.save()
        context.translate(appleX, appleY - 20.0)
        context.rotate((appleT - 0.35) * 1.4)
        drawIceProp(IceProps.NEWTON_APPLE, 0.0, 22.0, 44.0)
        context.restore()
    }

    if (game.isPlungingFromOrbit() || game.isSnowPileBuilt()) {
        val snowH = game.getSnowMountainHeight()
        context.fillStyle = "rgba(12,26,48,0.82)"
        context.fillRect(318.0, 92.0, 324.0, 34.0)
        context.asDynamic().textAlign = "left"
        context.font = "700 11px system-ui, sans-serif"
        context.fillStyle = "#ffffff"
        context.fillText(if (snowH > 0.0) "SNOW MOUNTAIN" else "NO SNOW YET!", 336.0, 113.0)
        drawFrostedBar(456.0, 96.0, 172.0, 26.0, snowH)
        if (worldDrop > 225.0 && snowH > 0.0) {
            drawSnowMountain(ix, 538.0, snowH * 0.62)
            val puff = game.getSnowPuffFrame()
            if (puff >= 0) drawSnowPuff(ix, 538.0, 96.0, puff)
        }
    }
}

private fun drawIceBackdrop() {
    val cameraPx = game.getCameraDistance() * 0.4 * WIDTH
    drawParallax(iceSky, cameraPx * 0.12, 0.0)
    drawParallax(iceRocks, cameraPx * 0.38, -88.0)
    drawIceDecorations()
    drawIceTiles()
}

private fun drawIceProp(sprite: IceProps.Sprite, centerX: Double, bottomY: Double, dstHeight: Double) {
    if (!iceProps.complete || iceProps.naturalWidth == 0) return
    val dstWidth = dstHeight * (sprite.width.toDouble() / sprite.height.toDouble())
    context.drawImage(
        iceProps,
        sprite.x.toDouble(),
        sprite.y.toDouble(),
        sprite.width.toDouble(),
        sprite.height.toDouble(),
        centerX - dstWidth / 2.0,
        bottomY - dstHeight,
        dstWidth,
        dstHeight,
    )
}

private fun drawSnowPuff(centerX: Double, bottomY: Double, dstHeight: Double, frame: Int) {
    if (frame !in 0 until IceProps.SNOW_PUFF_FRAMES || !iceSnowPuff.complete || iceSnowPuff.naturalWidth == 0) return
    val fw = IceProps.SNOW_PUFF_WIDTH.toDouble()
    val fh = IceProps.SNOW_PUFF_HEIGHT.toDouble()
    val dstWidth = dstHeight * (fw / fh)
    context.drawImage(iceSnowPuff, frame * fw, 0.0, fw, fh, centerX - dstWidth / 2.0, bottomY - dstHeight, dstWidth, dstHeight)
}

private fun drawFrostedBar(x: Double, y: Double, width: Double, height: Double, progress: Double) {
    val clamped = progress.coerceIn(0.0, 1.0)
    if (iceProps.complete && iceProps.naturalWidth > 0) {
        val bar = IceProps.UI_FROST_BAR
        context.drawImage(iceProps, bar.x.toDouble(), bar.y.toDouble(), bar.width.toDouble(), bar.height.toDouble(), x, y, width, height)
    }
    val slotX = x + width * 0.088
    val slotY = y + height * 0.40
    val slotW = width * 0.835
    val slotH = max(6.0, height * 0.39)
    context.fillStyle = "#1c3150"
    context.fillRect(slotX, slotY, slotW, slotH)
    if (clamped > 0.0) {
        val grad = context.createLinearGradient(slotX, slotY, slotX, slotY + slotH)
        grad.addColorStop(0.0, "#a2f8ff")
        grad.addColorStop(1.0, "#36baeb")
        context.fillStyle = grad
        context.fillRect(slotX, slotY, max(4.0, slotW * clamped), slotH)
    }
}

private fun drawIceDecorations() {
    for (decor in IceProps.DECORATIONS) {
        val cx = levelPx(decor.levelX)
        if (cx < -150.0 || cx > WIDTH + 150.0) continue
        drawIceProp(decor.sprite, cx, GROUND_Y + 10.0, decor.heightPx)
    }
}

private fun drawIcePlatformsAndSprings() {
    for (springX in IceProps.SPRING_POSITIONS) {
        val px = levelPx(springX)
        if (px > -80.0 && px < WIDTH + 80.0) {
            drawIceProp(IceProps.ICE_SPRING, px, GROUND_Y + 8.0, 66.0)
        }
    }
    if (!iceProps.complete || iceProps.naturalWidth == 0) return
    for (platform in IceProps.PLATFORMS) {
        val leftPx = levelPx(platform.startX)
        val rightPx = levelPx(platform.endX)
        if (rightPx < -100.0 || leftPx > WIDTH + 100.0) continue
        val topY = GROUND_Y + 2.0 - platform.jumpHeight * 100.0
        val w = max(80.0, rightPx - leftPx + 24.0)
        val s = platform.sprite
        val h = minOf(68.0, w * (s.height.toDouble() / s.width.toDouble()))
        val cx = (leftPx + rightPx) * 0.5
        context.drawImage(iceProps, s.x.toDouble(), s.y.toDouble(), s.width.toDouble(), s.height.toDouble(), cx - w / 2.0, topY, w, h)
    }
}

private fun drawIceTiles() {
    if (!iceTiles.complete || iceTiles.naturalWidth == 0) {
        drawGround("#233e63")
        return
    }
    val size = WIDTH / MoltenTileset.TILES_PER_SCREEN
    val scrollTiles = MoltenTileset.scrollTiles(game.getCameraDistance())
    val firstColumn = kotlin.math.floor(scrollTiles).toInt()
    val offset = (scrollTiles - firstColumn) * size
    val sw = IceTileset.sourceWidth().toDouble()
    var row = 0
    while (GROUND_Y + row * size < HEIGHT) {
        var column = -1
        while (column * size - offset < WIDTH + size) {
            val index = IceTileset.tileIndex(firstColumn + column, row)
            context.drawImage(
                iceTiles,
                IceTileset.sourceX(index).toDouble(),
                IceTileset.sourceY(index).toDouble(),
                sw,
                IceTileset.sourceHeight(index).toDouble(),
                column * size - offset,
                GROUND_Y + row * size,
                size + 0.5,
                size + 0.5,
            )
            column++
        }
        row++
    }
}

private fun drawParallax(image: HTMLImageElement, scroll: Double, yOffset: Double) {
    if (!image.complete || image.naturalWidth == 0) return
    val tileIndex = kotlin.math.floor(scroll / WIDTH).toInt()
    val offset = kotlin.math.round(scroll - tileIndex * WIDTH)
    for (k in 0..1) {
        val dx = k * WIDTH - offset
        context.drawImage(image, dx, yOffset, WIDTH, HEIGHT)
    }
}

private fun drawProp(sprite: MoltenProps.Sprite, centerX: Double, bottomY: Double, dstHeight: Double) {
    if (!moltenProps.complete || moltenProps.naturalWidth == 0) return
    val dstWidth = dstHeight * (sprite.width.toDouble() / sprite.height.toDouble())
    context.drawImage(
        moltenProps,
        sprite.x.toDouble(),
        sprite.y.toDouble(),
        sprite.width.toDouble(),
        sprite.height.toDouble(),
        centerX - dstWidth / 2.0,
        bottomY - dstHeight,
        dstWidth,
        dstHeight,
    )
}

private fun drawCeilingProp(sprite: MoltenProps.Sprite, centerX: Double, topY: Double, dstHeight: Double) {
    if (!moltenProps.complete || moltenProps.naturalWidth == 0) return
    val dstWidth = dstHeight * (sprite.width.toDouble() / sprite.height.toDouble())
    context.drawImage(
        moltenProps,
        sprite.x.toDouble(),
        sprite.y.toDouble(),
        sprite.width.toDouble(),
        sprite.height.toDouble(),
        centerX - dstWidth / 2.0,
        topY,
        dstWidth,
        dstHeight,
    )
}

private fun drawMoltenDecorations() {
    if (!moltenProps.complete || moltenProps.naturalWidth == 0) return
    for (decor in MoltenProps.DECORATIONS) {
        val cx = levelPx(decor.levelX)
        if (cx < -140.0 || cx > WIDTH + 140.0) continue
        val h = decor.heightPx
        val s = decor.sprite
        val sink = if (s == MoltenProps.BRAZIER_UNLIT || s == MoltenProps.BRAZIER_LIT) 16.0 else 6.0
        if (s == MoltenProps.LAVA_FALL) {
            context.globalAlpha = 0.85
            val w = h * (s.width.toDouble() / s.height.toDouble())
            val splashTop = GROUND_Y + 10.0 - h
            context.drawImage(moltenProps, s.x.toDouble(), (s.y + 22).toDouble(), s.width.toDouble(), 20.0, cx - w / 2.0, 0.0, w, splashTop + 32.0)
            drawProp(s, cx, GROUND_Y + 10.0, h)
            context.globalAlpha = 1.0
        } else if (s == MoltenProps.BRAZIER_LIT) {
            drawProp(s, cx, GROUND_Y + 10.0 + sink, h)
            val t = presentationTime * 9.0 + decor.levelX * 7.0
            val f = 0.75 + 0.15 * sin(t) + 0.10 * sin(t * 2.3 + 1.1)
            val fy = GROUND_Y + 10.0 + sink - h * 0.86
            val haloR = 46.0 * f
            val halo = context.createRadialGradient(cx, fy, 2.0, cx, fy, haloR)
            halo.addColorStop(0.0, "rgba(255,190,70,${0.36 * f})")
            halo.addColorStop(0.45, "rgba(255,120,24,${0.18 * f})")
            halo.addColorStop(1.0, "rgba(255,90,10,0.0)")
            context.fillStyle = halo
            context.beginPath()
            context.arc(cx, fy, haloR, 0.0, PI * 2.0)
            context.fill()
            for (k in 0 until 4) {
                val life = (presentationTime * 1.6 + k * 0.25 + decor.levelX) % 1.0
                val sx = cx + sin(life * 6.0 + k * 2.0) * 7.0
                val sy = fy - life * 46.0
                context.fillStyle = "rgba(255,195,90,${(1.0 - life) * 0.9})"
                context.beginPath()
                context.arc(sx, sy, 2.0, 0.0, PI * 2.0)
                context.fill()
            }
        } else if (s == MoltenProps.MINI_VOLCANO && moltenProps.complete && moltenProps.naturalWidth > 0) {
            val baseSrcH = s.height * 0.48
            val smokeSrcH = s.height * 0.52
            val dstW = h * (s.width.toDouble() / s.height.toDouble())
            val baseDstH = h * 0.48
            val smokeDstH = h * 0.52
            val bottomY = GROUND_Y + 10.0 + sink
            // Solid volcanic cone stays planted.
            context.drawImage(
                moltenProps,
                s.x.toDouble(), s.y + smokeSrcH, s.width.toDouble(), baseSrcH,
                cx - dstW / 2.0, bottomY - baseDstH, dstW, baseDstH,
            )
            // Baked smoke plume drifts & breathes smoothly above the crater.
            val t = presentationTime * 3.2 + decor.levelX * 2.0
            context.save()
            context.translate(cx + sin(t) * 3.5, bottomY - baseDstH + 4.0 + sin(t * 1.5) * 2.5)
            context.scale(0.95 + 0.08 * sin(t * 1.3), 0.94 + 0.12 * sin(t * 1.9 + 0.6))
            context.rotate(sin(t * 1.1) * 0.05)
            context.drawImage(
                moltenProps,
                s.x.toDouble(), s.y.toDouble(), s.width.toDouble(), smokeSrcH,
                -dstW / 2.0, -smokeDstH, dstW, smokeDstH,
            )
            context.restore()
            val craterX = cx - h * 0.06
            val craterY = bottomY - h * 0.52
            for (k in 0 until 6) {
                val life = (presentationTime * 0.32 + k / 6.0 + decor.levelX * 0.13) % 1.0
                val px = craterX + life * 26.0 + sin(life * 5.0 + k) * 6.0
                val py = craterY - life * 92.0
                val r = 10.0 + life * 24.0
                val smoke = context.createRadialGradient(px, py, 1.0, px, py, r)
                smoke.addColorStop(0.0, "rgba(160,148,148,${0.32 * sin(life * PI)})")
                smoke.addColorStop(1.0, "rgba(120,110,110,0.0)")
                context.fillStyle = smoke
                context.beginPath()
                context.arc(px, py, r, 0.0, PI * 2.0)
                context.fill()
            }
        } else {
            drawProp(s, cx, GROUND_Y + 10.0 + sink, h)
        }
    }
}

private fun drawMoltenClimbPlatforms() {
    if (!moltenPlatforms.complete || moltenPlatforms.naturalWidth == 0) return
    val srcRects = arrayOf(
        intArrayOf(42, 236, 145, 148),
        intArrayOf(224, 236, 239, 148),
        intArrayOf(496, 236, 302, 148),
        intArrayOf(834, 236, 140, 148),
    )
    MoltenProps.PLATFORMS.forEachIndexed { i, p ->
        val leftPx = levelPx(p.startX)
        val rightPx = levelPx(p.endX)
        if (rightPx < -120.0 || leftPx > WIDTH + 120.0) return@forEachIndexed
        val cx = (leftPx + rightPx) * 0.5
        val w = max(108.0, rightPx - leftPx + 32.0)
        val sr = srcRects[i % srcRects.size]
        val h = minOf(82.0, w * (sr[3].toDouble() / sr[2].toDouble()))
        val bob = if (i in 1..4) sin(presentationTime * 2.1 + i * 1.3) * 5.0 else 0.0
        val topY = GROUND_Y + 2.0 - p.jumpHeight * 100.0 - 6.0 + bob
        val gr = w * 0.6
        val glow = context.createRadialGradient(cx, topY + h * 0.72, 4.0, cx, topY + h * 0.72, gr)
        glow.addColorStop(0.0, "rgba(255,118,28,0.28)")
        glow.addColorStop(1.0, "rgba(255,96,16,0.0)")
        context.fillStyle = glow
        context.beginPath()
        context.arc(cx, topY + h * 0.72, gr, 0.0, PI * 2.0)
        context.fill()
        context.drawImage(
            moltenPlatforms,
            sr[0].toDouble(), sr[1].toDouble(), sr[2].toDouble(), sr[3].toDouble(),
            cx - w / 2.0, topY, w, h,
        )
    }
    val mx = levelPx(MoltenProps.CLIMB_MEMORY_X)
    if (mx > -80.0 && mx < WIDTH + 80.0) {
        val t = presentationTime * 3.0
        val my = GROUND_Y + 2.0 - MoltenProps.CLIMB_MEMORY_HEIGHT * 100.0 - 34.0 + sin(t) * 5.0
        val glowR = 46.0 + 6.0 * sin(t * 1.7)
        val glow = context.createRadialGradient(mx, my, 4.0, mx, my, glowR)
        glow.addColorStop(0.0, "rgba(255,205,88,0.54)")
        glow.addColorStop(1.0, "rgba(255,140,32,0.0)")
        context.fillStyle = glow
        context.beginPath()
        context.arc(mx, my, glowR, 0.0, PI * 2.0)
        context.fill()
        context.save()
        context.translate(mx, my)
        context.rotate(sin(t * 0.9) * 0.08)
        val sc = 0.95 + 0.07 * sin(t * 2.1)
        context.scale(sc, sc)
        drawProp(MoltenProps.CRYSTAL_LARGE, 0.0, 32.0, 64.0)
        context.restore()
    }
}

private fun drawMoltenPointHazards() {
    val starts = game.getHazardStarts()
    for (i in starts.indices) {
        val kind = game.getMoltenHazardKind(i)
        if (kind == GameModel.MoltenHazardKind.LAVA_CHASM) continue
        val cx = levelPx(starts[i] + game.getHazardWidth(i) * 0.5)
        if (cx < -120.0 || cx > WIDTH + 120.0) continue
        if (kind == GameModel.MoltenHazardKind.ROCK_SPIKES) {
            drawCeilingProp(MoltenProps.STALACTITE_TRIPLE, cx, 0.0, 88.0)
            drawProp(MoltenProps.SPIKE_TRIPLE, cx, GROUND_Y + 10.0, 74.0)
        } else if (kind == GameModel.MoltenHazardKind.LAVA_DRIP) {
            drawCeilingProp(MoltenProps.STALACTITE_SINGLE, cx, 0.0, 86.0)
            val p = MoltenProps.dripProgress(presentationTime, i)
            val dropBottom = 108.0 + p * p * (GROUND_Y + 4.0 - 108.0)
            drawProp(MoltenProps.LAVA_DRIP, cx, dropBottom, 64.0)
            val splashPulse = if (p > 0.85 || p < 0.15) 1.18 else 0.96 + 0.05 * sin(presentationTime * 8.0 + i)
            context.save()
            context.translate(cx, GROUND_Y + 11.0)
            context.scale(splashPulse, 0.92 + 0.22 * (splashPulse - 0.96))
            drawProp(MoltenProps.LAVA_SPLASH, 0.0, 0.0, 46.0)
            context.restore()
        }
    }
}

private fun drawVoidTriggers() {
    val positions = game.getVoidTriggerPositions()
    for (index in positions.indices) {
        if (game.isVoidTriggerFound(index)) continue
        val x = levelPx(positions[index])
        if (x < -40.0 || x > WIDTH + 40.0) continue
        val y = GROUND_Y - 52.0 + sin(presentationTime * 2.6 + index * 1.4) * 6.0
        val pulse = 0.75 + 0.25 * sin(presentationTime * 3.8 + index * 1.1)
        context.fillStyle = "rgba(255,138,36,${0.38 * pulse})"
        context.beginPath()
        context.arc(x, y, 28.0 + 7.0 * pulse, 0.0, PI * 2.0)
        context.fill()

        context.strokeStyle = "rgba(255,192,82,${0.62 * pulse})"
        context.lineWidth = 2.0
        context.beginPath()
        context.arc(x, y, 20.0, 0.0, PI * 2.0)
        context.stroke()

        val crystal = MoltenProps.voidTriggerSprite(index)
        val h = if (index == 0) 52.0 else if (index == 1) 60.0 else 68.0
        if (moltenProps.complete && moltenProps.naturalWidth > 0) {
            drawProp(crystal, x, y + h / 2.0, h)
        } else {
            context.fillStyle = "#ff9a2e"
            context.beginPath()
            context.arc(x, y, 12.0, 0.0, PI * 2.0)
            context.fill()
        }
    }
}

private fun drawVolcanoes() {
    context.fillStyle = "#9b514d"
    for (x in listOf(70.0, 380.0, 730.0)) {
        context.beginPath()
        context.moveTo(x - 180.0, 430.0)
        context.lineTo(x, 155.0 + (x % 90.0))
        context.lineTo(x + 190.0, 430.0)
        context.closePath()
        context.fill()
    }
    context.fillStyle = "#ffce87"
    context.beginPath()
    context.moveTo(390.0, 222.0)
    context.lineTo(410.0, 222.0)
    context.lineTo(424.0, 248.0)
    context.lineTo(378.0, 248.0)
    context.closePath()
    context.fill()
}

private fun drawGround(color: String) {
    context.fillStyle = color
    context.fillRect(0.0, GROUND_Y, WIDTH, HEIGHT - GROUND_Y)
    context.fillStyle = "rgba(30,40,55,.18)"
    val cameraPx = game.getCameraDistance() * 0.4 * WIDTH
    for (index in 0..18) {
        val x = index * 83.0 - ((cameraPx % 83.0) + 83.0) % 83.0
        context.fillRect(x, GROUND_Y + 18.0 + index % 3 * 20.0, 34.0, 3.0)
    }
}

private fun drawMoltenTiles(chasms: DoubleArray, riverStart: Double) {
    if (!moltenTiles.complete || moltenTiles.naturalWidth == 0) {
        drawGround("#2a1d28")
        return
    }
    val size = WIDTH / MoltenTileset.TILES_PER_SCREEN
    val scrollTiles = MoltenTileset.scrollTiles(game.getCameraDistance())
    val firstColumn = kotlin.math.floor(scrollTiles).toInt()
    val offset = (scrollTiles - firstColumn) * size
    val phaseStart = game.getPhaseStartDistance()

    if (chasms.isNotEmpty() || riverStart.isFinite()) {
        var col = -1
        while (col * size - offset < WIDTH + size) {
            if (MoltenTileset.isGapColumn(firstColumn + col, phaseStart, chasms, GameModel.HAZARD_WIDTH, riverStart)) {
                val startCol = col
                while (col * size - offset < WIDTH + size * 2 &&
                    MoltenTileset.isGapColumn(firstColumn + col, phaseStart, chasms, GameModel.HAZARD_WIDTH, riverStart)
                ) {
                    col++
                }
                drawLavaChasm(startCol * size - offset - 8.0, (col - startCol) * size + 16.0, firstColumn + startCol)
            } else {
                col++
            }
        }
    }

    var row = 0
    while (GROUND_Y + row * size < HEIGHT) {
        var column = -1
        while (column * size - offset < WIDTH + size) {
            val index = MoltenTileset.tileIndex(firstColumn + column, row, phaseStart, chasms, riverStart)
            if (index >= 0) {
                val sx = MoltenTileset.sourceX(index).toDouble()
                val sy = MoltenTileset.sourceY(index).toDouble()
                val sw = MoltenTileset.sourceWidth(index).toDouble()
                val sh = MoltenTileset.sourceHeight(index).toDouble()
                context.drawImage(
                    moltenTiles,
                    sx,
                    sy,
                    sw,
                    sh,
                    column * size - offset,
                    GROUND_Y + row * size,
                    size + 0.5,
                    size + 0.5,
                )
            }
            column++
        }
        row++
    }
}

private fun drawLavaChasm(x: Double, width: Double, seedCol: Int) {
    val gx = x + width * 0.5
    val gy = GROUND_Y + 10.0
    val gr = max(width * 0.55, 80.0)
    val rad = context.createRadialGradient(gx, gy, 8.0, gx, gy, gr)
    rad.addColorStop(0.0, "rgba(255,112,24,0.34)")
    rad.addColorStop(0.65, "rgba(255,96,16,0.12)")
    rad.addColorStop(1.0, "rgba(255,80,10,0.0)")
    context.fillStyle = rad
    context.beginPath()
    context.arc(gx, gy, gr, 0.0, PI * 2.0)
    context.fill()

    val dstH = 152.0
    val dstY = GROUND_Y - 56.0
    if (moltenLavaAnim.complete && moltenLavaAnim.naturalWidth > 0) {
        val fw = MoltenProps.LAVA_ANIM_WIDTH.toDouble()
        val fh = MoltenProps.LAVA_ANIM_HEIGHT.toDouble()
        val segments = max(1, kotlin.math.round(width / 290.0).toInt())
        val segW = kotlin.math.ceil(width / segments)
        for (s in 0 until segments) {
            val frame = MoltenProps.lavaFrameIndex(presentationTime, seedCol + s * 2)
            val sx = (frame % MoltenProps.LAVA_ANIM_COLUMNS) * fw
            val sy = (frame / MoltenProps.LAVA_ANIM_COLUMNS) * fh
            val dx = x + s * segW
            val dw = if (s == segments - 1) (x + width - dx) else (segW + 14.0)
            context.drawImage(moltenLavaAnim, sx, sy, fw, fh, dx, dstY, dw, dstH)
        }
    }
    val fillTop = if (moltenLavaAnim.complete && moltenLavaAnim.naturalWidth > 0) dstY + dstH - 3.0 else GROUND_Y + 18.0
    val magma = context.createLinearGradient(0.0, fillTop, 0.0, HEIGHT)
    magma.addColorStop(0.0, "#c72701")
    magma.addColorStop(1.0, "#801303")
    context.fillStyle = magma
    context.fillRect(x, fillTop, width, HEIGHT - fillTop)
}

/** Canvas x of a level position, using the same mapping as Inky's sprite. */
private fun levelPx(levelX: Double): Double = WIDTH * game.levelToScreenX(levelX)

private fun drawMoltenGeyser(geyserX: Double, groundTop: Double, intensity: Double, showGroundFoam: Boolean) {
    if (geyserX < -100.0 || geyserX > WIDTH + 100.0 || intensity <= 0.0) return
    if (moltenGeyserAnim.complete && moltenGeyserAnim.naturalWidth > 0) {
        val frame = 8 + ((presentationTime * 10.0).toInt().mod(8))
        val sx = (frame % 4) * 200.0
        val sy = (frame / 4) * 200.0
        val size = 156.0 * intensity
        context.drawImage(moltenGeyserAnim, sx, sy, 200.0, 200.0, geyserX - size / 2.0, groundTop - size + 30.0, size, size)
    }
}

private fun drawIceHazards() {
    val starts = game.getHazardStarts()
    for (i in starts.indices) {
        val x = levelPx(starts[i] + GameModel.HAZARD_WIDTH / 2.0)
        if (x < -130.0 || x > WIDTH + 130.0) continue
        when (game.getIceHazardKind(i)) {
            GameModel.IceHazardKind.CRYSTAL_SPIKES -> drawIceProp(IceProps.ICE_CRYSTAL_SPIKES, x, GROUND_Y + 8.0, 78.0)
            GameModel.IceHazardKind.ROLLING_SNOWBALL -> {
                val sway = sin(presentationTime * 3.5 + i) * 10.0
                drawIceProp(IceProps.ANGRY_SNOWBALL, x + sway, GROUND_Y + 8.0, 74.0)
            }
            GameModel.IceHazardKind.ICICLE_CLUSTER -> {
                if (iceProps.complete && iceProps.naturalWidth > 0) {
                    val ic = IceProps.HANGING_ICICLES
                    val iw = 118.0 * (ic.width.toDouble() / ic.height.toDouble())
                    context.drawImage(iceProps, ic.x.toDouble(), ic.y.toDouble(), ic.width.toDouble(), ic.height.toDouble(), x - iw / 2.0, 0.0, iw, 118.0)
                }
                drawIceProp(IceProps.FROST_BOULDER, x, GROUND_Y + 8.0, 74.0)
            }
            GameModel.IceHazardKind.BLIZZARD_TORNADO -> {
                val sway = sin(presentationTime * 4.2 + i) * 12.0
                drawIceProp(IceProps.MINI_TORNADO, x + sway, GROUND_Y + 8.0, 94.0)
            }
            GameModel.IceHazardKind.SPIKE_WHEEL -> {
                context.save()
                context.translate(x, GROUND_Y - 30.0)
                context.rotate(-presentationTime * 3.4)
                drawIceProp(IceProps.SPIKE_WHEEL, 0.0, 42.0, 84.0)
                context.restore()
            }
        }
    }
}

private fun drawExitFlag() {
    val x = levelPx(game.getLevelLength())
    if (x < -80.0 || x > WIDTH + 80.0) return
    drawIceProp(IceProps.FINISH_FLAG, x + 14.0, GROUND_Y + 10.0, 138.0)
}

private fun drawMemoryOrbs() {
    val positions = game.getMemoryPositions()
    for (index in positions.indices) {
        val x = levelPx(positions[index])
        if (!game.isMemoryCollected(index) && x > -40.0 && x < WIDTH + 40.0) {
            val base = GROUND_Y - 38.0 - game.getMemoryOrbHeight(index) * 100.0 + sin(presentationTime * 2.6 + index) * 6.0
            context.fillStyle = "rgba(128,232,255,0.34)"
            context.beginPath()
            context.arc(x, base, 22.0, 0.0, PI * 2.0)
            context.fill()
            val orb = IceProps.memoryOrbSprite(index)
            val h = if (index % 2 == 0) 38.0 else 44.0
            drawIceProp(orb, x, base + h / 2.0, h)
        }
    }
}

private fun drawSnowMountain(x: Double, baseline: Double, scale: Double) {
    val s = scale.coerceIn(0.20, 1.0)
    if (!iceProps.complete || iceProps.naturalWidth == 0) return
    val sprite = IceProps.snowMountainSprite(s)
    val mainH = 48.0 + 74.0 * s
    val dstW = mainH * (sprite.width.toDouble() / sprite.height.toDouble()) * (0.94 + 0.22 * s)
    context.drawImage(
        iceProps,
        sprite.x.toDouble(),
        sprite.y.toDouble(),
        sprite.width.toDouble(),
        sprite.height.toDouble(),
        x - dstW / 2.0,
        baseline + 2.0 - mainH,
        dstW,
        mainH,
    )
}

private fun drawStars() {
    val bg = context.createRadialGradient(WIDTH * 0.5, 290.0, 40.0, WIDTH * 0.5, 290.0, 560.0)
    bg.addColorStop(0.0, "#142654")
    bg.addColorStop(0.55, "#0b1433")
    bg.addColorStop(1.0, "#050919")
    context.fillStyle = bg
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)

    for (i in 0 until 88) {
        val h1 = ((i * 2654435761L) xor (i.toLong() shl 7)).toInt() and 0x7fffffff
        val h2 = ((i * 1597334677L) xor (h1.toLong() shr 5)).toInt() and 0x7fffffff
        val x = (h1 % WIDTH.toInt()).toDouble()
        val y = (h2 % HEIGHT.toInt()).toDouble()
        val twinkle = 0.45 + 0.55 * sin(presentationTime * (1.8 + (i % 5) * 0.5) + i * 1.9)
        context.globalAlpha = twinkle * 0.9
        context.fillStyle = if (i % 4 == 0) "#bae6fd" else "#ffffff"
        context.beginPath()
        context.arc(x, y, if (i % 9 == 0) 2.2 else 1.2, 0.0, PI * 2.0)
        context.fill()
    }
    context.globalAlpha = 1.0
}

private fun drawPlanets() {
    val cx = 480.0
    val cy = 326.0
    val rx = 278.0
    val ry = 82.0

    // Soft dashed orbital track
    context.strokeStyle = "rgba(130,200,255,0.22)"
    context.lineWidth = 2.0
    context.beginPath()
    context.ellipse(cx, cy, rx, ry, 0.0, 0.0, PI * 2.0)
    context.stroke()

    val specs = listOf(
        Triple("MERCURY", "#b8b4aa", "#6e6a63"),
        Triple("VENUS", "#f5be78", "#b36c2f"),
        Triple("MARS", "#ef6c57", "#9a2c22"),
        Triple("JUPITER", "#e6b385", "#995c32"),
        Triple("SATURN", "#f2d896", "#ab863f"),
        Triple("URANUS", "#67e8f9", "#0e7490"),
        Triple("NEPTUNE", "#60a5fa", "#1e3a8a"),
        Triple("PLUTO", "#d8b4fe", "#6b21a8"),
    )
    val orbit = presentationTime * 0.16
    specs.forEachIndexed { i, (name, light, dark) ->
        val angle = -PI / 2.0 + orbit + i * (PI * 2.0 / specs.size)
        val px = cx + kotlin.math.cos(angle) * rx
        val py = cy + sin(angle) * ry
        val r = if (i == 2 || i == 3) 20.0 else 16.0
        drawCartoonPlanet(px, py, r, light, dark, name, isSaturn = (i == 4))
    }

    // Center hero planet: Earth (Cloud9 Member #3)
    val earthHalo = context.createRadialGradient(cx, cy, 34.0, cx, cy, 78.0)
    earthHalo.addColorStop(0.0, "rgba(72,190,255,0.45)")
    earthHalo.addColorStop(1.0, "rgba(40,120,255,0.0)")
    context.fillStyle = earthHalo
    context.beginPath()
    context.arc(cx, cy, 78.0, 0.0, PI * 2.0)
    context.fill()

    drawCartoonPlanet(cx, cy, 44.0, "#5cc8ff", "#1557a8", "EARTH", isSaturn = false)
    // Stylized cloud & land accents inside Earth
    context.fillStyle = "rgba(110,224,152,0.55)"
    context.beginPath()
    context.ellipse(cx - 12.0, cy + 4.0, 14.0, 8.0, -0.3, 0.0, PI * 2.0)
    context.fill()
    context.fillStyle = "rgba(255,255,255,0.55)"
    context.beginPath()
    context.ellipse(cx + 10.0, cy - 10.0, 12.0, 4.5, 0.2, 0.0, PI * 2.0)
    context.fill()
}

private fun drawCartoonPlanet(
    x: Double,
    y: Double,
    r: Double,
    lightColor: String,
    darkColor: String,
    label: String,
    isSaturn: Boolean,
) {
    val halo = context.createRadialGradient(x, y, r * 0.6, x, y, r * 1.55)
    halo.addColorStop(0.0, "rgba(255,255,255,0.16)")
    halo.addColorStop(1.0, "rgba(255,255,255,0.0)")
    context.fillStyle = halo
    context.beginPath()
    context.arc(x, y, r * 1.55, 0.0, PI * 2.0)
    context.fill()

    if (isSaturn) {
        context.strokeStyle = "rgba(246,216,142,0.85)"
        context.lineWidth = 4.0
        context.beginPath()
        context.ellipse(x, y, r * 1.65, r * 0.45, -0.22, 0.0, PI * 2.0)
        context.stroke()
    }

    val grad = context.createRadialGradient(x - r * 0.35, y - r * 0.35, r * 0.15, x, y, r)
    grad.addColorStop(0.0, lightColor)
    grad.addColorStop(1.0, darkColor)
    context.fillStyle = grad
    context.beginPath()
    context.arc(x, y, r, 0.0, PI * 2.0)
    context.fill()
    context.strokeStyle = "#0e1d3b"
    context.lineWidth = 2.6
    context.stroke()

    context.fillStyle = "rgba(255,255,255,0.42)"
    context.beginPath()
    context.ellipse(x - r * 0.32, y - r * 0.32, r * 0.24, r * 0.14, -0.45, 0.0, PI * 2.0)
    context.fill()

    context.asDynamic().textAlign = "center"
    context.font = "800 9px system-ui, sans-serif"
    context.fillStyle = "#e2e8f0"
    context.fillText(label, x, y + r + 12.0)
}

private fun drawCharacter() {
    val jumpHeight = game.getJumpHeight() * 100.0
    val sheet = CharacterAnimation.sheetFor(
        phase = game.getPhase(),
        airborne = game.isAirborne(),
        fallingProgress = game.getFallingProgress(),
        phaseElapsed = game.getPhaseElapsed(),
        didLandOnSnow = game.didLandOnSnow(),
        runSpeed = game.getRunSpeed(),
    )
    val frameIndex = CharacterAnimation.sheetFrameIndex(
        phase = game.getPhase(),
        airborne = game.isAirborne(),
        jumpProgress = game.getJumpProgress(),
        phaseElapsed = game.getPhaseElapsed(),
        presentationTimeSeconds = presentationTime,
        runSpeed = game.getRunSpeed(),
        walkCycleSeconds = game.getWalkCycleSeconds(),
        fallingProgress = game.getFallingProgress(),
        didLandOnSnow = game.didLandOnSnow(),
    )
    val isHurt = (game.isSoulMode() || game.getHurtFlash() > 0.05) && hurtBodyImage.complete && hurtBodyImage.naturalWidth > 0
    if (isHurt) {
        val sx = WIDTH * game.getScreenX()
        val sy = if (game.getPhase() == GameModel.Phase.FALLING) {
            HEIGHT * game.getFallingCharacterYFraction()
        } else {
            GROUND_Y + 8.0 - jumpHeight
        }
        val bob = if (game.isSoulMode()) sin(presentationTime * 3.0) * 8.0 + 18.0 else 0.0
        val dx = sx - 42.0
        val dy = sy - 86.0 - bob
        context.drawImage(hurtBodyImage, dx, dy, 84.0, 84.0)
        if (hurtEyesSheet.complete && hurtEyesSheet.naturalWidth > 0) {
            val ef = ((presentationTime * 9.0).toInt()).mod(16)
            val esx = (ef % 4) * 200.0
            val esy = (ef / 4) * 200.0
            context.drawImage(hurtEyesSheet, esx, esy, 200.0, 200.0, dx + 20.0, dy + 35.0, 48.0, 32.0)
        }
        return
    }
    val activeSheet = when (sheet) {
        CharacterAnimation.SpriteSheet.BASE -> spriteSheet
        CharacterAnimation.SpriteSheet.JUMP -> jumpSpriteSheet
        CharacterAnimation.SpriteSheet.FALL -> fallSpriteSheet
        CharacterAnimation.SpriteSheet.SNOW_LAND -> snowLandSpriteSheet
    }
    val renderFrame = frameIndex
    val x = WIDTH * game.getScreenX()
    val footY = if (game.getPhase() == GameModel.Phase.FALLING) {
        HEIGHT * game.getFallingCharacterYFraction()
    } else {
        GROUND_Y + 8.0 - jumpHeight
    }
    if (game.getPhase() == GameModel.Phase.WHITE_VOID && game.getMoltenReveal() < 0.95) {
        context.fillStyle = "rgba(90,115,148,${(1.0 - game.getMoltenReveal()) * 0.18})"
        context.beginPath()
        context.ellipse(x, GROUND_Y + 4.0, 26.0, 5.0, 0.0, 0.0, PI * 2.0)
        context.fill()
    }
    if (activeSheet.complete && activeSheet.naturalWidth > 0) {
        val sourceX = (renderFrame % CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
        val sourceY = (renderFrame / CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
        val squash = game.getLandingSquash() * 0.22
        val stretch = minOf(0.15, kotlin.math.abs(game.getVerticalVelocity()) * 0.04)
        val lean = if (game.isAirborne()) 0.0 else game.getRunSpeed() * 0.08
        context.save()
        context.translate(x, footY)
        context.rotate(lean)
        context.scale((1.0 + squash - stretch) * game.getFacing(), 1.0 - squash + stretch)
        context.drawImage(activeSheet, sourceX.toDouble(), sourceY.toDouble(), 160.0, 160.0, -56.0, -101.5, 112.0, 112.0)
        if (game.hasWaterHat()) {
            val hx = CharacterAnimation.headCrownRightFraction(frameIndex, sheet) * 112.0
            val hy = -CharacterAnimation.headCrownUpFraction(frameIndex, sheet) * 112.0 + 3.0
            drawWaterHatLocal(hx, hy)
        }
        context.restore()
    } else {
        context.fillStyle = "#168cf4"
        context.beginPath()
        context.arc(x, footY - 46.0, 42.0, 0.0, PI * 2.0)
        context.fill()
        if (game.hasWaterHat()) {
            drawWaterHatLocal(x, footY - 82.0)
        }
    }
}

private fun drawWaterHatLocal(cx: Double, crownY: Double) {
    val grad = context.createLinearGradient(cx, crownY - 18.0, cx, crownY + 5.0)
    grad.addColorStop(0.0, "rgba(232,253,255,0.96)")
    grad.addColorStop(1.0, "rgba(116,216,250,0.92)")
    context.fillStyle = grad
    context.strokeStyle = "rgba(20,40,72,0.88)"
    context.lineWidth = 2.4
    context.beginPath()
    context.arc(cx, crownY, 15.0, PI, PI * 2.0)
    context.fill()
    context.stroke()
    context.beginPath()
    context.ellipse(cx, crownY + 1.0, 26.0, 5.5, 0.0, 0.0, PI * 2.0)
    context.fill()
    context.stroke()
    context.fillStyle = "rgba(255,255,255,0.82)"
    context.beginPath()
    context.ellipse(cx - 5.0, crownY - 8.0, 4.5, 2.2, 0.0, 0.0, PI * 2.0)
    context.fill()
}

private fun drawHud() {
    context.fillStyle = "rgba(8,20,48,.76)"
    context.fillRect(18.0, 16.0, 924.0, 58.0)
    context.fillStyle = "#ffffff"
    context.font = "700 17px system-ui, sans-serif"
    context.asDynamic().textAlign = "left"
    context.fillText(phaseName(game.getPhase()), 36.0, 40.0)
    context.font = "13px system-ui, sans-serif"
    val timer = if (game.getPhase() == GameModel.Phase.WHITE_VOID) "SAFE PRACTICE · NO TIMER" else "TIME ${formatTime(game.getRunTimeSeconds())}"
    val combo = if (game.getComboCount() > 1) "    COMBO x${game.getComboCount().coerceAtMost(4)}" else ""
    context.fillText("$timer    MEMORY ${game.getMemoryPercent()}%    SCORE ${game.getScore()}$combo    LIVES ${game.getLives()}", 36.0, 59.0)
    drawFrostedBar(510.0, 29.0, 178.0, 26.0, game.getMemoryPercent() / 100.0)
    drawIceProp(IceProps.UI_CRYSTAL_HEART, 720.0, 54.0, 24.0)
    context.asDynamic().textAlign = "right"
    context.font = "700 16px system-ui, sans-serif"
    context.fillText("${game.getCollectedMemories()}/${GameModel.MEMORY_TOTAL} MEMORIES", 920.0, 46.0)

    if (game.getPhase() == GameModel.Phase.WHITE_VOID) {
        val promptAlpha = (1.0 - game.getMoltenReveal() * 1.08).coerceIn(0.0, 1.0)
        if (promptAlpha > 0.02) {
            context.globalAlpha = promptAlpha
            context.asDynamic().textAlign = "center"
            context.font = "700 18px system-ui, sans-serif"
            context.fillStyle = if (MoltenTileset.skyAlpha(game.getMoltenReveal()) > 0.35) "#dceafc" else "#47546b"
            context.fillText("LEVEL 1 · THE VOID · ←/→ EXPLORE · SPACE JUMP · ENTER SKIP", WIDTH / 2.0, 144.0)
            context.globalAlpha = 1.0
        }
    }

    val line = game.getNarration()
    val phase = game.getPhase()
    if (phase == GameModel.Phase.REVEAL) {
        context.fillStyle = "rgba(8,16,40,.84)"
        context.fillRect(190.0, 480.0, 580.0, 42.0)
        context.asDynamic().textAlign = "center"
        context.font = "600 16px system-ui, sans-serif"
        context.fillStyle = "#ffffff"
        context.fillText(line, WIDTH / 2.0, 507.0, 556.0)
    } else if (phase != GameModel.Phase.RESULTS && phase != GameModel.Phase.GAME_OVER) {
        if (line != lastBubbleText) {
            lastBubbleText = line
            bubbleOpenElapsed = 0.0
        }
        val bFrame = if (bubbleOpenElapsed < 0.55) {
            ((bubbleOpenElapsed / 0.55) * 12.0).toInt().coerceIn(0, 11)
        } else {
            11 + ((presentationTime * 3.0).toInt().mod(5))
        }
        val bsx = (bFrame % 4) * 200.0
        val bsy = (bFrame / 4) * 200.0
        val inkyX = WIDTH * game.getScreenX()
        val inkyTopY = if (phase == GameModel.Phase.FALLING) {
            HEIGHT * game.getFallingCharacterYFraction() - 78.0
        } else {
            GROUND_Y - game.getJumpHeight() * 100.0 - 78.0
        }
        val bw = 200.0
        val bh = 186.0
        val bx = (inkyX - 18.0).coerceIn(10.0, WIDTH - bw - 10.0)
        val by = (inkyTopY - bh + 20.0).coerceAtLeast(78.0)
        if (thoughtBubble.complete && thoughtBubble.naturalWidth > 0) {
            context.drawImage(thoughtBubble, bsx, bsy, 200.0, 200.0, bx, by, bw, bh)
        }
        if (bFrame >= 8) {
            context.asDynamic().textAlign = "center"
            context.font = "700 12px system-ui, sans-serif"
            context.fillStyle = "#13223e"
            val words = line.split(" ")
            val lines = mutableListOf<String>()
            var cur = ""
            for (w in words) {
                val cand = if (cur.isEmpty()) w else "$cur $w"
                if (context.measureText(cand).width <= bw * 0.60) {
                    cur = cand
                } else {
                    if (cur.isNotEmpty()) lines.add(cur)
                    cur = w
                }
            }
            if (cur.isNotEmpty()) lines.add(cur)
            val shown = lines.take(4)
            val lineH = 15.0
            val startY = by + bh * 0.44 - ((shown.size - 1) * lineH) / 2.0 + 4.0
            for (i in shown.indices) {
                context.fillText(shown[i], bx + bw * 0.51, startY + i * lineH)
            }
        }
    }
    if (line != lastAnnouncedStatus) {
        status.textContent = line
        status.hidden = true
        lastAnnouncedStatus = line
    }
}

private fun drawRevealTitle() {
    context.asDynamic().textAlign = "center"
    context.fillStyle = "#ffffff"
    context.font = "900 32px system-ui, sans-serif"
    context.fillText("CLOUD9", WIDTH / 2.0, 128.0)
    context.font = "700 18px system-ui, sans-serif"
    context.fillStyle = "#bae6fd"
    context.fillText("YOU ARE EARTH. MEMBER #3 OF CLOUD9.", WIDTH / 2.0, 160.0)
}

private fun drawEndCard() {
    val isGameOver = game.getPhase() == GameModel.Phase.GAME_OVER
    context.fillStyle = "rgba(4,10,28,.88)"
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    context.fillStyle = "rgba(12,22,48,.96)"
    context.strokeStyle = "rgba(120,180,255,.35)"
    context.lineWidth = 2.0
    context.fillRect(150.0, 108.0, 660.0, 326.0)
    context.strokeRect(150.0, 108.0, 660.0, 326.0)
    context.asDynamic().textAlign = "center"
    context.fillStyle = "#ffffff"
    context.font = "900 34px system-ui, sans-serif"
    context.fillText(if (isGameOver) "TRY AGAIN" else "CLOUD9 RESTORED", 355.0, 174.0)
    context.font = "700 18px system-ui, sans-serif"
    context.fillText("TIME ${formatTime(game.getRunTimeSeconds())}     SCORE ${game.getScore()}", 355.0, 224.0)
    context.fillText("MEMORY: ${game.getMemoryPercent()}%", 355.0, 256.0)
    if (!isGameOver) {
        context.font = "900 30px ui-monospace, monospace"
        context.fillStyle = "#ffdf78"
        context.fillText(game.getInitials(), 355.0, 314.0)
    } else if (hurtBodyImage.complete && hurtBodyImage.naturalWidth > 0) {
        val bob = sin(presentationTime * 2.4) * 5.0
        val dx = 310.0
        val dy = 258.0 + bob
        context.drawImage(hurtBodyImage, dx, dy, 90.0, 90.0)
        if (hurtEyesSheet.complete && hurtEyesSheet.naturalWidth > 0) {
            val ef = ((presentationTime * 9.0).toInt()).mod(16)
            val esx = (ef % 4) * 200.0
            val esy = (ef / 4) * 200.0
            context.drawImage(hurtEyesSheet, esx, esy, 200.0, 200.0, dx + 22.0, dy + 38.0, 52.0, 34.0)
        }
    }
    context.font = "600 14px system-ui, sans-serif"
    context.fillStyle = "#d8e6ff"
    context.fillText(
        if (isGameOver) "SPACE / TAP TO TRY AGAIN" else "TYPE 3 INITIALS · SPACE TO SAVE & REPLAY",
        355.0,
        368.0,
    )

    // Booth Top-5 Arcade Leaderboard
    context.strokeStyle = "rgba(120,180,255,.22)"
    context.lineWidth = 1.5
    context.beginPath()
    context.moveTo(548.0, 134.0)
    context.lineTo(548.0, 404.0)
    context.stroke()
    context.asDynamic().textAlign = "center"
    context.font = "800 14px system-ui, sans-serif"
    context.fillStyle = "#7ef4ff"
    context.fillText("TOP 5 BOOTH SCORES", 674.0, 158.0)
    val board = loadLeaderboard()
    context.font = "700 15px ui-monospace, monospace"
    if (board.isEmpty()) {
        context.fillStyle = "#94a3b8"
        context.fillText("BE THE FIRST!", 674.0, 210.0)
    } else {
        board.forEachIndexed { idx, entry ->
            val ry = 198.0 + idx * 36.0
            context.fillStyle = if (idx == 0) "#ffdf78" else "#e2e8f0"
            context.asDynamic().textAlign = "left"
            context.fillText("${idx + 1}. ${entry.initials}", 576.0, ry)
            context.asDynamic().textAlign = "right"
            context.fillText("${entry.score}  ${formatTime(entry.timeSeconds.toDouble())}", 782.0, ry)
        }
    }
}

private fun updateControls() {
    val phase = game.getPhase()
    val isVoid = phase == GameModel.Phase.WHITE_VOID
    continueButton.hidden = !isVoid
    actionButton.textContent = when (phase) {
        GameModel.Phase.FALLING -> "BUILD SNOW MOUNTAIN"
        GameModel.Phase.REVEAL -> "NEXT"
        GameModel.Phase.RESULTS -> "PLAY AGAIN"
        GameModel.Phase.GAME_OVER -> "TRY AGAIN"
        else -> "JUMP"
    }
    initialsOutput.hidden = phase != GameModel.Phase.RESULTS
    initialsOutput.textContent = game.getInitials()
}

private fun phaseName(phase: GameModel.Phase): String = when (phase) {
    GameModel.Phase.WHITE_VOID -> "THE WHITE VOID"
    GameModel.Phase.MOLTEN_ERA -> "THE MOLTEN ERA"
    GameModel.Phase.FALLING -> "THE FALL"
    GameModel.Phase.ICE_AGE -> "THE ICE AGE"
    GameModel.Phase.REVEAL -> "CLOUD9 REVEAL"
    GameModel.Phase.RESULTS -> "ARCADE RESULTS"
    GameModel.Phase.GAME_OVER -> "RUN ENDED"
}

private fun formatTime(seconds: Double): String {
    val total = max(0, seconds.toInt())
    return "${total / 60}:${(total % 60).toString().padStart(2, '0')}"
}