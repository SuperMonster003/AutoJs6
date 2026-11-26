package org.autojs.autojs.runtime.api;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import android.view.Gravity;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.autojs.autojs.AutoJs;
import org.autojs.autojs.annotation.ScriptInterface;
import org.autojs.autojs.annotation.ScriptVariable;
import org.autojs.autojs.concurrent.VolatileDispose;
import org.autojs.autojs.core.image.ImageWrapper;
import org.autojs.autojs.core.image.RhinoColorFinder;
import org.autojs.autojs.core.image.Shootable;
import org.autojs.autojs.core.image.TemplateMatching;
import org.autojs.autojs.core.image.capture.ScreenCaptureAutoRequestGate;
import org.autojs.autojs.core.image.capture.ScreenCaptureCompatibility;
import org.autojs.autojs.core.image.capture.ScreenCaptureFrames;
import org.autojs.autojs.core.image.capture.ScreenCaptureLease;
import org.autojs.autojs.core.image.capture.ScreenCaptureTiming;
import org.autojs.autojs.core.image.capture.ScreenCaptureLeaseTable;
import org.autojs.autojs.core.image.capture.ScreenCaptureMessages;
import org.autojs.autojs.core.image.capture.ScreenCaptureRequester;
import org.autojs.autojs.core.image.capture.ScreenCaptureSession;
import org.autojs.autojs.core.image.capture.ScreenCaptureSessions;
import org.autojs.autojs.core.image.capture.ScreenCapturer;
import org.autojs.autojs.core.image.capture.ScreenCapturerForegroundService;
import org.autojs.autojs.core.opencv.Mat;
import org.autojs.autojs.core.opencv.OpenCVHelper;
import org.autojs.autojs.core.pref.Language;
import org.autojs.autojs.core.pref.keys.RunningKeys;
import org.autojs.autojs.core.ui.inflater.util.Drawables;
import org.autojs.autojs.rhino.extension.AnyExtensions;
import org.autojs.autojs.pio.UncheckedIOException;
import org.autojs.autojs.runtime.ScriptRuntime;
import org.autojs.autojs.runtime.api.ImageFeatureMatching.FeatureMatchingDescriptor;
import org.autojs.autojs.runtime.exception.ScriptInterruptedException;
import org.autojs.autojs.runtime.exception.WrappedRuntimeException;
import org.autojs.autojs.runtime.resource.RuntimeResourceScope;
import org.autojs.autojs.runtime.resource.RuntimeResourceScope.Stage;
import org.autojs.autojs.script.ScriptSource;
import org.autojs.autojs.util.BitmapUtils;
import org.autojs.autojs6.R;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.opencv.android.Utils;
import org.opencv.core.Core;
import org.opencv.core.Point;
import org.opencv.core.Rect;
import org.opencv.core.Scalar;
import org.opencv.imgcodecs.Imgcodecs;
import org.opencv.imgproc.Imgproc;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileDescriptor;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static org.autojs.autojs.util.RhinoUtils.isMainThread;
import static org.autojs.autojs.util.StringUtils.str;

/**
 * Quick Reference – Image Size / Quality Helpers<br>
 * zh-CN: 快速参考 – 图像尺寸 / 质量相关辅助方法
 * <hr>
 * <b>scale</b><br>
 * Multiply both width and height of an <b>already-decoded</b> Bitmap by
 * the given scale factor(s).<br>
 * zh-CN: 在 <b>已解码</b> 的 Bitmap 上, 按照给定比例同时缩放宽高.
 * <p>
 * <b>resize</b><br>
 * Force an <b>already-decoded</b> Bitmap to the specified width/height.
 * Aspect ratio may be kept or ignored depending on the overload.<br>
 * zh-CN: 将 <b>已解码</b> Bitmap 调整为指定宽高; 可选择保持或忽略纵横比.
 * <p>
 * <b>downsample</b><br>
 * Shrink <b>before decoding</b> by setting <code>inSampleSize</code>; pixels are
 * skipped while reading, dramatically reducing memory.<br>
 * zh-CN: <b>解码前</b> 通过设置 <code>inSampleSize</code> 跳读像素, 显著降低解码分辨率与内存.
 * <p>
 * <b>compress</b><br>
 * Re-encode an existing Bitmap (or byte stream) into JPEG/PNG/WebP
 * with the given format & quality to reduce <b>disk</b> footprint.<br>
 * zh-CN: 使用指定格式与质量重新编码 Bitmap (或字节流), 以减小 <b>磁盘</b> 体积.
 * <p>
 * <b>save</b><br>
 * Convenience wrapper that internally invokes <code>compress</code> (with
 * default or user-supplied options) and then writes to storage.<br>
 * zh-CN: 便捷封装, 内部调用 <code>compress</code> (默认或自定义参数) 后写入存储.
 * <hr>
 * Created by Stardust on May 20, 2017.
 * Modified by SuperMonster003 as of Dec 1, 2021.
 */
public class Images {

    private static final String TAG = Images.class.getSimpleName();
    private static volatile boolean sOpenCvInitialized;

    // Connection and read timeout for images.load(); a stalled server must not block a script forever.
    // zh-CN: images.load() 的连接与读取超时, 避免无响应的服务器永久阻塞脚本.
    private static final int LOAD_TIMEOUT_MILLIS = 30_000;

    // Gate first captures/frames until this time: the ready time of the shared session, so only its first captures wait.
    // zh-CN: 在该时间点之前, 首次截图/异步帧回调将被延迟或丢弃, 以避开授权弹窗渐隐动画; 取共享会话的就绪时刻, 因此只有会话最初的几次截图会等待.
    private volatile long mScreenCaptureReadyUptimeMillis = 0L;

    @ScriptVariable
    public final RhinoColorFinder colorFinder;

    private final Context mContext;
    private final ScriptRuntime mScriptRuntime;
    private final Set<PngQuantBridge.CancellationToken> mActiveQuantizations =
            ConcurrentHashMap.newKeySet();
    private final ScreenMetrics mScreenMetrics;
    private volatile ScreenCapturer.OnScreenCaptureAvailableListener mOnScreenCaptureAvailableListener;
    private ImageWrapper mPreCaptureImage;
    // This script's share of the process-level screen capture session (docs/screen-capture/ROADMAP.md T2 / T4): the session is shared
    // with the other scripts and engines of the process, the lease is owned by the resource scope of this runtime (stage SCREEN_CAPTURER).
    // zh-CN: 本脚本在进程级屏幕捕获会话中的份额 (docs/screen-capture/ROADMAP.md T2 / T4): 会话与进程内其他脚本及引擎共用, 租约归本运行时的资源作用域
    // 所有 (阶段 SCREEN_CAPTURER).
    @Nullable
    private volatile ScreenCaptureLease mScreenCaptureLease;
    @Nullable
    private RuntimeResourceScope.Registration mScreenCaptureLeaseRegistration;
    // The callback of the request in flight or of the lease held: the session table holds it weakly, so it is kept here.
    // zh-CN: 进行中请求或所持租约的回调: 会话表只弱引用它, 因此在这里保留.
    @Nullable
    private LeaseCallback mScreenCaptureCallback;
    @Nullable
    private ScreenCaptureLeaseTable.Ticket mScreenCaptureTicket;
    private final List<ScriptPromiseAdapter> mScreenCaptureRequestWaiters = new ArrayList<>();
    private boolean mScreenCaptureRequestInFlight;
    private long mScreenCaptureRequestEpoch;
    // Automatic requests of captureScreen() and the like stop after one was denied or timed out (docs/issues/ROADMAP.md P23, D22).
    // zh-CN: captureScreen() 一类调用的自动申请被拒绝或超时一次后不再进行 (docs/issues/ROADMAP.md P23, D22).
    private final ScreenCaptureAutoRequestGate mScreenCaptureAutoRequestGate = new ScreenCaptureAutoRequestGate();

    public Images(Context context, ScriptRuntime scriptRuntime) {
        mContext = context;
        mScreenMetrics = scriptRuntime.getScreenMetrics();
        mScriptRuntime = scriptRuntime;
        this.colorFinder = new RhinoColorFinder(mScreenMetrics);
        ownExitSteps(scriptRuntime.resourceScope);
    }

