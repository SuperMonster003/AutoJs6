package org.autojs.autojs.engine

import android.content.Context
import org.json.JSONArray
import java.io.Closeable

/**
 * The `ai.agent` script runs AutoJs6 owns for the clients of [RuntimeAgentBridge] (Node / Bun, and the applications the host
 * runs Agents for): each client is an owner of runs, handles and an event queue in the run registry of the 3-Stove Agent
 * plugin. The registry is the plugin part, which packaged apps do not have (docs/inrt-slim/ROADMAP.md P6.26, D55): their
 * bridge gives these calls to the installed AutoJs6 host ([RuntimeAgentRemote]) and never creates the runs.
 *
 * zh-CN: AutoJs6 为 [RuntimeAgentBridge] 的客户端 (Node / Bun, 以及宿主代为运行 Agent 的应用) 持有的 `ai.agent` 脚本运行: 每个客户端在 3-Stove Agent
 * 插件的运行登记中拥有自己的运行, 句柄与事件队列. 运行登记属于插件部分, 打包应用中没有 (docs/inrt-slim/ROADMAP.md P6.26, D55): 打包应用的桥接把这些调用
 * 交给已安装的 AutoJs6 宿主 ([RuntimeAgentRemote]), 从不创建运行.
 */
internal interface RuntimeAgentHostRuns : Closeable {

    /** Opens a client and returns its id. zh-CN: 打开一个客户端并返回其 id. */
    fun open(): String

    /**
     * Runs [method] (`start`, `poll`, `ack`, `cancel` or `release`) for the client the first of [args] names.
     * zh-CN: 为 [args] 第一项所指的客户端执行 [method] (`start`, `poll`, `ack`, `cancel` 或 `release`).
     */
    fun call(method: String, args: JSONArray): Any?

    /** Closes the client [id] and its runs; false when there is no such client. zh-CN: 关闭客户端 [id] 及其运行; 没有该客户端时为 false. */
    fun closeClient(id: String): Boolean

    /** Creates the runs of one bridge. zh-CN: 为一个桥接创建运行. */
    fun interface Factory {
        fun create(context: Context, workingDirectory: String, access: RuntimeAgentAccess?): RuntimeAgentHostRuns
    }
}
