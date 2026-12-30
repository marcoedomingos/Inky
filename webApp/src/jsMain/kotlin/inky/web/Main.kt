package inky.web

import inky.CharacterAnimation
import inky.IceProps
import inky.MoltenProps
import inky.VerticalGameModel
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
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin

private const val WIDTH = VerticalGameModel.WORLD_WIDTH
private const val HEIGHT = VerticalGameModel.VIEW_HEIGHT
private const val LEADERBOARD_KEY = "inky_cloud9_vertical_v1"

private val game = VerticalGameModel()
private lateinit var canvas: HTMLCanvasElement
private lateinit var context: CanvasRenderingContext2D
private lateinit var actionButton: HTMLButtonElement
private lateinit var continueButton: HTMLButtonElement
private lateinit var status: HTMLElement
private lateinit var initialsOutput: HTMLElement

private lateinit var spriteSheet: HTMLImageElement
private lateinit var moltenSky: HTMLImageElement
private lateinit var moltenPlatforms: HTMLImageElement
private lateinit var moltenProps: HTMLImageElement
private lateinit var moltenGeyser: HTMLImageElement
private lateinit var iceSky: HTMLImageElement
private lateinit var iceProps: HTMLImageElement
private lateinit var orbitSky: HTMLImageElement
private lateinit var hurtBody: HTMLImageElement
private lateinit var hurtEyes: HTMLImageElement

private var previousFrame: Double? = null
private var clock = 0.0
private var worldClock = 0.0
private var leftHeld = false
private var rightHeld = false
private var audioCtx: dynamic = null
private var lastEra = VerticalGameModel.Era.MOLTEN
private var eraBannerTimer = 0.0
private var eraBannerText = ""

private data class Entry(val initials: String, val meters: Int, val score: Int)

fun main() {
    canvas = document.getElementById("game") as HTMLCanvasElement
    context = canvas.getContext("2d") as CanvasRenderingContext2D
    actionButton = document.getElementById("action") as HTMLButtonElement
    continueButton = document.getElementById("continue") as HTMLButtonElement
    status = document.getElementById("status") as HTMLElement
    initialsOutput = document.getElementById("initials") as HTMLElement

    continueButton.hidden = true
    status.hidden = true

    spriteSheet = loadImg("drawable-nodpi/inky_sprites.png")
    moltenSky = loadImg("drawable-nodpi/molten_sky.png")
    moltenPlatforms = loadImg("drawable-nodpi/molten_platforms.png")
    moltenProps = loadImg("drawable-nodpi/molten_props.png")
    moltenGeyser = loadImg("drawable-nodpi/molten_lava_geyser_anim.png")
    iceSky = loadImg("drawable-nodpi/ice_sky.png")
    iceProps = loadImg("drawable-nodpi/ice_props.png")
    orbitSky = loadImg("drawable-nodpi/orbit_sky.png")
    hurtBody = loadImg("drawable-nodpi/inky_hurt_body.png")
    hurtEyes = loadImg("drawable-nodpi/inky_hurt_eyes.png")

    actionButton.addEventListener("click", { _: Event -> onAction() })
    canvas.addEventListener("pointerdown", { _: Event ->
        canvas.focus()
        onAction()
    })
    window.addEventListener("keydown", { e: Event -> onKeyDown(e as KeyboardEvent) })
    window.addEventListener("keyup", { e: Event ->
        val k = e as KeyboardEvent
        if (isLeft(k)) leftHeld = false
        if (isRight(k)) rightHeld = false
        updateDir()
    })
    window.addEventListener("blur", { _: Event ->
        leftHeld = false
        rightHeld = false
        updateDir()
    })
    document.addEventListener("visibilitychange", { _: Event -> previousFrame = null })

    render()
    window.requestAnimationFrame(::frame)
}

private fun loadImg(src: String): HTMLImageElement =
    (document.createElement("img") as HTMLImageElement).also { it.src = src }

