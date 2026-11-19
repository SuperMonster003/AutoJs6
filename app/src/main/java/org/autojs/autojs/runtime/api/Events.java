package org.autojs.autojs.runtime.api;

import android.content.Context;
import android.content.Intent;
import android.graphics.Point;
import android.provider.Settings;
import android.view.KeyEvent;

import androidx.annotation.NonNull;

import org.autojs.autojs.annotation.ScriptInterface;
import org.autojs.autojs.core.accessibility.AccessibilityBridge;
import org.autojs.autojs.core.accessibility.AccessibilityNotificationObserver;
import org.autojs.autojs.core.accessibility.AccessibilityService;
import org.autojs.autojs.core.accessibility.DeclaredServices;
import org.autojs.autojs.core.accessibility.KeyInterceptor;
import org.autojs.autojs.core.accessibility.NotificationListener;
import org.autojs.autojs.core.accessibility.OnKeyListener;
import org.autojs.autojs.core.accessibility.ScriptOwned;
import org.autojs.autojs.core.broadcast.BroadcastEmitter;
import org.autojs.autojs.core.eventloop.EventEmitter;
import org.autojs.autojs.core.inputevent.InputEventObserver;
import org.autojs.autojs.core.inputevent.TouchObserver;
import org.autojs.autojs.core.looper.Loopers;
import org.autojs.autojs.core.looper.MainThreadProxy;
import org.autojs.autojs.core.looper.Timer;
import org.autojs.autojs.core.looper.TimerCallbackRejectedException;
import org.autojs.autojs.core.notification.Notification;
import org.autojs.autojs.core.notification.NotificationListenerService;
import org.autojs.autojs.core.pref.Language;
import org.autojs.autojs.runtime.ScriptRuntime;
import org.autojs.autojs.runtime.resource.RuntimeResourceScope.Stage;
import org.autojs.autojs.runtime.resource.RuntimeResourceScope;
import org.autojs.autojs.runtime.exception.ScriptException;
import org.autojs.autojs.tool.MapBuilder;
import org.autojs.autojs.util.IntentUtils;
import org.autojs.autojs6.R;
import org.mozilla.javascript.Callable;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Created by Stardust on Jul 18, 2017.
 * Modified by JetBrains AI Assistant (GPT-5.2) as of Jan 28, 2026.
 * Modified by SuperMonster003 as of Jan 28, 2026.
 */
public class Events extends EventEmitter implements OnKeyListener, TouchObserver.OnTouchEventListener, NotificationListener, AccessibilityNotificationObserver.ToastListener, AccessibilityService.Companion.GestureListener, ScriptOwned {

    private static final String PREFIX_KEY_DOWN = "__key_down__#";
    private static final String PREFIX_KEY_UP = "__key_up__#";
    private static final Map<Integer, String> GESTURES = new MapBuilder<Integer, String>()
            .put(AccessibilityService.GESTURE_SWIPE_UP, "up")
            .put(AccessibilityService.GESTURE_SWIPE_DOWN, "down")
            .put(AccessibilityService.GESTURE_SWIPE_LEFT, "left")
            .put(AccessibilityService.GESTURE_SWIPE_RIGHT, "right")
            .put(AccessibilityService.GESTURE_SWIPE_LEFT_AND_RIGHT, "left_right")
            .put(AccessibilityService.GESTURE_SWIPE_RIGHT_AND_LEFT, "right_left")
            .put(AccessibilityService.GESTURE_SWIPE_UP_AND_DOWN, "up_down")
            .put(AccessibilityService.GESTURE_SWIPE_DOWN_AND_UP, "down_up")
            .put(AccessibilityService.GESTURE_SWIPE_LEFT_AND_UP, "left_up")
            .put(AccessibilityService.GESTURE_SWIPE_LEFT_AND_DOWN, "left_down")
            .put(AccessibilityService.GESTURE_SWIPE_RIGHT_AND_UP, "right_up")
            .put(AccessibilityService.GESTURE_SWIPE_RIGHT_AND_DOWN, "right_down")
            .put(AccessibilityService.GESTURE_SWIPE_UP_AND_LEFT, "up_left")
            .put(AccessibilityService.GESTURE_SWIPE_UP_AND_RIGHT, "up_right")
            .put(AccessibilityService.GESTURE_SWIPE_DOWN_AND_LEFT, "down_left")
            .put(AccessibilityService.GESTURE_SWIPE_DOWN_AND_RIGHT, "down_right")
            .build();

