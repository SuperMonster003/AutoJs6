package org.autojs.autojs.model.script

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.autojs.autojs.AutoJs
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.debug.DebugStartRequest
import org.autojs.autojs.core.plugin.jvm.JvmSourceExplicitRunner
import org.autojs.autojs.engine.HostEngines
import org.autojs.autojs.execution.ExecutionConfig
import org.autojs.autojs.execution.ScriptExecution
import org.autojs.autojs.execution.SimpleScriptExecutionListener
import org.autojs.autojs.external.fileprovider.AppFileProvider
import org.autojs.autojs.HostUi
import org.autojs.autojs.runtime.api.Mime
import org.autojs.autojs.runtime.exception.ScriptInterruptedException
import org.autojs.autojs.script.JvmFileSource
import org.autojs.autojs.script.JavaScriptSource
import org.autojs.autojs.script.PythonScriptSource
import org.autojs.autojs.script.ScriptLaunchSourceFactory
import org.autojs.autojs.script.ScriptSource
import org.autojs.autojs.ui.jvm.JvmSourcePluginUi
import org.autojs.autojs.util.IntentUtils
import org.autojs.autojs.util.IntentUtils.ToastExceptionHolder
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.mozilla.javascript.RhinoException
import java.io.File
import java.io.FileFilter

/**
 * Created by Stardust on May 3, 2017.
 */
object Scripts {

    private val globalAppContext: Context = GlobalAppContext.get()

    const val ACTION_ON_EXECUTION_FINISHED = "ACTION_ON_EXECUTION_FINISHED"
    const val EXTRA_EXCEPTION_MESSAGE = "message"
    const val EXTRA_EXCEPTION_LINE_NUMBER = "lineNumber"
    const val EXTRA_EXCEPTION_COLUMN_NUMBER = "columnNumber"

    @JvmField
    val FILE_FILTER = FileFilter { file -> ScriptFileFilterPolicy.accepts(file, PythonScriptSource.isPreviewEnabled()) }

    private val BROADCAST_SENDER_SCRIPT_EXECUTION_LISTENER = object : SimpleScriptExecutionListener() {

        override fun onSuccess(execution: ScriptExecution, result: Any?) {
            globalAppContext.sendBroadcast(newExecutionFinishedIntent())
        }

        override fun onException(execution: ScriptExecution, e: Throwable) {
            val rhinoException = getRhinoException(e)
            var line = -1
            var col = 0
            if (rhinoException != null) {
                line = rhinoException.lineNumber()
                col = rhinoException.columnNumber()
            }
            if (ScriptInterruptedException.causedByInterrupt(e)) {
                globalAppContext.sendBroadcast(
                    newExecutionFinishedIntent()
                        .putExtra(EXTRA_EXCEPTION_LINE_NUMBER, line)
                        .putExtra(EXTRA_EXCEPTION_COLUMN_NUMBER, col)
                )
            } else {
                globalAppContext.sendBroadcast(
                    newExecutionFinishedIntent()
                        .putExtra(EXTRA_EXCEPTION_MESSAGE, HostEngines.delegate.failureMessage(globalAppContext, e))
                        .putExtra(EXTRA_EXCEPTION_LINE_NUMBER, line)
                        .putExtra(EXTRA_EXCEPTION_COLUMN_NUMBER, col)
                )
            }
        }

    }

    private fun newExecutionFinishedIntent(): Intent {
        return Intent(ACTION_ON_EXECUTION_FINISHED).setPackage(globalAppContext.packageName)
    }

    @JvmStatic
    fun openByOtherApps(uri: Uri) {
        IntentUtils.viewFile(
            globalAppContext,
            uri,
            Mime.TEXT_PLAIN,
            AppFileProvider.AUTHORITY,
            ToastExceptionHolder(globalAppContext),
        )
    }

    @JvmStatic
    fun openByOtherApps(file: File) {
        openByOtherApps(Uri.fromFile(file))
    }

    @JvmStatic
    fun edit(context: Context, file: ScriptFile) {
        HostUi.delegate.editFile(context, file.simplifiedName, file.path, true)
    }

    @JvmStatic
    fun edit(context: Context, path: String) {
        edit(context, ScriptFile(path))
    }

    @JvmStatic
    fun run(context: Context, file: ScriptFile): ScriptExecution? = try {
        val launchStartedAt = android.os.SystemClock.elapsedRealtime()
        val persisted = ScriptLaunchSourceFactory.capturePersistedLaunchContext(file.path)
        val launch = ScriptLaunchSourceFactory.createPersistedPathLaunch(
            path = file.path,
            sourceKind = persisted.sourceKind,
            projectRoot = persisted.projectRoot,
        )
        executeLaunch(context, launch, launch.createExecutionConfig().apply { nodeLaunchStartedAtMs = launchStartedAt })
    } catch (e: Exception) {
        e.printStackTrace()
        ViewUtils.showToast(context, e.message, true)
        null
    }

