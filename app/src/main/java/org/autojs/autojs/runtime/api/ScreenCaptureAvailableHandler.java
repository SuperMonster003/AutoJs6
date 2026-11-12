package org.autojs.autojs.runtime.api;

import android.content.Context;
import android.media.Image;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.autojs.autojs.core.floaty.BaseResizableFloatyWindow;
import org.autojs.autojs.core.image.ImageWrapper;
import org.autojs.autojs.core.image.capture.ScreenCapturer;
import org.autojs.autojs.runtime.ScriptRuntime;

/**
 * Created by SuperMonster003 on Dec 18, 2023.
 */
// @Reference to Auto.js Pro 9.3.11 by SuperMonster003 on Dec 18, 2023.
public record ScreenCaptureAvailableHandler(ScriptRuntime scriptRuntime, Images.OnScreenCaptureAvailableListener listener) implements BaseResizableFloatyWindow.ViewSupplier, ScreenCapturer.OnScreenCaptureAvailableListener {

    @NonNull
    @Override
    public View inflate(@Nullable Context context, @Nullable ViewGroup parent) {
        return (View) this.listener;
    }

    /**
     * Copies the frame while the capturer holds its locks; the script callbacks run with the copy afterwards (docs/screen-capture/ROADMAP.md P5.2).
     * zh-CN: 在采集器持锁期间复制帧; 之后以副本运行脚本回调 (docs/screen-capture/ROADMAP.md P5.2).
     */
    @Nullable
    @Override
    public Runnable onCaptureAvailable(Image image) {
        if (image == null) return null;
        ImageWrapper copy = ImageWrapper.ofImage(scriptRuntime, image);
        return () -> listener.onCaptureAvailable(copy);
    }
}
