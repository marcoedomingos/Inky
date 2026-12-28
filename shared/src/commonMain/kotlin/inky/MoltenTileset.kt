package inky

import kotlin.jvm.JvmOverloads

/**
 * Layout and world-locked tiling rules for `drawable-nodpi/molten_tiles.png` (5×3 tiles of 128×128 px):
 * - Row 0 is the magma-cracked basalt surface; row 1 is subsurface basalt fill; row 2 is bottom trim.
 * - Column 0 is the left cliff edge, columns 1–3 are seamless interior basalt, and column 4 is the right cliff edge.
 */
object MoltenTileset {
    const val COLUMNS = 5
    const val TILE_SIZE = 128

    /** Number of ground tiles spanning one full screen width (960 px / 48 px = 20 tiles). */
    const val TILES_PER_SCREEN = 20

    /** World units map to 0.4 screen widths in [GameModel], so 1 world unit = 8 ground tiles. */
    const val TILES_PER_UNIT = 8.0

    /** At cameraDistance = 0, world X = 0 sits at screen fraction 0.1 = 2 tiles from the left edge. */
    const val ENTRY_TILES = 2.0

    private val NO_CHASMS = DoubleArray(0)

    /** Continuous tile coordinate aligned with the left edge of the screen for [cameraDistance]. */
    fun scrollTiles(cameraDistance: Double): Double = cameraDistance * TILES_PER_UNIT - ENTRY_TILES

    /** True when world tile [column] falls inside an open Molten Era lava chasm or the endless lava river at [riverStart]. */
    @JvmOverloads
    fun isGapColumn(
        column: Int,
        phaseStartDistance: Double,
        chasmStarts: DoubleArray,
        chasmWidth: Double = GameModel.HAZARD_WIDTH,
        riverStart: Double = Double.POSITIVE_INFINITY,
    ): Boolean {
        val levelX = (column + 0.5) / TILES_PER_UNIT - phaseStartDistance
        if (levelX >= riverStart) return true
        if (chasmStarts.isEmpty()) return false
        return chasmStarts.any { levelX >= it && levelX < it + chasmWidth }
    }

    /**
     * Atlas tile index for world [column] and depth [row] (0 = surface), or `-1` when [column] is open lava.
     * Uses sculpted cliff-edge columns (0 and 4) adjacent to lava chasms/rivers and deterministic variation indoors.
     */
    @JvmOverloads
    fun tileIndex(
        column: Int,
        row: Int,
        phaseStartDistance: Double = 0.0,
        chasmStarts: DoubleArray = NO_CHASMS,
        riverStart: Double = Double.POSITIVE_INFINITY,
    ): Int {
        if (isGapColumn(column, phaseStartDistance, chasmStarts, GameModel.HAZARD_WIDTH, riverStart)) return -1
        val atlasRow = if (row <= 0) 0 else 1
        val atlasCol = when {
            isGapColumn(column + 1, phaseStartDistance, chasmStarts, GameModel.HAZARD_WIDTH, riverStart) -> 4
            isGapColumn(column - 1, phaseStartDistance, chasmStarts, GameModel.HAZARD_WIDTH, riverStart) -> 0
            else -> 1 + mix(column, row).mod(3)
        }
        return atlasRow * COLUMNS + atlasCol
    }

    fun sourceX(tileIndex: Int): Int = (tileIndex % COLUMNS) * TILE_SIZE

    fun sourceWidth(tileIndex: Int): Int = TILE_SIZE

    fun sourceY(tileIndex: Int): Int = (tileIndex / COLUMNS) * TILE_SIZE

    fun sourceHeight(tileIndex: Int): Int = TILE_SIZE

    /** Opacity of the Molten Era basalt ground for a [GameModel.getMoltenReveal] value in 0..1. */
    fun groundAlpha(reveal: Double): Double = (reveal * 3.0).coerceIn(0.0, 1.0)

    /** Opacity of the midground volcanic cavern parallax layer for [reveal] in 0..1. */
    fun rocksAlpha(reveal: Double): Double = (reveal * 3.0 - 1.0).coerceIn(0.0, 1.0)

    /** Opacity of the deep glowing molten cavern backdrop, easing smoothly across all three triggers. */
    fun skyAlpha(reveal: Double): Double {
        val r = reveal.coerceIn(0.0, 1.0)
        return when {
            r <= 1.0 / 3.0 -> r * 0.36
            r <= 2.0 / 3.0 -> 0.12 + (r - 1.0 / 3.0) * 0.90
            else -> (0.42 + (r - 2.0 / 3.0) * 1.74).coerceIn(0.0, 1.0)
        }
    }

    private fun mix(column: Int, row: Int): Int {
        var h = column * 0x27d4eb2d xor (row * 0x165667b1)
        h = h xor (h ushr 15)
        h *= 0x2c1b3c6d
        return h ushr 16
    }
}
