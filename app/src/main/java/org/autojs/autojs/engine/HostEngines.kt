package org.autojs.autojs.engine

import android.content.Context
import org.autojs.autojs.core.console.GlobalConsole
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.ScriptExecutionListener
import org.autojs.autojs.script.ScriptSource

/**
 * The script engines that only AutoJs6 has, as the code shared with packaged applications reaches them
 * (docs/inrt-slim/ROADMAP.md S2, D40, D53, D58; P6.12, P6.23, P6.27): the Python, Lua, QuickJS and AutoJs4 Runtime plugin
 * engines and the JVM source engine (`.java` / `.kt` files), the failure texts of their runtimes, the checks before an
 * interactive run, the explicit run of a JVM source file, and the sizes of their process-wide tables for the memory gate. Their clients are in the app flavor only. The shared source set holds only [Delegate], whose defaults
 * ([PACKAGED_APP]) register none of these engines, so a packaged application that reaches one of them fails with the
 * "only available in AutoJs6" message (`ScriptEngineManager.createEngineOfSourceOrThrow`, P6.10). The app flavor registers
 * its engines at start-up ([register], called from `FlavorRegistrations` before `AutoJs` builds its engine manager).
 *
 * zh-CN: 打包应用与宿主共用的代码所用到的只有 AutoJs6 才有的脚本引擎 (docs/inrt-slim/ROADMAP.md S2, D40, D53, D58; P6.12, P6.23,
 * P6.27): Python, Lua, QuickJS 与 AutoJs4 Runtime 插件引擎以及 JVM 源码引擎 (`.java` / `.kt` 文件), 其运行时的失败文案, 交互运行前的检查,
 * JVM 源码文件的显式运行, 以及供内存门禁使用的进程级表的大小.
 * 它们的客户端只在 app 风味中. 共用源集只有 [Delegate], 其默认值 ([PACKAGED_APP]) 不登记这些引擎, 因此打包应用走到其中之一时以
 * "只在 AutoJs6 中可用" 的消息失败 (`ScriptEngineManager.createEngineOfSourceOrThrow`, P6.10). app 风味在启动时登记其引擎
 * ([register], 由 `FlavorRegistrations` 在 `AutoJs` 创建引擎管理器之前调用).
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
object HostEngines {

    interface Delegate {

        /**
         * Registers the engines of this flavor with [manager]; [globalConsole] gives the console when an engine is created.
         * zh-CN: 向 [manager] 登记本风味的引擎; [globalConsole] 在创建引擎时给出控制台.
         */
        fun registerEngines(manager: ScriptEngineManager, context: Context, globalConsole: () -> GlobalConsole) = Unit

        /**
         * The message of [failure], the exception a script ended with, for the console and the editor; the message of the
         * exception itself unless a runtime of this flavor has a text of its own for it.
         * zh-CN: 脚本以之结束的异常 [failure] 在控制台与编辑器中的消息; 除非本风味的某个运行时对它有专门的文案, 否则即异常自身的消息.
         */
        fun failureMessage(context: Context, failure: Throwable): String? = failure.message

        /**
         * Before an interactive run of [source]: false when the run must not start (the plugin it needs is missing and the
         * user was told so).
         * zh-CN: 交互运行 [source] 之前: 不可开始运行时为 false (所需的插件没有安装, 并已告知用户).
         */
        fun ensureInteractiveLaunch(context: Context, source: ScriptSource): Boolean = true

        /**
         * Runs [source] outside the engine manager when this flavor runs it so (a JVM source file, P6.27: the explicit run
         * checks the provider plugin and the experimental gate first), or null to run it with the engine manager as usual.
         * A packaged app returns null, so a JVM source file reaches the engine manager, which has no JVM source engine there
         * and ends the run with the "only available in AutoJs6" message (P6.10).
         * zh-CN: 本风味以引擎管理器之外的方式运行 [source] 时 (JVM 源码文件, P6.27: 显式运行先检查提供方插件与实验开关) 运行它,
         * 否则返回 null, 照常由引擎管理器运行. 打包应用返回 null, 因此 JVM 源码文件交给引擎管理器, 而打包应用中没有 JVM 源码引擎,
         * 运行以 "只在 AutoJs6 中可用" 的消息结束 (P6.10).
         */
        fun executeExplicitly(source: ScriptSource, listener: ScriptExecutionListener?, config: ExecutionConfig): ScriptExecution? = null

        /**
         * Grants an interactive run of a script of [engineName] what only a run the user started may do (interactive input,
         * long running execution), recorded in [config].
         * zh-CN: 授予由用户发起的 [engineName] 脚本交互运行只有此类运行才能做的事 (交互输入, 长时运行), 记录在 [config] 中.
         */
        fun authorizeInteractiveExecution(config: ExecutionConfig, context: Context, engineName: String) = Unit

        /**
         * Adds the sizes of the process-wide tables of the engines of this flavor to [counts] (`StaticRegistries.bridgeCounts`).
         * zh-CN: 把本风味引擎的进程级表的大小加进 [counts] (`StaticRegistries.bridgeCounts`).
         */
        fun addBridgeCounts(counts: MutableMap<String, Int>) = Unit

    }

    /** A packaged application: none of these engines. zh-CN: 打包应用: 没有这些引擎. */
    @JvmField
    val PACKAGED_APP: Delegate = object : Delegate {}

    @Volatile
    private var current: Delegate = PACKAGED_APP

    /** The registered engines, [PACKAGED_APP] in a packaged application. zh-CN: 已登记的引擎, 打包应用中为 [PACKAGED_APP]. */
    @JvmStatic
    val delegate: Delegate
        get() = current

    /** Called by the app flavor with its engines. zh-CN: 由 app 风味以其引擎调用. */
    @JvmStatic
    fun register(delegate: Delegate) {
        current = delegate
    }

}
