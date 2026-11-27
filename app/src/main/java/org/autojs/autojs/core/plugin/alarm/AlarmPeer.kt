package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.runtime.api.modules.alarms.AlarmError
import org.autojs.autojs.runtime.api.modules.alarms.AlarmErrorMapper
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmFeatures
import org.autojs.plugin.alarm.api.AlarmOptionKeys
import java.lang.ref.WeakReference

/**
 * The contract version and features the selected alarm plugin advertises (3-Chime Alarm roadmap 4.5): a call of a
 * missing feature, and an alarm option of a missing feature (`holidays`, `dismiss`), is refused with
 * `PLUGIN_INCOMPATIBLE` before any transaction (`docs/dev/alarm-plugin-protocol-v1.md` "Discovery and binding").
 *
 * zh-CN: 选中的闹钟插件声明的契约版本与功能 (3-Chime Alarm 路线图 4.5): 调用缺失功能的方法, 或使用缺失功能的闹钟选项 (`holidays`,
 * `dismiss`), 在任何事务之前以 `PLUGIN_INCOMPATIBLE` 拒绝.
 */
data class AlarmPeer(val contractVersion: Int, val features: Set<String>) {

    fun supports(feature: String): Boolean = feature in features

    /**
     * Refuses a call of a missing [feature] with `PLUGIN_INCOMPATIBLE`; the message names the 3-Chime Alarm release that
     * brings it (derived decision T133), so a script or a person knows to update the plugin.
     *
     * zh-CN: 以 `PLUGIN_INCOMPATIBLE` 拒绝缺失功能 [feature] 的调用; 信息写出带来该功能的 3-Chime Alarm 版本 (派生决定 T133), 让脚本或用户知道应升级插件.
     */
    fun requireFeature(feature: String) {
        if (!supports(feature)) throw AlarmErrorMapper.failure(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, missingFeatureMessage(feature))
    }

    /** The `PLUGIN_INCOMPATIBLE` message of a missing [feature]. zh-CN: 缺失功能 [feature] 时的 `PLUGIN_INCOMPATIBLE` 信息. */
    fun missingFeatureMessage(feature: String): String {
        val offers = features.sorted().joinToString().ifEmpty { "nothing" }
        val update = FEATURE_SINCE[feature]?.let { "; update $PLUGIN_TITLE to $it or later" } ?: ""
        return "the installed alarm plugin does not offer \"$feature\" yet (it offers: $offers)$update"
    }

    /**
     * Refuses alarm [options] (a request or a patch) that use an option of a feature the plugin lacks; a key present
     * with a null value (a patch clearing the option) needs no feature.
     *
     * zh-CN: 拒绝使用了插件缺失功能之选项的闹钟 [options] (请求或补丁); 键存在而值为 null (补丁清除该选项) 时不需要该功能.
     */
    fun requireOptions(options: Map<String, Any?>) {
        OPTION_FEATURES.forEach { (key, feature) -> if (options[key] != null) requireFeature(feature) }
    }

    /**
     * Refuses binding [events] whose feature the plugin lacks (`beforeRing`).
     *
     * zh-CN: 拒绝插件缺失其功能的绑定事件 [events] (`beforeRing`).
     */
    fun requireEvents(events: Collection<String>) {
        if (AlarmContract.EVENT_BEFORE_RING in events) requireFeature(AlarmFeatures.BEFORE_RING)
    }

    companion object {

        private const val PLUGIN_TITLE = "3-Chime Alarm"

        /**
         * The 3-Chime Alarm release that first offers each feature beyond `alarms` (roadmap P7 - P9, protocol "Features").
         *
         * zh-CN: 首个提供 `alarms` 之外各功能的 3-Chime Alarm 版本 (路线图 P7 - P9, 协议 "Features").
         */
        val FEATURE_SINCE: Map<String, String> = linkedMapOf(
            AlarmFeatures.TIMERS to "1.1.0",
            AlarmFeatures.STOPWATCH to "1.1.0",
            AlarmFeatures.HOLIDAYS to "1.2.0",
            AlarmFeatures.BEFORE_RING to "1.2.0",
            AlarmFeatures.CHALLENGES to "1.3.0",
        )

        /** Alarm options that need a feature beyond `alarms`. zh-CN: 需要 `alarms` 之外功能的闹钟选项. */
        val OPTION_FEATURES: Map<String, String> = linkedMapOf(
            AlarmOptionKeys.HOLIDAYS to AlarmFeatures.HOLIDAYS,
            AlarmOptionKeys.DISMISS to AlarmFeatures.CHALLENGES,
        )

        /**
         * The peer of an advertised contract version and feature list; unknown features are dropped.
         *
         * zh-CN: 由声明的契约版本与功能列表构成的对端; 未知功能被丢弃.
         */
        fun of(contractVersion: Int, features: Collection<String>?): AlarmPeer =
            AlarmPeer(contractVersion, features.orEmpty().filterTo(LinkedHashSet()) { AlarmFeatures.isKnown(it) })
    }
}