    /** Runs a user-selected file and may show the foreground Python plugin availability prompt. */
    @JvmStatic
    fun runInteractive(context: Context, file: ScriptFile): ScriptExecution? = try {
        val launchStartedAt = android.os.SystemClock.elapsedRealtime()
        val persisted = ScriptLaunchSourceFactory.capturePersistedLaunchContext(file.path)
        val launch = ScriptLaunchSourceFactory.createPersistedPathLaunch(
            path = file.path,
            sourceKind = persisted.sourceKind,
            projectRoot = persisted.projectRoot,
        )
        executeInteractiveLaunch(context, launch, launch.createExecutionConfig().apply { nodeLaunchStartedAtMs = launchStartedAt })
    } catch (e: Exception) {
        e.printStackTrace()
        ViewUtils.showToast(context, e.message, true)
        null
    }

    @JvmStatic
    fun run(context: Context, source: ScriptSource): ScriptExecution? {
        return run(context, source, null)
    }

    @JvmStatic
    fun run(context: Context, source: ScriptSource, workingDirectory: String?): ScriptExecution? = try {
        val launchStartedAt = android.os.SystemClock.elapsedRealtime()
        val launch = ScriptLaunchSourceFactory.createSourceLaunch(source, workingDirectory)
        executeLaunch(context, launch, launch.createExecutionConfig().apply { nodeLaunchStartedAtMs = launchStartedAt })
    } catch (e: Exception) {
        e.printStackTrace()
        ViewUtils.showToast(context, e.message, true)
        null
    }

    @JvmStatic
    fun createLaunchExecutionConfig(
        launch: ScriptLaunchSourceFactory.Launch,
        base: ExecutionConfig,
    ): ExecutionConfig = launch.createExecutionConfig(base)

    @JvmStatic
    fun executeLaunch(
        context: Context,
        launch: ScriptLaunchSourceFactory.Launch,
    ): ScriptExecution? = executeLaunch(context, launch, launch.createExecutionConfig())

    @JvmStatic
    fun executeLaunch(
        context: Context,
        launch: ScriptLaunchSourceFactory.Launch,
        config: ExecutionConfig,
    ): ScriptExecution? = try {
        val source = launch.source
        if (source is JvmFileSource) {
            JvmSourceExplicitRunner.runJvmSourceExplicit(
                file = source.file,
                config = config,
                overriddenFullPath = source.overriddenFullPath,
                originUri = source.originUri,
            )
        } else {
            AutoJs.instance.scriptEngineService.execute(source, config)
        }
    } catch (e: Exception) {
        e.printStackTrace()
        ViewUtils.showToast(context, e.message, true)
        null
    }

    /**
     * Foreground-only execution entry. Background callers must keep using [executeLaunch] so they
     * never show a dialog or start Plugin Center.
     */
    @JvmStatic
    fun executeInteractiveLaunch(
        context: Context,
        launch: ScriptLaunchSourceFactory.Launch,
    ): ScriptExecution? = executeInteractiveLaunch(context, launch, launch.createExecutionConfig())

    @JvmStatic
    fun executeInteractiveLaunch(
        context: Context,
        launch: ScriptLaunchSourceFactory.Launch,
        config: ExecutionConfig,
    ): ScriptExecution? {
        if (
            launch.source is JvmFileSource &&
            !JvmSourcePluginUi.ensureAvailableForInteractiveLaunch(context, launch.source.sourceKind)
        ) {
            return null
        }
        if (!HostEngines.delegate.ensureInteractiveLaunch(context, launch.engineName)) {
            return null
        }
        HostEngines.delegate.authorizeInteractiveExecution(config, context, launch.engineName)
        return executeLaunch(context, launch, config)
    }

    /**
     * What only a Python run the user started may do (interactive input, long running execution); the app flavor grants it
     * ([HostEngines]), a packaged app has no Python engine.
     * zh-CN: 只有用户发起的 Python 运行才能做的事 (交互输入, 长时运行); 由 app 风味授予 ([HostEngines]), 打包应用没有 Python 引擎.
     */
    @JvmStatic
    fun authorizeInteractivePythonExecution(config: ExecutionConfig, context: Context) {
        HostEngines.delegate.authorizeInteractiveExecution(config, context, PythonScriptSource.ENGINE)
    }

