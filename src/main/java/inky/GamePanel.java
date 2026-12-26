package inky;

import javax.swing.JPanel;
import javax.swing.Timer;
import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.KeyListener;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;

final class GamePanel extends JPanel implements KeyListener {
    private static final int WIDTH = 960;
    private static final int HEIGHT = 540;
    private static final int SPRITE_SIZE = CharacterAnimation.FRAME_SIZE;
    private static final Color HUD_INK = new Color(19, 34, 62);
    private static final BufferedImage INKY_SPRITES = loadCharacterSprites();
    private static final BufferedImage MOLTEN_TILES = loadImage("molten_tiles.png");
    private static final BufferedImage MOLTEN_SKY = loadImage("molten_sky.png");
    private static final BufferedImage MOLTEN_ROCKS = loadImage("molten_rocks.png");

    private final GameModel model;
    private final Timer timer;
    private long lastFrameNanos;
    private double animationTimeSeconds;
    private boolean spaceHeld;
    private boolean leftHeld;
    private boolean rightHeld;

    GamePanel() {
        this(new GameModel(), true);
    }

    GamePanel(GameModel model, boolean animate) {
        this.model = model;
        setFocusable(true);
        setBackground(Color.WHITE);
        addKeyListener(this);
        if (animate) {
            lastFrameNanos = System.nanoTime();
            timer = new Timer(16, this::onFrame);
            timer.start();
        } else {
            timer = null;
        }
    }

    private void onFrame(ActionEvent event) {
        long now = System.nanoTime();
        double delta = Math.min(0.1, (now - lastFrameNanos) / 1_000_000_000.0);
        lastFrameNanos = now;
        animationTimeSeconds += delta;
        model.advance(delta);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        double scale = Math.min(getWidth() / (double) WIDTH, getHeight() / (double) HEIGHT);
        double offsetX = (getWidth() - WIDTH * scale) / 2.0;
        double offsetY = (getHeight() - HEIGHT * scale) / 2.0;
        g.translate(offsetX, offsetY);
        g.scale(scale, scale);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

        drawScene(g);
        drawHud(g);
        if (model.getPhase() == GameModel.Phase.RESULTS || model.getPhase() == GameModel.Phase.GAME_OVER) {
            drawEndCard(g);
        }
        g.dispose();
    }

    private void drawScene(Graphics2D g) {
        switch (model.getPhase()) {
            case WHITE_VOID -> drawWhiteVoid(g);
            case MOLTEN_ERA -> drawMoltenEra(g);
            case FALLING -> drawFalling(g);
            case ICE_AGE -> drawIceAge(g);
            case REVEAL -> drawCosmicReveal(g);
            case RESULTS, GAME_OVER -> drawCosmicReveal(g);
        }
        if (model.getPhase() != GameModel.Phase.REVEAL) {
            drawInky(g);
        }
        drawNarration(g);
    }

