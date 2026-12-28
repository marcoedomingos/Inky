package inky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameModelTest {
    @Test
    fun voidIsSafeUntimedPracticeUntilExplicitlyContinued() {
        val game = GameModel()

        game.advance(GameModel.WHITE_VOID_DURATION * 5)

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())
        assertEquals(0.0, game.getRunTimeSeconds())
        assertEquals(3, game.getLives())
        assertEquals(0.0, game.getPhaseDuration())

        game.pressSpace()
        assertTrue(game.isAirborne())
        game.advance(1.4)
        assertFalse(game.isAirborne())
        game.pressSpace()
        assertTrue(game.isAirborne())

        game.continueFromVoid()

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
        assertFalse(game.isAirborne())
        assertEquals(0.0, game.getPhaseElapsed())
        assertEquals(0.0, game.getRunTimeSeconds())

        game.continueFromVoid()
        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
    }

    @Test
    fun ignoresInvalidTimeSteps() {
        val game = GameModel()
        game.advance(Double.NaN)
        game.advance(Double.POSITIVE_INFINITY)
        game.advance(-1.0)
        game.advance(0.0)

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())
        assertEquals(0.0, game.getPhaseElapsed())
    }

    @Test
    fun walkingIntoLavaGapRetriesFromLevelStart() {
        val game = GameModel()
        game.continueFromVoid()
        game.setMoveDirection(1)
        while (game.getLives() == 3) game.advance(0.02)

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
        assertEquals(2, game.getLives())
        assertEquals(0.0, game.getLevelX())
    }

    @Test
    fun standingStillIsSafeAndNothingHappensOnATimer() {
        val game = GameModel()
        game.continueFromVoid()
        game.advance(120.0)

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
        assertEquals(3, game.getLives())
    }

    @Test
    fun walkingForwardThroughTheVoidReachesTheExit() {
        val game = GameModel()
        game.setMoveDirection(1)
        game.advance(GameModel.VOID_EXIT_DISTANCE + 1.0)
        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
    }

    @Test
    fun voidGraduallyTurnsMoltenAsMemoryTriggersAreFound() {
        val game = GameModel()
        game.advance(30.0)
        assertEquals(0.0, game.getMoltenReveal())

        game.setMoveDirection(1)
        while (game.getFoundVoidTriggers() == 0) game.advance(0.02)
        game.setMoveDirection(0)
        game.advance(3.0)
        val partial = game.getMoltenReveal()
        assertTrue(partial > 0.3 && partial < 0.4)
        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())

        game.setMoveDirection(1)
        while (game.getPhase() == GameModel.Phase.WHITE_VOID) game.advance(0.02)
        assertEquals(3, game.getFoundVoidTriggers())
        assertEquals(1.0, game.getMoltenReveal())
    }

    @Test
    fun naturalVoidTransitionDoesNotTeleportInkyOrJumpTheCamera() {
        val game = GameModel()
        game.setMoveDirection(1)
        var prevScreenX = game.getScreenX()
        var prevCamera = game.getCameraDistance()
        while (game.getPhase() == GameModel.Phase.WHITE_VOID) {
            prevScreenX = game.getScreenX()
            prevCamera = game.getCameraDistance()
            if (game.getLevelX() > GameModel.VOID_EXIT_DISTANCE - 0.2 && !game.isAirborne()) {
                game.pressSpace()
            }
            game.advance(0.02)
        }

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase())
        assertEquals(prevScreenX, game.getScreenX(), 0.02)
        assertTrue(game.getCameraDistance() - prevCamera in 0.0..0.03)
        assertTrue(game.isAirborne(), "Seamless transition must preserve mid-jump motion")
        assertTrue(game.getRunSpeed() > 0.9, "Seamless transition must preserve running momentum")
    }

    @Test
    fun moltenTilesetFramesLavaGapsWithSculptedCliffEdges() {
        val hazards = doubleArrayOf(3.5)
        var firstGap = -1
        var lastGap = -1
        for (col in 20..40) {
            if (MoltenTileset.isGapColumn(col, 0.0, hazards)) {
                if (firstGap < 0) firstGap = col
                lastGap = col
                assertEquals(-1, MoltenTileset.tileIndex(col, 0, 0.0, hazards))
            }
        }
        assertTrue(firstGap > 20 && lastGap >= firstGap)
        assertEquals(4, MoltenTileset.tileIndex(firstGap - 1, 0, 0.0, hazards) % MoltenTileset.COLUMNS)
        assertEquals(0, MoltenTileset.tileIndex(lastGap + 1, 0, 0.0, hazards) % MoltenTileset.COLUMNS)
    }

    @Test
    fun moltenEraIncludesChasmsSpikesAndLavaDripsWhileChasmsAloneBreakTiles() {
        val game = GameModel()
        game.continueFromVoid()
        val starts = game.getHazardStarts()
        val chasms = game.getChasmStarts()
        assertEquals(5, starts.size)
        assertEquals(3, chasms.size)
        assertEquals(GameModel.MoltenHazardKind.LAVA_CHASM, game.getMoltenHazardKind(0))
        assertEquals(GameModel.MoltenHazardKind.ROCK_SPIKES, game.getMoltenHazardKind(1))
        assertEquals(GameModel.MoltenHazardKind.LAVA_DRIP, game.getMoltenHazardKind(3))

        val frames = (0 until 8).map { MoltenProps.lavaFrameIndex(it * 0.115 + 0.01, 0) }.toSet()
        assertEquals(8, frames.size)
        assertTrue(IceTileset.tileIndex(10, 0) in 1..3)
    }

    @Test
    fun geyserBlastsToStarryOrbitSwapsGroundToIceAgeAndBuildsSnowMountain() {
        val game = GameModel()
        game.continueFromVoid()

        // Endless river of lava opens up past the geyser cliff edge.
        val chasms = game.getChasmStarts()
        val river = game.getLavaRiverStart()
        val firstRiverCol = kotlin.math.ceil(river * MoltenTileset.TILES_PER_UNIT - 0.5).toInt()
        val cliffCol = firstRiverCol - 1
        assertEquals(4, MoltenTileset.tileIndex(cliffCol, 0, 0.0, chasms, river) % MoltenTileset.COLUMNS)
        assertTrue(MoltenTileset.isGapColumn(firstRiverCol, 0.0, chasms, GameModel.HAZARD_WIDTH, river))
        assertTrue(MoltenTileset.isGapColumn(firstRiverCol + 25, 0.0, chasms, GameModel.HAZARD_WIDTH, river))

        walkLevelSafely(game)
        assertEquals(GameModel.Phase.FALLING, game.getPhase())
        val launchScreenX = game.getScreenX()
        val launchCamera = game.getCameraDistance()
        assertTrue(game.getSkyAltitude() < 0.05)
        assertFalse(game.isFallingGroundIceAge())

        // Ascend to almost-orbit apex in starry sky; ground swaps to Ice Age while out of view.
        game.advance(3.4)
        assertEquals(1.0, game.getSkyAltitude(), 1e-6)
        assertTrue(game.isFallingGroundIceAge())

        // Remember Newton's Law, begin plunging, and tap Space repeatedly to pile up a Snow Mountain.
        game.advance(0.8)
        assertTrue(game.isPlungingFromOrbit())
        game.pressSpace()
        val oneTapHeight = game.getSnowMountainHeight()
        game.pressSpace()
        game.pressSpace()
        game.pressSpace()
        assertTrue(game.getSnowMountainHeight() > oneTapHeight)

        // Finish landing into Ice Age without horizontal teleport or camera snap, keeping the Snow Mountain behind.
        game.advance(3.35)
        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase())
        assertEquals(launchScreenX, game.getScreenX(), 0.02)
        assertEquals(launchCamera, game.getCameraDistance(), 0.02)
        assertTrue(game.getSnowMountainHeight() > 0.8)
        assertTrue(game.getSnowPuffFrame() in 0..3, "Landing on the Snow Mountain triggers the 4-frame snow puff")
    }

    @Test
    fun iceSpringPadsBounceInkyOntoFloatingIcePlatforms() {
        val game = GameModel()
        reachIceAge(game)
        assertEquals(GameModel.IceHazardKind.CRYSTAL_SPIKES, game.getIceHazardKind(0))
        assertEquals(GameModel.IceHazardKind.SPIKE_WHEEL, game.getIceHazardKind(4))

        game.setMoveDirection(1)
        var landedElevatedPlatform = false
        while (game.getPhase() == GameModel.Phase.ICE_AGE && game.getLevelX() < 14.5) {
            val x = game.getLevelX()
            if (!game.isAirborne() && game.getHazardStarts().any { it - x in 0.0..0.3 }) {
                game.pressSpace()
            }
            game.advance(0.02)
            if (!game.isAirborne() && game.getJumpHeight() > 0.4) {
                landedElevatedPlatform = true
            }
        }
        assertTrue(landedElevatedPlatform, "Spring pad should bounce Inky onto the elevated floating ice ledge")
        assertTrue(game.isMemoryCollected(5), "Elevated Memory Orb on floating ledge should be collected")
    }

    @Test
    fun snowTapMakesTheLandingSafe() {
        val game = GameModel()
        game.continueFromVoid()
        walkLevelSafely(game)
        assertEquals(GameModel.Phase.FALLING, game.getPhase())
        assertTrue(game.hasWaterHat())
        assertEquals(3, game.getLives())

        game.pressSpace()
        game.advance(8.0)

        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase())
        assertTrue(game.didLandOnSnow())
        assertTrue(game.isSnowPileBuilt())
    }

    @Test
    fun replayResetsRunStateButPreservesInitials() {
        val game = GameModel()
        reachIceAge(game)
        walkLevelSafely(game)
        assertEquals(GameModel.Phase.REVEAL, game.getPhase())
        assertEquals(100, game.getMemoryPercent())
        game.advance(GameModel.REVEAL_DURATION)

        assertEquals(GameModel.Phase.RESULTS, game.getPhase())
        game.enterInitial('I')
        game.enterInitial('N')
        game.enterInitial('K')
        game.pressSpace()

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase())
        assertEquals(3, game.getLives())
        assertEquals(0, game.getCollectedMemories())
        assertEquals("INK", game.getInitials())
    }

    private fun reachIceAge(game: GameModel) {
        game.continueFromVoid()
        walkLevelSafely(game)
        assertEquals(GameModel.Phase.FALLING, game.getPhase())
        game.pressSpace()
        game.advance(8.0)
        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase())
    }

    /** Holds right and jumps just before each hazard and across the mandatory Molten Era climb platforms. */
    private fun walkLevelSafely(game: GameModel) {
        val phase = game.getPhase()
        game.setMoveDirection(1)
        var safety = 0
        while (game.getPhase() == phase && safety++ < 4000) {
            val x = game.getLevelX()
            if (!game.isAirborne()) {
                val nearHazard = game.getHazardStarts().any { it - x in 0.0..0.3 }
                val nearCliff = phase == GameModel.Phase.MOLTEN_ERA && x in 17.85..18.30
                val nearPlatformEdge = phase == GameModel.Phase.MOLTEN_ERA &&
                    MoltenProps.PLATFORMS.any { x in (it.endX - 0.20)..it.endX }
                if (nearHazard || nearCliff || nearPlatformEdge) {
                    game.pressSpace()
                }
            } else if (phase == GameModel.Phase.MOLTEN_ERA &&
                x >= GameModel.MOLTEN_LENGTH &&
                game.getVerticalVelocity() < -0.2 &&
                game.getAirJumpsRemaining() > 0
            ) {
                game.pressSpace()
            }
            game.advance(0.02)
        }
        game.setMoveDirection(0)
    }
}