    /**
     * Registers the exit steps of the images module (docs/memory/ROADMAP.md P4.1): pending quantizations are cancelled first,
     * the images recorded for this runtime are recycled after the script threads have ended, the screen capturer last.
     * zh-CN: 登记 images 模块的退出步骤 (docs/memory/ROADMAP.md P4.1): 最先取消进行中的量化, 脚本线程结束后回收本运行时记录的图像, 最后释放截屏.
     */
    private void ownExitSteps(RuntimeResourceScope scope) {
        scope.own(Stage.IMAGE_QUANTIZATIONS, "images.cancelPendingQuantizations", this::cancelPendingQuantizations);
        scope.own(Stage.IMAGES, "ImageWrapper.recycleAll", () -> recycleImagesOnExit(scope.getSurvivingThreads()));
        scope.own(Stage.SCREEN_CAPTURER, "images.releaseScreenCapturer", this::releaseScreenCapturer);
        scope.own(Stage.SCREEN_CAPTURE_SERVICE, "images.stopScreenCapturerForegroundService", this::stopScreenCapturerForegroundService);
    }

    /**
     * Recycles all ImageWrapper instances recorded for this runtime (never those of other running scripts), so that no thread of this
     * script can touch an image after it has been recycled (docs/memory/ROADMAP.md H20): at once if every script thread has ended,
     * otherwise on a helper thread once the threads still alive have ended.
     * zh-CN: 回收当前运行时记录的全部 ImageWrapper 实例 (不影响其他仍在运行的脚本), 使本脚本的任何线程都不会在图像回收后再访问它 (docs/memory/ROADMAP.md H20):
     * 脚本线程都已结束时立即回收, 否则在仍存活的线程结束后于辅助线程回收.
     */
    private void recycleImagesOnExit(List<Thread> aliveThreads) {
        if (aliveThreads.isEmpty()) {
            ImageWrapper.recycleAll(mScriptRuntime);
        } else {
            Threads.runAfterTermination(mScriptRuntime.getThreads().getMainThread().getName(), aliveThreads, Threads.EXIT_DEFERRED_MILLIS,
                    () -> ImageWrapper.recycleAll(mScriptRuntime));
        }
    }

    public interface OnScreenCaptureAvailableListener {
        void onCaptureAvailable(@NonNull ImageWrapper imageWrapper);
    }

    @ScriptInterface
    public static void initOpenCvIfNeeded() {
        if (sOpenCvInitialized || OpenCVHelper.isInitialized()) {
            return;
        }
        AutoJs autoJs = AutoJs.getInstance();
        Activity activity = autoJs.getAppUtils().getCurrentActivity();
        Context context = activity == null ? autoJs.getApplication() : activity;
        Log.i(TAG, "OpenCV: initializing");
        if (isMainThread()) {
            OpenCVHelper.initIfNeeded(context, Images::initSuccessfully);
        } else {
            VolatileDispose<Boolean> result = new VolatileDispose<>();
            OpenCVHelper.initIfNeeded(context, () -> {
                initSuccessfully();
                result.setAndNotify(true);
            });
            if (Boolean.FALSE.equals(result.blockedGet(60_000))) {
                throw new RuntimeException("Timed out while initializing OpenCV");
            }
        }
    }

    private static void initSuccessfully() {
        sOpenCvInitialized = true;
        Log.i(TAG, "OpenCV: initialized");
    }

    public static int pixel(ImageWrapper image, int x, int y) {
        if (image == null) {
            throw new NullPointerException(str(R.string.error_method_called_with_null_argument, "Images.pixel", "image"));
        }
        try {
            return image.pixel(x, y);
        } finally {
            shoot(image);
        }
    }

    public static ImageWrapper concat(ScriptRuntime scriptRuntime, ImageWrapper imgA, ImageWrapper imgB, int direction) {
        try {
            return concatInternal(scriptRuntime, imgA, imgB, direction);
        } finally {
            shoot(imgA, imgB);
        }
    }

    /**
     * The Auto.js 4 signature of {@code com.stardust.autojs.runtime.api.Images.concat}, which resolves to this class
     * through {@link org.autojs.autojs.rhino.StardustClassAliases} (roadmap P7.3): the runtime is taken from the
     * first image and the Auto.js 4 directions {@link Gravity#LEFT} / {@link Gravity#RIGHT} are accepted as
     * {@link Gravity#START} / {@link Gravity#END}.
     * zh-CN: Auto.js 4 的 {@code com.stardust.autojs.runtime.api.Images.concat} 签名, 该类名经
     * {@link org.autojs.autojs.rhino.StardustClassAliases} 解析到本类 (roadmap P7.3); 运行时取自第一张图片, Auto.js 4 的
     * 方向 {@link Gravity#LEFT} / {@link Gravity#RIGHT} 按 {@link Gravity#START} / {@link Gravity#END} 处理.
     */
    public static ImageWrapper concat(ImageWrapper imgA, ImageWrapper imgB, int direction) {
        int niceDirection = direction == Gravity.LEFT ? Gravity.START : direction == Gravity.RIGHT ? Gravity.END : direction;
        return concat(imgA.getScriptRuntime(), imgA, imgB, niceDirection);
    }

    private static ImageWrapper concatInternal(ScriptRuntime scriptRuntime, ImageWrapper imgA, ImageWrapper imgB, int direction) {
        if (!Arrays.asList(Gravity.START, Gravity.END, Gravity.TOP, Gravity.BOTTOM).contains(direction)) {
            throw new IllegalArgumentException(str(R.string.error_illegal_argument, "direction", direction));
        }
        int width;
        int height;
        if (direction == Gravity.START || direction == Gravity.TOP) {
            ImageWrapper tmp = imgA;
            imgA = imgB;
            imgB = tmp;
        }
        if (direction == Gravity.START || direction == Gravity.END) {
            width = imgA.getWidth() + imgB.getWidth();
            height = Math.max(imgA.getHeight(), imgB.getHeight());
        } else {
            width = Math.max(imgA.getWidth(), imgB.getWidth());
            height = imgA.getHeight() + imgB.getHeight();
        }
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        Paint paint = new Paint();
        if (direction == Gravity.START || direction == Gravity.END) {
            canvas.drawBitmap(imgA.getBitmap(), 0, (float) (height - imgA.getHeight()) / 2, paint);
            canvas.drawBitmap(imgB.getBitmap(), imgA.getWidth(), (float) (height - imgB.getHeight()) / 2, paint);
        } else {
            canvas.drawBitmap(imgA.getBitmap(), (float) (width - imgA.getWidth()) / 2, 0, paint);
            canvas.drawBitmap(imgB.getBitmap(), (float) (width - imgB.getWidth()) / 2, imgA.getHeight(), paint);
        }
        return ImageWrapper.ofBitmap(scriptRuntime, bitmap);
    }

