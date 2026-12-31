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
private const val LEADERBOARD_KEY = "inky_vertical_v2"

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
private lateinit var orbitPlatforms: HTMLImageElement
private lateinit var orbitProps: HTMLImageElement
private lateinit var gameCover: HTMLImageElement
private lateinit var uiMolten: HTMLImageElement
private lateinit var uiIce: HTMLImageElement
private lateinit var uiOrbit: HTMLImageElement
private lateinit var secretCelestial: HTMLImageElement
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
private var secretSceneTime = 0.0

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
    orbitPlatforms = loadImg("drawable-nodpi/orbit_platforms.png")
    orbitProps = loadImg("drawable-nodpi/orbit_props.png")
    gameCover = loadImg("drawable-nodpi/game_cover.jpg")
    uiMolten = loadImg("drawable-nodpi/ui_molten.png")
    uiIce = loadImg("drawable-nodpi/ui_ice.png")
    uiOrbit = loadImg("drawable-nodpi/ui_orbit.png")
    secretCelestial = loadImg("drawable-nodpi/secret_celestial.png")
    hurtBody = loadImg("drawable-nodpi/inky_hurt_body.png")
    if (window.location.search.contains("preview=secret")) {
        secretSceneTime = 0.0
        game.triggerSecretEndingPreview()
    }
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

private fun isEndScreen(): Boolean =
    game.getState() == VerticalGameModel.State.GAME_OVER || game.getState() == VerticalGameModel.State.SECRET_ENDING

