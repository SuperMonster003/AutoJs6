package org.autojs.autojs.core.accessibility.companion

import org.autojs.plugin.common.api.AutoJs6AccessibilityCompanionContract as Contract

/**
 * Pure rules of the accessibility companion contract: which plugin-info capabilities describe a
 * companion the host may manage, and whether the companion service must be attached or detached
 * to mirror the host service. Android-free so that the rules are unit tested.
 * zh-CN: 无障碍伴生契约的纯规则: 哪些插件信息能力描述了宿主可管理的伴生插件, 以及伴生服务是否需要
 * 附加或分离以镜像宿主服务. 不依赖 Android, 便于单元测试.
 *
 * Created by SuperMonster003 on Sep 15, 2026.
 */
object AccessibilityCompanionPolicy {

    /** [REPAIR]: listed but not bound, so the service leaves the list and comes back. zh-CN: 已列出但未绑定, 移出后重新加入. */
    enum class Decision { NONE, ATTACH, DETACH, REPAIR }

    /** Passes after a binding change of the host service or the process start: attach, detach, repair and notify. */
    const val TRIGGER_STARTUP = "startup"
    const val TRIGGER_HOST_BINDING = "host-binding"

    /**
     * Passes after a change of the enabled services setting or of the bound services (Q107): they only bring a
     * follow-host companion back while the host service stays listed, see [restoreDecision].
     * zh-CN: 已启用服务设置或已绑定服务变化后的轮次 (Q107): 只在宿主服务仍列出时恢复 follow-host 伴生插件, 见 [restoreDecision].
     */
    const val TRIGGER_SETTINGS = "settings"
    const val TRIGGER_SERVICES = "services"

    private val RESTORE_ONLY_TRIGGERS = setOf(TRIGGER_SETTINGS, TRIGGER_SERVICES)

    fun isRestoreOnly(trigger: String): Boolean = trigger in RESTORE_ONLY_TRIGGERS

    /**
     * The trigger a debounced pass runs with when [incoming] arrives while [pending] waits: a full pass is never
     * downgraded to a restore-only one (enabling the host service in the system settings changes the setting and
     * binds the service within the same burst).
     * zh-CN: [pending] 等待期间又来了 [incoming] 时, 防抖后的轮次使用的触发来源: 完整轮次不会被降级为只恢复的轮次
     * (在系统设置中启用宿主服务会在同一阵变化中既改动设置又绑定服务).
     */
    fun mergeTriggers(pending: String?, incoming: String): String = when {
        pending == null -> incoming
        isRestoreOnly(incoming) && !isRestoreOnly(pending) -> pending
        else -> incoming
    }

    /** A companion the host discovered; [serviceComponent] is a flattened `package/class` name. */
    data class Companion(
        val packageName: String,
        val serviceComponent: String,
        val policy: String,
    ) {
        val followsHost: Boolean get() = policy == Contract.SERVICE_POLICY_FOLLOW_HOST
    }

    val KNOWN_POLICIES = setOf(
        Contract.SERVICE_POLICY_FOLLOW_HOST,
        Contract.SERVICE_POLICY_ENABLED,
        Contract.SERVICE_POLICY_DISABLED,
    )

    /**
     * Builds a [Companion] from the published capabilities, or null when the plugin predates the
     * contract (no policy), publishes an unknown policy, or names a service outside its own package.
     * A companion without the capability keeps the pre-contract behavior: the host leaves it alone.
     */
    fun companionOf(packageName: String, serviceComponent: String?, policy: String?): Companion? {
        val component = serviceComponent?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (component.substringBefore('/') != packageName || !component.contains('/')) return null
        val normalizedPolicy = policy?.trim() ?: return null
        if (normalizedPolicy !in KNOWN_POLICIES) return null
        return Companion(packageName, component, normalizedPolicy)
    }

    /**
     * Only `follow-host` companions are managed; the host never overrides an explicit `enabled` or
     * `disabled` choice made in the companion. [hostServiceEnabled] is the listed state of the host
     * service, not its binding, so a host restart (unbind then bind) does not flap the companion.
     * [companionServiceBound] tells a companion that is listed but not bound (its process was killed and the system
     * keeps it as crashed, Q107), which takes [Decision.REPAIR] while the host service is listed.
     * zh-CN: [companionServiceBound] 用于区分已列出但未绑定的伴生服务 (进程被结束后系统把它记为崩溃, Q107), 宿主服务列出时取
     * [Decision.REPAIR].
     */
    fun decide(
        companion: Companion,
        hostServiceEnabled: Boolean,
        companionServiceEnabled: Boolean,
        companionServiceBound: Boolean = companionServiceEnabled,
    ): Decision {
        if (!companion.followsHost) return Decision.NONE
        return when {
            hostServiceEnabled && companionServiceEnabled && !companionServiceBound -> Decision.REPAIR
            hostServiceEnabled == companionServiceEnabled -> Decision.NONE
            hostServiceEnabled -> Decision.ATTACH
            else -> Decision.DETACH
        }
    }

