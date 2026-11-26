package org.autojs.autojs.core.plugin.guide

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.asContextElement
import kotlinx.coroutines.withContext
import org.autojs.autojs.AutoJs
import org.autojs.autojs.HostUi
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.guide.MissingPluginGuideLedger.Offer
import org.autojs.autojs.core.plugin.guide.MissingPluginGuideLedger.Plugin
import org.autojs.autojs.core.plugin.guide.MissingPluginGuideLedger.Run
import org.autojs.autojs.runtime.api.shell.ShellPipes
import org.autojs.autojs.util.DialogUtils.showAdaptive
import org.autojs.autojs.util.DialogUtils.widgetThemeColor
import org.autojs.autojs.util.NotificationUtils
import org.autojs.autojs6.BuildConfig
import org.autojs.autojs6.R
import org.mozilla.javascript.JavaScriptException
import org.mozilla.javascript.Scriptable
import org.mozilla.javascript.ScriptableObject
import org.mozilla.javascript.WrappedException
import org.mozilla.javascript.Wrapper
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap

/**
 * The host-wide guide for a script that needs a plugin which is not available (docs/feedback-680/ROADMAP.md P5.1, T7).
 *
 * A module that fails because its plugin is missing passes the error through [missing] where it is built. The error is
 * tagged with the plugins, and when the failing thread runs a Rhino script the guide is reported for that script's
 * runtime at once, so that a script catching the error still gets it. Errors that reach the script engine service
 * uncaught are looked up again by [onScriptFailure], which covers failures on threads without a script (coroutines,
 * bridges, non-Rhino engines). Each run is guided at most once (see [MissingPluginGuideLedger]).
 *
 * The guide is a dialog over the resumed activity of this app, with "Install" (the plugin install wizard, these plugins
 * selected), "Not again until restart" and "Dismiss". With no resumed activity it is a notification that opens the wizard,
 * and a line in the global console whose "Install" opens the wizard as well (P5.4, see [MissingPluginConsoleLink]), so the
 * guide is not lost without notification permission. The error itself and the script API behave as before.
 *
 * zh-CN: 宿主统一的缺插件引导: 脚本需要的插件不可用时显示 (docs/feedback-680/ROADMAP.md P5.1, T7).
 *
 * 因插件缺失而失败的模块在构造错误处让错误经过 [missing]. 错误被标记上所需插件; 失败线程正在运行 Rhino 脚本时立即为该脚本的运行时上报引导,
 * 这样脚本即使捕获了错误也能看到引导. 未被捕获而到达脚本引擎服务的错误由 [onScriptFailure] 再查一次, 覆盖没有脚本的线程 (协程, 桥接,
 * 非 Rhino 引擎) 上的失败. 每次运行最多引导一次 (见 [MissingPluginGuideLedger]).
 *
 * 引导是本应用前台页面上的对话框, 按钮为 "去安装" (插件安装向导, 预选这些插件), "本次不再提示" 与 "关闭". 没有前台页面时改为通知,
 * 点按打开向导, 同时在全局控制台打印一行, 其中的 "去安装" 同样打开向导 (P5.4, 见 [MissingPluginConsoleLink]), 这样没有通知权限时引导也不会丢失.
 * 错误本身与脚本 API 的行为不变.
 */
object MissingPluginGuide {

    private const val TAG = "MissingPluginGuide"

    private const val OFFICIAL_PREFIX = "io.github.supermonster003.autojs6.plugin."

    private const val CHANNEL_ID = "missing_plugin_guide"

    private const val NOTIFICATION_ID = 0x680_5001

    /** Lets reports that arrive together (several modules failing in a row) join one guide. zh-CN: 让一同到达的上报 (多个模块接连失败) 并入同一个引导. */
    private const val PRESENT_DELAY_MILLIS = 400L

    private const val MAX_CAUSE_DEPTH = 16

    private val ledger = MissingPluginGuideLedger()

    // Errors tagged by missing() -> their plugins; values do not reference the key.
    // zh-CN: 经 missing() 标记的错误 -> 其所需插件; 值不引用键.
    private val tags: MutableMap<Throwable, List<Plugin>> = Collections.synchronizedMap(WeakHashMap())

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** The package name of the official plugin ending with [suffix]. zh-CN: 以 [suffix] 结尾的官方插件包名. */
    @JvmStatic
    fun official(suffix: String) = OFFICIAL_PREFIX + suffix

