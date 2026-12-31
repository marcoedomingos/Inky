package inky.android.presentation

import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import inky.CharacterAnimation
import inky.GameModel
import inky.IceProps
import inky.IceTileset
import inky.MoltenProps
import inky.MoltenTileset
import inky.android.R
import kotlinx.coroutines.isActive
import kotlin.math.min

@Preview
@Composable
private fun HoldPad(label: String, modifier: Modifier, onHeldChange: (Boolean) -> Unit) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Color(0xFF2C4A7A))
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onHeldChange(true)
                    tryAwaitRelease()
                    onHeldChange(false)
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun InkyGameScreen(gameViewModel: GameViewModel = viewModel()) {
    val state by gameViewModel.state.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val characterSprite = ImageBitmap.imageResource(R.drawable.inky_sprites)
    val jumpSprite = ImageBitmap.imageResource(R.drawable.inky_jump_sprites)
    val fallSprite = ImageBitmap.imageResource(R.drawable.inky_fall_sprites)
    val snowLandSprite = ImageBitmap.imageResource(R.drawable.inky_snow_land_sprites)
    val moltenTiles = ImageBitmap.imageResource(R.drawable.molten_tiles)
    val moltenSky = ImageBitmap.imageResource(R.drawable.molten_sky)
    val moltenRocks = ImageBitmap.imageResource(R.drawable.molten_rocks)
    val moltenLavaAnim = ImageBitmap.imageResource(R.drawable.molten_lava_anim)
    val moltenProps = ImageBitmap.imageResource(R.drawable.molten_props)
    val orbitSky = ImageBitmap.imageResource(R.drawable.orbit_sky)
    val iceTiles = ImageBitmap.imageResource(R.drawable.ice_tiles)
    val iceSky = ImageBitmap.imageResource(R.drawable.ice_sky)
    val iceRocks = ImageBitmap.imageResource(R.drawable.ice_rocks)
    val iceProps = ImageBitmap.imageResource(R.drawable.ice_props)
    val iceSnowPuff = ImageBitmap.imageResource(R.drawable.ice_snow_puff)
    var initialsEntry by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(lifecycleOwner, gameViewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var previousFrame = 0L
            while (isActive) {
                withFrameNanos { frameTime ->
                    if (previousFrame != 0L) {
                        gameViewModel.advance(min(0.1, (frameTime - previousFrame) / 1_000_000_000.0))
                    }
                    previousFrame = frameTime
                }
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF101A32)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("INKY  •  MEMORY RUN", color = Color.White, fontWeight = FontWeight.Bold)
                Text("♥ ${state.lives}    ${state.score} pts", color = Color(0xFFFFD98A))
            }
            Spacer(Modifier.height(10.dp))
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .pointerInput(state.phase) {
                        detectTapGestures(onPress = {
                            gameViewModel.pressSpace()
                            tryAwaitRelease()
                            gameViewModel.releaseSpace()
                        })
                    },
            ) {
                val sky = when (state.phase) {
                    GameModel.Phase.WHITE_VOID -> Color.White
                    GameModel.Phase.MOLTEN_ERA -> Color(0xFF0E0A10)
                    GameModel.Phase.FALLING, GameModel.Phase.ICE_AGE -> Color(0xFF0A111E)
                    else -> Color(0xFF101A3D)
                }
                drawRect(sky, size = size)
                val groundY = size.height * 0.76f
                val isFalling = state.phase == GameModel.Phase.FALLING
                val worldDrop = if (isFalling) (state.skyAltitude * size.height * 1.42).toFloat() else 0f
                val molten = state.phase == GameModel.Phase.WHITE_VOID ||
                    state.phase == GameModel.Phase.MOLTEN_ERA ||
                    (isFalling && !state.fallingGroundIceAge)
                val ice = state.phase == GameModel.Phase.ICE_AGE ||
                    (isFalling && state.fallingGroundIceAge)
                val cameraPx = (state.cameraDistance * 0.4 * size.width).toFloat()
                val layerW = maxOf(size.width.toInt(), (size.height * 16f / 9f).toInt())

                val scaleUnit = size.height / 540f
                if (isFalling) {
                    val winH = 425
                    val maxSrcY = maxOf(0, orbitSky.height - winH)
                    val srcY = ((1.0 - state.skyAltitude) * maxSrcY).toInt()
                    drawImage(
                        image = orbitSky,
                        srcOffset = IntOffset(0, srcY),
                        srcSize = IntSize(orbitSky.width, winH),
                        dstOffset = IntOffset(0, 0),
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    )
                    if (state.skyAltitude > 0.25) {
                        val boost = ((state.skyAltitude - 0.25) / 0.75).coerceIn(0.0, 1.0).toFloat()
                        for (i in 0 until 40) {
                            val h1 = (i * 0x27d4eb2d) xor (i ushr 3)
                            val h2 = (i * 0x165667b1) xor (h1 ushr 11)
                            val sx = h1.mod(size.width.toInt().coerceAtLeast(1)).toFloat()
                            val sy = h2.mod(size.height.toInt().coerceAtLeast(1)).toFloat()
                            val tw = (0.55 + 0.45 * kotlin.math.sin(state.presentationTimeSeconds * 3.2 + i * 1.7)).toFloat()
                            drawCircle(
                                color = Color.White.copy(alpha = (0.9f * boost * tw).coerceIn(0f, 1f)),
                                radius = if (i % 7 == 0) 2.5.dp.toPx() else 1.6.dp.toPx(),
                                center = Offset(sx, sy),
                            )
                        }
                    }
                }
                if (ice) {
                    val iceSkyAlpha = if (isFalling) ((0.72 - state.skyAltitude) / 0.55).coerceIn(0.0, 1.0).toFloat() else 1f
                    if (iceSkyAlpha > 0.01f) {
                        val skyScroll = cameraPx * 0.12f
                        val skyIdx = kotlin.math.floor(skyScroll / layerW).toInt()
                        val skyOff = kotlin.math.round(skyScroll - skyIdx * layerW).toInt()
                        val skyY = if (isFalling) (state.skyAltitude * 180f * scaleUnit).toInt() else 0
                        var k = 0
                        while (k * layerW - skyOff < size.width) {
                            val dx = k * layerW - skyOff
                            drawImage(image = iceSky, dstOffset = IntOffset(dx, skyY), dstSize = IntSize(layerW, size.height.toInt()), alpha = iceSkyAlpha)
                            k++
                        }
                    }
                }
                if (ice && worldDrop < size.height + 80f) {
                    val rockW = maxOf(size.width.toInt(), (groundY * 1.45f).toInt())
                    val rockH = (rockW * 9f / 16f).toInt()
                    val rockTop = (groundY + worldDrop + 32.dp.toPx() - rockH).toInt()
                    val rockScroll = cameraPx * 0.38f
                    val rockIdx = kotlin.math.floor(rockScroll / rockW).toInt()
                    val rockOff = kotlin.math.round(rockScroll - rockIdx * rockW).toInt()
                    var k = 0
                    while (k * rockW - rockOff < size.width) {
                        val dx = k * rockW - rockOff
                        drawImage(image = iceRocks, dstOffset = IntOffset(dx, rockTop), dstSize = IntSize(rockW, rockH))
                        k++
                    }
                    state.iceDecor.forEach { d ->
                        val cx = size.width * d.screenX.toFloat()
                        if (cx > -140.dp.toPx() && cx < size.width + 140.dp.toPx()) {
                            val h = (d.heightPx * scaleUnit).toFloat()
                            val w = h * (d.sprite.width.toFloat() / d.sprite.height.toFloat())
                            val bottom = groundY + worldDrop + 8.dp.toPx()
                            drawImage(iceProps, IntOffset(d.sprite.x, d.sprite.y), IntSize(d.sprite.width, d.sprite.height), IntOffset((cx - w / 2f).toInt(), (bottom - h).toInt()), IntSize(w.toInt(), h.toInt()))
                        }
                    }
                    val tilePx = size.width / MoltenTileset.TILES_PER_SCREEN
                    val scrollTiles = MoltenTileset.scrollTiles(state.cameraDistance)
                    val firstColumn = kotlin.math.floor(scrollTiles).toInt()
                    val offset = ((scrollTiles - firstColumn) * tilePx).toFloat()
                    val shiftedGround = groundY + worldDrop
                    var row = 0
                    while (shiftedGround + row * tilePx < size.height) {
                        var column = -1
                        while (column * tilePx - offset < size.width + tilePx) {
                            val index = IceTileset.tileIndex(firstColumn + column, row)
                            drawImage(
                                image = iceTiles,
                                srcOffset = IntOffset(IceTileset.sourceX(index), IceTileset.sourceY(index)),
                                srcSize = IntSize(IceTileset.sourceWidth(), IceTileset.sourceHeight(index)),
                                dstOffset = IntOffset((column * tilePx - offset).toInt(), (shiftedGround + row * tilePx).toInt()),
                                dstSize = IntSize(tilePx.toInt() + 1, tilePx.toInt() + 1),
                            )
                            column++
                        }
                        row++
                    }
                }
                if (molten) {
                    val reveal = if (isFalling) 1.0 else state.moltenReveal
                    val skyAlpha = if (isFalling) {
                        (1.0 - state.skyAltitude * 2.1).coerceIn(0.0, 1.0).toFloat()
                    } else {
                        MoltenTileset.skyAlpha(reveal).toFloat()
                    }
                    val rocksAlpha = if (isFalling) {
                        (1.0 - state.skyAltitude * 3.6).coerceIn(0.0, 1.0).toFloat()
                    } else {
                        MoltenTileset.rocksAlpha(reveal).toFloat()
                    }
                    if (skyAlpha > 0.01f) {
                        val scroll = cameraPx * 0.12f
                        val tileIdx = kotlin.math.floor(scroll / layerW).toInt()
                        val offset = kotlin.math.round(scroll - tileIdx * layerW).toInt()
                        var k = 0
                        while (k * layerW - offset < size.width) {
                            val dx = k * layerW - offset
                            drawImage(
                                image = moltenSky,
                                dstOffset = IntOffset(dx, 0),
                                dstSize = IntSize(layerW, size.height.toInt()),
                                alpha = skyAlpha,
                            )
                            k++
                        }
                    }
                    if (rocksAlpha > 0.01f) {
                        val scroll = cameraPx * 0.40f
                        val tileIdx = kotlin.math.floor(scroll / layerW).toInt()
                        val offset = kotlin.math.round(scroll - tileIdx * layerW).toInt()
                        val rockY = if (isFalling) -(worldDrop * 0.18f).toInt() else 0
                        var k = 0
                        while (k * layerW - offset < size.width) {
                            val dx = k * layerW - offset
                            drawImage(
                                image = moltenRocks,
                                dstOffset = IntOffset(dx, rockY),
                                dstSize = IntSize(layerW, size.height.toInt()),
                                alpha = rocksAlpha,
                            )
                            k++
                        }
                    }
                    if (worldDrop < size.height + 80f) {
                        val scaleUnit = size.height / 540f
                        state.moltenDecor.forEach { d ->
                            val cx = size.width * d.screenX.toFloat()
                            if (cx > -120.dp.toPx() && cx < size.width + 120.dp.toPx()) {
                                val h = (d.heightPx * scaleUnit).toFloat()
                                val w = h * (d.sprite.width.toFloat() / d.sprite.height.toFloat())
                                val bottom = groundY + worldDrop + 8.dp.toPx()
                                if (d.sprite == MoltenProps.LAVA_FALL) {
                                    drawImage(
                                        image = moltenProps,
                                        srcOffset = IntOffset(d.sprite.x, d.sprite.y + 22),
                                        srcSize = IntSize(d.sprite.width, 20),
                                        dstOffset = IntOffset((cx - w / 2f).toInt(), worldDrop.toInt()),
                                        dstSize = IntSize(w.toInt(), (bottom - worldDrop - h + 30f).toInt().coerceAtLeast(1)),
                                        alpha = 0.85f,
                                    )
                                }
                                drawImage(
                                    image = moltenProps,
                                    srcOffset = IntOffset(d.sprite.x, d.sprite.y),
                                    srcSize = IntSize(d.sprite.width, d.sprite.height),
                                    dstOffset = IntOffset((cx - w / 2f).toInt(), (bottom - h).toInt()),
                                    dstSize = IntSize(w.toInt(), h.toInt()),
                                    alpha = if (d.sprite == MoltenProps.LAVA_FALL) 0.85f else 1f,
                                )
                            }
                        }
                    }
                }
                if (molten && (isFalling || state.moltenReveal > 0.0) && worldDrop < size.height + 80f) {
                    val tileAlpha = if (isFalling) 1f else MoltenTileset.groundAlpha(state.moltenReveal).toFloat()
                    val tilePx = size.width / MoltenTileset.TILES_PER_SCREEN
                    val scrollTiles = MoltenTileset.scrollTiles(state.cameraDistance)
                    val firstColumn = kotlin.math.floor(scrollTiles).toInt()
                    val offset = ((scrollTiles - firstColumn) * tilePx).toFloat()
                    val shiftedGround = groundY + worldDrop
                    val chasms = state.chasmStarts.toDoubleArray()
                    val riverStart = state.lavaRiverStart
                    if (chasms.isNotEmpty() || riverStart.isFinite()) {
                        var col = -1
                        while (col * tilePx - offset < size.width + tilePx) {
                            if (MoltenTileset.isGapColumn(firstColumn + col, state.phaseStartDistance, chasms, GameModel.HAZARD_WIDTH, riverStart)) {
                                val startCol = col
                                while (col * tilePx - offset < size.width + tilePx * 2 &&
                                    MoltenTileset.isGapColumn(firstColumn + col, state.phaseStartDistance, chasms, GameModel.HAZARD_WIDTH, riverStart)
                                ) {
                                    col++
                                }
                                val lavaX = startCol * tilePx - offset - tilePx * 0.17f
                                val lavaW = (col - startCol) * tilePx + tilePx * 0.34f
                                val fw = MoltenProps.LAVA_ANIM_WIDTH
                                val fh = MoltenProps.LAVA_ANIM_HEIGHT
                                val dstH = tilePx * 3.16f
                                val dstY = shiftedGround - tilePx * 1.16f
                                val segTarget = tilePx * 6f
                                val segments = maxOf(1, kotlin.math.round(lavaW / segTarget).toInt())
                                val segW = lavaW / segments
                                for (s in 0 until segments) {
                                    val frame = MoltenProps.lavaFrameIndex(state.presentationTimeSeconds, firstColumn + startCol + s * 2)
                                    val dx = lavaX + s * segW
                                    val dw = if (s == segments - 1) (lavaX + lavaW - dx) else (segW + 10f)
                                    drawImage(
                                        image = moltenLavaAnim,
                                        srcOffset = IntOffset((frame % MoltenProps.LAVA_ANIM_COLUMNS) * fw, (frame / MoltenProps.LAVA_ANIM_COLUMNS) * fh),
                                        srcSize = IntSize(fw, fh),
                                        dstOffset = IntOffset(dx.toInt(), dstY.toInt()),
                                        dstSize = IntSize(dw.toInt().coerceAtLeast(1), dstH.toInt()),
                                        alpha = tileAlpha,
                                    )
                                }
                                val fillTop = dstY + dstH - 3f
                                if (fillTop < size.height) {
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            listOf(Color(0xFFC72701).copy(alpha = tileAlpha), Color(0xFF801303).copy(alpha = tileAlpha)),
                                            startY = fillTop,
                                            endY = size.height,
                                        ),
                                        topLeft = Offset(lavaX, fillTop),
                                        size = Size(lavaW, size.height - fillTop),
                                    )
                                }
                            } else {
                                col++
                            }
                        }
                    }
                    var row = 0
                    while (shiftedGround + row * tilePx < size.height) {
                        var column = -1
                        while (column * tilePx - offset < size.width + tilePx) {
                            val index = MoltenTileset.tileIndex(firstColumn + column, row, state.phaseStartDistance, chasms, riverStart)
                            if (index >= 0) {
                                drawImage(
                                    image = moltenTiles,
                                    srcOffset = IntOffset(MoltenTileset.sourceX(index), MoltenTileset.sourceY(index)),
                                    srcSize = IntSize(MoltenTileset.sourceWidth(index), MoltenTileset.sourceHeight(index)),
                                    dstOffset = IntOffset((column * tilePx - offset).toInt(), (shiftedGround + row * tilePx).toInt()),
                                    dstSize = IntSize(tilePx.toInt() + 1, tilePx.toInt() + 1),
                                    alpha = tileAlpha,
                                )
                            }
                            column++
                        }
                        row++
                    }
                }
                state.voidTriggers.forEach { (index, x) ->
                    val cx = size.width * x.toFloat()
                    val bob = kotlin.math.sin(state.presentationTimeSeconds * 2.6 + index * 1.4).toFloat() * 5.dp.toPx()
                    val cy = groundY - 38.dp.toPx() + bob
                    val pulse = (0.75 + 0.25 * kotlin.math.sin(state.presentationTimeSeconds * 3.8 + index * 1.1)).toFloat()
                    drawCircle(Color(0xFFFF8A24).copy(alpha = 0.38f * pulse), radius = (20 + 5 * pulse).dp.toPx(), center = Offset(cx, cy))
                    val crystal = MoltenProps.voidTriggerSprite(index)
                    val h = (if (index == 0) 42 else if (index == 1) 48 else 54).dp.toPx()
                    val w = h * (crystal.width.toFloat() / crystal.height.toFloat())
                    drawImage(
                        image = moltenProps,
                        srcOffset = IntOffset(crystal.x, crystal.y),
                        srcSize = IntSize(crystal.width, crystal.height),
                        dstOffset = IntOffset((cx - w / 2f).toInt(), (cy - h / 2f).toInt()),
                        dstSize = IntSize(w.toInt(), h.toInt()),
                    )
                }
                if (state.phase == GameModel.Phase.MOLTEN_ERA) {
                    val scaleUnit = size.height / 540f
                    state.moltenHazards.forEach { hz ->
                        if (hz.kind != GameModel.MoltenHazardKind.LAVA_CHASM) {
                            val cx = size.width * hz.centerScreenX.toFloat()
                            if (cx > -100.dp.toPx() && cx < size.width + 100.dp.toPx()) {
                                if (hz.kind == GameModel.MoltenHazardKind.ROCK_SPIKES) {
                                    val st = MoltenProps.STALACTITE_TRIPLE
                                    val stH = 88f * scaleUnit
                                    val stW = stH * st.width / st.height
                                    drawImage(moltenProps, IntOffset(st.x, st.y), IntSize(st.width, st.height), IntOffset((cx - stW / 2f).toInt(), 0), IntSize(stW.toInt(), stH.toInt()))
                                    val sp = MoltenProps.SPIKE_TRIPLE
                                    val spH = 74f * scaleUnit
                                    val spW = spH * sp.width / sp.height
                                    drawImage(moltenProps, IntOffset(sp.x, sp.y), IntSize(sp.width, sp.height), IntOffset((cx - spW / 2f).toInt(), (groundY + 8.dp.toPx() - spH).toInt()), IntSize(spW.toInt(), spH.toInt()))
                                } else if (hz.kind == GameModel.MoltenHazardKind.LAVA_DRIP) {
                                    val st = MoltenProps.STALACTITE_SINGLE
                                    val stH = 86f * scaleUnit
                                    val stW = stH * st.width / st.height
                                    drawImage(moltenProps, IntOffset(st.x, st.y), IntSize(st.width, st.height), IntOffset((cx - stW / 2f).toInt(), 0), IntSize(stW.toInt(), stH.toInt()))
                                    val p = MoltenProps.dripProgress(state.presentationTimeSeconds, hz.index).toFloat()
                                    val dr = MoltenProps.LAVA_DRIP
                                    val drH = 64f * scaleUnit
                                    val drW = drH * dr.width / dr.height
                                    val dropBottom = stH + 18f * scaleUnit + p * p * (groundY + 4.dp.toPx() - stH - 18f * scaleUnit)
                                    drawImage(moltenProps, IntOffset(dr.x, dr.y), IntSize(dr.width, dr.height), IntOffset((cx - drW / 2f).toInt(), (dropBottom - drH).toInt()), IntSize(drW.toInt(), drH.toInt()))
                                    val sl = MoltenProps.LAVA_SPLASH
                                    val slH = (46f + if (p > 0.85f || p < 0.15f) 8f else 0f) * scaleUnit
                                    val slW = slH * sl.width / sl.height
                                    drawImage(moltenProps, IntOffset(sl.x, sl.y), IntSize(sl.width, sl.height), IntOffset((cx - slW / 2f).toInt(), (groundY + 9.dp.toPx() - slH).toInt()), IntSize(slW.toInt(), slH.toInt()))
                                }
                            }
                        }
                    }
                    state.exitScreenX?.let { x ->
                        val gx = size.width * x.toFloat()
                        val pl = IceProps.WATER_PLUME
                        val ph = 126f * scaleUnit
                        val pw = ph * (pl.width.toFloat() / pl.height.toFloat()) * 0.72f
                        val geyserPad = 4.dp.toPx()
                        withTransform({ scale(1f, -1f, pivot = Offset(gx, groundY - ph / 2f + geyserPad)) }) {
                            drawImage(iceProps, IntOffset(pl.x, pl.y), IntSize(pl.width, pl.height), IntOffset((gx - pw / 2f).toInt(), (groundY - ph + geyserPad).toInt()), IntSize(pw.toInt(), ph.toInt()))
                        }
                    }
                }
                val snowScale = state.snowMountainHeight.toFloat()
                if (snowScale > 0f && (isFalling && state.fallingGroundIceAge || state.phase == GameModel.Phase.ICE_AGE)) {
                    val snowScreen = if (isFalling) state.screenX.toFloat() else (state.landedSnowScreenX?.toFloat() ?: -2f)
                    val sx = size.width * snowScreen
                    val base = groundY + worldDrop + 6.dp.toPx()
                    if (sx > -200.dp.toPx() && sx < size.width + 200.dp.toPx() && base < size.height + 160.dp.toPx()) {
                        val mainH = (48f + 74f * snowScale) * scaleUnit
                        val st = IceProps.snowMountainSprite(state.snowMountainHeight)
                        val mainW = mainH * (st.width.toFloat() / st.height.toFloat()) * (0.94f + 0.22f * snowScale)
                        drawImage(iceProps, IntOffset(st.x, st.y), IntSize(st.width, st.height), IntOffset((sx - mainW / 2f).toInt(), (base - mainH).toInt()), IntSize(mainW.toInt(), mainH.toInt()))
                        if (state.snowPuffFrame >= 0) {
                            val pH = 136f * scaleUnit
                            val pW = pH * IceProps.SNOW_PUFF_WIDTH / IceProps.SNOW_PUFF_HEIGHT
                            drawImage(
                                image = iceSnowPuff,
                                srcOffset = IntOffset(state.snowPuffFrame * IceProps.SNOW_PUFF_WIDTH, 0),
                                srcSize = IntSize(IceProps.SNOW_PUFF_WIDTH, IceProps.SNOW_PUFF_HEIGHT),
                                dstOffset = IntOffset((sx - pW / 2f).toInt(), (base - pH).toInt()),
                                dstSize = IntSize(pW.toInt(), pH.toInt()),
                            )
                        }
                    }
                }
                if (state.phase == GameModel.Phase.ICE_AGE) {
                    state.iceSpringsScreenX.forEach { spX ->
                        val cx = size.width * spX.toFloat()
                        if (cx > -80.dp.toPx() && cx < size.width + 80.dp.toPx()) {
                            val s = IceProps.ICE_SPRING
                            val h = 66f * scaleUnit
                            val w = h * s.width / s.height
                            drawImage(iceProps, IntOffset(s.x, s.y), IntSize(s.width, s.height), IntOffset((cx - w / 2f).toInt(), (groundY + 6.dp.toPx() - h).toInt()), IntSize(w.toInt(), h.toInt()))
                        }
                    }
                    state.icePlatforms.forEach { pl ->
                        val lx = size.width * pl.leftScreenX.toFloat()
                        val rx = size.width * pl.rightScreenX.toFloat()
                        if (rx > -100.dp.toPx() && lx < size.width + 100.dp.toPx()) {
                            val topY = groundY + 2.dp.toPx() - pl.jumpHeight.toFloat() * 120.dp.toPx()
                            val w = maxOf(64.dp.toPx(), rx - lx + 20.dp.toPx())
                            val h = minOf(64.dp.toPx(), w * pl.sprite.height / pl.sprite.width)
                            val cx = (lx + rx) * 0.5f
                            drawImage(iceProps, IntOffset(pl.sprite.x, pl.sprite.y), IntSize(pl.sprite.width, pl.sprite.height), IntOffset((cx - w / 2f).toInt(), topY.toInt()), IntSize(w.toInt(), h.toInt()))
                        }
                    }
                    state.iceHazards.forEach { hz ->
                        val cx = size.width * hz.centerScreenX.toFloat()
                        if (cx > -120.dp.toPx() && cx < size.width + 120.dp.toPx()) {
                            val bottom = groundY + 6.dp.toPx()
                            when (hz.kind) {
                                GameModel.IceHazardKind.CRYSTAL_SPIKES -> {
                                    val s = IceProps.ICE_CRYSTAL_SPIKES
                                    val h = 76f * scaleUnit
                                    val w = h * s.width / s.height
                                    drawImage(iceProps, IntOffset(s.x, s.y), IntSize(s.width, s.height), IntOffset((cx - w / 2f).toInt(), (bottom - h).toInt()), IntSize(w.toInt(), h.toInt()))
                                }
                                GameModel.IceHazardKind.ROLLING_SNOWBALL -> {
                                    val s = IceProps.ANGRY_SNOWBALL
                                    val h = 72f * scaleUnit
                                    val w = h * s.width / s.height
                                    val sway = kotlin.math.sin(state.presentationTimeSeconds * 3.5 + hz.index).toFloat() * 8.dp.toPx()
                                    drawImage(iceProps, IntOffset(s.x, s.y), IntSize(s.width, s.height), IntOffset((cx + sway - w / 2f).toInt(), (bottom - h).toInt()), IntSize(w.toInt(), h.toInt()))
                                }
                                GameModel.IceHazardKind.ICICLE_CLUSTER -> {
                                    val ic = IceProps.HANGING_ICICLES
                                    val ih = 112f * scaleUnit
                                    val iw = ih * ic.width / ic.height
                                    drawImage(iceProps, IntOffset(ic.x, ic.y), IntSize(ic.width, ic.height), IntOffset((cx - iw / 2f).toInt(), 0), IntSize(iw.toInt(), ih.toInt()))
                                    val fb = IceProps.FROST_BOULDER
                                    val bh = 72f * scaleUnit
                                    val bw = bh * fb.width / fb.height
                                    drawImage(iceProps, IntOffset(fb.x, fb.y), IntSize(fb.width, fb.height), IntOffset((cx - bw / 2f).toInt(), (bottom - bh).toInt()), IntSize(bw.toInt(), bh.toInt()))
                                }
                                GameModel.IceHazardKind.BLIZZARD_TORNADO -> {
                                    val s = IceProps.MINI_TORNADO
                                    val h = 92f * scaleUnit
                                    val w = h * s.width / s.height
                                    val sway = kotlin.math.sin(state.presentationTimeSeconds * 4.2 + hz.index).toFloat() * 10.dp.toPx()
                                    drawImage(iceProps, IntOffset(s.x, s.y), IntSize(s.width, s.height), IntOffset((cx + sway - w / 2f).toInt(), (bottom - h).toInt()), IntSize(w.toInt(), h.toInt()))
                                }
                                GameModel.IceHazardKind.SPIKE_WHEEL -> {
                                    val s = IceProps.SPIKE_WHEEL
                                    val h = 82f * scaleUnit
                                    val w = h * s.width / s.height
                                    val wy = bottom - h / 2f
                                    withTransform({ rotate((-state.presentationTimeSeconds * 195.0).toFloat(), pivot = Offset(cx, wy)) }) {
                                        drawImage(iceProps, IntOffset(s.x, s.y), IntSize(s.width, s.height), IntOffset((cx - w / 2f).toInt(), (wy - h / 2f).toInt()), IntSize(w.toInt(), h.toInt()))
                                    }
                                }
                            }
                        }
                    }
                    state.iceOrbs.forEach { orb ->
                        val cx = size.width * orb.screenX.toFloat()
                        if (cx > -40.dp.toPx() && cx < size.width + 40.dp.toPx()) {
                            val cy = groundY - 36.dp.toPx() - orb.jumpHeight.toFloat() * 120.dp.toPx() +
                                kotlin.math.sin(state.presentationTimeSeconds * 2.6 + orb.index).toFloat() * 5.dp.toPx()
                            drawCircle(Color(0xFF80E8FF).copy(alpha = 0.34f), radius = 18.dp.toPx(), center = Offset(cx, cy))
                            val h = (if (orb.index % 2 == 0) 36f else 42f) * scaleUnit
                            val w = h * orb.sprite.width / orb.sprite.height
                            drawImage(iceProps, IntOffset(orb.sprite.x, orb.sprite.y), IntSize(orb.sprite.width, orb.sprite.height), IntOffset((cx - w / 2f).toInt(), (cy - h / 2f).toInt()), IntSize(w.toInt(), h.toInt()))
                        }
                    }
                    state.exitScreenX?.let { x ->
                        val px = size.width * x.toFloat()
                        if (px > -80.dp.toPx() && px < size.width + 80.dp.toPx()) {
                            val fl = IceProps.FINISH_FLAG
                            val h = 132f * scaleUnit
                            val w = h * fl.width / fl.height
                            drawImage(iceProps, IntOffset(fl.x, fl.y), IntSize(fl.width, fl.height), IntOffset((px - w / 2f + 10.dp.toPx()).toInt(), (groundY + 8.dp.toPx() - h).toInt()), IntSize(w.toInt(), h.toInt()))
                        }
                    }
                }
                // Cloud9 Cosmic Reveal planetary orbit scene
                if (state.phase == GameModel.Phase.REVEAL || state.phase == GameModel.Phase.RESULTS || state.phase == GameModel.Phase.GAME_OVER) {
                    for (i in 0 until 54) {
                        val h1 = (i * 0x27d4eb2d) xor (i ushr 3)
                        val h2 = (i * 0x165667b1) xor (h1 ushr 11)
                        val sx = h1.mod(size.width.toInt().coerceAtLeast(1)).toFloat()
                        val sy = h2.mod(size.height.toInt().coerceAtLeast(1)).toFloat()
                        val tw = (0.55 + 0.45 * kotlin.math.sin(state.presentationTimeSeconds * 2.4 + i * 1.3)).toFloat()
                        drawCircle(Color.White.copy(alpha = 0.85f * tw), radius = if (i % 7 == 0) 2.4.dp.toPx() else 1.5.dp.toPx(), center = Offset(sx, sy))
                    }
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.48f
                    val rx = size.width * 0.34f
                    val ry = size.height * 0.22f
                    drawCircle(Color(0xFF3598FF).copy(alpha = 0.28f), radius = 44.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(Color(0xFF3598FF), radius = 36.dp.toPx(), center = Offset(cx, cy))
                    val planetColors = listOf(
                        Color(0xFFC4C0B6), Color(0xFFFFB565), Color(0xFFFF6757), Color(0xFFE7B382),
                        Color(0xFFEED68F), Color(0xFF5BE2E1), Color(0xFF6F9BFF), Color(0xFFBEA6E7),
                    )
                    val orbitShift = state.presentationTimeSeconds * 0.22
                    planetColors.forEachIndexed { idx, col ->
                        val ang = -kotlin.math.PI / 2.0 + orbitShift + idx * (kotlin.math.PI * 2.0 / planetColors.size)
                        val px = cx + (rx * kotlin.math.cos(ang)).toFloat()
                        val py = cy + (ry * kotlin.math.sin(ang)).toFloat()
                        drawCircle(col, radius = if (idx == 2) 13.dp.toPx() else 10.dp.toPx(), center = Offset(px, py))
                    }
                }
                val characterX = size.width * state.screenX.toFloat()
                val characterBottom = if (state.phase == GameModel.Phase.FALLING) {
                    size.height * state.fallingCharacterYFraction.toFloat()
                } else {
                    groundY + 2.dp.toPx() - state.jumpHeight.toFloat() * 120.dp.toPx()
                }
                if (state.phase != GameModel.Phase.REVEAL) {
                if (isFalling && !state.fallingGroundIceAge && state.fallingProgress < 0.34) {
                    val fade = (1.0 - state.fallingProgress / 0.34).coerceIn(0.0, 1.0).toFloat()
                    drawRect(
                        brush = Brush.verticalGradient(
                            listOf(Color(0xFFBEF8FF).copy(alpha = 0.8f * fade), Color(0xFF5AD6FF).copy(alpha = 0.15f * fade)),
                            startY = characterBottom,
                            endY = size.height,
                        ),
                        topLeft = Offset(characterX - 9.dp.toPx(), characterBottom),
                        size = Size(18.dp.toPx(), (size.height - characterBottom).coerceAtLeast(1f)),
                    )
                }
                val sheet = CharacterAnimation.sheetFor(
                    phase = state.phase,
                    airborne = state.airborne,
                    fallingProgress = state.fallingProgress,
                    phaseElapsed = state.phaseElapsed,
                    didLandOnSnow = state.snowPileBuilt,
                    runSpeed = state.runSpeed,
                )
                val frame = CharacterAnimation.sheetFrameIndex(
                    phase = state.phase,
                    airborne = state.airborne,
                    jumpProgress = state.jumpProgress,
                    phaseElapsed = state.phaseElapsed,
                    presentationTimeSeconds = state.presentationTimeSeconds,
                    runSpeed = state.runSpeed,
                    walkCycleSeconds = state.walkCycleSeconds,
                    fallingProgress = state.fallingProgress,
                    didLandOnSnow = state.snowPileBuilt,
                )
                val activeSprite = when (sheet) {
                    CharacterAnimation.SpriteSheet.BASE -> characterSprite
                    CharacterAnimation.SpriteSheet.JUMP -> jumpSprite
                    CharacterAnimation.SpriteSheet.FALL -> fallSprite
                    CharacterAnimation.SpriteSheet.SNOW_LAND -> snowLandSprite
                }
                val spriteSize = 72.dp.toPx()
                val spriteTop = characterBottom - spriteSize * (145f / CharacterAnimation.FRAME_SIZE)
                val squash = (state.landingSquash * 0.22).toFloat()
                val stretch = (kotlin.math.abs(state.verticalVelocity) * 0.04).toFloat().coerceAtMost(0.15f)
                val lean = if (state.airborne || isFalling) 0f else (state.runSpeed * 4.5).toFloat()
                val hatRight = (spriteSize * CharacterAnimation.headCrownRightFraction(frame, sheet)).toFloat()
                val hatUp = (spriteSize * CharacterAnimation.headCrownUpFraction(frame, sheet)).toFloat()
                val hatRimW = 22.dp.toPx()
                val hatRimH = 9.dp.toPx()
                val hatDropR = 5.5.dp.toPx()
                withTransform({
                    rotate(lean, pivot = Offset(characterX, characterBottom))
                    scale((1f + squash - stretch) * state.facing, 1f - squash + stretch, pivot = Offset(characterX, characterBottom))
                }) {
                    drawImage(
                        image = activeSprite,
                        srcOffset = IntOffset(
                            frame % CharacterAnimation.COLUMNS * CharacterAnimation.FRAME_SIZE,
                            frame / CharacterAnimation.COLUMNS * CharacterAnimation.FRAME_SIZE,
                        ),
                        srcSize = IntSize(CharacterAnimation.FRAME_SIZE, CharacterAnimation.FRAME_SIZE),
                        dstOffset = IntOffset(
                            (characterX - spriteSize / 2f).toInt(),
                            spriteTop.toInt(),
                        ),
                        dstSize = IntSize(spriteSize.toInt(), spriteSize.toInt()),
                    )
                    if (state.waterHat) {
                        val hx = characterX + hatRight
                        val hy = characterBottom - hatUp + 2.dp.toPx()
                        drawOval(Color(0xFF142C4E), topLeft = Offset(hx - hatRimW / 2f - 1.5f, hy - hatRimH / 2f - 1.5f), size = Size(hatRimW + 3f, hatRimH + 3f))
                        drawCircle(Color(0xFF142C4E), radius = hatDropR + 1.5f, center = Offset(hx, hy - hatRimH * 0.55f))
                        drawOval(Color(0xFF7AE2FF), topLeft = Offset(hx - hatRimW / 2f, hy - hatRimH / 2f), size = Size(hatRimW, hatRimH))
                        drawCircle(Color(0xFFB4F8FF), radius = hatDropR, center = Offset(hx, hy - hatRimH * 0.55f))
                    }
                }
                }
                if (isFalling && state.plungingFromOrbit) {
                    // New fall sprite sheet includes its own speed streaks, so skip overlapping WATER_PLUME.
                }
                if (isFalling && state.fallingProgress in 0.38..0.64) {
                    if (state.fallingProgress < 0.58) {
                        val exA = kotlin.math.sin(((state.fallingProgress - 0.38) / 0.20) * kotlin.math.PI).coerceIn(0.0, 1.0).toFloat()
                        val ex = IceProps.NEWTON_EXCLAMATION
                        val eh = 64f * scaleUnit
                        val ew = eh * ex.width / ex.height
                        drawImage(iceProps, IntOffset(ex.x, ex.y), IntSize(ex.width, ex.height), IntOffset((characterX - ew / 2f).toInt(), (characterBottom - 80f * scaleUnit - eh).toInt()), IntSize(ew.toInt(), eh.toInt()), alpha = exA)
                    }
                    val appleT = ((state.fallingProgress - 0.38) / 0.26).toFloat()
                    val ap = IceProps.NEWTON_APPLE
                    val ah = 42f * scaleUnit
                    val aw = ah * ap.width / ap.height
                    val appleX = characterX + 44f * scaleUnit + appleT * 12f
                    val appleY = if (appleT < 0.35f) -20f + (appleT / 0.35f) * (characterBottom - 26f)
                    else (characterBottom - 46f) + ((appleT - 0.35f) / 0.65f).let { it * it } * 300f * scaleUnit
                    drawImage(iceProps, IntOffset(ap.x, ap.y), IntSize(ap.width, ap.height), IntOffset((appleX - aw / 2f).toInt(), (appleY - ah).toInt()), IntSize(aw.toInt(), ah.toInt()))
                }
                val ht = IceProps.UI_CRYSTAL_HEART
                val hh = 24.dp.toPx()
                val hw = hh * ht.width / ht.height
                drawImage(iceProps, IntOffset(ht.x, ht.y), IntSize(ht.width, ht.height), IntOffset((size.width - hw - 14.dp.toPx()).toInt(), 12.dp.toPx().toInt()), IntSize(hw.toInt(), hh.toInt()))
                val fb = IceProps.UI_FROST_BAR
                val bw = 132.dp.toPx()
                val bh = bw * fb.height / fb.width
                val bx = 14.dp.toPx()
                val by = 12.dp.toPx()
                drawImage(iceProps, IntOffset(fb.x, fb.y), IntSize(fb.width, fb.height), IntOffset(bx.toInt(), by.toInt()), IntSize(bw.toInt(), bh.toInt()))
                val slotX = bx + bw * 0.088f
                val slotY = by + bh * 0.40f
                val slotW = bw * 0.835f
                val slotH = bh * 0.39f
                drawRect(Color(0xFF1C3150), topLeft = Offset(slotX, slotY), size = Size(slotW, slotH))
                val memFrac = (state.memoryPercent / 100f).coerceIn(0f, 1f)
                if (memFrac > 0f) {
                    drawRect(Color(0xFF66E0FF), topLeft = Offset(slotX, slotY), size = Size(slotW * memFrac, slotH))
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(state.narration, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                if (state.phase == GameModel.Phase.WHITE_VOID) {
                    "MEMORY ${state.memoryPercent}%     SAFE PRACTICE • NO TIMER"
                } else {
                    "MEMORY ${state.memoryPercent}%     TIME ${state.runTimeSeconds.toInt() / 60}:${(state.runTimeSeconds.toInt() % 60).toString().padStart(2, '0')}"
                },
                color = Color(0xFFB9D7FF),
                fontSize = 13.sp,
            )
            if (state.phase == GameModel.Phase.WHITE_VOID) {
                Text("HOLD LEFT / RIGHT TO MOVE, TAP THE CANVAS TO JUMP", color = Color(0xFFB9D7FF), fontSize = 12.sp)
            }
            if (state.phase == GameModel.Phase.RESULTS) {
                OutlinedTextField(
                    value = initialsEntry,
                    onValueChange = { input ->
                        val filtered = input.filter { it.isLetterOrDigit() }.uppercase().take(3)
                        if (filtered.length > initialsEntry.length) {
                            filtered.drop(initialsEntry.length).forEach(gameViewModel::enterInitial)
                        } else if (filtered.length < initialsEntry.length) {
                            repeat(initialsEntry.length - filtered.length) { gameViewModel.deleteInitial() }
                        }
                        initialsEntry = filtered
                    },
                    label = { Text("3-letter initials") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Characters,
                        keyboardType = KeyboardType.Ascii,
                    ),
                )
            }
            Spacer(Modifier.height(8.dp))
            if (state.phase == GameModel.Phase.WHITE_VOID || state.phase == GameModel.Phase.MOLTEN_ERA ||
                state.phase == GameModel.Phase.ICE_AGE
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HoldPad("◀  LEFT", Modifier.weight(1f)) { held -> gameViewModel.setMoveDirection(if (held) -1 else 0) }
                    HoldPad("RIGHT  ▶", Modifier.weight(1f)) { held -> gameViewModel.setMoveDirection(if (held) 1 else 0) }
                }
                Spacer(Modifier.height(8.dp))
            }
            if (state.phase == GameModel.Phase.WHITE_VOID) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(onClick = gameViewModel::pressSpace, modifier = Modifier.weight(1f)) {
                        Text("JUMP", fontWeight = FontWeight.Bold)
                    }
                    Button(onClick = gameViewModel::continueFromVoid, modifier = Modifier.weight(1f)) {
                        Text("CONTINUE  →", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(onClick = gameViewModel::pressSpace, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        when (state.phase) {
                            GameModel.Phase.REVEAL -> "SPACE  •  NEXT"
                            GameModel.Phase.RESULTS -> "SPACE  •  PLAY AGAIN"
                            GameModel.Phase.GAME_OVER -> "SPACE  •  TRY AGAIN"
                            GameModel.Phase.FALLING -> "TAP SPACE TO BUILD SNOW MOUNTAIN!"
                            else -> "SPACE  •  JUMP"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}