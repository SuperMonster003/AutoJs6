package com.afollestad.materialdialogs;

import android.content.res.ColorStateList;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Supplies the text colors of the action buttons which were given no color of their own, for every dialog of the
 * process. Installed with {@link MaterialDialog#setDefaultActionColorProvider}.
 */
public interface DefaultActionColorProvider {

    /**
     * Called when a dialog is built and whenever the text or the visibility of one of its buttons changes.
     *
     * @param text        what the button shows.
     * @param buttonCount how many buttons the dialog shows; a button without a text does not count.
     * @return the color of the button, which is then adapted to the background of the dialog, or null for the accent
     * color of the dialog's theme.
     */
    @Nullable
    ColorStateList getDefaultActionColor(
            @NonNull MaterialDialog.Builder builder,
            @NonNull DialogAction which,
            @Nullable CharSequence text,
            int buttonCount
    );
}