private fun isLeft(e: KeyboardEvent) = e.key == "ArrowLeft" || e.code == "KeyA"
private fun isRight(e: KeyboardEvent) = e.key == "ArrowRight" || e.code == "KeyD"

private fun updateDir() {
    game.setMoveDirection((if (rightHeld) 1 else 0) - (if (leftHeld) 1 else 0))
}

private fun onAction() {
    if (game.getState() == VerticalGameModel.State.GAME_OVER) {
        saveScore(game.getInitials(), game.getHeightMeters(), game.getScore())
    }
    game.pressSpace()
}

private fun onKeyDown(e: KeyboardEvent) {
    if (e.repeat) return
    when {
        isLeft(e) && game.getState() == VerticalGameModel.State.PLAYING -> {
            e.preventDefault(); leftHeld = true; updateDir()
        }
        isRight(e) && game.getState() == VerticalGameModel.State.PLAYING -> {
            e.preventDefault(); rightHeld = true; updateDir()
        }
        e.key == " " || e.code == "Space" -> {
            e.preventDefault(); onAction()
        }
        e.code == "ShiftLeft" || e.code == "ShiftRight" || e.code == "KeyK" || e.code == "KeyX" -> {
            e.preventDefault(); game.dash()
        }
        game.getState() == VerticalGameModel.State.GAME_OVER && e.key == "Backspace" -> {
            e.preventDefault(); game.deleteInitial()
        }
        game.getState() == VerticalGameModel.State.GAME_OVER && e.key.length == 1 && e.key[0].isLetterOrDigit() -> {
            game.enterInitial(e.key[0])
        }
    }
}

private fun frame(ts: Double) {
    if (document.asDynamic().visibilityState == "visible") {
        val last = previousFrame
        previousFrame = ts
        if (last != null) {
            val dt = ((ts - last) / 1000.0).coerceIn(0.0, 0.05)
            clock += dt
            if (game.getFreezeTimerSeconds() <= 0.01) worldClock += dt
            if (eraBannerTimer > 0.0) eraBannerTimer = max(0.0, eraBannerTimer - dt)
            game.advance(dt)
            val curEra = game.getEra()
            if (curEra != lastEra) {
                lastEra = curEra
                if (game.getState() == VerticalGameModel.State.PLAYING) {
                    eraBannerText = when (curEra) {
                        VerticalGameModel.Era.ICE -> "ICE AGE REACHED! · 180m"
                        VerticalGameModel.Era.CLOUD9 -> "CLOUD9 ORBIT REACHED! · 380m"
                        VerticalGameModel.Era.MOLTEN -> ""
                    }
                    if (eraBannerText.isNotEmpty()) {
                        eraBannerTimer = 2.6
                        playTone(523.25, 783.99, 0.22, "triangle", 0.10)
                        playTone(783.99, 1046.5, 0.30, "sine", 0.09)
                    }
                }
            }
            when (game.consumeEvent()) {
                "BOUNCE" -> playTone(240.0, 460.0, 0.09, "sine", 0.06)
                "CRUMBLE" -> playTone(180.0, 95.0, 0.14, "sawtooth", 0.07)
                "DOUBLE_JUMP" -> playTone(420.0, 860.0, 0.12, "sine", 0.08)
                "SPRING" -> playTone(260.0, 1120.0, 0.24, "triangle", 0.10)
                "SHARD" -> playTone(620.0, 1180.0, 0.16, "sine", 0.09)
                "FREEZE" -> {
                    playTone(160.0, 58.0, 0.28, "triangle", 0.12)
                    playTone(740.0, 1480.0, 0.22, "sine", 0.09)
                }
                "DASH" -> playTone(300.0, 920.0, 0.11, "triangle", 0.08)
                "GAME_OVER" -> playTone(220.0, 68.0, 0.30, "sawtooth", 0.09)
            }
        }
        render()
    } else {
        previousFrame = null
    }
    window.requestAnimationFrame(::frame)
}

private fun worldToScreenY(worldY: Double): Double = HEIGHT - (worldY - game.getCameraY())

