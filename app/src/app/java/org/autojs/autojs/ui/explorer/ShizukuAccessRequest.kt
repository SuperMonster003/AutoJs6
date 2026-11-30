package org.autojs.autojs.ui.explorer

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import org.autojs.autojs.permission.ShizukuPermission
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import rikka.shizuku.Shizuku

/**
 * Asks for the access of Shizuku and explains a refusal (docs/multi-column/ROADMAP.md P10.2), for the places where the user
 * picks Shizuku as an access method: the access options of the file manager, the privileged backups and the editor of a
 * privileged file.
 *
 * - Shizuku asks the user, who refuses: a message with the reason and the next step (choose Shizuku again).
 * - The user refuses for good ("Deny and don't ask again", a choice Sui offers and Shizuku 13 does not): the message sends
 *   the user to the Shizuku app. Every later request is answered with a refusal and nothing shows, so a later choice opens
 *   the Shizuku app instead, as the Shizuku switch of the drawer does.
 * - Shizuku does not run, is not installed or cannot be asked: [ShizukuPermission.request], which has its own messages.
 *
 * zh-CN: 申请 Shizuku 授权并对拒绝作出说明 (docs/multi-column/ROADMAP.md P10.2), 供用户选择 Shizuku 作为访问方式之处使用: 文件管理器的访问方式, 特权备份, 以及
 * 特权文件的编辑器.
 *
 * - Shizuku 询问后用户拒绝: 提示原因与下一步 (再次选择 Shizuku).
 * - 用户选择拒绝且不再询问 (Sui 提供该选项, Shizuku 13 没有): 提示到 Shizuku 应用中授权. 此后的每次申请都直接得到拒绝的答复而不显示任何界面, 因此再次选择时
 *   改为打开 Shizuku 应用, 与抽屉的 Shizuku 开关一致.
 * - Shizuku 未运行, 未安装或无法询问: 使用 [ShizukuPermission.request], 它有自己的提示.
 */
internal class ShizukuAccessRequest(
    val backend: Backend,
    private val post: (() -> Unit) -> Unit,
    private val showMessage: (Int) -> Unit,
) {

    /** For a [context] that can show a toast; [cancel] releases it. zh-CN: 使用可以显示 toast 的 [context]; [cancel] 后不再持有它. */
    constructor(context: Context, backend: Backend = ShizukuBackend(context)) : this(
        backend,
        post = { action -> Handler(Looper.getMainLooper()).post(action) },
        showMessage = { message -> ViewUtils.showToast(context, message, true) },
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

        /** The way without a question: messages, or the Shizuku app. zh-CN: 不询问的方式: 给出提示, 或打开 Shizuku 应用. */
        fun requestInShizuku()
    }

    private var question: Any? = null

    /**
     * Asks unless the access is granted already. [onAnswer] comes with the answer of the user; it does not come when nobody
     * is asked, where the access may still be granted in the Shizuku app.
     *
     * zh-CN: 尚未授权时询问. 用户答复后以其结果调用 [onAnswer]; 没有询问用户时不调用, 此时仍可能在 Shizuku 应用中授权.
     */
    fun start(onAnswer: (granted: Boolean) -> Unit) {
        cancel()
        when {
            backend.isGranted -> onAnswer(true)
            !backend.canAsk -> backend.requestInShizuku()
            !backend.isRefusedForGood -> ask(onAnswer)
            // Sui has no app to open. zh-CN: Sui 没有可打开的应用.
            backend.isInstalled -> backend.requestInShizuku()
            else -> showMessage(R.string.text_explorer_access_shizuku_denied_for_good)
        }
    }

    private fun ask(onAnswer: (Boolean) -> Unit) {
        val asked = Any()
        question = asked
        runCatching {
            backend.ask { granted ->
                post {
                    if (question === asked) {
                        cancel()
                        if (!granted) showMessage(refusal(backend.isRefusedForGood))
                        onAnswer(granted)
                    }
                }
            }
        }.onFailure {
            cancel()
            backend.requestInShizuku()
        }
    }

    fun cancel() {
        question = null
        backend.stop()
    }

    private class ShizukuBackend(private val context: Context) : Backend {

        private var listener: Shizuku.OnRequestPermissionResultListener? = null

        override val isInstalled get() = WrappedShizuku.isInstalled(context)
        override val isRunning get() = WrappedShizuku.isRunning()
        override val canAsk get() = isRunning && !Shizuku.isPreV11()
        override val isGranted get() = ShizukuPermission(context).has()
        override val isRefusedForGood get() = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)

        override fun ask(onResult: (Boolean) -> Unit) {
            stop()
            listener = Shizuku.OnRequestPermissionResultListener { requestCode, result ->
                if (requestCode == REQUEST_CODE) onResult(result == PackageManager.PERMISSION_GRANTED)
            }.also(Shizuku::addRequestPermissionResultListener)
            Shizuku.requestPermission(REQUEST_CODE)
        }

        override fun stop() {
            listener?.let(Shizuku::removeRequestPermissionResultListener)
            listener = null
        }

        override fun requestInShizuku() {
            ShizukuPermission(context).request()
        }
    }

    companion object {
        private const val REQUEST_CODE = 0x6458

        /** The message of a refusal, [forGood] or not. zh-CN: 拒绝 (是否不再询问为 [forGood]) 的提示. */
        fun refusal(forGood: Boolean) =
            if (forGood) R.string.text_explorer_access_shizuku_denied_for_good else R.string.text_explorer_access_shizuku_denied
    }
}
