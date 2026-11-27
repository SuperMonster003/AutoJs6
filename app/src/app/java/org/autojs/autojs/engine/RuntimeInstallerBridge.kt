package org.autojs.autojs.engine

import android.content.Context
import com.google.gson.JsonElement
import com.google.gson.JsonParser
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.autojs.autojs.core.plugin.installer.InstallerError
import org.autojs.autojs.core.plugin.installer.InstallerJson
import org.autojs.autojs.core.plugin.installer.InstallerPluginException
import org.autojs.autojs.core.plugin.installer.InstallerSessionListener
import org.autojs.autojs.runtime.api.installer.InstallerOperation
import org.autojs.autojs.runtime.api.installer.InstallerScriptArguments
import org.autojs.autojs.runtime.api.installer.InstallerScriptOptions
import org.autojs.autojs.runtime.api.installer.InstallerScriptValues
import org.autojs.autojs.runtime.api.installer.InstallerService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The `installer` family of [RuntimeSystemBridge] (api-coverage P3.1b), split out in docs/inrt-slim/ROADMAP.md P6.24 (D56) so
 * the system bridge gets it from [NodeBridgePluginModules.Delegate.installer]: the calls use an [InstallerService] owned by
 * this object and answer `{value}` or `{error}` (the fields of [InstallerError]); closing it cancels the open sessions.
 *
 * zh-CN: [RuntimeSystemBridge] 的 `installer` 族 (api-coverage P3.1b), 在 docs/inrt-slim/ROADMAP.md P6.24 (D56) 中拆出, 系统桥改由
 * [NodeBridgePluginModules.Delegate.installer] 取得: 调用使用本对象持有的 [InstallerService], 应答 `{value}` 或 `{error}` ([InstallerError]
 * 的字段); 关闭时取消已打开的会话.
 */
