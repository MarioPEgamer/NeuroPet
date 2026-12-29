package com.group_finity.mascot.image;

import java.lang.ref.SoftReference;

/**
 * One picture of a character for both directions. With the drawn in-betweens there are more than a thousand of them, so a picture is read when it is
 * shown for the first time and may be given back when it has not been shown for minutes and memory is wanted; whoever shows it keeps it alive.
 */
public class ImagePair {
    /** Makes the picture for one direction. */
    interface Source { MascotImage make(boolean right); }

    private final MascotImage leftImage, rightImage;
    private final Source source;
    private SoftReference<MascotImage> left, right;

    public ImagePair(MascotImage leftImage, MascotImage rightImage) { this.leftImage = leftImage; this.rightImage = rightImage; source = null; }
    ImagePair(Source source) { this.source = source; leftImage = rightImage = null; }

    public MascotImage getImage(boolean lookRight) {
        if (source == null) return lookRight ? rightImage : leftImage;
        synchronized (this) {
            MascotImage i = loaded(lookRight);
            if (i == null && (i = source.make(lookRight)) != null) { if (lookRight) right = new SoftReference<MascotImage>(i); else left = new SoftReference<MascotImage>(i); }
            return i;
        }
    }

    /** The picture if it is in memory at the moment, without reading it. */
    public synchronized MascotImage loaded(boolean lookRight) {
        if (source == null) return lookRight ? rightImage : leftImage;
        SoftReference<MascotImage> r = lookRight ? right : left;
        return r == null ? null : r.get();
    }
}
