package org.autojs.autojs.core.debug

/**
 * Learns which frontend controls a target, for the script module `debugging` (3-Probe Debugger roadmap P2.5): called on the
 * thread of the change (the frontend's request, or the end of the target) after it happened. Implementations return
 * quickly and do not call the target back from here.
 * zh-CN: 获知目标由哪个前端控制, 供脚本模块 `debugging` 使用 (3-Probe Debugger 路线图 P2.5): 在发生变化的线程上 (前端请求, 或目标结束) 于变化之后调用.
 * 实现须尽快返回, 且不在此回调目标.
 */
interface DebugControlListener {

    /** [session] attached to [target]. zh-CN: [session] 已附加到 [target]. */
    fun onAttached(target: DebugTarget, session: DebugSession) = Unit

    /** [session] ended its configuration (DAP `configurationDone`). zh-CN: [session] 已结束配置 (DAP `configurationDone`). */
    fun onConfigured(target: DebugTarget, session: DebugSession) = Unit

    /** [session] detached, or ended with [target]. zh-CN: [session] 已分离, 或随 [target] 结束. */
    fun onDetached(target: DebugTarget, session: DebugSession) = Unit

}
