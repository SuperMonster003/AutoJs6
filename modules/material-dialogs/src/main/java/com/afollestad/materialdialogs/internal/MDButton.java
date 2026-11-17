package com.afollestad.materialdialogs.internal;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.AttributeSet;
import android.view.Gravity;
import android.widget.TextView;
import com.afollestad.materialdialogs.GravityEnum;
import com.afollestad.materialdialogs.R;
import com.afollestad.materialdialogs.util.DialogUtils;

/** @author Kevin Barry (teslacoil) 4/02/2015 */
@SuppressLint("AppCompatCustomView")
public class MDButton extends TextView {

    private boolean stacked = false;
    private GravityEnum stackedGravity;

    private int stackedEndPadding;
    private Drawable stackedBackground;
    private Drawable defaultBackground;

    private int contrastBackground;
    private ColorStateList sourceTextColors;

    public MDButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public MDButton(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init(context);
    }

    private void init(Context context) {
        stackedEndPadding =
                context.getResources().getDimensionPixelSize(R.dimen.md_dialog_frame_margin);
        stackedGravity = GravityEnum.END;
    }

    /** Called only for default/resource action colors, after the dialog background is resolved. */
    public void setContrastBackground(int background) {
        contrastBackground = background;
        setTextColor(sourceTextColors != null ? sourceTextColors : getTextColors());
    }

    @Override
    public void setTextColor(int color) {
        setTextColor(ColorStateList.valueOf(color));
    }

    @Override
    public void setTextColor(ColorStateList colors) {
        sourceTextColors = colors;
        // A translucent dialog has no single known backdrop against which to calculate contrast.
        super.setTextColor(Color.alpha(contrastBackground) == 255
                ? new ActionButtonColorStateList(colors, contrastBackground) : colors);
    }

    /**
     * Set if the button should be displayed in stacked mode. This should only be called from
     * MDRootLayout's onMeasure, and we must be measured after calling this.
     */
    /* package */ void setStacked(boolean stacked, boolean force) {
        if (this.stacked != stacked || force) {

            setGravity(
                    stacked ? (Gravity.CENTER_VERTICAL | stackedGravity.getGravityInt()) : Gravity.CENTER);
            // noinspection ResourceType
            setTextAlignment(stacked ? stackedGravity.getTextAlignment() : TEXT_ALIGNMENT_CENTER);

            DialogUtils.setBackgroundCompat(this, stacked ? stackedBackground : defaultBackground);
            if (stacked) {
                setPadding(stackedEndPadding, getPaddingTop(), stackedEndPadding, getPaddingBottom());
            } /* Else the padding was properly reset by the drawable */

            this.stacked = stacked;
        }
    }

    public void setStackedGravity(GravityEnum gravity) {
        stackedGravity = gravity;
    }

    public void setStackedSelector(Drawable d) {
        stackedBackground = d;
        if (stacked) {
            setStacked(true, true);
        }
    }

    public void setDefaultSelector(Drawable d) {
        defaultBackground = d;
        if (!stacked) {
            setStacked(false, true);
        }
    }

    public void setAllCapsCompat(boolean allCaps) {
        setAllCaps(allCaps);
    }
}
