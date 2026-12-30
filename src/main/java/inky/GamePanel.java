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
    private static final BufferedImage INKY_SPRITES = loadCharacterSprites("inky_sprites.png");
    private static final BufferedImage INKY_JUMP_SPRITES = loadCharacterSprites("inky_jump_sprites.png");
    private static final BufferedImage INKY_FALL_SPRITES = loadCharacterSprites("inky_fall_sprites.png");
    private static final BufferedImage INKY_SNOW_LAND_SPRITES = loadCharacterSprites("inky_snow_land_sprites.png");
    private static final BufferedImage MOLTEN_TILES = loadImage("molten_tiles.png");
    private static final BufferedImage MOLTEN_SKY = loadImage("molten_sky.png");
    private static final BufferedImage MOLTEN_ROCKS = loadImage("molten_rocks.png");
    private static final BufferedImage MOLTEN_LAVA_ANIM = loadImage("molten_lava_anim.png");
    private static final BufferedImage MOLTEN_PROPS = loadImage("molten_props.png");
    private static final BufferedImage MOLTEN_GEYSER_ANIM = loadImage("molten_geyser_anim.png");
    private static final BufferedImage MOLTEN_PLATFORMS = loadImage("molten_platforms.png");
    private static final BufferedImage ORBIT_SKY = loadImage("orbit_sky.png");
    private static final BufferedImage ICE_TILES = loadImage("ice_tiles.png");
    private static final BufferedImage ICE_SKY = loadImage("ice_sky.png");
    private static final BufferedImage ICE_ROCKS = loadImage("ice_rocks.png");
    private static final BufferedImage ICE_PROPS = loadImage("ice_props.png");
    private static final BufferedImage ICE_SNOW_PUFF = loadImage("ice_snow_puff.png");
    private static final BufferedImage THOUGHT_BUBBLE = loadImage("thought_bubble.png");

    private final GameModel model;
    private final Timer timer;
    private long lastFrameNanos;
    private double smoothedDelta = 1.0 / 60.0;
    private double animationTimeSeconds;
    private String lastBubbleText = "";
    private double bubbleOpenElapsed;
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
            timer = new Timer(8, this::onFrame);
            timer.setCoalesce(true);
            timer.start();
        } else {
            timer = null;
        }
    }

    private void onFrame(ActionEvent event) {
        long now = System.nanoTime();
        double rawDelta = Math.min(0.05, Math.max(0.001, (now - lastFrameNanos) / 1_000_000_000.0));
        lastFrameNanos = now;
        smoothedDelta += (rawDelta - smoothedDelta) * 0.35;
        animationTimeSeconds += smoothedDelta;
        bubbleOpenElapsed += smoothedDelta;
        model.advance(smoothedDelta);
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
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        double shake = model.getScreenShake();
        if (shake > 0.01) {
            double amp = shake * shake * 9.0;
            g.translate(Math.sin(animationTimeSeconds * 58.0) * amp, Math.cos(animationTimeSeconds * 73.0) * amp * 0.7);
        }
        drawScene(g);
        drawArcPickups(g);
        drawBonkBlocks(g);
        drawActiveEnemies(g);
        drawPickupBurst(g);
        double hurt = model.getHurtFlash();
        if (hurt > 0.01) {
            g.setColor(new Color(255, 48, 36, (int) Math.min(255, hurt * 90)));
            g.fillRect(0, 0, WIDTH, HEIGHT);
        }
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
        double reveal = model.getMoltenReveal();
        drawMoltenBackdrop(g, reveal, new double[0], Double.POSITIVE_INFINITY);
        double[] triggers = model.getVoidTriggerPositions();
        for (int i = 0; i < triggers.length; i++) {
            if (!model.isVoidTriggerFound(i)) {
                double tx = levelPx(triggers[i]);
                if (tx > -40 && tx < WIDTH + 40) {
                    drawMemoryTrigger(g, (int) Math.round(tx), 356, i);
                }
            }
        }
        float promptFade = (float) Math.max(0.0, Math.min(1.0, 1.0 - reveal * 1.08));
        if (promptFade > 0.02f) {
            float skyMix = (float) Math.min(1.0, MoltenTileset.INSTANCE.skyAlpha(reveal)
                    + MoltenTileset.INSTANCE.rocksAlpha(reveal) * 0.7);
            Color titleBase = blend(new Color(90, 112, 137), new Color(255, 224, 186), skyMix);
            Color subBase = blend(new Color(110, 128, 149), new Color(235, 198, 162), skyMix);
            int titleAlpha = (int) (255 * promptFade);
            int subAlpha = (int) (235 * promptFade);
            drawCentered(g, "LEVEL 1  •  THE VOID  •  AWAKEN YOUR MEMORIES", WIDTH / 2, 145,
                    new Font(Font.SANS_SERIF, Font.BOLD, 16),
                    new Color(titleBase.getRed(), titleBase.getGreen(), titleBase.getBlue(), titleAlpha));
            drawCentered(g, "[←/→] EXPLORE     [SPACE] JUMP     [ENTER] SKIP TO MOLTEN ERA", WIDTH / 2, 173,
                    new Font(Font.SANS_SERIF, Font.PLAIN, 14),
                    new Color(subBase.getRed(), subBase.getGreen(), subBase.getBlue(), subAlpha));
        }
        if (model.getPhaseElapsed() < 3.0 && model.getFoundVoidTriggers() == 0) {
            drawCentered(g, "A quiet white void…", WIDTH / 2, 205, new Font(Font.SANS_SERIF, Font.PLAIN, 22),
                    new Color(120, 136, 156));
        }
    }

    private void drawMoltenEra(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(56, 22, 16), 0, HEIGHT, new Color(168, 62, 20)));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        drawMoltenBackdrop(g, 1.0, model.getChasmStarts(), model.getLavaRiverStart());
        drawMoltenHazards(g);
        drawMoltenClimbPlatforms(g);
        if (model.isMoltenGeyserActive()) {
            drawGeyserJet(g, levelPx(model.getLevelLength()), 408, 1.0, true);
        }
    }

    private void drawMoltenClimbPlatforms(Graphics2D g) {
        // Exact measured row-2 bounds of molten_platforms.png (1024x576): 4 floating cracked-lava slabs.
        int[][] srcRects = {
                {42, 276, 145, 106},
                {224, 276, 239, 106},
                {496, 276, 302, 106},
                {834, 276, 140, 106},
        };
        MoltenProps.Platform[] platforms = MoltenProps.INSTANCE.getPLATFORMS();
        for (int i = 0; i < platforms.length; i++) {
            MoltenProps.Platform p = platforms[i];
            double leftPx = levelPx(p.getStartX());
            double rightPx = levelPx(p.getEndX());
            if (rightPx < -120 || leftPx > WIDTH + 120) {
                continue;
            }
            int cx = (int) Math.round((leftPx + rightPx) * 0.5);
            int w = Math.max(108, (int) Math.round(rightPx - leftPx + 24));
            int[] sr = srcRects[i % srcRects.length];
            int h = Math.min(62, (int) Math.round(w * (sr[3] / (double) sr[2])));
            int topY = (int) Math.round(410 - p.getJumpHeight() * 120);
            float gr = w * 0.6f;
            g.setPaint(new java.awt.RadialGradientPaint(cx, topY + h * 0.72f, gr,
                    new float[]{0f, 1f},
                    new Color[]{new Color(255, 118, 28, 72), new Color(255, 96, 16, 0)}));
            g.fillOval((int) (cx - gr), (int) (topY + h * 0.72f - gr), (int) (gr * 2), (int) (gr * 2));
            g.drawImage(MOLTEN_PLATFORMS, cx - w / 2, topY, cx + w / 2, topY + h,
                    sr[0], sr[1], sr[0] + sr[2], sr[1] + sr[3], null);
        }
        double mx = levelPx(MoltenProps.CLIMB_MEMORY_X);
        if (mx > -80 && mx < WIDTH + 80) {
            int my = (int) Math.round(410 - MoltenProps.CLIMB_MEMORY_HEIGHT * 120 - 34 + Math.sin(animationTimeSeconds * 3.0) * 5);
            int mxi = (int) Math.round(mx);
            g.setPaint(new java.awt.RadialGradientPaint(mxi, my, 46f,
                    new float[]{0f, 1f},
                    new Color[]{new Color(255, 190, 72, 120), new Color(255, 140, 32, 0)}));
            g.fillOval(mxi - 46, my - 46, 92, 92);
            MoltenProps.Sprite crystal = MoltenProps.INSTANCE.getCRYSTAL_LARGE();
            int ch = 64;
            int cw = (int) Math.round(ch * (crystal.getWidth() / (double) crystal.getHeight()));
            g.drawImage(MOLTEN_PROPS, mxi - cw / 2, my - ch / 2, mxi + cw / 2, my + ch / 2,
                    crystal.getX(), crystal.getY(), crystal.getX() + crystal.getWidth(),
                    crystal.getY() + crystal.getHeight(), null);
        }
    }

    private void drawGeyserJet(Graphics2D g, double geyserX, int groundTop, double intensity, boolean showGroundFoam) {
        if (geyserX < -100 || geyserX > WIDTH + 100 || intensity <= 0.0) {
            return;
        }
        int x = (int) Math.round(geyserX);
        int frame = 8 + (int) Math.floor((animationTimeSeconds * 10.0) % 8.0);
        int sx = (frame % 4) * 200;
        int sy = (frame / 4) * 200;
        int size = (int) Math.round(156 * intensity);
        g.drawImage(MOLTEN_GEYSER_ANIM, x - size / 2, groundTop - size + 30, x + size / 2, groundTop + 30,
                sx, sy, sx + 200, sy + 200, null);
    }

    private void drawFalling(Graphics2D g) {
        double u = model.getFallingProgress();
        double altitude = model.getSkyAltitude();
        int worldDrop = (int) Math.round(altitude * 760.0);
        double cameraPx = model.getCameraDistance() * 0.4 * WIDTH;
        boolean iceGround = model.isFallingGroundIceAge();

        int orbitWinH = 425;
        int maxSrcY = Math.max(0, ORBIT_SKY.getHeight() - orbitWinH);
        int srcY = (int) Math.round((1.0 - altitude) * maxSrcY);
        g.drawImage(ORBIT_SKY, 0, 0, WIDTH, HEIGHT, 0, srcY, ORBIT_SKY.getWidth(), srcY + orbitWinH, null);
        drawOrbitStars(g, altitude);

        int inkyX = (int) Math.round(WIDTH * model.getScreenX());
        int inkyY = (int) Math.round(HEIGHT * model.getFallingCharacterYFraction());

        if (!iceGround) {
            double moltenSkyAlpha = Math.max(0.0, 1.0 - altitude * 2.1);
            if (moltenSkyAlpha > 0.01) {
                drawLayer(g, MOLTEN_SKY, cameraPx * 0.12, 0, moltenSkyAlpha);
            }
            double cavernRoofAlpha = Math.max(0.0, 1.0 - altitude * 3.6);
            if (cavernRoofAlpha > 0.01) {
                drawLayer(g, MOLTEN_ROCKS, cameraPx * 0.40, -(int) Math.round(worldDrop * 0.18), cavernRoofAlpha);
            }
            if (worldDrop < HEIGHT + 80) {
                Graphics2D shifted = (Graphics2D) g.create();
                shifted.translate(0, worldDrop);
                drawMoltenDecorations(shifted, 408);
                drawMoltenTiles(shifted, 408, 1.0, model.getChasmStarts(), model.getLavaRiverStart());
                drawGeyserJet(shifted, inkyX, 408, 1.4, true);
                shifted.dispose();
            }
            if (u < 0.35) {
                float jetFade = (float) Math.max(0.0, Math.min(1.0, 1.0 - u / 0.35));
                java.awt.Composite saved = g.getComposite();
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, jetFade));
                drawGeyserJet(g, inkyX, inkyY + 128, 0.95, false);
                g.setComposite(saved);
                drawSpeedStreaks(g, jetFade, true);
            }
        } else {
            double iceSkyAlpha = Math.max(0.0, Math.min(1.0, (0.72 - altitude) / 0.55));
            if (iceSkyAlpha > 0.01) {
                drawLayer(g, ICE_SKY, cameraPx * 0.12, (int) Math.round(altitude * 180), iceSkyAlpha);
            }
            if (worldDrop < HEIGHT + 80) {
                Graphics2D shifted = (Graphics2D) g.create();
                shifted.translate(0, worldDrop);
                drawLayer(shifted, ICE_ROCKS, cameraPx * 0.38, -88, 1.0);
                drawIceDecorations(shifted, 408);
                drawIceTiles(shifted, 408);
                if (model.getSnowMountainHeight() > 0.0) {
                    drawSnowMountain(shifted, inkyX, 412, model.getSnowMountainHeight());
                }
                int puff = model.getSnowPuffFrame();
                if (puff >= 0) {
                    drawSnowPuff(shifted, inkyX, 416, 130, puff);
                }
                shifted.dispose();
            }
            if (model.isPlungingFromOrbit()) {
                double fallIntensity = Math.min(1.0, (u - 0.54) / 0.22);
                drawSpeedStreaks(g, fallIntensity * 0.65, false);
                drawSnowflakes(g, (int) (model.getPhaseElapsed() * 140));
            }
        }

        // Newton's Law realization at the weightless starry apex: comic '!' + falling red apple!
        if (u >= 0.38 && u < 0.64) {
            if (u < 0.58) {
                float exclAlpha = (float) Math.max(0.0, Math.min(1.0, Math.sin(((u - 0.38) / 0.20) * Math.PI)));
                java.awt.Composite saved = g.getComposite();
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, exclAlpha));
                drawIceProp(g, IceProps.INSTANCE.getNEWTON_EXCLAMATION(), inkyX, inkyY - 82, 68);
                g.setComposite(saved);
            }
            double appleT = (u - 0.38) / 0.26;
            int appleX = inkyX + 48 + (int) Math.round(appleT * 14);
            int appleY = (appleT < 0.35)
                    ? (int) Math.round(-20 + (appleT / 0.35) * (inkyY - 26))
                    : (int) Math.round((inkyY - 46) + Math.pow((appleT - 0.35) / 0.65, 2.0) * 320);
            java.awt.geom.AffineTransform savedTx = g.getTransform();
            g.translate(appleX, appleY - 20);
            g.rotate((appleT - 0.35) * 1.4);
            drawIceProp(g, IceProps.INSTANCE.getNEWTON_APPLE(), 0, 22, 44);
            g.setTransform(savedTx);
        }

        if (model.isPlungingFromOrbit() || model.isSnowPileBuilt()) {
            drawSnowBuildHud(g, worldDrop);
        }
    }

    private void drawOrbitStars(Graphics2D g, double altitude) {
        double starBoost = Math.max(0.0, Math.min(1.0, (altitude - 0.25) / 0.75));
        if (starBoost <= 0.01) {
            return;
        }
        for (int i = 0; i < 48; i++) {
            int h1 = (i * 0x27d4eb2d) ^ (i >>> 3);
            int h2 = (i * 0x165667b1) ^ (h1 >>> 11);
            int x = Math.floorMod(h1, WIDTH);
            int y = Math.floorMod(h2, HEIGHT);
            double twinkle = 0.55 + 0.45 * Math.sin(animationTimeSeconds * 3.2 + i * 1.7);
            int a = (int) (225 * starBoost * twinkle);
            int sz = (i % 7 == 0) ? 3 : 2;
            g.setColor(i % 3 == 0 ? new Color(185, 228, 255, a) : new Color(255, 255, 255, a));
            g.fillOval(x, y, sz, sz);
        }
    }

    private void drawSpeedStreaks(Graphics2D g, double alpha, boolean upward) {
        int a = (int) (135 * Math.max(0.0, Math.min(1.0, alpha)));
        if (a <= 0) {
            return;
        }
        g.setColor(new Color(210, 244, 255, a));
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        int drift = (int) (animationTimeSeconds * (upward ? 680 : -680));
        for (int i = 0; i < 16; i++) {
            int x = (i * 131 + 52) % WIDTH;
            int y = Math.floorMod(i * 83 + drift, HEIGHT + 60) - 30;
            g.drawLine(x, y, x, y + 34);
        }
    }

    private void drawSnowBuildHud(Graphics2D g, int worldDrop) {
        double snowH = model.getSnowMountainHeight();
        g.setColor(new Color(12, 26, 48, 205));
        g.fillRoundRect(318, 96, 324, 34, 17, 17);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
        g.setColor(Color.WHITE);
        g.drawString(snowH > 0.0 ? "SNOW MOUNTAIN" : "NO SNOW YET!", 336, 117);
        drawFrostedBar(g, 456, 100, 172, 26, snowH);
        if (worldDrop > 240 && snowH > 0.0) {
            int inkyX = (int) Math.round(WIDTH * model.getScreenX());
            drawSnowMountain(g, inkyX, 538, snowH * 0.56);
            int puff = model.getSnowPuffFrame();
            if (puff >= 0) {
                drawSnowPuff(g, inkyX, 538, 92, puff);
            }
        }
    }

    private void drawFrostedBar(Graphics2D g, int x, int y, int width, int height, double progress) {
        double clamped = Math.max(0.0, Math.min(1.0, progress));
        IceProps.Sprite bar = IceProps.INSTANCE.getUI_FROST_BAR();
        g.drawImage(ICE_PROPS, x, y, x + width, y + height,
                bar.getX(), bar.getY(), bar.getX() + bar.getWidth(), bar.getY() + bar.getHeight(), null);
        int slotX = x + (int) Math.round(width * 0.088);
        int slotY = y + (int) Math.round(height * 0.40);
        int slotW = (int) Math.round(width * 0.835);
        int slotH = Math.max(6, (int) Math.round(height * 0.39));
        g.setColor(new Color(28, 49, 80));
        g.fillRoundRect(slotX, slotY, slotW, slotH, 6, 6);
        if (clamped > 0.0) {
            int fillW = Math.max(4, (int) Math.round(slotW * clamped));
            g.setPaint(new GradientPaint(slotX, slotY, new Color(162, 248, 255),
                    slotX, slotY + slotH, new Color(54, 186, 235)));
            g.fillRoundRect(slotX, slotY, fillW, slotH, 6, 6);
            g.setColor(new Color(255, 255, 255, 110));
            g.fillRoundRect(slotX + 2, slotY + 1, Math.max(2, fillW - 4), Math.max(2, slotH / 3), 4, 4);
        }
    }

    private void drawIceProp(Graphics2D g, IceProps.Sprite sprite, int centerX, int bottomY, int dstHeight) {
        int dstWidth = (int) Math.round(dstHeight * (sprite.getWidth() / (double) sprite.getHeight()));
        int dx = centerX - dstWidth / 2;
        int dy = bottomY - dstHeight;
        if (bottomY >= 400 && bottomY <= 424) {
            int sw = (int) Math.round(dstWidth * 0.76);
            g.setColor(new Color(16, 30, 56, 72));
            g.fillOval(centerX - sw / 2, bottomY - 12, sw, 12);
        }
        g.drawImage(ICE_PROPS, dx, dy, dx + dstWidth, dy + dstHeight,
                sprite.getX(), sprite.getY(), sprite.getX() + sprite.getWidth(),
                sprite.getY() + sprite.getHeight(), null);
    }

    private void drawSnowPuff(Graphics2D g, int centerX, int bottomY, int dstHeight, int frame) {
        if (frame < 0 || frame >= IceProps.SNOW_PUFF_FRAMES) {
            return;
        }
        int fw = IceProps.SNOW_PUFF_WIDTH;
        int fh = IceProps.SNOW_PUFF_HEIGHT;
        int dstWidth = (int) Math.round(dstHeight * (fw / (double) fh));
        int sx = frame * fw;
        g.drawImage(ICE_SNOW_PUFF, centerX - dstWidth / 2, bottomY - dstHeight,
                centerX + dstWidth / 2, bottomY, sx, 0, sx + fw, fh, null);
    }

    private void drawIceDecorations(Graphics2D g, int groundTop) {
        for (IceProps.Decor decor : IceProps.INSTANCE.getDECORATIONS()) {
            double px = levelPx(decor.getLevelX());
            if (px < -150 || px > WIDTH + 150) {
                continue;
            }
            int dh = (int) Math.round(decor.getHeightPx());
            if (decor.getSprite().equals(IceProps.INSTANCE.getICE_LANTERN())) {
                double p = 0.6 + 0.4 * Math.sin(animationTimeSeconds * 2.7 + decor.getLevelX() * 3)
                        + 0.08 * Math.sin(animationTimeSeconds * 13.0 + decor.getLevelX());
                int r = (int) Math.round(34 + 8 * p);
                int gy = groundTop + 10 - (int) Math.round(dh * 0.45);
                g.setColor(new Color(120, 230, 255, (int) Math.max(0, Math.min(255, 70 * p))));
                g.fillOval((int) Math.round(px) - r, gy - r, r * 2, r * 2);
            }
            drawIceProp(g, decor.getSprite(), (int) Math.round(px), groundTop + 10, dh);
        }
    }

    private void drawIceAge(Graphics2D g) {
        g.setColor(new Color(16, 24, 46));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        double cameraPx = model.getCameraDistance() * 0.4 * WIDTH;
        drawLayer(g, ICE_SKY, cameraPx * 0.12, 0, 1.0);
        drawAuroraShimmer(g, cameraPx * 0.12);
        drawLayer(g, ICE_ROCKS, cameraPx * 0.38, -88, 1.0);
        drawIceDecorations(g, 408);
        drawIceTiles(g, 408);

        if (model.getSnowMountainHeight() > 0.0) {
            double snowX = levelPx(0.0);
            if (snowX > -220 && snowX < WIDTH + 220) {
                drawSnowMountain(g, (int) Math.round(snowX), 412, model.getSnowMountainHeight());
                int puff = model.getSnowPuffFrame();
                if (puff >= 0) {
                    drawSnowPuff(g, (int) Math.round(snowX), 418, 148, puff);
                }
            }
        }

        // Interactive Ice Spring Bounce Pads and elevated Floating Ice Platforms.
        for (double springX : IceProps.INSTANCE.getSPRING_POSITIONS()) {
            double px = levelPx(springX);
            if (px > -80 && px < WIDTH + 80) {
                drawIceProp(g, IceProps.INSTANCE.getICE_SPRING(), (int) Math.round(px), 416, 66);
            }
        }
        for (IceProps.Platform platform : IceProps.INSTANCE.getPLATFORMS()) {
            double leftPx = levelPx(platform.getStartX());
            double rightPx = levelPx(platform.getEndX());
            if (rightPx < -100 || leftPx > WIDTH + 100) {
                continue;
            }
            int topY = (int) Math.round(410 - platform.getJumpHeight() * 120);
            int w = Math.max(80, (int) Math.round(rightPx - leftPx + 24));
            IceProps.Sprite s = platform.getSprite();
            int h = Math.min(68, (int) Math.round(w * (s.getHeight() / (double) s.getWidth())));
            int cx = (int) Math.round((leftPx + rightPx) * 0.5);
            g.drawImage(ICE_PROPS, cx - w / 2, topY, cx + w / 2, topY + h,
                    s.getX(), s.getY(), s.getX() + s.getWidth(), s.getY() + s.getHeight(), null);
        }

        drawSnowflakes(g, (int) (model.getPhaseElapsed() * 120));

        double[] memoryPositions = model.getMemoryPositions();
        for (int i = 0; i < memoryPositions.length; i++) {
            if (!model.isMemoryCollected(i)) {
                double x = levelPx(memoryPositions[i]);
                if (x > -40 && x < WIDTH + 40) {
                    int base = (int) Math.round(370 - model.getMemoryOrbHeight(i) * 120
                            + Math.sin(animationTimeSeconds * 2.6 + i) * 6);
                    int cx = (int) Math.round(x);
                    g.setColor(new Color(128, 232, 255, 85));
                    g.fillOval(cx - 22, base - 22, 44, 44);
                    IceProps.Sprite orb = IceProps.INSTANCE.memoryOrbSprite(i);
                    int orbH = (i % 2 == 0) ? 38 : 44;
                    drawIceProp(g, orb, cx, base + orbH / 2, orbH);
                }
            }
        }

        double[] hazards = model.getHazardStarts();
        for (int i = 0; i < hazards.length; i++) {
            double x = levelPx(hazards[i] + GameModel.HAZARD_WIDTH / 2);
            if (x < -130 || x > WIDTH + 130) {
                continue;
            }
            int cx = (int) Math.round(x);
            switch (model.getIceHazardKind(i)) {
                case CRYSTAL_SPIKES -> drawIceProp(g, IceProps.INSTANCE.getICE_CRYSTAL_SPIKES(), cx, 416, 78);
                case ROLLING_SNOWBALL -> {
                    int sway = (int) Math.round(Math.sin(animationTimeSeconds * 3.5 + i) * 10);
                    drawIceProp(g, IceProps.INSTANCE.getANGRY_SNOWBALL(), cx + sway, 416, 74);
                }
                case ICICLE_CLUSTER -> {
                    IceProps.Sprite ic = IceProps.INSTANCE.getHANGING_ICICLES();
                    int iw = (int) Math.round(118 * (ic.getWidth() / (double) ic.getHeight()));
                    g.drawImage(ICE_PROPS, cx - iw / 2, 0, cx + iw / 2, 118,
                            ic.getX(), ic.getY(), ic.getX() + ic.getWidth(), ic.getY() + ic.getHeight(), null);
                    drawIceProp(g, IceProps.INSTANCE.getFROST_BOULDER(), cx, 416, 74);
                }
                case BLIZZARD_TORNADO -> {
                    int sway = (int) Math.round(Math.sin(animationTimeSeconds * 4.2 + i) * 12);
                    java.awt.geom.AffineTransform tSaved = g.getTransform();
                    g.translate(cx + sway, 416);
                    g.rotate(Math.sin(animationTimeSeconds * 3.1 + i) * 0.06);
                    g.scale(1.0 + 0.10 * Math.sin(animationTimeSeconds * 11.0 + i), 1.0);
                    drawIceProp(g, IceProps.INSTANCE.getMINI_TORNADO(), 0, 0, 94);
                    g.setTransform(tSaved);
                    drawSwirlFlakes(g, cx + sway, 370, i);
                }
                case SPIKE_WHEEL -> {
                    java.awt.geom.AffineTransform saved = g.getTransform();
                    g.translate(cx, 378);
                    g.rotate(-animationTimeSeconds * 3.4);
                    drawIceProp(g, IceProps.INSTANCE.getSPIKE_WHEEL(), 0, 42, 84);
                    g.setTransform(saved);
                }
            }
        }
        drawFinishFlag(g, levelPx(model.getLevelLength()));
    }

    private void drawIceTiles(Graphics2D g, int top) {
        int size = WIDTH / MoltenTileset.TILES_PER_SCREEN;
        double scrollTiles = MoltenTileset.INSTANCE.scrollTiles(model.getCameraDistance());
        int firstColumn = (int) Math.floor(scrollTiles);
        int offset = (int) Math.round((scrollTiles - firstColumn) * size);
        int sw = IceTileset.INSTANCE.sourceWidth();
        for (int row = 0; top + row * size < HEIGHT; row++) {
            for (int column = -1; column * size - offset < WIDTH + size; column++) {
                int index = IceTileset.INSTANCE.tileIndex(firstColumn + column, row);
                int sx = IceTileset.INSTANCE.sourceX(index);
                int sy = IceTileset.INSTANCE.sourceY(index);
                int sh = IceTileset.INSTANCE.sourceHeight(index);
                int dx = column * size - offset;
                int dy = top + row * size;
                g.drawImage(ICE_TILES, dx, dy, dx + size, dy + size, sx, sy, sx + sw, sy + sh, null);
            }
        }
    }

    /** Pixel x of a level position, using the same mapping as Inky's sprite. */
    private double levelPx(double levelX) {
        return WIDTH * model.levelToScreenX(levelX);
    }

    private void drawFinishFlag(Graphics2D g, double x) {
        if (x < -80 || x > WIDTH + 80) {
            return;
        }
        IceProps.Sprite s = IceProps.INSTANCE.getFINISH_FLAG();
        int dstH = 138;
        int dstW = (int) Math.round(dstH * (s.getWidth() / (double) s.getHeight()));
        int left = (int) Math.round(x) + 14 - dstW / 2;
        int top = 418 - dstH;
        int poleFrac = (int) Math.round(dstW * 0.30);
        int strip = 3;
        for (int sx = 0; sx < dstW; sx += strip) {
            int sw = Math.min(strip, dstW - sx);
            double cloth = Math.max(0.0, (sx - poleFrac) / (double) (dstW - poleFrac));
            int dy = (int) Math.round(Math.sin(animationTimeSeconds * 5.5 - sx * 0.09) * 5.0 * cloth);
            int srcX0 = s.getX() + (int) Math.round(sx / (double) dstW * s.getWidth());
            int srcX1 = s.getX() + (int) Math.round((sx + sw) / (double) dstW * s.getWidth());
            // Only the upper cloth area waves; the pole and snow base stay planted.
            int clothRows = (int) Math.round(dstH * 0.55);
            int srcClothRows = (int) Math.round(s.getHeight() * 0.55);
            g.drawImage(ICE_PROPS, left + sx, top + dy, left + sx + sw, top + clothRows + dy,
                    srcX0, s.getY(), Math.max(srcX0 + 1, srcX1), s.getY() + srcClothRows, null);
            g.drawImage(ICE_PROPS, left + sx, top + clothRows, left + sx + sw, top + dstH,
                    srcX0, s.getY() + srcClothRows, Math.max(srcX0 + 1, srcX1), s.getY() + s.getHeight(), null);
        }
    }

    /** Slowly breathing aurora ribbons over the painted sky so the night isn't a frozen photo. */
    private void drawAuroraShimmer(Graphics2D g, double scroll) {
        java.awt.Composite saved = g.getComposite();
        for (int band = 0; band < 2; band++) {
            double pulse = 0.5 + 0.5 * Math.sin(animationTimeSeconds * (0.45 + band * 0.2) + band * 2.0);
            g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, (float) (0.10 + 0.10 * pulse)));
            Path2D ribbon = new Path2D.Double();
            double baseY = 70 + band * 46;
            for (int x = -20; x <= WIDTH + 20; x += 20) {
                double y = baseY + Math.sin((x + scroll * 0.5) * 0.008 + animationTimeSeconds * 0.35 + band) * 26;
                if (x == -20) ribbon.moveTo(x, y); else ribbon.lineTo(x, y);
            }
            for (int x = WIDTH + 20; x >= -20; x -= 20) {
                double y = baseY + 34 + Math.sin((x + scroll * 0.5) * 0.008 + animationTimeSeconds * 0.35 + band + 0.6) * 22;
                ribbon.lineTo(x, y);
            }
            ribbon.closePath();
            g.setPaint(new GradientPaint(0, (float) baseY, new Color(120, 255, 200), 0, (float) baseY + 60, new Color(120, 160, 255, 0)));
            g.fill(ribbon);
        }
        g.setComposite(saved);
    }

    private void drawSwirlFlakes(Graphics2D g, int cx, int cy, int seed) {
        for (int k = 0; k < 8; k++) {
            double ang = animationTimeSeconds * 6.0 + k * (Math.PI * 2 / 8) + seed;
            double rise = (animationTimeSeconds * 0.9 + k / 8.0) % 1.0;
            int px = cx + (int) Math.round(Math.cos(ang) * (16 + rise * 22));
            int py = cy + 34 - (int) Math.round(rise * 80);
            g.setColor(new Color(235, 248, 255, (int) (210 * (1 - rise))));
            g.fillOval(px - 2, py - 2, 4, 4);
        }
    }

    private void drawCosmicReveal(Graphics2D g) {
        g.setPaint(new GradientPaint(0, 0, new Color(8, 13, 41), 0, HEIGHT, new Color(29, 48, 96)));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        for (int i = 0; i < 72; i++) {
            int h1 = (i * 0x27d4eb2d) ^ (i >>> 3);
            int h2 = (i * 0x165667b1) ^ (h1 >>> 11);
            int x = Math.floorMod(h1, WIDTH);
            int y = Math.floorMod(h2, HEIGHT);
            int size = i % 9 == 0 ? 3 : 2;
            int alpha = (int) (135 + 100 * Math.sin(animationTimeSeconds * 2.4 + i * 1.3));
            g.setColor(i % 4 == 0 ? new Color(177, 227, 255, alpha) : new Color(255, 255, 255, alpha));
            g.fillOval(x, y, size, size);
        }

        int cx = 480;
        int cy = 255;
        g.setColor(new Color(148, 185, 255, 100));
        g.setStroke(new BasicStroke(2));
        g.drawOval(cx - 226, cy - 130, 452, 260);
        int earthPulse = 73 + (int) Math.round(Math.sin(animationTimeSeconds * 2.2) * 2);
        drawPlanet(g, cx, cy, earthPulse, new Color(53, 152, 255), "EARTH");
        String[] names = {"MERCURY", "VENUS", "MARS", "JUPITER", "SATURN", "URANUS", "NEPTUNE", "PLUTO"};
        Color[] colors = {new Color(196, 192, 182), new Color(255, 181, 101), new Color(255, 103, 87),
                new Color(231, 179, 130), new Color(238, 214, 143), new Color(91, 226, 225),
                new Color(111, 155, 255), new Color(190, 166, 231)};
        double orbitShift = animationTimeSeconds * 0.22;
        for (int i = 0; i < names.length; i++) {
            double angle = -Math.PI / 2 + orbitShift + i * Math.PI * 2 / names.length;
            int x = cx + (int) Math.round(210 * Math.cos(angle));
            int y = cy + (int) Math.round(115 * Math.sin(angle));
            int radius = i == 2 ? 26 : 20;
            drawPlanet(g, x, y, radius, colors[i], names[i]);
        }
        g.setColor(new Color(115, 193, 255, 85));
        g.setStroke(new BasicStroke(6));
        g.drawOval(cx - 222, cy - 126, 444, 252);
    }

    private void drawInky(Graphics2D g) {
        double jumpOffset = model.getJumpHeight() * 120;
        double x = WIDTH * model.getScreenX();
        double characterBottom;
        if (model.getPhase() == GameModel.Phase.FALLING) {
            characterBottom = HEIGHT * model.getFallingCharacterYFraction();
        } else {
            characterBottom = 416 - jumpOffset;
            if (model.getPhase() == GameModel.Phase.WHITE_VOID && model.getMoltenReveal() < 0.95) {
                int shadowAlpha = (int) ((1.0 - model.getMoltenReveal()) * 42 * Math.max(0.25, 1.0 - model.getJumpHeight() * 0.6));
                g.setColor(new Color(90, 115, 148, shadowAlpha));
                int shadowW = (int) (46 * Math.max(0.5, 1.0 - model.getJumpHeight() * 0.35));
                g.fillOval((int) Math.round(x) - shadowW / 2, 408, shadowW, 10);
            }
        }
        CharacterAnimation.SpriteSheet sheet = CharacterAnimation.INSTANCE.sheetFor(model.getPhase(), model.isAirborne(),
                model.getFallingProgress(), model.getPhaseElapsed(), model.didLandOnSnow(), model.getRunSpeed());
        int frame = CharacterAnimation.INSTANCE.sheetFrameIndex(model.getPhase(), model.isAirborne(),
                model.getJumpProgress(), model.getPhaseElapsed(), animationTimeSeconds, model.getRunSpeed(),
                model.getWalkCycleSeconds(), model.getFallingProgress(), model.didLandOnSnow());
        BufferedImage atlas = switch (sheet) {
            case BASE -> INKY_SPRITES;
            case JUMP -> INKY_JUMP_SPRITES;
            case FALL -> INKY_FALL_SPRITES;
            case SNOW_LAND -> INKY_SNOW_LAND_SPRITES;
        };
        int sourceX = frame % CharacterAnimation.COLUMNS * SPRITE_SIZE;
        int sourceY = frame / CharacterAnimation.COLUMNS * SPRITE_SIZE;
        int destinationSize = 80;
        double squash = model.getLandingSquash() * 0.22;
        double stretch = Math.min(0.15, Math.abs(model.getVerticalVelocity()) * 0.04);
        double scaleX = 1.0 + squash - stretch;
        double scaleY = 1.0 - squash + stretch;
        double lean = (model.isAirborne() || model.getPhase() == GameModel.Phase.FALLING)
                ? 0.0 : model.getRunSpeed() * 0.08;
        if (!model.isAirborne() && model.getLandingSquash() > 0.12 && model.getPhase() != GameModel.Phase.FALLING) {
            int dustAlpha = (int) Math.min(180, model.getLandingSquash() * 210);
            int spread = (int) Math.round((1.0 - model.getLandingSquash()) * 22);
            g.setColor(model.getPhase() == GameModel.Phase.ICE_AGE
                    ? new Color(220, 245, 255, dustAlpha)
                    : new Color(235, 195, 160, dustAlpha));
            g.fillOval((int) Math.round(x) - 24 - spread, 405, 16, 8);
            g.fillOval((int) Math.round(x) + 8 + spread, 405, 16, 8);
        }
        java.awt.geom.AffineTransform saved = g.getTransform();
        g.translate(x, characterBottom);
        g.rotate(lean);
        g.scale(scaleX * model.getFacing(), scaleY);
        int destinationX = (int) Math.round(-destinationSize / 2.0);
        int destinationY = (int) Math.round(-destinationSize * 145.0 / SPRITE_SIZE);
        g.drawImage(atlas, destinationX, destinationY, destinationX + destinationSize,
                destinationY + destinationSize, sourceX, sourceY, sourceX + SPRITE_SIZE,
                sourceY + SPRITE_SIZE, null);
        if (model.hasWaterHat()) {
            int hatX = (int) Math.round(destinationSize * CharacterAnimation.INSTANCE.headCrownRightFraction(frame, sheet));
            int hatY = (int) Math.round(-destinationSize * CharacterAnimation.INSTANCE.headCrownUpFraction(frame, sheet)) + 3;
            drawWaterHatLocal(g, hatX, hatY);
        }
        g.setTransform(saved);
    }

    private static void drawWaterHatLocal(Graphics2D g, int cx, int crownY) {
        Color outline = new Color(20, 44, 78, 235);
        g.setPaint(new GradientPaint(cx, crownY - 16, new Color(196, 250, 255),
                cx, crownY + 4, new Color(78, 198, 246)));
        g.fillOval(cx - 13, crownY - 8, 26, 11);
        g.fillOval(cx - 6, crownY - 16, 13, 13);
        g.setColor(outline);
        g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawArc(cx - 13, crownY - 8, 26, 11, 165, 210);
        g.drawArc(cx - 6, crownY - 16, 13, 13, -15, 210);
        g.setColor(new Color(255, 255, 255, 235));
        g.fillOval(cx - 3, crownY - 13, 4, 4);
    }

    private void drawProp(Graphics2D g, MoltenProps.Sprite sprite, int centerX, int bottomY, int dstHeight) {
        int dstWidth = (int) Math.round(dstHeight * (sprite.getWidth() / (double) sprite.getHeight()));
        int dx = centerX - dstWidth / 2;
        int dy = bottomY - dstHeight;
        if (bottomY >= 405 && bottomY <= 425 && !sprite.equals(MoltenProps.INSTANCE.getLAVA_DRIP())) {
            int sw = (int) Math.round(dstWidth * 0.78);
            g.setColor(new Color(8, 4, 10, 115));
            g.fillOval(centerX - sw / 2, bottomY - 12, sw, 13);
        }
        g.drawImage(MOLTEN_PROPS, dx, dy, dx + dstWidth, dy + dstHeight,
                sprite.getX(), sprite.getY(), sprite.getX() + sprite.getWidth(),
                sprite.getY() + sprite.getHeight(), null);
    }

    private void drawCeilingProp(Graphics2D g, MoltenProps.Sprite sprite, int centerX, int topY, int dstHeight) {
        int dstWidth = (int) Math.round(dstHeight * (sprite.getWidth() / (double) sprite.getHeight()));
        int dx = centerX - dstWidth / 2;
        g.drawImage(MOLTEN_PROPS, dx, topY, dx + dstWidth, topY + dstHeight,
                sprite.getX(), sprite.getY(), sprite.getX() + sprite.getWidth(),
                sprite.getY() + sprite.getHeight(), null);
    }

    private void drawMemoryTrigger(Graphics2D g, int x, int baseY, int index) {
        double bob = Math.sin(animationTimeSeconds * 2.6 + index * 1.4) * 6.0;
        int y = (int) Math.round(baseY + bob);
        double pulse = 0.75 + 0.25 * Math.sin(animationTimeSeconds * 3.8 + index * 1.1);
        int halo = (int) Math.round(28 + 7 * pulse);
        g.setColor(new Color(255, 138, 36, (int) (95 * pulse)));
        g.fillOval(x - halo, y - halo, halo * 2, halo * 2);
        g.setColor(new Color(255, 192, 82, (int) (160 * pulse)));
        g.setStroke(new BasicStroke(2f));
        g.drawOval(x - 20, y - 20, 40, 40);

        MoltenProps.Sprite crystal = MoltenProps.INSTANCE.voidTriggerSprite(index);
        int height = index == 0 ? 52 : (index == 1 ? 60 : 68);
        drawProp(g, crystal, x, y + height / 2, height);
    }

    private void drawMoltenDecorations(Graphics2D g, int groundTop) {
        for (MoltenProps.Decor decor : MoltenProps.INSTANCE.getDECORATIONS()) {
            double px = levelPx(decor.getLevelX());
            if (px < -140 || px > WIDTH + 140) {
                continue;
            }
            int cx = (int) Math.round(px);
            int h = (int) Math.round(decor.getHeightPx());
            MoltenProps.Sprite s = decor.getSprite();
            int sink = (s.equals(MoltenProps.INSTANCE.getBRAZIER_UNLIT()) || s.equals(MoltenProps.INSTANCE.getBRAZIER_LIT())) ? 16 : 6;
            if (s.equals(MoltenProps.INSTANCE.getLAVA_FALL())) {
                java.awt.Composite saved = g.getComposite();
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.85f));
                int w = (int) Math.round(h * (s.getWidth() / (double) s.getHeight()));
                int splashTop = groundTop + 10 - h;
                // Flowing lava column: smooth molten gradient with bright streaks pouring downward.
                int colBottom = splashTop + 32;
                int colW = Math.max(10, (int) Math.round(w * 0.30));
                double wob = Math.sin(animationTimeSeconds * 5.0 + cx) * 1.2;
                int colX = (int) Math.round(cx - colW / 2.0 + wob);
                g.setPaint(new GradientPaint(colX, 0, new Color(214, 64, 10), colX + colW / 2f, 0, new Color(255, 170, 40), true));
                g.fillRoundRect(colX, 0, colW, colBottom, colW / 2, colW / 2);
                for (int k = 0; k < 5; k++) {
                    double phase = (animationTimeSeconds * 1.7 + k / 5.0) % 1.0;
                    int sy = (int) Math.round(phase * (colBottom + 60)) - 60;
                    int sxo = colX + 3 + (int) Math.round(hash01(k * 31) * (colW - 6));
                    g.setColor(new Color(255, 236, 150, 200));
                    g.fillRoundRect(sxo, sy, 2, 40, 2, 2);
                }
                drawProp(g, s, cx, groundTop + 10, h);
                g.setComposite(saved);
                drawLavaSpray(g, cx, groundTop + 2, decor.getLevelX());
            } else if (s.equals(MoltenProps.INSTANCE.getBRAZIER_LIT())) {
                drawProp(g, s, cx, groundTop + 10 + sink, h);
                drawFlameFlicker(g, cx, groundTop + 10 + sink - (int) Math.round(h * 0.86), decor.getLevelX());
            } else if (s.equals(MoltenProps.INSTANCE.getMINI_VOLCANO())) {
                drawProp(g, s, cx, groundTop + 10 + sink, h);
                drawVolcanoSmoke(g, cx - (int) Math.round(h * 0.06), groundTop + 10 + sink - (int) Math.round(h * 0.52), decor.getLevelX());
            } else {
                drawProp(g, s, cx, groundTop + 10 + sink, h);
            }
        }
    }

    private static double hash01(int n) {
        int h = n * 0x27d4eb2d;
        h ^= h >>> 15;
        h *= 0x165667b1;
        h ^= h >>> 13;
        return (h & 0xFFFFFF) / (double) 0xFFFFFF;
    }

    /** Live drifting embers replacing the specks that used to be baked into molten_rocks.png. */
    private void drawRisingEmbers(Graphics2D g, double alpha) {
        if (alpha <= 0.01) return;
        double cam = model.getCameraDistance() * 0.4 * WIDTH * 0.55;
        for (int i = 0; i < 38; i++) {
            double speed = 22 + hash01(i * 3 + 1) * 38;
            double life = (animationTimeSeconds * speed / 420.0 + hash01(i * 7 + 2)) % 1.0;
            double x = Math.floorMod((int) Math.round(hash01(i * 11 + 5) * (WIDTH + 80) - cam), WIDTH + 80) - 40
                    + Math.sin(animationTimeSeconds * (0.8 + hash01(i) * 1.4) + i) * 14;
            double y = 430 - life * 400;
            double fade = Math.sin(life * Math.PI);
            int a = (int) (230 * alpha * fade);
            if (a <= 4) continue;
            int sz = 2 + (int) Math.round(hash01(i * 13) * 1.6);
            g.setColor(new Color(255, 120, 30, a / 4));
            g.fillOval((int) x - sz - 1, (int) y - sz - 1, sz * 2 + 2, sz * 2 + 2);
            g.setColor(new Color(255, 200 + (int) (hash01(i * 5) * 50), 110, a));
            g.fillOval((int) x - sz / 2, (int) y - sz / 2, sz, sz);
        }
    }

    private void drawFlameFlicker(Graphics2D g, int x, int flameY, double seed) {
        double t = animationTimeSeconds * 9.0 + seed * 7.0;
        double f = 0.75 + 0.15 * Math.sin(t) + 0.10 * Math.sin(t * 2.3 + 1.1);
        float r = (float) (46.0 * f);
        g.setPaint(new java.awt.RadialGradientPaint(x, flameY, r, new float[]{0f, 0.45f, 1f},
                new Color[]{new Color(255, 190, 70, (int) (90 * f)),
                        new Color(255, 120, 24, (int) (45 * f)),
                        new Color(255, 90, 10, 0)}));
        g.fillOval((int) (x - r), (int) (flameY - r), (int) (r * 2), (int) (r * 2));
        for (int i = 0; i < 4; i++) {
            double life = (animationTimeSeconds * 1.6 + i * 0.25 + seed) % 1.0;
            int sx = x + (int) Math.round(Math.sin(life * 6 + i * 2) * 7);
            int sy = flameY - (int) Math.round(life * 46);
            g.setColor(new Color(255, 190, 80, (int) (220 * (1 - life))));
            g.fillOval(sx - 1, sy - 1, 3, 3);
        }
    }

    private void drawVolcanoSmoke(Graphics2D g, int x, int craterY, double seed) {
        for (int i = 0; i < 6; i++) {
            double life = (animationTimeSeconds * 0.32 + i / 6.0 + seed * 0.13) % 1.0;
            int px = x + (int) Math.round(life * 26 + Math.sin(life * 5 + i) * 6);
            int py = craterY - (int) Math.round(life * 92);
            float r = (float) (10 + life * 24);
            int a = (int) (82 * Math.sin(life * Math.PI));
            g.setPaint(new java.awt.RadialGradientPaint(px, py, r, new float[]{0f, 1f},
                    new Color[]{new Color(160, 148, 148, a), new Color(120, 110, 110, 0)}));
            g.fillOval((int) (px - r), (int) (py - r), (int) (r * 2), (int) (r * 2));
        }
    }

    private void drawLavaSpray(Graphics2D g, int x, int y, double seed) {
        for (int i = 0; i < 7; i++) {
            double life = (animationTimeSeconds * 1.9 + i / 7.0 + seed) % 1.0;
            double dir = (hash01(i * 17 + (int) (seed * 10)) - 0.5) * 2.0;
            int px = x + (int) Math.round(dir * 34 * life);
            int py = y - (int) Math.round(34 * life - 46 * life * life);
            g.setColor(new Color(255, 160, 50, (int) (230 * (1 - life))));
            g.fillOval(px - 2, py - 2, 4, 4);
        }
    }

    private void drawMoltenHazards(Graphics2D g) {
        double[] starts = model.getHazardStarts();
        for (int i = 0; i < starts.length; i++) {
            GameModel.MoltenHazardKind kind = model.getMoltenHazardKind(i);
            if (kind == GameModel.MoltenHazardKind.LAVA_CHASM) {
                continue;
            }
            double cx = levelPx(starts[i] + model.getHazardWidth(i) * 0.5);
            if (cx < -120 || cx > WIDTH + 120) {
                continue;
            }
            int x = (int) Math.round(cx);
            if (kind == GameModel.MoltenHazardKind.ROCK_SPIKES) {
                drawCeilingProp(g, MoltenProps.INSTANCE.getSTALACTITE_TRIPLE(), x, 0, 88);
                drawProp(g, MoltenProps.INSTANCE.getSPIKE_TRIPLE(), x, 418, 74);
            } else if (kind == GameModel.MoltenHazardKind.LAVA_DRIP) {
                drawCeilingProp(g, MoltenProps.INSTANCE.getSTALACTITE_SINGLE(), x, 0, 86);
                double p = MoltenProps.INSTANCE.dripProgress(animationTimeSeconds, i);
                int dropBottom = (int) Math.round(108 + p * p * (412 - 108));
                drawProp(g, MoltenProps.INSTANCE.getLAVA_DRIP(), x, dropBottom, 64);
                int splashH = (int) Math.round(46 + (p > 0.85 || p < 0.15 ? 8 : 0));
                drawProp(g, MoltenProps.INSTANCE.getLAVA_SPLASH(), x, 419, splashH);
            }
        }
    }

    private void drawMoltenTiles(Graphics2D g, int top, double alpha, double[] chasms, double riverStart) {
        float a = (float) Math.max(0.0, Math.min(1.0, alpha));
        if (a <= 0f) {
            return;
        }
        java.awt.Composite saved = g.getComposite();
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a));

        int size = WIDTH / MoltenTileset.TILES_PER_SCREEN;
        double scrollTiles = MoltenTileset.INSTANCE.scrollTiles(model.getCameraDistance());
        int firstColumn = (int) Math.floor(scrollTiles);
        int offset = (int) Math.round((scrollTiles - firstColumn) * size);
        double phaseStart = model.getPhaseStartDistance();

        if (chasms.length > 0 || Double.isFinite(riverStart)) {
            int col = -1;
            while (col * size - offset < WIDTH + size) {
                if (MoltenTileset.INSTANCE.isGapColumn(firstColumn + col, phaseStart, chasms,
                        GameModel.HAZARD_WIDTH, riverStart)) {
                    int startCol = col;
                    while (col * size - offset < WIDTH + size * 2
                            && MoltenTileset.INSTANCE.isGapColumn(firstColumn + col, phaseStart, chasms,
                            GameModel.HAZARD_WIDTH, riverStart)) {
                        col++;
                    }
                    int lavaX = startCol * size - offset - 8;
                    int lavaW = (col - startCol) * size + 16;
                    drawLavaChasm(g, lavaX, lavaW, top, firstColumn + startCol);
                } else {
                    col++;
                }
            }
        }

        for (int row = 0; top + row * size < HEIGHT; row++) {
            for (int column = -1; column * size - offset < WIDTH + size; column++) {
                int index = MoltenTileset.INSTANCE.tileIndex(firstColumn + column, row, phaseStart, chasms, riverStart);
                if (index < 0) {
                    continue;
                }
                int sx = MoltenTileset.INSTANCE.sourceX(index);
                int sy = MoltenTileset.INSTANCE.sourceY(index);
                int sw = MoltenTileset.INSTANCE.sourceWidth(index);
                int sh = MoltenTileset.INSTANCE.sourceHeight(index);
                int dx = column * size - offset;
                int dy = top + row * size;
                g.drawImage(MOLTEN_TILES, dx, dy, dx + size, dy + size, sx, sy, sx + sw, sy + sh, null);
            }
        }
        g.setComposite(saved);
    }

    private void drawLavaChasm(Graphics2D g, int x, int width, int groundTop, int seedCol) {
        float gx = x + width * 0.5f;
        float gy = groundTop + 10f;
        float gr = Math.max(width * 0.55f, 80f);
        java.awt.RadialGradientPaint glow = new java.awt.RadialGradientPaint(
                gx, gy, gr,
                new float[]{0f, 0.65f, 1f},
                new Color[]{new Color(255, 112, 24, 86), new Color(255, 96, 16, 30), new Color(255, 80, 10, 0)});
        g.setPaint(glow);
        g.fillOval((int) (gx - gr), (int) (gy - gr), (int) (gr * 2), (int) (gr * 2));

        int fw = MoltenProps.LAVA_ANIM_WIDTH;
        int fh = MoltenProps.LAVA_ANIM_HEIGHT;
        int dstH = 152;
        int dstY = groundTop - 56;
        int segments = Math.max(1, (int) Math.round(width / 290.0));
        int segW = (int) Math.ceil(width / (double) segments);
        for (int s = 0; s < segments; s++) {
            int frame = MoltenProps.INSTANCE.lavaFrameIndex(animationTimeSeconds, seedCol + s * 2);
            int sx = (frame % MoltenProps.LAVA_ANIM_COLUMNS) * fw;
            int sy = (frame / MoltenProps.LAVA_ANIM_COLUMNS) * fh;
            int dx = x + s * segW;
            int dw = (s == segments - 1) ? (x + width - dx) : (segW + 14);
            g.drawImage(MOLTEN_LAVA_ANIM, dx, dstY, dx + dw, dstY + dstH, sx, sy, sx + fw, sy + fh, null);
        }

        int fillTop = dstY + dstH - 3;
        if (fillTop < HEIGHT) {
            g.setPaint(new GradientPaint(0, fillTop, new Color(199, 39, 1),
                    0, HEIGHT, new Color(128, 19, 3)));
            g.fillRect(x, fillTop, width, HEIGHT - fillTop);
        }
    }

    /** Molten Era layers (glowing cavern backdrop, stalactite frame, props, basalt tiles); fades in across triggers. */
    private void drawMoltenBackdrop(Graphics2D g, double reveal, double[] chasms, double riverStart) {
        double cameraPx = model.getCameraDistance() * 0.4 * WIDTH;
        drawLayer(g, MOLTEN_SKY, cameraPx * 0.12, 0, MoltenTileset.INSTANCE.skyAlpha(reveal));
        drawLayer(g, MOLTEN_ROCKS, cameraPx * 0.40, 0, MoltenTileset.INSTANCE.rocksAlpha(reveal));
        drawRisingEmbers(g, MoltenTileset.INSTANCE.rocksAlpha(reveal));
        if (chasms.length > 0) {
            drawMoltenDecorations(g, 408);
        }
        drawMoltenTiles(g, 408, MoltenTileset.INSTANCE.groundAlpha(reveal), chasms, riverStart);
    }

    private void drawLayer(Graphics2D g, BufferedImage image, double scroll, int yOffset, double alpha) {
        float a = (float) Math.max(0, Math.min(1, alpha));
        if (a <= 0) {
            return;
        }
        java.awt.Composite saved = g.getComposite();
        g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, a));
        int tileIndex = (int) Math.floor(scroll / WIDTH);
        int offset = (int) Math.round(scroll - tileIndex * (double) WIDTH);
        int iw = image.getWidth();
        int ih = image.getHeight();
        for (int k = 0; k <= 1; k++) {
            int dx = k * WIDTH - offset;
            g.drawImage(image, dx, yOffset, dx + WIDTH, yOffset + HEIGHT, 0, 0, iw, ih, null);
        }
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

    private static BufferedImage loadCharacterSprites(String fileName) {
        try (InputStream input = GamePanel.class.getResourceAsStream("/drawable-nodpi/" + fileName)) {
            if (input == null) {
                throw new IllegalStateException("Missing Inky sprite atlas: " + fileName);
            }
            BufferedImage sprites = ImageIO.read(input);
            if (sprites == null || sprites.getWidth() != SPRITE_SIZE * CharacterAnimation.COLUMNS
                    || sprites.getHeight() != SPRITE_SIZE * CharacterAnimation.COLUMNS) {
                throw new IllegalStateException("Unexpected Inky sprite atlas dimensions: " + fileName);
            }
            return sprites;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load Inky sprite atlas: " + fileName, exception);
        }
    }

    private void drawArcPickups(Graphics2D g) {
        java.util.List<GameModel.ArcPickup> list = model.getArcPickups();
        if (list.isEmpty()) return;
        boolean isIce = model.getPhase() == GameModel.Phase.ICE_AGE;
        Color fill = isIce ? new Color(150, 240, 255) : new Color(255, 196, 90);
        for (int i = 0; i < list.size(); i++) {
            GameModel.ArcPickup p = list.get(i);
            int sx = (int) Math.round(levelPx(p.getX()));
            if (sx < -30 || sx > WIDTH + 30) continue;
            int bob = (int) Math.round(Math.sin(animationTimeSeconds * 4.0 + i * 0.9) * 3.0);
            int sy = (int) Math.round(386 - p.getHeight() * 120) + bob;
            g.setColor(new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 85));
            g.fillOval(sx - 12, sy - 12, 24, 24);
            int[] xs = {sx, sx + 5, sx, sx - 5};
            int[] ys = {sy - 7, sy, sy + 7, sy};
            g.setColor(fill);
            g.fillPolygon(xs, ys, 4);
            g.setColor(HUD_INK);
            g.setStroke(new BasicStroke(1.5f));
            g.drawPolygon(xs, ys, 4);
        }
    }

    private void drawBonkBlocks(Graphics2D g) {
        java.util.List<GameModel.BonkBlock> list = model.getBonkBlocks();
        if (list.isEmpty()) return;
        boolean isIce = model.getPhase() == GameModel.Phase.ICE_AGE;
        for (GameModel.BonkBlock b : list) {
            int sx = (int) Math.round(levelPx(b.getX()));
            if (sx < -60 || sx > WIDTH + 60) continue;
            double bump = (Double.isFinite(b.getBumpElapsed()) && b.getBumpElapsed() < 0.22)
                    ? Math.sin((b.getBumpElapsed() / 0.22) * Math.PI) * 14.0 : 0.0;
            int cy = (int) Math.round(396 - b.getHeight() * 120 - bump);
            java.awt.Composite saved = g.getComposite();
            if (b.getBonked()) {
                g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, 0.45f));
            }
            if (isIce) {
                drawIceProp(g, IceProps.INSTANCE.getICE_BLOCK(), sx, cy + 16, 34);
            } else {
                drawProp(g, MoltenProps.INSTANCE.getMAGMA_BLOCK(), sx, cy + 20, 42);
            }
            g.setComposite(saved);
            if (!b.getBonked()) {
                drawCentered(g, "?", sx, cy + 5, new Font(Font.SANS_SERIF, Font.BOLD, 17),
                        isIce ? new Color(224, 247, 255) : new Color(255, 229, 143));
            }
        }
    }

    private void drawActiveEnemies(Graphics2D g) {
        java.util.List<GameModel.Enemy> list = model.getEnemies();
        if (list.isEmpty()) return;
        for (GameModel.Enemy e : list) {
            int sx = (int) Math.round(levelPx(e.getX()));
            if (sx < -80 || sx > WIDTH + 80) continue;
            int hop = (int) Math.round(Math.abs(Math.sin(animationTimeSeconds * 6.5 + e.getMinX())) * 6.0);
            int baseY = 416 - hop;
            g.setColor(new Color(8, 10, 20, 95));
            g.fillOval(sx - 22, 408, 44, 10);
            java.awt.geom.AffineTransform saved = g.getTransform();
            if (e.getPhase() == GameModel.Phase.ICE_AGE) {
                g.translate(sx, baseY);
                g.scale(e.getDir() >= 0 ? -1.0 : 1.0, 1.0);
                drawIceProp(g, IceProps.INSTANCE.getANGRY_SNOWBALL(), 0, 0, 56);
            } else {
                g.translate(sx, baseY - 24);
                g.rotate(animationTimeSeconds * 4.5 * e.getDir());
                drawProp(g, MoltenProps.INSTANCE.getMAGMA_BLOCK(), 0, 24, 48);
            }
            g.setTransform(saved);
        }
    }

    private void drawPickupBurst(Graphics2D g) {
        double p = model.getPickupBurstProgress();
        if (p < 0.0) {
            return;
        }
        double levelX = model.getPickupBurstWorldX() - model.getPhaseStartDistance();
        int cx = (int) Math.round(levelPx(levelX));
        int cy = (int) Math.round(370 - model.getPickupBurstHeight() * 120);
        int alpha = (int) Math.round(235 * (1.0 - p));
        Color burstColor = model.getPhase() == GameModel.Phase.ICE_AGE
                ? new Color(150, 240, 255, alpha)
                : new Color(255, 198, 92, alpha);
        int radius = (int) Math.round(16 + p * 54);
        g.setColor(burstColor);
        g.setStroke(new BasicStroke((float) Math.max(1.0, 4.0 * (1.0 - p))));
        g.drawOval(cx - radius, cy - radius, radius * 2, radius * 2);
        for (int i = 0; i < 8; i++) {
            double ang = i * (Math.PI * 2.0 / 8.0) + p * 0.6;
            int px = cx + (int) Math.round(Math.cos(ang) * (10 + p * 64));
            int py = cy + (int) Math.round(Math.sin(ang) * (10 + p * 64));
            int sz = Math.max(2, (int) Math.round(7 * (1.0 - p)));
            g.fillOval(px - sz / 2, py - sz / 2, sz, sz);
        }
    }

    private void drawHud(Graphics2D g) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        g.setColor(new Color(15, 31, 56, 205));
        g.fillRoundRect(20, 18, 245, 34, 17, 17);
        g.setColor(Color.WHITE);
        g.drawString("INKY  •  MEMORY RUN", 36, 40);
        g.setColor(new Color(255, 255, 255, 222));
        g.fillRoundRect(722, 18, 218, 34, 17, 17);
        drawIceProp(g, IceProps.INSTANCE.getUI_CRYSTAL_HEART(), 743, 47, 24);
        g.setColor(HUD_INK);
        g.drawString(model.getLives() + "     SCORE  " + model.getScore(), 760, 40);

        g.setColor(new Color(255, 255, 255, 215));
        g.fillRoundRect(20, 60, 174, 28, 14, 14);
        g.setColor(HUD_INK);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
        g.drawString("MEMORY  " + model.getMemoryPercent() + "%", 33, 79);
        drawProgress(g, 202, 59, 214, 30);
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
            drawCentered(g, "[←/→] MOVE     [SPACE] JUMP", 480, 505, new Font(Font.SANS_SERIF, Font.BOLD, 13),
                    new Color(228, 238, 252, 220));
        }
        if (model.getPhase() == GameModel.Phase.FALLING && model.isPlungingFromOrbit() && !model.isSnowPileBuilt()) {
            drawCentered(g, "TAP SPACE TO BUILD A SNOW MOUNTAIN!", 480, 152,
                    new Font(Font.SANS_SERIF, Font.BOLD, 17), new Color(255, 224, 118));
        }
        if (model.getPhase() == GameModel.Phase.REVEAL) {
            drawCentered(g, "SPACE  •  NEXT", 480, 505, new Font(Font.SANS_SERIF, Font.BOLD, 13), Color.WHITE);
        }
    }

    private void drawProgress(Graphics2D g, int x, int y, int width, int height) {
        drawFrostedBar(g, x, y, width, height, model.getMemoryPercent() / 100.0);
    }

    private void drawNarration(Graphics2D g) {
        GameModel.Phase phase = model.getPhase();
        if (phase == GameModel.Phase.RESULTS || phase == GameModel.Phase.GAME_OVER) {
            return;
        }
        String text = model.getNarration();
        if (phase == GameModel.Phase.REVEAL) {
            g.setColor(new Color(8, 16, 40, 210));
            g.fillRoundRect(190, 450, 580, 42, 21, 21);
            drawCentered(g, text, WIDTH / 2, 477, new Font(Font.SANS_SERIF, Font.BOLD, 15), Color.WHITE);
            return;
        }
        if (!text.equals(lastBubbleText)) {
            lastBubbleText = text;
            bubbleOpenElapsed = 0.0;
        }
        int frame;
        if (bubbleOpenElapsed < 0.55) {
            frame = Math.min(11, (int) Math.floor((bubbleOpenElapsed / 0.55) * 12.0));
        } else {
            frame = 11 + (int) Math.floor((animationTimeSeconds * 3.0) % 5.0);
        }
        int sx = (frame % 4) * 200;
        int sy = (frame / 4) * 200;
        int inkyX = (int) Math.round(WIDTH * model.getScreenX());
        int inkyTopY = phase == GameModel.Phase.FALLING
                ? (int) Math.round(HEIGHT * model.getFallingCharacterYFraction()) - 72
                : (int) Math.round(416 - model.getJumpHeight() * 120) - 72;
        int bw = 216;
        int bh = 216;
        int bx = Math.max(10, Math.min(WIDTH - bw - 10, inkyX - 18));
        int by = Math.max(54, inkyTopY - bh + 22);
        g.drawImage(THOUGHT_BUBBLE, bx, by, bx + bw, by + bh, sx, sy, sx + 200, sy + 200, null);
        if (frame >= 8) {
            drawWrappedBubbleText(g, text, bx + (int) Math.round(bw * 0.51), by + (int) Math.round(bh * 0.44),
                    (int) Math.round(bw * 0.62));
        }
    }

    private static void drawWrappedBubbleText(Graphics2D g, String text, int centerX, int centerY, int maxWidth) {
        Font font = new Font(Font.SANS_SERIF, Font.BOLD, 11);
        g.setFont(font);
        g.setColor(HUD_INK);
        FontMetrics fm = g.getFontMetrics();
        String[] words = text.split(" ");
        java.util.List<String> lines = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : words) {
            String candidate = cur.isEmpty() ? w : cur + " " + w;
            if (fm.stringWidth(candidate) <= maxWidth) {
                cur.setLength(0);
                cur.append(candidate);
            } else {
                if (!cur.isEmpty()) lines.add(cur.toString());
                cur.setLength(0);
                cur.append(w);
            }
        }
        if (!cur.isEmpty()) lines.add(cur.toString());
        if (lines.size() > 4) {
            lines = lines.subList(0, 4);
        }
        int lineH = fm.getHeight();
        int startY = centerY - ((lines.size() - 1) * lineH) / 2 + fm.getAscent() / 3;
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            g.drawString(l, centerX - fm.stringWidth(l) / 2, startY + i * lineH);
        }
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

    private void drawSnowMountain(Graphics2D g, int x, int baseline, double scale) {
        double s = Math.max(0.25, Math.min(1.0, scale));
        IceProps.Sprite stage = IceProps.INSTANCE.snowMountainSprite(s);
        int mainH = (int) Math.round(48 + 74 * s);
        int dstWidth = (int) Math.round(mainH * (stage.getWidth() / (double) stage.getHeight()) * (0.94 + 0.22 * s));
        g.setColor(new Color(18, 38, 66, 95));
        g.fillOval(x - dstWidth / 2 - 8, baseline - 5, dstWidth + 16, 16);
        g.drawImage(ICE_PROPS, x - dstWidth / 2, baseline + 2 - mainH, x + dstWidth / 2, baseline + 2,
                stage.getX(), stage.getY(), stage.getX() + stage.getWidth(),
                stage.getY() + stage.getHeight(), null);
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
        } else if (event.getKeyCode() == KeyEvent.VK_SHIFT || event.getKeyCode() == KeyEvent.VK_K
                || event.getKeyCode() == KeyEvent.VK_X) {
            model.dash();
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