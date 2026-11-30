package com.afollestad.materialdialogs;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Point;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.method.LinkMovementMethod;
import android.text.method.PasswordTransformationMethod;
import android.view.Display;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import androidx.annotation.ColorInt;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StyleRes;
import androidx.annotation.UiThread;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.appcompat.view.menu.MenuPopupHelper;
import androidx.appcompat.view.menu.ShowableListMenu;
import androidx.appcompat.widget.PopupMenu;
import com.afollestad.materialdialogs.internal.MDAdapter;
import com.afollestad.materialdialogs.internal.MDButton;
import com.afollestad.materialdialogs.internal.MDRootLayout;
import com.afollestad.materialdialogs.internal.MDTintHelper;
import com.afollestad.materialdialogs.util.DialogUtils;
import me.zhanghai.android.materialprogressbar.HorizontalProgressDrawable;
import me.zhanghai.android.materialprogressbar.IndeterminateCircularProgressDrawable;
import me.zhanghai.android.materialprogressbar.IndeterminateHorizontalProgressDrawable;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Used by MaterialDialog while initializing the dialog. Offloads some of the code to make the main
 * class cleaner and easier to read/maintain.
 *
 * @author Aidan Follestad (afollestad)
 */
class DialogInit {

    static void updateActionButtonContrast(MaterialDialog dialog) {
        MaterialDialog.Builder builder = dialog.builder;
        dialog.positiveButton.setContrastBackground(builder.positiveColorAutoContrast ? builder.backgroundColor : 0);
        dialog.negativeButton.setContrastBackground(builder.negativeColorAutoContrast ? builder.backgroundColor : 0);
        dialog.neutralButton.setContrastBackground(builder.neutralColorAutoContrast ? builder.backgroundColor : 0);
    }

    /** Colors the action buttons which were given no color of their own. */
    static void updateDefaultActionColors(MaterialDialog dialog) {
        MaterialDialog.Builder builder = dialog.builder;
        int count = 0;
        for (DialogAction action : DialogAction.values()) {
            MDButton button = dialog.getActionButton(action);
            if (button.getVisibility() == View.VISIBLE && button.length() > 0) {
                count++;
            }
        }
        for (DialogAction action : DialogAction.values()) {
            if (takesDefaultColor(action, builder.positiveColorSet, builder.neutralColorSet, builder.negativeColorSet)) {
                updateDefaultActionColor(dialog, action, count);
            }
        }
    }

    /** Whether an action button was given no color of its own, so that it takes the default one. */
    static boolean takesDefaultColor(
            DialogAction which, boolean positiveColorSet, boolean neutralColorSet, boolean negativeColorSet) {
        switch (which) {
            case POSITIVE:
                return !positiveColorSet;
            case NEUTRAL:
                return !neutralColorSet;
            default:
                return !negativeColorSet;
        }
    }

    private static void updateDefaultActionColor(MaterialDialog dialog, DialogAction which, int count) {
        MaterialDialog.Builder builder = dialog.builder;
        MDButton button = dialog.getActionButton(which);
        DefaultActionColorProvider provider = MaterialDialog.defaultActionColorProvider;
        ColorStateList color = provider == null
                ? null : provider.getDefaultActionColor(builder, which, button.getText(), count);
        if (color == null) {
            color = which == DialogAction.POSITIVE ? builder.positiveColor
                    : which == DialogAction.NEUTRAL ? builder.neutralColor : builder.negativeColor;
        }
        button.setDefaultTextColor(color);
    }

    /** The background of a dialog whose builder is given none, as {@link #init} resolves it. */
    @ColorInt
    static int getDefaultBackgroundColor(@NonNull Context context) {
        boolean darkTheme = DialogUtils.resolveBoolean(
                context, R.attr.md_dark_theme, !DialogUtils.isColorDark(DialogUtils.resolveColor(context, android.R.attr.textColorPrimary)));
        Context themed = new ContextThemeWrapper(context, darkTheme ? R.style.MD_Dark : R.style.MD_Light);
        return DialogUtils.resolveColor(
                context, R.attr.md_background_color, DialogUtils.resolveColor(themed, android.R.attr.colorBackgroundFloating));
    }

