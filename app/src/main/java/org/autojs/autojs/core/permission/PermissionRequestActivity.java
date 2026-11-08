package org.autojs.autojs.core.permission;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.autojs.autojs.permission.Base;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Transparent activity that asks Android for runtime permissions. Started by {@link Permissions#requestPermissions(Context, String[])}
 * it only asks; started by {@link #request(Context, String[], Listener)} it also reports to a listener (3-Slate Studio roadmap
 * appendix D Q123 (b), the microphone gate of the script recordings).
 * <p>
 * zh-CN: 向 Android 申请运行时权限的透明 Activity. 经 {@link Permissions#requestPermissions(Context, String[])} 启动时只申请;
 * 经 {@link #request(Context, String[], Listener)} 启动时还向监听器报告结果 (3-Slate Studio 路线图附录 D Q123 (b), 脚本录制的麦克风权限门).
 */
public class PermissionRequestActivity extends Activity {

    public static final String EXTRA_PERMISSIONS = "permissions";
    public static final String EXTRA_REQUEST_ID = "request_id";

    /**
     * Progress of a request started by {@link #request(Context, String[], Listener)}, called on the main thread.
     * <p>
     * zh-CN: 经 {@link #request(Context, String[], Listener)} 启动的请求的进展, 在主线程回调.
     */
    public interface Listener {

        /** The activity was created (again after a configuration change). zh-CN: Activity 已创建 (配置变化后会再次回调). */
        void onShown();

        /** The request ended: answered, or the activity closed without an answer; called once. zh-CN: 请求已结束: 已作答, 或 Activity 未作答即关闭; 只回调一次. */
        void onEnded();

    }

    // Entries leave on the result, on the final destroy or when withdrawn, so no request outlives its activity.
    // zh-CN: 条目在得到结果, 最终销毁或被撤回时移除, 不会比其 Activity 存活更久.
    private static final Map<String, Listener> sListeners = new ConcurrentHashMap<>();
    private static final Map<String, WeakReference<PermissionRequestActivity>> sActivities = new ConcurrentHashMap<>();

    @Nullable
    private String mRequestId;

    /**
     * Starts a request for {@code permissions} and reports it to {@code listener}; the returned action withdraws it
     * (closes the activity, no further listener call). Throws when Android refuses to start the activity; Android may
     * also drop a start from the background silently, so callers time out on {@link Listener#onShown()}.
     * <p>
     * zh-CN: 申请 {@code permissions} 并向 {@code listener} 报告; 返回的操作用于撤回 (关闭 Activity, 之后不再回调). Android 拒绝启动时抛出;
     * Android 也可能静默丢弃从后台的启动, 因此调用方以 {@link Listener#onShown()} 计时.
     */
    @NonNull
    public static Runnable request(@NonNull Context context, @NonNull String[] permissions, @NonNull Listener listener) {
        String id = UUID.randomUUID().toString();
        sListeners.put(id, listener);
        Intent intent = new Intent(context, PermissionRequestActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_PERMISSIONS, permissions)
                .putExtra(EXTRA_REQUEST_ID, id);
        try {
            context.startActivity(intent);
        } catch (RuntimeException e) {
            sListeners.remove(id);
            throw e;
        }
        return () -> withdraw(id);
    }

    private static void withdraw(String id) {
        sListeners.remove(id);
        WeakReference<PermissionRequestActivity> ref = sActivities.remove(id);
        new Handler(Looper.getMainLooper()).post(() -> {
            PermissionRequestActivity activity = ref != null ? ref.get() : null;
            if (activity != null && !activity.isFinishing()) {
                activity.finish();
            }
        });
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String[] permissions = getIntent().getStringArrayExtra(EXTRA_PERMISSIONS);
        mRequestId = getIntent().getStringExtra(EXTRA_REQUEST_ID);
        Listener listener = mRequestId != null ? sListeners.get(mRequestId) : null;
        if (mRequestId != null && listener == null) {
            // Withdrawn before Android started this activity. zh-CN: 在 Android 启动本 Activity 之前已被撤回.
            mRequestId = null;
            finish();
            return;
        }
        if (permissions == null || permissions.length == 0) {
            finish();
            return;
        }
        if (listener != null) {
            sActivities.put(mRequestId, new WeakReference<>(this));
            listener.onShown();
        }
        // A recreated activity receives the pending result instead of asking again. zh-CN: 重建的 Activity 接收未完成的结果, 不再次申请.
        if (savedInstanceState == null) {
            requestPermissions(permissions, Base.REQUEST_CODE);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        end();
        finish();
    }

    @Override
    protected void onDestroy() {
        if (!isChangingConfigurations()) {
            end();
        }
        super.onDestroy();
    }

    private void end() {
        String id = mRequestId;
        if (id == null) return;
        mRequestId = null;
        sActivities.remove(id);
        Listener listener = sListeners.remove(id);
        if (listener != null) {
            listener.onEnded();
        }
    }

}
