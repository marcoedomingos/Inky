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
            for (int x = 160; x < 260; x++) {
                if (idle.getRGB(x, y) != airborne.getRGB(x, y)) changedPixels++;
            }
        }
        assertTrue(changedPixels > 500, "Jumping should visibly change the rendered character position");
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