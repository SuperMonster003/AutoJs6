package com.afollestad.materialdialogs.internal;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Log;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.appcompat.widget.AppCompatEditText;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;
import com.afollestad.materialdialogs.R;
import com.afollestad.materialdialogs.util.DialogUtils;

import java.lang.reflect.Field;

/** Tints widgets */
@SuppressLint("PrivateResource")
public class MDTintHelper {

    /** The alpha of android:textColorHighlight (highlight_alpha_material_colored). */
    private static final float HIGHLIGHT_ALPHA = 0.26f;

    public static void setTint(@NonNull RadioButton radioButton, @NonNull ColorStateList colors) {
        radioButton.setButtonTintList(colors);
    }

    public static void setTint(@NonNull RadioButton radioButton, @ColorInt int color) {
        final int disabledColor = DialogUtils.getDisabledColor(radioButton.getContext());
        ColorStateList sl =
                new ColorStateList(
                        new int[][]{
                                new int[]{android.R.attr.state_enabled, -android.R.attr.state_checked},
                                new int[]{android.R.attr.state_enabled, android.R.attr.state_checked},
                                new int[]{-android.R.attr.state_enabled, -android.R.attr.state_checked},
                                new int[]{-android.R.attr.state_enabled, android.R.attr.state_checked}
                        },
                        new int[]{
                                DialogUtils.resolveColor(radioButton.getContext(), android.R.attr.colorControlNormal),
                                color,
                                disabledColor,
                                disabledColor
                        });
        setTint(radioButton, sl);
    }

    public static void setTint(@NonNull CheckBox box, @NonNull ColorStateList colors) {
        box.setButtonTintList(colors);
    }

    public static void setTint(@NonNull CheckBox box, @ColorInt int color) {
        final int disabledColor = DialogUtils.getDisabledColor(box.getContext());
        ColorStateList sl =
                new ColorStateList(
                        new int[][]{
                                new int[]{android.R.attr.state_enabled, -android.R.attr.state_checked},
                                new int[]{android.R.attr.state_enabled, android.R.attr.state_checked},
                                new int[]{-android.R.attr.state_enabled, -android.R.attr.state_checked},
                                new int[]{-android.R.attr.state_enabled, android.R.attr.state_checked}
                        },
                        new int[]{
                                DialogUtils.resolveColor(box.getContext(), android.R.attr.colorControlNormal),
                                color,
                                disabledColor,
                                disabledColor
                        });
        setTint(box, sl);
    }

    public static void setTint(@NonNull SeekBar seekBar, @ColorInt int color) {
        ColorStateList s1 = ColorStateList.valueOf(color);
        seekBar.setThumbTintList(s1);
        seekBar.setProgressTintList(s1);
    }

    public static void setTint(@NonNull ProgressBar progressBar, @ColorInt int color) {
        setTint(progressBar, color, false);
    }

    private static void setTint(
            @NonNull ProgressBar progressBar, @ColorInt int color, boolean skipIndeterminate) {
        ColorStateList sl = ColorStateList.valueOf(color);
        progressBar.setProgressTintList(sl);
        progressBar.setSecondaryProgressTintList(sl);
        if (!skipIndeterminate) {
            progressBar.setIndeterminateTintList(sl);
        }
    }

    private static ColorStateList createEditTextColorStateList(@NonNull Context context, @ColorInt int color) {
        int[][] states = new int[3][];
        int[] colors = new int[3];
        int i = 0;
        states[i] = new int[]{-android.R.attr.state_enabled};
        colors[i] = DialogUtils.resolveColor(context, android.R.attr.colorControlNormal);
        i++;
        states[i] = new int[]{-android.R.attr.state_pressed, -android.R.attr.state_focused};
        colors[i] = DialogUtils.resolveColor(context, android.R.attr.colorControlNormal);
        i++;
        states[i] = new int[]{};
        colors[i] = color;
        return new ColorStateList(states, colors);
    }

    public static void setTint(@NonNull EditText editText, @ColorInt int color) {
        ColorStateList editTextColorStateList =
                createEditTextColorStateList(editText.getContext(), color);
        if (editText instanceof AppCompatEditText) {
            // noinspection RestrictedApi
            ((AppCompatEditText) editText).setSupportBackgroundTintList(editTextColorStateList);
        } else {
            editText.setBackgroundTintList(editTextColorStateList);
        }
        setCursorTint(editText, color);
    }

