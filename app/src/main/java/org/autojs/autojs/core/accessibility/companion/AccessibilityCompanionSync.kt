package org.autojs.autojs.core.accessibility.companion

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Build
import android.os.SystemClock
import android.provider.Settings.Secure
import android.util.Log
import android.view.accessibility.AccessibilityManager
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.accessibility.AccessibilityService
import org.autojs.autojs.core.accessibility.AccessibilityServiceUsher
import org.autojs.autojs.core.accessibility.companion.AccessibilityCompanionPolicy.Companion
import org.autojs.autojs.core.accessibility.companion.AccessibilityCompanionPolicy.Decision
import org.autojs.autojs.core.accessibility.companion.AccessibilityCompanionPolicy.Notice
import org.autojs.autojs.core.accessibility.control.EnabledA11yServices
import org.autojs.autojs.core.accessibility.control.RootEnabledServicesStore
import org.autojs.autojs.core.accessibility.control.SecureEnabledServicesStore
import org.autojs.autojs.core.accessibility.control.ServiceStartStrategy
import org.autojs.autojs.core.accessibility.control.SettingsStoreStartStrategy
import org.autojs.autojs.core.accessibility.control.ShizukuEnabledServicesStore
import org.autojs.autojs.core.accessibility.registry.A11yServiceRegistry.StateListener
import org.autojs.autojs.core.accessibility.registry.ConnectionListeners
import org.autojs.autojs.core.plugin.center.PluginInfoServiceHost
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.pref.keys.A11yKeys
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.util.RootUtils
import org.autojs.autojs.util.SettingsUtils
import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.common.api.AutoJs6AccessibilityCompanionContract as Contract
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Host side of the accessibility companion contract. Whenever the AutoJs6 accessibility service
 * binds or unbinds, official companion plugins are discovered through their `org.autojs.plugin.INFO`
 * service (category [Contract.INFO_CATEGORY]); those that publish the `follow-host` policy are
 * attached to or detached from the enabled accessibility services with the same root, secure
 * settings and Shizuku strategies the host uses for itself, and every companion receives
 * [Contract.ACTION_HOST_SERVICE_STATE_CHANGED] so that it can re-check on its own.
 * zh-CN: 无障碍伴生契约的宿主侧. AutoJs6 无障碍服务绑定或解绑时, 通过 `org.autojs.plugin.INFO` 服务
 * (类别 [Contract.INFO_CATEGORY]) 发现官方伴生插件; 发布 `follow-host` 策略的伴生服务使用宿主自身的
 * root, 安全设置与 Shizuku 策略附加到或从已启用无障碍服务中分离, 并向每个伴生插件广播
 * [Contract.ACTION_HOST_SERVICE_STATE_CHANGED] 以便其自行复查.
 *
 * While the process lives, the host also watches the enabled services and, from Android 13, the bound services
 * (Q107): a follow-host companion that a force stop removed from the list, or that is listed but no longer bound
 * because its process was killed, is written back while the host service stays listed. The companion is only
 * notified when the host has no way of writing the setting itself; when its service is still stopped about 10 s
 * later (the broadcast can be blocked: ColorOS keeps stopped packages from being started by a broadcast), the
 * host shows a notice that opens the companion and clears it once the service runs again (Q128).
 * zh-CN: 进程存活期间, 宿主还监听已启用服务列表, 以及 (Android 13 起) 已绑定服务 (Q107): 宿主服务仍列出时, 被强行停止移出列表的
 * follow-host 伴生服务, 或因进程被结束而已列出但不再绑定的伴生服务, 会被写回. 只有宿主自身无法写入该设置时才通知伴生插件; 约 10 s
 * 后其服务仍处于停止状态时 (该广播可能被拦下: ColorOS 不允许广播拉起处于停止状态的包), 宿主显示一条点按即打开该伴生插件的通知,
 * 并在服务重新运行后撤掉 (Q128).
 *
 * Created by SuperMonster003 on Sep 15, 2026.
 */
object AccessibilityCompanionSync {

    private const val TAG = "A11yCompanionSync"
    private const val LISTENER_OWNER = "AccessibilityCompanionSync"

