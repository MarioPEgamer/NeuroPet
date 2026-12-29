package com.group_finity.mascot.image;

import hqx.Hqx_2x;
import hqx.Hqx_3x;
import hqx.Hqx_4x;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.awt.image.DataBufferInt;
import java.io.File;
import java.io.IOException;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.imageio.IIOException;
import javax.imageio.ImageIO;

/** Loads the pictures of the characters: the same pixels as the original loader, but only when a picture is needed, and without an object per pixel. */
public class ImagePairLoader {
    public enum Filter { NEAREST_NEIGHBOUR, HQX, BICUBIC }
    private static final Logger log = Logger.getLogger(ImagePairLoader.class.getName());

    public static void load(final String name, final String rightName, final Point center, final double scaling, final Filter filter) throws IOException {
        String key = name + (rightName == null ? "" : rightName);
        if (ImagePairs.contains(key)) return;
        for (String n : new String[]{name, rightName}) if (n != null && !new File("./img/" + n).canRead()) throw new IIOException("Can't read input file!");      // a missing picture is noticed at the start, as ever
        final int cx = center.x, cy = center.y;
        ImagePairs.load(key, new ImagePair(new ImagePair.Source() {
            @Override public MascotImage make(boolean right) {
                String n = right && rightName != null ? rightName : name;
                try {
                    BufferedImage i = scale(premultiply(ImageIO.read(new File("./img/" + n))), scaling, filter);
                    if (!right) return new MascotImage(i, new Point((int) Math.round(cx * scaling), (int) Math.round(cy * scaling)));
                    if (rightName == null) i = flip(i);
                    return new MascotImage(i, new Point(i.getWidth() - (int) Math.round(cx * scaling), (int) Math.round(cy * scaling)));
                } catch (IOException | RuntimeException e) {
                    log.log(Level.WARNING, "picture " + n, e);
                    return null;
                }
            }
        }));
    }

    static BufferedImage flip(BufferedImage a) {
        int w = a.getWidth(), h = a.getHeight();
        BufferedImage b = new BufferedImage(w, h, a.getType() == 0 ? BufferedImage.TYPE_INT_ARGB : a.getType());
        if (a.getType() == BufferedImage.TYPE_INT_ARGB_PRE) {
            int[] s = ((DataBufferInt) a.getRaster().getDataBuffer()).getData(), d = ((DataBufferInt) b.getRaster().getDataBuffer()).getData();
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) d[y * w + w - 1 - x] = s[y * w + x];
        } else for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) b.setRGB(w - 1 - x, y, a.getRGB(x, y));
        return b;
    }

    private static byte[] table;                                     // colour (low byte) times transparency (high byte)
    private static synchronized byte[] table() {
        if (table == null) {
            byte[] t = new byte[65536];
            for (int a = 0; a < 256; a++) for (int c = 0; c < 256; c++) { float fa = a / 255f, f = fa * (c / 255f); t[a << 8 | c] = (byte) (int) (f * 255 + 0.5); }
            table = t;
        }
        return table;
    }

    static BufferedImage premultiply(BufferedImage a) {
        int w = a.getWidth(), h = a.getHeight();
        BufferedImage b = new BufferedImage(w, h, a.getType() == 0 ? BufferedImage.TYPE_INT_ARGB_PRE : a.getType());
        if (a.getType() == BufferedImage.TYPE_4BYTE_ABGR && a.getRaster().getDataBuffer().getSize() == w * h * 4) {      // every ordinary PNG with transparency
            byte[] t = table(), s = ((DataBufferByte) a.getRaster().getDataBuffer()).getData(), d = ((DataBufferByte) b.getRaster().getDataBuffer()).getData();
            for (int i = 0; i < s.length; i += 4) {
                int al = (s[i] & 255) << 8;
                d[i] = s[i];
                for (int k = 1; k < 4; k++) d[i + k] = t[al | s[i + k] & 255];
            }
            return b;
        }
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float[] c = new Color(a.getRGB(x, y), true).getComponents(null);
            b.setRGB(x, y, new Color(c[3] * c[0], c[3] * c[1], c[3] * c[2], c[3]).getRGB());
        }
        return b;
    }

    static BufferedImage scale(BufferedImage a, double scaling, Filter filter) {
        int w = a.getWidth(), h = a.getHeight();
        BufferedImage big = null;
        double rest = scaling;
        if (filter == Filter.HQX && scaling > 1) {
            int[] p = a.getRGB(0, 0, w, h, null, 0, w), q;
            if (scaling == 4 || scaling == 8) { q = new int[w * 4 * h * 4]; Hqx_4x.hq4x_32_rb(p, q, w, h); w *= 4; h *= 4; p = q; rest = scaling > 4 ? 2 : 1; }
            else if (scaling == 3 || scaling == 6) { q = new int[w * 3 * h * 3]; Hqx_3x.hq3x_32_rb(p, q, w, h); w *= 3; h *= 3; p = q; rest = scaling > 4 ? 2 : 1; }
            else if (scaling == 2) { q = new int[w * 2 * h * 2]; Hqx_2x.hq2x_32_rb(p, q, w, h); w *= 2; h *= 2; p = q; rest = 1; }
            else filter = Filter.NEAREST_NEIGHBOUR;
            if (filter == Filter.HQX) {
                big = new BufferedImage((int) Math.round(w * rest), (int) Math.round(h * rest), BufferedImage.TYPE_INT_ARGB_PRE);
                int at = 0, row = 0;
                for (int y = 0; y < big.getHeight(); y++) {
                    for (int x = 0; x < big.getWidth(); x++) big.setRGB(x, y, p[at++ / (int) rest]);
                    if (++row == rest) row = 0; else at -= big.getWidth();
                }
            }
        }
        w = (int) Math.round(w * rest); h = (int) Math.round(h * rest);
        BufferedImage b = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB_PRE);
        Graphics2D g = b.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, filter == Filter.BICUBIC ? RenderingHints.VALUE_INTERPOLATION_BICUBIC : RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        g.drawImage(big != null ? big : a, 0, 0, w, h, null);
        g.dispose();
        return b;
    }
}