    private final AccessibilityBridge mAccessibilityBridge;
    private final Context mContext;
    private TouchObserver mTouchObserver;
    private long mLastTouchEventMillis;
    private long mTouchEventTimeout = 10;
    private boolean mListeningKey = false;
    private final Loopers mLoopers;
    private final Timer mEventTimer;
    // Posting checks mRecycled under this lock, so no event is queued once recycle has set it.
    // zh-CN: 投递时在此锁内检查 mRecycled, 因此 recycle 设置它之后不会再有事件入队.
    private final Object mEventLock = new Object();
    private volatile boolean mRecycled = false;
    
    private boolean mListeningNotification = false;
    private boolean mListeningToast = false;

    private int mNotificationBindRetryCount = 0;
    private static final int NOTIFICATION_BIND_MAX_RETRY = 5;
    private static final long NOTIFICATION_BIND_RETRY_DELAY_MS = 400L;
    
    private final ScriptRuntime mScriptRuntime;
    private volatile boolean mInterceptsAllKey = false;
    private KeyInterceptor mKeyInterceptor;
    private final Set<String> mInterceptedKeys = new HashSet<>();

    public final BroadcastEmitter broadcast;

    public Events(Context context, AccessibilityBridge accessibilityBridge, ScriptRuntime runtime) {
        super(runtime.bridges);
        mAccessibilityBridge = accessibilityBridge;
        mContext = context;
        mLoopers = runtime.loopers;
        mScriptRuntime = runtime;
        mEventTimer = runtime.timers.getMainTimer();
        broadcast = new BroadcastEmitter(runtime.bridges, runtime.timers.getMainTimer());
        RuntimeResourceScope scope = runtime.resourceScope;
        scope.own(Stage.EXIT_EVENT, "events.emit(exit)", this::emitExit);
        scope.own(Stage.EVENTS, "events.recycle", this::recycle);
    }

    /**
     * The key listener and the key interceptor of this module are owned by its script runtime, so that the runtime's exit can
     * release them by owner id if recycle missed them (docs/memory/ROADMAP.md P4.2).
     * zh-CN: 本模块的按键监听与按键拦截器属于其脚本运行时, 因此 recycle 遗漏时运行时结束可按 owner id 释放它们 (docs/memory/ROADMAP.md P4.2).
     */
    @Override
    public String getScriptOwnerId() {
        return mScriptRuntime.getOwnerId();
    }

    /**
     * Emits the "exit" event when the script exits (docs/memory/ROADMAP.md P4.1); an exception thrown by a listener is
     * reported to the script console, as before, and does not stop the release steps after it.
     * zh-CN: 脚本结束时发出 "exit" 事件 (docs/memory/ROADMAP.md P4.1); 监听器抛出的异常照旧报告到脚本控制台, 不影响其后的释放步骤.
     */
    private void emitExit() {
        try {
            emit("exit");
        } catch (Throwable e) {
            mScriptRuntime.console.error(String.format("Exception on exit: %s", e));
            throw e;
        }
    }

    public EventEmitter emitter() {
        return new EventEmitter(mBridges);
    }

    public EventEmitter emitter(Thread thread) {
        Timer timer = mScriptRuntime.timers.getTimerForThread(thread);
        return new EventEmitter(mBridges, timer);
    }

    @SuppressWarnings("unused")
    @ScriptInterface
    public EventEmitter emitter(MainThreadProxy mainThreadProxy) {
        return new EventEmitter(mBridges, mScriptRuntime.timers.getMainTimer());
    }

