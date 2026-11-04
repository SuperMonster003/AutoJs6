package org.autojs.autojs.runtime.api;

import android.app.Dialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

import org.autojs.autojs.engine.BunAutomationFixtureActivity;

/** Keeps the fixture button visible in an inactive window beneath a small focusable dialog. */
public class EventsWindowFixtureActivity extends BunAutomationFixtureActivity {
    private Dialog dialog;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        TextView label = new TextView(this);
        label.setText("Issue 590 active window");
        label.setPadding(24, 24, 24, 24);
        dialog.setContentView(label);
        Window window = dialog.getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
        window.setGravity(Gravity.BOTTOM);
        dialog.setCanceledOnTouchOutside(false);
        dialog.show();
        window.setLayout(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT);
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        super.onDestroy();
    }
}