    /** Tints the cursor and the selection handles of an input where the platform has setters for them (Android 10+). */
    public static void setCursorAndHandleTint(@NonNull TextView view, @ColorInt int color) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Drawable cursor = tinted(view.getTextCursorDrawable(), color);
            if (cursor != null) {
                view.setTextCursorDrawable(cursor);
            }
            setHandleTint(view, color);
        }
    }

    /** Tints the selection handles of a text and the highlight of its selected part, with the alpha of the platform. */
    public static void setSelectionTint(@NonNull TextView view, @ColorInt int color) {
        view.setHighlightColor(DialogUtils.adjustAlpha(color, HIGHLIGHT_ALPHA));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            setHandleTint(view, color);
        } else {
            setLegacyHandleTint(view, color);
        }
    }

    /** Tints the selection handles of a text. */
    @RequiresApi(Build.VERSION_CODES.Q)
    public static void setHandleTint(@NonNull TextView view, @ColorInt int color) {
        Drawable middle = tinted(view.getTextSelectHandle(), color);
        Drawable left = tinted(view.getTextSelectHandleLeft(), color);
        Drawable right = tinted(view.getTextSelectHandleRight(), color);
        if (middle != null) {
            view.setTextSelectHandle(middle);
        }
        if (left != null) {
            view.setTextSelectHandleLeft(left);
        }
        if (right != null) {
            view.setTextSelectHandleRight(right);
        }
    }

    /** Android 7 - 9 have no setters: the editor of the view keeps the handles once they are loaded. */
    @SuppressLint({"DiscouragedPrivateApi", "SoonBlockedPrivateApi"})
    private static void setLegacyHandleTint(@NonNull TextView view, @ColorInt int color) {
        String[] resources = {"mTextSelectHandleRes", "mTextSelectHandleLeftRes", "mTextSelectHandleRightRes"};
        String[] drawables = {"mSelectHandleCenter", "mSelectHandleLeft", "mSelectHandleRight"};
        try {
            Field fEditor = TextView.class.getDeclaredField("mEditor");
            fEditor.setAccessible(true);
            Object editor = fEditor.get(view);
            if (editor == null) {
                // A text that cannot be selected has no editor, and no handles either.
                return;
            }
            for (int i = 0; i < resources.length; i++) {
                Field fResource = TextView.class.getDeclaredField(resources[i]);
                fResource.setAccessible(true);
                Drawable handle = tinted(ContextCompat.getDrawable(view.getContext(), fResource.getInt(view)), color);
                Field fDrawable = editor.getClass().getDeclaredField(drawables[i]);
                fDrawable.setAccessible(true);
                fDrawable.set(editor, handle);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Log.d("MDTintHelper", "Device issue with handle tinting: " + e.getMessage());
        }
    }

    /** A tinted drawable of its own: the ones of the platform share their state with every other text view. */
    @Nullable
    private static Drawable tinted(@Nullable Drawable drawable, @ColorInt int color) {
        if (drawable == null) {
            return null;
        }
        Drawable own = drawable.mutate();
        own.setTint(color);
        return own;
    }

    private static void setCursorTint(@NonNull EditText editText, @ColorInt int color) {
        try {
            Field fCursorDrawableRes = TextView.class.getDeclaredField("mCursorDrawableRes");
            fCursorDrawableRes.setAccessible(true);
            int mCursorDrawableRes = fCursorDrawableRes.getInt(editText);
            Field fEditor = TextView.class.getDeclaredField("mEditor");
            fEditor.setAccessible(true);
            Object editor = fEditor.get(editText);
            Class<?> clazz = editor.getClass();
            Drawable cursorDrawable = ContextCompat.getDrawable(editText.getContext(), mCursorDrawableRes);
            if (cursorDrawable == null) return;
            cursorDrawable = cursorDrawable.mutate();
            cursorDrawable.setColorFilter(color, PorterDuff.Mode.SRC_IN);
            try {
                Field fDrawableForCursor = clazz.getDeclaredField("mDrawableForCursor");
                fDrawableForCursor.setAccessible(true);
                fDrawableForCursor.set(editor, cursorDrawable);
                return;
            } catch (NoSuchFieldException ignored) {
                // Android 7-8 use the older two-drawable cursor field.
            }
            Field fCursorDrawable = clazz.getDeclaredField("mCursorDrawable");
            fCursorDrawable.setAccessible(true);
            Drawable secondCursorDrawable = ContextCompat.getDrawable(editText.getContext(), mCursorDrawableRes);
            if (secondCursorDrawable == null) return;
            secondCursorDrawable = secondCursorDrawable.mutate();
            secondCursorDrawable.setColorFilter(color, PorterDuff.Mode.SRC_IN);
            fCursorDrawable.set(editor, new Drawable[]{cursorDrawable, secondCursorDrawable});
        } catch (NoSuchFieldException e1) {
            Log.d("MDTintHelper", "Device issue with cursor tinting: " + e1.getMessage());
            // e1.printStackTrace();
        } catch (Exception e2) {
            e2.printStackTrace();
        }
    }
}
