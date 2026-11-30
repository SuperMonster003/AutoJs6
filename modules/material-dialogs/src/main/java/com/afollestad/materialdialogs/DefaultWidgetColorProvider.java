package com.afollestad.materialdialogs;

import android.view.View;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Supplies the colors of the controls (check boxes, choices, inputs, progress bars) and of the links which were given no
 * color of their own, for every dialog of the process. Installed with
 * {@link MaterialDialog#setDefaultWidgetColorProvider}.
 */
public interface DefaultWidgetColorProvider {

    /**
     * Called when a dialog is built.
     *
     * @param background the background of the dialog, from which the color should stand out.
     * @return the color of the controls, or null for the accent color of the dialog's theme.
     */
    @Nullable
    @ColorInt
    Integer getDefaultWidgetColor(@NonNull MaterialDialog.Builder builder, @ColorInt int background);

    /**
     * Called when a dialog is built.
     *
     * @param background the background of the dialog, on which the color should be readable.
     * @return the color of the links, or null for the accent color of the dialog's theme.
     */
    @Nullable
    @ColorInt
    Integer getDefaultLinkColor(@NonNull MaterialDialog.Builder builder, @ColorInt int background);

    /**
     * Called when a dialog without a {@link MaterialDialogThemeDelegate} is built, before its content is added, so that
     * the controls of a custom content, which take no color from the dialog, can find out its background.
     *
     * @param root the view the content of the dialog is added to.
     */
    default void onDialogBackground(@NonNull MaterialDialog.Builder builder, @NonNull View root, @ColorInt int background) {
    }
}
