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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.imageResource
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
import inky.MoltenTileset
import inky.android.R
import kotlinx.coroutines.isActive
import kotlin.math.min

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
    val moltenTiles = ImageBitmap.imageResource(R.drawable.molten_tiles)
    val moltenSky = ImageBitmap.imageResource(R.drawable.molten_sky)
    val moltenRocks = ImageBitmap.imageResource(R.drawable.molten_rocks)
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
                    GameModel.Phase.WHITE_VOID -> Color(0xFFBDEAFF)
                    GameModel.Phase.MOLTEN_ERA -> Color(0xFF8A3D42)
                    GameModel.Phase.FALLING, GameModel.Phase.ICE_AGE -> Color(0xFFB9E6FF)
                    else -> Color(0xFF101A3D)
                }
                drawRect(Brush.verticalGradient(listOf(sky, Color(0xFFF7FBFF))))
                val groundY = size.height * 0.79f
                val molten = state.phase == GameModel.Phase.WHITE_VOID || state.phase == GameModel.Phase.MOLTEN_ERA
                if (state.phase == GameModel.Phase.WHITE_VOID) drawRect(Color.White, size = size)
                if (!molten) {
                    drawRect(Color(0xFFEAF7FF), topLeft = Offset(0f, groundY), size = Size(size.width, size.height - groundY))
                }
                if (molten) {
                    // Parallax layers fade in one memory at a time: ground, then rocks, then the night sky.
                    val reveal = state.moltenReveal.toFloat() * 3f
                    val camera = (state.cameraDistance * 0.4 * size.width).toFloat()
                    listOf(Triple(moltenSky, 0.1f, reveal - 2f), Triple(moltenRocks, 0.4f, reveal - 1f)).forEach { (image, speed, alpha) ->
                        if (alpha > 0f) {
                            val w = size.width.toInt() + 1
                            val offset = (camera * speed) % w
                            for (k in 0..1) {
                                drawImage(
                                    image = image,
                                    dstOffset = IntOffset((k * w - offset).toInt(), 0),
                                    dstSize = IntSize(w, size.height.toInt()),
                                    alpha = alpha.coerceAtMost(1f),
                                )
                            }
                        }
                    }
                }
                if (molten && state.moltenReveal > 0.0) {
                    val tileAlpha = (state.moltenReveal.toFloat() * 3f).coerceIn(0f, 1f)
                    val tilePx = 36.dp.toPx()
                    val scroll = state.cameraDistance * MoltenTileset.SCROLL_TILES_PER_SECOND * tilePx
                    val firstColumn = kotlin.math.floor(scroll / tilePx).toInt()
                    val offset = (scroll - firstColumn * tilePx).toFloat()
                    val source = MoltenTileset.TILE_SIZE
                    var row = 0
                    while (groundY + row * tilePx < size.height) {
                        var column = 0
                        while (column * tilePx - offset < size.width) {
                            val index = MoltenTileset.tileIndex(firstColumn + column, row)
                            drawImage(
                                image = moltenTiles,
                                srcOffset = IntOffset(index % MoltenTileset.COLUMNS * source, index / MoltenTileset.COLUMNS * source),
                                srcSize = IntSize(source, source),
                                dstOffset = IntOffset((column * tilePx - offset).toInt(), (groundY + row * tilePx).toInt()),
                                dstSize = IntSize(tilePx.toInt() + 1, tilePx.toInt() + 1),
                                alpha = tileAlpha,
                            )
                            column++
                        }
                        row++
                    }
                }
                state.voidTriggerScreenX.forEach { x ->
                    drawCircle(Color(0xFFFF8A3D), radius = 7.dp.toPx(), center = Offset(size.width * x.toFloat(), groundY - 30.dp.toPx()))
                }
                if (state.phase == GameModel.Phase.MOLTEN_ERA) {
                    state.hazardScreenX.forEach { start ->
                        drawRect(
                            Color(0xFFFF7A24),
                            topLeft = Offset(size.width * start.toFloat(), groundY),
                            size = Size(size.width * state.hazardScreenWidth.toFloat(), size.height - groundY),
                        )
                    }
                    state.exitScreenX?.let { x ->
                        drawCircle(Color(0xFF73D7EE), radius = 14.dp.toPx(), center = Offset(size.width * x.toFloat(), groundY))
                        drawRect(
                            Color(0xFFD8F9FF),
                            topLeft = Offset(size.width * x.toFloat() - 5.dp.toPx(), groundY - 40.dp.toPx()),
                            size = Size(10.dp.toPx(), 40.dp.toPx()),
                        )
                    }
                }
                if (state.phase == GameModel.Phase.ICE_AGE) {
                    state.hazardScreenX.forEach { start ->
                        val x = size.width * (start + state.hazardScreenWidth / 2).toFloat()
                        drawCircle(Color(0xFF8AB6CA), radius = 18.dp.toPx(), center = Offset(x, groundY - 14.dp.toPx()))
                    }
                    state.orbScreenX.forEachIndexed { index, x ->
                        if (x != null) {
                            drawCircle(
                                color = Color(0xFFFFE47A),
                                radius = 7.dp.toPx(),
                                center = Offset(size.width * x.toFloat(), groundY - (38 + index % 2 * 16).dp.toPx()),
                            )
                        }
                    }
                }
                if (state.phase == GameModel.Phase.WHITE_VOID || state.phase == GameModel.Phase.ICE_AGE) {
                    state.exitScreenX?.let { x ->
                        val px = size.width * x.toFloat()
                        drawRect(Color(0xFF46607A), topLeft = Offset(px - 2.dp.toPx(), groundY - 80.dp.toPx()), size = Size(4.dp.toPx(), 80.dp.toPx()))
                        drawRect(Color(0xFFFFD65C), topLeft = Offset(px + 2.dp.toPx(), groundY - 80.dp.toPx()), size = Size(30.dp.toPx(), 20.dp.toPx()))
                    }
                }
                val characterX = size.width * state.screenX.toFloat()
                val characterBottom = if (state.phase == GameModel.Phase.FALLING) {
                    val progress = (state.phaseElapsed / GameModel.FALLING_DURATION).toFloat().coerceIn(0f, 1f)
                    size.height * (0.27f + 0.34f * progress) + 28.dp.toPx()
                } else {
                    groundY + 2.dp.toPx() - state.jumpHeight.toFloat() * 120.dp.toPx()
                }
                val frame = CharacterAnimation.frameIndex(
                    phase = state.phase,
                    airborne = state.airborne,
                    jumpProgress = state.jumpProgress,
                    phaseElapsed = state.phaseElapsed,
                    presentationTimeSeconds = state.presentationTimeSeconds,
                    runSpeed = state.runSpeed,
                )
                val spriteSize = 72.dp.toPx()
                val spriteTop = characterBottom - spriteSize * (145f / CharacterAnimation.FRAME_SIZE)
                val squash = (state.landingSquash * 0.22).toFloat()
                val stretch = (kotlin.math.abs(state.verticalVelocity) * 0.04).toFloat().coerceAtMost(0.15f)
                val lean = if (state.airborne) 0f else (state.runSpeed * 4.5).toFloat()
                withTransform({
                    rotate(lean, pivot = Offset(characterX, characterBottom))
                    scale((1f + squash - stretch) * state.facing, 1f - squash + stretch, pivot = Offset(characterX, characterBottom))
                }) {
                drawImage(
                    image = characterSprite,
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
                }
                if (state.waterHat) {
                    drawCircle(
                        Color(0xFF8CEEFF),
                        radius = 12.dp.toPx(),
                        center = Offset(characterX, characterBottom - 59.dp.toPx()),
                    )
                }
                if (state.snowPileBuilt) {
                    drawCircle(Color.White, radius = 24.dp.toPx(), center = Offset(characterX, groundY + 3.dp.toPx()))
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
                            GameModel.Phase.FALLING -> "TAP SPACE TO PILE SNOW!"
                            else -> "SPACE  •  JUMP"
                        },
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}