    /** Resolves the colors that depend on the background of the dialog: those of the code, then the default ones. */
    private static void resolveWidgetColors(MaterialDialog dialog) {
        MaterialDialog.Builder builder = dialog.builder;
        int background = builder.backgroundColor;
        if (builder.widgetColorFactory != null) {
            builder.widgetColorStateList = builder.widgetColorFactory.create(background);
            builder.widgetColor = builder.widgetColorStateList.getDefaultColor();
        }
        if (builder.choiceWidgetColorFactory != null) {
            builder.choiceWidgetColor = builder.choiceWidgetColorFactory.create(background);
        }
        DefaultWidgetColorProvider provider = MaterialDialog.defaultWidgetColorProvider;
        if (provider == null) {
            return;
        }
        Integer widgetColor = builder.widgetColorSet ? null : provider.getDefaultWidgetColor(builder, background);
        if (widgetColor != null) {
            builder.widgetColor = widgetColor;
            dialog.takesDefaultWidgetColor = true;
        }
        Integer linkColor = builder.linkColorSet ? null : provider.getDefaultLinkColor(builder, background);
        if (linkColor != null) {
            builder.linkColor = DialogUtils.getActionTextStateList(builder.context, linkColor);
        }
        if (dialog.themeDelegate == null) {
            provider.onDialogBackground(builder, dialog.view, background);
        }
    }

    @StyleRes
    static int getTheme(@NonNull MaterialDialog.Builder builder) {
        boolean darkTheme = builder.themeSet
                ? builder.theme == Theme.DARK
                : DialogUtils.resolveBoolean(
                        builder.context, R.attr.md_dark_theme, builder.theme == Theme.DARK);
        builder.theme = darkTheme ? Theme.DARK : Theme.LIGHT;
        return darkTheme ? R.style.MD_Dark : R.style.MD_Light;
    }

    @LayoutRes
    static int getInflateLayout(MaterialDialog.Builder builder) {
        if (builder.customView != null) {
            return R.layout.md_dialog_custom;
        } else if (builder.items != null || builder.adapter != null) {
            if (builder.checkBoxPrompt != null) {
                return R.layout.md_dialog_list_check;
            }
            return R.layout.md_dialog_list;
        } else if (builder.progress > -2) {
            return R.layout.md_dialog_progress;
        } else if (builder.indeterminateProgress) {
            if (builder.indeterminateIsHorizontalProgress) {
                return R.layout.md_dialog_progress_indeterminate_horizontal;
            }
            return R.layout.md_dialog_progress_indeterminate;
        } else if (builder.inputCallback != null) {
            if (builder.checkBoxPrompt != null) {
                return R.layout.md_dialog_input_check;
            }
            return R.layout.md_dialog_input;
        } else if (builder.checkBoxPrompt != null) {
            return R.layout.md_dialog_basic_check;
        } else {
            return R.layout.md_dialog_basic;
        }
    }