private fun render() {
    context.save()
    val shake = game.getScreenShake()
    if (shake > 0.01) {
        val amp = shake * shake * 8.0
        context.translate(sin(clock * 56.0) * amp, kotlin.math.cos(clock * 69.0) * amp)
    }
    drawSky()
    if (game.getFreezeTimerSeconds() > 0.01) {
        val fa = (game.getFreezeTimerSeconds() / 1.8).coerceIn(0.0, 1.0)
        context.fillStyle = "rgba(4,16,38,${0.36 * fa})"
        context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    }
    drawPlatforms()
    drawInky()
    drawRisingVoid()
    context.restore()

    drawHud()
    drawEraBanner()
    drawFreezeOverlay()
    if (game.getState() == VerticalGameModel.State.READY) {
        drawStartOverlay()
    } else if (game.getState() == VerticalGameModel.State.GAME_OVER) {
        drawGameOver()
    }
    actionButton.textContent = when (game.getState()) {
        VerticalGameModel.State.READY -> "START CLIMB"
        VerticalGameModel.State.GAME_OVER -> "SAVE & PLAY AGAIN"
        VerticalGameModel.State.PLAYING -> "AIR JUMP"
    }
    initialsOutput.hidden = game.getState() != VerticalGameModel.State.GAME_OVER
    initialsOutput.textContent = game.getInitials()
}

private fun drawSky() {
    val meters = game.getHeightMeters().toDouble()
    val iceBlend = ((meters - 150.0) / 50.0).coerceIn(0.0, 1.0)
    val orbitBlend = ((meters - 340.0) / 60.0).coerceIn(0.0, 1.0)

    context.fillStyle = "#12090e"
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    if (moltenSky.complete && moltenSky.naturalWidth > 0 && iceBlend < 1.0) {
        context.globalAlpha = 1.0 - iceBlend
        context.drawImage(moltenSky, 0.0, 0.0, WIDTH, HEIGHT)
    }
    if (iceSky.complete && iceSky.naturalWidth > 0 && iceBlend > 0.01 && orbitBlend < 1.0) {
        context.globalAlpha = iceBlend * (1.0 - orbitBlend)
        context.drawImage(iceSky, 0.0, 0.0, WIDTH, HEIGHT)
    }
    if (orbitSky.complete && orbitSky.naturalWidth > 0 && orbitBlend > 0.01) {
        context.globalAlpha = orbitBlend
        context.drawImage(orbitSky, 0.0, 0.0, orbitSky.naturalWidth.toDouble(), 440.0, 0.0, 0.0, WIDTH, HEIGHT)
    }
    context.globalAlpha = 1.0
}

