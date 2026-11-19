package org.autojs.autojs.ui.floating;

import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.WindowManager;

import org.autojs.autojs.ui.enhancedfloaty.FloatyService;
import org.autojs.autojs.ui.enhancedfloaty.FloatyWindow;

import org.autojs.autojs.permission.DisplayOverOtherAppsPermission;

/**
 * Created by Stardust on Sep 30, 2017.
 * Modified by SuperMonster003 as of Jun 21, 2022.
 * Modified by Claude (Opus 5.5) as of Nov 19, 2026: the floating button moved to {@link CircularMenuManager} (inrt-slim P4.2).
 * zh-CN: 悬浮按钮移至 {@link CircularMenuManager} (inrt-slim P4.2).
 */
public class FloatyWindowManger {

    public static boolean addWindow(Context context, FloatyWindow window) {
        DisplayOverOtherAppsPermission displayOverOtherAppsPermission = new DisplayOverOtherAppsPermission(context);

        context.startService(new Intent(context, FloatyService.class));
        displayOverOtherAppsPermission.requestIfNeeded();
        try {
            FloatyService.addWindow(window);
            return true;
            // SecurityException: https://github.com/hyb1996-guest/AutoJsIssueReport/issues/4781
        } catch (Exception e) {
            e.printStackTrace();
            // if (!getDisplayOverOtherAppsPerm(context).has()) {
            //     ViewUtils.showToast(context, R.string.error_no_draw_overlays_permission, true);
            // }
            return false;
        }
    }

    public static int getWindowType() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_SYSTEM_ALERT;
    }

}
