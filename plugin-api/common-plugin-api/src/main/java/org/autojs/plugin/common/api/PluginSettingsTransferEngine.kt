package org.autojs.plugin.common.api

import org.json.JSONException
import org.json.JSONObject
import java.math.BigDecimal
import java.math.BigInteger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * The Android-free part of [PluginSettingsTransferProvider]: the caller check, the protocol version, the payload
 * envelope, the size limit and the mapping of exceptions to error codes, over plain values instead of Bundles so that
 * it runs in JVM unit tests.
 */
internal class PluginSettingsTransferEngine(
    private val identity: () -> Identity,
    private val exporter: (PluginSettingsTransferProvider.Request) -> PluginSettingsTransferProvider.Exported,
    private val importer: (JSONObject, PluginSettingsTransferProvider.Source, PluginSettingsTransferProvider.Request) -> PluginSettingsTransferProvider.Imported,
    private val now: () -> Long = System::currentTimeMillis,
    private val timeZone: TimeZone = TimeZone.getDefault(),
    private val log: (String, Throwable) -> Unit = { _, _ -> },
) {

    /** The plugin package that answers. */
    data class Identity(val packageName: String, val versionCode: Long, val versionName: String?)

    /** The request extras, as read from the Bundle (absent or of another type: null). */
    data class CallExtras(
        val protocolVersion: Int? = null,
        val hostPackageName: String? = null,
        val hostVersionCode: Long? = null,
        val purpose: String? = null,
        val payload: String? = null,
    )

    /** The result Bundle; null fields are not put. */
    data class CallResult(
        val protocolVersion: Int = Contract.PROTOCOL_VERSION,
        val payload: String? = null,
        val entries: Int? = null,
        val sensitive: Boolean? = null,
        val written: Int? = null,
        val skipped: Int? = null,
        val restartNeeded: Boolean? = null,
        val error: String? = null,
    )

    /**
     * Answers [method]: throws [SecurityException] for a caller without a package name or without
     * [Contract.PLUGIN_PERMISSION] before anything else, returns null for a method the contract does not define, and
     * otherwise a result (an error code included).
     */
    fun call(method: String, callingPackage: String?, callerPermitted: Boolean, extras: CallExtras): CallResult? {
        checkCaller(callingPackage, callerPermitted)
        if (method != Contract.METHOD_EXPORT_SETTINGS && method != Contract.METHOD_IMPORT_SETTINGS) return null
        val version = extras.protocolVersion
        if (version == null || version !in 1..Contract.PROTOCOL_VERSION) return failure(Contract.ERROR_UNSUPPORTED_PROTOCOL)
        val request = PluginSettingsTransferProvider.Request(
            hostPackageName = extras.hostPackageName ?: callingPackage!!,
            hostVersionCode = extras.hostVersionCode ?: 0L,
            purpose = if (method == Contract.METHOD_EXPORT_SETTINGS) extras.purpose else importPurposeOf(extras.purpose),
        )
        return try {
            if (method == Contract.METHOD_EXPORT_SETTINGS) export(request) else import(request, extras.payload)
        } catch (e: SecurityException) {
            throw e
        } catch (e: PluginSettingsTransferException) {
            log("$method: ${e.code}", e)
            failure(e.code)
        } catch (e: Exception) {
            log("$method failed", e)
            failure(Contract.ERROR_FAILED)
        }
    }

    /** [Contract.PURPOSE_UNDO] when the host asks for it, else [Contract.PURPOSE_IMPORT] (absent: a host before 6.8.1). */
    private fun importPurposeOf(purpose: String?): String =
        if (purpose == Contract.PURPOSE_UNDO) Contract.PURPOSE_UNDO else Contract.PURPOSE_IMPORT

    /** Whether the plugin process restarts after answering [result] of an import ([PluginSettingsTransferProvider.restartProcessAfterImport]). */
    fun shouldRestart(result: CallResult, restartProcessAfterImport: Boolean): Boolean =
        restartProcessAfterImport && result.error == null && result.restartNeeded == true

    private fun export(request: PluginSettingsTransferProvider.Request): CallResult {
        val exported = exporter(request)
        val identity = identity()
        val document = JSONObject()
            .put(Contract.PAYLOAD_KEY_FORMAT, Contract.PAYLOAD_FORMAT)
            .put(Contract.PAYLOAD_KEY_FORMAT_VERSION, Contract.PAYLOAD_FORMAT_VERSION)
            .put(Contract.PAYLOAD_KEY_PACKAGE_NAME, identity.packageName)
            .put(Contract.PAYLOAD_KEY_VERSION_CODE, identity.versionCode)
        identity.versionName?.let { document.put(Contract.PAYLOAD_KEY_VERSION_NAME, it) }
        document
            .put(Contract.PAYLOAD_KEY_EXPORTED_AT, timestamp())
            .put(Contract.PAYLOAD_KEY_ENTRIES, exported.entries)
            .put(Contract.PAYLOAD_KEY_SETTINGS, exported.settings)
        val text = document.toString()
        if (utf8Length(text) > Contract.MAX_PAYLOAD_BYTES) return failure(Contract.ERROR_TOO_LARGE)
        return CallResult(payload = text, entries = exported.entries, sensitive = exported.sensitive)
    }

    private fun import(request: PluginSettingsTransferProvider.Request, payload: String?): CallResult {
        if (payload == null) return failure(Contract.ERROR_INVALID_PAYLOAD)
        if (utf8Length(payload) > Contract.MAX_PAYLOAD_BYTES) return failure(Contract.ERROR_TOO_LARGE)
        val document = try {
            JSONObject(payload)
        } catch (_: JSONException) {
            return failure(Contract.ERROR_INVALID_PAYLOAD)
        }
        if (document.opt(Contract.PAYLOAD_KEY_FORMAT) != Contract.PAYLOAD_FORMAT) return failure(Contract.ERROR_INVALID_PAYLOAD)
        val formatVersion = integralOrNull(document.opt(Contract.PAYLOAD_KEY_FORMAT_VERSION))
        if (formatVersion == null || formatVersion < 1) return failure(Contract.ERROR_INVALID_PAYLOAD)
        if (formatVersion > Contract.PAYLOAD_FORMAT_VERSION) return failure(Contract.ERROR_NEWER_FORMAT)
        if (document.opt(Contract.PAYLOAD_KEY_PACKAGE_NAME) != identity().packageName) return failure(Contract.ERROR_INVALID_PAYLOAD)
        val settings = document.opt(Contract.PAYLOAD_KEY_SETTINGS) as? JSONObject ?: return failure(Contract.ERROR_INVALID_PAYLOAD)
        val source = PluginSettingsTransferProvider.Source(
            packageName = document.getString(Contract.PAYLOAD_KEY_PACKAGE_NAME),
            versionCode = integralOrNull(document.opt(Contract.PAYLOAD_KEY_VERSION_CODE)),
            versionName = document.opt(Contract.PAYLOAD_KEY_VERSION_NAME) as? String,
            exportedAt = document.opt(Contract.PAYLOAD_KEY_EXPORTED_AT) as? String,
        )
        val imported = try {
            importer(settings, source, request)
        } catch (e: JSONException) {
            log("${Contract.METHOD_IMPORT_SETTINGS}: unreadable settings", e)
            return failure(Contract.ERROR_INVALID_PAYLOAD)
        }
        return CallResult(written = imported.written, skipped = imported.skipped, restartNeeded = imported.restartNeeded)
    }

    private fun timestamp(): String = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        .apply { timeZone = this@PluginSettingsTransferEngine.timeZone }
        .format(Date(now()))

    companion object {

        fun failure(code: String) = CallResult(error = code)

        fun checkCaller(callingPackage: String?, callerPermitted: Boolean) {
            if (callingPackage.isNullOrEmpty()) throw SecurityException("Plugin settings transfer: the caller has no package name")
            if (!callerPermitted) throw SecurityException("Plugin settings transfer: $callingPackage does not hold ${Contract.PLUGIN_PERMISSION}")
        }

        fun utf8Length(text: String): Int = text.toByteArray(Charsets.UTF_8).size

        /** A JSON number without a fraction as a [Long]; null for anything else or a number out of range. */
        fun integralOrNull(value: Any?): Long? = when (value) {
            is Int -> value.toLong()
            is Long -> value
            is Short -> value.toLong()
            is Byte -> value.toLong()
            is BigInteger -> if (value.bitLength() < 64) value.toLong() else null
            is BigDecimal -> try {
                value.longValueExact()
            } catch (_: ArithmeticException) {
                null
            }
            is Double -> value.takeIf { it == Math.rint(it) && it >= -9.223372036854776E18 && it < 9.223372036854776E18 }?.toLong()
            is Float -> integralOrNull(value.toDouble())
            else -> null
        }

        /** A JSON number as a finite [Float]; null for anything else. */
        fun finiteFloatOrNull(value: Any?): Float? = when (value) {
            is Number -> value.toDouble().toFloat().takeIf { it.isFinite() }
            else -> null
        }
    }
}
