package inky

/** Layout of `drawable-nodpi/molten_tiles.png`: 5×5 tiles; row 0 is the rock surface, rows 1–4 are rock fill. */
object MoltenTileset {
    const val COLUMNS = 5
    const val TILE_SIZE = 64

    /** Ground pixels scrolled per unit of [GameModel.getDistance]. */
    const val SCROLL_TILES_PER_SECOND = 4.0

    /** Atlas tile index for a world column and a depth row (0 = surface), using only seamless inner tiles. */
    fun tileIndex(column: Int, row: Int): Int {
        val atlasRow = if (row <= 0) 0 else 1 + (row - 1) % 3
        val variant = (column * 7 + row * 3).mod(3)
        return atlasRow * COLUMNS + 1 + variant
    }
}
