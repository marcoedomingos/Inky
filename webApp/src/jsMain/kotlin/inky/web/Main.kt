package inky.web

import inky.CharacterAnimation
import inky.GameModel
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
private const val GROUND_Y = 430.0

private val game = GameModel()
private lateinit var canvas: HTMLCanvasElement
private lateinit var context: CanvasRenderingContext2D
private lateinit var spriteSheet: HTMLImageElement
private lateinit var moltenTiles: HTMLImageElement
private lateinit var moltenSky: HTMLImageElement
private lateinit var moltenRocks: HTMLImageElement
private lateinit var actionButton: HTMLButtonElement
private lateinit var continueButton: HTMLButtonElement
private lateinit var status: HTMLElement
private lateinit var initialsOutput: HTMLElement

private var previousFrame: Double? = null
private var presentationTime = 0.0
private var lastAnnouncedStatus = ""
private var leftHeld = false
private var rightHeld = false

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
    moltenTiles = document.createElement("img") as HTMLImageElement
    moltenTiles.src = "drawable-nodpi/molten_tiles.png"
    moltenSky = document.createElement("img") as HTMLImageElement
    moltenSky.src = "drawable-nodpi/molten_sky.png"
    moltenRocks = document.createElement("img") as HTMLImageElement
    moltenRocks.src = "drawable-nodpi/molten_rocks.png"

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
    spriteSheet.onload = { _: Event -> render() }

    render()
    window.requestAnimationFrame(::frame)
}

private fun act() {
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
            game.advance(delta)
        }
        render()
    } else {
        previousFrame = null
    }
    window.requestAnimationFrame(::frame)
}

private fun render() {
    drawWorld()
    drawHud()
    updateControls()
}

