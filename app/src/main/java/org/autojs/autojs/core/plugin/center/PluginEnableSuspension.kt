package org.autojs.autojs.core.plugin.center

/**
 * Who switched an installed plugin off, decided without Android so that it can be unit tested.
 *
 * Plugin Center switches an enabled plugin off when it cannot be reached right now, for example
 * when binding fails while the package is being replaced, or a vendor system refuses the binding
 * until the plugin is activated: automatic consumers that select plugins by their enable state must
 * not pick such a plugin. That switch is a suspension rather than the user's choice, so the next
 * discovery that reaches the plugin again with nothing else in the way switches it back on. The
 * user's own switch and policy refusals (authorization, host version, local network permission)
 * replace the stored state and clear any suspension.
 *
 * zh-CN: 判定已安装插件由谁关闭, 不依赖 Android 以便单元测试.
 * 插件当前无法连接时 (例如包被替换期间绑定失败, 或厂商系统在激活前拒绝绑定), 插件中心会关闭已启用的插件,
 * 以免按启用状态选择插件的自动使用方选中它. 这次关闭只是挂起而不是用户的选择, 因此下一次发现重新连上插件且没有其他阻碍时,
 * 插件会自动恢复启用. 用户自己的开关操作及策略性拒绝 (授权, 宿主版本, 本地网络权限) 会覆盖存储的状态并清除挂起.
 */
internal object PluginEnableSuspension {

    /** The stored enable flag, and whether Plugin Center rather than the user cleared it. zh-CN: 存储的启用标志, 以及它是否由插件中心而非用户清除. */
    data class State(val enabled: Boolean, val suspended: Boolean)

    /**
     * A discovery or bind failure: an enabled plugin is switched off and remembered as suspended;
     * a plugin that is already off keeps its state, so a user's own choice is never turned into a suspension.
     * zh-CN: 发现或绑定失败: 已启用的插件被关闭并记为挂起; 已关闭的插件保持原状, 因此用户自己的选择不会变成挂起.
     */
    fun onUnreachable(state: State): State = if (state.enabled) State(enabled = false, suspended = true) else state

    /**
     * A discovery that reached the plugin; [usable] is false while a policy still refuses it. Only a
     * suspended plugin is switched back on.
     * zh-CN: 发现已连上插件; 仍有策略拒绝时 [usable] 为 false. 只有被挂起的插件会恢复启用.
     */
    fun onReachable(state: State, usable: Boolean): State =
        if (!state.enabled && state.suspended && usable) State(enabled = true, suspended = false) else state

    /** The user's switch or a policy decision: the stored flag follows it and no suspension remains. zh-CN: 用户开关或策略决定: 存储的标志随之改变, 不再保留挂起. */
    fun onDecision(enabled: Boolean): State = State(enabled = enabled, suspended = false)

    /**
     * A fresh installation (not an update) that [eligible] allows ([PluginDefaultEnabledPolicy.forgetsEarlierOffOnFreshInstall]).
     * Android keeps the host's record across an uninstall, so the package may still carry an off from an earlier
     * installation (the user's choice back then, a failed enable, a suspension). The automatic enable after an
     * installation switches such a plugin on only once its probe succeeds, seconds later, and a host stopped in between
     * kept the off for good (java-libraries ROADMAP appendix D Q8). The earlier off is forgotten instead (null: no record),
     * so the default applies at once; an earlier on, and every state of an installation that is not eligible, are kept.
     * zh-CN: [eligible] 允许的全新安装 (非更新). 宿主的记录在卸载后仍会保留, 因此该包可能还带着早先安装留下的关闭 (用户当时的选择,
     * 启用失败, 挂起). 安装后的自动启用要等数秒后探测成功才会打开这种插件, 宿主在此期间被结束时关闭就会永久保留 (java-libraries
     * ROADMAP 附录 D Q8). 现改为忘掉早先的关闭 (null: 无记录), 让默认值立即生效; 早先的打开以及不符合条件的安装的任何状态均保持不变.
     */
    fun onFreshInstall(state: State?, eligible: Boolean): State? = if (eligible && state?.enabled == false) null else state

