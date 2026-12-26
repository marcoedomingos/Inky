package inky;

import org.junit.jupiter.api.Test;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import static org.junit.jupiter.api.Assertions.assertNotEquals;

class GamePanelTest {
    @Test
    void whiteVoidSceneRendersWithoutAWindow() {
        GamePanel panel = new GamePanel(new GameModel(), false);
        panel.setSize(960, 540);
        BufferedImage image = new BufferedImage(960, 540, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();

        panel.paint(graphics);

        graphics.dispose();
        assertNotEquals(0, image.getRGB(20, 20));
    }
}