    @SuppressWarnings("ConstantConditions")
    @UiThread
    static void init(final MaterialDialog dialog) {
        final MaterialDialog.Builder builder = dialog.builder;

        // Set cancelable flag and dialog background color
        dialog.setCancelable(builder.cancelable);
        dialog.setCanceledOnTouchOutside(builder.canceledOnTouchOutside);
        if (builder.backgroundColor == 0) {
            builder.backgroundColor =
                    DialogUtils.resolveColor(
                            builder.context,
                            R.attr.md_background_color,
                            DialogUtils.resolveColor(dialog.getContext(), android.R.attr.colorBackgroundFloating));
        }
        if (builder.backgroundColor != 0) {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setCornerRadius(
                    builder.context.getResources().getDimension(R.dimen.md_bg_corner_radius));
            drawable.setColor(builder.backgroundColor);
            dialog.getWindow().setBackgroundDrawable(drawable);
        }

        // Retrieve color theme attributes
        if (!builder.positiveColorSet) {
            builder.positiveColor =
                    DialogUtils.resolveActionTextColorStateList(
                            builder.context, R.attr.md_positive_color, builder.positiveColor);
        }
        if (!builder.neutralColorSet) {
            builder.neutralColor =
                    DialogUtils.resolveActionTextColorStateList(
                            builder.context, R.attr.md_neutral_color, builder.neutralColor);
        }
        if (!builder.negativeColorSet) {
            builder.negativeColor =
                    DialogUtils.resolveActionTextColorStateList(
                            builder.context, R.attr.md_negative_color, builder.negativeColor);
        }
        if (!builder.widgetColorSet) {
            builder.widgetColor =
                    DialogUtils.resolveColor(builder.context, R.attr.md_widget_color, builder.widgetColor);
        }
        resolveWidgetColors(dialog);

        // Retrieve default title/content colors
        if (!builder.titleColorSet) {
            final int titleColorFallback =
                    DialogUtils.resolveColor(dialog.getContext(), android.R.attr.textColorPrimary);
            builder.titleColor =
                    DialogUtils.resolveColor(builder.context, R.attr.md_title_color, titleColorFallback);
        }
        if (!builder.contentColorSet) {
            final int contentColorFallback =
                    DialogUtils.resolveColor(dialog.getContext(), android.R.attr.textColorSecondary);
            builder.contentColor =
                    DialogUtils.resolveColor(builder.context, R.attr.md_content_color, contentColorFallback);
        }
        if (!builder.itemColorSet) {
            builder.itemColor =
                    DialogUtils.resolveColor(builder.context, R.attr.md_item_color, builder.contentColor);
        }

        // Retrieve references to views
        dialog.title = dialog.view.findViewById(R.id.md_title);
        dialog.icon = dialog.view.findViewById(R.id.md_icon);
        dialog.titleFrame = dialog.view.findViewById(R.id.md_titleFrame);
        dialog.optionsView = dialog.view.findViewById(R.id.md_options);
        dialog.content = dialog.view.findViewById(R.id.md_content);
        dialog.recyclerView = dialog.view.findViewById(R.id.md_contentRecyclerView);
        dialog.checkBoxPrompt = dialog.view.findViewById(R.id.md_promptCheckbox);

        // Button views initially used by checkIfStackingNeeded()
        dialog.positiveButton = dialog.view.findViewById(R.id.md_buttonDefaultPositive);
        dialog.neutralButton = dialog.view.findViewById(R.id.md_buttonDefaultNeutral);
        dialog.negativeButton = dialog.view.findViewById(R.id.md_buttonDefaultNegative);
        updateActionButtonContrast(dialog);

        // Don't allow the submit button to not be shown for input dialogs
        if (builder.inputCallback != null && builder.positiveText == null) {
            builder.positiveText = builder.context.getText(android.R.string.ok);
        }

        // Set up the initial visibility of action buttons based on whether or not text was set
        dialog.positiveButton.setVisibility(builder.positiveText != null ? View.VISIBLE : View.GONE);
        dialog.neutralButton.setVisibility(builder.neutralText != null ? View.VISIBLE : View.GONE);
        dialog.negativeButton.setVisibility(builder.negativeText != null ? View.VISIBLE : View.GONE);

        // Set up the focus of action buttons
        dialog.positiveButton.setFocusable(true);
        dialog.neutralButton.setFocusable(true);
        dialog.negativeButton.setFocusable(true);
        if (builder.positiveFocus) {
            dialog.positiveButton.requestFocus();
        }
        if (builder.neutralFocus) {
            dialog.neutralButton.requestFocus();
        }
        if (builder.negativeFocus) {
            dialog.negativeButton.requestFocus();
        }

        // Setup icon
        if (builder.icon != null) {
            dialog.icon.setVisibility(View.VISIBLE);
            dialog.icon.setImageDrawable(builder.icon);
        } else {
            Drawable d = DialogUtils.resolveDrawable(builder.context, R.attr.md_icon);
            if (d != null) {
                dialog.icon.setVisibility(View.VISIBLE);
                dialog.icon.setImageDrawable(d);
            } else {
                dialog.icon.setVisibility(View.GONE);
            }
        }

        // Setup icon size limiting
        int maxIconSize = builder.maxIconSize;
        if (maxIconSize == -1) {
            maxIconSize = DialogUtils.resolveDimension(builder.context, R.attr.md_icon_max_size);
        }
        if (builder.limitIconToDefaultSize
            || DialogUtils.resolveBoolean(builder.context, R.attr.md_icon_limit_icon_to_default_size)) {
            maxIconSize = builder.context.getResources().getDimensionPixelSize(R.dimen.md_icon_max_size);
        }
        if (maxIconSize > -1) {
            dialog.icon.setAdjustViewBounds(true);
            dialog.icon.setMaxHeight(maxIconSize);
            dialog.icon.setMaxWidth(maxIconSize);
            dialog.icon.requestLayout();
        }

        // Setup divider color in case content scrolls
        if (!builder.dividerColorSet) {
            final int dividerFallback = DialogUtils.resolveColor(dialog.getContext(), R.attr.md_divider);
            builder.dividerColor =
                    DialogUtils.resolveColor(builder.context, R.attr.md_divider_color, dividerFallback);
        }
        dialog.view.setDividerColor(builder.dividerColor);

        // Setup title and title frame
        if (dialog.title != null) {
            dialog.setTypeface(dialog.title, builder.mediumFont);
            dialog.title.setTextColor(builder.titleColor);
            dialog.title.setGravity(builder.titleGravity.getGravityInt());
            // noinspection ResourceType
            dialog.title.setTextAlignment(builder.titleGravity.getTextAlignment());

            if (builder.title != null) {
                dialog.title.setText(builder.title);
            }
            if (builder.options != null) {
                dialog.optionsView.setVisibility(View.VISIBLE);
                dialog.optionsView.setOnClickListener(v -> {
                    var popupMenu = dialog.themeDelegate == null
                            ? new PopupMenu(builder.context, v, Gravity.END)
                            : dialog.themeDelegate.createOptionsPopupMenu(
                                    builder.context, v, Gravity.END);
                    popupMenu.getMenuInflater().inflate(R.menu.md_more_options, popupMenu.getMenu());
                    // Async information can add options while this popup is open. Its actions
                    // must keep the same indexes as the visible items until the popup closes.
                    List<MaterialDialog.OptionMenuItemSpec> options = new ArrayList<>(builder.options);
                    boolean hasCheckable = false;
                    for (int i = 0; i < options.size(); i++) {
                        MaterialDialog.OptionMenuItemSpec option = options.get(i);
                        MenuItem menuItem = popupMenu.getMenu().add(Menu.NONE, getDialogMenuOptionsItemActionIdByIndex(i), i, option.title());
                        Boolean checked = option.checked();
                        if (checked != null) {
                            menuItem.setCheckable(true).setChecked(checked);
                            hasCheckable = true;
                        }
                    }
                    popupMenu.setOnMenuItemClickListener(menuItem -> {
                        List<MaterialDialog.OptionMenuItemSpec> optionMenuItemSpecs = options;
                        for (int i = 0; i < optionMenuItemSpecs.size(); i++) {
                            MaterialDialog.OptionMenuItemSpec option = optionMenuItemSpecs.get(i);
                            int menuActionId = getDialogMenuOptionsItemActionIdByIndex(i);
                            if (menuItem.getItemId() == menuActionId) {
                                option.onClickListener().onClick(dialog);
                                return true;
                            }
                        }
                        return false;
                    });
                    if (dialog.themeDelegate != null) {
                        dialog.themeDelegate.onPrepareOptionsPopupMenu(popupMenu);
                    }
                    popupMenu.show();
                    if (hasCheckable && (builder.widgetColorSet || dialog.takesDefaultWidgetColor)) {
                        tintOptionsCheckBoxes(popupMenu, builder.widgetColor);
                    }
                });
            }
            if (builder.title == null && builder.options == null) {
                dialog.titleFrame.setVisibility(View.GONE);
            } else {
                dialog.titleFrame.setVisibility(View.VISIBLE);
            }
        }

        // Setup content
        if (dialog.content != null) {
            dialog.content.setMovementMethod(new LinkMovementMethod());
            dialog.setTypeface(dialog.content, builder.regularFont);
            dialog.content.setLineSpacing(0f, builder.contentLineSpacingMultiplier);
            if (builder.linkColor == null) {
                dialog.content.setLinkTextColor(
                        DialogUtils.resolveColor(dialog.getContext(), android.R.attr.textColorPrimary));
            } else {
                dialog.content.setLinkTextColor(builder.linkColor);
            }
            if (dialog.takesDefaultWidgetColor) {
                MDTintHelper.setSelectionTint(dialog.content, builder.widgetColor);
            }
            dialog.content.setTextColor(builder.contentColor);
            dialog.content.setGravity(builder.contentGravity.getGravityInt());
            // noinspection ResourceType
            dialog.content.setTextAlignment(builder.contentGravity.getTextAlignment());

            if (builder.content != null) {
                dialog.content.setText(builder.content);
                dialog.content.setVisibility(View.VISIBLE);
            } else {
                dialog.content.setVisibility(View.GONE);
            }
        }

        // Setup prompt checkbox
        if (dialog.checkBoxPrompt != null) {
            dialog.checkBoxPrompt.setText(builder.checkBoxPrompt);
            dialog.checkBoxPrompt.setChecked(builder.checkBoxPromptInitiallyChecked);
            dialog.checkBoxPrompt.setOnCheckedChangeListener(builder.checkBoxPromptListener);
            dialog.setTypeface(dialog.checkBoxPrompt, builder.regularFont);
            dialog.checkBoxPrompt.setTextColor(builder.contentColor);
            if (builder.widgetColorStateList != null) {
                MDTintHelper.setTint(dialog.checkBoxPrompt, builder.widgetColorStateList);
            } else {
                MDTintHelper.setTint(dialog.checkBoxPrompt, builder.widgetColor);
            }
        }

        // Setup action buttons
        dialog.view.setButtonGravity(builder.buttonsGravity);
        dialog.view.setButtonStackedGravity(builder.btnStackedGravity);
        dialog.view.setStackingBehavior(builder.stackingBehavior);

        boolean textAllCaps;
        textAllCaps = DialogUtils.resolveBoolean(builder.context, android.R.attr.textAllCaps, true);

        MDButton positiveTextView = dialog.positiveButton;
        dialog.setTypeface(positiveTextView, builder.mediumFont);
        if (builder.positiveTextAllCaps != null) {
            positiveTextView.setAllCapsCompat(builder.positiveTextAllCaps);
        } else if (builder.textAllCaps != null) {
            positiveTextView.setAllCapsCompat(builder.textAllCaps);
        } else {
            positiveTextView.setAllCapsCompat(textAllCaps);
        }
        positiveTextView.setText(builder.positiveText);
        positiveTextView.setTextColor(builder.positiveColor);
        dialog.positiveButton.setStackedSelector(dialog.getButtonSelector(DialogAction.POSITIVE, true));
        dialog.positiveButton.setDefaultSelector(
                dialog.getButtonSelector(DialogAction.POSITIVE, false));
        dialog.positiveButton.setTag(DialogAction.POSITIVE);
        dialog.positiveButton.setOnClickListener(dialog);

        MDButton negativeTextView = dialog.negativeButton;
        dialog.setTypeface(negativeTextView, builder.mediumFont);
        if (builder.negativeTextAllCaps != null) {
            negativeTextView.setAllCapsCompat(builder.negativeTextAllCaps);
        } else if (builder.textAllCaps != null) {
            negativeTextView.setAllCapsCompat(builder.textAllCaps);
        } else {
            negativeTextView.setAllCapsCompat(textAllCaps);
        }
        negativeTextView.setText(builder.negativeText);
        negativeTextView.setTextColor(builder.negativeColor);
        dialog.negativeButton.setStackedSelector(dialog.getButtonSelector(DialogAction.NEGATIVE, true));
        dialog.negativeButton.setDefaultSelector(
                dialog.getButtonSelector(DialogAction.NEGATIVE, false));
        dialog.negativeButton.setTag(DialogAction.NEGATIVE);
        dialog.negativeButton.setOnClickListener(dialog);

        MDButton neutralTextView = dialog.neutralButton;
        dialog.setTypeface(neutralTextView, builder.mediumFont);
        if (builder.neutralTextAllCaps != null) {
            neutralTextView.setAllCapsCompat(builder.neutralTextAllCaps);
        } else if (builder.textAllCaps != null) {
            neutralTextView.setAllCapsCompat(builder.textAllCaps);
        } else {
            neutralTextView.setAllCapsCompat(textAllCaps);
        }
        neutralTextView.setText(builder.neutralText);
        neutralTextView.setTextColor(builder.neutralColor);
        dialog.neutralButton.setStackedSelector(dialog.getButtonSelector(DialogAction.NEUTRAL, true));
        dialog.neutralButton.setDefaultSelector(dialog.getButtonSelector(DialogAction.NEUTRAL, false));
        dialog.neutralButton.setTag(DialogAction.NEUTRAL);
        dialog.neutralButton.setOnClickListener(dialog);

        // The default colors depend on what the buttons show, which may change while the dialog is open.
        updateDefaultActionColors(dialog);
        for (DialogAction action : DialogAction.values()) {
            dialog.getActionButton(action).setContentListener(() -> updateDefaultActionColors(dialog));
        }

        // Setup list dialog stuff
        if (builder.listCallbackMultiChoice != null) {
            dialog.selectedIndicesList = new ArrayList<>();
        }
        if (dialog.recyclerView != null) {
            if (builder.adapter == null) {
                // Determine list type
                if (builder.listCallbackSingleChoice != null) {
                    dialog.listType = MaterialDialog.ListType.SINGLE;
                } else if (builder.listCallbackMultiChoice != null) {
                    dialog.listType = MaterialDialog.ListType.MULTI;
                    if (builder.selectedIndices != null) {
                        dialog.selectedIndicesList = new ArrayList<>(Arrays.asList(builder.selectedIndices));
                        builder.selectedIndices = null;
                    }
                } else {
                    dialog.listType = MaterialDialog.ListType.REGULAR;
                }
                builder.adapter =
                        new DefaultRvAdapter(dialog, MaterialDialog.ListType.getLayoutForType(dialog.listType));
            } else if (builder.adapter instanceof MDAdapter) {
                // Notify simple list adapter of the dialog it belongs to
                ((MDAdapter) builder.adapter).setDialog(dialog);
            }
        }

        // Setup progress dialog stuff if needed
        setupProgressDialog(dialog);

        // Setup input dialog stuff if needed
        setupInputDialog(dialog);

        // Setup custom views
        if (builder.customView != null) {
            ((MDRootLayout) dialog.view.findViewById(R.id.md_root)).noTitleNoPadding();
            FrameLayout frame = dialog.view.findViewById(R.id.md_customViewFrame);
            dialog.customViewFrame = frame;
            View innerView = builder.customView;
            if (innerView.getParent() != null) {
                ((ViewGroup) innerView.getParent()).removeView(innerView);
            }
            if (builder.wrapCustomViewInScroll) {
        /* Apply the frame padding to the content, this allows the ScrollView to draw it's
        over scroll glow without clipping */
                final Resources r = dialog.getContext().getResources();
                final int framePadding = r.getDimensionPixelSize(R.dimen.md_dialog_frame_margin);
                final ScrollView sv = new ScrollView(dialog.getContext());
                int paddingTop = r.getDimensionPixelSize(R.dimen.md_content_padding_top);
                int paddingBottom = r.getDimensionPixelSize(R.dimen.md_content_padding_bottom);
                sv.setClipToPadding(false);
                if (innerView instanceof EditText) {
                    // Setting padding to an EditText causes visual errors, set it to the parent instead
                    sv.setPadding(framePadding, paddingTop, framePadding, paddingBottom);
                } else {
                    // Setting padding to scroll view pushes the scroll bars out, don't do it if not necessary (like above)
                    sv.setPadding(0, paddingTop, 0, paddingBottom);
                    innerView.setPadding(framePadding, 0, framePadding, 0);
                }
                sv.addView(
                        innerView,
                        new ScrollView.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                innerView = sv;
            }
            frame.addView(
                    innerView,
                    new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // Setup user listeners
        if (builder.showListener != null) {
            dialog.setOnShowListener(builder.showListener);
        }
        if (builder.cancelListener != null) {
            dialog.setOnCancelListener(builder.cancelListener);
        }
        if (builder.dismissListener != null) {
            dialog.setOnDismissListener(builder.dismissListener);
        }
        if (builder.keyListener != null) {
            dialog.setOnKeyListener(builder.keyListener);
        }

        // Setup internal show listener
        dialog.setOnShowListenerInternal();

        // Other internal initialization
        dialog.invalidateList();
        dialog.setViewInternal(dialog.view);
        dialog.checkIfListInitScroll();

        // Min height and max width calculations
        WindowManager wm = dialog.getWindow().getWindowManager();
        Display display = wm.getDefaultDisplay();
        Point size = new Point();
        display.getSize(size);
        final int windowWidth = size.x;
        final int windowHeight = size.y;

        final int windowVerticalPadding =
                builder.context.getResources().getDimensionPixelSize(R.dimen.md_dialog_vertical_margin);
        final int windowHorizontalPadding =
                builder.context.getResources().getDimensionPixelSize(R.dimen.md_dialog_horizontal_margin);
        final int maxWidth =
                builder.context.getResources().getDimensionPixelSize(R.dimen.md_dialog_max_width);
        final int calculatedWidth = windowWidth - (windowHorizontalPadding * 2);

        dialog.view.setMaxHeight(windowHeight - windowVerticalPadding * 2);
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
        lp.copyFrom(dialog.getWindow().getAttributes());
        lp.width = Math.min(maxWidth, calculatedWidth);
        dialog.getWindow().setAttributes(lp);
    }

    private static int getDialogMenuOptionsItemActionIdByIndex(int index) {
        if (index == 0) return R.id.menu_options_item_index_0;
        if (index == 1) return R.id.menu_options_item_index_1;
        if (index == 2) return R.id.menu_options_item_index_2;
        if (index == 3) return R.id.menu_options_item_index_3;
        if (index == 4) return R.id.menu_options_item_index_4;
        if (index == 5) return R.id.menu_options_item_index_5;
        if (index == 6) return R.id.menu_options_item_index_6;
        if (index == 7) return R.id.menu_options_item_index_7;
        if (index == 8) return R.id.menu_options_item_index_8;
        if (index == 9) return R.id.menu_options_item_index_9;
        if (index < 0) throw new IllegalArgumentException("Dialog menu options item index cannot be negative: " + index);
        throw new IllegalArgumentException("Dialog menu cannot have more than 10 options");
    }

    /**
     * Tints the check boxes of checkable option items with the dialog widget color. The popup
     * builds its rows lazily, so rows added after the first layout are tinted as they attach.
     * <p>
     * zh-CN: 使用对话框 widget 颜色为可勾选选项的复选框着色. 弹出菜单延迟创建行视图, 因此后续加入的行在添加时着色.
     */
    @SuppressLint({"RestrictedApi", "DiscouragedPrivateApi"})
    private static void tintOptionsCheckBoxes(@NonNull PopupMenu popupMenu, @ColorInt int color) {
        ListView listView;
        try {
            Field field = PopupMenu.class.getDeclaredField("mPopup");
            field.setAccessible(true);
            Object helper = field.get(popupMenu);
            if (!(helper instanceof MenuPopupHelper)) return;
            Object popup = MenuPopupHelper.class.getMethod("getPopup").invoke(helper);
            if (!(popup instanceof ShowableListMenu)) return;
            listView = ((ShowableListMenu) popup).getListView();
        } catch (Throwable ignored) {
            return;
        }
        if (listView == null) return;
        for (int i = 0; i < listView.getChildCount(); i++) {
            tintCheckBoxes(listView.getChildAt(i), color);
        }
        listView.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
            @Override
            public void onChildViewAdded(View parent, View child) {
                tintCheckBoxes(child, color);
            }

            @Override
            public void onChildViewRemoved(View parent, View child) {
                /* Nothing to do. */
            }
        });
    }

    private static void tintCheckBoxes(@Nullable View view, @ColorInt int color) {
        if (view instanceof CheckBox) {
            MDTintHelper.setTint((CheckBox) view, color);
        } else if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                tintCheckBoxes(group.getChildAt(i), color);
            }
        }
    }

    private static void fixCanvasScalingWhenHardwareAccelerated(ProgressBar pb) {
    }

    private static void setupProgressDialog(final MaterialDialog dialog) {
        final MaterialDialog.Builder builder = dialog.builder;
        if (builder.indeterminateProgress || builder.progress > -2) {
            dialog.progressBar = dialog.view.findViewById(android.R.id.progress);
            if (dialog.progressBar == null) {
                return;
            }

            if (builder.indeterminateProgress) {
                if (builder.indeterminateIsHorizontalProgress) {
                    IndeterminateHorizontalProgressDrawable d =
                            new IndeterminateHorizontalProgressDrawable(builder.getContext());
                    d.setTint(builder.widgetColor);
                    dialog.progressBar.setProgressDrawable(d);
                    dialog.progressBar.setIndeterminateDrawable(d);
                } else {
                    IndeterminateCircularProgressDrawable d =
                            new IndeterminateCircularProgressDrawable(builder.getContext());
                    d.setTint(builder.widgetColor);
                    dialog.progressBar.setProgressDrawable(d);
                    dialog.progressBar.setIndeterminateDrawable(d);
                }
            } else {
                HorizontalProgressDrawable d = new HorizontalProgressDrawable(builder.getContext());
                d.setTint(builder.widgetColor);
                dialog.progressBar.setProgressDrawable(d);
                dialog.progressBar.setIndeterminateDrawable(d);
            }

            if (!builder.indeterminateProgress || builder.indeterminateIsHorizontalProgress) {
                dialog.progressBar.setIndeterminate(
                        builder.indeterminateProgress && builder.indeterminateIsHorizontalProgress);
                dialog.progressBar.setProgress(0);
                dialog.progressBar.setMax(builder.progressMax);
                dialog.progressLabel = dialog.view.findViewById(R.id.md_label);
                if (dialog.progressLabel != null) {
                    dialog.progressLabel.setTextColor(builder.contentColor);
                    dialog.setTypeface(dialog.progressLabel, builder.mediumFont);
                    dialog.progressLabel.setText(builder.progressPercentFormat.format(0));
                }
                dialog.progressMinMax = dialog.view.findViewById(R.id.md_minMax);
                if (dialog.progressMinMax != null) {
                    dialog.progressMinMax.setTextColor(builder.contentColor);
                    dialog.setTypeface(dialog.progressMinMax, builder.regularFont);

                    if (builder.showMinMax) {
                        dialog.progressMinMax.setVisibility(View.VISIBLE);
                        dialog.progressMinMax.setText(
                                String.format(builder.progressNumberFormat, 0, builder.progressMax));
                        ViewGroup.MarginLayoutParams lp =
                                (ViewGroup.MarginLayoutParams) dialog.progressBar.getLayoutParams();
                        lp.leftMargin = 0;
                        lp.rightMargin = 0;
                    } else {
                        dialog.progressMinMax.setVisibility(View.GONE);
                    }
                } else {
                    builder.showMinMax = false;
                }
            }
        }

        if (dialog.progressBar != null) {
            fixCanvasScalingWhenHardwareAccelerated(dialog.progressBar);
        }
    }

    private static void setupInputDialog(final MaterialDialog dialog) {
        final MaterialDialog.Builder builder = dialog.builder;
        dialog.input = dialog.view.findViewById(android.R.id.input);
        if (dialog.input == null) {
            return;
        }
        dialog.setTypeface(dialog.input, builder.regularFont);
        if (builder.inputPrefill != null) {
            dialog.input.setText(builder.inputPrefill);
        }
        dialog.setInternalInputCallback();
        dialog.input.setHint(builder.inputHint);
        dialog.input.setSingleLine();
        dialog.input.setTextColor(builder.contentColor);
        dialog.input.setHintTextColor(DialogUtils.adjustAlpha(builder.contentColor, 0.3f));

        int widgetColor = dialog.builder.widgetColor;

        MDTintHelper.setCursorAndHandleTint(dialog.input, widgetColor);
        if (dialog.takesDefaultWidgetColor) {
            MDTintHelper.setSelectionTint(dialog.input, widgetColor);
        }
        MDTintHelper.setTint(dialog.input, widgetColor);

        if (builder.inputType != -1) {
            dialog.input.setInputType(builder.inputType);
            if (builder.inputType != InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                && (builder.inputType & InputType.TYPE_TEXT_VARIATION_PASSWORD)
                   == InputType.TYPE_TEXT_VARIATION_PASSWORD) {
                // If the flags contain TYPE_TEXT_VARIATION_PASSWORD, apply the password transformation method automatically
                dialog.input.setTransformationMethod(PasswordTransformationMethod.getInstance());
            }
        }

        dialog.inputMinMax = dialog.view.findViewById(R.id.md_minMax);
        if (builder.inputMinLength > 0 || builder.inputMaxLength > -1) {
            dialog.invalidateInputMinMaxIndicator(
                    dialog.input.getText().toString().length(), !builder.inputAllowEmpty);
        } else {
            dialog.inputMinMax.setVisibility(View.GONE);
            dialog.inputMinMax = null;
        }
    }
}