    /**
     * Whether the automatic enable after a fresh installation may still switch the plugin on, given the stored switch
     * when the installation was observed ([atInstall], after [onFreshInstall]) and [now]. No record, an enabled plugin,
     * a suspension, or the unchanged switch of the installation may be switched on; an off without a suspension that
     * appeared after the installation was decided by the user's switch or a policy refusal, and is kept.
     * zh-CN: 全新安装后的自动启用是否仍可打开插件: [atInstall] 为观察到安装时 (经 [onFreshInstall] 后) 存储的开关, [now] 为当前开关.
     * 无记录, 已启用, 挂起, 或与安装时相同的开关可以打开; 安装之后出现的非挂起关闭来自用户开关或策略拒绝, 予以保留.
     */
    fun mayAutoEnable(atInstall: State?, now: State?): Boolean = now == null || now.enabled || now.suspended || now == atInstall

    /**
     * Whether a script call that finds the plugin switched off may connect to it and, when that works, switch it back on
     * ([onReachable]) before it fails: only a suspension may, never the user's own off or a policy refusal. A suspension
     * used to be lifted only by a later Plugin Center discovery, so a plugin that was unreachable once while Plugin Center
     * listed it (a vendor system that stops plugin processes started in the background) stayed off for every script until
     * Plugin Center was opened again (docs/feedback-680/ROADMAP.md F21 / P9.2).
     * zh-CN: 脚本调用发现插件已关闭时, 能否先连接插件并在连上后恢复启用 ([onReachable]), 不行再报错: 只有挂起可以, 用户自己的关闭与策略拒绝不行.
     * 过去只有之后插件中心的发现才会解除挂起, 因此插件中心列出插件时一次连不上 (厂商系统结束后台启动的插件进程), 插件就会对所有脚本保持关闭,
     * 直到再次打开插件中心 (docs/feedback-680/ROADMAP.md F21 / P9.2).
     */
    fun mayReconnectOnUse(state: State?): Boolean = state != null && !state.enabled && state.suspended

    /**
     * Whether a script call connects to a suspended plugin ([mayReconnectOnUse]) once more: only when the selection's
     * discovery read its info ([infoRead]). A plugin that the discovery could not reach, the wake after the failed
     * discovery included, is not tried a third time (each try may wait out the binding timeout); the call reports it as
     * suspended instead ([reportsSuspendedOnUse]) (docs/feedback-680/ROADMAP.md P9.2).
     * zh-CN: 脚本调用是否再连接一次挂起的插件 ([mayReconnectOnUse]): 只有本次选择的发现读到了插件信息 ([infoRead]) 时才连接.
     * 发现 (含失败后的唤醒重试) 仍连不上的插件不再试第三次 (每次都可能等满绑定超时), 改为报告它已被挂起 ([reportsSuspendedOnUse])
     * (docs/feedback-680/ROADMAP.md P9.2).
     */
    fun reconnectsOnUse(state: State?, infoRead: Boolean): Boolean = mayReconnectOnUse(state) && infoRead

    /**
     * Whether a failed selection names the plugin as switched off by Plugin Center because it cannot be connected right
     * now, rather than as missing: a suspended plugin whose info the discovery could not read. Hosts that select by
     * engine or variant otherwise reported such a plugin as missing, since no info was read to match.
     * zh-CN: 选择失败时是否报告插件当前无法连接, 已被插件中心暂时关闭, 而不是缺少插件: 发现读不到信息的挂起插件.
     * 否则按 engine 或 variant 选择的宿主会因为没有可匹配的信息而报缺少插件.
     */
    fun reportsSuspendedOnUse(state: State?, infoRead: Boolean): Boolean = mayReconnectOnUse(state) && !infoRead

    /**
     * Whether an installed plugin that resolved as not authorized is switched off for good ([onDecision] false):
     * only when its signer was read ([signerRead]), so the signer itself is not authorized or the user's grant was
     * withdrawn. Signatures that cannot be read right now (the package is being replaced, PackageManager failed) leave
     * the stored switch as it is; the plugin is not usable until a later read succeeds (docs/feedback-680/ROADMAP.md P9.2).
     * zh-CN: 解析为未授权的已安装插件是否永久关闭 ([onDecision] false): 只有读到了签名者 ([signerRead]), 即签名者本身未获授权或用户收回了授权时才关闭.
     * 签名一时读不到 (包正在被替换, PackageManager 出错) 时保持存储的开关不变; 在之后读取成功前插件不可用 (docs/feedback-680/ROADMAP.md P9.2).
     */
    fun revokesWhenAuthorizationRequired(signerRead: Boolean): Boolean = signerRead
}