/**
 * Why no alarm plugin was selected (the three degraded codes, `docs/dev/alarm-plugin-protocol-v1.md` "Discovery and
 * binding"): nothing answers the capability query (`PLUGIN_UNAVAILABLE`), nothing that answers is both authorized and
 * enabled (`PLUGIN_DISABLED`), or what is enabled does not speak this contract or accept this host build
 * (`PLUGIN_INCOMPATIBLE`). Pure, so the JVM tests cover the classification without a package manager.
 *
 * zh-CN: 未选中闹钟插件的原因 (退化三码): 没有包应答能力查询 (`PLUGIN_UNAVAILABLE`), 应答的包中没有既已授权又已启用的 (`PLUGIN_DISABLED`),
 * 或已启用的包不支持本契约或不接受本宿主构建 (`PLUGIN_INCOMPATIBLE`). 纯函数, JVM 测试无需包管理器即可覆盖该分类.
 */
object AlarmDegradation {

    /**
     * One discovered service: its package, whether it is authorized and enabled, whether its `PluginInfo` passed the
     * contract checks, and the failure detail otherwise.
     *
     * zh-CN: 一个被发现的服务: 包名, 是否已授权且已启用, 其 `PluginInfo` 是否通过契约检查, 以及未通过时的失败详情.
     */
    data class Candidate(val packageName: String, val usable: Boolean, val readable: Boolean, val detail: String? = null)

    /**
     * Classifies a selection failure whose own message is [message] over the [candidates] discovered right after it.
     *
     * zh-CN: 以选择失败自身的信息 [message] 与紧接着发现的 [candidates] 对其分类.
     */
    fun classify(candidates: List<Candidate>, message: String): AlarmError {
        if (candidates.isEmpty()) return AlarmErrorMapper.normalize(AlarmErrorCodes.PLUGIN_UNAVAILABLE, message)
        val usable = candidates.filter { it.usable }
        if (usable.isEmpty()) {
            val packages = candidates.map { it.packageName }.distinct().joinToString()
            return AlarmErrorMapper.normalize(AlarmErrorCodes.PLUGIN_DISABLED, "$message ($packages)")
        }
        if (usable.none { it.readable }) {
            val first = usable.first()
            val detail = first.detail?.takeIf { it.isNotBlank() } ?: "no plugin information"
            return AlarmErrorMapper.normalize(
                AlarmErrorCodes.PLUGIN_INCOMPATIBLE,
                "${first.packageName} does not answer alarm contract version ${AlarmContract.CONTRACT_VERSION}: $detail",
            )
        }
        return AlarmErrorMapper.normalize(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, message)
    }
}

/**
 * When the binding-hint table must be sent again (roadmap T12): the table changed since the last successful send (its
 * revision), or the plugin answers through another Binder than the one that received it (the plugin process restarted
 * or was bound anew). The Binder is held weakly, so a dead plugin connection is not kept alive.
 *
 * zh-CN: 何时须重新发送绑定提示表 (路线图 T12): 自上次成功发送后表已变更 (版本号), 或插件经由与接收它的不同的 Binder 应答 (插件进程重启或被重新绑定).
 * Binder 以弱引用持有, 不会使已死的插件连接保持存活.
 */
class AlarmHintSyncState {

    private var lastBinder: WeakReference<Any>? = null
    private var lastRevision: Long = -1

    @Synchronized
    fun needsSync(binder: Any, revision: Long): Boolean = lastBinder?.get() !== binder || lastRevision != revision

    @Synchronized
    fun synced(binder: Any, revision: Long) {
        lastBinder = WeakReference(binder)
        lastRevision = revision
    }

    @Synchronized
    fun reset() {
        lastBinder = null
        lastRevision = -1
    }
}

/**
 * The value tree as plain script values (the `execArgv.alarm` argument, listener events, snapshots): integral numbers
 * that fit a script integer stay `Int`, other numbers become `Double`, `LongArray` becomes a list, nested maps keep their
 * key order. Same number rule as `MailScriptValues.toPlain`.
 *
 * zh-CN: 把值树转换为普通脚本值 (`execArgv.alarm` 参数, 监听事件, 快照): 能放进脚本整数的整数保持 `Int`, 其余数字成为 `Double`, `LongArray`
 * 成为列表, 嵌套 map 保持键序. 数字规则与 `MailScriptValues.toPlain` 相同.
 */
object AlarmPlainValues {

    fun toPlain(values: Map<String, Any?>): Map<String, Any?> =
        LinkedHashMap<String, Any?>().also { map -> values.forEach { (key, value) -> map[key] = plain(value) } }

    fun plain(value: Any?): Any? = when (value) {
        null, is String, is Boolean -> value
        is Int -> value
        is Long -> if (value in Int.MIN_VALUE..Int.MAX_VALUE) value.toInt() else value.toDouble()
        is Double -> value
        is Float -> value.toDouble()
        is Number -> value.toDouble()
        is LongArray -> value.map { plain(it) }
        is IntArray -> value.toList()
        is List<*> -> value.map { plain(it) }
        is Map<*, *> -> LinkedHashMap<String, Any?>().also { map -> value.forEach { (key, item) -> map[key.toString()] = plain(item) } }
        else -> value.toString()
    }
}
