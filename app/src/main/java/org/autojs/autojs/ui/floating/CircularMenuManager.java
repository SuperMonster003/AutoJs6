package org.autojs.autojs.ui.floating;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.autojs.autojs.permission.DisplayOverOtherAppsPermission;
import org.autojs.autojs.ui.enhancedfloaty.FloatyService;
import org.autojs.autojs.util.ViewUtils;
import org.autojs.autojs6.R;

import java.lang.ref.WeakReference;

/**
 * The floating button (circular menu) of AutoJs6, split from {@link FloatyWindowManger} so that the window helpers
 * shared with packaged applications reach no floating button code (docs/inrt-slim/ROADMAP.md P4.2).
 * zh-CN: AutoJs6 的悬浮按钮 (圆形菜单), 从 {@link FloatyWindowManger} 拆出, 使打包应用共用的窗口辅助方法不引用悬浮按钮代码
 * (docs/inrt-slim/ROADMAP.md P4.2).
 * <p>
 * Created by Stardust on Sep 30, 2017.
 * Modified by SuperMonster003 as of Jun 21, 2022.
 * Split from FloatyWindowManger by Claude (Opus 5.5) on Nov 19, 2026.
 */
public class CircularMenuManager {

    private static WeakReference<CircularMenu> sCircularMenu;

    private static boolean sCircularMenuShown;

    public static boolean isCircularMenuShowing() {
        return sCircularMenuShown && isCircularMenuSetUp();
    }

    public static boolean isCircularMenuSetUp() {
        return sCircularMenu != null && sCircularMenu.get() != null;
    }

    public static void showCircularMenuIfNeeded(Context context) {
        if (!isCircularMenuShowing()) {
            showCircularMenu(context);
        }
    }

    @Nullable
    public static CircularMenu getCircularMenu() {
        if (sCircularMenu != null) {
            return sCircularMenu.get();
        }
        return null;
    }

    public static void showCircularMenu(@NonNull Context context) {
        DisplayOverOtherAppsPermission displayOverOtherAppsPermission = new DisplayOverOtherAppsPermission(context);
        if (displayOverOtherAppsPermission.has()) {
            context.startService(new Intent(context, FloatyService.class));
            setCircularMenuContext(context);
        } else {
            ViewUtils.showToast(context, R.string.error_no_display_over_other_apps_permission);
            displayOverOtherAppsPermission.config();
        }
        sCircularMenuShown = true;
    }

    public static void setCircularMenuContext(@NonNull Context context) {
        sCircularMenu = new WeakReference<>(new CircularMenu(context));
    }

    public static void hideCircularMenu() {
        hideCircularMenu(false);
    }

    public static void hideCircularMenuIfNeeded() {
        if (isCircularMenuShowing()) {
            hideCircularMenu();
        }
    }

    public static void hideCircularMenu(boolean isSaveState) {
        if (sCircularMenu != null) {
            CircularMenu menu = sCircularMenu.get();
            if (menu != null) {
                if (isSaveState) {
                    menu.closeAndSaveState(isCircularMenuShowing());
                } else {
                    menu.close();
                }
            }
        }
        clearCircularMenu();
        sCircularMenuShown = false;
    }

    public static void clearCircularMenu() {
        sCircularMenu = null;
    }

    public static void hideCircularMenuAndSaveState() {
        hideCircularMenu(true);
    }

    public static void refreshCircularMenuIfNeeded(Context context) {
        if (isCircularMenuShowing()) {
            hideCircularMenu();
            showCircularMenu(context);
        }
    }

}
