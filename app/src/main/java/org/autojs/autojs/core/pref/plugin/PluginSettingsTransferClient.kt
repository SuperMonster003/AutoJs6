package org.autojs.autojs.core.pref.plugin

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException.Companion.DENIED
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException.Companion.INTERRUPTED
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException.Companion.INVALID_RESULT
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException.Companion.TIMEOUT
import org.autojs.autojs.core.pref.plugin.PluginSettingsTransferIOException.Companion.UNAVAILABLE
import org.autojs.autojs6.BuildConfig
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The host side of the plugin settings transfer protocol v1 (docs/dev/plugin-settings-transfer-protocol-v1.md,
 * docs/settings/ROADMAP.md D27, T25): `exportSettings` / `importSettings` through [Transport] (on Android
 * `ContentResolver.call` on `content://<packageName>.autojs6.settings`), synchronous on a thread of its own with a
 * [timeoutMillis] limit, so the caller runs it off the main thread. Every failure is a [PluginSettingsTransferIOException]
 * that carries its code: the error codes of the contract, a `SecurityException` ([DENIED]), no result or no provider
 * ([UNAVAILABLE]), a result that does not follow the contract ([INVALID_RESULT]), the timeout ([TIMEOUT]). The client
 * never retries.
 *
 * zh-CN: 插件设置迁移协议 v1 的宿主侧 (ROADMAP D27, T25): 经 [Transport] 调用 `exportSettings` / `importSettings` (Android 上为
 * 对 `content://<包名>.autojs6.settings` 的 `ContentResolver.call`), 在独立线程上同步执行并以 [timeoutMillis] 为限, 调用方须在
 * 主线程之外调用. 每种失败都是带错误码的 [PluginSettingsTransferIOException]: 契约的错误码, `SecurityException` ([DENIED]),
 * 没有结果或没有 provider ([UNAVAILABLE]), 结果不符合契约 ([INVALID_RESULT]), 超时 ([TIMEOUT]). 客户端从不重试.
 */