private fun onAction() {
    if (isEndScreen()) {
        val tag = if (game.getState() == VerticalGameModel.State.SECRET_ENDING) "${game.getInitials()}★" else game.getInitials()
        saveScore(tag, game.getHeightMeters(), game.getScore())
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
            e.preventDefault()
            // Never skip Game Over / Secret Ending on Space (players often mash Space right as they fall!)
            if (!isEndScreen()) onAction()
        }
        e.key == "Enter" && isEndScreen() -> {
            e.preventDefault(); onAction()
        }
        game.getState() == VerticalGameModel.State.PLAYING && (e.code == "ShiftLeft" || e.code == "ShiftRight" || e.code == "KeyK" || e.code == "KeyX") -> {
            e.preventDefault(); game.dash()
        }
        isEndScreen() && e.key == "Backspace" -> {
            e.preventDefault(); game.deleteInitial(); playTone(320.0, 220.0, 0.04, "triangle", 0.05)
        }
        isEndScreen() && e.key.length == 1 && e.key[0].isLetterOrDigit() -> {
            game.enterInitial(e.key[0]); playTone(540.0, 720.0, 0.04, "triangle", 0.06)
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
            if (game.getState() == VerticalGameModel.State.SECRET_ENDING) {
                secretSceneTime += dt
            } else {
                secretSceneTime = 0.0
            }
            game.advance(dt)
            val curEra = game.getEra()
            if (curEra != lastEra) {
                lastEra = curEra
                if (game.getState() == VerticalGameModel.State.PLAYING) {
                    eraBannerText = when (curEra) {
                        VerticalGameModel.Era.ICE -> "ICE AGE REACHED! · 180m"
                        VerticalGameModel.Era.ORBIT -> "ORBIT ERA REACHED! · 380m"
                        VerticalGameModel.Era.ASTEROID -> "ASTEROID FIELD! · 520m"
                        VerticalGameModel.Era.MOLTEN -> ""
                    }
                    if (eraBannerText.isNotEmpty()) {
                        eraBannerTimer = 2.6
                        playTone(523.25, 783.99, 0.22, "triangle", 0.10)
                        playTone(783.99, 1046.5, 0.30, "sine", 0.09)
                    }
                }
            }
            val inOrbit = game.getEra() == VerticalGameModel.Era.ORBIT || game.getEra() == VerticalGameModel.Era.ASTEROID
            when (game.consumeEvent()) {
                "BOUNCE" -> if (inOrbit) playTone(360.0, 720.0, 0.10, "triangle", 0.06) else playTone(240.0, 460.0, 0.09, "sine", 0.06)
                "CRUMBLE" -> playTone(180.0, 95.0, 0.14, "sawtooth", 0.07)
                "DOUBLE_JUMP" -> playTone(420.0, 860.0, 0.12, "sine", 0.08)
                "SPRING" -> if (inOrbit) {
                    playTone(380.0, 1480.0, 0.24, "sine", 0.10)
                    playTone(760.0, 1520.0, 0.18, "triangle", 0.07)
                } else playTone(260.0, 1120.0, 0.24, "triangle", 0.10)
                "SHARD" -> if (inOrbit) {
                    playTone(784.0, 1568.0, 0.16, "sine", 0.09)
                    playTone(1046.5, 2093.0, 0.14, "triangle", 0.06)
                } else playTone(620.0, 1180.0, 0.16, "sine", 0.09)
                "FREEZE" -> {
                    playTone(160.0, 58.0, 0.28, "triangle", 0.12)
                    playTone(740.0, 1480.0, 0.22, "sine", 0.09)
                }
                "DASH" -> playTone(300.0, 920.0, 0.11, "triangle", 0.08)
                "SIGNAL" -> {
                    playTone(880.0, 1320.0, 0.18, "sine", 0.10)
                    playTone(1320.0, 1760.0, 0.22, "triangle", 0.08)
                }
                "COSMIC_WARP" -> {
                    playTone(220.0, 1760.0, 0.85, "sawtooth", 0.09)
                    playTone(440.0, 2200.0, 0.90, "sine", 0.10)
                }
                "SECRET_ENDING" -> {
                    playTone(523.25, 659.25, 0.18, "triangle", 0.10)
                    playTone(659.25, 783.99, 0.22, "sine", 0.10)
                    playTone(783.99, 1046.5, 0.36, "triangle", 0.12)
                }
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

    if (game.getState() == VerticalGameModel.State.WARPING) {
        drawWarpEffect()
    } else if (game.getState() == VerticalGameModel.State.PLAYING) {
        drawHud()
        drawEraBanner()
        drawFreezeOverlay()
    } else if (game.getState() == VerticalGameModel.State.READY) {
        drawStartOverlay()
    } else if (game.getState() == VerticalGameModel.State.SECRET_ENDING) {
        drawSecretEnding()
    } else if (game.getState() == VerticalGameModel.State.GAME_OVER) {
        drawGameOver()
    }
    actionButton.textContent = when (game.getState()) {
        VerticalGameModel.State.READY -> "START CLIMB"
        VerticalGameModel.State.GAME_OVER, VerticalGameModel.State.SECRET_ENDING -> "SAVE & PLAY AGAIN"
        VerticalGameModel.State.PLAYING, VerticalGameModel.State.WARPING -> "AIR JUMP"
    }
    initialsOutput.hidden = true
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
    val orbitHoverRects = arrayOf(
        intArrayOf(82, 355, 168, 161),
        intArrayOf(302, 355, 284, 160),
        intArrayOf(638, 355, 416, 164),
        intArrayOf(1106, 374, 153, 110),
    )
    val orbitAsteroidRects = arrayOf(
        intArrayOf(87, 561, 156, 114),
        intArrayOf(321, 547, 252, 145),
        intArrayOf(662, 547, 368, 146),
    )
    for (p in game.getPlatforms()) {
        if (p.crumbled) continue
        val sy = worldToScreenY(p.y)
        if (sy < -80.0 || sy > HEIGHT + 90.0) continue
        val pMeters = p.y / VerticalGameModel.PX_PER_METER
        val isOrbit = pMeters >= VerticalGameModel.ORBIT_ERA_METERS
        val isIce = !isOrbit && pMeters >= VerticalGameModel.ICE_ERA_METERS
        if (p.crumbling) {
            context.globalAlpha = 0.72 + 0.20 * sin(worldClock * 12.0 + p.y)
        }
        if (isOrbit && orbitPlatforms.complete && orbitPlatforms.naturalWidth > 0) {
            val sr = if (p.crumbling) orbitAsteroidRects[p.variant % orbitAsteroidRects.size] else orbitHoverRects[p.variant % orbitHoverRects.size]
            val h = minOf(62.0, p.width * (sr[3].toDouble() / sr[2].toDouble()))
            context.drawImage(orbitPlatforms, sr[0].toDouble(), sr[1].toDouble(), sr[2].toDouble(), sr[3].toDouble(), p.x - p.width / 2.0, sy - 4.0, p.width, h)
            if (!p.crumbling) {
                val nozzles = when (p.variant % 4) {
                    1 -> doubleArrayOf(-0.25, 0.25)
                    2 -> doubleArrayOf(-0.29, 0.0, 0.29)
                    else -> doubleArrayOf(0.0)
                }
                val baseNozzleY = sy + h - 18.0
                for (ni in nozzles.indices) {
                    val nx = p.x + p.width * nozzles[ni]
                    val flick = 0.72 + 0.38 * sin(worldClock * 32.0 + p.baseY + ni * 2.1)
                    val flameH = 18.0 * flick
                    val flameW = 9.0 * (0.85 + 0.2 * flick)
                    // Outer cyan plasma plume
                    context.fillStyle = "rgba(0,196,255,${0.55 + 0.30 * flick})"
                    context.beginPath()
                    context.moveTo(nx - flameW, baseNozzleY)
                    context.lineTo(nx + flameW, baseNozzleY)
                    context.lineTo(nx, baseNozzleY + flameH)
                    context.closePath()
                    context.fill()
                    // Hot white-cyan core
                    context.fillStyle = "rgba(220,252,255,${0.75 + 0.20 * flick})"
                    context.beginPath()
                    context.moveTo(nx - flameW * 0.48, baseNozzleY)
                    context.lineTo(nx + flameW * 0.48, baseNozzleY)
                    context.lineTo(nx, baseNozzleY + flameH * 0.62)
                    context.closePath()
                    context.fill()
                    // Exhaust spark shooting downward (freezes mid-air during Time Freeze!)
                    val spLife = (worldClock * 3.2 + ni * 0.37 + p.baseY * 0.01) % 1.0
                    context.fillStyle = "rgba(126,244,255,${(1.0 - spLife) * 0.85})"
                    context.beginPath()
                    context.arc(nx + sin(spLife * 10.0 + ni) * 3.0, baseNozzleY + 8.0 + spLife * 24.0, 2.2 * (1.0 - spLife * 0.5), 0.0, PI * 2.0)
                    context.fill()
                }
            }
        } else if (isIce && iceProps.complete && iceProps.naturalWidth > 0) {
            val sp = if (p.crumbling) IceProps.ICE_BLOCK else IceProps.FLOATING_LEDGE
            val h = minOf(52.0, p.width * (sp.height.toDouble() / sp.width.toDouble()))
            context.drawImage(iceProps, sp.x.toDouble(), sp.y.toDouble(), sp.width.toDouble(), sp.height.toDouble(), p.x - p.width / 2.0, sy - 4.0, p.width, h)
        } else if (moltenPlatforms.complete && moltenPlatforms.naturalWidth > 0) {
            val sr = moltenRects[p.variant % moltenRects.size]
            val h = minOf(54.0, p.width * (sr[3].toDouble() / sr[2].toDouble()))
            context.drawImage(moltenPlatforms, sr[0].toDouble(), sr[1].toDouble(), sr[2].toDouble(), sr[3].toDouble(), p.x - p.width / 2.0, sy - 6.0, p.width, h)
        }
        context.globalAlpha = 1.0

        if (p.hasAntenna && orbitProps.complete && orbitProps.naturalWidth > 0) {
            val ah = 54.0
            val aw = ah * (105.0 / 245.0)
            val ax = p.x + p.width * 0.18
            val tipY = sy - ah + 16.0
            context.drawImage(orbitProps, 770.0, 269.0, 105.0, 245.0, ax - aw / 2.0, sy - ah + 12.0, aw, ah)
            val blink = 0.45 + 0.55 * sin(worldClock * 7.0 + p.baseY)
            context.fillStyle = if (p.antennaTriggered) "rgba(0,174,239,$blink)" else "rgba(255,72,72,$blink)"
            context.beginPath()
            context.arc(ax, tipY, 4.0, 0.0, PI * 2.0)
            context.fill()
            if (p.antennaTriggered) {
                val wave = (worldClock * 2.2) % 1.0
                context.strokeStyle = "rgba(0,174,239,${(1.0 - wave) * 0.90})"
                context.lineWidth = 2.5
                context.beginPath()
                context.arc(ax, tipY, 8.0 + wave * 34.0, -PI * 0.85, -PI * 0.15)
                context.stroke()
            }
        }

        if (p.hasSpring) {
            val pulse = p.springPulse
            if (isOrbit && orbitProps.complete && orbitProps.naturalWidth > 0) {
                val sh = 48.0
                val sw = sh * (147.0 / 167.0)
                val recoil = if (pulse > 0.01) sin(pulse * PI * 3.0) * 0.45 * pulse else sin(worldClock * 4.5 + p.y) * 0.05
                if (pulse > 0.01) {
                    context.strokeStyle = "rgba(0,174,239,${pulse * 0.90})"
                    context.lineWidth = 3.5
                    context.beginPath()
                    context.arc(p.x, sy - 14.0, 18.0 + (1.0 - pulse) * 42.0, 0.0, PI * 2.0)
                    context.stroke()
                }
                context.save()
                context.translate(p.x, sy + 6.0)
                context.scale(1.0 - recoil * 0.4, 1.0 + recoil)
                context.drawImage(orbitProps, 848.0, 67.0, 147.0, 167.0, -sw / 2.0, -sh, sw, sh)
                context.restore()
            } else if (!isIce && moltenGeyser.complete && moltenGeyser.naturalWidth > 0) {
                val gf = if (pulse > 0.01) ((1.0 - pulse) * 15.0).toInt().coerceIn(0, 15) else 8 + ((worldClock * 10.0).toInt().mod(8))
                val gs = 82.0
                val scaleY = 1.0 + pulse * 0.65
                val scaleX = 1.0 + pulse * 0.22
                context.fillStyle = "rgba(255,140,28,${0.22 + pulse * 0.40})"
                context.beginPath()
                context.arc(p.x, sy - 10.0, 34.0 + pulse * 24.0, 0.0, PI * 2.0)
                context.fill()
                context.save()
                context.translate(p.x, sy + 18.0)
                context.scale(scaleX, scaleY)
                context.drawImage(moltenGeyser, (gf % 4) * 200.0, (gf / 4) * 200.0, 200.0, 200.0, -gs / 2.0, -gs, gs, gs)
                context.restore()
            } else if (iceProps.complete && iceProps.naturalWidth > 0) {
                val sp = IceProps.ICE_SPRING
                val sh = 44.0
                val sw = sh * (sp.width.toDouble() / sp.height.toDouble())
                val recoil = if (pulse > 0.01) sin(pulse * PI * 3.0) * 0.42 * pulse else sin(worldClock * 4.5 + p.y) * 0.05
                if (pulse > 0.01) {
                    context.strokeStyle = "rgba(126,244,255,${pulse * 0.85})"
                    context.lineWidth = 3.0
                    context.beginPath()
                    context.arc(p.x, sy - 12.0, 18.0 + (1.0 - pulse) * 38.0, 0.0, PI * 2.0)
                    context.stroke()
                }
                context.save()
                context.translate(p.x, sy + 6.0)
                context.scale(1.0 - recoil * 0.45, 1.0 + recoil)
                context.drawImage(iceProps, sp.x.toDouble(), sp.y.toDouble(), sp.width.toDouble(), sp.height.toDouble(), -sw / 2.0, -sh, sw, sh)
                context.restore()
            }
        }

        if (p.hasFreezeCrystal && !p.freezeCollected && iceProps.complete && iceProps.naturalWidth > 0) {
            val bob = sin(worldClock * 5.0 + p.y * 0.05) * 6.0
            val cy = sy - 46.0 + bob
            val haloR = 28.0 + 4.0 * sin(worldClock * 6.0)
            context.fillStyle = "rgba(0,174,239,0.26)"
            context.beginPath()
            context.arc(p.x, cy, haloR, 0.0, PI * 2.0)
            context.fill()
            val orb = IceProps.ORB_CRYSTAL
            val oh = 44.0
            val ow = oh * (orb.width.toDouble() / orb.height.toDouble())
            context.drawImage(iceProps, orb.x.toDouble(), orb.y.toDouble(), orb.width.toDouble(), orb.height.toDouble(), p.x - ow / 2.0, cy - oh / 2.0, ow, oh)
        }

        if (p.hasCosmicBox && !p.cosmicBoxCollected && orbitProps.complete && orbitProps.naturalWidth > 0) {
            val bob = sin(worldClock * 4.5 + p.baseY) * 6.0
            val cy = sy - 46.0 + bob
            val pulse = 1.0 + 0.10 * sin(worldClock * 6.0)
            context.fillStyle = "rgba(0,220,255,0.28)"
            context.beginPath()
            context.arc(p.x, cy, 34.0 * pulse, 0.0, PI * 2.0)
            context.fill()
            context.drawImage(orbitProps, 125.0, 525.0, 168.0, 170.0, p.x - 24.0 * pulse, cy - 24.0 * pulse, 48.0 * pulse, 48.0 * pulse)
        }

        if (p.hasShard && !p.shardCollected) {
            val bob = sin(worldClock * 4.2 + p.y * 0.05) * 5.0
            val cy = sy - 42.0 + bob
            if (isOrbit && orbitProps.complete && orbitProps.naturalWidth > 0) {
                val sh = 38.0
                val sw = sh * (166.0 / 163.0)
                val twinkle = 1.0 + 0.10 * sin(worldClock * 6.5 + p.baseY)
                context.save()
                context.translate(p.x, cy)
                context.rotate(sin(worldClock * 2.4 + p.baseY) * 0.22)
                context.scale(twinkle, twinkle)
                context.drawImage(orbitProps, 436.0, 299.0, 166.0, 163.0, -sw / 2.0, -sh / 2.0, sw, sh)
                context.restore()
            } else if (isIce && iceProps.complete && iceProps.naturalWidth > 0) {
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
    val vy = game.getVerticalVelocity()
    val vx = game.getHorizontalVelocity()
    val tick = (clock * 14.0).toInt()
    val frame = when {
        game.getLandingSquash() > 0.20 -> 16
        vy > 360.0 -> 17 + (tick % 2)
        vy > 100.0 -> 18 + (tick % 2)
        vy > -120.0 -> 19 + (tick % 2)
        else -> 21 + (tick % 3)
    }
    val srcX = (frame % CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
    val srcY = (frame / CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
    val squash = game.getLandingSquash() * 0.26
    val stretch = minOf(0.16, abs(vy) * 0.00016)
    val tilt = (vx / 480.0).coerceIn(-1.0, 1.0) * 0.14
    context.save()
    context.translate(sx, sy + 2.0)
    context.rotate(tilt)
    context.scale((1.0 + squash - stretch) * game.getFacing(), 1.0 - squash + stretch)
    context.drawImage(spriteSheet, srcX.toDouble(), srcY.toDouble(), 160.0, 160.0, -44.0, -78.0, 88.0, 88.0)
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

private val UI_HEADER = intArrayOf(49, 97, 402, 127)
private val UI_ROW_GOLD = intArrayOf(479, 121, 258, 81)
private val UI_ROW_SILVER = intArrayOf(757, 121, 259, 81)
private val UI_ROW_BRONZE = intArrayOf(1036, 121, 258, 81)
private val UI_ROW_STD = intArrayOf(59, 333, 383, 90)
private val UI_AVATAR = intArrayOf(489, 296, 166, 165)
private val UI_TROPHY = intArrayOf(702, 291, 161, 171)
private val UI_SHIELD_SILVER = intArrayOf(905, 307, 173, 145)
private val UI_SHIELD_BRONZE = intArrayOf(1117, 307, 174, 145)
private val UI_RETRY = intArrayOf(279, 526, 157, 157)

private fun activeUiKit(): HTMLImageElement = when (game.getEra()) {
    VerticalGameModel.Era.MOLTEN -> uiMolten
    VerticalGameModel.Era.ICE -> uiIce
    VerticalGameModel.Era.ORBIT, VerticalGameModel.Era.ASTEROID -> uiOrbit
}

private fun drawUi(kit: HTMLImageElement, r: IntArray, x: Double, y: Double, w: Double, h: Double) {
    if (!kit.complete || kit.naturalWidth == 0) return
    context.drawImage(kit, r[0].toDouble(), r[1].toDouble(), r[2].toDouble(), r[3].toDouble(), x, y, w, h)
}

private fun drawStartOverlay() {
    // Unified widescreen backdrop using orbit_sky so the Game Cover blends seamlessly (zero hard box!)
    context.fillStyle = "#0b1630"
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    if (orbitSky.complete && orbitSky.naturalWidth > 0) {
        context.drawImage(orbitSky, 0.0, 0.0, orbitSky.naturalWidth.toDouble(), 440.0, 0.0, 0.0, WIDTH, HEIGHT)
    }
    if (gameCover.complete && gameCover.naturalWidth > 0) {
        val ch = HEIGHT
        val cw = ch * (gameCover.naturalWidth.toDouble() / gameCover.naturalHeight.toDouble())
        val cx = 24.0
        context.drawImage(gameCover, cx, 0.0, cw, ch)
        // Soft right-edge fade so the cover illustration melts organically into the starry sky
        val fadeR = context.createLinearGradient(cx + cw - 90.0, 0.0, cx + cw + 8.0, 0.0)
        fadeR.addColorStop(0.0, "rgba(11,22,48,0.0)")
        fadeR.addColorStop(1.0, "rgba(11,22,48,0.96)")
        context.fillStyle = fadeR
        context.fillRect(cx + cw - 90.0, 0.0, 100.0, HEIGHT)
        val fadeL = context.createLinearGradient(cx, 0.0, cx + 36.0, 0.0)
        fadeL.addColorStop(0.0, "rgba(11,22,48,0.85)")
        fadeL.addColorStop(1.0, "rgba(11,22,48,0.0)")
        context.fillStyle = fadeL
        context.fillRect(cx, 0.0, 38.0, HEIGHT)
    }
    // Subtle dark atmospheric veil on the right side for crisp readability
    val panelFade = context.createLinearGradient(410.0, 0.0, 560.0, 0.0)
    panelFade.addColorStop(0.0, "rgba(8,14,32,0.0)")
    panelFade.addColorStop(1.0, "rgba(8,14,32,0.72)")
    context.fillStyle = panelFade
    context.fillRect(410.0, 0.0, WIDTH - 410.0, HEIGHT)

    val rx = 696.0
    context.asDynamic().textAlign = "center"
    context.font = "900 20px system-ui, sans-serif"
    context.fillStyle = "#ffdf78"
    context.fillText("ENDLESS VERTICAL CLIMB", rx, 134.0)
    context.font = "700 13px system-ui, sans-serif"
    context.fillStyle = "#cbd5e1"
    context.fillText("MOLTEN  →  180m ICE  →  380m ORBIT  →  520m ASTEROIDS", rx, 162.0)

    // #1 High Score trophy badge aligned cleanly to the 3 recessed slots
    val top = loadBoard().firstOrNull()
    val bx = rx - 160.0
    val by = 192.0
    drawUi(uiMolten, UI_ROW_GOLD, bx, by, 320.0, 56.0)
    drawUi(uiMolten, UI_TROPHY, bx + 26.0, by + 10.0 + sin(clock * 4.0) * 1.5, 34.0, 36.0)
    if (top != null) {
        context.asDynamic().textAlign = "center"
        context.font = "900 14px ui-monospace, monospace"
        context.fillStyle = "#ffdf78"
        context.fillText(top.initials, bx + 126.0, by + 33.0)
        context.font = "800 13px ui-monospace, monospace"
        context.fillStyle = "#ffffff"
        context.fillText("${top.meters}m · ${top.score}", bx + 232.0, by + 33.0)
    } else {
        context.asDynamic().textAlign = "center"
        context.font = "900 14px ui-monospace, monospace"
        context.fillStyle = "#ffdf78"
        context.fillText("#1", bx + 126.0, by + 33.0)
        context.font = "800 12px ui-monospace, monospace"
        context.fillStyle = "#cbd5e1"
        context.fillText("NO RECORD YET", bx + 232.0, by + 33.0)
    }

    // Pulsing sculpted Molten-gold PLAY [SPACE] plaque (matches the molten-gold INKY logo!)
    val pulse = 1.0 + 0.04 * sin(clock * 5.2)
    context.save()
    context.translate(rx, 318.0)
    context.scale(pulse, pulse)
    drawUi(uiMolten, UI_HEADER, -150.0, -42.0, 300.0, 84.0)
    context.asDynamic().textAlign = "center"
    context.font = "900 20px system-ui, sans-serif"
    context.fillStyle = "rgba(0,0,0,0.65)"
    context.fillText("PLAY   [SPACE]", 1.0, 8.0)
    context.fillStyle = "#ffffff"
    context.fillText("PLAY   [SPACE]", 0.0, 7.0)
    context.restore()

    context.asDynamic().textAlign = "center"
    context.font = "700 13px system-ui, sans-serif"
    context.fillStyle = "#e2e8f0"
    context.fillText("← / → MOVE (WRAPS)  ·  SPACE AIR-JUMP  ·  SHIFT DASH", rx, 408.0)
    context.font = "600 12px system-ui, sans-serif"
    context.fillStyle = "#7ef4ff"
    context.fillText("GRAB CYAN CRYSTALS TO FREEZE TIME & THE RISING VOID", rx, 434.0)
}

private fun drawHud() {
    val kit = activeUiKit()
    // Left sculpted Era + Height plaque
    drawUi(kit, UI_HEADER, 14.0, 8.0, 274.0, 62.0)
    context.asDynamic().textAlign = "center"
    context.fillStyle = "#ffffff"
    context.font = "900 15px system-ui, sans-serif"
    val eraName = when (game.getEra()) {
        VerticalGameModel.Era.MOLTEN -> "MOLTEN ERA"
        VerticalGameModel.Era.ICE -> "ICE AGE"
        VerticalGameModel.Era.ORBIT -> "ORBIT ERA"
        VerticalGameModel.Era.ASTEROID -> "ASTEROID FIELD"
    }
    context.fillText("$eraName · ${game.getHeightMeters()}m", 151.0, 44.0)

    // Center milestone indicator
    context.font = "800 13px system-ui, sans-serif"
    val nextGoal = when {
        game.isCosmicModeUnlocked() -> "COSMIC OVERDRIVE · 4x SCORE!"
        game.getEra() == VerticalGameModel.Era.MOLTEN -> "NEXT: ${VerticalGameModel.ICE_ERA_METERS}m ICE AGE"
        game.getEra() == VerticalGameModel.Era.ICE -> "NEXT: ${VerticalGameModel.ORBIT_ERA_METERS}m ORBIT"
        game.getEra() == VerticalGameModel.Era.ORBIT -> "NEXT: ${VerticalGameModel.ASTEROID_ERA_METERS}m ASTEROIDS"
        else -> "DEEP SPACE · 3x SCORE!"
    }
    context.fillStyle = "rgba(8,14,32,0.72)"
    context.fillRect(WIDTH * 0.5 - 122.0, 22.0, 244.0, 30.0)
    context.strokeStyle = "rgba(126,244,255,0.45)"
    context.lineWidth = 1.5
    context.strokeRect(WIDTH * 0.5 - 122.0, 22.0, 244.0, 30.0)
    context.fillStyle = "#7ef4ff"
    context.fillText(nextGoal, WIDTH * 0.5, 42.0)

    // Right sculpted Score + Combo plaque
    drawUi(kit, UI_HEADER, WIDTH - 288.0, 8.0, 274.0, 62.0)
    context.fillStyle = "#ffdf78"
    context.font = "900 16px system-ui, sans-serif"
    val comboTxt = if (game.getCombo() > 1) " x${game.getCombo().coerceAtMost(5)}" else ""
    context.fillText("SCORE ${game.getScore()}$comboTxt", WIDTH - 151.0, 44.0)
}

private fun drawWarpEffect() {
    val wt = game.getWarpTimerSeconds()
    // Intensity ramps smoothly down to 0 as Inky decelerates out of warp onto the platform (zero white flash!)
    val intensity = (wt / 0.65).coerceIn(0.0, 1.0)
    // Blazing lightspeed vertical cyan/gold star-streaks that taper off naturally
    for (i in 0 until 26) {
        val sx = ((i * 37.0 + sin(clock * 3.0 + i) * 14.0) % WIDTH + WIDTH) % WIDTH
        val sy = ((clock * (600.0 + 1300.0 * intensity) + i * 97.0) % (HEIGHT + 160.0)) - 160.0
        val alpha = (0.78 * intensity).coerceIn(0.0, 0.85)
        context.fillStyle = if (i % 3 == 0) "rgba(255,223,120,$alpha)" else "rgba(0,210,255,$alpha)"
        context.fillRect(sx, sy, 3.0, (24.0 + 70.0 * intensity) + (i % 4) * 18.0 * intensity)
    }
    // Soft organic fading starlight orbs trailing behind Inky (no harsh geometric rectangle!)
    val ix = game.getPlayerX()
    val iy = worldToScreenY(game.getPlayerY())
    if (intensity > 0.05) {
        for (k in 1..6) {
            val frac = 1.0 - k / 7.0
            val oy = iy + k * 16.0 * intensity
            val ox = ix + sin(clock * 18.0 + k * 1.4) * (4.0 * k * 0.35)
            val r = (12.0 - k * 1.4) * intensity
            context.fillStyle = if (k % 2 == 0) "rgba(255,230,145,${0.42 * frac * intensity})" else "rgba(126,244,255,${0.48 * frac * intensity})"
            context.beginPath()
            context.arc(ox, oy, max(1.5, r), 0.0, PI * 2.0)
            context.fill()
        }
    }
    context.asDynamic().textAlign = "center"
    context.font = "900 20px system-ui, sans-serif"
    context.fillStyle = "rgba(255,223,120,${0.35 + 0.65 * intensity})"
    context.fillText("COSMIC HYPER-WARP!", WIDTH * 0.5, 92.0)
}

private fun drawSecretEnding() {
    val cel = secretCelestial
    val t = secretSceneTime
    // 1. Live starry cosmos backdrop
    context.fillStyle = "#060e24"
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    if (orbitSky.complete && orbitSky.naturalWidth > 0) {
        context.drawImage(orbitSky, 0.0, 0.0, orbitSky.naturalWidth.toDouble(), 440.0, 0.0, 0.0, WIDTH, HEIGHT)
    }

    // 2. Soft breathing golden celestial radiance from top-center
    val rayAlpha = (0.18 + 0.06 * sin(clock * 2.2)) * (t / 0.8).coerceIn(0.0, 1.0)
    val glow = context.createRadialGradient(WIDTH * 0.5, 40.0, 16.0, WIDTH * 0.5, 160.0, 390.0)
    glow.addColorStop(0.0, "rgba(255,235,165,$rayAlpha)")
    glow.addColorStop(0.55, "rgba(255,215,120,${rayAlpha * 0.32})")
    glow.addColorStop(1.0, "rgba(255,215,120,0.0)")
    context.fillStyle = glow
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)

    // 3. Staggered animated entrance + orbital bobbing for all 7 clean-cut celestial planets
    val planets = arrayOf(
        intArrayOf(35, 84, 149, 151),
        intArrayOf(208, 79, 163, 162),
        intArrayOf(393, 80, 179, 161),
        intArrayOf(560, 28, 222, 256),
        intArrayOf(756, 76, 220, 164),
        intArrayOf(974, 81, 172, 159),
        intArrayOf(1155, 79, 160, 161),
    )
    val arcX = doubleArrayOf(165.0, 225.0, 325.0, 480.0, 645.0, 745.0, 800.0)
    val arcY = doubleArrayOf(275.0, 185.0, 118.0, 96.0, 126.0, 195.0, 282.0)
    val sizes = doubleArrayOf(56.0, 64.0, 68.0, 94.0, 98.0, 70.0, 62.0)
    if (cel.complete && cel.naturalWidth > 0) {
        for (i in planets.indices) {
            val appear = ((t - 0.35 - i * 0.12) / 0.45).coerceIn(0.0, 1.0)
            if (appear <= 0.01) continue
            val ease = 1.0 - (1.0 - appear) * (1.0 - appear)
            val r = planets[i]
            val bob = sin(clock * 1.7 + i * 0.9) * 5.0
            val w = sizes[i] * ease
            val h = w * (r[3].toDouble() / r[2].toDouble())
            val px = arcX[i]
            val py = arcY[i] + bob + (1.0 - ease) * 28.0
            // Soft radial glow halo behind each planet
            val pg = context.createRadialGradient(px, py, w * 0.2, px, py, w * 0.72)
            pg.addColorStop(0.0, "rgba(255,232,165,${0.26 * ease})")
            pg.addColorStop(1.0, "rgba(255,232,165,0.0)")
            context.fillStyle = pg
            context.beginPath()
            context.arc(px, py, w * 0.72, 0.0, PI * 2.0)
            context.fill()
            context.globalAlpha = ease
            context.drawImage(cel, r[0].toDouble(), r[1].toDouble(), r[2].toDouble(), r[3].toDouble(), px - w / 2.0, py - h / 2.0, w, h)
            context.globalAlpha = 1.0
        }

        // 4. Drifting celestial clouds framing bottom corners
        val cloudDrift = sin(clock * 0.75) * 12.0
        context.drawImage(cel, 324.0, 342.0, 216.0, 118.0, -24.0 + cloudDrift, HEIGHT - 138.0, 254.0, 138.0)
        context.drawImage(cel, 568.0, 341.0, 213.0, 118.0, WIDTH - 230.0 - cloudDrift, HEIGHT - 138.0, 254.0, 138.0)

        // 5. Golden Celestial Altar rises gently into center
        val altarAppear = (t / 0.65).coerceIn(0.0, 1.0)
        val altarEase = 1.0 - (1.0 - altarAppear) * (1.0 - altarAppear)
        val altarBob = sin(clock * 2.0) * 4.0
        val altarY = 284.0 + altarBob + (1.0 - altarEase) * 90.0
        context.drawImage(cel, 30.0, 313.0, 267.0, 168.0, WIDTH * 0.5 - 105.0, altarY, 210.0, 132.0)

        // 6. Orbiting golden sparkles around the altar
        for (i in 0 until 8) {
            val ang = clock * 1.3 + i * (PI / 4.0)
            val sx = WIDTH * 0.5 + kotlin.math.cos(ang) * 112.0
            val sy = altarY + 12.0 + sin(ang) * 38.0
            val sc = (12.0 + 7.0 * sin(clock * 4.2 + i)) * altarEase
            context.drawImage(cel, 107.0, 563.0, 107.0, 118.0, sx - sc / 2.0, sy - sc / 2.0, sc, sc)
        }
    }

    // 7. Inky lightspeed arrival -> squash-and-bounce landing -> happy idle celebration!
    if (spriteSheet.complete && spriteSheet.naturalWidth > 0) {
        val arrive = (t / 0.75).coerceIn(0.0, 1.0)
        val easeOut = 1.0 - (1.0 - arrive) * (1.0 - arrive) * (1.0 - arrive)
        val altarBob = sin(clock * 2.0) * 4.0
        val landY = 258.0 + altarBob
        val inkyY = if (arrive < 1.0) (HEIGHT + 40.0) + (landY - (HEIGHT + 40.0)) * easeOut else landY - abs(sin((t - 0.75) * 3.8)) * 8.0
        val squash = if (t in 0.72..1.05) sin(((t - 0.72) / 0.33) * PI) * 0.24 else 0.0
        val stretch = if (arrive < 1.0) (1.0 - arrive) * 0.45 else 0.0
        // Fading lightspeed comet trail behind Inky during arrival
        if (arrive < 1.0) {
            context.fillStyle = "rgba(0,210,255,${(1.0 - arrive) * 0.65})"
            context.fillRect(WIDTH * 0.5 - 12.0, inkyY + 46.0, 24.0, (1.0 - arrive) * 180.0)
        }
        val frame = if (arrive < 1.0) 17 else ((clock * 8.0).toInt().mod(6))
        val srcX = (frame % CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
        val srcY = (frame / CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
        context.save()
        context.translate(WIDTH * 0.5, inkyY + 46.0)
        context.scale(1.0 + squash - stretch * 0.5, 1.0 - squash + stretch)
        context.drawImage(spriteSheet, srcX.toDouble(), srcY.toDouble(), 160.0, 160.0, -46.0, -46.0, 92.0, 92.0)
        context.restore()
    }

    // 8. Smooth arrival white-gold flash dissolve (0.0s -> 0.55s)
    if (t < 0.55) {
        val flash = 1.0 - (t / 0.55)
        context.fillStyle = "rgba(255,248,225,${flash * flash * 0.90})"
        context.fillRect(0.0, 0.0, WIDTH, HEIGHT)
    }

    // 9. Fade in the bottom celestial initials banner after Inky lands (1.1s+)
    val uiAlpha = ((t - 1.05) / 0.55).coerceIn(0.0, 1.0)
    if (uiAlpha <= 0.01) return
    context.save()
    context.globalAlpha = uiAlpha
    context.fillStyle = "rgba(6,14,32,0.88)"
    context.fillRect(160.0, 424.0, 640.0, 98.0)
    context.strokeStyle = "rgba(255,223,120,0.65)"
    context.lineWidth = 2.0
    context.strokeRect(160.0, 424.0, 640.0, 98.0)

    context.asDynamic().textAlign = "center"
    context.font = "900 15px system-ui, sans-serif"
    context.fillStyle = "#ffdf78"
    context.fillText("SECRET ENDING · COSMOS REACHED!  (+5000 BONUS · ${game.getScore()} PTS)", WIDTH * 0.5, 450.0)

    val inits = game.getInitials()
    val cur = game.getInitialsCursor()
    for (i in 0 until 3) {
        val bx = WIDTH * 0.5 - 120.0 + i * 48.0
        val by = 462.0
        val active = i == cur
        context.fillStyle = if (active) "rgba(0,174,239,0.25)" else "rgba(12,22,44,0.92)"
        context.fillRect(bx, by, 38.0, 36.0)
        context.strokeStyle = if (active) "#ffdf78" else "rgba(148,163,184,0.5)"
        context.lineWidth = if (active) 2.5 else 1.5
        context.strokeRect(bx, by, 38.0, 36.0)
        context.font = "900 20px ui-monospace, monospace"
        context.fillStyle = if (active) "#ffdf78" else "#ffffff"
        context.fillText(inits[i].toString(), bx + 19.0, by + 25.0)
    }
    context.asDynamic().textAlign = "left"
    context.font = "800 13px system-ui, sans-serif"
    context.fillStyle = "#7ef4ff"
    context.fillText("ENTER OR CLICK TO SAVE ★", WIDTH * 0.5 + 36.0, 486.0)
    context.restore()
}

private fun drawGameOver() {
    val isSecret = game.getState() == VerticalGameModel.State.SECRET_ENDING
    val kit = if (isSecret) uiOrbit else activeUiKit()
    context.fillStyle = if (isSecret) "rgba(6,16,38,0.92)" else "rgba(4,8,22,0.94)"
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)

    // Left panel: Sculpted Header, Avatar Frame + Inky, Initials, Pulsing Retry Button
    drawUi(kit, UI_HEADER, 118.0, 56.0, 360.0, 82.0)
    context.asDynamic().textAlign = "center"
    context.font = "900 17px system-ui, sans-serif"
    val titleTxt = if (isSecret) "SECRET ENDING · VOID ESCAPED!" else "CONSUMED BY THE VOID"
    context.fillStyle = "rgba(0,0,0,0.65)"
    context.fillText(titleTxt, 299.0, 104.0)
    context.fillStyle = if (isSecret) "#ffdf78" else "#ffffff"
    context.fillText(titleTxt, 298.0, 103.0)

    context.font = "800 16px system-ui, sans-serif"
    context.fillStyle = if (isSecret) "#ffdf78" else "#7ef4ff"
    val subTxt = if (isSecret) "COSMOS REACHED (+5000 BONUS) · ${game.getScore()} PTS" else "${game.getHeightMeters()}m   ·   ${game.getScore()} PTS"
    context.fillText(subTxt, 298.0, 164.0)

    drawUi(kit, UI_AVATAR, 234.0, 184.0, 128.0, 128.0)
    if (isSecret) {
        val bob = sin(clock * 3.5) * 5.0
        drawUi(uiOrbit, UI_TROPHY, 258.0, 206.0 + bob, 80.0, 84.0)
    } else if (hurtBody.complete && hurtBody.naturalWidth > 0) {
        val bob = sin(clock * 2.5) * 4.0
        val dx = 258.0
        val dy = 210.0 + bob
        context.drawImage(hurtBody, dx, dy, 80.0, 80.0)
        if (hurtEyes.complete && hurtEyes.naturalWidth > 0) {
            val ef = ((clock * 9.0).toInt()).mod(16)
            context.drawImage(hurtEyes, (ef % 4) * 200.0, (ef / 4) * 200.0, 200.0, 200.0, dx + 20.0, dy + 34.0, 44.0, 28.0)
        }
    }

    // Clear 3-slot arcade initials input with glowing active cursor
    context.asDynamic().textAlign = "center"
    context.font = "800 11px system-ui, sans-serif"
    context.fillStyle = "#7ef4ff"
    context.fillText("ENTER YOUR INITIALS (A–Z)", 298.0, 326.0)
    val inits = game.getInitials()
    val cur = game.getInitialsCursor()
    for (i in 0 until 3) {
        val bx = 298.0 - 76.0 + i * 56.0
        val by = 336.0
        val active = i == cur
        context.fillStyle = if (active) "rgba(0,174,239,0.22)" else "rgba(12,22,44,0.92)"
        context.fillRect(bx, by, 44.0, 42.0)
        context.strokeStyle = if (active) "#00AEEF" else "rgba(148,163,184,0.45)"
        context.lineWidth = if (active) 2.5 else 1.5
        context.strokeRect(bx, by, 44.0, 42.0)
        context.font = "900 24px ui-monospace, monospace"
        context.fillStyle = if (active) "#ffdf78" else "#ffffff"
        context.fillText(inits[i].toString(), bx + 22.0, by + 29.0)
        if (active && sin(clock * 8.0) > 0.0) {
            context.fillStyle = "#00AEEF"
            context.fillRect(bx + 10.0, by + 35.0, 24.0, 3.0)
        }
    }

    val rp = 1.0 + 0.06 * sin(clock * 5.0)
    context.save()
    context.translate(298.0, 426.0)
    context.scale(rp, rp)
    drawUi(kit, UI_RETRY, -30.0, -30.0, 60.0, 60.0)
    context.restore()
    context.font = "700 12px system-ui, sans-serif"
    context.fillStyle = "#cbd5e1"
    context.fillText("PRESS ENTER OR CLICK RETRY TO SAVE", 298.0, 480.0)

    // Right panel: Sculpted Era-Adaptive Top-5 Scoreboard aligned cleanly to the 3 recessed slots
    drawUi(kit, UI_HEADER, 536.0, 56.0, 320.0, 74.0)
    context.font = "900 16px system-ui, sans-serif"
    context.fillStyle = "rgba(0,0,0,0.65)"
    context.fillText("ARCADE TOP 5", 697.0, 100.0)
    context.fillStyle = "#ffdf78"
    context.fillText("ARCADE TOP 5", 696.0, 99.0)

    val board = loadBoard()
    if (board.isEmpty()) {
        drawUi(kit, UI_ROW_GOLD, 536.0, 148.0, 320.0, 56.0)
        drawUi(kit, UI_TROPHY, 562.0, 158.0, 34.0, 36.0)
        context.asDynamic().textAlign = "center"
        context.font = "900 14px ui-monospace, monospace"
        context.fillStyle = "#ffdf78"
        context.fillText("#1", 662.0, 181.0)
        context.font = "800 12px ui-monospace, monospace"
        context.fillStyle = "#cbd5e1"
        context.fillText("BE THE FIRST!", 768.0, 181.0)
    } else {
        board.forEachIndexed { idx, e ->
            val ry = 148.0 + idx * 66.0
            val rowSprite = when (idx) {
                0 -> UI_ROW_GOLD
                1 -> UI_ROW_SILVER
                2 -> UI_ROW_BRONZE
                else -> UI_ROW_STD
            }
            drawUi(kit, rowSprite, 536.0, ry, 320.0, 56.0)
            val badgeBounce = if (idx == 0) sin(clock * 4.5) * 2.0 else 0.0
            // Slot 1 (left compartment): Trophy / Shield for 1-3, Rank # for 4-5
            val isStd = idx >= 3
            when (idx) {
                0 -> drawUi(kit, UI_TROPHY, 562.0, ry + 10.0 + badgeBounce, 34.0, 36.0)
                1 -> drawUi(kit, UI_SHIELD_SILVER, 562.0, ry + 13.0, 34.0, 29.0)
                2 -> drawUi(kit, UI_SHIELD_BRONZE, 562.0, ry + 13.0, 34.0, 29.0)
                else -> {
                    context.asDynamic().textAlign = "center"
                    context.font = "900 13px ui-monospace, monospace"
                    context.fillStyle = "#94a3b8"
                    context.fillText("#${idx + 1}", 568.0, ry + 33.0)
                }
            }
            // Middle compartment: 3-letter Initials
            context.asDynamic().textAlign = "center"
            context.font = "900 14px ui-monospace, monospace"
            context.fillStyle = if (idx == 0) "#ffdf78" else "#f1f5f9"
            context.fillText(e.initials, if (isStd) 680.0 else 662.0, ry + 33.0)
            // Right compartment: Height & Score centered cleanly inside the right recessed box
            context.asDynamic().textAlign = "center"
            context.font = if (isStd) "800 11px ui-monospace, monospace" else "800 13px ui-monospace, monospace"
            context.fillStyle = if (idx == 0) "#ffdf78" else "#cbd5e1"
            val scoreStr = if (isStd) "${e.meters}m ${e.score}" else "${e.meters}m · ${e.score}"
            context.fillText(scoreStr, if (isStd) 795.0 else 768.0, ry + 33.0)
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
