package com.afollestad.materialdialogs.internal;

import android.content.res.ColorStateList;
import android.graphics.Color;
import androidx.core.graphics.ColorUtils;

/** Keeps enabled action text readable without changing the source selector's disabled states. */
final class ActionButtonColorStateList extends ColorStateList {

    private static final double MINIMUM_CONTRAST = 4.5;

    private final ColorStateList source;
    private final int background;

    ActionButtonColorStateList(ColorStateList source, int background) {
        super(new int[][]{new int[0]}, new int[]{adjust(source.getDefaultColor(), background)});
        this.source = source;
        this.background = background;
    }

    @Override
    public boolean isStateful() {
        // Even a single color needs separate enabled and disabled behavior.
        return true;
    }

    @Override
    public boolean isOpaque() {
        return source.isOpaque();
    }

    @Override
    public int getColorForState(int[] stateSet, int defaultColor) {
        int color = source.getColorForState(stateSet, defaultColor);
        if (stateSet != null) {
            for (int state : stateSet) {
                if (state == android.R.attr.state_enabled) {
                    return adjust(color, background);
                }
            }
        }
        return color;
    }

    private static int adjust(int color, int background) {
        if (ColorUtils.calculateContrast(color, background) >= MINIMUM_CONTRAST) {
            return color;
        }
        int target = ColorUtils.calculateContrast(Color.WHITE, background)
                >= ColorUtils.calculateContrast(Color.BLACK, background) ? Color.WHITE : Color.BLACK;
        float low = 0f;
        float high = 1f;
        int result = target;
        // Find the smallest blend toward black/white that meets the target, including alpha.
        for (int i = 0; i < 16; i++) {
            float fraction = (low + high) / 2f;
            int candidate = ColorUtils.blendARGB(color, target, fraction);
            if (ColorUtils.calculateContrast(candidate, background) >= MINIMUM_CONTRAST) {
                high = fraction;
                result = candidate;
            } else {
                low = fraction;
            }
        }
        return result;
    }
}