class PluginSettingsTransferClient @JvmOverloads constructor(
    private val transport: Transport,
    private val host: Host,
    private val timeoutMillis: Long = Contract.CALL_TIMEOUT_MILLIS,
) {

    init {
        require(timeoutMillis > 0) { "timeoutMillis must be positive" }
    }

    /**
     * One `call` to the provider of [packageName] with the extras of the contract; returns the result Bundle as a map,
     * or null when there is none. JVM tests give a fake in place of the ContentResolver.
     * zh-CN: 以契约的 extras 对 [packageName] 的 provider 发起一次 `call`, 以 map 返回结果 Bundle, 没有结果时为 null. JVM 测试以假实现
     * 代替 ContentResolver.
     */
    fun interface Transport {
        @Throws(Exception::class)
        fun call(packageName: String, method: String, extras: Map<String, Any>): Map<String, Any?>?
    }

    /** The caller identity sent with every call. zh-CN: 每次调用附带的宿主身份. */
    data class Host(val packageName: String, val versionCode: Long)

    /** The result of `exportSettings`: the payload as the plugin wrote it. zh-CN: `exportSettings` 的结果, payload 保持插件写出的原文. */
    data class Exported(val payload: String, val entries: Int, val sensitive: Boolean)

    /** The result of `importSettings`. zh-CN: `importSettings` 的结果. */
    data class Imported(val written: Int, val skipped: Int, val restartNeeded: Boolean)

    /**
     * `exportSettings` with [purpose] (`export` or `backup`, T23); the payload is checked to be a settings document of
     * [packageName] within the size limit.
     * zh-CN: 以 [purpose] (`export` 或 `backup`, T23) 调用 `exportSettings`; 检查 payload 是 [packageName] 的设置文档且未超过大小上限.
     */
    @JvmOverloads
    @Throws(PluginSettingsTransferIOException::class)
    fun exportSettings(packageName: String, purpose: String, protocolVersion: Int = Contract.PROTOCOL_VERSION): Exported {
        require(purpose == Contract.PURPOSE_EXPORT || purpose == Contract.PURPOSE_BACKUP) { "Unknown purpose: $purpose" }
        val result = call(packageName, Contract.METHOD_EXPORT_SETTINGS, extras(protocolVersion) + (Contract.KEY_PURPOSE to purpose))
        val payload = result[Contract.KEY_PAYLOAD] as? String ?: throw invalid(packageName, "no payload")
        if (utf8Length(payload) > Contract.MAX_PAYLOAD_BYTES) {
            throw PluginSettingsTransferIOException(packageName, Contract.ERROR_TOO_LARGE, "the payload exceeds ${Contract.MAX_PAYLOAD_BYTES} bytes")
        }
        checkEnvelope(packageName, payload)
        val entries = result[Contract.KEY_ENTRIES] as? Int ?: throw invalid(packageName, "no entries")
        if (entries < 0) throw invalid(packageName, "entries < 0")
        val sensitive = when (val value = result[Contract.KEY_SENSITIVE]) {
            null -> false
            is Boolean -> value
            else -> throw invalid(packageName, "sensitive is not a boolean")
        }
        return Exported(payload, entries, sensitive)
    }

    /**
     * `importSettings` with [payload], a document an export gave on this or another device; a payload over the size
     * limit is refused with `TOO_LARGE` before any call.
     * zh-CN: 以 [payload] (本机或其他设备上导出的文档) 调用 `importSettings`; 超过大小上限的 payload 在调用前即以 `TOO_LARGE` 拒绝.
     */
    @JvmOverloads
    @Throws(PluginSettingsTransferIOException::class)
    fun importSettings(packageName: String, payload: String, protocolVersion: Int = Contract.PROTOCOL_VERSION): Imported {
        if (utf8Length(payload) > Contract.MAX_PAYLOAD_BYTES) {
            throw PluginSettingsTransferIOException(packageName, Contract.ERROR_TOO_LARGE, "the payload exceeds ${Contract.MAX_PAYLOAD_BYTES} bytes")
        }
        val result = call(packageName, Contract.METHOD_IMPORT_SETTINGS, extras(protocolVersion) + (Contract.KEY_PAYLOAD to payload))
        val written = result[Contract.KEY_WRITTEN] as? Int ?: throw invalid(packageName, "no written count")
        val skipped = result[Contract.KEY_SKIPPED] as? Int ?: throw invalid(packageName, "no skipped count")
        if (written < 0 || skipped < 0) throw invalid(packageName, "negative count")
        val restartNeeded = when (val value = result[Contract.KEY_RESTART_NEEDED]) {
            null -> false
            is Boolean -> value
            else -> throw invalid(packageName, "restartNeeded is not a boolean")
        }
        return Imported(written, skipped, restartNeeded)
    }

    private fun extras(protocolVersion: Int): Map<String, Any> = mapOf(
        Contract.KEY_PROTOCOL_VERSION to protocolVersion,
        Contract.KEY_HOST_PACKAGE_NAME to host.packageName,
        Contract.KEY_HOST_VERSION_CODE to host.versionCode,
    )

    /** The result map of one call, or the failure it maps to (the error of the result included). */
    private fun call(packageName: String, method: String, extras: Map<String, Any>): Map<String, Any?> {
        val task = FutureTask { transport.call(packageName, method, extras) }
        // A thread per call: a timed out call may stay blocked in the other process, and must not hold up the next one.
        // zh-CN: 每次调用一个线程: 超时的调用可能仍阻塞在对方进程中, 不能拖住下一次调用.
        Thread(task, "PluginSettingsCall-$packageName").apply { isDaemon = true }.start()
        val result = try {
            task.get(timeoutMillis, TimeUnit.MILLISECONDS)
        } catch (e: TimeoutException) {
            task.cancel(true)
            throw PluginSettingsTransferIOException(packageName, TIMEOUT, "no result within $timeoutMillis ms", e)
        } catch (e: InterruptedException) {
            task.cancel(true)
            Thread.currentThread().interrupt()
            throw PluginSettingsTransferIOException(packageName, INTERRUPTED, null, e)
        } catch (e: ExecutionException) {
            val cause = e.cause ?: e
            throw when (cause) {
                is SecurityException -> PluginSettingsTransferIOException(packageName, DENIED, cause.message, cause)
                else -> PluginSettingsTransferIOException(packageName, UNAVAILABLE, cause.toString(), cause)
            }
        } ?: throw PluginSettingsTransferIOException(packageName, UNAVAILABLE, "no result Bundle")
        val error = result[Contract.KEY_ERROR]
        if (error != null) {
            if (error is String && error in PluginSettingsTransferIOException.CONTRACT_CODES) throw PluginSettingsTransferIOException(packageName, error)
            // A code of a later protocol version: shown as a generic failure. zh-CN: 后续协议版本的错误码: 按一般失败显示.
            throw PluginSettingsTransferIOException(packageName, Contract.ERROR_FAILED, "unknown error $error")
        }
        return result
    }

    private fun checkEnvelope(packageName: String, payload: String) {
        val envelope = try {
            val tokener = JSONTokener(payload)
            (tokener.nextValue() as? JSONObject)?.takeIf { tokener.nextClean() == 0.toChar() }
        } catch (_: JSONException) {
            null
        } ?: throw invalid(packageName, "the payload is not one JSON object")
        if (envelope.opt(Contract.PAYLOAD_KEY_FORMAT) != Contract.PAYLOAD_FORMAT) throw invalid(packageName, "the payload has another format")
        if (envelope.opt(Contract.PAYLOAD_KEY_PACKAGE_NAME) != packageName) throw invalid(packageName, "the payload is of another package")
        val formatVersion = envelope.opt(Contract.PAYLOAD_KEY_FORMAT_VERSION)
        if ((formatVersion !is Int && formatVersion !is Long) || (formatVersion as Number).toLong() < 1) {
            throw invalid(packageName, "the payload has no valid formatVersion")
        }
        if (envelope.opt(Contract.PAYLOAD_KEY_SETTINGS) !is JSONObject) throw invalid(packageName, "the payload has no settings object")
    }

    private fun invalid(packageName: String, detail: String) = PluginSettingsTransferIOException(packageName, INVALID_RESULT, detail)

    /** [Transport] over `ContentResolver.call`. zh-CN: 基于 `ContentResolver.call` 的 [Transport]. */
    class ContentResolverTransport(private val contentResolver: ContentResolver) : Transport {

        override fun call(packageName: String, method: String, extras: Map<String, Any>): Map<String, Any?>? {
            val bundle = Bundle(extras.size).apply {
                extras.forEach { (key, value) ->
                    when (value) {
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Boolean -> putBoolean(key, value)
                        is String -> putString(key, value)
                        else -> throw IllegalArgumentException("Unsupported extra $key: ${value.javaClass.name}")
                    }
                }
            }
            val result = contentResolver.call(Uri.parse(Contract.contentUriOf(packageName)), method, null, bundle) ?: return null
            @Suppress("DEPRECATION")
            return result.keySet().associateWith { result.get(it) }
        }
    }

    companion object {

        /** The client of the app [context]. zh-CN: 应用 [context] 的客户端. */
        @JvmStatic
        fun of(context: Context) = PluginSettingsTransferClient(
            ContentResolverTransport(context.contentResolver),
            Host(context.packageName, BuildConfig.VERSION_CODE.toLong()),
        )

        private fun utf8Length(text: String): Int = text.toByteArray(Charsets.UTF_8).size
    }
}