    public static void saveBitmap(@NonNull Bitmap bitmap, String path) {
        try (FileOutputStream stream = new FileOutputStream(path)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Bitmap scaleBitmap(Bitmap origin, int newWidth, int newHeight) {
        if (origin == null) {
            return null;
        }
        int height = origin.getHeight();
        int width = origin.getWidth();
        float scaleWidth = ((float) newWidth) / width;
        float scaleHeight = ((float) newHeight) / height;
        Matrix matrix = new Matrix();
        matrix.postScale(scaleWidth, scaleHeight);
        return Bitmap.createBitmap(origin, 0, 0, width, height, matrix, false);
    }

    /**
     * Joins the screen capture session of the process, or asks consent for a new one (docs/screen-capture/ROADMAP.md T3): a compatible
     * active session gives a lease at once, a compatible consent request in progress (of another script too) is shared, otherwise the
     * consent dialog is shown (D2). Requests of this script made while one is in flight wait for the same answer.
     * zh-CN: 加入进程内的屏幕捕获会话, 或为新会话请求授权 (docs/screen-capture/ROADMAP.md T3): 兼容的活动会话立即给出租约, 兼容的进行中授权请求 (包括其他脚本的)
     * 共用同一次授权, 否则弹出授权框 (D2). 本脚本在请求进行中再次请求时等待同一个结果.
     */
    public ScriptPromiseAdapter requestScreenCapture(int orientation, int width, int height, boolean isAsync) {
        final ScriptPromiseAdapter waiter = new ScriptPromiseAdapter();
        final long requestEpoch;
        final LeaseCallback callback;

        synchronized (this) {
            ScreenCaptureLease lease = mScreenCaptureLease;
            if (lease != null && lease.isValid()) {
                return alreadyGrantedScreenCaptureRequest();
            }

            if (lease != null) {
                dropScreenCaptureLeaseLocked();
            }

            mScreenCaptureRequestWaiters.add(waiter);

            if (mScreenCaptureRequestInFlight) {
                return waiter;
            }

            mScreenCaptureRequestInFlight = true;
            requestEpoch = ++mScreenCaptureRequestEpoch;
            callback = new LeaseCallback(requestEpoch);
            mScreenCaptureCallback = callback;
        }

        Context contextForRequest = mScriptRuntime.app.getCurrentActivity();
        if (contextForRequest == null) contextForRequest = mContext;

        final ScreenCaptureLeaseTable.Ticket ticket;
        try {
            ticket = ScreenCaptureSessions.acquire(
                    ScreenCaptureSessions.spec(orientation, width, height, isAsync), mScriptRuntime.getOwnerId(), contextForRequest, callback,
                    screenCaptureDisplayName());
        } catch (Throwable t) {
            completeScreenCaptureRequest(requestEpoch, false, t, ScreenCaptureAutoRequestGate.outcomeOf(t));
            return waiter;
        }

        // The answer may already have come (an active session was joined): keep the ticket only while the request is still in flight.
        // zh-CN: 应答可能已经到达 (加入了活动会话): 只在请求仍在进行时保留票据.
        boolean keep;
        synchronized (this) {
            keep = requestEpoch == mScreenCaptureRequestEpoch && mScreenCaptureRequestInFlight;
            if (keep) {
                mScreenCaptureTicket = ticket;
            }
        }
        if (!keep) {
            ticket.cancel();
        }

        return waiter;
    }

    /**
     * Answers of the session table to one request of this script, and the notices of its lease (T6).
     * zh-CN: 会话表对本脚本一次请求的应答, 以及其租约的通知 (T6).
     */
    private final class LeaseCallback implements ScreenCaptureLeaseTable.Callback {

        private final long mRequestEpoch;

        LeaseCallback(long requestEpoch) {
            mRequestEpoch = requestEpoch;
        }

        @Override
        public void onGranted(@NonNull ScreenCaptureLease lease) {
            installScreenCaptureLease(mRequestEpoch, this, lease);
        }

        @Override
        public void onDenied() {
            completeScreenCaptureRequest(mRequestEpoch, false, null, ScreenCaptureAutoRequestGate.Outcome.DENIED);
        }

        @Override
        public void onFailed(@NonNull Throwable error) {
            completeScreenCaptureRequest(mRequestEpoch, false, error, ScreenCaptureAutoRequestGate.outcomeOf(error));
        }

        @Override
        public void onNotice(@NonNull ScreenCaptureCompatibility.Notice notice) {
            warnScreenCapture(ScreenCaptureMessages.separateSession(notice));
        }

        @Override
        public void onSessionStopped(@NonNull ScreenCaptureLease lease, boolean replaced) {
            if (replaced) {
                warnScreenCapture(ScreenCaptureMessages.replaced());
            } else if (lease.getSession().isStoppedByUser()) {
                warnScreenCapture(ScreenCaptureMessages.stoppedByUser());
            } else if (lease.getSession().isStoppedForNoFrames()) {
                warnScreenCapture(ScreenCaptureMessages.noFrames());
            }
        }
    }

    private void installScreenCaptureLease(long requestEpoch, @NonNull LeaseCallback callback, @NonNull ScreenCaptureLease lease) {
        boolean installed = false;
        synchronized (this) {
            if (requestEpoch == mScreenCaptureRequestEpoch && mScreenCaptureLease == null && lease.isValid()) {
                // Registered after its stage (the runtime is exiting), the registration closes the lease at once.
                // zh-CN: 在其阶段之后登记 (运行时正在退出) 时, 登记会立即关闭租约.
                RuntimeResourceScope.Registration registration = mScriptRuntime.resourceScope.own(Stage.SCREEN_CAPTURER, "images.screenCaptureLease", lease::close);
                if (lease.isValid()) {
                    ScreenCaptureSession session = lease.getSession();
                    mScreenCaptureLease = lease;
                    mScreenCaptureLeaseRegistration = registration;
                    mScreenCaptureCallback = callback;
                    mScreenCaptureReadyUptimeMillis = session.getReadyUptimeMillis();
                    // Only an asynchronous session is exclusive (D4): a shared one must not keep this script's listener.
                    // zh-CN: 只有异步会话是独占的 (D4): 共享会话不得保留本脚本的监听器.
                    ScreenCapturer capturer = session.getCapturer();
                    if (capturer != null && session.getSpec().isAsync()) {
                        capturer.setImageCaptureCallback(mOnScreenCaptureAvailableListener);
                    }
                    installed = true;
                } else {
                    registration.disown();
                }
            }
        }
        if (!installed) {
            lease.close();
        }
        completeScreenCaptureRequest(requestEpoch, installed, null, installed ? ScreenCaptureAutoRequestGate.Outcome.GRANTED : ScreenCaptureAutoRequestGate.Outcome.WITHDRAWN);
    }

    private void warnScreenCapture(@NonNull String message) {
        // The table has already written the reason to logcat (tag ScreenCaptureSessions), with the owner of the request.
        // zh-CN: 注册表已把原因连同申请者写入 logcat (标签 ScreenCaptureSessions).
        try {
            mScriptRuntime.console.warn(message);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to print a screen capture notice", t);
        }
    }

    /**
     * The name of this script in the screen capture notification (docs/issues/ROADMAP.md P23, D23): the file name of its source, or
     * the owner id of the runtime without a source.
     * zh-CN: 本脚本在屏幕捕获通知中的名称 (docs/issues/ROADMAP.md P23, D23): 其来源的文件名, 没有来源时为运行时的所有者 id.
     */
    @NonNull
    private String screenCaptureDisplayName() {
        try {
            ScriptSource source = mScriptRuntime.engines.myEngine().getSource();
            if (source != null) {
                String name = source.getFullName();
                if (!name.trim().isEmpty()) return name;
            }
        } catch (RuntimeException ignored) {
            // No engine yet or no more (the script is starting or exiting). zh-CN: 尚无引擎或已没有引擎 (脚本正在启动或退出).
        }
        return mScriptRuntime.getOwnerId();
    }

    /**
     * The automatic screen capture requests of this execution (docs/issues/ROADMAP.md P23, D22): captureScreen() and the like request
     * screen capture through it, explicit requestScreenCapture() calls do not.
     * zh-CN: 本次执行的屏幕捕获自动申请 (docs/issues/ROADMAP.md P23, D22): captureScreen() 一类调用经它申请, 显式的 requestScreenCapture() 不经过它.
     */
    @NonNull
    public ScreenCaptureAutoRequestGate getScreenCaptureAutoRequestGate() {
        return mScreenCaptureAutoRequestGate;
    }

    public synchronized boolean hasActiveScreenCapturer() {
        ScreenCaptureLease lease = mScreenCaptureLease;
        return lease != null && lease.isValid();
    }

    private ScriptPromiseAdapter alreadyGrantedScreenCaptureRequest() {
        final ScriptPromiseAdapter waiter = new ScriptPromiseAdapter();
        new Handler(Looper.getMainLooper()).post(() -> waiter.resolve(true));
        return waiter;
    }

    @Nullable
    public ImageWrapper captureScreen() {
        // Segment timing (docs/screen-capture/ROADMAP.md P6.1, off by default): one shot per call, named after this script's lease.
        // zh-CN: 分段计时 (docs/screen-capture/ROADMAP.md P6.1, 默认关闭): 每次调用一条记录, 以本脚本的租约命名.
        if (!ScreenCaptureTiming.isEnabled()) return captureScreenUntimed();
        ScreenCaptureLease timed = mScreenCaptureLease;
        ScreenCaptureTiming.Shot shot = ScreenCaptureTiming.begin(timed != null ? timed.getOwnerName() : "?");
        try {
            return captureScreenUntimed();
        } finally {
            ScreenCaptureTiming.end(shot);
        }
    }

    @Nullable
    private ImageWrapper captureScreenUntimed() {
        synchronized (this) {
            ScreenCaptureLease lease = mScreenCaptureLease;
            if (lease == null || !lease.isValid()) {
                if (lease != null) {
                    dropScreenCaptureLeaseLocked();
                }
                throw new SecurityException(mContext.getString(R.string.error_no_screen_capture_permission));
            }

            // Delay first capture to skip the permission dialog fade-out animation.
            // zh-CN: 延迟首次取帧, 跳过授权弹窗渐隐动画.
            long waitMs = mScreenCaptureReadyUptimeMillis - SystemClock.uptimeMillis();
            if (waitMs > 0) {
                long sleepSince = ScreenCaptureTiming.mark();
                try {
                    Thread.sleep(waitMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                ScreenCaptureTiming.addSleep(sleepSince);
            }

            // Retry in Java side to avoid leaking transient null frames to JS, within the budget of the session (P7.4): a capture that
            // waited the whole budget of the session (about 1.2 s, no frame) is retried once more, a quick null (the session healed
            // itself, or a recording frame was not ready) up to 8 attempts 40 ms apart. A frame of the cache of the session returns
            // at once and adds no wait.
            // zh-CN: 在 Java 层做重试, 避免把短暂的 null 帧暴露给 JS 层, 重试受会话预算约束 (P7.4): 等满会话预算 (约 1.2 s, 无帧) 的截图只再试一次,
            // 很快返回 null 的截图 (会话已自愈, 或录制画面尚未就绪) 最多试 8 次, 间隔 40 ms. 会话缓存的帧立即返回, 不叠加等待.
            ImageWrapper capture = ScreenCaptureFrames.retryCapture(SystemClock::uptimeMillis, () -> {
                if (!lease.isValid()) return false;
                long sleepSince = ScreenCaptureTiming.mark();
                try {
                    Thread.sleep(ScreenCaptureFrames.RETRY_PAUSE_MS);
                    return true;
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return false;
                } finally {
                    ScreenCaptureTiming.addSleep(sleepSince);
                }
            }, () -> captureFrameLocked(lease));

            // If still no valid frame, fallback to previous cached image when possible. Not after the session ended during this capture
            // (the system stopped it, or it got no frame any more, P5.0): the cached frame would be stale, and the caller requests
            // screen capture again (images.captureScreen).
            // zh-CN: 若仍无有效帧, 尽可能回退到上一帧缓存图像. 会话在本次截图期间结束时除外 (被系统停止, 或不再获得画面, P5.0):
            // 缓存帧已是旧画面, 由调用方重新申请屏幕捕获 (images.captureScreen).
            if (capture == null) {
                if (!lease.isValid()) {
                    return null;
                }
                if (mPreCaptureImage != null && !mPreCaptureImage.isRecycled()) {
                    // Return a clone to avoid user recycling the internal cache.
                    // zh-CN: 返回 clone, 避免用户 recycle() 影响内部缓存.
                    return mPreCaptureImage.clone();
                }
                return null;
            }
            return capture;
        }
    }

    /**
     * One capture attempt: the current frame of the recording of the session when one feeds the encoder (this script's `video.record` or
     * another participant's, docs/screen-capture/ROADMAP.md T7 / D4), otherwise a frame of the ImageReader; null when none came. The
     * recording frame is read outside the frame lock of the session.
     * zh-CN: 一次截图尝试: 会话正在录屏时 (本脚本的 `video.record` 或其他参与者的, docs/screen-capture/ROADMAP.md T7 / D4) 取录制的当前画面, 否则取 ImageReader
     * 的一帧; 都没有时返回 null. 录制画面在会话帧锁之外读取.
     */
    @Nullable
    private ImageWrapper captureFrameLocked(@NonNull ScreenCaptureLease lease) {
        Bitmap recorded = lease.getSession().recordingFrame();
        if (recorded != null) {
            releasePreCaptureLocked();
            mPreCaptureImage = ImageWrapper.ofBitmap(mScriptRuntime, recorded);
            return mPreCaptureImage;
        }
        return lease.capture(this::wrapCapturedFrameLocked);
    }

    /**
     * Wraps the copy of a frame of the session for this script, under the monitor of this module. The session copied the pixels
     * already (out of the pinned Image, outside its frame lock and in parallel with other participants, P8, T21, Q18 (a)),
     * so this runs outside every lock of the session and keeps the copy as the cached frame of this script.
     * zh-CN: 在本模块的监视器内为本脚本包装会话一帧的副本. 会话已复制好像素 (在其帧锁之外从被钉住的 Image 复制, 与其他参与者并行, P8, T21, Q18 (a)),
     * 因此这里在会话的任何锁之外运行, 并把副本保留为本脚本的缓存帧.
     */
    @NonNull
    private ImageWrapper wrapCapturedFrameLocked(@NonNull Bitmap frame) {
        releasePreCaptureLocked();
        mPreCaptureImage = ImageWrapper.ofBitmap(mScriptRuntime, frame);
        return mPreCaptureImage;
    }

    public boolean captureScreen(String path) {
        ImageWrapper image = captureScreen();
        return image != null && image.saveTo(path);
    }

    public ImageWrapper copy(@NonNull ImageWrapper image) {
        try {
            return image.clone();
        } finally {
            shoot(image);
        }
    }

    public boolean save(@NonNull ImageWrapper image, @NonNull String path, @NonNull String format, int quality) throws IOException {
        try {
            var nicePath = AnyExtensions.toRuntimePath(path, mScriptRuntime, true);
            var file = new File(nicePath);
            File parentFile = file.getParentFile();
            if (parentFile != null && !parentFile.exists()) {
                if (!parentFile.mkdirs()) {
                    throw new IOException("Failed to create parent directory for image save: " + parentFile.getAbsolutePath());
                }
            }
            return saveInternal(image, nicePath, format, quality);
        } finally {
            shoot(image);
        }
    }

    public boolean save(
            @NonNull ImageWrapper image,
            @NonNull String path,
            @NonNull String format,
            @NonNull PngQuantBridge.Options options
    ) throws IOException {
        try {
            var nicePath = AnyExtensions.toRuntimePath(path, mScriptRuntime, true);
            var file = new File(nicePath);
            File parentFile = file.getParentFile();
            if (parentFile != null && !parentFile.exists()) {
                if (!parentFile.mkdirs()) {
                    throw new IOException("Failed to create parent directory for image save: " + parentFile.getAbsolutePath());
                }
            }
            return saveInternal(image, nicePath, format, options);
        } finally {
            shoot(image);
        }
    }

    private boolean saveInternal(@NonNull ImageWrapper image, @NonNull String path, @NonNull String format, int quality) throws IOException {
        Bitmap bitmap = image.getBitmap();
        Bitmap.CompressFormat compressFormat = parseImageFormat(format);

        if (compressFormat == Bitmap.CompressFormat.PNG && quality != 100) {
            byte[] compressed = quantizeBitmap(bitmap, quality);
            if (compressed != null) {
                try (FileOutputStream fos = new FileOutputStream(path)) {
                    fos.write(compressed);
                    return true;
                }
            }
            throw new WrappedRuntimeException("PNG quantization failed");
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (compressFormat == Bitmap.CompressFormat.WEBP_LOSSLESS && quality != 100) {
                throw new IllegalArgumentException(mContext.getString(R.string.error_webp_lossless_quality_not_supported));
            }
        }

        try (FileOutputStream fos = new FileOutputStream(path)) {
            return bitmap.compress(compressFormat, quality, fos);
        }
    }

    private boolean saveInternal(
            @NonNull ImageWrapper image,
            @NonNull String path,
            @NonNull String format,
            @NonNull PngQuantBridge.Options options
    ) throws IOException {
        Bitmap bitmap = image.getBitmap();
        Bitmap.CompressFormat compressFormat = parseImageFormat(format);
        requirePngQuantizationFormat(compressFormat);

        byte[] compressed = quantizeBitmap(bitmap, options);
        if (compressed != null) {
            try (FileOutputStream fos = new FileOutputStream(path)) {
                fos.write(compressed);
                return true;
            }
        }
        throw new WrappedRuntimeException("PNG quantization failed");
    }

    public byte[] compressToBytes(@NotNull ImageWrapper image, @NotNull String format, int quality) {
        try {
            return compressToBytesInternal(image, format, quality);
        } finally {
            shoot(image);
        }
    }

    public byte[] compressToBytes(
            @NotNull ImageWrapper image,
            @NotNull String format,
            @NotNull PngQuantBridge.Options options
    ) {
        try {
            return compressToBytesInternal(image, format, options);
        } finally {
            shoot(image);
        }
    }

    private byte[] compressToBytesInternal(@NotNull ImageWrapper image, @NotNull String format, int quality) {
        Bitmap bitmap = image.getBitmap();
        Bitmap.CompressFormat compressFormat = parseImageFormat(format);

        if (compressFormat == Bitmap.CompressFormat.PNG && quality != 100) {
            byte[] compressed = quantizeBitmap(bitmap, quality);
            if (compressed != null) {
                return compressed;
            }
            throw new WrappedRuntimeException("PNG quantization failed");
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (compressFormat == Bitmap.CompressFormat.WEBP_LOSSLESS && quality != 100) {
                throw new IllegalArgumentException(mContext.getString(R.string.error_webp_lossless_quality_not_supported));
            }
        }

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        bitmap.compress(compressFormat, quality, outputStream);
        return outputStream.toByteArray();
    }

    private byte[] compressToBytesInternal(
            @NotNull ImageWrapper image,
            @NotNull String format,
            @NotNull PngQuantBridge.Options options
    ) {
        Bitmap bitmap = image.getBitmap();
        Bitmap.CompressFormat compressFormat = parseImageFormat(format);
        requirePngQuantizationFormat(compressFormat);

        byte[] compressed = quantizeBitmap(bitmap, options);
        if (compressed != null) {
            return compressed;
        }
        throw new WrappedRuntimeException("PNG quantization failed");
    }

    public PngQuantBridge.Result quantize(
            @NotNull ImageWrapper image,
            @NotNull PngQuantBridge.Options options
    ) throws PngQuantBridge.QualityTooLowException {
        try {
            return quantizeBitmapWithResult(image.getBitmap(), options);
        } finally {
            shoot(image);
        }
    }

    public PngQuantBridge.OutputResult quantizeToFileDescriptor(
            @NotNull ImageWrapper image,
            @NotNull FileDescriptor fileDescriptor,
            @NotNull PngQuantBridge.Options options
    ) throws PngQuantBridge.QualityTooLowException {
        try {
            return quantizeBitmapToFileDescriptor(image.getBitmap(), fileDescriptor, options);
        } finally {
            shoot(image);
        }
    }

    public PngQuantBridge.OutputResult quantizeToFile(
            @NotNull ImageWrapper image,
            @NotNull String path,
            @NotNull PngQuantBridge.Options options
    ) throws IOException {
        try {
            var nicePath = AnyExtensions.toRuntimePath(path, mScriptRuntime, true);
            var file = new File(nicePath);
            File parentFile = file.getParentFile();
            if (parentFile != null && !parentFile.exists() && !parentFile.mkdirs()) {
                throw new IOException(
                        "Failed to create parent directory for quantized image: " +
                                parentFile.getAbsolutePath()
                );
            }
            try (FileOutputStream output = new FileOutputStream(file)) {
                return quantizeBitmapToFileDescriptor(
                        image.getBitmap(),
                        output.getFD(),
                        options
                );
            }
        } finally {
            shoot(image);
        }
    }

    /** Cancels native v4 quantization owned by this script runtime. */
    public void cancelPendingQuantizations() {
        mActiveQuantizations.forEach(PngQuantBridge.CancellationToken::cancel);
    }

    private PngQuantBridge.CancellationToken beginQuantization() {
        var token = new PngQuantBridge.CancellationToken();
        mActiveQuantizations.add(token);
        if (mScriptRuntime.isExiting()) token.cancel();
        return token;
    }

    private void finishQuantization(PngQuantBridge.CancellationToken token) {
        mActiveQuantizations.remove(token);
    }

    private byte[] quantizeBitmap(Bitmap bitmap, int quality) {
        var token = beginQuantization();
        try {
            return PngQuantBridge.quantizeForScriptRuntime(bitmap, quality, token);
        } catch (PngQuantBridge.QuantizationCancelledException error) {
            throw new ScriptInterruptedException(error);
        } finally {
            finishQuantization(token);
        }
    }

    private byte[] quantizeBitmap(Bitmap bitmap, PngQuantBridge.Options options) {
        var token = beginQuantization();
        try {
            return PngQuantBridge.quantizeForScriptRuntime(bitmap, options, token);
        } catch (PngQuantBridge.QuantizationCancelledException error) {
            throw new ScriptInterruptedException(error);
        } finally {
            finishQuantization(token);
        }
    }

    private PngQuantBridge.Result quantizeBitmapWithResult(
            Bitmap bitmap,
            PngQuantBridge.Options options
    ) throws PngQuantBridge.QualityTooLowException {
        var token = beginQuantization();
        try {
            return PngQuantBridge.quantizeWithResultForScriptRuntime(bitmap, options, token);
        } catch (PngQuantBridge.QuantizationCancelledException error) {
            throw new ScriptInterruptedException(error);
        } finally {
            finishQuantization(token);
        }
    }

    private PngQuantBridge.OutputResult quantizeBitmapToFileDescriptor(
            Bitmap bitmap,
            FileDescriptor fileDescriptor,
            PngQuantBridge.Options options
    ) throws PngQuantBridge.QualityTooLowException {
        var token = beginQuantization();
        try {
            return PngQuantBridge.quantizeToFileDescriptorForScriptRuntime(
                    bitmap,
                    fileDescriptor,
                    options,
                    token
            );
        } catch (PngQuantBridge.QuantizationCancelledException error) {
            throw new ScriptInterruptedException(error);
        } finally {
            finishQuantization(token);
        }
    }

    public ImageWrapper compress(@NotNull ImageWrapper image, @NotNull String format, int quality) throws BitmapUtils.DecodeException {
        return fromBytes(compressToBytes(image, format, quality));
    }

    public ImageWrapper compress(
            @NotNull ImageWrapper image,
            @NotNull String format,
            @NotNull PngQuantBridge.Options options
    ) throws BitmapUtils.DecodeException {
        return fromBytes(compressToBytes(image, format, options));
    }

    private static void requirePngQuantizationFormat(Bitmap.CompressFormat compressFormat) {
        if (compressFormat != Bitmap.CompressFormat.PNG) {
            throw new IllegalArgumentException("Image quantization options are only supported for PNG format");
        }
    }

    // public EventEmitter select() {
    //     EventEmitter eventEmitter = new EventEmitter(scriptRuntime.bridges, scriptRuntime.timers.getTimerForCurrentThread());
    //     StartForResultActivity.start(mContext, new SelectImageCallback(this, eventEmitter, mContext, mContext.getString(R.string.text_select_image)));
    //     return eventEmitter;
    // }

    public void stopScreenCapture() {
        releaseScreenCapturer();
    }

    public ImageWrapper rotate(@NonNull ImageWrapper image, float x, float y, float degree) {
        try {
            return rotateInternal(image, x, y, degree);
        } finally {
            shoot(image);
        }
    }

    private ImageWrapper rotateInternal(@NonNull ImageWrapper image, float x, float y, float degree) {
        Matrix matrix = new Matrix();
        matrix.postRotate(degree, x, y);
        Bitmap source = image.getBitmap();
        return ImageWrapper.ofBitmap(mScriptRuntime, copyIfShared(Bitmap.createBitmap(source, 0, 0, image.getWidth(), image.getHeight(), matrix, true), source));
    }

    /**
     * {@link Bitmap#createBitmap} returns the source itself when the requested transformation is a no-op.
     * A wrapper must own its bitmap, otherwise recycling one image would recycle the other as well.
     * zh-CN: 变换为恒等操作时 {@link Bitmap#createBitmap} 会直接返回源位图; 包装对象必须独占位图, 否则回收一个图像会连带回收另一个.
     */
    private static Bitmap copyIfShared(@NonNull Bitmap result, @NonNull Bitmap source) {
        if (result != source) {
            return result;
        }
        Bitmap.Config config = source.getConfig() != null ? source.getConfig() : Bitmap.Config.ARGB_8888;
        return source.copy(config, true);
    }

    @ScriptInterface
    public ImageWrapper flip(@NonNull ImageWrapper image, boolean horizontal, boolean vertical) {
        try {
            return flipInternal(image, horizontal, vertical);
        } finally {
            shoot(image);
        }
    }

    private ImageWrapper flipInternal(@NonNull ImageWrapper image, boolean horizontal, boolean vertical) {
        Bitmap original = image.getBitmap();
        Matrix matrix = new Matrix();

        // Set scaling ratio according to input parameters.
        // zh-CN: 根据传入参数设置缩放比例.
        float sx = horizontal ? -1.0f : 1.0f;
        float sy = vertical ? -1.0f : 1.0f;
        matrix.preScale(sx, sy);

        // After horizontal flip, translate to image width position.
        // zh-CN: 水平方向翻转后, 平移到图像宽度的位置.
        if (horizontal) matrix.postTranslate(original.getWidth(), 0);

        // After vertical flip, translate to image height position.
        // zh-CN: 垂直方向翻转后, 平移到图像高度的位置.
        if (vertical) matrix.postTranslate(0, original.getHeight());

        Bitmap flipped = copyIfShared(Bitmap.createBitmap(original, 0, 0, original.getWidth(), original.getHeight(), matrix, true), original);
        return ImageWrapper.ofBitmap(mScriptRuntime, flipped);
    }

    public ImageWrapper clip(@NonNull ImageWrapper image, int x, int y, int w, int h) {
        try {
            return clipInternal(image, x, y, w, h);
        } finally {
            shoot(image);
        }
    }

    private ImageWrapper clipInternal(@NonNull ImageWrapper image, int x, int y, int w, int h) {
        Bitmap source = image.getBitmap();
        if (x < 0 || y < 0 || w <= 0 || h <= 0 || (long) x + w > source.getWidth() || (long) y + h > source.getHeight()) {
            throw new IllegalArgumentException("Clip region [" + x + ", " + y + ", " + w + ", " + h + "] is out of image bounds [" + source.getWidth() + ", " + source.getHeight() + "]");
        }
        return ImageWrapper.ofBitmap(mScriptRuntime, copyIfShared(Bitmap.createBitmap(source, x, y, w, h), source));
    }

    public ImageWrapper read(String path) {
        return read(path, false);
    }

    @Nullable
    public ImageWrapper read(String path, boolean isStrict) {
        var fullPath = mScriptRuntime.files.path(path);
        Bitmap bitmap = BitmapFactory.decodeFile(fullPath);
        if (bitmap == null) {
            if (!isStrict) return null;
            throw new RuntimeException(mContext.getString(R.string.error_file_in_path_does_not_exist, fullPath));
        }
        return ImageWrapper.ofBitmap(mScriptRuntime, bitmap);
    }

    @NotNull
    @Contract("_ -> new")
    public static Mat imread(String path) {
        initOpenCvIfNeeded();
        // Mat.from() keeps the pixel data alive through reference counting without sharing the native header.
        // zh-CN: Mat.from() 通过引用计数保留像素数据, 且不共享原生头部.
        return Mat.from(Imgcodecs.imread(path));
    }

    public ImageWrapper fromBase64(String data) {
        return ImageWrapper.ofBitmap(mScriptRuntime, Drawables.loadBase64Data(data));
    }

    public String toBase64(ImageWrapper image, String format, int quality) {
        try {
            byte[] input = toBytes(image, format, quality);
            return Base64.encodeToString(input, Base64.NO_WRAP);
        } finally {
            shoot(image);
        }
    }

    public byte[] toBytes(@NonNull ImageWrapper image, String format, int quality) {
        try {
            Bitmap.CompressFormat compressFormat = parseImageFormat(format);
            Bitmap bitmap = image.getBitmap();
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            bitmap.compress(compressFormat, quality, outputStream);
            return outputStream.toByteArray();
        } finally {
            shoot(image);
        }
    }

    public ImageWrapper fromBytes(byte[] bytes) throws BitmapUtils.DecodeException {
        return ImageWrapper.ofBitmap(mScriptRuntime, BitmapUtils.bitmapFromByteArrayOrThrow(bytes));
    }

    @SuppressWarnings("deprecation")
    private Bitmap.CompressFormat parseImageFormat(String format) {
        return switch (format.toLowerCase(Language.getPrefLanguage().getLocale())) {
            case "png" -> Bitmap.CompressFormat.PNG;
            case "jpeg", "jpg" -> Bitmap.CompressFormat.JPEG;
            case "webp" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    yield Bitmap.CompressFormat.WEBP_LOSSY;
                }
                yield Bitmap.CompressFormat.WEBP;
            }
            case "webp_lossy", "webp-lossy" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    yield Bitmap.CompressFormat.WEBP_LOSSY;
                }
                throw new IllegalArgumentException("Image format \"WEBP_LOSSY\" only supports on Android API Level 30 (11) [R] and above");
            }
            case "webp_lossless", "webp-lossless" -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    yield Bitmap.CompressFormat.WEBP_LOSSLESS;
                }
                throw new IllegalArgumentException("Image format \"WEBP_LOSSLESS\" only supports on Android API Level 30 (11) [R] and above");
            }
            default -> throw new IllegalArgumentException(str(R.string.error_illegal_argument, "format", format));
        };
    }

    @Nullable
    public ImageWrapper load(String src) throws IOException {
        URLConnection connection = new URL(src).openConnection();
        connection.setConnectTimeout(LOAD_TIMEOUT_MILLIS);
        connection.setReadTimeout(LOAD_TIMEOUT_MILLIS);
        connection.setDoInput(true);
        try {
            connection.connect();
            Bitmap bitmap;
            try (InputStream stream = connection.getInputStream()) {
                bitmap = BitmapFactory.decodeStream(stream);
            }
            return bitmap != null ? ImageWrapper.ofBitmap(mScriptRuntime, bitmap) : null;
        } finally {
            if (connection instanceof HttpURLConnection httpConnection) {
                httpConnection.disconnect();
            }
        }
    }

    public ImageWrapper invert(@NonNull ImageWrapper image) {
        try {
            return invertInternal(image);
        } finally {
            shoot(image);
        }
    }

    private ImageWrapper invertInternal(@NonNull ImageWrapper image) {
        initOpenCvIfNeeded();

        Bitmap originalBitmap = image.getBitmap();
        org.opencv.core.Mat srcMat = new org.opencv.core.Mat();
        org.opencv.core.Mat invertedMat = new org.opencv.core.Mat();
        org.opencv.core.Mat alphaChannel = new org.opencv.core.Mat();
        try {
            Utils.bitmapToMat(originalBitmap, srcMat);

            // Invert every channel, then put the original alpha channel back.
            // zh-CN: 反转全部通道, 再恢复原始 alpha 通道.
            Core.bitwise_not(srcMat, invertedMat);
            if (srcMat.channels() == 4) {
                Core.extractChannel(srcMat, alphaChannel, 3);
                Core.insertChannel(alphaChannel, invertedMat, 3);
            }

            Bitmap invertedBitmap = Bitmap.createBitmap(originalBitmap.getWidth(), originalBitmap.getHeight(), Bitmap.Config.ARGB_8888);
            Utils.matToBitmap(invertedMat, invertedBitmap);
            return ImageWrapper.ofBitmap(mScriptRuntime, invertedBitmap);
        } finally {
            srcMat.release();
            invertedMat.release();
            alphaChannel.release();
        }
    }

    /**
     * Average color of the image (or of a region of it) as an ARGB int.
     * zh-CN: 图像 (或其中一个区域) 的平均颜色 (ARGB).
     */
    public int getMeanColor(@NonNull ImageWrapper image, @Nullable Rect rect) {
        try {
            initOpenCvIfNeeded();
            Mat source = image.getMat();
            Mat roi = rect != null ? new Mat(source, rect) : null;
            try {
                return meanScalarToColor(Core.mean(roi != null ? roi : source), source.channels());
            } finally {
                OpenCVHelper.release(roi);
            }
        } finally {
            shoot(image);
        }
    }

    /**
     * Converts a per-channel mean of an RGBA / RGB / GRAY Mat into an ARGB color int.
     * zh-CN: 将 RGBA / RGB / 灰度 Mat 的各通道均值转换为 ARGB 颜色值.
     */
    static int meanScalarToColor(@NonNull Scalar mean, int channels) {
        double[] values = mean.val;
        int r;
        int g;
        int b;
        int a = 255;
        if (channels == 1) {
            r = g = b = roundChannel(values[0]);
        } else {
            r = roundChannel(values[0]);
            g = roundChannel(values[1]);
            b = roundChannel(values[2]);
            if (channels >= 4) {
                a = roundChannel(values[3]);
            }
        }
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int roundChannel(double value) {
        return (int) Math.max(0, Math.min(255, Math.round(value)));
    }

    public void setImageCaptureCallback(OnScreenCaptureAvailableListener onScreenCaptureAvailableListener) {
        mOnScreenCaptureAvailableListener = new ScreenCaptureAvailableHandler(mScriptRuntime, imageWrapper -> {
            // Drop early frames before ready time.
            // zh-CN: ready 时间点之前的帧直接丢弃, 避免把授权弹窗渐隐截入异步回调.
            if (SystemClock.uptimeMillis() < mScreenCaptureReadyUptimeMillis) return;
            onScreenCaptureAvailableListener.onCaptureAvailable(imageWrapper);
        });
        // Only an asynchronous session is exclusive (D4): a shared one must not keep this script's listener.
        // zh-CN: 只有异步会话是独占的 (D4): 共享会话不得保留本脚本的监听器.
        ScreenCaptureLease lease = mScreenCaptureLease;
        if (lease != null && lease.isValid() && lease.getSession().getSpec().isAsync()) {
            ScreenCapturer screenCapturer = lease.getSession().getCapturer();
            if (screenCapturer != null) {
                screenCapturer.setImageCaptureCallback(mOnScreenCaptureAvailableListener);
            }
        }
    }

    private void completeScreenCaptureRequest(long requestEpoch, boolean granted, @Nullable Throwable error, @NonNull ScreenCaptureAutoRequestGate.Outcome outcome) {
        final List<ScriptPromiseAdapter> waiters;

        synchronized (this) {
            if (requestEpoch != mScreenCaptureRequestEpoch) {
                return;
            }

            mScreenCaptureRequestInFlight = false;
            mScreenCaptureTicket = null;
            waiters = new ArrayList<>(mScreenCaptureRequestWaiters);
            mScreenCaptureRequestWaiters.clear();

            if (!granted && mScreenCaptureLease == null) {
                mScreenCaptureCallback = null;
            }
            // Before the waiters get the answer, so that an automatic request can tell why it got false (D22).
            // zh-CN: 在等待者得到应答之前记录, 以便自动申请判断得到 false 的原因 (D22).
            mScreenCaptureAutoRequestGate.onRequestEnded(outcome);
        }

        for (ScriptPromiseAdapter waiter : waiters) {
            if (error == null) {
                waiter.resolve(granted);
            } else {
                waiter.reject(error);
            }
        }
    }

    /**
     * Leaves the screen capture session (stopScreenCapture, and the exit of the script): the session goes on for the other participants
     * and is released with the last one (D3); a request in flight is withdrawn and its waiters get false.
     * zh-CN: 退出屏幕捕获会话 (stopScreenCapture 与脚本退出): 会话为其他参与者继续存在, 随最后一个参与者释放 (D3); 进行中的请求被撤回, 其等待者得到 false.
     */
    public void releaseScreenCapturer() {
        final List<ScriptPromiseAdapter> cancelledWaiters;
        final ScreenCaptureLeaseTable.Ticket ticket;

        // Leave the session before taking the monitor: a capture in progress holds the monitor for up to several seconds while waiting
        // for frames, and when this script is the last participant, releasing the session makes it bail out immediately.
        // zh-CN: 先退出会话再获取监视器: 进行中的截图会持有监视器等待帧长达数秒; 本脚本是最后一个参与者时, 释放会话会使其立即退出.
        ScreenCaptureLease current = mScreenCaptureLease;
        if (current != null) {
            current.close();
        }

        synchronized (this) {
            ++mScreenCaptureRequestEpoch;
            mScreenCaptureRequestInFlight = false;

            cancelledWaiters = new ArrayList<>(mScreenCaptureRequestWaiters);
            mScreenCaptureRequestWaiters.clear();

            ticket = mScreenCaptureTicket;
            mScreenCaptureTicket = null;

            if (!cancelledWaiters.isEmpty()) {
                mScreenCaptureAutoRequestGate.onRequestEnded(ScreenCaptureAutoRequestGate.Outcome.WITHDRAWN);
            }

            dropScreenCaptureLeaseLocked();
        }

        if (ticket != null) {
            ticket.cancel();
        }

        for (ScriptPromiseAdapter waiter : cancelledWaiters) {
            waiter.resolve(false);
        }
    }

    /**
     * Forgets the lease of this script and closes it; the caller holds the monitor.
     * zh-CN: 丢弃并关闭本脚本的租约; 调用方持有监视器.
     */
    private void dropScreenCaptureLeaseLocked() {
        ScreenCaptureLease lease = mScreenCaptureLease;
        RuntimeResourceScope.Registration registration = mScreenCaptureLeaseRegistration;
        mScreenCaptureLease = null;
        mScreenCaptureLeaseRegistration = null;
        mScreenCaptureCallback = null;

        // Reset gate.
        // zh-CN: 重置延迟门闩.
        mScreenCaptureReadyUptimeMillis = 0L;

        releasePreCaptureLocked();
        if (registration != null) {
            registration.disown();
        }
        if (lease != null) {
            lease.close();
        }
    }

    private void releasePreCaptureLocked() {
        if (mPreCaptureImage != null) {
            mPreCaptureImage.recycle();
            mPreCaptureImage = null;
        }
    }

    /**
     * Stops the screen capture foreground service once nothing uses it; a session gives up its use when it is released.
     * zh-CN: 不再有使用者时停止截屏前台服务; 会话在释放时放弃其使用.
     */
    public void stopScreenCapturerForegroundService() {
        var applicationContext = AutoJs.getInstance().getApplication().getApplicationContext();
        ScreenCaptureRequester.stopForegroundServiceIfUnused(applicationContext);
    }

    @ScriptInterface
    public Point findImage(ImageWrapper image, ImageWrapper template) throws Exception {
        return findImage(image, template, 0.9f, null);
    }

    @ScriptInterface
    public Point findImage(ImageWrapper image, ImageWrapper template, float threshold) throws Exception {
        return findImage(image, template, threshold, null);
    }

    @ScriptInterface
    public Point findImage(ImageWrapper image, ImageWrapper template, float threshold, Rect rect) throws Exception {
        return findImage(image, template, 0.7f, threshold, rect, TemplateMatching.MAX_LEVEL_AUTO);
    }

    @Nullable
    @ScriptInterface
    public Point findImage(ImageWrapper image, ImageWrapper template, float weakThreshold, float strictThreshold, Rect rect, int maxLevel) throws Exception {
        return findImage(image, template, weakThreshold, strictThreshold, rect, maxLevel, null);
    }

    /**
     * Finds the best match of a template.
     * zh-CN: 查找模板的最佳匹配位置.
     *
     * @param scales template scale factors to try in turn; null or empty for the original size only
     *               (zh-CN: 依次尝试的模板缩放比例; null 或空数组表示仅使用原始尺寸)
     */
    @Nullable
    @ScriptInterface
    public Point findImage(ImageWrapper image, ImageWrapper template, float weakThreshold, float strictThreshold, Rect rect, int maxLevel, @Nullable double[] scales) throws Exception {
        try {
            List<TemplateMatching.Match> matches = matchTemplateInternal(image, template, weakThreshold, strictThreshold, rect, maxLevel, 1, false, scales, "Images.findImage");
            return matches.isEmpty() ? null : matches.get(0).point;
        } finally {
            shoot(image, template);
        }
    }

    public List<TemplateMatching.Match> matchTemplate(ImageWrapper image, ImageWrapper template, float weakThreshold, float strictThreshold, Rect rect, int maxLevel, int limit, boolean useTransparentMask) throws Exception {
        return matchTemplate(image, template, weakThreshold, strictThreshold, rect, maxLevel, limit, useTransparentMask, null);
    }

    /**
     * Finds up to {@code limit} matches of a template, best first, without overlapping duplicates.
     * zh-CN: 查找最多 limit 个模板匹配, 按相似度降序且不含重叠的重复项.
     *
     * @param scales template scale factors to try in turn; null or empty for the original size only
     *               (zh-CN: 依次尝试的模板缩放比例; null 或空数组表示仅使用原始尺寸)
     */
    public List<TemplateMatching.Match> matchTemplate(ImageWrapper image, ImageWrapper template, float weakThreshold, float strictThreshold, Rect rect, int maxLevel, int limit, boolean useTransparentMask, @Nullable double[] scales) throws Exception {
        try {
            return matchTemplateInternal(image, template, weakThreshold, strictThreshold, rect, maxLevel, limit, useTransparentMask, scales, "Images.matchTemplate");
        } finally {
            shoot(image, template);
        }
    }

    private List<TemplateMatching.Match> matchTemplateInternal(ImageWrapper image, ImageWrapper template, float weakThreshold, float strictThreshold, Rect rect, int maxLevel, int limit, boolean useTransparentMask, @Nullable double[] scales, String methodName) throws Exception {
        initOpenCvIfNeeded();
        if (image == null) {
            throw new NullPointerException(mContext.getString(R.string.error_method_called_with_null_argument, methodName, "image"));
        }
        if (template == null) {
            throw new NullPointerException(mContext.getString(R.string.error_method_called_with_null_argument, methodName, "template"));
        }
        Mat src = image.getMat();
        Mat roi;
        if (rect != null) {
            roi = createTemplateRegion(src, template, rect, scales);
        } else {
            ensureTemplateFits(template, src.cols(), src.rows(), scales);
            roi = null;
        }
        List<TemplateMatching.Match> result;
        try {
            result = TemplateMatching.fastTemplateMatching(
                    roi != null ? roi : src,
                    template.getMat(),
                    new TemplateMatching.Options(TemplateMatching.MATCHING_METHOD_NONE, weakThreshold, strictThreshold, maxLevel, useTransparentMask, limit, scales)
            );
        } finally {
            OpenCVHelper.release(roi);
        }
        List<TemplateMatching.Match> converted = new ArrayList<>(result.size());
        for (TemplateMatching.Match match : result) {
            converted.add(toScreenCoordinates(match, rect));
        }
        return converted;
    }

    /**
     * Moves a match from region coordinates to image coordinates and applies the script screen metrics.
     * zh-CN: 将匹配从区域坐标转换为图片坐标并应用脚本屏幕度量.
     */
    private TemplateMatching.Match toScreenCoordinates(TemplateMatching.Match match, @Nullable Rect rect) {
        double x = match.point.x + (rect != null ? rect.x : 0);
        double y = match.point.y + (rect != null ? rect.y : 0);
        Point point = new Point(mScreenMetrics.scaleX((int) x), mScreenMetrics.scaleY((int) y));
        return new TemplateMatching.Match(point, match.similarity, mScreenMetrics.scaleX(match.width), mScreenMetrics.scaleY(match.height), match.scale);
    }

    /**
     * Cuts the search region out of the image after checking that the (smallest scaled) template fits into it.
     * zh-CN: 校验 (最小缩放比例下的) 模板能放入搜索区域后, 从图片中截取该区域.
     */
    private Mat createTemplateRegion(Mat src, ImageWrapper template, Rect rect, @Nullable double[] scales) throws Exception {
        ensureTemplateFits(template, rect.width, rect.height, scales);
        return new Mat(src, rect);
    }

    /**
     * Throws a descriptive error when even the smallest scaled template is larger than the search area,
     * which almost always means swapped arguments.
     * zh-CN: 即使最小缩放比例下的模板也大于搜索区域时抛出明确的错误 (通常是参数顺序颠倒).
     */
    private void ensureTemplateFits(ImageWrapper template, int width, int height, @Nullable double[] scales) throws Exception {
        double minScale = 1.0;
        if (scales != null) {
            for (double scale : scales) {
                if (scale > 0 && scale < minScale) {
                    minScale = scale;
                }
            }
        }
        int templateWidth = (int) Math.max(1, Math.round(template.getWidth() * minScale));
        int templateHeight = (int) Math.max(1, Math.round(template.getHeight() * minScale));
        if (templateWidth > width) {
            throw new Exception(mContext.getString(R.string.error_excessive_width_for_template_n_region, templateWidth, width));
        }
        if (templateHeight > height) {
            throw new Exception(mContext.getString(R.string.error_excessive_height_for_template_n_region, templateHeight, height));
        }
    }

    public Mat newMat() {
        initOpenCvIfNeeded();
        return new Mat();
    }

    public Mat newMat(Mat mat, Rect rect) {
        initOpenCvIfNeeded();
        return new Mat(mat, rect);
    }

    @ScriptInterface
    public FeatureMatchingDescriptor detectAndComputeFeatures(Mat mat, float scale, int cvtColor, int method) {
        return ImageFeatureMatching.createFeatureMatchingDescriptor(mat, cvtColor, scale, method);
    }

    /**
     * @param maxFeatures feature cap, or 0 for the per-method default (unlimited for SIFT, 20000 for ORB)
     *                    (zh-CN: 特征数上限, 0 表示按方法默认: SIFT 不限, ORB 20000)
     */
    @ScriptInterface
    public FeatureMatchingDescriptor detectAndComputeFeatures(Mat mat, float scale, int cvtColor, int method, int maxFeatures) {
        return ImageFeatureMatching.createFeatureMatchingDescriptor(mat, new ImageFeatureMatching.DetectionOptions(method, scale, cvtColor, maxFeatures));
    }

    /**
     * The capturer of this script's screen capture session (shared with other participants; released once the system stopped it).
     * zh-CN: 本脚本所在屏幕捕获会话的采集器 (与其他参与者共用; 系统停止会话后为已释放状态).
     */
    @Nullable
    public ScreenCapturer getScreenCapturer() {
        ScreenCaptureLease lease = mScreenCaptureLease;
        return lease != null ? lease.getSession().getCapturer() : null;
    }

    /**
     * This script's lease of the shared screen capture session, null when it has none (docs/screen-capture/ROADMAP.md T2).
     * zh-CN: 本脚本在共享屏幕捕获会话中的租约, 没有时为 null (docs/screen-capture/ROADMAP.md T2).
     */
    @Nullable
    public ScreenCaptureLease getScreenCaptureLease() {
        return mScreenCaptureLease;
    }

    /**
     * The options of this script's screen capture session with the sharing state at the time of the call (docs/screen-capture/ROADMAP.md
     * T10): isShared when another script, execution or page uses the session too, participants the number of its participants.
     * zh-CN: 本脚本屏幕捕获会话的参数, 附带调用时刻的共享状态 (docs/screen-capture/ROADMAP.md T10): 有其他脚本, 执行或网页也在使用该会话时 isShared 为 true,
     * participants 为会话的参与者数.
     */
    @Nullable
    public ScreenCapturer.Options getScreenCaptureOptions() {
        synchronized (this) {
            ScreenCaptureLease lease = mScreenCaptureLease;
            return lease != null ? lease.options() : null;
        }
    }

    public static void shoot(Shootable<?>... shootableArgs) {
        Arrays.stream(shootableArgs).filter(Objects::nonNull).forEach(Shootable::shoot);
    }

}
