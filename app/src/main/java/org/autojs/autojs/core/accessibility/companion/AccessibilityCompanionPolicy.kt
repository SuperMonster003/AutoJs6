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

}
