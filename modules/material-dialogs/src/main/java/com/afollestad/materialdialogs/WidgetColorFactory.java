package com.afollestad.materialdialogs;

import android.content.res.ColorStateList;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;

/** Colors of controls that depend on the background of their dialog, which is known only when the dialog is built. */
public interface WidgetColorFactory {

    @NonNull
    ColorStateList create(@ColorInt int background);
}
