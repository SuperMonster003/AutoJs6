package com.afollestad.materialdialogs.internal;

/**
 * Keeps the text of an action button readable on the background of its dialog (WCAG contrast). Plain color arithmetic
 * without the Android framework, so that it runs in unit tests as well.
 */
public final class ActionColorContrast {

    public static final double MINIMUM_CONTRAST = 4.5;

    private static final int WHITE = 0xffffffff;
    private static final int BLACK = 0xff000000;

    private ActionColorContrast() {
    }

    /** The color itself if it is readable on the opaque background, otherwise its closest blend with white or black that is. */
    public static int readable(int color, int background) {
        return readable(color, background, MINIMUM_CONTRAST);
    }

    /** The same with another minimum, e.g. for the parts of a control that are no text. */
    public static int readable(int color, int background, double minimum) {
        if (contrast(color, background) >= minimum) {
            return color;
        }
        int target = contrast(WHITE, background) >= contrast(BLACK, background) ? WHITE : BLACK;
        float low = 0f;
        float high = 1f;
        int result = target;
        // Find the smallest blend toward black/white that meets the target, including alpha.
        for (int i = 0; i < 16; i++) {
            float fraction = (low + high) / 2f;
            int candidate = blend(color, target, fraction);
            if (contrast(candidate, background) >= minimum) {
                high = fraction;
                result = candidate;
            } else {
                low = fraction;
            }
        }
        return result;
    }

    public static double contrast(int color, int background) {
        double first = luminance(over(color, background)) + 0.05;
        double second = luminance(background) + 0.05;
        return Math.max(first, second) / Math.min(first, second);
    }

    /** The color as it looks on the opaque background. */
    public static int over(int color, int background) {
        int alpha = color >>> 24;
        if (alpha == 0xff) {
            return color;
        }
        int result = 0xff;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int mixed = (0xff * channel(color, shift) * alpha + channel(background, shift) * 0xff * (0xff - alpha)) / (0xff * 0xff);
            result = result << 8 | mixed;
        }
        return result;
    }

    private static int blend(int color, int target, float fraction) {
        int result = 0;
        for (int shift = 24; shift >= 0; shift -= 8) {
            float mixed = channel(color, shift) * (1 - fraction) + channel(target, shift) * fraction;
            result = result << 8 | (int) mixed;
        }
        return result;
    }

    private static double luminance(int color) {
        return 0.2126 * linear(channel(color, 16)) + 0.7152 * linear(channel(color, 8)) + 0.0722 * linear(channel(color, 0));
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value < 0.04045 ? value / 12.92 : Math.pow((value + 0.055) / 1.055, 2.4);
    }

    private static int channel(int color, int shift) {
        return color >>> shift & 0xff;
    }
}
