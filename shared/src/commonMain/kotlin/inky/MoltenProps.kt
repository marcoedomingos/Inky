package inky

/**
 * Sprite atlas coordinates for `drawable-nodpi/molten_props.png` (1024×780) and `drawable-nodpi/molten_lava_anim.png`
 * (4×2 frames of 300×150), plus decorative cavern prop placements along the Molten Era path.
 */
object MoltenProps {
    data class Sprite(val x: Int, val y: Int, val width: Int, val height: Int)

    data class Decor(val levelX: Double, val sprite: Sprite, val heightPx: Double)

    data class Platform(
        val startX: Double,
        val endX: Double,
        val jumpHeight: Double,
    )

    /** Multi-height floating cracked-lava platform gauntlet over the endless sea of lava leading to the Memory shard. */
    val PLATFORMS = arrayOf(
        Platform(18.35, 19.00, 0.34),
        Platform(19.22, 19.95, 0.72),
        Platform(20.15, 20.75, 0.42),
        Platform(20.95, 21.85, 0.64),
        Platform(22.05, 22.65, 0.96),
        Platform(22.82, 23.52, 1.18),
    )

    const val CLIMB_MEMORY_X = 23.18
    const val CLIMB_MEMORY_HEIGHT = 1.18

    val SPIKE_SINGLE = Sprite(4, 4, 114, 152)
    val SPIKE_TRIPLE = Sprite(122, 4, 162, 156)
    val STALACTITE_SINGLE = Sprite(288, 4, 128, 147)
    val STALACTITE_TRIPLE = Sprite(420, 4, 168, 151)
    val LAVA_FALL = Sprite(592, 4, 152, 153)
    val MINI_VOLCANO = Sprite(748, 4, 195, 187)
    val LAVA_DRIP = Sprite(4, 195, 98, 120)
    val LAVA_SPLASH = Sprite(106, 195, 168, 112)
    val MAGMA_BLOCK = Sprite(278, 195, 146, 146)
    val CRYSTAL_LARGE = Sprite(428, 195, 134, 162)
    val CRYSTAL_CLUSTER = Sprite(566, 195, 126, 128)
    val URN = Sprite(696, 195, 104, 126)
    val BRAZIER_LIT = Sprite(804, 195, 140, 322)
    val BRAZIER_UNLIT = Sprite(4, 521, 136, 255)

    const val LAVA_ANIM_COLUMNS = 4
    const val LAVA_ANIM_WIDTH = 256
    const val LAVA_ANIM_HEIGHT = 150
    const val LAVA_ANIM_FRAMES = 8
    private const val LAVA_FRAME_SECONDS = 0.115

    /** Minimal volcanic landmarks along the Molten Era path; the brazier is now the live checkpoint beacon. */
    val DECORATIONS = arrayOf(
        Decor(1.85, MINI_VOLCANO, 118.0),
        Decor(10.75, MINI_VOLCANO, 122.0),
    )

    /** Crystal sprite used for each White Void memory trigger index (0..2). */
    fun voidTriggerSprite(index: Int): Sprite = if (index == 0) CRYSTAL_CLUSTER else CRYSTAL_LARGE

    /** Frame index (0..7) for the bubbling lava pool animation in `molten_lava_anim.png`. */
    fun lavaFrameIndex(timeSeconds: Double, seedCol: Int): Int {
        val t = if (timeSeconds.isFinite() && timeSeconds >= 0.0) timeSeconds else 0.0
        return ((t / LAVA_FRAME_SECONDS).toInt() + seedCol * 3).mod(LAVA_ANIM_FRAMES)
    }

    /** Normalized 0..1 fall progress of a molten lava drop beneath a dripping stalactite. */
    fun dripProgress(timeSeconds: Double, index: Int): Double {
        val t = if (timeSeconds.isFinite() && timeSeconds >= 0.0) timeSeconds else 0.0
        return ((t * 0.95 + index * 0.37) % 1.0 + 1.0) % 1.0
    }
}
