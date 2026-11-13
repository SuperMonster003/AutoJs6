package org.autojs.autojs.core.image.capture;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.autojs.autojs.core.image.ImageWrapper;
import org.autojs.autojs.runtime.api.ScreenMetrics;
import org.autojs.autojs.runtime.exception.ScriptInterruptedException;
import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;

import java.text.MessageFormat;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Created by Stardust on May 17, 2017.
 * Modified by SuperMonster003 as of Jan 11, 2026.
 */
// @Reference to Auto.js Pro 9.3.11 by SuperMonster003 on Dec 19, 2023.
public class ScreenCapturer {

    private static final String TAG = ScreenCapturer.class.getSimpleName();

    private static final Pattern PATTERN_BUFFER_FORMAT_EXCEPTION = Pattern.compile("buffer format ([0-9a-zA-Z]+) doesn't match");

    // Reduce total wait budget and use shorter waits to fail fast on abandoned BufferQueue.
    // zh-CN: 降低总等待预算并使用更短的等待粒度, 以在 BufferQueue 已被 abandoned 等场景下更快失败.
    private static final long CAPTURE_TOTAL_TIMEOUT_MS = 1200;

    // Use smaller wait slices for faster convergence.
    // zh-CN: 使用更小的等待切片以更快收敛.
    private static final long IMAGE_AVAILABLE_WAIT_SLICE_MS = 60;

    // A still screen composes no new frame. Past this wait without one, refresh the display once so that it composes
    // the current content, instead of spending the whole budget.
    // zh-CN: 静止画面不会合成新帧. 等待超过此时长仍无新帧时, 刷新一次 display 使其合成当前内容, 而不是耗尽全部预算.
    private static final long EARLY_HEALING_AT_MS = 250;

    // A self-healing refresh gives a still screen a frame within tens of milliseconds. A capture that gets no image callback at all
    // in its whole budget although it healed, while the default display is on, means that the virtual display gets no content any
    // more: some systems (HyperOS on Android 15) silently stop it, for good and without MediaProjection.Callback.onStop, when a screen
    // mirroring or recording display is created or removed after it (scrcpy starting, quitting, or recreating its display at a turn).
    // After this many such captures in a row the capturer stops the projection itself, as the system does with onStop, so that the
    // participants request screen capture again instead of waiting about 10 s per capture for a stale frame
    // (docs/screen-capture/ROADMAP.md P5.0, appendix B Q13).
    // zh-CN: 自愈刷新能让静止画面在几十毫秒内出帧. 截图在整个预算内做过自愈却没有收到任何图像回调, 且默认显示处于亮屏状态时, 说明虚拟显示已不再获得内容:
    // 部分系统 (Android 15 的 HyperOS) 在其后有投屏或录屏显示建立或销毁时 (scrcpy 启动, 退出, 或转屏时重建其显示) 会静默且永久地停止它, 不发
    // MediaProjection.Callback.onStop. 连续出现此数目的此类截图后, 采集器像系统发出 onStop 时一样自行停止投影, 使参与者重新申请屏幕捕获,
    // 而不是每次截图等待约 10 秒后拿到旧帧 (docs/screen-capture/ROADMAP.md P5.0, 附录 B Q13).
    private static final int FRAMELESS_CAPTURES_TO_STOP = 2;

    // Use a dedicated thread for ImageReader callbacks to avoid deadlock when capture() blocks. Null when the callbacks run on the
    // looper of a shared screen capture session (ScreenCaptureSession), which quits it itself.
    // zh-CN: 使用独立线程处理 ImageReader 回调, 避免 capture() 阻塞时与回调线程相同导致的 "自锁式等待".
    // 回调运行在共享屏幕捕获会话 (ScreenCaptureSession) 的 Looper 上时为 null, 由会话自己结束该线程.
    @Nullable
    private final HandlerThread mImageCallbackThread;
    private final Handler mImageCallbackHandler;

    // Listen to display changes even when AutoJs6 is in background (no foreground Activity).
    // zh-CN: 即使 AutoJs6 在后台 (无前台 Activity), 也通过 DisplayListener 监听显示变化, 避免配置事件丢失.
    private final DisplayManager mDisplayManager;
    private final DisplayManager.DisplayListener mDisplayListener;

    public static final int ORIENTATION_AUTO = Configuration.ORIENTATION_UNDEFINED; // 0
    public static final int ORIENTATION_LANDSCAPE = Configuration.ORIENTATION_LANDSCAPE; // 1
    public static final int ORIENTATION_PORTRAIT = Configuration.ORIENTATION_PORTRAIT; // 2
    public static final int ORIENTATION_NONE = -1;

