/********************************************************************************
 * The contents of this file are subject to the GNU General Public License      *
 * (GPL) Version 2 or later (the "License"); you may not use this file except   *
 * in compliance with the License. You may obtain a copy of the License at      *
 * http://www.gnu.org/copyleft/gpl.html                                         *
 *                                                                              *
 * Software distributed under the License is distributed on an "AS IS" basis,   *
 * without warranty of any kind, either expressed or implied. See the License   *
 * for the specific language governing rights and limitations under the         *
 * License.                                                                     *
 *                                                                              *
 * This file was originally developed as part of the software suite that        *
 * supports the book "The Elements of Computing Systems" by Nisan and Schocken, *
 * MIT Press 2005. If you modify the contents of this file, please document and *
 * mark your changes clearly, for the benefit of others.                        *
 ********************************************************************************/

package SimulatorsGUI;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.AffineTransform;
import java.awt.image.*;
import javax.swing.*;
import Hack.CPUEmulator.*;
import Hack.Utilities.*;

/**
 * A Screen GUI component.
 */
public class ScreenComponent extends JPanel implements ScreenGUI, ActionListener {

    // the clock intervals for animation
    private static final int ANIMATION_CLOCK_INTERVALS = 50;
    private static final int STATIC_CLOCK_INTERVALS = 500;

    // Avoid expanding an entire bitmap for a handful of occupied words.
    private static final int BITMAP_THRESHOLD = 512;
    private static final BasicStroke DEFAULT_STROKE = new BasicStroke();
    private transient BufferedImage bitmap;

    // The screen memory array
    private short[] data;

    // redraw flag
    private boolean redraw = true;

    // screen location at a given index
    private int[] x, y;

    // The screen redrawing timer
    protected Timer timer;

    /**
     * Constructs a new Sceen with given height & width (in words)
     * and amount of bits per word.
     */
    public ScreenComponent() {
        setOpaque(true);
        setBackground(Color.white);
        setBorder(BorderFactory.createEtchedBorder());
        Insets borderInsets = getBorder().getBorderInsets(this);
        int borderWidth = borderInsets.left + borderInsets.right;
        int borderHeight = borderInsets.top + borderInsets.bottom;
        setPreferredSize(new Dimension(Definitions.SCREEN_WIDTH + borderWidth,
                                       Definitions.SCREEN_HEIGHT + borderHeight));
        setSize(Definitions.SCREEN_WIDTH + borderWidth,
                Definitions.SCREEN_HEIGHT + borderHeight);

        data = new short[Definitions.SCREEN_SIZE];
        x = new int[Definitions.SCREEN_SIZE];
        y = new int[Definitions.SCREEN_SIZE];
        x[0] = borderInsets.left;
        y[0] = borderInsets.top;

        // updates pixels indice
        for (int i = 1; i < Definitions.SCREEN_SIZE; i++) {
            x[i] = x[i - 1] + Definitions.BITS_PER_WORD;
            y[i] = y[i - 1];
            if (x[i] == Definitions.SCREEN_WIDTH + borderInsets.left) {
                x[i] = borderInsets.left;
                y[i]++;
            }
        }

        timer = new Timer(STATIC_CLOCK_INTERVALS, this);
        timer.start();
    }

    /**
     * Updates the screen at the given index with the given value
     * (Assumes legal index)
     */
    public void setValueAt(int index, short value) {
        data[index] = value;
        redraw = true;
    }

    /**
     * Updates the screen's contents with the given values array.
     * (Assumes that the length of the values array equals the screen memory size.
     */
    public void setContents(short[] values) {
        data = values;
        redraw = true;
    }

    /**
     * Resets the content of this component.
     */
    public void reset(){
        for (int i = 0; i < data.length; i++)
            data[i] = 0;

        redraw = true;
    }

    /**
     * Refreshes this component.
     */
    public void refresh() {
        if (redraw) {
            repaint();
            redraw = false;
        }
    }

    /**
     * Starts the animation.
     */
    public void startAnimation() {
        timer.setDelay(ANIMATION_CLOCK_INTERVALS);
    }

    /**
     * Stops the animation.
     */
    public void stopAnimation() {
        timer.setDelay(STATIC_CLOCK_INTERVALS);
    }

    /**
     * Called at constant intervals
     */
    public void actionPerformed(ActionEvent e) {
        if (redraw) {
            repaint();
            redraw = false;
        }
    }

    /**
     * Called when the screen needs to be painted.
     */
    public void paintComponent(Graphics g) {

        super.paintComponent(g);

        // setContents aliases mutable memory, so inspect it on every paint.
        int words = Definitions.SCREEN_SIZE_IN_WORDS;
        int limit = Math.min(data.length, Definitions.SCREEN_SIZE);
        int first = 0;
        if (canBlit(g)) {
            int occupied = 0;
            for (int i = 0; i < words; i++) {
                if (data[i] != 0 && ++occupied == BITMAP_THRESHOLD) {
                    paintBitmap(g);
                    first = words;
                    break;
                }
            }

            // Legacy arrays have one entry per pixel. Preserve extra rows when
            // painting into a taller target, but skip blocks outside the clip.
            int end = 2 * words;
            if (limit > end && !g.hitClip(x[0], y[end], Definitions.SCREEN_WIDTH,
                                          y[limit - 1] - y[end] + 1))
                limit = end;
        }

        // Preserve point rasterization for scaled, stroked or composited graphics.
        for (int i = first; i < limit; i++) {
            int bits = data[i] & 0xffff;
            while (bits != 0) {
                int px = x[i] + Integer.numberOfTrailingZeros(bits);
                g.drawLine(px, y[i], px, y[i]);
                bits &= bits - 1;
            }
        }
    }

    private boolean canBlit(Graphics g) {
        if (!(g instanceof Graphics2D))
            return false;
        Graphics2D graphics = (Graphics2D) g;
        AffineTransform transform = graphics.getTransform();
        return transform.getType() <= AffineTransform.TYPE_TRANSLATION
            && transform.getTranslateX() == Math.rint(transform.getTranslateX())
            && transform.getTranslateY() == Math.rint(transform.getTranslateY())
            && graphics.getPaint() instanceof Color
            && graphics.getColor().getAlpha() == 255
            && AlphaComposite.SrcOver.equals(graphics.getComposite())
            && DEFAULT_STROKE.equals(graphics.getStroke())
            && graphics.getRenderingHint(RenderingHints.KEY_ANTIALIASING)
                != RenderingHints.VALUE_ANTIALIAS_ON;
    }

    private void paintBitmap(Graphics g) {
        // Transparent zero bits leave the background painted by Swing intact.
        int rgb = g.getColor().getRGB();
        if (bitmap == null || bitmap.getColorModel().getRGB(1) != rgb) {
            IndexColorModel palette = new IndexColorModel(8, 2, new int[] {0, rgb},
                                                           0, true, 0, DataBuffer.TYPE_BYTE);
            bitmap = new BufferedImage(Definitions.SCREEN_WIDTH, Definitions.SCREEN_HEIGHT,
                                       BufferedImage.TYPE_BYTE_INDEXED, palette);
        }
        byte[] pixels = ((DataBufferByte) bitmap.getRaster().getDataBuffer()).getData();
        int offset = 0;
        for (int i = 0; i < Definitions.SCREEN_SIZE_IN_WORDS; i++) {
            int bits = data[i];
            for (int j = 0; j < Definitions.BITS_PER_WORD; j++)
                pixels[offset++] = (byte) ((bits >> j) & 1);
        }
        g.drawImage(bitmap, x[0], y[0], null);
    }
}
