package inky.android.presentation

import androidx.lifecycle.ViewModel
import inky.GameModel
import inky.IceProps
import inky.MoltenProps
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MoltenHazardUi(
    val kind: GameModel.MoltenHazardKind,
    val centerScreenX: Double,
    val index: Int,
)

data class MoltenDecorUi(
    val sprite: MoltenProps.Sprite,
    val screenX: Double,
    val heightPx: Double,
)

data class IceHazardUi(
    val kind: GameModel.IceHazardKind,
    val centerScreenX: Double,
    val index: Int,
)

data class IceDecorUi(
    val sprite: IceProps.Sprite,
    val screenX: Double,
    val heightPx: Double,
)

data class IcePlatformUi(
    val leftScreenX: Double,
    val rightScreenX: Double,
    val jumpHeight: Double,
    val sprite: IceProps.Sprite,
)

data class IceOrbUi(
    val index: Int,
    val screenX: Double,
    val jumpHeight: Double,
    val sprite: IceProps.Sprite,
)

data class GameUiState(
    val phase: GameModel.Phase,
    val narration: String,
    val phaseElapsed: Double,
    val phaseDuration: Double,
    val runTimeSeconds: Double,
    val lives: Int,
    val score: Int,
    val memoryPercent: Int,
    val collectedMemories: Int,
    val initials: String,
    val snowPileBuilt: Boolean,
    val waterHat: Boolean,
    val airborne: Boolean,
    val jumpProgress: Double,
    val jumpHeight: Double,
    val presentationTimeSeconds: Double,
    val verticalVelocity: Double = 0.0,
    val runSpeed: Double = 0.0,
    val walkCycleSeconds: Double = 0.0,
    val landingSquash: Double = 0.0,
    val distance: Double = 0.0,
    val cameraDistance: Double = 0.0,
    val phaseStartDistance: Double = 0.0,
    val chasmStarts: List<Double> = emptyList(),
    val lavaRiverStart: Double = Double.POSITIVE_INFINITY,
    val fallingProgress: Double = 0.0,
    val skyAltitude: Double = 0.0,
    val fallingGroundIceAge: Boolean = false,
    val plungingFromOrbit: Boolean = false,
    val fallingCharacterYFraction: Double = 416.0 / 540.0,
    val snowMountainHeight: Double = 0.0,
    val snowPuffFrame: Int = -1,
    val landedSnowScreenX: Double? = null,
    val moltenHazards: List<MoltenHazardUi> = emptyList(),
    val moltenDecor: List<MoltenDecorUi> = emptyList(),
    val iceHazards: List<IceHazardUi> = emptyList(),
    val iceDecor: List<IceDecorUi> = emptyList(),
    val iceSpringsScreenX: List<Double> = emptyList(),
    val icePlatforms: List<IcePlatformUi> = emptyList(),
    val iceOrbs: List<IceOrbUi> = emptyList(),
    val screenX: Double = 0.32,
    val facing: Int = 1,
    /** Screen-width fractions of the level layout, already projected through the camera. */
    val hazardScreenX: List<Double> = emptyList(),
    val hazardScreenWidth: Double = 0.0,
    val orbScreenX: List<Double?> = emptyList(),
    val exitScreenX: Double? = null,
    /** 0 = pure white void, 1 = Molten Era fully remembered. */
    val moltenReveal: Double = 0.0,
    /** Index and screen-width fraction of not-yet-found White Void memory triggers. */
    val voidTriggers: List<Pair<Int, Double>> = emptyList(),
)

class GameViewModel : ViewModel() {
    private val game = GameModel()
    private var presentationTimeSeconds = 0.0
    private val mutableState = MutableStateFlow(game.toUiState())
    val state: StateFlow<GameUiState> = mutableState.asStateFlow()

    fun advance(seconds: Double) {
        if (seconds.isFinite() && seconds > 0.0) presentationTimeSeconds += seconds
        game.advance(seconds)
        publish()
    }

    fun pressSpace() {
        game.pressSpace()
        publish()
    }

    fun releaseSpace() {
        game.releaseSpace()
        publish()
    }

    fun setMoveDirection(direction: Int) {
        game.setMoveDirection(direction)
        publish()
    }

    fun continueFromVoid() {
        game.continueFromVoid()
        publish()
    }

    fun enterInitial(character: Char) {
        game.enterInitial(character)
        publish()
    }

    fun deleteInitial() {
        game.deleteInitial()
        publish()
    }

    private fun publish() {
        mutableState.value = game.toUiState()
    }