    /**
     * A plugin to guide for; its title comes from the install wizard catalog, else [fallbackTitle], else the package name.
     * zh-CN: 要引导的插件; 标题取自安装向导目录, 其次为 [fallbackTitle], 再次为包名.
     */
    @JvmStatic
    @JvmOverloads
    fun plugin(packageName: String, fallbackTitle: String? = null) = Plugin(
        packageName = packageName,
        title = PluginInstallWizardCatalog.find(packageName)?.fallbackTitle?.let(::displayTitle)
            ?: fallbackTitle?.takeIf { it.isNotBlank() } ?: packageName,
    )

    // The catalog spells the "3-Xxx" plugins as "Three Xxx"; the plugins and their index entries are named "3-Xxx".
    // zh-CN: 目录把 "3-Xxx" 插件写作 "Three Xxx"; 插件及其索引条目名为 "3-Xxx".
    internal fun displayTitle(catalogTitle: String) =
        if (catalogTitle.startsWith("Three ")) "3-" + catalogTitle.removePrefix("Three ") else catalogTitle

    /**
     * Tags [error] with [plugins] and reports them for the Rhino script running on this thread, if any; returns [error]
     * (`throw MissingPluginGuide.missing(error, plugin)`). Any thread.
     * zh-CN: 为 [error] 标记 [plugins], 并为当前线程上运行的 Rhino 脚本 (如有) 上报; 返回 [error] (`throw MissingPluginGuide.missing(error, plugin)`). 可在任意线程调用.
     */
    @JvmStatic
    fun <T : Throwable> missing(error: T, vararg plugins: Plugin): T {
        if (plugins.isEmpty()) return error
        val list = plugins.toList()
        tags[error] = list
        if (quiet.get() != true) ShellPipes.currentRuntime()?.let { report(it, list) }
        return error
    }

    // Set while an availability probe runs: a probe turns the failure into a result, so the script never sees it.
    // zh-CN: 可用性探测运行期间置位: 探测把失败变成结果, 脚本看不到该失败.
    private val quiet = ThreadLocal<Boolean?>()

    /**
     * Runs the availability probe [block] without reporting the failures built in it right away (they are still tagged).
     * zh-CN: 运行可用性探测 [block], 其中构造的失败不立即上报 (仍会标记).
     */
    suspend fun <T> quietly(block: suspend () -> T): T = withContext(quiet.asContextElement(true)) { block() }

    /**
     * Called by the script engine service when a run ends with [error]; [runKey] is the runtime of the run, else its
     * engine. Reports the plugins [error] (or one of its causes) was tagged with. Any thread.
     * zh-CN: 运行以 [error] 结束时由脚本引擎服务调用; [runKey] 为该运行的运行时, 否则为其引擎. 上报 [error] (或其某个原因) 被标记的插件. 可在任意线程调用.
     */
    @JvmStatic
    fun onScriptFailure(runKey: Any?, error: Throwable?) {
        runKey ?: return
        val plugins = taggedPlugins(error) ?: return
        report(runKey, plugins)
    }

    /**
     * Reports the plugins [error] (or one of its causes) was tagged with for the run of [runtime]. For modules that
     * tag a failure off the script thread and hand it to the script converted (mail), so a caught failure still
     * guides like one tagged on the script thread. Any thread.
     * zh-CN: 为 [runtime] 的运行上报 [error] (或其某个原因) 被标记的插件. 用于在脚本线程之外标记失败, 再转换后交给脚本的模块 (mail),
     * 这样被捕获的失败也与在脚本线程上标记的失败一样给出引导. 可在任意线程调用.
     */
    @JvmStatic
    fun reportTagged(runtime: Any, error: Throwable?) = onScriptFailure(runtime, error)

    /** Reports [plugins] for the run [runKey] (see [MissingPluginGuideLedger]). Any thread. zh-CN: 为运行 [runKey] 上报 [plugins] (见 [MissingPluginGuideLedger]). 可在任意线程调用. */
    @JvmStatic
    fun report(runKey: Any, plugins: Collection<Plugin>) {
        // A packaged app has no Plugin center. zh-CN: 打包应用没有插件中心.
        if (BuildConfig.isInrt) return
        val (run, offer) = ledger.offer(runKey, plugins) ?: return
        when (offer) {
            Offer.NONE -> Unit
            Offer.PRESENT -> mainHandler.postDelayed({ present(run) }, PRESENT_DELAY_MILLIS)
            Offer.REFRESH -> mainHandler.post { refresh(run) }
        }
    }

    internal fun taggedPlugins(error: Throwable?): List<Plugin>? {
        val seen = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
        val queue = ArrayDeque<Throwable>()
        error?.let(queue::addLast)
        while (queue.isNotEmpty() && seen.size < MAX_CAUSE_DEPTH) {
            val current = queue.removeFirst()
            if (!seen.add(current)) continue
            tags[current]?.let { return it }
            current.cause?.let(queue::addLast)
            if (current is WrappedException) current.wrappedException?.let(queue::addLast)
            if (current is JavaScriptException) javaThrowableOf(current.value)?.let(queue::addLast)
        }
        return null
    }

