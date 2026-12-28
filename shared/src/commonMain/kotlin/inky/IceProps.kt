package inky

/**
 * Sprite atlas coordinates for `drawable-nodpi/ice_props.png` (1024×728) and `drawable-nodpi/ice_snow_puff.png`
 * (4×1 frames of 200×176), covering Geyser-to-Orbit FX, 3-stage Snow Mountain, Ice Age hazards, platforms, props,
 * collectibles, finish flag, and frosted HUD icons.
 */
object IceProps {
    data class Sprite(val x: Int, val y: Int, val width: Int, val height: Int)

    data class Decor(val levelX: Double, val sprite: Sprite, val heightPx: Double)

    data class Platform(
        val startX: Double,
        val endX: Double,
        /** Walkable surface height in [GameModel] jump-height units (1.0 = full jump apex = 120 px on 960×540). */
        val jumpHeight: Double,
        val sprite: Sprite,
    )

    val SNOW_STAGE_1 = Sprite(4, 4, 174, 62)
    val SNOW_STAGE_2 = Sprite(182, 4, 174, 70)
    val SNOW_STAGE_3 = Sprite(360, 4, 172, 98)
    val SNOW_SLOPE_LEFT = Sprite(536, 4, 174, 88)
    val SNOW_SLOPE_RIGHT = Sprite(714, 4, 174, 89)
    val NEWTON_EXCLAMATION = Sprite(892, 4, 105, 162)
    val NEWTON_APPLE = Sprite(4, 170, 96, 116)
    val WATER_PLUME = Sprite(104, 170, 116, 188)

    val FLOATING_LEDGE = Sprite(224, 170, 173, 66)
    val ICE_CRYSTAL_SPIKES = Sprite(401, 170, 178, 102)
    val PINE_TREE = Sprite(583, 170, 102, 119)
    val ORB_CRYSTAL = Sprite(689, 170, 73, 143)
    val ORB_MEDALLION = Sprite(766, 170, 99, 98)

    val UI_FROST_BAR = Sprite(4, 362, 158, 52)
    val UI_CRYSTAL_HEART = Sprite(166, 362, 98, 93)
    val WOOD_SIGN = Sprite(268, 362, 110, 128)
    val FROZEN_RUINS = Sprite(382, 362, 186, 144)
    val ICE_LANTERN = Sprite(572, 362, 108, 135)
    val FROST_BOULDER = Sprite(684, 362, 148, 105)
    val ICE_SPRING = Sprite(836, 362, 118, 141)

    val SNOW_CANNON = Sprite(4, 510, 143, 135)
    val ICE_BLOCK = Sprite(151, 510, 147, 75)
    val FINISH_FLAG = Sprite(302, 510, 136, 214)
    val HANGING_ICICLES = Sprite(442, 510, 141, 146)
    val ANGRY_SNOWBALL = Sprite(587, 510, 132, 110)
    val MINI_TORNADO = Sprite(723, 510, 138, 144)
    val SPIKE_WHEEL = Sprite(865, 510, 147, 148)

    const val SNOW_PUFF_WIDTH = 200
    const val SNOW_PUFF_HEIGHT = 176
    const val SNOW_PUFF_FRAMES = 4
    const val SNOW_PUFF_DURATION = 0.52

    /** Level X positions of interactive Ice Spring Bounce Pads in the Ice Age. */
    val SPRING_POSITIONS = doubleArrayOf(12.38, 16.35)

    /** Elevated walkable floating ice platforms positioned ahead of each Ice Spring Pad (holding Orbs #5 and #6). */
    val PLATFORMS = arrayOf(
        Platform(12.90, 13.62, 0.64, FLOATING_LEDGE),
        Platform(16.86, 17.56, 0.64, ICE_BLOCK),
    )

    /** Minimal landmarks framing the start, mid-path, and finish of the Ice Age. */
    val DECORATIONS = arrayOf(
        Decor(0.85, WOOD_SIGN, 82.0),
        Decor(2.15, PINE_TREE, 118.0),
        Decor(9.45, PINE_TREE, 124.0),
        Decor(20.10, PINE_TREE, 122.0),
        Decor(21.25, ICE_LANTERN, 84.0),
    )

    /** Selects the 3-stage Snow Mountain sprite for a normalized [snowMountainHeight] in (0..1]. */
    fun snowMountainSprite(snowMountainHeight: Double): Sprite = when {
        snowMountainHeight < 0.60 -> SNOW_STAGE_1
        snowMountainHeight < 0.76 -> SNOW_STAGE_2
        else -> SNOW_STAGE_3
    }

    /** Collectibles alternate between Snowflake Medallions and Faceted Cyan Ice Crystals. */
    fun memoryOrbSprite(index: Int): Sprite = if (index % 2 == 0) ORB_MEDALLION else ORB_CRYSTAL

    /** Returns 0..3 during a snow-impact puff of [elapsed] seconds, or -1 once finished. */
    fun snowPuffFrame(elapsed: Double): Int {
        if (!elapsed.isFinite() || elapsed < 0.0 || elapsed >= SNOW_PUFF_DURATION) return -1
        return ((elapsed / SNOW_PUFF_DURATION) * SNOW_PUFF_FRAMES).toInt().coerceIn(0, SNOW_PUFF_FRAMES - 1)
    }
}
