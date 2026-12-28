package inky;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameModelTest {
    @Test
    void voidIsAnUntimedPracticeAreaUntilExplicitContinue() {
        GameModel game = new GameModel();

        game.advance(GameModel.WHITE_VOID_DURATION * 5);

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase());
        assertEquals(0.0, game.getRunTimeSeconds());
        assertEquals(3, game.getLives());
        assertEquals(0.0, game.getPhaseDuration());

        game.pressSpace();
        assertTrue(game.isAirborne());
        game.advance(1.4);
        assertFalse(game.isAirborne());
        game.pressSpace();
        assertTrue(game.isAirborne());

        game.continueFromVoid();
        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase());
        assertFalse(game.isAirborne());
        assertEquals(0.0, game.getPhaseElapsed());
        assertEquals(0.0, game.getRunTimeSeconds());

        game.continueFromVoid();
        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase());
    }

    @Test
    void unjumpedLavaGapCostsLifeAndRetriesCurrentEra() {
        GameModel game = new GameModel();
        game.continueFromVoid();

        game.setMoveDirection(1);
        while (game.getLives() == 3) {
            game.advance(0.02);
        }

        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase());
        assertEquals(2, game.getLives());
        assertEquals(0.0, game.getLevelX());
    }

    @Test
    void jumpingClearsLavaGapsAndGeyserStartsSlowMotionFall() {
        GameModel game = new GameModel();
        reachMoltenEra(game);

        walkLevelSafely(game);

        assertEquals(GameModel.Phase.FALLING, game.getPhase());
        assertTrue(game.hasWaterHat());
        assertEquals(3, game.getLives());
    }

    @Test
    void snowPileMakesTheLandingSafeAndMissingSnowRetriesTheFall() {
        GameModel game = new GameModel();
        reachFalling(game);

        game.advance(8.0);
        assertEquals(GameModel.Phase.FALLING, game.getPhase());
        assertEquals(2, game.getLives());

        game.pressSpace();
        assertTrue(game.isSnowPileBuilt());
        game.advance(8.0);

        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase());
        assertTrue(game.didLandOnSnow());
    }

    @Test
    void collectedOrbsSurviveRetriesAndAFullRunCanBeReplayed() {
        GameModel game = new GameModel();
        reachIceAge(game);

        game.setMoveDirection(1);
        while (game.getLives() == 3) {
            game.advance(0.02);
        }

        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase());
        assertEquals(1, game.getCollectedMemories());
        assertEquals(2, game.getLives());

        walkLevelSafely(game);
        assertEquals(100, game.getMemoryPercent());
        assertEquals(GameModel.Phase.REVEAL, game.getPhase());

        while (game.getPhase() == GameModel.Phase.REVEAL) {
            game.pressSpace();
        }
        assertEquals(GameModel.Phase.RESULTS, game.getPhase());

        game.enterInitial('I');
        game.enterInitial('N');
        game.enterInitial('K');
        assertEquals("INK", game.getInitials());
        game.pressSpace();

        assertEquals(GameModel.Phase.WHITE_VOID, game.getPhase());
        assertEquals(0, game.getCollectedMemories());
        assertEquals(3, game.getLives());
        assertEquals("INK", game.getInitials());
        assertFalse(game.didLandOnSnow());
    }

    private static void reachMoltenEra(GameModel game) {
        game.continueFromVoid();
        assertEquals(GameModel.Phase.MOLTEN_ERA, game.getPhase());
    }

    private static void reachFalling(GameModel game) {
        reachMoltenEra(game);
        walkLevelSafely(game);
        assertEquals(GameModel.Phase.FALLING, game.getPhase());
    }

    private static void reachIceAge(GameModel game) {
        reachFalling(game);
        game.pressSpace();
        game.advance(8.0);
        assertEquals(GameModel.Phase.ICE_AGE, game.getPhase());
    }

    private static void walkLevelSafely(GameModel game) {
        GameModel.Phase phase = game.getPhase();
        game.setMoveDirection(1);
        while (game.getPhase() == phase) {
            double x = game.getLevelX();
            if (!game.isAirborne()) {
                for (double start : game.getHazardStarts()) {
                    if (start - x >= 0.0 && start - x <= 0.3) {
                        game.pressSpace();
                        break;
                    }
                }
                if (phase == GameModel.Phase.MOLTEN_ERA) {
                    if (x >= 17.85 && x <= 18.30) {
                        game.pressSpace();
                    } else {
                        for (MoltenProps.Platform p : MoltenProps.INSTANCE.getPLATFORMS()) {
                            if (x >= p.getEndX() - 0.20 && x <= p.getEndX()) {
                                game.pressSpace();
                                break;
                            }
                        }
                    }
                }
            } else if (phase == GameModel.Phase.MOLTEN_ERA && x >= GameModel.MOLTEN_LENGTH
                    && game.getVerticalVelocity() < -0.2 && game.getAirJumpsRemaining() > 0) {
                game.pressSpace();
            }
            game.advance(0.02);
        }
        game.setMoveDirection(0);
    }
}