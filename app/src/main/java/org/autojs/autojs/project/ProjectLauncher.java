package org.autojs.autojs.project;

import android.content.Context;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import org.autojs.autojs.engine.NodeProjectRunner;
import org.autojs.autojs.engine.NodeProjectLaunchDiagnostics;
import org.autojs.autojs.engine.ScriptEngineService;
import org.autojs.autojs.execution.ExecutionConfig;
import org.autojs.autojs.execution.ScriptExecution;
import org.autojs.autojs.execution.ScriptExecutionListener;
import org.autojs.autojs.model.script.Scripts;
import org.autojs.autojs.script.NodeProjectLaunchDescriptor;
import org.autojs.autojs.script.NodeProjectLaunchSource;
import org.autojs.autojs.script.NodeProjectLaunchOptions;
import org.autojs.autojs.script.PythonProjectLaunchAdmission;
import org.autojs.autojs.script.PythonProjectLaunchPolicy;
import org.autojs.autojs.script.ScriptLaunchSourceFactory;
import org.autojs.autojs.script.ScriptSource;
import org.autojs.autojs6.R;

import java.io.File;
import java.util.function.BiConsumer;

public class ProjectLauncher {

    private static final String TAG = "ProjectLauncher";

    @NonNull
    private final String mProjectDir;

    @NonNull
    private final File mMainScriptFile;

    @NonNull
    private final File mProjectRoot;

    private final boolean mNodeProject;

    @Nullable
    private final PythonProjectLaunchAdmission mPythonProjectAdmission;

    @Nullable
    private final ProjectConfig mProjectConfig;

    public ProjectLauncher(@NonNull String projectDir) {
        mProjectDir = projectDir;
        mProjectConfig = readProjectConfig(projectDir);
        mProjectRoot = new File(mProjectDir);
        File legacyMain = new File(
                mProjectDir,
                mProjectConfig == null
                        ? ProjectConfig.DEFAULT_MAIN_SCRIPT_FILE_NAME
                        : mProjectConfig.getMainScriptFileName()
        );
        mPythonProjectAdmission = PythonProjectLaunchPolicy.inspect(mProjectRoot, legacyMain);
        File nodeProjectEntry = mPythonProjectAdmission == null
                ? NodeProjectRunner.resolveProjectEntryFileIfNodeProject(mProjectRoot)
                : null;
        mNodeProject = nodeProjectEntry != null;
        mMainScriptFile = mPythonProjectAdmission != null
                ? mPythonProjectAdmission.getEntryFile()
                : nodeProjectEntry == null ? legacyMain : nodeProjectEntry;
    }

    /**
     * Projects sent by the VS Code extension may omit APK packaging metadata (packageName / versionName / versionCode),
     * so the strict reader (which also repairs malformed JSON) is tried first and the execution reader fills in minimal descriptors.
     * zh-CN: VS Code 扩展发来的项目可以不写 APK 打包字段 (packageName / versionName / versionCode),
     * 因此先用严格读取 (它还能修复格式有误的 JSON), 读不到时再用只要求 name 与 main 的运行用读取.
     */
    @Nullable
    private static ProjectConfig readProjectConfig(@NonNull String projectDir) {
        ProjectConfig config = ProjectConfig.fromProjectDir(projectDir);
        return config != null ? config : ProjectConfig.fromProjectDirForExecution(projectDir);
    }

    @NonNull
    public File getMainScriptFile() {
        return mMainScriptFile;
    }

    @Nullable
    public ProjectConfig getProjectConfig() {
        return mProjectConfig;
    }

    public void launch(ScriptEngineService service) {
        launch(service, null, null, null);
    }

    public void launchInteractive(ScriptEngineService service, @NonNull Context context) {
        launch(service, context, null, null);
    }

    /**
     * Launches the main script after [prepare] has seen its source and config, which it may change or reject by throwing
     * (3-Probe Debugger ROADMAP P1.7); returns the execution.
     * zh-CN: 在 [prepare] 检查过主脚本的源与配置 (可修改, 也可抛出异常拒绝) 之后启动它 (3-Probe Debugger ROADMAP P1.7); 返回执行.
     */
    @NonNull
    public ScriptExecution launch(ScriptEngineService service, @NonNull BiConsumer<ScriptSource, ExecutionConfig> prepare) {
        return launch(service, null, null, prepare);
    }