    /**
     * Decision of a restore-only pass ([isRestoreOnly], Q107) while the host service is listed. A companion that left
     * the list is attached again only when its package is stopped: a force stop removes the services of the package
     * from the list without asking the user, while a companion the user switched off in the system settings keeps
     * running and is left alone (Q127). A listed companion that is not bound is repaired. Never detaches.
     * zh-CN: 宿主服务列出时, 只恢复的轮次 ([isRestoreOnly], Q107) 的决定. 离开列表的伴生服务只在其包处于停止状态时重新附加:
     * 强行停止会不经用户同意把该包的服务移出列表, 而用户在系统设置中关闭的伴生服务仍在运行, 不做处理 (Q127). 已列出但未绑定的
     * 伴生服务会被修复. 从不分离.
     */
    fun restoreDecision(
        companion: Companion,
        hostServiceEnabled: Boolean,
        companionServiceEnabled: Boolean,
        companionServiceBound: Boolean,
        companionPackageStopped: Boolean,
    ): Decision {
        if (!companion.followsHost || !hostServiceEnabled) return Decision.NONE
        return when {
            !companionServiceEnabled -> if (companionPackageStopped) Decision.ATTACH else Decision.NONE
            !companionServiceBound -> Decision.REPAIR
            else -> Decision.NONE
        }
    }

    /** What happens to the stop notice of a companion (Q128). zh-CN: 伴生插件的停止通知如何处理 (Q128). */
    enum class Notice { NONE, SHOW, CLEAR }

    /**
     * How long the host waits after it could only notify a companion before it checks whether the companion came back.
     * The companion's own restore takes 3-7 s (a 3 s grace and a 1 s gap when it repairs itself).
     * zh-CN: 宿主只能通知伴生插件时, 等待多久再检查伴生插件是否已恢复. 伴生插件自行恢复需要 3-7 s (自行修复时含 3 s 宽限与 1 s 间隔).
     */
    const val NOTICE_CHECK_DELAY_MILLIS = 10_000L

    /**
     * Whether the host checks back after [NOTICE_CHECK_DELAY_MILLIS] (Q128): [decision] was left to the companion because
     * the host could not write the setting itself ([hostWrote] false). An attach counts only for a stopped package, the
     * case [restoreDecision] attaches (Q127: a companion that left the list while its package runs was switched off by
     * the user and gets no notice).
     * zh-CN: 宿主是否在 [NOTICE_CHECK_DELAY_MILLIS] 后回头检查 (Q128): 宿主自身无法写入该设置 ([hostWrote] 为 false), [decision]
     * 只能交给伴生插件. 附加只在包处于停止状态时计入, 即 [restoreDecision] 会附加的情形 (Q127: 包仍在运行而离开列表的伴生服务是用户
     * 关闭的, 不提示).
     */
    fun needsNoticeCheck(decision: Decision, hostWrote: Boolean, companionPackageStopped: Boolean): Boolean = when {
        hostWrote -> false
        decision == Decision.REPAIR -> true
        decision == Decision.ATTACH -> companionPackageStopped
        else -> false
    }

    /**
     * The stop notice of a follow-host companion (Q128). [checkDue] is true for the check [NOTICE_CHECK_DELAY_MILLIS]
     * after the host could only notify the companion: when the companion service is still listed but not bound, or is
     * still not listed while its package stays stopped, and the host service is listed, a notice is shown, once per stop
     * ([noticeShown] stays true until the service runs again, also when the user dismissed the notice). A service that
     * is not listed while its package runs was switched off by the user meanwhile and gets no notice (Q127). Any later
     * look clears a shown notice once the service runs again, the host service left the list or the companion no longer
     * follows the host.
     * zh-CN: follow-host 伴生插件的停止通知 (Q128). [checkDue] 为 true 表示宿主只能通知伴生插件后 [NOTICE_CHECK_DELAY_MILLIS]
     * 的那次检查: 宿主服务列出, 而伴生服务仍已列出但未绑定, 或仍未列出且其包仍处于停止状态时显示通知, 每次停止只显示一次
     * ([noticeShown] 在服务重新运行之前保持为 true, 用户划掉通知后也是如此). 包在运行而服务未列出, 说明用户期间亲手关闭了它, 不提示
     * (Q127). 之后任何一次查看, 只要服务重新运行, 宿主服务离开列表或伴生插件不再跟随宿主, 就撤掉已显示的通知.
     */
    fun notice(
        companion: Companion,
        hostServiceEnabled: Boolean,
        companionServiceEnabled: Boolean,
        companionServiceBound: Boolean,
        companionPackageStopped: Boolean,
        noticeShown: Boolean,
        checkDue: Boolean,
    ): Notice {
        val running = companionServiceEnabled && companionServiceBound
        val stopped = if (companionServiceEnabled) !companionServiceBound else companionPackageStopped
        return when {
            noticeShown -> if (running || !hostServiceEnabled || !companion.followsHost) Notice.CLEAR else Notice.NONE
            checkDue && companion.followsHost && hostServiceEnabled && stopped -> Notice.SHOW
            else -> Notice.NONE
        }
    }

}