    private fun javaThrowableOf(value: Any?): Throwable? = when (value) {
        is Throwable -> value
        is Wrapper -> value.unwrap() as? Throwable
        is Scriptable -> runCatching { javaThrowableOf(ScriptableObject.getProperty(value, "javaException")) }.getOrNull()
        else -> null
    }

    // Main thread. Run -> its shown dialog, both sides weak; values do not reference the key.
    // zh-CN: 仅主线程. 运行 -> 其显示中的对话框, 两侧都是弱引用; 值不引用键.
    private val dialogs = WeakHashMap<Run, WeakReference<MaterialDialog>>()

    private fun present(run: Run) {
        val plugins = ledger.pluginsOf(run)
        if (plugins.isEmpty()) return ledger.finish(run)
        val activity = runCatching { AutoJs.instance.appUtils.currentActivity }.getOrNull()
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            val shown = runCatching { showDialog(activity, run, plugins) }
                .onFailure { Log.w(TAG, "Missing plugin dialog failed, falling back to a notification", it) }
                .isSuccess
            if (shown) return
        }
        val context = GlobalAppContext.get()
        printConsoleLine(context, plugins)
        notify(context, plugins)
        ledger.finish(run)
    }

    // The global console is what the log page and the floating console show; the line survives in the persisted log (P4.4).
    // zh-CN: 全局控制台即日志页与悬浮控制台显示的内容; 该行也随持久化的日志保留 (P4.4).
    private fun printConsoleLine(context: Context, plugins: List<Plugin>) {
        runCatching {
            val line = MissingPluginConsoleLink.line(MissingPluginConsoleLink.languageContext(context), plugins)
            AutoJs.instance.globalConsole.println(Log.WARN, line)
        }.onFailure { Log.w(TAG, "Missing plugin console line failed", it) }
    }

    private fun refresh(run: Run) {
        val dialog = dialogs[run]?.get() ?: return
        val plugins = ledger.pluginsOf(run)
        runCatching { dialog.setContent(contentOf(dialog.context, plugins)) }
    }

    private fun showDialog(activity: Activity, run: Run, plugins: List<Plugin>) {
        val dialog = MaterialDialog.Builder(activity)
            .title(R.string.text_missing_plugin_guide_title)
            .content(contentOf(activity, plugins))
            .neutralText(R.string.dialog_button_missing_plugin_guide_suppress)
            .neutralColorRes(R.color.dialog_button_hint)
            .onNeutral { _, _ -> ledger.suppress(ledger.pluginsOf(run).map { it.packageName }) }
            .negativeText(R.string.dialog_button_dismiss)
            .negativeColorRes(R.color.dialog_button_default)
            .positiveText(R.string.dialog_button_missing_plugin_guide_install)
            .positiveColorRes(R.color.dialog_button_attraction)
            .onPositive { _, _ -> HostUi.delegate.openPluginInstallWizard(activity, ledger.pluginsOf(run).map { it.packageName }) }
            .dismissListener {
                dialogs.remove(run)
                ledger.finish(run)
            }
            .widgetThemeColor()
            .build()
        dialogs[run] = WeakReference(dialog)
        ledger.markShowing(run)
        dialog.showAdaptive()
    }

    private fun contentOf(context: Context, plugins: List<Plugin>) = context.getString(
        R.string.text_missing_plugin_guide_content,
        plugins.joinToString("\n") { "- ${it.title}" },
    )

    private fun notify(context: Context, plugins: List<Plugin>) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            Log.i(TAG, "No notification permission; missing plugins: ${plugins.joinToString { it.packageName }}")
            return
        }
        runCatching {
            NotificationUtils.createNotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.text_missing_plugin_guide_channel_name),
                context.getString(R.string.text_missing_plugin_guide_channel_description),
                NotificationManager.IMPORTANCE_DEFAULT,
                null, null, null, null, null,
            )
            val intent = HostUi.delegate.pluginInstallWizardIntent(context, plugins.map { it.packageName })
                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                ?: return@runCatching
            val pendingIntent = PendingIntent.getActivity(
                context, NOTIFICATION_ID, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val titles = plugins.joinToString(", ") { it.title }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.autojs6_status_bar_icon)
                .setContentTitle(context.getString(R.string.text_missing_plugin_guide_title))
                .setContentText(context.getString(R.string.text_missing_plugin_guide_notification_content, titles))
                .setStyle(NotificationCompat.BigTextStyle().bigText(contentOf(context, plugins)))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }.onFailure { Log.w(TAG, "Missing plugin notification failed", it) }
    }

}