    public void observeKey() {
        if (mListeningKey) {
            return;
        }
        AccessibilityService service = getAccessibilityService();

        // @Dubious by SuperMonster003 on Feb 11, 2022.
        //  ! Condition may be always false?
        //  ! zh-CN: 条件永假?
        //  !
        //  # if ((service.getServiceInfo().flags & AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS) == 0) {
        //  #     throw new ScriptException(mContext.getString(R.string.text_should_enable_key_observing));
        //  # }

        mLoopers.waitWhenIdle(true);
        mListeningKey = true;
        mAccessibilityBridge.ensureServiceStarted();
        // The observer lives in the companion (process-wide key bus), so listening survives a service restart.
        // zh-CN: 观察者位于伴生对象 (进程级按键总线), 因此服务重启后监听依然有效.
        service.getOnKeyObserver().addListener(this);
    }

    /**
     * Delivers an observed event on the main thread of the script, where its timers run, as the documentation of events
     * says. Events were delivered on the main looper of Android, so the listeners of a script without UI mode ran on the
     * UI thread, where the accessibility service also runs: click() blocked it until the app stopped responding, and
     * findOne() was rejected as a blocking call on the UI thread (issue #590). The event is a task of the timer, like
     * JavaScriptEngine.emit, not a timer callback that adds a top call of its own: with the continuation feature each
     * listener is then the top of a coroutine and may suspend, as the listeners on the main looper of a UI-mode script
     * could before (docs/augment/ROADMAP.md Q23). A listener error ends the script as a listener error on that thread does.
     * zh-CN: 在脚本主线程 (其定时器所在线程) 派发观察到的事件, 与 events 文档的描述一致. 原先事件派发到 Android 主 Looper,
     * 非 UI 模式脚本的监听器因此运行在无障碍服务同样所在的 UI 线程: click() 会阻塞该线程直至应用无响应, findOne() 则被当作 UI 线程内的阻塞操作拒绝 (issue #590).
     * 事件作为 timer 的任务投递 (与 JavaScriptEngine.emit 相同), 而非自带一层顶层调用的 timer 回调: 启用 continuation 特性时每个监听器因此都是协程的顶层,
     * 可以挂起, 与此前 UI 模式脚本在主 Looper 上的监听器一样 (docs/augment/ROADMAP.md Q23). 监听器的错误按该线程上监听器错误的方式结束脚本.
     */
    private void postEvent(Runnable action, long delay) {
        synchronized (mEventLock) {
            if (mRecycled || mScriptRuntime.isExiting()) {
                return;
            }
            try {
                mEventTimer.postDelayed(() -> {
                    // Tasks queued before recycle are dropped here; timers.recycle (a later stage) removes the rest.
                    // zh-CN: recycle 之前已入队的任务在此丢弃; 其余由之后阶段的 timers.recycle 移除.
                    if (!mRecycled && !mScriptRuntime.isExiting()) {
                        action.run();
                    }
                }, delay);
            } catch (TimerCallbackRejectedException ignored) {
                // The looper of the script may already have quit during forceStop, before recycle runs.
                // zh-CN: forceStop 时脚本 Looper 可能已退出, 而 recycle 尚未执行.
            }
        }
    }

    private void postEvent(Runnable action) {
        postEvent(action, 0L);
    }

    public void observeTouch() {
        if (mTouchObserver != null) {
            return;
        }
        mLoopers.waitWhenIdle(true);
        mTouchObserver = new TouchObserver(InputEventObserver.getGlobal(mContext));
        mTouchObserver.setOnTouchEventListener(this);
        mTouchObserver.observe();
    }

    public void setKeyInterceptionEnabled(boolean enabled) {
        mInterceptsAllKey = enabled;
        if (mInterceptsAllKey) {
            ensureKeyInterceptor();
        }
    }

    public void setKeyInterceptionEnabled(String key, boolean enabled) {
        if (enabled) {
            mInterceptedKeys.add(key);
            ensureKeyInterceptor();
        } else {
            mInterceptedKeys.remove(key);
        }
    }

    private void ensureKeyInterceptor() {
        if (mKeyInterceptor != null) {
            return;
        }
        mKeyInterceptor = new OwnedKeyInterceptor();
        getAccessibilityService().getKeyInterrupterObserver().addKeyInterrupter(mKeyInterceptor);
    }

    private class OwnedKeyInterceptor implements KeyInterceptor, ScriptOwned {

