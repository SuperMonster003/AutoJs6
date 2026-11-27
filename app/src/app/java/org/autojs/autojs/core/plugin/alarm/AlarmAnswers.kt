package org.autojs.autojs.core.plugin.alarm

import org.autojs.autojs.runtime.api.modules.alarms.AlarmError
import org.autojs.autojs.runtime.api.modules.alarms.AlarmErrorMapper
import org.autojs.autojs.runtime.api.modules.alarms.AlarmPluginException
import org.autojs.plugin.alarm.api.AlarmContract
import org.autojs.plugin.alarm.api.AlarmErrorCodes
import org.autojs.plugin.alarm.api.AlarmValues

/**
 * Checks the answers of the 3-Chime Alarm plugin decoded into the value tree. Split out of [AlarmErrorMapper] when the
 * mapper moved to main with `alarms.system` (docs/inrt-slim/ROADMAP.md P6.26): reading an answer needs the runtime helpers
 * of the alarm contract, which only the app flavor carries.
 *
 * zh-CN: 检查已解码为值树的 3-Chime Alarm 插件应答. 错误映射随 `alarms.system` 移到 main 时从 [AlarmErrorMapper] 拆出
 * (docs/inrt-slim/ROADMAP.md P6.26): 读应答要用闹钟契约的运行时工具, 只有 app 风味带着它们.
 */
object AlarmAnswers {

    /**
     * The error of an answer, progress failure or event decoded into the value tree, or null when it carries no error code.
     *
     * zh-CN: 已解码为值树的应答, 进度失败或事件中的错误; 无错误码时为 null.
     */
    fun fromValues(values: Map<String, Any?>?): AlarmError? {
        val code = values?.let { AlarmValues.string(it, AlarmContract.KEY_ERROR_CODE) } ?: return null
        return AlarmErrorMapper.normalize(code, AlarmValues.string(values, AlarmContract.KEY_ERROR_MESSAGE))
    }

    /**
     * Checks one answer decoded into the value tree: a missing answer is `INTERNAL`, an error answer throws its error and
     * an answer stamped with a contract version the host does not speak is `PLUGIN_INCOMPATIBLE`.
     *
     * zh-CN: 检查一个已解码为值树的应答: 缺失的应答为 `INTERNAL`, 错误应答抛出其错误, 契约版本不被宿主支持的应答为 `PLUGIN_INCOMPATIBLE`.
     */
    fun checkAnswer(values: Map<String, Any?>?, label: String): Map<String, Any?> {
        if (values == null) throw AlarmErrorMapper.failure(AlarmErrorCodes.INTERNAL, "$label returned no answer")
        fromValues(values)?.let { throw AlarmPluginException(it) }
        val version = AlarmValues.int(values, AlarmContract.KEY_CONTRACT_VERSION) ?: 0
        if (!AlarmContract.supportsContractVersion(version)) {
            throw AlarmErrorMapper.failure(AlarmErrorCodes.PLUGIN_INCOMPATIBLE, "$label answered with contract version $version")
        }
        return values
    }
}
