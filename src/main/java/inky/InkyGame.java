package inky;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.Dimension;

public final class InkyGame {
    private InkyGame() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
            }

            GamePanel gamePanel = new GamePanel();
            gamePanel.setPreferredSize(new Dimension(960, 540));

            JFrame window = new JFrame("Inky — Memory Run");
            window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            window.setContentPane(gamePanel);
            window.pack();
            window.setMinimumSize(new Dimension(720, 405));
            window.setLocationRelativeTo(null);
            window.setVisible(true);
            gamePanel.requestFocusInWindow();
        });
    }
}