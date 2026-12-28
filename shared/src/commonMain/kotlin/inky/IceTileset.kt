package inky

/**
 * World-locked tiling rules for `drawable-nodpi/ice_tiles.png` (5×2 tiles of 128×128 px):
 * row 0 is the snow-draped stone surface and row 1 is seamless subsurface grey stone.
 */
object IceTileset {
    const val COLUMNS = 5
    const val TILE_SIZE = 128

    fun tileIndex(column: Int, row: Int): Int {
        val atlasRow = if (row <= 0) 0 else 1
        // Columns 1 and 2 are the left and right halves of the wide snow-capped rock block, tiling seamlessly in pairs.
        val atlasCol = 1 + column.mod(2)
        return atlasRow * COLUMNS + atlasCol
    }

    fun sourceX(tileIndex: Int): Int = (tileIndex % COLUMNS) * TILE_SIZE

    fun sourceWidth(): Int = TILE_SIZE

    fun sourceY(tileIndex: Int): Int = (tileIndex / COLUMNS) * TILE_SIZE

    fun sourceHeight(tileIndex: Int): Int = TILE_SIZE
}