        @Override
        public boolean onInterceptKeyEvent(@NonNull KeyEvent event) {
            if (mInterceptsAllKey) {
                return true;
            }
            String keyName = KeyEvent.keyCodeToString(event.getKeyCode()).substring(8).toLowerCase(Language.getPrefLanguage().getLocale());
            return mInterceptedKeys.contains(keyName);
        }

        @Override
        public String getScriptOwnerId() {
            return mScriptRuntime.getOwnerId();
        }
    }

    private AccessibilityService getAccessibilityService() {
        mScriptRuntime.accessibilityBridge.ensureServiceStarted();
        AccessibilityService service = mAccessibilityBridge.getService();
        if (service == null) {
            throw new ScriptException(mContext.getString(R.string.error_no_accessibility_service));
        }
        return service;
    }

    public Events onKeyDown(String keyName, Callable listener) {
        on(PREFIX_KEY_DOWN + keyName, listener);
        return this;
    }

    public Events onceKeyDown(String keyName, Callable listener) {
        once(PREFIX_KEY_DOWN + keyName, listener);
        return this;
    }

    public Events removeAllKeyDownListeners(String keyName) {
        removeAllListeners(PREFIX_KEY_DOWN + keyName);
        return this;
    }

    public Events onKeyUp(String keyName, Callable listener) {
        on(PREFIX_KEY_UP + keyName, listener);
        return this;
    }

    public Events onceKeyUp(String keyName, Callable listener) {
        once(PREFIX_KEY_UP + keyName, listener);
        return this;
    }

    public Events removeAllKeyUpListeners(String keyName) {
        removeAllListeners(PREFIX_KEY_UP + keyName);
        return this;
    }

    public Events onTouch(Callable listener) {
        on("touch", listener);
        return this;
    }

    public Events removeAllTouchListeners() {
        removeAllListeners("touch");
        return this;
    }

    public long getTouchEventTimeout() {
        return mTouchEventTimeout;
    }

    public void setTouchEventTimeout(long touchEventTimeout) {
        mTouchEventTimeout = touchEventTimeout;
    }

    public void observeNotification() {
        if (mListeningNotification) {
            return;
        }
        // A packaged app may be built without the notification listener service (docs/inrt-slim/ROADMAP.md P1.5, D7):
        // the settings page would not list it, so say why instead.
        // zh-CN: 打包应用可以不声明通知监听服务 (docs/inrt-slim/ROADMAP.md P1.5, D7): 设置页不会列出它, 因此直接说明原因.
        if (!DeclaredServices.isNotificationListenerServiceDeclared(mContext)) {
            throw new ScriptException(mContext.getString(R.string.error_notification_listener_service_not_declared));
        }
        mListeningNotification = true;
        mLoopers.waitWhenIdle(true);

        if (NotificationListenerService.getInstance() != null) {
            NotificationListenerService.getInstance().addListener(this);
            return;
        }

        // Permission enabled but service not bound (common on some ROMs): try to rebind automatically.
        // zh-CN: 权限已启用但服务未绑定 (在某些 ROM 上常见): 尝试自动重新绑定.
        if (NotificationListenerService.isNotificationListenerEnabled(mContext)) {
            mNotificationBindRetryCount = 0;
            NotificationListenerService.requestRebindIfPossible(mContext);
            retryAttachNotificationListener();
            return;
        }

        // Permission not enabled: guide user to settings page.
        // zh-CN: 权限未启用: 引导用户前往设置页面.
        Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        IntentUtils.startSafely(intent, mContext);
        throw new ScriptException(mContext.getString(R.string.text_notification_service_disabled));
    }

    private void retryAttachNotificationListener() {
        if (!mListeningNotification) {
            return;
        }
        if (NotificationListenerService.getInstance() != null) {
            NotificationListenerService.getInstance().addListener(this);
            return;
        }
        if (mNotificationBindRetryCount++ >= NOTIFICATION_BIND_MAX_RETRY) {
            // Still not bound: last resort, open settings page to let user re-toggle.
            // zh-CN: 仍未绑定: 最后的手段, 打开设置页面让用户重新切换.
            Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            IntentUtils.startSafely(intent, mContext);
            return;
        }
        postEvent(this::retryAttachNotificationListener, NOTIFICATION_BIND_RETRY_DELAY_MS);
    }