private fun drawPlatforms() {
    val moltenRects = arrayOf(
        intArrayOf(42, 276, 145, 106),
        intArrayOf(224, 276, 239, 106),
        intArrayOf(496, 276, 302, 106),
        intArrayOf(834, 276, 140, 106),
    )
    for (p in game.getPlatforms()) {
        if (p.crumbled) continue
        val sy = worldToScreenY(p.y)
        if (sy < -80.0 || sy > HEIGHT + 90.0) continue
        val pMeters = p.y / VerticalGameModel.PX_PER_METER
        val isIce = pMeters >= VerticalGameModel.ICE_ERA_METERS
        if (p.crumbling) {
            context.globalAlpha = 0.72 + 0.20 * sin(clock * 12.0 + p.y)
        }
        if (isIce && iceProps.complete && iceProps.naturalWidth > 0) {
            val sp = if (p.variant % 2 == 0) IceProps.FLOATING_LEDGE else IceProps.ICE_BLOCK
            val h = minOf(52.0, p.width * (sp.height.toDouble() / sp.width.toDouble()))
            context.drawImage(iceProps, sp.x.toDouble(), sp.y.toDouble(), sp.width.toDouble(), sp.height.toDouble(), p.x - p.width / 2.0, sy, p.width, h)
        } else if (moltenPlatforms.complete && moltenPlatforms.naturalWidth > 0) {
            val sr = moltenRects[p.variant % moltenRects.size]
            val h = minOf(54.0, p.width * (sr[3].toDouble() / sr[2].toDouble()))
            context.drawImage(moltenPlatforms, sr[0].toDouble(), sr[1].toDouble(), sr[2].toDouble(), sr[3].toDouble(), p.x - p.width / 2.0, sy, p.width, h)
        }
        context.globalAlpha = 1.0

        if (p.hasSpring) {
            if (!isIce && moltenGeyser.complete && moltenGeyser.naturalWidth > 0) {
                val gf = 8 + ((clock * 10.0).toInt().mod(8))
                val gs = 82.0
                context.fillStyle = "rgba(255,140,28,0.22)"
                context.beginPath()
                context.arc(p.x, sy - 10.0, 34.0, 0.0, PI * 2.0)
                context.fill()
                context.drawImage(moltenGeyser, (gf % 4) * 200.0, (gf / 4) * 200.0, 200.0, 200.0, p.x - gs / 2.0, sy - gs + 18.0, gs, gs)
            } else if (iceProps.complete && iceProps.naturalWidth > 0) {
                val sp = IceProps.ICE_SPRING
                val sh = 44.0
                val sw = sh * (sp.width.toDouble() / sp.height.toDouble())
                context.drawImage(iceProps, sp.x.toDouble(), sp.y.toDouble(), sp.width.toDouble(), sp.height.toDouble(), p.x - sw / 2.0, sy - sh + 6.0, sw, sh)
            }
        }

        if (p.hasFreezeCrystal && !p.freezeCollected && iceProps.complete && iceProps.naturalWidth > 0) {
            val bob = sin(clock * 5.0 + p.y * 0.05) * 6.0
            val cy = sy - 46.0 + bob
            val haloR = 28.0 + 4.0 * sin(clock * 6.0)
            context.fillStyle = "rgba(0,174,239,0.26)"
            context.beginPath()
            context.arc(p.x, cy, haloR, 0.0, PI * 2.0)
            context.fill()
            val orb = IceProps.ORB_CRYSTAL
            val oh = 44.0
            val ow = oh * (orb.width.toDouble() / orb.height.toDouble())
            context.drawImage(iceProps, orb.x.toDouble(), orb.y.toDouble(), orb.width.toDouble(), orb.height.toDouble(), p.x - ow / 2.0, cy - oh / 2.0, ow, oh)
        }

        if (p.hasShard && !p.shardCollected) {
            val bob = sin(clock * 4.2 + p.y * 0.05) * 5.0
            val cy = sy - 42.0 + bob
            if (isIce && iceProps.complete && iceProps.naturalWidth > 0) {
                val orb = IceProps.ORB_CRYSTAL
                val oh = 38.0
                val ow = oh * (orb.width.toDouble() / orb.height.toDouble())
                context.drawImage(iceProps, orb.x.toDouble(), orb.y.toDouble(), orb.width.toDouble(), orb.height.toDouble(), p.x - ow / 2.0, cy - oh / 2.0, ow, oh)
            } else if (moltenProps.complete && moltenProps.naturalWidth > 0) {
                val cr = MoltenProps.CRYSTAL_LARGE
                val ch = 40.0
                val cw = ch * (cr.width.toDouble() / cr.height.toDouble())
                context.drawImage(moltenProps, cr.x.toDouble(), cr.y.toDouble(), cr.width.toDouble(), cr.height.toDouble(), p.x - cw / 2.0, cy - ch / 2.0, cw, ch)
            }
        }
    }
}

