package SimulatorsGUI;

import Hack.Utilities.Definitions;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.Random;
import javax.swing.*;

/**
 * From the repository root with a JDK on PATH (Windows PowerShell):
 * javac -d out -sourcepath 'SimulatorsGUIPackageSource;SimulatorsPackageSource;HackPackageSource;HackGUIPackageSource' tests/ScreenPainting.java
 * java '-Djava.awt.headless=true' '-Dsun.java2d.d3d=false' '-Dsun.java2d.opengl=false' -XX:ActiveProcessorCount=1 -cp out SimulatorsGUI.ScreenPainting
 * For the original source add '-Dbaseline=true' to skip its unsupported short array.
 * For physical affinity launch both runs from a shell pinned to the same CPU.
 */
public class ScreenPainting {
    public static void main(String[] args) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            ScreenComponent screen = new ScreenComponent();
            screen.timer.stop();
            short[] words = new short[Definitions.SCREEN_SIZE];
            screen.setContents(words);
            BufferedImage image = new BufferedImage(screen.getWidth(), screen.getHeight(),
                                                    BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(Color.BLACK);
            measure("blank", screen, g, 100);
            for (int i = 0; i < Definitions.SCREEN_SIZE_IN_WORDS; i += 64)
                words[i] = 1;
            measure("sparse", screen, g, 100);
            Random random = new Random(42);
            for (int i = 0; i < Definitions.SCREEN_SIZE_IN_WORDS; i++)
                words[i] = (short) random.nextInt();
            measure("mixed", screen, g, 5);
            Arrays.fill(words, 0, Definitions.SCREEN_SIZE_IN_WORDS, (short) -1);
            measure("black", screen, g, 5);
            g.dispose();
            verify(screen, words);
        });
    }

    // Independent reference for the original one-point-per-set-bit rendering.
    private static void verify(ScreenComponent screen, short[] words) {
        Insets insets = screen.getInsets();
        JPanel reference = new JPanel() {
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                for (int i = 0; i < words.length; i++) {
                    int bit = i * 16;
                    int y = insets.top + bit / Definitions.SCREEN_WIDTH;
                    for (int j = 0; j < 16; j++) {
                        if ((words[i] & (1 << j)) != 0) {
                            int x = insets.left + bit % Definitions.SCREEN_WIDTH + j;
                            g.drawLine(x, y, x, y);
                        }
                    }
                }
            }
        };
        screen.setSize(screen.getWidth(), screen.getHeight() + 10);
        reference.setSize(screen.getSize());
        reference.setBorder(screen.getBorder());
        reference.setBackground(Color.ORANGE);
        screen.setBackground(Color.ORANGE);
        for (int mode = 0; mode < 8; mode++) {
            if (mode == 1) {
                words[Definitions.SCREEN_SIZE_IN_WORDS + 32] = -1;
                Arrays.fill(words, 0, Definitions.SCREEN_SIZE_IN_WORDS, (short) 0x5555);
                screen.setValueAt(0, (short) 0x8001);
                words[Definitions.SCREEN_SIZE_IN_WORDS - 1] = -1;
            }
            if (mode == 2) {
                Arrays.fill(words, 0, Definitions.SCREEN_SIZE_IN_WORDS, (short) 0);
                for (int i = 0; i < 600; i++)
                    words[i * 13] = (short) (1 << (i % 16));
            }
            if (mode == 7) {
                screen.reset();
                screen.setValueAt(Definitions.SCREEN_SIZE_IN_WORDS - 1, Short.MIN_VALUE);
            }
            Color ink = mode == 4 ? new Color(40, 50, 80, 120) : mode == 0 ? Color.BLACK : Color.BLUE;
            screen.setForeground(ink);
            reference.setForeground(ink);
            screen.setOpaque(mode != 2);
            reference.setOpaque(mode != 2);
            int[] expected = pixels(reference, mode);
            int[] actual = pixels(screen, mode);
            if (!Arrays.equals(expected, actual))
                throw new AssertionError("Pixel mismatch in mode " + mode);
        }
        if (!Boolean.getBoolean("baseline")) {
            screen.setContents(Arrays.copyOf(words, Definitions.SCREEN_SIZE_IN_WORDS));
            if (!Arrays.equals(pixels(reference, 7), pixels(screen, 7)))
                throw new AssertionError("Word-sized memory mismatch");
        }
        System.out.println("Pixel parity passed");
    }

    private static int[] pixels(JPanel panel, int mode) {
        BufferedImage image = new BufferedImage(800, 420, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.translate(7, 9);
        if (mode == 1)
            g.clipRect(11, 3, 433, 260);
        if (mode == 3)
            g.scale(1.5, 1.5);
        if (mode == 5)
            g.setStroke(new BasicStroke(3));
        if (mode == 6)
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        panel.paint(g);
        g.dispose();
        return image.getRGB(0, 0, 800, 420, null, 0, 800);
    }

    private static void measure(String name, ScreenComponent screen, Graphics2D g, int frames) {
        long[] samples = new long[9];
        for (int i = -4; i < samples.length; i++) {
            long start = System.nanoTime();
            for (int j = 0; j < frames; j++)
                screen.paintComponent(g);
            if (i >= 0)
                samples[i] = System.nanoTime() - start;
        }
        Arrays.sort(samples);
        System.out.printf("%s %.2f us/frame%n", name, samples[4] / (1000.0 * frames));
    }
}
