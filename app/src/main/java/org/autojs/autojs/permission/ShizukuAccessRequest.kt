package org.autojs.autojs.permission

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.VisibleForTesting
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import rikka.shizuku.Shizuku
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicInteger

/**
 * Asks for the access of Shizuku and explains a refusal (docs/multi-column/ROADMAP.md P10.2, P14.1), for the places where
 * the user picks Shizuku: the access options of the file manager, the privileged backups, the editor of a privileged file,
 * and, through [ShizukuPermission], the switch of the drawer, the accessibility service manager and the guide of the
 * restricted settings, which packaged apps have as well. A script that asks gets the answer itself (Q47).
 *
 * - Shizuku asks the user, who refuses: a message with the reason and the next step (choose Shizuku again).
 * - The user refuses for good ("Deny and don't ask again", a choice Sui offers and Shizuku 13 does not): the message sends
 *   the user to the Shizuku app. Every later request is answered with a refusal and nothing shows, so a later choice opens
 *   the Shizuku app instead.
 * - Shizuku does not run, is not installed or cannot be asked: [Backend.requestInShizuku], which has its own messages.
 *
 * zh-CN: 申请 Shizuku 授权并对拒绝作出说明 (docs/multi-column/ROADMAP.md P10.2, P14.1), 供用户选择 Shizuku 之处使用: 文件管理器的访问方式, 特权备份,
 * 特权文件的编辑器, 以及经 [ShizukuPermission] 的抽屉开关, 无障碍服务管理与受限设置引导 (打包应用也有). 脚本自己申请的, 结果只交给脚本 (Q47).
 *
 * - Shizuku 询问后用户拒绝: 提示原因与下一步 (再次选择 Shizuku).
 * - 用户选择拒绝且不再询问 (Sui 提供该选项, Shizuku 13 没有): 提示到 Shizuku 应用中授权. 此后的每次申请都直接得到拒绝的答复而不显示任何界面, 因此再次选择时
 *   改为打开 Shizuku 应用.
 * - Shizuku 未运行, 未安装或无法询问: 使用 [Backend.requestInShizuku], 它有自己的提示.
 */
