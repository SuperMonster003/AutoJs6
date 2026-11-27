package org.autojs.autojs.memory

import org.autojs.autojs.execution.ExecutionConfig

/**
 * The debugger of gate scenario S18 (3-Probe Debugger P7.2, "debugged once, then the debugging service closes"). The debug
 * core is in the app flavor (docs/inrt-slim/ROADMAP.md P6.19, D48), so [RuntimeLeakGateDeviceTest], which both flavors
 * compile, reaches it through this interface: `AppGateDebugging` of the app flavor's device tests implements it, and a
 * packaged app (inrt) skips S18.
 * zh-CN: 门禁场景 S18 的调试器 (3-Probe Debugger P7.2, "调试一次后关闭调试服务"). 调试核心在 app 风味 (docs/inrt-slim/ROADMAP.md P6.19, D48), 两个风味都编译的
 * [RuntimeLeakGateDeviceTest] 经本接口访问它: app 风味设备测试中的 `AppGateDebugging` 实现它, 打包应用 (inrt) 跳过 S18.
 */
interface GateDebugging {

    /**
     * Turns debugging on and puts a launch request into [config], held until the frontend ends its configuration, as the
     * editor starts its run (3-Probe P1.9).
     * zh-CN: 开启调试, 并在 [config] 中放入一个持有到前端结束配置的 launch 请求, 与编辑器启动其运行的方式相同 (3-Probe P1.9).
     */
    fun prepare(config: ExecutionConfig)

    /**
     * After the execution started: attaches the frontend to the session of the request and ends its configuration; false when
     * the run did not take the request.
     * zh-CN: 执行启动之后: 把前端附加到请求的会话并结束配置; 运行没有取走请求时为 false.
     */
    fun attach(): Boolean

    /**
     * The run has ended: closes the lease and puts what the debug core still holds into [stats] (all must be 0); [normal] is
     * whether the run ended by itself.
     * zh-CN: 运行已结束: 关闭租约, 把调试核心仍持有的东西放入 [stats] (都必须为 0); [normal] 表示运行是否自行结束.
     */
    fun end(normal: Boolean, stats: MutableMap<String, Any>)

    /** Closes the lease, if still open. zh-CN: 关闭仍未关闭的租约. */
    fun close()

    companion object {

        /** The debugger of the app flavor's device tests; null in a packaged app. zh-CN: app 风味设备测试中的调试器; 打包应用中为 null. */
        fun create(): GateDebugging? = runCatching {
            Class.forName("org.autojs.autojs.memory.AppGateDebugging").getDeclaredConstructor().newInstance() as GateDebugging
        }.getOrNull()

    }

}