    private volatile Image mUnderUsingImage;
    private final int mScreenDensity;
    private final Handler mHandler;
    private final int mOrientation;
    private final Object mImageAvailableLock = new Object();
    // Held by whoever reads a captured frame (a shared session copies it into an ImageWrapper under this lock); release() takes it
    // before closing the display, the reader and the frame, so that a stop of the projection cannot free a buffer that is being
    // copied (a SIGSEGV in memcpy before, docs/screen-capture/ROADMAP.md P1).
    // zh-CN: 读取所截帧的一方持有此锁 (共享会话在此锁内把帧复制进 ImageWrapper); release() 在关闭显示, ImageReader 与帧之前获取它,
    // 因此投影停止时不会释放正在被复制的缓冲区 (以前会在 memcpy 中 SIGSEGV, docs/screen-capture/ROADMAP.md P1).
    private final Object mFrameLock;
    private final Options mOptions;
    private volatile ImageReader mImageReader;
    private MediaProjection mMediaProjection;
    private VirtualDisplay mVirtualDisplay;
    private volatile boolean mRecordingSurface;
    private Surface mRecordingInput;
    private OnScreenCaptureAvailableListener mOnScreenCaptureAvailableListener;
    private int mDetectedOrientation;
    private int mAppliedOrientation = ORIENTATION_AUTO;
    private int mPixelFormat = PixelFormat.RGBA_8888;
    private volatile boolean mImageAvailable = false;
    private volatile boolean mShouldRefreshVirtualDisplayOnNextCapture = false;
    private volatile boolean mReleased = false;
    private boolean mDisplayListenerRegistered = false;
    private boolean mEventBusRegistered = false;
    private Runnable mOnMediaProjectionStopListener;
    // Image callbacks of any reader of this capturer, and captures in a row that got none after healing (FRAMELESS_CAPTURES_TO_STOP).
    // zh-CN: 本采集器任一 ImageReader 的图像回调次数, 以及自愈后仍未收到回调的连续截图次数 (FRAMELESS_CAPTURES_TO_STOP).
    private final AtomicLong mImageCallbacks = new AtomicLong();
    private final AtomicInteger mFramelessCaptures = new AtomicInteger();
    private volatile boolean mStoppedForNoFrames = false;

    private final MediaProjection.Callback mMediaProjectionCallback = new MediaProjection.Callback() {
        @Override
        public void onStop() {
            handleMediaProjectionStop();
        }
    };

    public ScreenCapturer(Context context, Intent data, Options options, Handler handler) {
        this(context, data, options, handler, null, null);
    }

    /**
     * With a [callbackLooper], the ImageReader and display callbacks run on that looper instead of a thread of this capturer: a shared
     * screen capture session passes its own thread for them and for the projection callback ([handler]), and quits it after
     * {@link #release()} (docs/screen-capture/ROADMAP.md T1). [frameLock] is the lock under which the owner reads captured frames
     * (see {@link #mFrameLock}); null gives the capturer a lock of its own.
     * zh-CN: 给出 [callbackLooper] 时, ImageReader 与显示回调运行在该 Looper 上, 而不是本采集器自己的线程: 共享屏幕捕获会话把自己的线程传给这些回调与
     * 投影回调 ([handler]), 并在 {@link #release()} 之后结束该线程 (docs/screen-capture/ROADMAP.md T1). [frameLock] 是持有者读取所截帧时使用的锁
     * (见 {@link #mFrameLock}); 为 null 时采集器使用自己的锁.
     */
    public ScreenCapturer(Context context, Intent data, Options options, Handler handler, @Nullable Looper callbackLooper, @Nullable Object frameLock) {
        mFrameLock = frameLock != null ? frameLock : new Object();
        mOptions = options;
        mHandler = handler;
        mScreenDensity = options.density;
        mOrientation = options.orientation;

        if (callbackLooper == null) {
            mImageCallbackThread = new HandlerThread("ScreenCapturer-ImageReader");
            mImageCallbackThread.start();
            mImageCallbackHandler = new Handler(mImageCallbackThread.getLooper());
        } else {
            mImageCallbackThread = null;
            mImageCallbackHandler = new Handler(callbackLooper);
        }

        mDisplayManager = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);

        mDisplayListener = new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {
                /* Ignored. */
            }

            @Override
            public void onDisplayRemoved(int displayId) {
                /* Ignored. */
            }

