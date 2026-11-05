package org.autojs.autojs.app.tool

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import io.reactivex.Observable
import org.autojs.autojs.AutoJs
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.pref.keys.ConnectionKeys
import org.autojs.autojs.permission.LocalNetworkPermission
import org.autojs.autojs.pluginclient.DevPluginService
import org.autojs.autojs.pluginclient.JsonSocketServer
import org.autojs.autojs.pluginclient.ServerStartFailure
import org.autojs.autojs.ui.devplugin.ServerModeStartFailureDialog
import org.autojs.autojs.util.Observers
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import java.lang.ref.WeakReference

class JsonSocketServerTool(context: Context) : AbstractJsonSocketTool(context) {

    /**
     * The permission request needs the main thread, and starting does not block it (the accept loop runs on IO).
     * Toggled on a background thread, the request threw and the switch turned itself off without a word
     * (docs/feedback-680/ROADMAP.md F19).
     * zh-CN: 权限申请需要主线程, 而启动不会阻塞主线程 (accept 循环在 IO 线程运行). 此前在后台线程切换时申请抛出异常,
     * 开关没有任何提示就自行关闭 (docs/feedback-680/ROADMAP.md F19).
     */
    override val isInMainThread = true

    private var onStartFailure: ((ServerStartFailure) -> Unit)? = null

    override val isConnected
        get() = devPlugin.isServerSocketConnected

    override var isNormallyClosed
        get() = devPlugin.isServerSocketNormallyClosed
        set(state) {
            devPlugin.isServerSocketNormallyClosed = state
        }

    /**
     * Called on the main thread when a start the person asked for fails, or the server it started stops on its own.
     * Without a listener the reason is shown as a toast.
     * zh-CN: 用户要求的启动失败, 或由此启动的服务端自行停止时, 在主线程调用. 没有监听器时以 toast 显示原因.
     */
    fun setOnStartFailure(listener: ((ServerStartFailure) -> Unit)?) {
        onStartFailure = listener
    }

    override fun connect() {
        try {
            LocalNetworkPermission(context).request(explainsDenial = true) { granted ->
                if (granted) startServer(interactive = true) else onPermissionDenied()
            }
        } catch (e: RuntimeException) {
            Log.w(TAG, "server mode could not start", e)
            val failure = ServerStartFailure.classify(e, DevPluginService.Port.AJ_SERVER, LocalNetworkPermission.isGranted(context))
            devPlugin.lastServerStartFailure = failure
            reportFailure(failure, interactive = true)
        }
    }

    private fun onPermissionDenied() {
        val failure = ServerStartFailure.permissionDenied(DevPluginService.Port.AJ_SERVER, context.getString(R.string.error_local_network_permission_required))
        devPlugin.lastServerStartFailure = failure
        onConnectionDialogDismissed.onDismiss(null)
        reportFailure(failure, interactive = true)
    }

    private fun startServer(interactive: Boolean) {
        subscribeServer(devPlugin.enableLocalServer(), interactive)
        isNormallyClosed = false
    }

    private fun reportFailure(failure: ServerStartFailure, interactive: Boolean) {
        val listener = onStartFailure
        if (interactive && listener != null) {
            listener(failure)
        } else {
            ViewUtils.showToast(context, ServerModeStartFailureDialog.message(context, failure), true)
        }
    }

    /**
     * The accept loop keeps its observer until the server stops, so the observer holds this tool (and through it the
     * Activity that built it) only weakly; once the tool is gone, an error still stops the server and shows the
     * message (docs/memory/ROADMAP.md Q54). The loop reports on its IO thread, while the switch and the dialog need
     * the main thread (docs/feedback-680/ROADMAP.md F19).
     * zh-CN: accept 循环在服务端停止前一直持有观察者, 因此观察者只弱引用本工具 (以及经它持有的构造它的 Activity);
     * 工具被回收后, 出错时仍会停止服务端并提示消息 (docs/memory/ROADMAP.md Q54). 循环在 IO 线程报告错误,
     * 而开关与对话框需要主线程 (docs/feedback-680/ROADMAP.md F19).
     *
     * @param interactive The person asked for this start: a failure opens the dialog. Otherwise (restoring on launch)
     * it is a toast. zh-CN: 本次启动由用户发起: 失败时打开对话框. 否则 (启动时恢复) 以 toast 提示.
     */
    @SuppressLint("CheckResult")
    @VisibleForTesting
    internal fun subscribeServer(server: Observable<JsonSocketServer>, interactive: Boolean = true) {
        val appContext = context.applicationContext ?: context
        val toolRef = WeakReference(this)
        server.subscribe(Observers.emptyConsumer()) { error ->
            val service = AutoJs.instance.devPluginService
            val fresh = ServerStartFailure.classify(error, DevPluginService.Port.AJ_SERVER, LocalNetworkPermission.isGranted(appContext))
            // The service records why with more context (whether it was listening); use that unless it is older.
            // zh-CN: 服务记录的原因带有更多上下文 (是否已在监听); 除非它是更早的记录, 否则使用它.
            val failure = service.lastServerStartFailure?.takeIf { it.detail == fresh.detail }
                ?: fresh.also { service.lastServerStartFailure = it }
            GlobalAppContext.post {
                val tool = toolRef.get()
                if (tool != null) {
                    tool.disconnect()
                    tool.reportFailure(failure, interactive)
                } else {
                    service.apply {
                        disconnectJsonSocketServer()
                        isServerSocketNormallyClosed = true
                    }
                    ViewUtils.showToast(appContext, ServerModeStartFailureDialog.message(appContext, failure), true)
                }
            }
        }
    }

    override fun connectIfNotNormallyClosed() {
        if (isNormallyClosed || !ConnectionKeys.SERVER_MODE_RESTORE_ON_LAUNCH.get()) return
        if (LocalNetworkPermission.isGranted(context)) {
            startServer(interactive = false)
        } else {
            // Nothing may ask at launch; the manager shows why server mode stayed off, and the next tap asks.
            // zh-CN: 启动时不得发起申请; 管理器显示服务端模式为何未开启, 下次点按时再申请.
            devPlugin.lastServerStartFailure = ServerStartFailure.permissionDenied(
                DevPluginService.Port.AJ_SERVER,
                context.getString(R.string.error_local_network_permission_required),
            )
        }
    }

    override fun disconnect() {
        devPlugin.disconnectJsonSocketServer()
        isNormallyClosed = true
    }

    override fun dispose() {
        stateDisposable?.dispose()
    }

    private companion object {
        const val TAG = "JsonSocketServerTool"
    }

}