    private fun GameModel.toUiState() = GameUiState(
        phase = getPhase(),
        narration = getNarration(),
        phaseElapsed = getPhaseElapsed(),
        phaseDuration = getPhaseDuration(),
        runTimeSeconds = getRunTimeSeconds(),
        lives = getLives(),
        score = getScore(),
        memoryPercent = getMemoryPercent(),
        collectedMemories = getCollectedMemories(),
        initials = getInitials(),
        snowPileBuilt = isSnowPileBuilt(),
        waterHat = hasWaterHat(),
        airborne = isAirborne(),
        jumpProgress = getJumpProgress(),
        jumpHeight = getJumpHeight(),
        presentationTimeSeconds = this@GameViewModel.presentationTimeSeconds,
        verticalVelocity = getVerticalVelocity(),
        runSpeed = getRunSpeed(),
        walkCycleSeconds = getWalkCycleSeconds(),
        landingSquash = getLandingSquash(),
        distance = getDistance(),
        cameraDistance = getCameraDistance(),
        phaseStartDistance = getPhaseStartDistance(),
        chasmStarts = getChasmStarts().toList(),
        lavaRiverStart = getLavaRiverStart(),
        fallingProgress = getFallingProgress(),
        skyAltitude = getSkyAltitude(),
        fallingGroundIceAge = isFallingGroundIceAge(),
        plungingFromOrbit = isPlungingFromOrbit(),
        fallingCharacterYFraction = getFallingCharacterYFraction(),
        snowMountainHeight = getSnowMountainHeight(),
        snowPuffFrame = getSnowPuffFrame(),
        landedSnowScreenX = if (getPhase() == GameModel.Phase.ICE_AGE && getSnowMountainHeight() > 0.0) {
            levelToScreenX(0.0)
        } else {
            null
        },
        moltenHazards = if (getPhase() == GameModel.Phase.MOLTEN_ERA) {
            getHazardStarts().mapIndexed { i, start ->
                MoltenHazardUi(getMoltenHazardKind(i), levelToScreenX(start + getHazardWidth(i) * 0.5), i)
            }
        } else {
            emptyList()
        },
        moltenDecor = if (getPhase() == GameModel.Phase.MOLTEN_ERA ||
            (getPhase() == GameModel.Phase.FALLING && !isFallingGroundIceAge())
        ) {
            MoltenProps.DECORATIONS.map { d -> MoltenDecorUi(d.sprite, levelToScreenX(d.levelX), d.heightPx) }
        } else {
            emptyList()
        },
        iceHazards = if (getPhase() == GameModel.Phase.ICE_AGE) {
            getHazardStarts().mapIndexed { i, start ->
                IceHazardUi(getIceHazardKind(i), levelToScreenX(start + GameModel.HAZARD_WIDTH * 0.5), i)
            }
        } else {
            emptyList()
        },
        iceDecor = if (getPhase() == GameModel.Phase.ICE_AGE ||
            (getPhase() == GameModel.Phase.FALLING && isFallingGroundIceAge())
        ) {
            IceProps.DECORATIONS.map { d -> IceDecorUi(d.sprite, levelToScreenX(d.levelX), d.heightPx) }
        } else {
            emptyList()
        },
        iceSpringsScreenX = if (getPhase() == GameModel.Phase.ICE_AGE) {
            IceProps.SPRING_POSITIONS.map { levelToScreenX(it) }
        } else {
            emptyList()
        },
        icePlatforms = if (getPhase() == GameModel.Phase.ICE_AGE) {
            IceProps.PLATFORMS.map { p ->
                IcePlatformUi(levelToScreenX(p.startX), levelToScreenX(p.endX), p.jumpHeight, p.sprite)
            }
        } else {
            emptyList()
        },
        iceOrbs = if (getPhase() == GameModel.Phase.ICE_AGE) {
            getMemoryPositions().mapIndexed { i, x ->
                if (isMemoryCollected(i)) null
                else IceOrbUi(i, levelToScreenX(x), getMemoryOrbHeight(i), IceProps.memoryOrbSprite(i))
            }.filterNotNull()
        } else {
            emptyList()
        },
        screenX = getScreenX(),
        facing = getFacing(),
        hazardScreenX = getHazardStarts().map { levelToScreenX(it) },
        hazardScreenWidth = levelToScreenX(GameModel.HAZARD_WIDTH) - levelToScreenX(0.0),
        orbScreenX = getMemoryPositions().mapIndexed { i, x -> if (isMemoryCollected(i)) null else levelToScreenX(x) },
        exitScreenX = if (getLevelLength() > 0.0) levelToScreenX(getLevelLength()) else null,
        moltenReveal = getMoltenReveal(),
        voidTriggers = getVoidTriggerPositions().mapIndexed { i, x ->
            if (isVoidTriggerFound(i)) null else (i to levelToScreenX(x))
        }.filterNotNull(),
    )
}