            @Override
            public void onDisplayChanged(int displayId) {
                // Only care about DEFAULT_DISPLAY.
                // zh-CN: 只关心 DEFAULT_DISPLAY.
                if (displayId != Display.DEFAULT_DISPLAY) return;
                if (mOrientation != ORIENTATION_AUTO) return;

                // Mark refresh for next capture to survive background state.
                // zh-CN: 标记下一次 capture 刷新, 用于后台状态下避免错过配置变化事件.
                refreshDetectedOrientation();
                if (mOptions.isAsync) {
                    mHandler.post(() -> refreshVirtualDisplay(mDetectedOrientation, false));
                } else {
                    mShouldRefreshVirtualDisplayOnNextCapture = true;
                }
            }
        };

        try {
            // Register on a non-blocking handler.
            // zh-CN: 使用不易被阻塞的 handler 注册监听.
            mDisplayManager.registerDisplayListener(mDisplayListener, mImageCallbackHandler);
            mDisplayListenerRegistered = true;

            mMediaProjection = ((MediaProjectionManager) context.getSystemService(Context.MEDIA_PROJECTION_SERVICE))
                    .getMediaProjection(Activity.RESULT_OK, (Intent) data.clone());
            mMediaProjection.registerCallback(mMediaProjectionCallback, mHandler);

            refreshDetectedOrientation();
            refreshVirtualDisplay(mOrientation == ORIENTATION_AUTO ? mDetectedOrientation : mOrientation, true);

            EventBus.getDefault().register(this);
            mEventBusRegistered = true;
        } catch (RuntimeException | Error t) {
            release(true);
            throw t;
        }
    }

    private void refreshDetectedOrientation() {
        // Use rotation from the natural orientation of the display instead of (w/h) of a window.
        // zh-CN: 依据显示相对其自然方向的 rotation 判断方向, 而不是窗口的 (w/h).
        mDetectedOrientation = ScreenMetrics.isDisplayLandscape() ? ORIENTATION_LANDSCAPE : ORIENTATION_PORTRAIT;
    }

    private int getTargetOrientation() {
        return mOrientation == ORIENTATION_AUTO ? mDetectedOrientation : mOrientation;
    }

    private int getExpectedWidthByDetectedOrientation() {
        // Keep consistent with refreshVirtualDisplay() sizing logic.
        // zh-CN: 与 refreshVirtualDisplay() 的尺寸计算保持一致.
        return ScreenMetrics.getOrientationAwareScreenWidth(mDetectedOrientation);
    }

    private int getExpectedHeightByDetectedOrientation() {
        // Keep consistent with refreshVirtualDisplay() sizing logic.
        // zh-CN: 与 refreshVirtualDisplay() 的尺寸计算保持一致.
        return ScreenMetrics.getOrientationAwareScreenHeight(mDetectedOrientation);
    }

    /**
     * The options of a capturer, which `images.getScreenCaptureOptions` answers. {@code isShared} and {@code participants} are a snapshot of the
     * shared screen capture session taken by that call (docs/screen-capture/ROADMAP.md T10, see {@link ScreenCaptureLease#options()}): whether another script,
     * execution or page uses the session too, and the number of its participants; the options a capturer is created with have false / 0.
     * zh-CN: 采集器的参数, 即 `images.getScreenCaptureOptions` 的返回值. {@code isShared} 与 {@code participants} 是该调用取得的共享屏幕捕获会话快照
     * (docs/screen-capture/ROADMAP.md T10, 见 {@link ScreenCaptureLease#options()}): 是否有其他脚本, 执行或网页也在使用该会话, 以及会话的参与者数; 创建采集器时使用的参数为 false / 0.
     */
    public record Options(int width, int height, int orientation, int density, boolean isAsync, boolean isShared, int participants) {

        public Options(int width, int height, int orientation, int density, boolean isAsync) {
            this(width, height, orientation, density, isAsync, false, 0);
        }

        @NonNull
        @Override
        public String toString() {
            return MessageFormat.format(
                    "Options'{'width={0}, height={1}, orientation={2}, density={3}, isAsync={4}, isShared={5}, participants={6}'}'",
                    width, height, orientation, density, isAsync, isShared, participants);
        }
    }

    public interface OnScreenCaptureAvailableListener {
        /**
         * Copies [image] of an asynchronous session, under the locks that keep its ImageReader open (the image is closed
         * afterwards), and answers what to run with the copy once they are released (the script callbacks), or null.
         * zh-CN: 在保持 ImageReader 不被关闭的锁内复制异步会话的 [image] (之后图像被关闭), 返回释放锁之后要运行的内容 (脚本回调), 或 null.
         */
        @Nullable
        Runnable onCaptureAvailable(Image image);
    }

    private Image acquireLatestImage(long deadlineUptimeMillis) {
        if (mReleased || mImageReader == null) {
            return null;
        }

        // Always wait for a fresh frame in sync mode.
        // zh-CN: 同步模式下每次都等待一帧新图.
        if (!mOptions.isAsync) {
            synchronized (mImageAvailableLock) {
                mImageAvailable = false;
            }
        }

        // Try several times but never exceed the given deadline.
        // zh-CN: 做有限次数重试, 但绝不超过 deadline 指定的总时间预算.
        for (int i = 0; i < 20; i++) {
            long now = SystemClock.uptimeMillis();
            if (now >= deadlineUptimeMillis) return null;

            long remain = deadlineUptimeMillis - now;
            waitForImageAvailable(Math.min(IMAGE_AVAILABLE_WAIT_SLICE_MS, remain));

            try {
                ImageReader imageReader = mImageReader;
                if (mReleased || imageReader == null) return null;
                Image img = imageReader.acquireLatestImage();
                if (img != null) return ImageWrapper.trackMediaImage(img);
            } catch (UnsupportedOperationException ex) {
                Integer pixelFormat = getPixelFormat(ex);
                if (pixelFormat != null) {
                    setPixelFormat(pixelFormat);
                    if (!mOptions.isAsync) {
                        synchronized (mImageAvailableLock) {
                            mImageAvailable = false;
                        }
                    }
                    continue;
                }
                throw ex;
            } catch (IllegalStateException ex) {
                if (mReleased) return null;
                throw ex;
            }

            // Reset and wait again.
            // zh-CN: 重置标记并继续等待下一帧.
            if (!mOptions.isAsync) {
                synchronized (mImageAvailableLock) {
                    mImageAvailable = false;
                }
            }
        }

        return null;
    }

    private void waitForImageAvailable(long timeoutMillis) {
        if (!mImageAvailable) {
            synchronized (mImageAvailableLock) {
                if (!mImageAvailable) {
                    try {
                        mImageAvailableLock.wait(timeoutMillis);
                    } catch (InterruptedException ex) {
                        throw new ScriptInterruptedException();
                    }
                }
            }
        }
    }

    @Nullable
    private Integer getPixelFormat(UnsupportedOperationException ex) {
        String message = ex.getMessage();
        if (message != null) {
            Matcher matcher = PATTERN_BUFFER_FORMAT_EXCEPTION.matcher(message);
            if (matcher.find()) {
                final String group = matcher.group(1);
                if (group != null && group.startsWith("0x")) {
                    return Integer.parseInt(group.substring(2), 16);
                }
            }
        }
        return null;
    }

    private void initVirtualDisplay(int width, int height, int screenDensity) {
        if (mReleased || mMediaProjection == null) {
            return;
        }

        refreshImageReader(width, height);
        if (mReleased || mImageReader == null) {
            return;
        }

        mVirtualDisplay = mMediaProjection.createVirtualDisplay(
                ScreenCapturer.class.getSimpleName(),
                width,
                height,
                screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                mImageReader.getSurface(),
                null,
                null
        );
    }

    private void refreshImageReader(int width, int height) {
        if (mReleased) {
            return;
        }

        if (mImageReader != null) {
            // Detach the producer before closing its consumer. Some devices otherwise keep
            // the virtual display attached to an abandoned BufferQueue after rotation.
            if (mVirtualDisplay != null) mVirtualDisplay.setSurface(null);
            mImageReader.close();
        }
        synchronized (mImageAvailableLock) {
            mImageAvailable = false;
        }
        int maxImages = mOptions.isAsync ? 1 : 3;
        mImageReader = ImageReader.newInstance(width, height, mPixelFormat, maxImages);

        // Always dispatch ImageReader callbacks on the dedicated thread.
        // zh-CN: 始终在独立线程分发 ImageReader 回调.
        setImageListener(mImageCallbackHandler);
    }

    private synchronized void refreshVirtualDisplay(int orientation, boolean isInit) {
        if (mReleased || mRecordingSurface) {
            return;
        }

        int width;
        int height;
        if (orientation == ORIENTATION_NONE) {
            width = mOptions.width;
            height = mOptions.height;
        } else {
            width = ScreenMetrics.getOrientationAwareScreenWidth(orientation);
            height = ScreenMetrics.getOrientationAwareScreenHeight(orientation);
        }

        // Reuse the same VirtualDisplay for the lifetime of this MediaProjection.
        // Android 14+ rejects creating a second VirtualDisplay on one projection.
        if (mVirtualDisplay == null) {
            if (isInit) {
                initVirtualDisplay(width, height, mScreenDensity);
                mAppliedOrientation = orientation;
            }
            return;
        }

        refreshImageReader(width, height);
        if (mReleased || mImageReader == null || mVirtualDisplay == null) {
            return;
        }
        mVirtualDisplay.resize(width, height, mScreenDensity);
        mVirtualDisplay.setSurface(mImageReader.getSurface());
        mAppliedOrientation = orientation;
    }

    private void setImageListener(Handler handler) {
        ImageReader.OnImageAvailableListener o = mOptions.isAsync
                ? new OnImageAvailableListenerAsync(this)
                : new OnImageAvailableListenerSync(this);
        mImageReader.setOnImageAvailableListener(o, handler);
    }

    public void setImageListenerAsync(ImageReader imageReader) {
        var listener = mOnScreenCaptureAvailableListener;
        if (listener == null) return;
        Runnable dispatch = null;
        // The frame is copied under the frame lock and the capturer's monitor, in the order capture() takes them: release() closes the
        // reader under the frame lock, a refresh closes it under the monitor, either of them would otherwise unmap the buffer being
        // copied (a SIGSEGV when the table ended an asynchronous session that was still producing frames on HyperOS, P5.2 / Q14).
        // The script callbacks run after both are released.
        // zh-CN: 帧在帧锁与采集器监视器之内复制, 加锁顺序与 capture() 相同: release() 在帧锁内关闭 ImageReader, 刷新在监视器内关闭它,
        // zh-CN: 否则二者都可能解除正在复制的缓冲区的映射 (HyperOS 上会话表结束仍在出帧的异步会话时 SIGSEGV, P5.2 / Q14). 脚本回调在两者释放之后运行.
        synchronized (mFrameLock) {
            synchronized (this) {
                if (mReleased || imageReader != mImageReader) return;
                try (Image img = imageReader.acquireLatestImage()) {
                    // acquireLatestImage may return null (no available frames/competition/switching).
                    // zh-CN: acquireLatestImage 可能返回 null (无可用帧/竞争/切换中).
                    if (img == null) return;
                    ImageWrapper.trackMediaImage(img);
                    dispatch = listener.onCaptureAvailable(img);
                } catch (IllegalStateException e) {
                    // Ignore the current frame if ImageReader/VirtualDisplay is switching or closed.
                    // zh-CN: 当 ImageReader/VirtualDisplay 正在切换或已关闭时可能抛出, 忽略本帧.
                    return;
                }
            }
        }
        if (dispatch != null) dispatch.run();
    }

    public void setImageListenerSync(ImageReader imageReader) {
        // Any reader counts as "the display still gets content" (FRAMELESS_CAPTURES_TO_STOP).
        // zh-CN: 任一 ImageReader 的回调都表示 "显示仍在获得内容" (FRAMELESS_CAPTURES_TO_STOP).
        mImageCallbacks.incrementAndGet();
        // Always notify for the current ImageReader.
        // zh-CN: 只要回调来自当前 ImageReader, 就直接唤醒等待线程, 避免信号丢失.
        if (imageReader != mImageReader) return;
        synchronized (mImageAvailableLock) {
            mImageAvailable = true;
            mImageAvailableLock.notifyAll();
        }
    }

    private void setPixelFormat(int pixelFormat) {
        if (mReleased || mImageReader == null || mVirtualDisplay == null) {
            return;
        }

        mPixelFormat = pixelFormat;
        refreshImageReader(mImageReader.getWidth(), mImageReader.getHeight());
        if (mImageReader != null && mVirtualDisplay != null) {
            mVirtualDisplay.setSurface(mImageReader.getSurface());
        }
    }

    @Nullable
    public Image capture() {
        if (mRecordingSurface) throw new IllegalStateException("Stop screen recording before capturing an image.");
        if (mReleased) {
            return null;
        }

        if (mOptions.isAsync) {
            throw new IllegalStateException("capture() is not available in async mode");
        }

        final long start = SystemClock.uptimeMillis();
        final long deadline = start + CAPTURE_TOTAL_TIMEOUT_MS;
        final long callbacksAtStart = mImageCallbacks.get();

        // For AUTO mode, do a best-effort self-check before acquiring the frame.
        // zh-CN: AUTO 模式下, 在取帧之前做一次尽力自检, 发现画布尺寸不匹配则主动刷新 VirtualDisplay.
        if (mOrientation == ORIENTATION_AUTO) {
            refreshDetectedOrientation();

            int expectedWidth = getExpectedWidthByDetectedOrientation();
            int expectedHeight = getExpectedHeightByDetectedOrientation();

            // ImageReader size represents the "canvas" size of VirtualDisplay.
            // zh-CN: ImageReader 尺寸代表 VirtualDisplay 的 "画布" 尺寸.
            if (mImageReader != null
                && (mImageReader.getWidth() != expectedWidth || mImageReader.getHeight() != expectedHeight)) {
                refreshVirtualDisplayTimed(mDetectedOrientation);
                mShouldRefreshVirtualDisplayOnNextCapture = false;
            }
        }

        if (mShouldRefreshVirtualDisplayOnNextCapture) {
            mShouldRefreshVirtualDisplayOnNextCapture = false;
            refreshVirtualDisplayTimed(mDetectedOrientation);
        }

        // Retry a few times to skip transitional frames after resizing/switching,
        // but respect the total timeout budget.
        // zh-CN: 在 resize/切换后重试少量次数以跳过过渡帧, 但必须遵守总超时预算.
        boolean healed = false;
        for (int i = 0; i < 5; i++) {
            long now = SystemClock.uptimeMillis();
            if (now >= deadline) break;

            // Heal early, in every orientation mode: a still screen or a bad pipeline (e.g. BufferQueue abandoned)
            // gives no frame. The first wait stops at the healing point, otherwise it would take the whole budget.
            // Refreshing reuses the VirtualDisplay: Android 14+ rejects a second one on the same projection.
            // zh-CN: 在所有方向模式下尽早自愈: 静止画面或已失效的管线 (如 BufferQueue abandoned) 都不会给出新帧.
            // 首次等待止于自愈时间点, 否则会耗尽全部预算. 刷新时复用 VirtualDisplay: Android 14+ 拒绝在同一投影上创建第二个.
            if (!healed && (now - start) >= EARLY_HEALING_AT_MS) {
                healed = true;
                refreshDetectedOrientation();
                refreshVirtualDisplayTimed(getTargetOrientation());
            }

            long waitSince = ScreenCaptureTiming.mark();
            Image acquireLatestImage = acquireLatestImage(healed ? deadline : Math.min(deadline, start + EARLY_HEALING_AT_MS));
            ScreenCaptureTiming.addWait(waitSince);
            if (acquireLatestImage == null) continue;

            if (mOrientation == ORIENTATION_AUTO) {
                int expectedWidth = getExpectedWidthByDetectedOrientation();
                int expectedHeight = getExpectedHeightByDetectedOrientation();
                if (acquireLatestImage.getWidth() != expectedWidth || acquireLatestImage.getHeight() != expectedHeight) {
                    // Drop mismatched frame and refresh display once more.
                    // zh-CN: 丢弃尺寸不匹配的帧, 并再次刷新 display.
                    acquireLatestImage.close();
                    refreshVirtualDisplayTimed(mDetectedOrientation);
                    continue;
                }
            }

            if (mUnderUsingImage != null) {
                mUnderUsingImage.close();
            }
            mUnderUsingImage = acquireLatestImage;
            mFramelessCaptures.set(0);
            return mUnderUsingImage;
        }

        // Healed and still not a single image callback while the display is on: the display may get no content any more.
        // zh-CN: 已自愈却连一次图像回调都没有, 且显示处于亮屏状态: 显示可能已不再获得内容.
        if (healed && mImageCallbacks.get() == callbacksAtStart && !mReleased && isDefaultDisplayOn()) {
            if (mFramelessCaptures.incrementAndGet() >= FRAMELESS_CAPTURES_TO_STOP) {
                stopForNoFrames();
                return null;
            }
        } else {
            mFramelessCaptures.set(0);
        }

        // If timed out, refresh the existing display once to recover from "no-frame" bad state.
        refreshDetectedOrientation();
        refreshVirtualDisplayTimed(getTargetOrientation());
        mShouldRefreshVirtualDisplayOnNextCapture = false;

        // Do not return stale cached image when no valid frame is available.
        // zh-CN: 当无法获取到有效帧时, 不要返回旧缓存帧.
        return null;
    }

    // A refresh of the display inside capture(), timed as "heal" by the segment timing (docs/screen-capture/ROADMAP.md P6.1, off by
    // default): the orientation checks, the early healing of a still screen, a dropped frame of the wrong size and the refresh after a
    // timeout.
    // zh-CN: capture() 内的显示刷新, 由分段计时记为 "heal" (docs/screen-capture/ROADMAP.md P6.1, 默认关闭): 方向检查, 静止画面的早期自愈,
    // 丢弃尺寸不符的帧, 以及超时后的刷新.
    private void refreshVirtualDisplayTimed(int orientation) {
        long since = ScreenCaptureTiming.mark();
        refreshVirtualDisplay(orientation, false);
        ScreenCaptureTiming.addHeal(since);
    }

    public Options getOptions() {
        return mOptions;
    }

    /**
     * Whether a recording surface feeds the encoder instead of the ImageReader ({@link #capture()} then refuses).
     * zh-CN: 是否由录制 Surface 代替 ImageReader 向编码器供图 (此时 {@link #capture()} 拒绝截图).
     */
    public boolean isRecording() {
        return mRecordingSurface;
    }

    /**
     * Switch the existing display to an encoder; never reuse a consent token for a second display. The surface switches below take the
     * frame lock first (then this monitor, the order of a capture), so a participant of a shared session that is reading a frame
     * finishes before the display changes, and the recording state does not change while it captures (docs/screen-capture/ROADMAP.md
     * T7, Q4). Callers must not hold the frame lock while waiting for the recording's thread.
     * zh-CN: 把现有显示切给编码器; 不为第二个显示复用授权令牌. 以下的 Surface 切换先获取帧锁 (再获取本对象监视器, 与截图的顺序相同), 因此共享会话中正在读帧的参与者
     * 先完成读取再切换显示, 截图期间录制状态也不会改变 (docs/screen-capture/ROADMAP.md T7, Q4). 调用方不得在持有帧锁时等待录制线程.
     */
    public void setRecordingSurface(Surface surface, int width, int height) {
        synchronized (mFrameLock) {
            synchronized (this) {
                if (mReleased || mVirtualDisplay == null) throw new IllegalStateException("Screen capture has stopped.");
                if (mRecordingSurface) throw new IllegalStateException("Screen recording is already active.");
                mRecordingSurface = true;
                mRecordingInput = surface;
                mVirtualDisplay.setSurface(null);
                mVirtualDisplay.resize(width, height, mScreenDensity);
                mVirtualDisplay.setSurface(surface);
            }
        }
    }

    public void restoreCaptureSurface() {
        synchronized (mFrameLock) {
            synchronized (this) {
                if (!mRecordingSurface) return;
                mRecordingSurface = false;
                mRecordingInput = null;
                if (mReleased) return;
                refreshDetectedOrientation();
                refreshVirtualDisplay(getTargetOrientation(), false);
                mShouldRefreshVirtualDisplayOnNextCapture = false;
            }
        }
    }

    public void detachRecordingSurface() {
        synchronized (mFrameLock) {
            synchronized (this) {
                if (mRecordingSurface && mVirtualDisplay != null) mVirtualDisplay.setSurface(null);
            }
        }
    }

    public android.graphics.Point getCaptureDimensions() {
        if (mOrientation == ORIENTATION_NONE) return new android.graphics.Point(mOptions.width, mOptions.height);
        int orientation = mOrientation;
        if (orientation == ORIENTATION_AUTO) {
            orientation = ScreenMetrics.isDisplayLandscape() ? ORIENTATION_LANDSCAPE : ORIENTATION_PORTRAIT;
        }
        return new android.graphics.Point(ScreenMetrics.getOrientationAwareScreenWidth(orientation), ScreenMetrics.getOrientationAwareScreenHeight(orientation));
    }

    public void replaceRecordingSurface(Surface surface, int width, int height) {
        synchronized (mFrameLock) {
            synchronized (this) {
                if (mReleased || !mRecordingSurface || mVirtualDisplay == null) throw new IllegalStateException("Recording display is unavailable.");
                // A fresh consumer avoids OEM pipelines retaining stale buffer geometry across rotation.
                mVirtualDisplay.setSurface(null);
                mVirtualDisplay.resize(width, height, mScreenDensity);
                mRecordingInput = surface;
                mVirtualDisplay.setSurface(mRecordingInput);
            }
        }
    }

    public synchronized MediaProjection getAudioProjection() {
        if (mReleased || mMediaProjection == null) throw new IllegalStateException("Screen capture has stopped.");
        return mMediaProjection;
    }

    @Subscribe
    public void onConfigurationChanged(Configuration configuration) {
        if (mOrientation != ORIENTATION_AUTO) return;

        // Always schedule refresh for AUTO mode.
        // zh-CN: AUTO 模式下收到配置变化事件时总是安排下一次 capture 刷新.
        refreshDetectedOrientation();
        if (mOptions.isAsync) {
            mHandler.post(() -> refreshVirtualDisplay(mDetectedOrientation, false));
        } else {
            mShouldRefreshVirtualDisplayOnNextCapture = true;
        }
    }

    public void release() {
        release(true);
    }

    public boolean isReleased() {
        return mReleased;
    }

    public void setOnMediaProjectionStopListener(@Nullable Runnable listener) {
        mOnMediaProjectionStopListener = listener;
    }

    private void handleMediaProjectionStop() {
        if (!release(false)) {
            return;
        }

        Runnable listener = mOnMediaProjectionStopListener;
        if (listener != null) {
            listener.run();
        }
    }

    /**
     * Whether this capturer stopped the projection itself because its display got no content any more (FRAMELESS_CAPTURES_TO_STOP),
     * rather than the system or a release.
     * zh-CN: 本采集器是否因其显示不再获得内容而自行停止了投影 (FRAMELESS_CAPTURES_TO_STOP), 而不是被系统停止或被释放.
     */
    public boolean isStoppedForNoFrames() {
        return mStoppedForNoFrames;
    }

    private boolean isDefaultDisplayOn() {
        try {
            Display display = mDisplayManager.getDisplay(Display.DEFAULT_DISPLAY);
            return display != null && display.getState() == Display.STATE_ON;
        } catch (RuntimeException e) {
            return false;
        }
    }

    // Runs in capture(), under the frame lock of the owner: releasing here is safe (release() takes the same lock), the stop listener
    // goes to the projection's handler, where onStop arrives too, so that it never runs under the locks of a capturing participant.
    // zh-CN: 在 capture() 中, 持有者的帧锁内运行: 此处释放是安全的 (release() 获取同一把锁); 停止监听器投递到投影的 handler (onStop 也在此到达),
    // 因此不会在正在截图的参与者所持的锁内运行.
    private void stopForNoFrames() {
        Log.w(TAG, "No frame in " + FRAMELESS_CAPTURES_TO_STOP + " captures in a row although they healed while the display is on: the virtual display gets no content any more "
                   + "(a screen mirroring or recording display may have been created or removed after it), stopping the projection");
        mStoppedForNoFrames = true;
        if (!release(true)) {
            return;
        }
        Runnable listener = mOnMediaProjectionStopListener;
        if (listener != null) {
            mHandler.post(listener);
        }
    }

    /**
     * Releases everything this capturer owns, in one go and in this order: the virtual display (the producer), the
     * ImageReader (its consumer) and the last acquired image, the MediaProjection (callback, then the projection itself
     * unless the system already stopped it), the display listener, the ImageReader callback thread and the EventBus
     * subscription. Every step runs even if an earlier one throws, so a failing step cannot leave the callback thread
     * or a listener behind (roadmap H5). The screen capture foreground service is shared by all scripts and is stopped
     * by the owner of the consent request (the ScreenCaptureSession, or the Node bridge session) once no capturer uses it any more.
     * zh-CN: 一次性按以下顺序释放本采集器拥有的全部资源: 虚拟显示 (生产者), ImageReader (其消费者) 与最后取得的图像, MediaProjection
     * (先回调, 再停止投影本身, 系统已停止时除外), 显示监听器, ImageReader 回调线程与 EventBus 订阅. 即使前一步抛出异常, 后续步骤也会执行,
     * 因此失败的步骤不会遗留回调线程或监听器 (路线图 H5). 截屏前台服务由全部脚本共用, 由授权请求的持有方 (ScreenCaptureSession, 或 Node 桥接会话)
     * 在不再有采集器使用时停止.
     */
    private boolean release(boolean stopMediaProjection) {
        final MediaProjection mediaProjection;
        final VirtualDisplay virtualDisplay;
        final ImageReader imageReader;
        final Image underUsingImage;
        final boolean unregisterDisplayListener;
        final boolean unregisterEventBus;

        synchronized (this) {
            if (mReleased) {
                return false;
            }

            mReleased = true;
            mediaProjection = mMediaProjection;
            mMediaProjection = null;
            virtualDisplay = mVirtualDisplay;
            mVirtualDisplay = null;
            imageReader = mImageReader;
            mImageReader = null;
            underUsingImage = mUnderUsingImage;
            mUnderUsingImage = null;
            unregisterDisplayListener = mDisplayListenerRegistered;
            mDisplayListenerRegistered = false;
            unregisterEventBus = mEventBusRegistered;
            mEventBusRegistered = false;
        }

        // A capture in progress stops waiting within one wait slice now that mReleased is set; a frame being read is copied first.
        // zh-CN: mReleased 已设置, 进行中的截图会在一个等待切片内退出; 正在读取的帧先完成复制.
        synchronized (mFrameLock) {
            if (virtualDisplay != null) {
                releaseStep("virtual display", virtualDisplay::release);
            }
            if (imageReader != null) {
                releaseStep("image reader", imageReader::close);
            }
            if (underUsingImage != null) {
                releaseStep("image", underUsingImage::close);
            }
        }
        if (mediaProjection != null) {
            releaseStep("projection callback", () -> mediaProjection.unregisterCallback(mMediaProjectionCallback));
            if (stopMediaProjection) {
                releaseStep("media projection", mediaProjection::stop);
            }
        }
        if (unregisterDisplayListener) {
            releaseStep("display listener", () -> mDisplayManager.unregisterDisplayListener(mDisplayListener));
        }
        if (mImageCallbackThread != null) {
            releaseStep("callback thread", mImageCallbackThread::quitSafely);
        }
        if (unregisterEventBus) {
            releaseStep("event bus", () -> EventBus.getDefault().unregister(this));
        }

        return true;
    }

    private static void releaseStep(String what, Runnable step) {
        try {
            step.run();
        } catch (Throwable t) {
            Log.w(TAG, "Failed to release the " + what + " of the screen capturer", t);
        }
    }

    public void setImageCaptureCallback(OnScreenCaptureAvailableListener onScreenCaptureAvailableListener) {
        mOnScreenCaptureAvailableListener = onScreenCaptureAvailableListener;
    }

    /**
     * Last resort only: while registered, the display listener and the EventBus subscription keep an unreleased capturer
     * reachable, so this runs after a missed release only when registration itself failed. Script runtimes close their
     * lease on exit and the shared session releases its capturer with the last lease (ScreenCaptureSessions).
     * zh-CN: 仅作兜底: 登记期间显示监听器与 EventBus 订阅使未释放的采集器保持可达, 因此只有登记本身失败时漏掉的释放才会走到这里.
     * 脚本运行时在退出时关闭其租约, 共享会话随最后一个租约释放其采集器 (ScreenCaptureSessions).
     */
    @Override
    protected void finalize() throws Throwable {
        try {
            if (!mReleased) {
                Log.w(TAG, "A screen capturer was finalized without being released");
                release();
            }
        } finally {
            super.finalize();
        }
    }

}
