package inky.android.presentation

import androidx.lifecycle.ViewModel
import inky.GameModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    val landingSquash: Double = 0.0,
    val distance: Double = 0.0,
    val cameraDistance: Double = 0.0,
    val screenX: Double = 0.32,
    val facing: Int = 1,
    /** Screen-width fractions of the level layout, already projected through the camera. */
    val hazardScreenX: List<Double> = emptyList(),
    val hazardScreenWidth: Double = 0.0,
    val orbScreenX: List<Double?> = emptyList(),
    val exitScreenX: Double? = null,
    /** 0 = pure white void, 1 = Molten Era fully remembered. */
    val moltenReveal: Double = 0.0,
    /** Screen-width fractions of not-yet-found White Void memory triggers. */
    val voidTriggerScreenX: List<Double> = emptyList(),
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
        landingSquash = getLandingSquash(),
        distance = getDistance(),
        cameraDistance = getCameraDistance(),
        screenX = getScreenX(),
        facing = getFacing(),
        hazardScreenX = getHazardStarts().map { levelToScreenX(it) },
        hazardScreenWidth = levelToScreenX(GameModel.HAZARD_WIDTH) - levelToScreenX(0.0),
        orbScreenX = getMemoryPositions().mapIndexed { i, x -> if (isMemoryCollected(i)) null else levelToScreenX(x) },
        exitScreenX = if (getLevelLength() > 0.0) levelToScreenX(getLevelLength()) else null,
        moltenReveal = getMoltenReveal(),
        voidTriggerScreenX = getVoidTriggerPositions().filterIndexed { i, _ -> !isVoidTriggerFound(i) }
            .map { levelToScreenX(it) },
    )
}