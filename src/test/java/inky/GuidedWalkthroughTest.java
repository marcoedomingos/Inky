package inky;

import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuidedWalkthroughTest {
    private static final double DT = 1.0 / 60.0;

    @Test
    void guidedPlaythroughMaintainsFluidMotionAndConsistentGraphicsAcrossAllPhases() throws Exception {
        GameModel model = new GameModel();
        GamePanel panel = new GamePanel(model, false);
        panel.setSize(960, 540);
        Field animTime = GamePanel.class.getDeclaredField("animationTimeSeconds");
        animTime.setAccessible(true);

        double clock = 0.0;
        double prevScreenX = model.getScreenX();
        double prevCamera = model.getCameraDistance();

        // 1. WHITE_VOID: walk right, jump near exit, find all 3 crystal memory triggers, cross seamlessly into MOLTEN_ERA.
        model.setMoveDirection(1);
        int safetySteps = 0;
        while (model.getPhase() == GameModel.Phase.WHITE_VOID && safetySteps++ < 2500) {
            if (model.getLevelX() > GameModel.VOID_EXIT_DISTANCE - 0.18 && !model.isAirborne()) {
                model.pressSpace();
            }
            clock = stepFluidly(model, clock, prevScreenX, prevCamera);
            prevScreenX = model.getScreenX();
            prevCamera = model.getCameraDistance();
        }
        assertEquals(GameModel.Phase.MOLTEN_ERA, model.getPhase());
        assertEquals(3, model.getFoundVoidTriggers());
        assertEquals(1.0, model.getMoltenReveal(), 1e-6);

        // 2. MOLTEN_ERA: jump all 5 hazards (chasms, spikes, lava drip), inspect chasm & parallax rendering, reach geyser.
        BufferedImage moltenChasmSnap = null;
        safetySteps = 0;
        while (model.getPhase() == GameModel.Phase.MOLTEN_ERA && safetySteps++ < 4000) {
            double x = model.getLevelX();
            if (!model.isAirborne()) {
                for (double hazardStart : model.getHazardStarts()) {
                    if (hazardStart - x >= 0.0 && hazardStart - x <= 0.28) {
                        model.pressSpace();
                        break;
                    }
                }
                if (x >= 17.85 && x <= 18.30) {
                    model.pressSpace();
                } else {
                    for (MoltenProps.Platform p : MoltenProps.INSTANCE.getPLATFORMS()) {
                        if (x >= p.getEndX() - 0.20 && x <= p.getEndX()) {
                            model.pressSpace();
                            break;
                        }
                    }
                }
            } else if (x >= GameModel.MOLTEN_LENGTH && model.getVerticalVelocity() < -0.2 && model.getAirJumpsRemaining() > 0) {
                model.pressSpace();
            }
            if (moltenChasmSnap == null && x > 3.1 && x < 3.6) {
                animTime.setDouble(panel, clock);
                moltenChasmSnap = render(panel);
            }
            clock = stepFluidly(model, clock, prevScreenX, prevCamera);
            prevScreenX = model.getScreenX();
            prevCamera = model.getCameraDistance();
        }
        assertEquals(GameModel.Phase.FALLING, model.getPhase());
        assertTrue(moltenChasmSnap != null, "Should capture a Molten Era lava chasm frame during the guided run");
        assertNonBlankScene(moltenChasmSnap);

        // 3. FALLING: verify smooth upward camera pan (no flat ceiling cutoff bar across sky), starry apex,
        // Newton's Law plunge, upper-center SNOW MOUNTAIN build HUD, and seamless touchdown into ICE_AGE.
        model.setMoveDirection(0);
        BufferedImage midAscentSnap = null;
        BufferedImage starryApexSnap = null;
        BufferedImage snowBuildSnap = null;
        boolean builtSnow = false;
        safetySteps = 0;
        while (model.getPhase() == GameModel.Phase.FALLING && safetySteps++ < 1200) {
            double u = model.getFallingProgress();
            if (midAscentSnap == null && u >= 0.10 && u <= 0.14) {
                animTime.setDouble(panel, clock);
                midAscentSnap = render(panel);
            }
            if (starryApexSnap == null && Math.abs(model.getSkyAltitude() - 1.0) < 1e-4 && u >= 0.44) {
                animTime.setDouble(panel, clock);
                starryApexSnap = render(panel);
            }
            if (!builtSnow && model.isPlungingFromOrbit() && u >= 0.72) {
                for (int tap = 0; tap < 5; tap++) {
                    model.pressSpace();
                }
                builtSnow = true;
            }
            if (snowBuildSnap == null && builtSnow && u >= 0.86) {
                animTime.setDouble(panel, clock);
                snowBuildSnap = render(panel);
            }
            clock = stepFluidly(model, clock, prevScreenX, prevCamera);
            prevScreenX = model.getScreenX();
            prevCamera = model.getCameraDistance();
        }
        assertEquals(GameModel.Phase.ICE_AGE, model.getPhase());
        assertTrue(model.didLandOnSnow(), "Guided run must land safely on the built Snow Mountain");
        assertTrue(midAscentSnap != null && starryApexSnap != null && snowBuildSnap != null);
        assertNoHorizontalCeilingCutoffInSky(midAscentSnap);
        Color apexBottom = new Color(starryApexSnap.getRGB(140, 520));
        assertTrue(apexBottom.getRed() < 60 && apexBottom.getBlue() < 110,
                "Starry near-orbit apex must not show ground at the bottom of the screen");
        assertNonBlankScene(snowBuildSnap);

        // 4. ICE_AGE: verify 0% progress bar vs 100% progress bar, bounce on Ice Spring Pads onto Floating Ice Platforms,
        // collect all 8 Memory Orbs, jump hazards, and reach the tattered Finish Flag.
        animTime.setDouble(panel, clock);
        BufferedImage iceStartSnap = render(panel);

        model.setMoveDirection(1);
        boolean landedOnFloatingPlatform = false;
        safetySteps = 0;
        while (model.getPhase() == GameModel.Phase.ICE_AGE && safetySteps++ < 4500) {
            double x = model.getLevelX();
            if (!model.isAirborne()) {
                if (model.getJumpHeight() > 0.4) {
                    landedOnFloatingPlatform = true;
                }
                for (double hazardStart : model.getHazardStarts()) {
                    if (hazardStart - x >= 0.0 && hazardStart - x <= 0.28) {
                        model.pressSpace();
                        break;
                    }
                }
            }
            clock = stepFluidly(model, clock, prevScreenX, prevCamera);
            prevScreenX = model.getScreenX();
            prevCamera = model.getCameraDistance();
        }
        model.setMoveDirection(0);
        assertEquals(GameModel.Phase.REVEAL, model.getPhase());
        assertTrue(landedOnFloatingPlatform, "Guided run must bounce onto at least one elevated Floating Ice Platform");
        assertEquals(GameModel.MEMORY_TOTAL, model.getCollectedMemories());
        assertEquals(100, model.getMemoryPercent());
        assertEquals(3, model.getLives(), "Guided walkthrough should clear the entire game without losing a life");

        // Verify the frosted HUD progress bar visibly filled between 0% and 100% memory restoration.
        animTime.setDouble(panel, clock);
        BufferedImage revealEarly = render(panel);
        int progressBarChanged = countChangedPixels(iceStartSnap, revealEarly, 225, 68, 390, 82);
        assertTrue(progressBarChanged > 120,
                "HUD frosted progress bar must visibly fill from 0% to 100% as memories are collected");

        // 5. REVEAL -> RESULTS: verify Cloud9 planets actually orbit over time, then advance to arcade results.
        animTime.setDouble(panel, clock + 4.0);
        BufferedImage revealLater = render(panel);
        int cosmicMotionPixels = countChangedPixels(revealEarly, revealLater, 160, 120, 800, 420);
        assertTrue(cosmicMotionPixels > 800, "Cloud9 cosmic reveal planets and stars must animate smoothly over time");

        while (model.getPhase() == GameModel.Phase.REVEAL) {
            model.pressSpace();
        }
        assertEquals(GameModel.Phase.RESULTS, model.getPhase());
        model.enterInitial('I');
        model.enterInitial('N');
        model.enterInitial('K');
        assertEquals("INK", model.getInitials());

        BufferedImage resultsSnap = render(panel);
        assertNonBlankScene(resultsSnap);

        model.pressSpace();
        assertEquals(GameModel.Phase.WHITE_VOID, model.getPhase());
    }

    @Test
    void coyoteTimeAllowsJumpingShortlyAfterSteppingOffFloatingIcePlatform() {
        GameModel model = new GameModel();
        model.continueFromVoid();
        model.setMoveDirection(1);
        while (model.getPhase() == GameModel.Phase.MOLTEN_ERA) {
            double x = model.getLevelX();
            if (!model.isAirborne()) {
                for (double s : model.getHazardStarts()) {
                    if (s - x >= 0.0 && s - x <= 0.28) {
                        model.pressSpace();
                        break;
                    }
                }
                if (x >= 17.85 && x <= 18.30) {
                    model.pressSpace();
                } else {
                    for (MoltenProps.Platform p : MoltenProps.INSTANCE.getPLATFORMS()) {
                        if (x >= p.getEndX() - 0.20 && x <= p.getEndX()) {
                            model.pressSpace();
                            break;
                        }
                    }
                }
            } else if (x >= GameModel.MOLTEN_LENGTH && model.getVerticalVelocity() < -0.2 && model.getAirJumpsRemaining() > 0) {
                model.pressSpace();
            }
            model.advance(DT);
        }
        model.setMoveDirection(0);
        model.pressSpace();
        model.advance(8.0);
        assertEquals(GameModel.Phase.ICE_AGE, model.getPhase());

        // Walk onto first spring pad (x = 12.38) and land on first floating platform (12.90..13.62).
        model.setMoveDirection(1);
        while (model.getLevelX() < 13.45) {
            double x = model.getLevelX();
            if (!model.isAirborne()) {
                for (double s : model.getHazardStarts()) {
                    if (s - x >= 0.0 && s - x <= 0.28) {
                        model.pressSpace();
                        break;
                    }
                }
                if (x >= 17.85 && x <= 18.30) {
                    model.pressSpace();
                } else {
                    for (MoltenProps.Platform p : MoltenProps.INSTANCE.getPLATFORMS()) {
                        if (x >= p.getEndX() - 0.20 && x <= p.getEndX()) {
                            model.pressSpace();
                            break;
                        }
                    }
                }
            } else if (x >= GameModel.MOLTEN_LENGTH && model.getVerticalVelocity() < -0.2 && model.getAirJumpsRemaining() > 0) {
                model.pressSpace();
            }
            model.advance(DT);
        }
        assertFalse(model.isAirborne());
        assertTrue(model.getJumpHeight() > 0.5, "Inky should be standing on the elevated floating ice platform");

        // Walk right off the platform edge (13.62), wait 3 frames (0.05s < 0.12s coyote window), then press Space!
        while (!model.isAirborne()) {
            model.advance(DT);
        }
        model.advance(DT * 2);
        assertTrue(model.getVerticalVelocity() <= 0.0, "Inky has stepped off the platform and started falling");
        model.pressSpace();
        assertTrue(model.getVerticalVelocity() > 1.5, "Coyote time should grant a responsive jump right after leaving a ledge");
    }

    private static double stepFluidly(GameModel model, double clock, double prevScreenX, double prevCamera) {
        model.advance(DT);
        double dxScreen = Math.abs(model.getScreenX() - prevScreenX);
        double dxCam = Math.abs(model.getCameraDistance() - prevCamera);
        assertTrue(dxScreen < 0.035,
                "Inky screenX jumped discontinuously by " + dxScreen + " in phase " + model.getPhase());
        assertTrue(dxCam < 0.045,
                "Camera jumped discontinuously by " + dxCam + " in phase " + model.getPhase());
        return clock + DT;
    }

    private static void assertNonBlankScene(BufferedImage image) {
        int first = image.getRGB(10, 10);
        int distinct = 0;
        for (int y = 40; y < 500; y += 20) {
            for (int x = 40; x < 920; x += 30) {
                if (image.getRGB(x, y) != first) {
                    distinct++;
                }
            }
        }
        assertTrue(distinct > 40, "Rendered frame should contain rich non-blank scene graphics");
    }

    /** Ensures molten_rocks.png's top edge does not drop across the sky as a sharp horizontal black bar during ascent. */
    private static void assertNoHorizontalCeilingCutoffInSky(BufferedImage image) {
        for (int y = 95; y < 320; y++) {
            int abruptTransitions = 0;
            for (int x = 80; x < 880; x += 16) {
                Color above = new Color(image.getRGB(x, y - 2));
                Color below = new Color(image.getRGB(x, y + 2));
                int lumAbove = above.getRed() + above.getGreen() + above.getBlue();
                int lumBelow = below.getRed() + below.getGreen() + below.getBlue();
                if (lumAbove - lumBelow > 95) {
                    abruptTransitions++;
                }
            }
            assertTrue(abruptTransitions < 35,
                    "Detected sharp full-width horizontal ceiling cutoff bar across sky at y=" + y);
        }
    }

    private static int countChangedPixels(BufferedImage a, BufferedImage b, int x0, int y0, int x1, int y1) {
        int changed = 0;
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                if (a.getRGB(x, y) != b.getRGB(x, y)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    private static BufferedImage render(GamePanel panel) {
        BufferedImage image = new BufferedImage(960, 540, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        return image;
    }
}