private fun drawInky() {
    val sx = game.getPlayerX()
    val sy = worldToScreenY(game.getPlayerY())
    if (!spriteSheet.complete || spriteSheet.naturalWidth == 0) return
    val frame = if (game.getVerticalVelocity() > 140.0) 17 else if (game.getVerticalVelocity() < -140.0) 21 else 19
    val srcX = (frame % CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
    val srcY = (frame / CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
    val squash = game.getLandingSquash() * 0.24
    val stretch = minOf(0.16, abs(game.getVerticalVelocity()) * 0.00018)
    context.save()
    context.translate(sx, sy + 6.0)
    context.scale((1.0 + squash - stretch) * game.getFacing(), 1.0 - squash + stretch)
    context.drawImage(spriteSheet, srcX.toDouble(), srcY.toDouble(), 160.0, 160.0, -44.0, -80.0, 88.0, 88.0)
    context.restore()

    // Pulsing #00AEEF countdown ring around Inky during Time Freeze
    val ft = game.getFreezeTimerSeconds()
    if (ft > 0.01) {
        val frac = (ft / 1.8).coerceIn(0.0, 1.0)
        context.save()
        context.strokeStyle = "rgba(0,174,239,0.28)"
        context.lineWidth = 4.0
        context.beginPath()
        context.arc(sx, sy - 32.0, 44.0, 0.0, PI * 2.0)
        context.stroke()
        context.strokeStyle = "#00AEEF"
        context.lineWidth = 4.5
        context.beginPath()
        context.arc(sx, sy - 32.0, 44.0, -PI * 0.5, -PI * 0.5 + PI * 2.0 * frac)
        context.stroke()
        context.restore()
    }
}

private fun drawRisingVoid() {
    if (!game.isVoidActive()) return
    val vy = worldToScreenY(game.getVoidY()).coerceAtMost(HEIGHT - 16.0)
    val frozen = game.getFreezeTimerSeconds() > 0.01
    // Heavy opaque void abyss filling everything beneath the wave crest (locks flat during Time Freeze!)
    context.beginPath()
    context.moveTo(0.0, HEIGHT)
    context.lineTo(0.0, vy)
    var wx = 0.0
    while (wx <= WIDTH) {
        val amp = if (frozen) 0.0 else 6.0
        context.lineTo(wx, vy + sin(wx * 0.025 + worldClock * 6.5) * amp)
        wx += 20.0
    }
    context.lineTo(WIDTH, HEIGHT)
    context.closePath()
    context.fillStyle = if (frozen) "rgba(12,34,62,0.95)" else "rgba(26,6,42,0.95)"
    context.fill()

    // Subtle rising shadow band just above the wave crest
    val hazeTop = (vy - 36.0).coerceAtLeast(0.0)
    context.fillStyle = if (frozen) "rgba(0,174,239,0.18)" else "rgba(88,22,126,0.22)"
    context.fillRect(0.0, hazeTop, WIDTH, (vy - hazeTop).coerceAtLeast(0.0))

    // Crisp pulsing edge line + rising void particles (locked still during Time Freeze!)
    context.strokeStyle = if (frozen) "rgba(0,174,239,0.92)" else "rgba(216,110,255,${0.65 + 0.30 * sin(worldClock * 8.0)})"
    context.lineWidth = 3.5
    context.beginPath()
    context.moveTo(0.0, vy)
    var x = 0.0
    while (x <= WIDTH) {
        val amp = if (frozen) 0.0 else 6.0
        context.lineTo(x, vy + sin(x * 0.025 + worldClock * 6.5) * amp)
        x += 20.0
    }
    context.stroke()

    for (i in 0 until 14) {
        val life = (worldClock * 0.9 + i / 14.0) % 1.0
        val px = ((i * 73.0 + sin(worldClock * 2.0 + i) * 18.0) % WIDTH + WIDTH) % WIDTH
        val py = vy - life * 52.0
        context.fillStyle = if (frozen) "rgba(126,244,255,${(1.0 - life) * 0.75})" else "rgba(216,120,255,${(1.0 - life) * 0.75})"
        context.beginPath()
        context.arc(px, py, 2.5 + (1.0 - life) * 2.0, 0.0, PI * 2.0)
        context.fill()
    }

    // Danger proximity pulse when Inky drops near the rising void
    val distToVoid = game.getPlayerY() - game.getVoidY()
    if (game.getState() == VerticalGameModel.State.PLAYING && distToVoid < 130.0) {
        val danger = ((130.0 - distToVoid) / 130.0).coerceIn(0.0, 1.0)
        context.fillStyle = "rgba(239,68,68,${danger * 0.22})"
        context.fillRect(0.0, HEIGHT - 96.0, WIDTH, 96.0)
    }
}

private fun drawFreezeOverlay() {
    val ft = game.getFreezeTimerSeconds()
    if (ft <= 0.01) return
    val alpha = (ft / 0.35).coerceIn(0.0, 1.0)
    // Crisp #00AEEF frosted frame (fast, zero per-frame radial gradient allocation)
    context.strokeStyle = "rgba(0,174,239,${0.90 * alpha})"
    context.lineWidth = 8.0
    context.strokeRect(4.0, 4.0, WIDTH - 8.0, HEIGHT - 8.0)
    // Absolute top Z-layer solid dark pill so "CLUTCH! TIME FREEZE" is 100% crisp over everything
    val pw = 256.0
    val ph = 34.0
    val px = (WIDTH - pw) * 0.5
    val py = 70.0
    context.fillStyle = "rgba(4,12,28,${0.96 * alpha})"
    context.fillRect(px, py, pw, ph)
    context.strokeStyle = "rgba(0,174,239,${0.95 * alpha})"
    context.lineWidth = 2.5
    context.strokeRect(px, py, pw, ph)
    context.asDynamic().textAlign = "center"
    context.font = "900 16px system-ui, sans-serif"
    context.fillStyle = "rgba(210,248,255,$alpha)"
    context.fillText("CLUTCH! TIME FREEZE", WIDTH * 0.5, py + 23.0)
}

private fun drawEraBanner() {
    if (eraBannerTimer <= 0.01 || eraBannerText.isEmpty()) return
    val alpha = (eraBannerTimer / 0.5).coerceIn(0.0, 1.0)
    val bw = 360.0
    val bh = 38.0
    val bx = (WIDTH - bw) * 0.5
    val by = 114.0
    context.fillStyle = "rgba(8,18,40,${0.90 * alpha})"
    context.fillRect(bx, by, bw, bh)
    context.strokeStyle = "rgba(126,244,255,${0.88 * alpha})"
    context.lineWidth = 2.0
    context.strokeRect(bx, by, bw, bh)
    context.asDynamic().textAlign = "center"
    context.font = "900 17px system-ui, sans-serif"
    context.fillStyle = "rgba(255,223,120,$alpha)"
    context.fillText(eraBannerText, WIDTH * 0.5, by + 25.0)
}

private fun drawStartOverlay() {
    // Open arcade title directly over the live Molten Era — no flat modal box!
    val shade = context.createLinearGradient(0.0, 70.0, 0.0, HEIGHT)
    shade.addColorStop(0.0, "rgba(6,10,24,0.18)")
    shade.addColorStop(0.55, "rgba(6,10,24,0.58)")
    shade.addColorStop(1.0, "rgba(6,10,24,0.22)")
    context.fillStyle = shade
    context.fillRect(0.0, 70.0, WIDTH, HEIGHT - 70.0)

    context.asDynamic().textAlign = "center"
    // Heavy arcade hero title with #00AEEF drop accent
    context.font = "900 72px system-ui, sans-serif"
    context.fillStyle = "#00AEEF"
    context.fillText("INKY", WIDTH * 0.5 + 4.0, 204.0)
    context.fillStyle = "#ffffff"
    context.fillText("INKY", WIDTH * 0.5, 200.0)

    context.font = "900 18px system-ui, sans-serif"
    context.fillStyle = "#7ef4ff"
    context.fillText("CLIMB TO CLOUD9  ·  MOLTEN → 180m ICE → 380m ORBIT", WIDTH * 0.5, 238.0)

    val top = loadBoard().firstOrNull()
    if (top != null) {
        context.font = "800 14px ui-monospace, monospace"
        context.fillStyle = "#ffdf78"
        context.fillText("#1 BOOTH RECORD: ${top.initials}  ·  ${top.meters}m  ·  ${top.score} PTS", WIDTH * 0.5, 272.0)
    }

    // Pulsing arcade PLAY [SPACE] pill
    val pulse = 1.0 + 0.04 * sin(clock * 6.0)
    context.save()
    context.translate(WIDTH * 0.5, 326.0)
    context.scale(pulse, pulse)
    context.fillStyle = "#00AEEF"
    context.fillRect(-132.0, -24.0, 264.0, 48.0)
    context.strokeStyle = "#ffffff"
    context.lineWidth = 2.5
    context.strokeRect(-132.0, -24.0, 264.0, 48.0)
    context.font = "900 20px system-ui, sans-serif"
    context.fillStyle = "#041224"
    context.fillText("PLAY   [SPACE]", 0.0, 7.0)
    context.restore()

    context.font = "700 13px system-ui, sans-serif"
    context.fillStyle = "#e2e8f0"
    context.fillText("← / → MOVE (WRAPS EDGES)  ·  SPACE AIR-JUMP  ·  SHIFT DASH", WIDTH * 0.5, 392.0)
}

private fun drawHud() {
    context.fillStyle = "rgba(8,14,32,0.76)"
    context.fillRect(16.0, 14.0, 928.0, 48.0)
    context.asDynamic().textAlign = "left"
    context.fillStyle = "#ffffff"
    context.font = "900 18px system-ui, sans-serif"
    val eraName = when (game.getEra()) {
        VerticalGameModel.Era.MOLTEN -> "MOLTEN ERA"
        VerticalGameModel.Era.ICE -> "ICE AGE"
        VerticalGameModel.Era.CLOUD9 -> "CLOUD9 ORBIT"
    }
    context.fillText("$eraName   ·   ${game.getHeightMeters()}m", 32.0, 44.0)

    context.asDynamic().textAlign = "center"
    context.font = "800 14px system-ui, sans-serif"
    val nextGoal = when (game.getEra()) {
        VerticalGameModel.Era.MOLTEN -> "NEXT ERA: ${VerticalGameModel.ICE_ERA_METERS}m (ICE AGE)"
        VerticalGameModel.Era.ICE -> "NEXT ERA: ${VerticalGameModel.CLOUD9_ERA_METERS}m (CLOUD9)"
        VerticalGameModel.Era.CLOUD9 -> "CLOUD9 ORBIT REACHED!"
    }
    context.fillStyle = "#7ef4ff"
    context.fillText(nextGoal, WIDTH * 0.5, 43.0)

    context.asDynamic().textAlign = "right"
    context.fillStyle = "#ffdf78"
    context.font = "900 17px system-ui, sans-serif"
    val comboTxt = if (game.getCombo() > 1) "  x${game.getCombo().coerceAtMost(5)}" else ""
    context.fillText("SCORE ${game.getScore()}$comboTxt", WIDTH - 32.0, 44.0)
}

private fun drawGameOver() {
    context.fillStyle = "rgba(4,8,22,0.88)"
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    context.fillStyle = "rgba(12,22,48,0.96)"
    context.strokeStyle = "rgba(120,180,255,0.38)"
    context.lineWidth = 2.0
    context.fillRect(140.0, 102.0, 680.0, 336.0)
    context.strokeRect(140.0, 102.0, 680.0, 336.0)

    context.asDynamic().textAlign = "center"
    context.fillStyle = "#ffffff"
    context.font = "900 32px system-ui, sans-serif"
    context.fillText("CONSUMED BY THE VOID", 345.0, 162.0)

    context.font = "800 20px system-ui, sans-serif"
    context.fillStyle = "#7ef4ff"
    context.fillText("HEIGHT ${game.getHeightMeters()}m   ·   SCORE ${game.getScore()}", 345.0, 206.0)

    if (hurtBody.complete && hurtBody.naturalWidth > 0) {
        val bob = sin(clock * 2.5) * 4.0
        val dx = 305.0
        val dy = 224.0 + bob
        context.drawImage(hurtBody, dx, dy, 80.0, 80.0)
        if (hurtEyes.complete && hurtEyes.naturalWidth > 0) {
            val ef = ((clock * 9.0).toInt()).mod(16)
            context.drawImage(hurtEyes, (ef % 4) * 200.0, (ef / 4) * 200.0, 200.0, 200.0, dx + 20.0, dy + 34.0, 44.0, 28.0)
        }
    }

    context.font = "900 28px ui-monospace, monospace"
    context.fillStyle = "#ffdf78"
    context.fillText(game.getInitials(), 345.0, 344.0)
    context.font = "600 13px system-ui, sans-serif"
    context.fillStyle = "#cbd5e1"
    context.fillText("TYPE 3 INITIALS · SPACE TO SAVE & CLIMB AGAIN", 345.0, 386.0)

    // Top-5 Booth Leaderboard
    context.strokeStyle = "rgba(120,180,255,0.22)"
    context.beginPath()
    context.moveTo(548.0, 128.0)
    context.lineTo(548.0, 412.0)
    context.stroke()
    context.font = "800 14px system-ui, sans-serif"
    context.fillStyle = "#7ef4ff"
    context.fillText("CLOUD9 BOOTH TOP 5", 682.0, 154.0)
    val board = loadBoard()
    context.font = "700 15px ui-monospace, monospace"
    if (board.isEmpty()) {
        context.fillStyle = "#94a3b8"
        context.fillText("BE THE FIRST!", 682.0, 210.0)
    } else {
        board.forEachIndexed { idx, e ->
            val ry = 196.0 + idx * 38.0
            context.fillStyle = if (idx == 0) "#ffdf78" else "#e2e8f0"
            context.asDynamic().textAlign = "left"
            context.fillText("${idx + 1}. ${e.initials}", 572.0, ry)
            context.asDynamic().textAlign = "right"
            context.fillText("${e.meters}m  ${e.score}", 792.0, ry)
        }
    }
}

private fun loadBoard(): MutableList<Entry> = try {
    val raw = window.localStorage.getItem(LEADERBOARD_KEY) ?: return mutableListOf()
    val parsed = js("JSON.parse(raw)") as Array<dynamic>
    parsed.map {
        Entry(
            initials = (it.initials as? String) ?: "AAA",
            meters = (it.meters as? Number)?.toInt() ?: 0,
            score = (it.score as? Number)?.toInt() ?: 0,
        )
    }.sortedWith(compareByDescending<Entry> { it.score }.thenByDescending { it.meters }).take(5).toMutableList()
} catch (_: Throwable) {
    mutableListOf()
}

private fun saveScore(initials: String, meters: Int, score: Int) {
    val list = loadBoard()
    list.add(Entry(initials.uppercase().padEnd(3, 'A').take(3), meters, score))
    val top = list.sortedWith(compareByDescending<Entry> { it.score }.thenByDescending { it.meters }).take(5)
    try {
        val json = "[" + top.joinToString(",") {
            "{\"initials\":\"${it.initials}\",\"meters\":${it.meters},\"score\":${it.score}}"
        } + "]"
        window.localStorage.setItem(LEADERBOARD_KEY, json)
    } catch (_: Throwable) {
    }
}

private fun playTone(f0: Double, f1: Double, dur: Double, type: String, vol: Double) {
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
        osc.frequency.setValueAtTime(f0, now)
        osc.frequency.exponentialRampToValueAtTime(f1, now + dur)
        gain.gain.setValueAtTime(vol, now)
        gain.gain.exponentialRampToValueAtTime(0.001, now + dur)
        osc.connect(gain)
        gain.connect(ctx.destination)
        osc.start(now)
        osc.stop(now + dur)
    } catch (_: Throwable) {
    }
}