internal class ShizukuAccessRequest(
    val backend: Backend,
    private val post: (() -> Unit) -> Unit,
    private val showMessage: (Int) -> Unit,
) {

    /** For a [context] that can show a toast; [cancel] releases it. zh-CN: 使用可以显示 toast 的 [context]; [cancel] 后不再持有它. */
    constructor(context: Context, backend: Backend = backendFactory(context)) : this(
        backend,
        post = ::postToMain,
        showMessage = { message -> ViewUtils.showToast(context, messageText(context, message), true) },
    )

    /** What Shizuku knows and does; replaced in tests. zh-CN: Shizuku 的状态与操作; 测试中可替换. */
    interface Backend {
        val isInstalled: Boolean
        val isRunning: Boolean

        /** Whether the running Shizuku can ask the user. zh-CN: 正在运行的 Shizuku 能否询问用户. */
        val canAsk: Boolean
        val isGranted: Boolean
        val isRefusedForGood: Boolean

        /** Asks the user; [onResult] comes once unless [stop] is called before. zh-CN: 询问用户; 除非先调用了 [stop], [onResult] 会被调用一次. */
        fun ask(onResult: (granted: Boolean) -> Unit)
        fun stop()

        /**
         * The way without a question: messages, or the Shizuku app; whether the app was opened.
         * zh-CN: 不询问的方式: 给出提示, 或打开 Shizuku 应用; 返回是否打开了应用.
         */
        fun requestInShizuku(): Boolean

        /** Opens the Shizuku app as it is, or says that it is not installed. zh-CN: 打开 Shizuku 应用, 未安装时给出提示. */
        fun openShizuku()
    }

    @Volatile
    private var question: Any? = null

    /**
     * Asks unless the access is granted already; whether the Shizuku app was opened instead. [onAnswer] comes with the
     * answer of the user; it does not come when nobody is asked, where the access may still be granted in the Shizuku app.
     *
     * zh-CN: 尚未授权时询问; 返回是否改为打开了 Shizuku 应用. 用户答复后以其结果调用 [onAnswer]; 没有询问用户时不调用, 此时仍可能在 Shizuku 应用中授权.
     */
    fun start(onAnswer: (granted: Boolean) -> Unit): Boolean {
        cancel()
        return when {
            backend.isGranted -> false.also { onAnswer(true) }
            !backend.canAsk -> backend.requestInShizuku()
            !backend.isRefusedForGood -> ask(onAnswer)
            // Sui has no app to open. zh-CN: Sui 没有可打开的应用.
            backend.isInstalled -> backend.requestInShizuku()
            else -> false.also { showMessage(R.string.text_shizuku_access_denied_for_good) }
        }
    }

    private fun ask(onAnswer: (Boolean) -> Unit): Boolean {
        val asked = Any()
        question = asked
        return runCatching {
            backend.ask { granted ->
                post {
                    if (question === asked) {
                        cancel()
                        if (!granted) showMessage(refusal(backend.isRefusedForGood))
                        onAnswer(granted)
                    }
                }
            }
            false
        }.getOrElse {
            cancel()
            backend.requestInShizuku()
        }
    }

    fun cancel() {
        question = null
        backend.stop()
    }

    // The context is held weakly: Shizuku keeps the listener of a question that is never answered.
    // zh-CN: 只弱引用 context: 没有得到答复的询问, 其监听器会留在 Shizuku 里.
    private class ShizukuBackend(context: Context) : Backend {

        private val reference = WeakReference(context)
        private val context get() = reference.get() ?: GlobalAppContext.get()

        @Volatile
        private var listener: Shizuku.OnRequestPermissionResultListener? = null

        override val isInstalled get() = WrappedShizuku.isInstalled(context)
        override val isRunning get() = WrappedShizuku.isRunning()
        override val canAsk get() = isRunning && !Shizuku.isPreV11()
        override val isGranted get() = WrappedShizuku.hasPermission() && WrappedShizuku.isRunning()
        override val isRefusedForGood get() = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)

        override fun ask(onResult: (Boolean) -> Unit) {
            stop()
            val asked = requestCodes.incrementAndGet()
            listener = Shizuku.OnRequestPermissionResultListener { requestCode, result ->
                if (requestCode == asked) onResult(result == PackageManager.PERMISSION_GRANTED)
            }.also(Shizuku::addRequestPermissionResultListener)
            Shizuku.requestPermission(asked)
        }

        override fun stop() {
            listener?.let(Shizuku::removeRequestPermissionResultListener)
            listener = null
        }

        override fun requestInShizuku(): Boolean {
            val context = context
            return when {
                !WrappedShizuku.isInstalled(context) -> false.also { ViewUtils.showToast(context, R.string.error_shizuku_is_not_installed) }
                Shizuku.isPreV11() -> false.also { ViewUtils.showToast(context, R.string.error_shizuku_version_is_not_supported) }
                WrappedShizuku.configWithContext(context, true) != null -> true
                else -> false.also { ViewUtils.showToast(context, R.string.error_failed_to_grant_shizuku_access) }
            }
        }

        override fun openShizuku() {
            val context = context
            if (WrappedShizuku.isInstalled(context)) WrappedShizuku.configWithContext(context)
            else ViewUtils.showToast(context, R.string.error_shizuku_is_not_installed)
        }
    }

    companion object {

        private val requestCodes = AtomicInteger(0x64580000)

        /** Replaced in tests. zh-CN: 测试中可替换. */
        @VisibleForTesting
        @Volatile
        var backendFactory: (Context) -> Backend = ::ShizukuBackend

        /**
         * A request nobody has to cancel: once the user is asked, nothing of it holds [context] (a page that may be
         * recreated or gone by the time the user answers), and the refusal is explained all the same.
         *
         * zh-CN: 不需要由谁取消的申请: 询问用户之后不再持有 [context] (用户答复时该页面可能已重建或关闭), 被拒绝时仍会给出说明.
         */
        fun detached(context: Context): ShizukuAccessRequest {
            val appContext = context.applicationContext
            val messages = listOf(false, true).map(::refusal).associateWith { messageText(context, it) }
            return ShizukuAccessRequest(backendFactory(context), ::postToMain) { message ->
                ViewUtils.showToast(appContext, messages.getValue(message), true)
            }
        }

        /** The message of a refusal, [forGood] or not. zh-CN: 拒绝 (是否不再询问为 [forGood]) 的提示. */
        fun refusal(forGood: Boolean) =
            if (forGood) R.string.text_shizuku_access_denied_for_good else R.string.text_shizuku_access_denied

        /** The text of [message], naming the app as the Shizuku app lists it. zh-CN: [message] 的文字, 应用名称与 Shizuku 应用中列出的一致. */
        fun messageText(context: Context, message: Int): String = context.getString(message, appName(context))

        fun appName(context: Context): String =
            runCatching { context.applicationInfo.loadLabel(context.packageManager).toString() }.getOrNull()?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.app_name)

        private fun postToMain(action: () -> Unit) {
            Handler(Looper.getMainLooper()).post(action)
        }
    }
}