    /**
     * Like {@link #launch(ScriptEngineService, BiConsumer)}, with [listener] hearing the start and the end of the execution
     * (a Node.js debug launch, 3-Probe Debugger ROADMAP P2.6, Q79).
     * zh-CN: 与 {@link #launch(ScriptEngineService, BiConsumer)} 相同, 另由 [listener] 获知执行的开始与结束 (Node.js 调试启动, 3-Probe Debugger ROADMAP P2.6, Q79).
     */
    @NonNull
    public ScriptExecution launch(
            ScriptEngineService service,
            @NonNull ScriptExecutionListener listener,
            @NonNull BiConsumer<ScriptSource, ExecutionConfig> prepare
    ) {
        return launch(service, null, listener, prepare);
    }

    /** The engine name of the source of the main script (3-Probe Debugger ROADMAP P1.7). zh-CN: 主脚本源的引擎名 (3-Probe Debugger ROADMAP P1.7). */
    @NonNull
    public String getMainScriptEngineName() {
        if (!mMainScriptFile.exists()) {
            throw new IllegalStateException("main script does not exist: " + mMainScriptFile.getAbsolutePath());
        }
        return createMainScriptLaunch().getSource().getEngineName();
    }

    private ScriptExecution launch(
            ScriptEngineService service,
            @Nullable Context interactiveContext,
            @Nullable ScriptExecutionListener listener,
            @Nullable BiConsumer<ScriptSource, ExecutionConfig> prepare
    ) {
        if (!mMainScriptFile.exists()) {
            throw new RuntimeException(service.getLanguageContext().getString(R.string.error_project_main_script_file_with_abs_path_does_not_exist, mMainScriptFile.getAbsolutePath()));
        }
        ScriptLaunchSourceFactory.Launch launch = createMainScriptLaunch();
        ExecutionConfig config = launch.createExecutionConfig();
        if (mProjectConfig != null) {
            config.getScriptConfig().setFeatures(mProjectConfig.getFeatures());
        }
        if (mPythonProjectAdmission != null && interactiveContext != null) {
            Scripts.authorizeInteractivePythonExecution(config, interactiveContext);
        }
        if (prepare != null) {
            prepare.accept(launch.getSource(), config);
        }
        return service.execute(launch.getSource(), listener, config);
    }

    @NonNull
    private ScriptLaunchSourceFactory.Launch createMainScriptLaunch() {
        if (mPythonProjectAdmission != null) {
            return ScriptLaunchSourceFactory.createPythonProjectLaunch(mPythonProjectAdmission, mProjectDir);
        }
        if (!mNodeProject) {
            return ScriptLaunchSourceFactory.createPathLaunch(
                    mMainScriptFile.getPath(),
                    null,
                    mProjectDir,
                    mProjectDir
            );
        }
        NodeProjectLaunchOptions launchOptions;
        try {
            launchOptions = NodeProjectLaunchDescriptor.readOptionsOrDefault(mProjectRoot);
        } catch (RuntimeException e) {
            logNodeProjectLaunchFailure("descriptor", null, null, e);
            throw e;
        }
        ScriptLaunchSourceFactory.Launch launch;
        try {
            launch = ScriptLaunchSourceFactory.createNodeProjectLaunch(
                    mProjectRoot,
                    mMainScriptFile,
                    "main",
                    launchOptions,
                    null,
                    mProjectDir
            );
        } catch (RuntimeException e) {
            logNodeProjectLaunchFailure("launch_source", null, null, e);
            throw e;
        }
        NodeProjectLaunchSource launchSource = launch.getNodeProjectLaunchSource();
        NodeProjectRunner.ProjectRequest request;
        try {
            request = launch.buildNodeProjectRequestOrNull();
        } catch (RuntimeException e) {
            logNodeProjectLaunchFailure("project_request", launchSource, null, e);
            throw e;
        }
        try {
            if (request != null) {
                NodeProjectRunner.INSTANCE.resolveProjectLaunchPlanWithDescriptor(request);
            }
        } catch (RuntimeException e) {
            logNodeProjectLaunchFailure("project_request", launchSource, request, e);
            throw e;
        }
        return launch;
    }

    private void logNodeProjectLaunchFailure(
            @NonNull String stage,
            @Nullable NodeProjectLaunchSource launchSource,
            @Nullable NodeProjectRunner.ProjectRequest request,
            @NonNull Throwable error
    ) {
        Log.e(
                TAG,
                NodeProjectLaunchDiagnostics.launchFailureMarker(
                        stage,
                        mProjectRoot,
                        mMainScriptFile,
                        launchSource,
                        request,
                        error
                ),
                error
        );
    }

}
