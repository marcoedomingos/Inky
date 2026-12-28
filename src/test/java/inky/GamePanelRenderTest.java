package inky;

import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GamePanelRenderTest {
    @Test
    void rendersTheSpriteAndMovesItDuringAJump() {
        GameModel model = new GameModel();
        GamePanel panel = new GamePanel(model, false);
        panel.setSize(960, 540);

        BufferedImage idle = render(panel);
        model.pressSpace();
        model.advance(0.45);
        BufferedImage airborne = render(panel);

        int changedPixels = 0;
        for (int y = 180; y < 440; y++) {
            for (int x = 40; x < 260; x++) {
                if (idle.getRGB(x, y) != airborne.getRGB(x, y)) changedPixels++;
            }
        }
        assertTrue(changedPixels > 500, "Jumping should visibly change the rendered character position");
    }

    @Test
    void voidGraduallyPaintsMoltenLayersAsTriggersAreFound() {
        GameModel model = new GameModel();
        GamePanel panel = new GamePanel(model, false);
        panel.setSize(960, 540);

        BufferedImage pureVoid = render(panel);
        int pureSkyRgb = pureVoid.getRGB(480, 95);
        int pureGroundRgb = pureVoid.getRGB(480, 460);

        model.setMoveDirection(1);
        while (model.getFoundVoidTriggers() < 1) {
            model.advance(0.02);
        }
        model.setMoveDirection(0);
        model.advance(2.0);
        BufferedImage afterFirstTrigger = render(panel);
        assertTrue(pureGroundRgb != afterFirstTrigger.getRGB(480, 460),
                "First memory trigger should reveal the Molten Era rock ground");

        model.setMoveDirection(1);
        while (model.getPhase() == GameModel.Phase.WHITE_VOID) {
            model.advance(0.02);
        }
        BufferedImage moltenScene = render(panel);
        assertEquals(GameModel.Phase.MOLTEN_ERA, model.getPhase());
        assertTrue(pureSkyRgb != moltenScene.getRGB(480, 95),
                "Finding all memory triggers should transform the white sky into the Molten Era night sky");
    }

    @Test
    void geyserApexShowsStarrySkyWithNoGroundAtBottom() {
        GameModel model = new GameModel();
        model.continueFromVoid();
        model.setMoveDirection(1);
        while (model.getPhase() == GameModel.Phase.MOLTEN_ERA) {
            double x = model.getLevelX();
            if (!model.isAirborne()) {
                for (double s : model.getHazardStarts()) {
                    if (s - x >= 0.0 && s - x <= 0.3) {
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
            model.advance(0.02);
        }
        model.setMoveDirection(0);
        model.advance(3.4); // near-orbit starry apex (u ~ 0.45, skyAltitude == 1.0)
        assertEquals(1.0, model.getSkyAltitude(), 1e-6);

        GamePanel panel = new GamePanel(model, false);
        panel.setSize(960, 540);
        BufferedImage apex = render(panel);
        java.awt.Color bottomSample = new java.awt.Color(apex.getRGB(120, 520));
        assertTrue(bottomSample.getRed() < 60 && bottomSample.getBlue() < 110,
                "Near-orbit camera apex should show dark starry sky at the bottom of the viewport, not ground");
    }

    @Test
    void enterContinuesFromTheVoidButDoesNotSkipLaterPhases() {
        GameModel model = new GameModel();
        GamePanel panel = new GamePanel(model, false);

        panel.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                KeyEvent.VK_ENTER, '\n'));
        assertEquals(GameModel.Phase.MOLTEN_ERA, model.getPhase());

        panel.keyPressed(new KeyEvent(panel, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                KeyEvent.VK_ENTER, '\n'));
        assertEquals(GameModel.Phase.MOLTEN_ERA, model.getPhase());
    }

    private static BufferedImage render(GamePanel panel) {
        BufferedImage image = new BufferedImage(960, 540, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        panel.paint(graphics);
        graphics.dispose();
        return image;
    }
}