    public void removeNotificationObserver() {
        mAccessibilityBridge.getNotificationObserver().removeNotificationListener(this);
        if (NotificationListenerService.getInstance() != null) {
            NotificationListenerService.getInstance().removeListener(this);
        }
        mListeningNotification = false;
        mNotificationBindRetryCount = 0;
        if (!mListeningToast) {
            mLoopers.waitWhenIdle(false);
        }
    }

    public void observeToast() {
        if (mListeningToast) {
            return;
        }
        mAccessibilityBridge.ensureServiceStarted();
        mListeningToast = true;
        mLoopers.waitWhenIdle(true);
        mAccessibilityBridge.getNotificationObserver().addToastListener(this);
    }

    public void removeToastObserver() {
        mAccessibilityBridge.getNotificationObserver().removeToastListener(this);
        mListeningToast = false;
        if (!mListeningNotification) {
            mLoopers.waitWhenIdle(false);
        }
    }

    public Events onNotification(Callable listener) {
        on("notification", listener);
        return this;
    }

    public Events onToast(Callable listener) {
        on("toast", listener);
        return this;
    }

    public void recycle() {
        synchronized (mEventLock) {
            mRecycled = true;
        }
        broadcast.unregister();
        if (mListeningKey) {
            // Companion-level shells: removable whether or not a service instance is alive right now.
            // zh-CN: 伴生对象级外壳: 无论当前是否有服务实例都可移除.
            AccessibilityService.Companion.getKeyObserver().removeListener(this);
            mListeningKey = false;
        }
        if (mTouchObserver != null) {
            mTouchObserver.stop();
        }
        if (mListeningNotification) {
            removeNotificationObserver();
        }
        if (mListeningToast) {
            removeToastObserver();
        }
        if (mKeyInterceptor != null) {
            AccessibilityService.Companion.getKeyInterceptors().removeKeyInterrupter(mKeyInterceptor);
            mKeyInterceptor = null;
        }
        mLoopers.waitWhenIdle(false);
    }

    @Override
    public void onKeyEvent(final int keyCode, @NonNull final KeyEvent event) {
        // Android may recycle the original as soon as onKeyEvent returns. Listeners may retain
        // this independent copy; do not recycle it after delivery either.
        // zh-CN: onKeyEvent 返回后 Android 可能立即回收原事件. 监听器可保存此独立副本, 派发后也不要回收它.
        final KeyEvent snapshot = new KeyEvent(event);
        postEvent(() -> {
            String keyName = KeyEvent.keyCodeToString(keyCode).substring(8).toLowerCase(Language.getPrefLanguage().getLocale());
            emit(keyName, snapshot);
            if (snapshot.getAction() == KeyEvent.ACTION_DOWN) {
                emit(PREFIX_KEY_DOWN + keyName, snapshot);
                emit("key_down", keyCode, snapshot);
            } else if (snapshot.getAction() == KeyEvent.ACTION_UP) {
                emit(PREFIX_KEY_UP + keyName, snapshot);
                emit("key_up", keyCode, snapshot);
            }
            emit("key", keyCode, snapshot);
        });
    }

    @Override
    public void onTouch(final int x, final int y) {
        if (System.currentTimeMillis() - mLastTouchEventMillis < mTouchEventTimeout) {
            return;
        }
        mLastTouchEventMillis = System.currentTimeMillis();
        postEvent(() -> emit("touch", new Point(x, y)));
    }

    public void onNotification(@NonNull final Notification notification) {
        postEvent(() -> emit("notification", notification));
    }

    @Override
    public void onToast(@NonNull final AccessibilityNotificationObserver.Toast toast) {
        postEvent(() -> emit("toast", toast));
    }

    @Override
    public void onGesture(int gestureId) {
        postEvent(() -> {
            String gesture = GESTURES.get(gestureId);
            if (gesture != null) {
                emit("gesture", gesture);
            }
        });
    }
}