    @JvmStatic
    @JvmOverloads
    fun runWithBroadcastSender(
        file: File,
        workingDirectory: String?,
        overriddenFullPath: String?,
        originUri: String? = null,
        semanticDisplayName: String? = null,
        originMimeType: String? = null,
    ): ScriptExecution? = runWithBroadcastSenderInternal(
        file = file,
        workingDirectory = workingDirectory,
        overriddenFullPath = overriddenFullPath,
        originUri = originUri,
        semanticDisplayName = semanticDisplayName,
        originMimeType = originMimeType,
        interactiveContext = null,
    )

    /** Editor/user-gesture counterpart which may show the Python plugin availability prompt. */
    @JvmStatic
    @JvmOverloads
    fun runWithBroadcastSenderInteractive(
        context: Context,
        file: File,
        workingDirectory: String?,
        overriddenFullPath: String?,
        originUri: String? = null,
        semanticDisplayName: String? = null,
        originMimeType: String? = null,
        debugRequest: DebugStartRequest? = null,
    ): ScriptExecution? = runWithBroadcastSenderInternal(
        file = file,
        workingDirectory = workingDirectory,
        overriddenFullPath = overriddenFullPath,
        originUri = originUri,
        semanticDisplayName = semanticDisplayName,
        originMimeType = originMimeType,
        interactiveContext = context,
        debugRequest = debugRequest,
    )

    private fun runWithBroadcastSenderInternal(
        file: File,
        workingDirectory: String?,
        overriddenFullPath: String?,
        originUri: String?,
        semanticDisplayName: String?,
        originMimeType: String?,
        interactiveContext: Context?,
        debugRequest: DebugStartRequest? = null,
    ): ScriptExecution? {
        val launchStartedAt = android.os.SystemClock.elapsedRealtime()
        val launch = ScriptLaunchSourceFactory.createSemanticFileLaunch(
            sourceFile = file,
            semanticPath = overriddenFullPath,
            semanticUri = originUri,
            semanticDisplayName = semanticDisplayName,
            semanticMimeType = originMimeType,
            workingDirectory = workingDirectory,
            defaultWorkingDirectory = file.parent ?: "",
        )
        if (interactiveContext != null && !HostEngines.delegate.ensureInteractiveLaunch(interactiveContext, launch.engineName)) {
            return null
        }
        val source = launch.source.apply {
            this.overriddenFullPath = overriddenFullPath
            this.originUri = originUri
        }
        if (
            interactiveContext != null &&
            source is JvmFileSource &&
            !JvmSourcePluginUi.ensureAvailableForInteractiveLaunch(interactiveContext, source.sourceKind)
        ) {
            return null
        }
        val config = launch.createExecutionConfig().apply { nodeLaunchStartedAtMs = launchStartedAt }
        if (interactiveContext != null) {
            HostEngines.delegate.authorizeInteractiveExecution(config, interactiveContext, launch.engineName)
        }
        // Only Rhino scripts are debugged; the others run as usual and the request is not taken (P1.9).
        // zh-CN: 只调试 Rhino 脚本; 其他脚本照常运行, 请求不被取走 (P1.9).
        if (debugRequest != null && source !is JvmFileSource && launch.engineName == JavaScriptSource.ENGINE) {
            config.debugRequest = debugRequest
        }
        return if (source is JvmFileSource) {
            JvmSourceExplicitRunner.runJvmSourceExplicit(
                file = source.file,
                listener = BROADCAST_SENDER_SCRIPT_EXECUTION_LISTENER,
                config = config,
                overriddenFullPath = source.overriddenFullPath,
                originUri = source.originUri,
            )
        } else {
            AutoJs.instance.scriptEngineService.execute(
                source,
                BROADCAST_SENDER_SCRIPT_EXECUTION_LISTENER,
                config,
            )
        }
    }

    @JvmStatic
    fun runRepeatedly(scriptFile: ScriptFile, loopTimes: Int, delay: Long, interval: Long) {
        val persisted = ScriptLaunchSourceFactory.capturePersistedLaunchContext(scriptFile.path)
        val launch = ScriptLaunchSourceFactory.createPersistedPathLaunch(
            path = scriptFile.path,
            sourceKind = persisted.sourceKind,
            projectRoot = persisted.projectRoot,
        )
        executeLaunch(
            globalAppContext,
            launch,
            launch.createExecutionConfig(
                ExecutionConfig(
                    delay = delay,
                    loopTimes = loopTimes,
                    interval = interval,
                )
            )
        )
    }

    fun getRhinoException(throwable: Throwable?): RhinoException? {
        var e = throwable
        while (e != null) {
            if (e is RhinoException) {
                return e
            }
            e = e.cause
        }
        return null
    }

    @JvmStatic
    fun send(context: Context, file: ScriptFile) {
        IntentUtils.sendFile(
            context,
            file.path,
            AppFileProvider.AUTHORITY,
            ToastExceptionHolder(context),
        )
    }

}