    private void drawWhiteVoid(Graphics2D g) {
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, WIDTH, HEIGHT);
        drawMoltenBackdrop(g, model.getMoltenReveal());
        double[] triggers = model.getVoidTriggerPositions();
        for (int i = 0; i < triggers.length; i++) {
            if (!model.isVoidTriggerFound(i)) {
                int alpha = (int) (150 + 90 * Math.sin(animationTimeSeconds * 3 + i));
                g.setColor(new Color(255, 138, 61, alpha));
                g.fillOval((int) levelPx(triggers[i]) - 9, 362, 18, 18);
            }
        }
        drawCentered(g, "LEVEL 1  •  THE VOID  •  SAFE PRACTICE", WIDTH / 2, 145,
                new Font(Font.SANS_SERIF, Font.BOLD, 16), new Color(90, 112, 137));
        drawCentered(g, "[←/→] MOVE     [SPACE] JUMP     [ENTER] CONTINUE WHEN READY", WIDTH / 2, 173,
                new Font(Font.SANS_SERIF, Font.PLAIN, 14), new Color(110, 128, 149));
        drawFinishFlag(g, levelPx(model.getLevelLength()));
        if (model.getPhaseElapsed() < 3.0) {
            drawCentered(g, "A quiet white void…", WIDTH / 2, 205, new Font(Font.SANS_SERIF, Font.PLAIN, 22),
                    new Color(120, 136, 156));
        }
    }

    private void drawMoltenEra(Graphics2D g) {
        drawMoltenBackdrop(g, 1.0);

        int gapWidth = (int) Math.round(levelPx(GameModel.HAZARD_WIDTH) - levelPx(0));
        for (double gap : model.getHazardStarts()) {
            double x = levelPx(gap);
            if (x > -gapWidth && x < WIDTH + 10) {
                g.setColor(new Color(255, 113, 30));
                g.fillRect((int) x, 405, gapWidth, 135);
                g.setColor(new Color(255, 205, 97));
                g.fillOval((int) x + 12, 412, 26, 12);
                g.fillOval((int) x + gapWidth / 2, 418, 20, 14);
            }
        }
        double geyserX = levelPx(model.getLevelLength());
        if (geyserX > -80 && geyserX < WIDTH + 80) {
            g.setColor(new Color(88, 224, 255, 190));
            g.setStroke(new BasicStroke(12, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawArc((int) geyserX - 30, 345, 62, 72, 10, 160);
            g.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.drawLine((int) geyserX, 393, (int) geyserX - 9, 345);
            g.drawLine((int) geyserX, 393, (int) geyserX + 13, 339);
            g.setColor(new Color(166, 244, 255));
            g.fillOval((int) geyserX - 15, 329, 10, 16);
            g.fillOval((int) geyserX + 13, 316, 12, 19);
        }
    }

    private void drawFalling(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(54, 108, 183), 0, 430, new Color(196, 231, 252)));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        drawCloud(g, 70, 118, 1.0);
        drawCloud(g, 592, 92, 0.75);
        drawMountain(g, -130, 430, 410, 200, new Color(228, 243, 250));
        drawMountain(g, 440, 440, 520, 230, new Color(219, 237, 247));
        double progress = Math.min(1.0, model.getPhaseElapsed() / GameModel.FALLING_DURATION);
        g.setColor(new Color(255, 255, 255, 170));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        g.drawString("0.4×", 820, 125);
        drawSnowflakes(g, (int) (model.getPhaseElapsed() * 90));
        g.setColor(new Color(255, 255, 255, 210));
        g.fillRoundRect(330, 463, 300, 11, 10, 10);
        g.setColor(new Color(99, 207, 255));
        g.fillRoundRect(330, 463, (int) (300 * progress), 11, 10, 10);
    }

    private void drawIceAge(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(113, 177, 229), 0, 430, new Color(229, 248, 255)));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        drawMountain(g, -80, 371, 350, 205, new Color(191, 220, 241));
        drawMountain(g, 180, 378, 380, 240, new Color(166, 207, 235));
        drawMountain(g, 520, 370, 390, 220, new Color(194, 225, 243));
        drawMountain(g, 760, 380, 330, 220, new Color(162, 203, 231));
        g.setColor(new Color(216, 237, 247));
        g.fillRect(0, 408, WIDTH, HEIGHT - 408);
        drawSnowflakes(g, (int) (model.getPhaseElapsed() * 120));

        double[] memoryPositions = model.getMemoryPositions();
        for (int i = 0; i < memoryPositions.length; i++) {
            if (!model.isMemoryCollected(i)) {
                double x = levelPx(memoryPositions[i]);
                if (x > -30 && x < WIDTH + 30) {
                    drawOrb(g, (int) x, 365 - (i % 2) * 24);
                }
            }
        }
        for (double hazard : model.getHazardStarts()) {
            double x = levelPx(hazard + GameModel.HAZARD_WIDTH / 2) - 40;
            if (x > -110 && x < WIDTH + 110) {
                drawFrostBoulder(g, (int) x, 386);
                g.setColor(new Color(246, 253, 255));
                g.fillPolygon(new int[]{(int) x + 45, (int) x + 64, (int) x + 83},
                        new int[]{300, 372, 300}, 3);
            }
        }
        drawFinishFlag(g, levelPx(model.getLevelLength()));
    }

    /** Pixel x of a level position, using the same mapping as Inky's sprite. */
    private double levelPx(double levelX) {
        return 210 * model.levelToScreenX(levelX) / 0.32;
    }

    private void drawFinishFlag(Graphics2D g, double x) {
        if (x < -40 || x > WIDTH + 40) {
            return;
        }
        g.setColor(new Color(70, 90, 120));
        g.fillRect((int) x - 3, 300, 6, 112);
        g.setColor(new Color(255, 214, 92));
        g.fillPolygon(new int[]{(int) x + 3, (int) x + 53, (int) x + 3}, new int[]{302, 320, 338}, 3);
    }

    private void drawCosmicReveal(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(8, 13, 41), 0, HEIGHT, new Color(29, 48, 96)));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        for (int i = 0; i < 72; i++) {
            int x = (i * 197 + 43) % WIDTH;
            int y = (i * 113 + 27) % HEIGHT;
            int size = i % 9 == 0 ? 3 : 2;
            g.setColor(i % 4 == 0 ? new Color(177, 227, 255) : new Color(255, 255, 255, 190));
            g.fillOval(x, y, size, size);
        }

        int cx = 480;
        int cy = 255;
        g.setColor(new Color(148, 185, 255, 100));
        g.setStroke(new BasicStroke(2));
        g.drawOval(cx - 226, cy - 130, 452, 260);
        drawPlanet(g, cx, cy, 73, new Color(53, 152, 255), "EARTH");
        String[] names = {"MERCURY", "VENUS", "MARS", "JUPITER", "SATURN", "URANUS", "NEPTUNE", "PLUTO"};
        Color[] colors = {new Color(196, 192, 182), new Color(255, 181, 101), new Color(255, 103, 87),
                new Color(231, 179, 130), new Color(238, 214, 143), new Color(91, 226, 225),
                new Color(111, 155, 255), new Color(190, 166, 231)};
        for (int i = 0; i < names.length; i++) {
            double angle = -Math.PI / 2 + i * Math.PI * 2 / names.length;
            int x = cx + (int) (210 * Math.cos(angle));
            int y = cy + (int) (115 * Math.sin(angle));
            int radius = i == 2 ? 26 : 20;
            drawPlanet(g, x, y, radius, colors[i], names[i]);
        }
        g.setColor(new Color(115, 193, 255, 90));
        g.setStroke(new BasicStroke(6));
        g.drawOval(cx - 222, cy - 126, 444, 252);
    }

    private void drawInky(Graphics2D g) {
        double jumpOffset = model.getJumpHeight() * 120;
        double x = 210 * model.getScreenX() / 0.32;
        double characterBottom;
        if (model.getPhase() == GameModel.Phase.FALLING) {
            double progress = Math.min(1.0, model.getPhaseElapsed() / GameModel.FALLING_DURATION);
            characterBottom = 154 + progress * 224;
        } else {
            characterBottom = 416 - jumpOffset;
        }
        int frame = CharacterAnimation.INSTANCE.frameIndex(model.getPhase(), model.isAirborne(),
                model.getJumpProgress(), model.getPhaseElapsed(), animationTimeSeconds, model.getRunSpeed());
        int sourceX = frame % CharacterAnimation.COLUMNS * SPRITE_SIZE;
        int sourceY = frame / CharacterAnimation.COLUMNS * SPRITE_SIZE;
        int destinationSize = 80;
        double squash = model.getLandingSquash() * 0.22;
        double stretch = Math.min(0.15, Math.abs(model.getVerticalVelocity()) * 0.04);
        double scaleX = 1.0 + squash - stretch;
        double scaleY = 1.0 - squash + stretch;
        double lean = model.isAirborne() ? 0.0 : model.getRunSpeed() * 0.08;
        java.awt.geom.AffineTransform saved = g.getTransform();
        g.translate(x, characterBottom);
        g.rotate(lean);
        g.scale(scaleX * model.getFacing(), scaleY);
        int destinationX = (int) Math.round(-destinationSize / 2.0);
        int destinationY = (int) Math.round(-destinationSize * 145.0 / SPRITE_SIZE);
        g.drawImage(INKY_SPRITES, destinationX, destinationY, destinationX + destinationSize,
                destinationY + destinationSize, sourceX, sourceY, sourceX + SPRITE_SIZE,
                sourceY + SPRITE_SIZE, null);
        g.setTransform(saved);
        if (model.hasWaterHat()) {
            g.setColor(new Color(132, 239, 255, 220));
            g.fillOval((int) x - 15, (int) Math.round(characterBottom - 73), 28, 16);
            g.fillOval((int) x - 5, (int) Math.round(characterBottom - 81), 15, 18);
            g.setColor(Color.WHITE);
            g.fillOval((int) x - 2, (int) Math.round(characterBottom - 77), 4, 5);
        }
        if (model.getPhase() == GameModel.Phase.FALLING && model.isSnowPileBuilt()) {
            drawSnowPile(g, (int) x, 423);
        }
    }

    private void drawMoltenTiles(Graphics2D g, int top) {
        int size = 48;
        int tile = MoltenTileset.TILE_SIZE;
        double scroll = model.getCameraDistance() * MoltenTileset.SCROLL_TILES_PER_SECOND * size;
        int firstColumn = (int) Math.floor(scroll / size);
        int offset = (int) Math.round(scroll - firstColumn * (double) size);
        for (int row = 0; top + row * size < HEIGHT; row++) {
            for (int column = 0; column * size - offset < WIDTH; column++) {
                int index = MoltenTileset.INSTANCE.tileIndex(firstColumn + column, row);
                int sx = index % MoltenTileset.COLUMNS * tile;
                int sy = index / MoltenTileset.COLUMNS * tile;
                int dx = column * size - offset;
                int dy = top + row * size;
                g.drawImage(MOLTEN_TILES, dx, dy, dx + size, dy + size, sx, sy, sx + tile, sy + tile, null);
            }
        }
    }

    /** Molten Era layers (sky, rocks, tiles) with parallax; in the void they fade in one memory at a time. */
    private void drawMoltenBackdrop(Graphics2D g, double reveal) {
        double camera = model.getCameraDistance() * 312.5;
        java.awt.Composite saved = g.getComposite();
        drawLayer(g, MOLTEN_SKY, camera * 0.1, reveal * 3 - 2);
        drawLayer(g, MOLTEN_ROCKS, camera * 0.4, reveal * 3 - 1);
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER,
                (float) Math.max(0, Math.min(1, reveal * 3))));
        drawMoltenTiles(g, 408);
        g.setComposite(saved);
    }

    private void drawLayer(Graphics2D g, BufferedImage image, double scroll, double alpha) {
        float a = (float) Math.max(0, Math.min(1, alpha));
        if (a <= 0) {
            return;
        }
        java.awt.Composite saved = g.getComposite();
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a));
        int offset = (int) Math.round(scroll % WIDTH);
        g.drawImage(image, -offset, 0, WIDTH, HEIGHT, null);
        g.drawImage(image, WIDTH - offset, 0, WIDTH, HEIGHT, null);
        g.setComposite(saved);
    }

    private static BufferedImage loadImage(String name) {
        try (InputStream input = GamePanel.class.getResourceAsStream("/drawable-nodpi/" + name)) {
            if (input == null) {
                throw new IllegalStateException("Missing " + name);
            }
            return ImageIO.read(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load " + name, exception);
        }
    }

    private static BufferedImage loadCharacterSprites() {
        try (InputStream input = GamePanel.class.getResourceAsStream("/drawable-nodpi/inky_sprites.png")) {
            if (input == null) {
                throw new IllegalStateException("Missing Inky sprite atlas");
            }
            BufferedImage sprites = ImageIO.read(input);
            if (sprites == null || sprites.getWidth() != SPRITE_SIZE * CharacterAnimation.COLUMNS
                    || sprites.getHeight() != SPRITE_SIZE * CharacterAnimation.COLUMNS) {
                throw new IllegalStateException("Unexpected Inky sprite atlas dimensions");
            }
            return sprites;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load Inky sprite atlas", exception);
        }
    }

    private void drawHud(Graphics2D g) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        g.setColor(new Color(15, 31, 56, 205));
        g.fillRoundRect(20, 18, 245, 34, 17, 17);
        g.setColor(Color.WHITE);
        g.drawString("INKY  •  MEMORY RUN", 36, 40);
        g.setColor(new Color(255, 255, 255, 215));
        g.fillRoundRect(726, 18, 214, 34, 17, 17);
        g.setColor(HUD_INK);
        g.drawString("♥  " + model.getLives() + "     SCORE  " + model.getScore(), 744, 40);

        g.setColor(new Color(255, 255, 255, 215));
        g.fillRoundRect(20, 60, 174, 28, 14, 14);
        g.setColor(HUD_INK);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g.drawString("MEMORY  " + model.getMemoryPercent() + "%", 33, 79);
        drawProgress(g, 206, 68, 210, 12);
        g.setColor(new Color(15, 31, 56, 165));
        g.fillRoundRect(777, 60, 163, 28, 14, 14);
        g.setColor(Color.WHITE);
        if (model.getPhase() == GameModel.Phase.WHITE_VOID) {
            drawCentered(g, "PRACTICE • NO TIMER", 858, 79, new Font(Font.SANS_SERIF, Font.BOLD, 11), Color.WHITE);
        } else {
            g.drawString(String.format(java.util.Locale.ROOT, "TIME  %02d:%02d",
                    (int) model.getRunTimeSeconds() / 60, (int) model.getRunTimeSeconds() % 60), 794, 79);
        }

        if (model.getPhase() == GameModel.Phase.MOLTEN_ERA || model.getPhase() == GameModel.Phase.ICE_AGE) {
            drawCentered(g, "[SPACE] JUMP", 480, 505, new Font(Font.SANS_SERIF, Font.BOLD, 13),
                    new Color(30, 60, 91));
        }
        if (model.getPhase() == GameModel.Phase.FALLING && !model.isSnowPileBuilt()) {
            drawCentered(g, "TAP SPACE TO PILE SNOW!", 480, 434, new Font(Font.SANS_SERIF, Font.BOLD, 17),
                    new Color(25, 82, 133));
        }
        if (model.getPhase() == GameModel.Phase.REVEAL) {
            drawCentered(g, "SPACE  •  NEXT", 480, 505, new Font(Font.SANS_SERIF, Font.BOLD, 13), Color.WHITE);
        }
    }

    private void drawProgress(Graphics2D g, int x, int y, int width, int height) {
        double progress = model.getMemoryPercent() / 100.0;
        g.setColor(new Color(255, 255, 255, 210));
        g.fillRoundRect(x, y, width, height, height, height);
        g.setColor(new Color(56, 135, 231));
        g.fillRoundRect(x, y, (int) (width * progress), height, height, height);
    }

    private void drawNarration(Graphics2D g) {
        if (model.getPhase() == GameModel.Phase.RESULTS || model.getPhase() == GameModel.Phase.GAME_OVER) {
            return;
        }
        Color panel = model.getPhase() == GameModel.Phase.REVEAL
                ? new Color(8, 16, 40, 205) : new Color(255, 255, 255, 218);
        Color text = model.getPhase() == GameModel.Phase.REVEAL ? Color.WHITE : HUD_INK;
        g.setColor(panel);
        g.fillRoundRect(150, 450, 660, 43, 17, 17);
        drawCentered(g, model.getNarration(), WIDTH / 2, 477,
                new Font(Font.SANS_SERIF, Font.BOLD, 15), text);
    }

    private void drawEndCard(Graphics2D g) {
        g.setColor(new Color(5, 13, 34, 176));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        g.setColor(new Color(255, 255, 255, 245));
        g.fillRoundRect(220, 102, 520, 338, 30, 30);
        boolean won = model.getPhase() == GameModel.Phase.RESULTS;
        drawCentered(g, won ? "MEMORY RESTORED" : "RUN OVER", 480, 151,
                new Font(Font.SANS_SERIF, Font.BOLD, 25), new Color(25, 55, 96));
        drawCentered(g, won ? "YOU ARE EARTH • MEMBER #3 OF CLOUD9" : "Every run brings a little more back.",
                480, 180, new Font(Font.SANS_SERIF, Font.PLAIN, 13), new Color(80, 101, 130));

        drawStat(g, 278, 216, "TIME", formatTime(model.getRunTimeSeconds()));
        drawStat(g, 425, 216, "SCORE", Integer.toString(model.getScore()));
        drawStat(g, 572, 216, "MEMORY", model.getMemoryPercent() + "%");

        drawCentered(g, "3-LETTER ARCADE INITIALS", 480, 303,
                new Font(Font.SANS_SERIF, Font.BOLD, 12), new Color(77, 95, 122));
        String initials = model.getInitials();
        for (int i = 0; i < initials.length(); i++) {
            int x = 423 + i * 48;
            g.setColor(new Color(235, 243, 251));
            g.fillRoundRect(x, 317, 38, 48, 9, 9);
            g.setColor(new Color(31, 86, 148));
            g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 27));
            g.drawString(Character.toString(initials.charAt(i)), x + 10, 350);
        }
        drawCentered(g, "Type initials  •  BACKSPACE to edit", 480, 385,
                new Font(Font.SANS_SERIF, Font.PLAIN, 12), new Color(93, 111, 137));
        drawCentered(g, "[SPACE] PLAY AGAIN", 480, 414,
                new Font(Font.SANS_SERIF, Font.BOLD, 14), new Color(26, 105, 196));
        drawCentered(g, "Built with JetBrains + Junie", 480, 479,
                new Font(Font.SANS_SERIF, Font.BOLD, 12), new Color(228, 239, 255));
    }

    private void drawStat(Graphics2D g, int x, int y, String label, String value) {
        g.setColor(new Color(239, 245, 252));
        g.fillRoundRect(x, y, 122, 67, 12, 12);
        g.setColor(new Color(99, 116, 140));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        drawCentered(g, label, x + 61, y + 22, g.getFont(), g.getColor());
        g.setColor(new Color(23, 62, 111));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 21));
        drawCentered(g, value, x + 61, y + 50, g.getFont(), g.getColor());
    }

    private static void drawPlanet(Graphics2D g, int x, int y, int radius, Color color, String label) {
        g.setColor(new Color(color.getRed(), color.getGreen(), color.getBlue(), 45));
        g.fillOval(x - radius - 7, y - radius - 7, (radius + 7) * 2, (radius + 7) * 2);
        g.setPaint(new GradientPaint(x - radius, y - radius, color.brighter(), x + radius, y + radius,
                color.darker()));
        g.fillOval(x - radius, y - radius, radius * 2, radius * 2);
        g.setColor(new Color(255, 255, 255, 150));
        g.fillOval(x - radius / 2, y - radius / 2, Math.max(4, radius / 3), Math.max(4, radius / 4));
        if (radius > 40) {
            g.setColor(new Color(255, 255, 255, 195));
            g.drawArc(x - radius + 10, y - 6, radius * 2 - 20, 18, 0, 360);
        }
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, radius > 40 ? 10 : 8));
        drawCentered(g, label, x, y + radius + 12, g.getFont(), new Color(231, 242, 255));
    }

    private static void drawMountain(Graphics2D g, int x, int base, int width, int height, Color color) {
        Path2D mountain = new Path2D.Double();
        mountain.moveTo(x, base);
        mountain.lineTo(x + width * 0.28, base - height * 0.65);
        mountain.lineTo(x + width * 0.43, base - height);
        mountain.lineTo(x + width * 0.56, base - height * 0.55);
        mountain.lineTo(x + width * 0.76, base - height * 0.86);
        mountain.lineTo(x + width, base);
        mountain.closePath();
        g.setColor(color);
        g.fill(mountain);
        g.setColor(new Color(255, 255, 255, 110));
        g.drawLine((int) (x + width * 0.43), base - height, (int) (x + width * 0.51),
                (int) (base - height * 0.59));
    }

    private static void drawCloud(Graphics2D g, int x, int y, double scale) {
        g.setColor(new Color(255, 255, 255, 195));
        g.fillOval(x, y + 14, (int) (104 * scale), (int) (31 * scale));
        g.fillOval(x + (int) (20 * scale), y, (int) (47 * scale), (int) (45 * scale));
        g.fillOval(x + (int) (50 * scale), y + 8, (int) (53 * scale), (int) (37 * scale));
    }

    private static void drawSnowflakes(Graphics2D g, int offset) {
        g.setColor(new Color(255, 255, 255, 205));
        for (int i = 0; i < 34; i++) {
            int x = (i * 89 + offset * (1 + i % 3)) % WIDTH;
            int y = (i * 59 + offset * 2) % 400;
            int size = 2 + i % 3;
            g.fillOval(x, y, size, size);
        }
    }

    private static void drawOrb(Graphics2D g, int x, int y) {
        g.setColor(new Color(255, 229, 119, 90));
        g.fillOval(x - 15, y - 15, 30, 30);
        g.setPaint(new GradientPaint(x - 8, y - 9, Color.WHITE, x + 8, y + 9, new Color(255, 174, 46)));
        g.fillOval(x - 8, y - 8, 16, 16);
        g.setColor(Color.WHITE);
        g.fillOval(x - 4, y - 5, 4, 4);
    }

    private static void drawFrostBoulder(Graphics2D g, int x, int y) {
        g.setColor(new Color(94, 157, 196));
        g.fillOval(x - 37, y - 34, 73, 62);
        g.setColor(new Color(201, 237, 255));
        g.fillOval(x - 23, y - 25, 19, 12);
        g.setColor(new Color(46, 118, 164));
        g.drawOval(x - 37, y - 34, 73, 62);
    }

    private static void drawSnowPile(Graphics2D g, int x, int baseline) {
        g.setColor(new Color(125, 185, 221, 100));
        g.fillOval(x - 71, baseline - 18, 142, 35);
        g.setColor(new Color(255, 255, 255, 245));
        g.fillOval(x - 59, baseline - 27, 119, 37);
        g.setColor(new Color(220, 242, 255));
        g.fillOval(x - 28, baseline - 43, 59, 36);
    }

    private static Color blend(Color start, Color end, float amount) {
        float mix = Math.max(0.0f, Math.min(1.0f, amount));
        return new Color((int) (start.getRed() + (end.getRed() - start.getRed()) * mix),
                (int) (start.getGreen() + (end.getGreen() - start.getGreen()) * mix),
                (int) (start.getBlue() + (end.getBlue() - start.getBlue()) * mix));
    }

    private static void drawCentered(Graphics2D g, String text, int x, int baseline, Font font, Color color) {
        g.setFont(font);
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(color);
        g.drawString(text, x - metrics.stringWidth(text) / 2, baseline);
    }

    private static String formatTime(double seconds) {
        int total = (int) seconds;
        return String.format(java.util.Locale.ROOT, "%02d:%02d", total / 60, total % 60);
    }

    @Override
    public void keyTyped(KeyEvent event) {
        if (model.getPhase() == GameModel.Phase.RESULTS && Character.isLetterOrDigit(event.getKeyChar())) {
            model.enterInitial(event.getKeyChar());
            repaint();
        }
    }

    @Override
    public void keyPressed(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.VK_SPACE) {
            if (!spaceHeld) {
                spaceHeld = true;
                model.pressSpace();
                repaint();
            }
        } else if (event.getKeyCode() == KeyEvent.VK_LEFT || event.getKeyCode() == KeyEvent.VK_A) {
            leftHeld = true;
            updateDirection();
        } else if (event.getKeyCode() == KeyEvent.VK_RIGHT || event.getKeyCode() == KeyEvent.VK_D) {
            rightHeld = true;
            updateDirection();
        } else if (event.getKeyCode() == KeyEvent.VK_ENTER) {
            model.continueFromVoid();
            repaint();
        } else if (event.getKeyCode() == KeyEvent.VK_BACK_SPACE) {
            model.deleteInitial();
            repaint();
        }
    }

    @Override
    public void keyReleased(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.VK_SPACE) {
            spaceHeld = false;
            model.releaseSpace();
        } else if (event.getKeyCode() == KeyEvent.VK_LEFT || event.getKeyCode() == KeyEvent.VK_A) {
            leftHeld = false;
            updateDirection();
        } else if (event.getKeyCode() == KeyEvent.VK_RIGHT || event.getKeyCode() == KeyEvent.VK_D) {
            rightHeld = false;
            updateDirection();
        }
    }

    private void updateDirection() {
        model.setMoveDirection((rightHeld ? 1 : 0) - (leftHeld ? 1 : 0));
    }
}