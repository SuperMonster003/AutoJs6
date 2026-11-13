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

    // The wait budget, the early healing of a still screen, the end of a display that gets no content any more (appendix B Q13) and the
    // frame slot of P7 are in ScreenCaptureFrames: a self-healing refresh gives a still screen a frame within tens of milliseconds, so
    // captures in a row that get no image callback at all although they healed while the default display is on mean that the virtual
    // display gets no content any more (HyperOS on Android 15 silently stops it, for good and without MediaProjection.Callback.onStop,
    // when a screen mirroring or recording display is created or removed after it), and the capturer stops the projection itself, so
    // that the participants request screen capture again instead of getting a stale frame (docs/screen-capture/ROADMAP.md P5.0, P7).
    // zh-CN: 等待预算, 静止画面的提前自愈, 不再获得内容的显示的结束方式 (附录 B Q13) 以及 P7 的帧槽都在 ScreenCaptureFrames 中: 自愈刷新能让静止画面在几十毫秒内出帧,
    // 因此做过自愈却没有收到任何图像回调, 且默认显示亮屏的连续截图, 说明虚拟显示已不再获得内容 (Android 15 的 HyperOS 在其后有投屏或录屏显示建立或销毁时
    // 会静默且永久地停止它, 不发 MediaProjection.Callback.onStop), 采集器自行停止投影, 使参与者重新申请屏幕捕获, 而不是拿到旧帧
    // (docs/screen-capture/ROADMAP.md P5.0, P7).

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

    // The latest frame of a synchronous capturer and which frame a capture answers (docs/screen-capture/ROADMAP.md P7); guarded by
    // mFrameLock.
    // zh-CN: 同步采集器的最新一帧, 以及一次截图返回哪一帧 (docs/screen-capture/ROADMAP.md P7); 由 mFrameLock 保护.
    private final ScreenCaptureFrames<Image> mFrames = new ScreenCaptureFrames<>(new FramePipeline());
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
    // Image callbacks of any reader of this capturer (ScreenCaptureFrames.FRAMELESS_CAPTURES_TO_STOP).
    // zh-CN: 本采集器任一 ImageReader 的图像回调次数 (ScreenCaptureFrames.FRAMELESS_CAPTURES_TO_STOP).
    private final AtomicLong mImageCallbacks = new AtomicLong();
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

    /**
     * The ImageReader side of the frame slot (docs/screen-capture/ROADMAP.md P7), used under the frame lock by {@link #capture()} and
     * {@link #afterFrameRead(boolean)}. Waiting and acquiring count as "wait", refreshing as "heal" in the segment timing (P6.1).
     * zh-CN: 帧槽的 ImageReader 一侧 (docs/screen-capture/ROADMAP.md P7), 由 {@link #capture()} 与 {@link #afterFrameRead(boolean)} 在帧锁内使用.
     * 分段计时 (P6.1) 中等待与取帧计为 "wait", 刷新计为 "heal".
     */
    private final class FramePipeline implements ScreenCaptureFrames.Pipeline<Image> {

        @Override
        public long now() {
            return SystemClock.uptimeMillis();
        }

        @Override
        public long imageCallbacks() {
            return mImageCallbacks.get();
        }

        @Override
        public void clearFrameSignal() {
            synchronized (mImageAvailableLock) {
                mImageAvailable = false;
            }
        }

        @Override
        public boolean awaitFrameSignal(long untilMillis) {
            long since = ScreenCaptureTiming.mark();
            try {
                synchronized (mImageAvailableLock) {
                    while (!mImageAvailable && !mReleased) {
                        long remain = untilMillis - SystemClock.uptimeMillis();
                        if (remain <= 0) return false;
                        mImageAvailableLock.wait(remain);
                    }
                    return mImageAvailable && !mReleased;
                }
            } catch (InterruptedException ex) {
                throw new ScriptInterruptedException();
            } finally {
                ScreenCaptureTiming.addWait(since);
            }
        }

        @Nullable
        @Override
        public Image acquireLatest() {
            long since = ScreenCaptureTiming.mark();
            try {
                ImageReader imageReader = mImageReader;
                if (mReleased || imageReader == null) return null;
                Image image = imageReader.acquireLatestImage();
                return image != null ? ImageWrapper.trackMediaImage(image) : null;
            } catch (UnsupportedOperationException ex) {
                Integer pixelFormat = getPixelFormat(ex);
                if (pixelFormat == null) throw ex;
                // A new reader in the format of the display; its frames signal again.
                // zh-CN: 按显示的像素格式新建 ImageReader; 其帧会重新发出信号.
                setPixelFormat(pixelFormat);
                clearFrameSignal();
                return null;
            } catch (IllegalStateException ex) {
                if (mReleased) return null;
                throw ex;
            } finally {
                ScreenCaptureTiming.addWait(since);
            }
        }

        @Override
        public boolean fits(@NonNull Image frame) {
            if (mOrientation != ORIENTATION_AUTO) return true;
            return frame.getWidth() == getExpectedWidthByDetectedOrientation() && frame.getHeight() == getExpectedHeightByDetectedOrientation();
        }

        @Override
        public long composedAt(@NonNull Image frame) {
            // Frames of a virtual display carry the time of the monotonic clock, the clock of the uptime.
            // zh-CN: 虚拟显示的帧带有单调时钟的时间, 即 uptime 所用的时钟.
            long timestamp = frame.getTimestamp();
            return timestamp > 0 ? timestamp / 1_000_000L : -1L;
        }

        @Override
        public void close(@NonNull Image frame) {
            frame.close();
        }

        @Override
        public void refresh() {
            refreshDetectedOrientation();
            refreshVirtualDisplayTimed(getTargetOrientation());
            mShouldRefreshVirtualDisplayOnNextCapture = false;
        }

        @Override
        public int displaySignature() {
            try {
                Display display = mDisplayManager.getDisplay(Display.DEFAULT_DISPLAY);
                return display == null ? -1 : (display.getRotation() << 8) | display.getState();
            } catch (RuntimeException e) {
                return -1;
            }
        }

        @Override
        public boolean isDisplayOn() {
            return isDefaultDisplayOn();
        }

        @Override
        public float refreshRate() {
            try {
                Display display = mDisplayManager.getDisplay(Display.DEFAULT_DISPLAY);
                return display == null ? 0f : display.getRefreshRate();
            } catch (RuntimeException e) {
                return 0f;
            }
        }

        @Override
        public boolean isReleased() {
            return mReleased;
        }

        @Override
        public void stopForNoFrames() {
            ScreenCapturer.this.stopForNoFrames();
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

        // Closing the reader voids its images: the cached frame goes first, the next capture waits for a frame of the new reader (T19).
        // zh-CN: 关闭 ImageReader 会使其图像失效: 先作废缓存帧, 下一次截图等待新 ImageReader 的帧 (T19).
        mFrames.dropSlot();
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
        // Any reader counts as "the display still gets content" (ScreenCaptureFrames.FRAMELESS_CAPTURES_TO_STOP).
        // zh-CN: 任一 ImageReader 的回调都表示 "显示仍在获得内容" (ScreenCaptureFrames.FRAMELESS_CAPTURES_TO_STOP).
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

    /**
     * The frame a capture answers (docs/screen-capture/ROADMAP.md P7, see {@link ScreenCaptureFrames}): a frame queued in the reader,
     * else one that arrives within a short grace, else the latest frame (a still screen composes none); with no latest frame (the first
     * capture, or it was voided by a turn, a refresh or a recording) a new frame within the budget. Null when none came or the capturer
     * was released. Call it under the frame lock: the frame stays owned by the capturer (read it, do not close or keep it), then call
     * {@link #afterFrameRead(boolean)}.
     * zh-CN: 一次截图返回的帧 (docs/screen-capture/ROADMAP.md P7, 见 {@link ScreenCaptureFrames}): ImageReader 里已排队的帧, 否则短宽限内到来的帧,
     * 再否则最新一帧 (静止画面不合成新帧); 没有最新一帧时 (首次截图, 或因转屏, 刷新或录屏而作废) 在预算内等新帧. 没有帧或采集器已释放时返回 null.
     * 须在帧锁内调用: 帧仍归采集器所有 (读取它, 不要关闭或保留), 然后调用 {@link #afterFrameRead(boolean)}.
     */
    @Nullable
    public Image capture() {
        if (mRecordingSurface) throw new IllegalStateException("Stop screen recording before capturing an image.");
        if (mReleased) {
            return null;
        }

        if (mOptions.isAsync) {
            throw new IllegalStateException("capture() is not available in async mode");
        }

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

        // Heal early in every orientation mode, skip frames of the size before a turn and never answer a frame older than the probe
        // allows (T18): see ScreenCaptureFrames. Refreshing reuses the VirtualDisplay: Android 14+ rejects a second one on the same
        // projection.
        // zh-CN: 在所有方向模式下尽早自愈, 跳过转屏之前尺寸的帧, 绝不返回超过探活时限的旧帧 (T18): 见 ScreenCaptureFrames. 刷新时复用 VirtualDisplay:
        // Android 14+ 拒绝在同一投影上创建第二个.
        return mFrames.capture();
    }

    /**
     * Runs after the frame of {@link #capture()} has been read, under the same frame lock: {@code accepted} false (the reader refused the
     * frame) voids the cached frame, otherwise the display is probed when the frame was old (T18). No-op in asynchronous mode.
     * zh-CN: 在 {@link #capture()} 的帧读取完毕后于同一帧锁内运行: {@code accepted} 为 false (读取方拒绝了该帧) 时作废缓存帧, 否则在该帧较旧时探活显示 (T18).
     * 异步模式下不做任何事.
     */
    public void afterFrameRead(boolean accepted) {
        if (mOptions.isAsync || mReleased) return;
        mFrames.afterRead(accepted);
    }

    // A refresh of the display inside capture(), timed as "heal" by the segment timing (docs/screen-capture/ROADMAP.md P6.1, off by
    // default): the orientation checks, the early healing of a still screen, a dropped frame of the wrong size, the probe of an old
    // frame, a voided frame and the refresh after a timeout.
    // zh-CN: capture() 内的显示刷新, 由分段计时记为 "heal" (docs/screen-capture/ROADMAP.md P6.1, 默认关闭): 方向检查, 静止画面的早期自愈,
    // 丢弃尺寸不符的帧, 旧帧的探活, 缓存帧作废, 以及超时后的刷新.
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
                // The frame before the recording is void (T19); the frames during it come from the recording (T7).
                // zh-CN: 录屏之前的帧作废 (T19); 录屏期间的画面来自录制 (T7).
                mFrames.dropSlot();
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
     * Whether this capturer stopped the projection itself because its display got no content any more (ScreenCaptureFrames.FRAMELESS_CAPTURES_TO_STOP),
     * rather than the system or a release.
     * zh-CN: 本采集器是否因其显示不再获得内容而自行停止了投影 (ScreenCaptureFrames.FRAMELESS_CAPTURES_TO_STOP), 而不是被系统停止或被释放.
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
        Log.w(TAG, "No frame in " + ScreenCaptureFrames.FRAMELESS_CAPTURES_TO_STOP + " captures in a row although they healed while the display is on: the virtual display gets no content any more "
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
     * ImageReader (its consumer) and the cached frame, the MediaProjection (callback, then the projection itself
     * unless the system already stopped it), the display listener, the ImageReader callback thread and the EventBus
     * subscription. Every step runs even if an earlier one throws, so a failing step cannot leave the callback thread
     * or a listener behind (roadmap H5). The screen capture foreground service is shared by all scripts and is stopped
     * by the owner of the consent request (the ScreenCaptureSession, or the Node bridge session) once no capturer uses it any more.
     * zh-CN: 一次性按以下顺序释放本采集器拥有的全部资源: 虚拟显示 (生产者), ImageReader (其消费者) 与缓存帧, MediaProjection
     * (先回调, 再停止投影本身, 系统已停止时除外), 显示监听器, ImageReader 回调线程与 EventBus 订阅. 即使前一步抛出异常, 后续步骤也会执行,
     * 因此失败的步骤不会遗留回调线程或监听器 (路线图 H5). 截屏前台服务由全部脚本共用, 由授权请求的持有方 (ScreenCaptureSession, 或 Node 桥接会话)
     * 在不再有采集器使用时停止.
     */
    private boolean release(boolean stopMediaProjection) {
        final MediaProjection mediaProjection;
        final VirtualDisplay virtualDisplay;
        final ImageReader imageReader;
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
            unregisterDisplayListener = mDisplayListenerRegistered;
            mDisplayListenerRegistered = false;
            unregisterEventBus = mEventBusRegistered;
            mEventBusRegistered = false;
        }

        // A capture in progress stops waiting now that mReleased is set; a frame being read is copied first.
        // zh-CN: mReleased 已设置, 进行中的截图随即停止等待; 正在读取的帧先完成复制.
        synchronized (mImageAvailableLock) {
            mImageAvailableLock.notifyAll();
        }
        synchronized (mFrameLock) {
            final Image cachedFrame = mFrames.takeSlot();
            if (virtualDisplay != null) {
                releaseStep("virtual display", virtualDisplay::release);
            }
            if (imageReader != null) {
                releaseStep("image reader", imageReader::close);
            }
            if (cachedFrame != null) {
                releaseStep("image", cachedFrame::close);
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
