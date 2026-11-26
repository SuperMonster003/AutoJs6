package org.autojs.autojs.core.plugin.python

/**
 * The [org.autojs.autojs.execution.ExecutionConfig] argument keys of a Python execution: `ScriptLaunchSourceFactory` sets them
 * for a Python project in the shared source set, `PythonExecutionInputPolicy` reads them in the app flavor
 * (docs/inrt-slim/ROADMAP.md P6.12, D40).
 * zh-CN: Python 执行的 [org.autojs.autojs.execution.ExecutionConfig] 参数键: 共用源集中的 `ScriptLaunchSourceFactory` 为 Python 项目设置,
 * app 风味中的 `PythonExecutionInputPolicy` 读取 (docs/inrt-slim/ROADMAP.md P6.12, D40).
 */
internal object PythonExecutionArguments {

    /** The standard input snapshot. zh-CN: 标准输入快照. */
    const val STDIN_SNAPSHOT = "autojs6.python.stdinSnapshot"

    /** The entry mode, `file` or `module`. zh-CN: 入口模式, `file` 或 `module`. */
    const val ENTRY_MODE = "autojs6.python.entryMode"

}
