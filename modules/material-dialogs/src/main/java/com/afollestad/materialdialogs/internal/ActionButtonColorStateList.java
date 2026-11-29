package com.afollestad.materialdialogs.internal;

import android.content.res.ColorStateList;

/** Keeps enabled action text readable without changing the source selector's disabled states. */
final class ActionButtonColorStateList extends ColorStateList {

    private final ColorStateList source;
    private final int background;

    ActionButtonColorStateList(ColorStateList source, int background) {
        super(new int[][]{new int[0]}, new int[]{ActionColorContrast.readable(source.getDefaultColor(), background)});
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
                    return ActionColorContrast.readable(color, background);
                }
            }
        }
        return color;
    }
}