private fun drawWorld() {
    context.clearRect(0.0, 0.0, WIDTH, HEIGHT)
    val phase = game.getPhase()
    val elapsed = game.getPhaseElapsed()
    val sky = when (phase) {
        GameModel.Phase.WHITE_VOID -> "#ffffff"
        GameModel.Phase.MOLTEN_ERA -> "#f6a66f"
        GameModel.Phase.FALLING -> "#75bce8"
        GameModel.Phase.ICE_AGE -> "#a9d8f1"
        GameModel.Phase.REVEAL, GameModel.Phase.RESULTS, GameModel.Phase.GAME_OVER -> "#081334"
    }
    context.fillStyle = sky
    context.fillRect(0.0, 0.0, WIDTH, HEIGHT)

    when (phase) {
        GameModel.Phase.WHITE_VOID -> {
            drawMoltenBackdrop(game.getMoltenReveal())
            drawVoidTriggers()
            drawExitFlag()
        }
        GameModel.Phase.MOLTEN_ERA -> {
            drawMoltenBackdrop(1.0)
            drawMoltenHazards()
        }
        GameModel.Phase.FALLING -> {
            drawSkyAndClouds("#5aa5dc")
            drawClouds()
            drawGround("#c8d9e7")
            if (game.isSnowPileBuilt()) drawSnowPile()
        }
        GameModel.Phase.ICE_AGE -> {
            drawSkyAndClouds("#a8dcf3")
            drawHills("#e8f5fb", "#b8d9e8")
            drawGround("#d8edf7")
            drawIceHazards()
            drawMemoryOrbs()
            drawExitFlag()
        }
        GameModel.Phase.REVEAL, GameModel.Phase.RESULTS, GameModel.Phase.GAME_OVER -> {
            drawStars()
            drawPlanets()
        }
    }

    if (phase != GameModel.Phase.RESULTS && phase != GameModel.Phase.GAME_OVER) {
        drawCharacter()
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
 * Molten Era scenery: night-sky and rock parallax layers plus the tiled ground. In the White Void, [reveal] fades
 * the layers in one memory at a time: ground first, then the rocks, then the sky.
 */
private fun drawMoltenBackdrop(reveal: Double) {
    val ground = (reveal * 3.0).coerceIn(0.0, 1.0)
    val rocks = (reveal * 3.0 - 1.0).coerceIn(0.0, 1.0)
    val sky = (reveal * 3.0 - 2.0).coerceIn(0.0, 1.0)
    val camera = game.getCameraDistance() * 312.5
    context.globalAlpha = sky
    drawParallax(moltenSky, camera * 0.1)
    context.globalAlpha = rocks
    drawParallax(moltenRocks, camera * 0.4)
    context.globalAlpha = ground
    drawMoltenTiles()
    context.globalAlpha = 1.0
}

private fun drawParallax(image: HTMLImageElement, scroll: Double) {
    if (!image.complete || image.naturalWidth == 0) return
    val width = WIDTH + 1.0
    val offset = scroll % width
    context.drawImage(image, -offset, 0.0, width, HEIGHT)
    context.drawImage(image, width - offset, 0.0, width, HEIGHT)
}

private fun drawVoidTriggers() {
    val positions = game.getVoidTriggerPositions()
    for (index in positions.indices) {
        if (game.isVoidTriggerFound(index)) continue
        val x = levelPx(positions[index])
        context.fillStyle = "#ff8a3d"
        context.globalAlpha = 0.6 + sin(presentationTime * 3.0 + index) * 0.3
        context.beginPath()
        context.arc(x, GROUND_Y - 40.0 - sin(presentationTime * 2.0 + index) * 5.0, 9.0, 0.0, PI * 2.0)
        context.fill()
        context.globalAlpha = 1.0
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
    for (index in 0..18) {
        val x = index * 83.0 - (game.getCameraDistance() * 312.5) % 83.0
        context.fillRect(x, GROUND_Y + 18.0 + index % 3 * 20.0, 34.0, 3.0)
    }
}

private fun drawMoltenTiles() {
    if (!moltenTiles.complete || moltenTiles.naturalWidth == 0) {
        drawGround("#d8edf7")
        return
    }
    val size = 48.0
    val tile = MoltenTileset.TILE_SIZE.toDouble()
    val scroll = game.getCameraDistance() * MoltenTileset.SCROLL_TILES_PER_SECOND * size
    val firstColumn = kotlin.math.floor(scroll / size).toInt()
    val offset = scroll - firstColumn * size
    var row = 0
    while (GROUND_Y + row * size < HEIGHT) {
        var column = 0
        while (column * size - offset < WIDTH) {
            val index = MoltenTileset.tileIndex(firstColumn + column, row)
            val sx = (index % MoltenTileset.COLUMNS) * tile
            val sy = (index / MoltenTileset.COLUMNS) * tile
            context.drawImage(moltenTiles, sx, sy, tile, tile, column * size - offset, GROUND_Y + row * size, size + 0.5, size + 0.5)
            column++
        }
        row++
    }
}

/** Canvas x of a level position, using the same mapping as Inky's sprite. */
private fun levelPx(levelX: Double): Double = 250.0 * game.levelToScreenX(levelX) / 0.32

private fun drawMoltenHazards() {
    val gapWidth = levelPx(GameModel.HAZARD_WIDTH) - levelPx(0.0)
    for (start in game.getHazardStarts()) {
        val x = levelPx(start)
        if (x > -gapWidth && x < WIDTH) {
            context.fillStyle = "#ff692f"
            context.fillRect(x, GROUND_Y, gapWidth, HEIGHT - GROUND_Y)
            context.fillStyle = "#ffb04b"
            for (index in 0..3) {
                context.beginPath()
                context.arc(x + 15.0 + index * gapWidth / 4.0, 450.0 + sin(presentationTime * 4.0 + index) * 6.0, 8.0, 0.0, PI * 2.0)
                context.fill()
            }
        }
    }
    val geyserX = levelPx(game.getLevelLength())
    context.fillStyle = "#73d7ee"
    context.beginPath()
    context.arc(geyserX, GROUND_Y - 9.0, 16.0, PI, 0.0)
    context.fill()
    context.fillStyle = "#d8f9ff"
    context.fillRect(geyserX - 6.0, GROUND_Y - 45.0 - sin(presentationTime * 6.0) * 8.0, 12.0, 36.0)
}

private fun drawIceHazards() {
    for (start in game.getHazardStarts()) {
        val x = levelPx(start + GameModel.HAZARD_WIDTH / 2.0)
        if (x < -60.0 || x > WIDTH + 60.0) continue
        context.fillStyle = "#f3fcff"
        context.beginPath()
        context.moveTo(x - 12.0, GROUND_Y - 110.0)
        context.lineTo(x + 12.0, GROUND_Y - 110.0)
        context.lineTo(x, GROUND_Y - 50.0)
        context.closePath()
        context.fill()
        context.fillStyle = "#8ab6ca"
        context.beginPath()
        context.arc(x, GROUND_Y - 19.0, 24.0, 0.0, PI * 2.0)
        context.fill()
    }
}

private fun drawExitFlag() {
    val x = levelPx(game.getLevelLength())
    if (x < -40.0 || x > WIDTH + 40.0) return
    context.fillStyle = "#46607a"
    context.fillRect(x - 3.0, GROUND_Y - 110.0, 6.0, 110.0)
    context.fillStyle = "#ffd65c"
    context.beginPath()
    context.moveTo(x + 3.0, GROUND_Y - 108.0)
    context.lineTo(x + 53.0, GROUND_Y - 90.0)
    context.lineTo(x + 3.0, GROUND_Y - 72.0)
    context.closePath()
    context.fill()
}

private fun drawMemoryOrbs() {
    val positions = game.getMemoryPositions()
    for (index in positions.indices) {
        val x = levelPx(positions[index])
        if (!game.isMemoryCollected(index) && x > -20.0 && x < WIDTH + 20.0) {
            context.fillStyle = "#ffe780"
            context.beginPath()
            context.arc(x, GROUND_Y - 58.0 - sin(presentationTime * 2.0 + index) * 5.0, 10.0, 0.0, PI * 2.0)
            context.fill()
        }
    }
}

private fun drawSnowPile() {
    context.fillStyle = "#f5fcff"
    context.beginPath()
    context.ellipse(250.0, GROUND_Y + 5.0, 58.0, 22.0, 0.0, PI, PI * 2.0)
    context.fill()
}

private fun drawStars() {
    for (index in 0..70) {
        val x = (index * 137.0 + 29.0) % WIDTH
        val y = (index * 73.0 + 17.0) % 350.0
        context.globalAlpha = 0.35 + ((index * 17) % 60) / 100.0
        context.fillStyle = "#ffffff"
        context.beginPath()
        context.arc(x, y, 1.0 + index % 3, 0.0, PI * 2.0)
        context.fill()
    }
    context.globalAlpha = 1.0
}

private fun drawPlanets() {
    val colors = listOf("#59a9ff", "#db7259", "#f2cd79", "#c2bbf5", "#e4ad87", "#77d6bd", "#83a8e8", "#e89ba8", "#61a9ff")
    val orbit = presentationTime * 0.12
    colors.forEachIndexed { index, color ->
        val angle = orbit + index * (PI * 2.0 / colors.size)
        val x = 480.0 + kotlin.math.cos(angle) * (230.0 + index % 2 * 22.0)
        val y = 286.0 + sin(angle) * 115.0
        context.fillStyle = color
        context.beginPath()
        context.arc(x, y, if (index == 0) 48.0 else 21.0, 0.0, PI * 2.0)
        context.fill()
        if (index == 0) {
            context.strokeStyle = "rgba(255,255,255,.65)"
            context.lineWidth = 2.0
            context.beginPath()
            context.arc(x, y, 52.0, 0.0, PI * 2.0)
            context.stroke()
        }
    }
}

private fun drawCharacter() {
    val jumpHeight = game.getJumpHeight() * 100.0
    val frameIndex = CharacterAnimation.frameIndex(
        phase = game.getPhase(),
        airborne = game.isAirborne(),
        jumpProgress = game.getJumpProgress(),
        phaseElapsed = game.getPhaseElapsed(),
        presentationTimeSeconds = presentationTime,
        runSpeed = game.getRunSpeed(),
    )
    val x = 250.0 * game.getScreenX() / 0.32
    val y = GROUND_Y - 112.0 - jumpHeight
    if (spriteSheet.complete && spriteSheet.naturalWidth > 0) {
        val sourceX = (frameIndex % CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
        val sourceY = (frameIndex / CharacterAnimation.COLUMNS) * CharacterAnimation.FRAME_SIZE
        val squash = game.getLandingSquash() * 0.22
        val stretch = minOf(0.15, kotlin.math.abs(game.getVerticalVelocity()) * 0.04)
        val lean = if (game.isAirborne()) 0.0 else game.getRunSpeed() * 0.08
        context.save()
        context.translate(x, y + 112.0)
        context.rotate(lean)
        context.scale((1.0 + squash - stretch) * game.getFacing(), 1.0 - squash + stretch)
        context.drawImage(spriteSheet, sourceX.toDouble(), sourceY.toDouble(), 160.0, 160.0, -56.0, -112.0, 112.0, 112.0)
        context.restore()
    } else {
        context.fillStyle = "#168cf4"
        context.beginPath()
        context.arc(x, y + 56.0, 42.0, 0.0, PI * 2.0)
        context.fill()
    }
    if (game.hasWaterHat()) {
        context.fillStyle = "rgba(220,249,255,.88)"
        context.beginPath()
        context.ellipse(x, y + 12.0, 34.0, 13.0, 0.0, PI, PI * 2.0)
        context.fill()
        context.beginPath()
        context.arc(x, y + 12.0, 18.0, PI, PI * 2.0)
        context.fill()
    }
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
    context.fillText("$timer    MEMORY ${game.getMemoryPercent()}%    SCORE ${game.getScore()}    LIVES ${game.getLives()}", 36.0, 59.0)
    context.asDynamic().textAlign = "right"
    context.font = "700 16px system-ui, sans-serif"
    context.fillText("${game.getCollectedMemories()}/${GameModel.MEMORY_TOTAL} MEMORIES", 920.0, 42.0)

    if (game.getPhase() == GameModel.Phase.WHITE_VOID) {
        context.asDynamic().textAlign = "center"
        context.font = "700 18px system-ui, sans-serif"
        context.fillStyle = "#47546b"
        context.fillText("LEVEL 1 · THE VOID · ←/→ MOVE · SPACE JUMP · ENTER CONTINUE", WIDTH / 2.0, 144.0)
    }

    val line = game.getNarration()
    context.asDynamic().textAlign = "center"
    context.font = "600 18px system-ui, sans-serif"
    context.fillStyle = if (game.getPhase() == GameModel.Phase.WHITE_VOID) "#33425c" else "#ffffff"
    context.fillText(line, WIDTH / 2.0, 510.0, 900.0)
    if (line != lastAnnouncedStatus) {
        status.textContent = line
        lastAnnouncedStatus = line
    }
}

private fun drawRevealTitle() {
    context.asDynamic().textAlign = "center"
    context.fillStyle = "#ffffff"
    context.font = "900 32px system-ui, sans-serif"
    context.fillText("CLOUD9", WIDTH / 2.0, 150.0)
    context.font = "700 20px system-ui, sans-serif"
    context.fillText("YOU ARE EARTH. MEMBER #3 OF CLOUD9.", WIDTH / 2.0, 185.0)
}

private fun drawEndCard() {
    val isGameOver = game.getPhase() == GameModel.Phase.GAME_OVER
    context.fillStyle = "rgba(4,10,28,.76)"
    context.fillRect(190.0, 145.0, 580.0, 270.0)
    context.asDynamic().textAlign = "center"
    context.fillStyle = "#ffffff"
    context.font = "900 38px system-ui, sans-serif"
    context.fillText(if (isGameOver) "TRY AGAIN" else "CLOUD9 RESTORED", WIDTH / 2.0, 205.0)
    context.font = "700 20px system-ui, sans-serif"
    context.fillText("TIME ${formatTime(game.getRunTimeSeconds())}     SCORE ${game.getScore()}", WIDTH / 2.0, 254.0)
    context.fillText("MEMORY: ${game.getMemoryPercent()}%", WIDTH / 2.0, 289.0)
    context.font = "900 29px ui-monospace, monospace"
    context.fillStyle = "#ffdf78"
    context.fillText(game.getInitials(), WIDTH / 2.0, 344.0)
    context.font = "600 16px system-ui, sans-serif"
    context.fillStyle = "#d8e6ff"
    context.fillText(if (isGameOver) "SPACE / TAP TO TRY AGAIN" else "TYPE 3 INITIALS · SPACE / TAP TO PLAY AGAIN", WIDTH / 2.0, 385.0)
}

private fun updateControls() {
    val phase = game.getPhase()
    val isVoid = phase == GameModel.Phase.WHITE_VOID
    continueButton.hidden = !isVoid
    actionButton.textContent = when (phase) {
        GameModel.Phase.FALLING -> "PILE SNOW"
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