    /** Binding changes come in bursts (restart is unbind then bind); one run covers the burst. */
    private const val DEBOUNCE_MILLIS = 600L

    /**
     * How long a listed companion may stay unbound before it counts as crashed: right after it is listed (or after a
     * process start) the system may still be binding it.
     * zh-CN: 已列出的伴生服务保持未绑定多久后才算崩溃: 刚列出 (或进程刚启动) 时系统可能仍在绑定它.
     */
    private const val BINDING_GRACE_MILLIS = 3_000L
    private const val BINDING_POLL_MILLIS = 250L

    private val executor = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "a11y-companion-sync").apply { isDaemon = true }
    }
    private val installed = AtomicBoolean(false)
    private val log: (String) -> Unit = { Log.d(TAG, it) }
    private val state = CompanionRestoreState()

    @Volatile
    private var pending: ScheduledFuture<*>? = null

    /** The trigger of the pass [pending] runs; guarded by this object. zh-CN: [pending] 将运行的轮次的触发来源; 由本对象加锁保护. */
    private var pendingTrigger: String? = null

    /** Registers the listeners once and performs a first pass for the current state. */
    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        // A notice shown before the process was killed stays until the companion runs again (Q128).
        // zh-CN: 进程被结束之前显示的通知保留到伴生插件重新运行 (Q128).
        CompanionStopNotifier.shownPackages(appContext).forEach(state::markNoticed)
        AccessibilityService.registry.addListener(LISTENER_OWNER, StateListener { previous, current ->
            if (ConnectionListeners.isBindingChanged(previous, current)) request(appContext, AccessibilityCompanionPolicy.TRIGGER_HOST_BINDING)
        })
        observeServices(appContext)
        request(appContext, AccessibilityCompanionPolicy.TRIGGER_STARTUP)
    }

    /**
     * Q107: a force stop removes the services of the package from the enabled list (the setting changes), while a
     * killed process leaves its service listed and only drops it from the bound services, which Android 13 and above
     * report to apps. Both run a restore-only pass for the lifetime of the process.
     * zh-CN: Q107: 强行停止会把该包的服务移出已启用列表 (设置发生变化), 而被结束的进程其服务仍在列表中, 只从已绑定服务中消失,
     * Android 13 及以上会把这一变化通知应用. 两者都在进程存活期间触发只恢复的轮次.
     */
    private fun observeServices(context: Context) {
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) = request(context, AccessibilityCompanionPolicy.TRIGGER_SETTINGS)
        }
        runCatching {
            context.contentResolver.registerContentObserver(Secure.getUriFor(Secure.ENABLED_ACCESSIBILITY_SERVICES), false, observer)
        }.onFailure { Log.w(TAG, "Unable to observe the enabled accessibility services", it) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            runCatching {
                accessibilityManager(context)?.addAccessibilityServicesStateChangeListener(Executor { it.run() }) {
                    request(context, AccessibilityCompanionPolicy.TRIGGER_SERVICES)
                }
            }.onFailure { Log.w(TAG, "Unable to observe the bound accessibility services", it) }
        }
    }

    /** Debounced asynchronous pass; safe to call from any thread. */
    fun request(context: Context, trigger: String) {
        val appContext = context.applicationContext
        synchronized(this) {
            pendingTrigger = AccessibilityCompanionPolicy.mergeTriggers(pendingTrigger, trigger)
            pending?.cancel(false)
            pending = executor.schedule(Runnable {
                val run = synchronized(this) { pendingTrigger.also { pendingTrigger = null } } ?: return@Runnable
                runCatching { syncNow(appContext, run) }
                    .onFailure { Log.w(TAG, "Companion sync triggered by $run failed", it) }
            }, DEBOUNCE_MILLIS, TimeUnit.MILLISECONDS)
        }
    }

    /** One synchronous pass; blocks on plugin-info bindings and must not run on the main thread. */
    fun syncNow(context: Context, trigger: String) {
        if (AccessibilityCompanionPolicy.isRestoreOnly(trigger)) restore(context, trigger) else syncAll(context, trigger)
    }

    private fun syncAll(context: Context, trigger: String) {
        val companions = discoverCompanions(context)
        val hostServiceName = hostServiceName(context)
        val hostServiceEnabled = EnabledA11yServices.contains(readEnabledServices(context), hostServiceName)
        val hostServiceBound = AccessibilityService.registry.isBound
        companions.forEach { companion ->
            val companionEnabled = isListed(context, companion)
            val companionBound = companionEnabled && isBound(context, companion)
            if (companionBound) state.cancelNoticeCheck(companion.packageName)
            var decision = AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled, companionEnabled, companionBound)
            if (decision == Decision.REPAIR && (settlesWithinGrace(context, companion) || !acquireRestore(companion, trigger))) {
                decision = Decision.NONE
            }
            val via = applyDecision(context, companion, decision)
            log("$trigger: ${companion.packageName} policy=${companion.policy} decision=$decision via=${via ?: "none"}")
            broadcastHostState(context, companion.packageName, hostServiceName, hostServiceEnabled, hostServiceBound)
            val stopped = !companionEnabled && isStopped(context, companion.packageName)
            if (AccessibilityCompanionPolicy.needsNoticeCheck(decision, via != null, stopped)) armNoticeCheck(context, companion, trigger)
        }
        reconcileNotices(context, hostServiceEnabled, trigger)
    }

    /**
     * Restore-only pass (Q107). Nothing binds before a companion needs restoring; its policy is then read again
     * because it may have changed since the companion was discovered. When the host cannot write the setting, the
     * companion is notified so that it can use its own Root, secure settings or Shizuku access.
     * zh-CN: 只恢复的轮次 (Q107). 伴生插件需要恢复之前不做任何绑定; 需要恢复时重新读取其策略, 因为发现之后策略可能已改变.
     * 宿主无法写入该设置时通知伴生插件, 以便其使用自身的 Root, 安全设置或 Shizuku 权限.
     */
    private fun restore(context: Context, trigger: String) {
        val hostServiceName = hostServiceName(context)
        val hostServiceEnabled = EnabledA11yServices.contains(readEnabledServices(context), hostServiceName)
        if (!hostServiceEnabled) {
            reconcileNotices(context, false, trigger)
            return
        }
        val known = state.known()
        // A package not read yet is discovered once it is not stopped: its INFO service can be bound then, while
        // binding a stopped package fails on some systems (ColorOS) and would be retried on every pass.
        // zh-CN: 尚未读到的包在不处于停止状态时再发现: 此时其 INFO 服务可以绑定, 而部分系统 (ColorOS) 上绑定处于停止状态的包会失败,
        // 且会在每个轮次重试.
        val companions = known?.takeIf { queryCompanionPackages(context).none { !state.isSeen(it) && !isStopped(context, it) } }
            ?: discoverCompanions(context)
        companions.forEach { cached ->
            val companionEnabled = isListed(context, cached)
            val companionBound = companionEnabled && isBound(context, cached)
            // A stop whose check is pending ended with the service running again (Q128). zh-CN: 检查尚未执行的那次停止已随服务重新运行而结束 (Q128).
            if (companionBound) state.cancelNoticeCheck(cached.packageName)
            val companionStopped = !companionEnabled && isStopped(context, cached.packageName)
            val decision = AccessibilityCompanionPolicy.restoreDecision(
                companion = cached,
                hostServiceEnabled = true,
                companionServiceEnabled = companionEnabled,
                companionServiceBound = companionBound,
                companionPackageStopped = companionStopped,
            )
            if (decision == Decision.NONE) return@forEach
            if (decision == Decision.REPAIR && settlesWithinGrace(context, cached)) return@forEach
            val companion = refresh(context, cached)
            if (companion == null || !companion.followsHost) {
                log("$trigger: ${cached.packageName} no longer follows the host; left alone")
                return@forEach
            }
            if (!acquireRestore(companion, trigger)) return@forEach
            val via = applyDecision(context, companion, decision)
            log("$trigger: ${companion.packageName} decision=$decision via=${via ?: "none, notifying the companion"}")
            if (via == null) {
                broadcastHostState(context, companion.packageName, hostServiceName, true, AccessibilityService.registry.isBound)
            }
            if (AccessibilityCompanionPolicy.needsNoticeCheck(decision, via != null, companionStopped)) armNoticeCheck(context, companion, trigger)
        }
        reconcileNotices(context, true, trigger)
    }

    /**
     * Q128: the host could only notify [companion]; whether it came back is checked after
     * [AccessibilityCompanionPolicy.NOTICE_CHECK_DELAY_MILLIS]. A newer stop re-arms the check.
     * zh-CN: Q128: 宿主只能通知 [companion]; 在 [AccessibilityCompanionPolicy.NOTICE_CHECK_DELAY_MILLIS] 后检查其是否已恢复.
     * 新的停止会重新安排检查.
     */
    private fun armNoticeCheck(context: Context, companion: Companion, trigger: String) {
        val token = state.armNoticeCheck(companion.packageName)
        log("$trigger: ${companion.packageName} notice check in ${AccessibilityCompanionPolicy.NOTICE_CHECK_DELAY_MILLIS} ms")
        executor.schedule(Runnable {
            runCatching { checkNotice(context, companion.packageName, token) }
                .onFailure { Log.w(TAG, "Notice check of ${companion.packageName} failed", it) }
        }, AccessibilityCompanionPolicy.NOTICE_CHECK_DELAY_MILLIS, TimeUnit.MILLISECONDS)
    }

    private fun checkNotice(context: Context, packageName: String, token: Long) {
        if (!state.takeNoticeCheck(packageName, token)) return
        val companion = state.known()?.firstOrNull { it.packageName == packageName } ?: return
        val hostServiceEnabled = EnabledA11yServices.contains(readEnabledServices(context), hostServiceName(context))
        applyNotice(context, companion, hostServiceEnabled, checkDue = true, trigger = "notice-check")
    }

    /**
     * Clears the shown notices whose companion runs again, after every pass. A notice whose companion is not known at
     * the moment (its INFO service cannot be bound while it is stopped) stays, unless the host service left the list
     * or the package was read and no longer describes a companion.
     * zh-CN: 每个轮次之后撤掉伴生插件已重新运行的通知. 当前未知的伴生插件 (停止期间无法绑定其 INFO 服务) 的通知保留, 除非宿主服务
     * 已离开列表, 或已读到该包且其不再描述伴生插件.
     */
    private fun reconcileNotices(context: Context, hostServiceEnabled: Boolean, trigger: String) {
        val noticed = state.noticed()
        if (noticed.isEmpty()) return
        val known = state.known().orEmpty().associateBy { it.packageName }
        noticed.forEach { packageName ->
            val companion = known[packageName]
            when {
                companion != null -> applyNotice(context, companion, hostServiceEnabled, checkDue = false, trigger = trigger)
                !hostServiceEnabled || state.isSeen(packageName) -> clearNotice(context, packageName, trigger)
            }
        }
    }

    private fun applyNotice(context: Context, companion: Companion, hostServiceEnabled: Boolean, checkDue: Boolean, trigger: String) {
        val packageName = companion.packageName
        var listed = isListed(context, companion)
        // A service the companion just put back may still be binding. zh-CN: 伴生插件刚加回的服务可能仍在绑定.
        if (hostServiceEnabled && listed && !isBound(context, companion)) {
            settlesWithinGrace(context, companion)
            listed = isListed(context, companion)
        }
        val bound = listed && isBound(context, companion)
        if (bound) state.cancelNoticeCheck(packageName)
        val stopped = !listed && isStopped(context, packageName)
        val notice = AccessibilityCompanionPolicy.notice(
            companion = companion,
            hostServiceEnabled = hostServiceEnabled,
            companionServiceEnabled = listed,
            companionServiceBound = bound,
            companionPackageStopped = stopped,
            noticeShown = state.isNoticed(packageName),
            checkDue = checkDue,
        )
        when (notice) {
            Notice.SHOW -> {
                state.markNoticed(packageName)
                val shown = CompanionStopNotifier.show(context, packageName)
                log("$trigger: $packageName listed=$listed bound=$bound notice=SHOW posted=$shown")
            }
            Notice.CLEAR -> clearNotice(context, packageName, trigger)
            Notice.NONE -> if (checkDue) log("$trigger: $packageName listed=$listed bound=$bound stopped=$stopped notice=NONE")
        }
    }

    private fun clearNotice(context: Context, packageName: String, trigger: String) {
        CompanionStopNotifier.cancel(context, packageName)
        state.clearNoticed(packageName)
        log("$trigger: $packageName notice=CLEAR")
    }

    private fun applyDecision(context: Context, companion: Companion, decision: Decision): String? = when (decision) {
        Decision.NONE -> null
        // A listed service is taken out of the list and put back by the strategy, see SettingsStoreStartStrategy.enable.
        // zh-CN: 已列出的服务由策略移出列表再加回, 见 SettingsStoreStartStrategy.enable.
        Decision.ATTACH, Decision.REPAIR -> strategies(context, companion.serviceComponent).firstOrNull { it.isAvailable() && it.enable() }?.name
        Decision.DETACH -> strategies(context, companion.serviceComponent).firstOrNull { it.isAvailable() && it.disable() }?.name
    }

    private fun acquireRestore(companion: Companion, trigger: String): Boolean {
        val acquired = state.tryAcquireRestore(companion.packageName, SystemClock.elapsedRealtime())
        if (!acquired) {
            log("$trigger: ${companion.packageName} was restored ${CompanionRestoreState.MAX_RESTORES} times recently; left alone")
        }
        return acquired
    }

    /**
     * Whether a listed but unbound companion gets bound (or leaves the list) within [BINDING_GRACE_MILLIS], so that
     * nothing needs repairing. zh-CN: 已列出但未绑定的伴生服务是否在 [BINDING_GRACE_MILLIS] 内完成绑定 (或离开列表), 从而无需修复.
     */
    private fun settlesWithinGrace(context: Context, companion: Companion): Boolean {
        val deadline = SystemClock.elapsedRealtime() + BINDING_GRACE_MILLIS
        while (SystemClock.elapsedRealtime() < deadline) {
            Thread.sleep(BINDING_POLL_MILLIS)
            if (!isListed(context, companion) || isBound(context, companion)) return true
        }
        return false
    }

    /** Official-signed packages exposing an INFO service in the companion category, with valid capabilities. */
    private fun discoverCompanions(context: Context): List<Companion> {
        val found = LinkedHashMap<String, Companion?>()
        val unreachable = ArrayList<String>()
        queryCompanionPackages(context).forEach { packageName ->
            if (!PluginTrustManager.resolveTrustInfo(context, packageName).isOfficial) {
                log("$packageName is not an official plugin; ignored")
                found[packageName] = null
                return@forEach
            }
            val info = readPluginInfo(context, packageName)
            if (info == null) unreachable += packageName else found[packageName] = companionOf(packageName, info)
        }
        return state.update(found, unreachable)
    }

    /** Reads the companion again; keeps the cached one when the INFO service cannot be bound. zh-CN: 重新读取伴生插件; INFO 服务无法绑定时沿用缓存. */
    private fun refresh(context: Context, cached: Companion): Companion? {
        val info = readPluginInfo(context, cached.packageName) ?: return cached
        return companionOf(cached.packageName, info).also { state.refresh(cached.packageName, it) }
    }

    private fun queryCompanionPackages(context: Context): List<String> {
        val pm = context.packageManager
        val intent = Intent(PluginActions.INFO)
            .addCategory(Contract.INFO_CATEGORY)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentServices(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentServices(intent, 0)
        }.mapNotNull { it.serviceInfo?.packageName }.distinct()
    }

    private fun readPluginInfo(context: Context, packageName: String): PluginInfo? =
        runCatching { runBlocking { PluginInfoServiceHost.discover(context, packageName) } }
            .getOrElse { emptyList() }
            .firstNotNullOfOrNull { it.pluginInfo }

    private fun companionOf(packageName: String, info: PluginInfo): Companion? {
        val capabilities = info.capabilities
        return AccessibilityCompanionPolicy.companionOf(
            packageName = packageName,
            serviceComponent = capabilities?.getString(Contract.CAPABILITY_SERVICE_COMPONENT),
            policy = capabilities?.getString(Contract.CAPABILITY_SERVICE_POLICY),
        )
    }

    private fun isListed(context: Context, companion: Companion): Boolean =
        EnabledA11yServices.contains(readEnabledServices(context), companion.serviceComponent)

    /**
     * Whether the system has the companion service bound; the list leaves out a service that is being bound or that
     * the system keeps as crashed. A failed query counts as bound so that nothing is repaired on a guess.
     * zh-CN: 系统是否已绑定伴生服务; 该列表不含正在绑定或被系统记为崩溃的服务. 查询失败视为已绑定, 以免凭猜测修复.
     */
    private fun isBound(context: Context, companion: Companion): Boolean {
        val target = ComponentName.unflattenFromString(companion.serviceComponent) ?: return true
        return runCatching {
            val manager = accessibilityManager(context) ?: return true
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { info -> info.id?.let(ComponentName::unflattenFromString) == target }
        }.getOrDefault(true)
    }

    /** A force stop leaves the package stopped until something starts it again. zh-CN: 强行停止后包保持停止状态, 直到再次被启动. */
    private fun isStopped(context: Context, packageName: String): Boolean = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getApplicationInfo(packageName, 0)
        }
        info.flags and ApplicationInfo.FLAG_STOPPED != 0
    }.getOrDefault(false)

    private fun accessibilityManager(context: Context): AccessibilityManager? =
        context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager

    private fun broadcastHostState(
        context: Context,
        packageName: String,
        hostServiceName: String,
        hostServiceEnabled: Boolean,
        hostServiceBound: Boolean,
    ) {
        val intent = Intent(Contract.ACTION_HOST_SERVICE_STATE_CHANGED)
            .setPackage(packageName)
            .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            .putExtra(Contract.EXTRA_HOST_PACKAGE_NAME, context.packageName)
            .putExtra(Contract.EXTRA_HOST_SERVICE_COMPONENT, hostServiceName)
            .putExtra(Contract.EXTRA_HOST_SERVICE_ENABLED, hostServiceEnabled)
            .putExtra(Contract.EXTRA_HOST_SERVICE_BOUND, hostServiceBound)
        runCatching { context.sendBroadcast(intent, Contract.PLUGIN_PERMISSION) }
            .onFailure { Log.w(TAG, "Unable to notify $packageName", it) }
    }

    /** Same order and preference gates as the host's own controller. */
    private fun strategies(context: Context, serviceName: String): List<ServiceStartStrategy> {
        val resolver = context.contentResolver
        val readBack = { readEnabledServices(context) }
        return listOf(
            SettingsStoreStartStrategy(
                name = "root",
                serviceName = serviceName,
                store = RootEnabledServicesStore(log),
                available = { A11yKeys.ENABLE_A11Y_SERVICE_WITH_ROOT_ACCESS.get() && RootUtils.isRootAvailable() },
                readBack = readBack,
                log = log,
            ),
            SettingsStoreStartStrategy(
                name = "secure settings",
                serviceName = serviceName,
                store = SecureEnabledServicesStore(resolver),
                available = { A11yKeys.ENABLE_A11Y_SERVICE_WITH_SECURE_SETTINGS.get() && SettingsUtils.SecureSettings.isGranted(context) },
                readBack = readBack,
                log = log,
            ),
            SettingsStoreStartStrategy(
                name = "shizuku",
                serviceName = serviceName,
                store = ShizukuEnabledServicesStore(context, log),
                available = { A11yKeys.ENABLE_A11Y_SERVICE_WITH_SHIZUKU.get() && WrappedShizuku.isOperational() },
                readBack = readBack,
                log = log,
            ),
        )
    }

    private fun hostServiceName(context: Context) = "${context.packageName}/${AccessibilityServiceUsher::class.java.name}"

    private fun readEnabledServices(context: Context): String? =
        Secure.getString(context.contentResolver, Secure.ENABLED_ACCESSIBILITY_SERVICES)

}