internal class RuntimeInstallerBridge(
    private val context: Context,
    private val resolveFile: (String) -> File?,
) : NodeBridgePluginModules.Invoker {

    private val installerJob = SupervisorJob()
    private var installerService: InstallerService? = null
    private val installer: InstallerService
        get() = synchronized(this) { installerService ?: InstallerService(context, installerJob).also { installerService = it } }
    private val sessions = ConcurrentHashMap<String, InstallerSession>()

    /** Installer answers `{value}` or `{error}` (the fields of [InstallerError]), so the runtime builds its InstallerError. */
    override fun invoke(method: String, args: JSONArray): Any? = try {
        JSONObject().put("value", RuntimeSystemBridge.wrap(installerValue(method, args)))
    } catch (failure: InstallerPluginException) {
        JSONObject().put("error", installerError(failure.error))
    }

    private fun installerValue(method: String, args: JSONArray): Any? = when (method) {
        "isAvailable" -> blocking { installer.isAvailable() }
        "status" -> blocking { installer.status() }
        "isDefault" -> blocking { installer.isDefault() }
        "users" -> blocking { InstallerScriptValues.users(installer.users()) }
        "inspect" -> blocking { InstallerScriptValues.json(installer.inspect(InstallerScriptArguments.inspect(RuntimeSystemBridge.plain(args.get(0)), cwd()))) }
        "install" -> {
            val plan = InstallerScriptArguments.sources(RuntimeSystemBridge.plain(args.get(0)), cwd())
            val options = InstallerScriptOptions.install(json(args, 1))
            blocking { InstallerScriptValues.completion(installer.install(plan, options), plan.isBatch) }
        }
        "uninstall" -> {
            val packageName = InstallerScriptArguments.packageName(RuntimeSystemBridge.plain(args.get(0)))
            val options = InstallerScriptOptions.uninstall(json(args, 1))
            blocking { InstallerScriptValues.uninstallResult(installer.uninstall(packageName, options)) }
        }
        "setDefault" -> {
            val enabled = InstallerScriptOptions.enabled(json(args, 0))
            val options = InstallerScriptOptions.setDefault(json(args, 1))
            blocking { installer.setDefault(enabled, options.authorizer, options.mode) }
        }
        "authorizerState" -> blocking { installer.authorizerState(if (args.isNull(0)) org.autojs.plugin.installer.api.InstallerContract.AUTHORIZER_AUTO else args.getString(0)) }
        "authorizerRequest" -> {
            val timeout = if (args.isNull(1)) org.autojs.plugin.installer.api.InstallerContract.DEFAULT_USER_ACTION_TIMEOUT_MILLIS else args.getLong(1)
            blocking { installer.requestAuthorizer(args.getString(0), timeout) }
        }
        "sessionOpen" -> {
            val plan = InstallerScriptArguments.sources(RuntimeSystemBridge.plain(args.get(0)), cwd())
            val options = InstallerScriptOptions.install(json(args, 1))
            val session = InstallerSession(plan.isBatch)
            session.operation = installer.newSession(plan, options, session)
            sessions[session.operation.id] = session
            mapOf("id" to session.operation.id, "state" to session.operation.state)
        }
        "sessionStart" -> session(args).also { it.operation.start() }.operation.state
        "sessionState" -> session(args).operation.state
        "sessionDrain" -> session(args).drain()
        "sessionCancel" -> session(args).operation.cancel()
        "sessionWait" -> {
            val session = session(args)
            val timeout = if (args.isNull(1)) null else args.getLong(1)
            blocking { InstallerScriptValues.completion(session.operation.await(timeout), session.isBatch) }
        }
        "sessionClose" -> sessions.remove(args.getString(0))?.let { it.operation.close(); true } ?: false
        else -> throw IllegalArgumentException("Unknown ${RuntimeSystemBridge.INSTALLER} method: $method")
    }

    private fun session(args: JSONArray) = sessions[args.getString(0)] ?: throw IllegalArgumentException("No installer session with id ${args.optString(0)}")

    private fun cwd(): String? = resolveFile(".")?.path

    private fun <T> blocking(block: suspend () -> T): T = runBlocking { withTimeout(CALL_TIMEOUT_MS) { block() } }

    private fun json(args: JSONArray, index: Int): JsonElement? =
        if (index >= args.length() || args.isNull(index)) null else JsonParser.parseString(args.get(index).let { if (it is String) JSONObject.quote(it) else it.toString() })

    override fun close() {
        sessions.values.forEach { it.operation.cancelSilently() }
        sessions.clear()
        synchronized(this) { installerService?.close() }
        installerJob.cancel()
    }

    private class InstallerSession(val isBatch: Boolean) : InstallerSessionListener {
        lateinit var operation: InstallerOperation
        private val events = ArrayList<JSONObject>()

        fun drain(): JSONArray = synchronized(events) { JSONArray(events.toList()).also { events.clear() } }

        private fun add(event: JSONObject) = synchronized(events) { events.add(event) }

        override fun onStage(stage: String, detail: InstallerJson.StageDetail) {
            add(JSONObject().put("type", "stage").put("stage", stage).put("detail", JSONObject().apply {
                detail.index?.let { put("index", it) }
                detail.packageName?.let { put("packageName", it) }
            }))
        }

        override fun onProgress(progress: Float, detail: InstallerJson.ProgressDetail) {
            add(JSONObject().put("type", "progress").put("progress", progress.toDouble()).put("detail", JSONObject()
                .put("bytesWritten", detail.bytesWritten ?: 0L).put("totalBytes", detail.totalBytes ?: 0L).apply { detail.index?.let { put("index", it) } }))
        }

        override fun onCompleted(completion: InstallerJson.Completion) {
            add(JSONObject().put("type", "complete").put("result", RuntimeSystemBridge.wrap(InstallerScriptValues.completion(completion, isBatch))))
        }

        override fun onFailed(error: InstallerError) {
            add(JSONObject().put("type", "error").put("error", installerError(error)))
        }
    }

    companion object {

        private const val CALL_TIMEOUT_MS = 15 * 60 * 1000L

        fun installerError(error: InstallerError): JSONObject = JSONObject().put("code", error.code).put("message", error.message)
            .put("retryable", error.retryable).put("status", error.status ?: JSONObject.NULL).put("systemMessage", error.systemMessage ?: JSONObject.NULL)
            .put("packageName", error.packageName ?: JSONObject.NULL).put("authorizer", error.authorizer ?: JSONObject.NULL)

    }

}
