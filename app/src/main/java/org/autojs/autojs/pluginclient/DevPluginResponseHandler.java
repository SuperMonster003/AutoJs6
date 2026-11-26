package org.autojs.autojs.pluginclient;

import android.annotation.SuppressLint;
import android.content.Context;
import android.text.TextUtils;
import android.util.Log;
import androidx.annotation.Nullable;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import io.reactivex.Observable;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;
import org.autojs.autojs.AutoJs;
import org.autojs.autojs.engine.ScriptEngine;
import org.autojs.autojs.execution.ScriptExecution;
import org.autojs.autojs.io.Zip;
import org.autojs.autojs.model.explorer.ExplorerRefreshNotifier;
import org.autojs.autojs.model.script.Scripts;
import org.autojs.autojs.pio.PFiles;
import org.autojs.autojs.project.ProjectLauncher;
import org.autojs.autojs.script.ScriptSource;
import org.autojs.autojs.script.StringScriptSource;
import org.autojs.autojs.ui.error.ErrorDialogActivity;
import org.autojs.autojs.util.MD5Utils;
import org.autojs.autojs.util.ViewUtils;
import org.autojs.autojs.util.WorkingDirectoryUtils;
import org.autojs.autojs6.R;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Created by Stardust on May 11, 2017.
 * Modified by SuperMonster003 as of Nov 15, 2026.
 */
public class DevPluginResponseHandler implements Handler {

    private static final String TAG = "DevPluginResponseHandler";

    private final Context mContext;
    public static final String TYPE_COMMAND = DevPluginService.TYPE_COMMAND;
    public static final String TYPE_BYTES_COMMAND = DevPluginService.TYPE_BYTES_COMMAND;

    private final Router mRouter;

    // Starts and ends reported to connections that declared `script.lifecycle` (JetBrains plugin roadmap P7.4).
    // zh-CN: 向声明了 `script.lifecycle` 的连接报告的开始与结束 (JetBrains 插件路线图 P7.4).
    private final RemoteScriptLifecycle mLifecycle;

    // Execution ids by view id, never the executions: a finished script must not stay reachable from this process-wide
    // handler (issue #597). zh-CN: 按 view id 记录执行 id, 从不持有执行本身: 已结束的脚本不能经这个进程级处理器保持可达 (issue #597).
    private final RemoteScriptExecutions mScriptExecutions;
    private final File mCacheDir;

    // Single remote scripts that need a real file (Python, .auto, Java / Kotlin) are written here.
    // zh-CN: 需要真实文件的单个远程脚本 (Python, .auto, Java / Kotlin) 写入此处.
    private final File mRemoteScriptDir;

    // The connection whose message is being routed (main thread, only during handle); null for other callers.
    // zh-CN: 正在路由其消息的连接 (主线程, 只在 handle 期间); 其他调用方为 null.
    @Nullable
    private JsonSocket mSource;

    @SuppressWarnings("ResultOfMethodCallIgnored")
    public DevPluginResponseHandler(Context context, File cacheDir, RemoteScriptLifecycle lifecycle) {
        mContext = context;
        mLifecycle = lifecycle;
        mScriptExecutions = new RemoteScriptExecutions(
                id -> AutoJs.getInstance().getScriptEngineService().getScriptExecution(id) != null,
                id -> {
                    boolean stopped = stopExecution(id);
                    if (stopped) {
                        lifecycle.stopRequested(id);
                    }
                    return stopped;
                }
        );
        mCacheDir = cacheDir;
        mRemoteScriptDir = new File(cacheDir.getParentFile(), "remote_script");
        if (cacheDir.exists()) {
            if (cacheDir.isDirectory()) {
                PFiles.deleteFilesOfDir(cacheDir);
            } else {
                cacheDir.delete();
                cacheDir.mkdirs();
            }
        }
        mRouter = new Router.RootRouter("type")
                .handler(TYPE_COMMAND, new Router("command")
                        .handler("run", data -> {
                            String script = data.get("script").getAsString();
                            String name = getName(data);
                            String id = data.get("id").getAsString();
                            runScript(mContext, id, name, script, RemoteScriptLifecycle.COMMAND_RUN);
                            return true;
                        })
                        .handler("stop", data -> {
                            String id = data.get("id").getAsString();
                            stopScript(id);
                            return true;
                        })
                        .handler("rerun", data -> {
                            String script = data.get("script").getAsString();
                            String name = getName(data);
                            String id = data.get("id").getAsString();
                            stopScript(id);
                            runScript(mContext, id, name, script, RemoteScriptLifecycle.COMMAND_RERUN);
                            return true;
                        })
                        .handler("save", data -> {
                            String script = data.get("script").getAsString();
                            String name = getName(data);
                            saveFile(name, getRelativePath(data), script);
                            return true;
                        })
                        .handler("stopAll", data -> {
                            mLifecycle.stopAllRequested();
                            AutoJs.getInstance().getScriptEngineService().stopAllAndToast();
                            return true;
                        }))
                .handler(TYPE_BYTES_COMMAND, new Router("bytes_command")
                        .handler("run_project", data -> {
                            String dir = data.get("dir").getAsString();
                            JsonElement id = data.get("id");
                            launchProject(id != null && id.isJsonPrimitive() ? id.getAsString() : dir, dir);
                            return true;
                        })
                        .handler("save_project", data -> {
                            saveProject(data.get("name").getAsString(), data.get("dir").getAsString(), getDeletedFiles(data));
                            return true;
                        }));
    }

    @Override
    public boolean handle(JsonObject data) {
        return handle(null, data);
    }

    /**
     * Routes a command [data] that [source] sent; scripts its commands start are reported to it when it declared
     * `script.lifecycle` (JetBrains plugin roadmap P7.4). Called on the main thread.
     * zh-CN: 路由 [source] 发来的命令 [data]; [source] 声明了 `script.lifecycle` 时, 其命令启动的脚本向它报告 (JetBrains 插件路线图 P7.4). 在主线程调用.
     */
    public boolean handle(@Nullable JsonSocket source, JsonObject data) {
        JsonSocket previous = mSource;
        mSource = source;
        try {
            return mRouter.handle(data);
        } finally {
            mSource = previous;
        }
    }

    /** A connection closed: the scripts it started are no longer reported to it. zh-CN: 连接已关闭: 不再向它报告其启动的脚本. */
    public void onConnectionClosed(JsonSocket socket) {
        mLifecycle.connectionClosed(socket);
    }

    /**
     * Unzip the archive into the per-project cache directory. Honors `override` (wipe the cache first so the
     * cache mirrors the extension's view of the project) and `deletedFiles` (remove files deleted on the PC).
     * zh-CN: 将归档解压到项目缓存目录. 尊重 `override` (先清空缓存, 使其与插件侧项目一致) 与 `deletedFiles` (删除 PC 侧已删除的文件).
     */
    public Observable<File> handleBytes(JsonObject data, JsonSocket.Bytes bytes) {
        JsonObject inner = data.get("data").getAsJsonObject();
        String id = inner.get("id").getAsString();
        String idMd5 = MD5Utils.md5(id);
        boolean override = inner.has("override") && inner.get("override").isJsonPrimitive() && inner.get("override").getAsBoolean();
        List<String> deletedFiles = getDeletedFiles(inner);
        return Observable
                .fromCallable(() -> {
                    File dir = new File(mCacheDir, idMd5);
                    if (override && dir.exists()) {
                        PFiles.deleteFilesOfDir(dir);
                    }
                    byte[] byteArray = bytes.byteString.toByteArray();
                    Zip.unzip(new ByteArrayInputStream(byteArray), dir);
                    deleteRelativeFiles(dir, deletedFiles);
                    return dir;
                })
                .subscribeOn(Schedulers.io());
    }

    private void runScript(Context context, String viewId, String name, String script, String command) {
        // Route by file name (TypeScript, Lua, Node.js / Bun / QuickJS markers, file-only languages) instead of
        // treating every remote script as Rhino JavaScript.
        // zh-CN: 按文件名路由 (TypeScript, Lua, Node.js / Bun / QuickJS 标记, 仅支持文件的语言), 而非一律按 Rhino JavaScript 处理.
        ScriptExecution execution = mLifecycle.launch(mSource, viewId, command,
                () -> RemoteScriptRunner.run(context, mRemoteScriptDir, viewId, name, script));
        if (execution != null) {
            mScriptExecutions.started(viewId, execution.getId());
        }
    }

    private void launchProject(String id, String dir) {
        try {
            // The overload that returns the execution, so that `script.lifecycle` can report it (P7.4); no preparation.
            // zh-CN: 使用返回执行的重载, 以便 `script.lifecycle` 报告它 (P7.4); 不做额外准备.
            mLifecycle.launch(mSource, id, RemoteScriptLifecycle.COMMAND_RUN_PROJECT,
                    () -> new ProjectLauncher(dir).launch(AutoJs.getInstance().getScriptEngineService(), (source, config) -> { /* Nothing to prepare. */ }));
        } catch (Exception e) {
            e.printStackTrace();
            String message = e.getMessage();
            if (message == null) {
                ViewUtils.showToast(mContext, R.string.text_invalid_project, true);
            } else {
                // Use ErrorDialogActivity instead of showing MaterialDialog directly
                // This avoids issues when calling dialogs from non-UI threads or when Activity is not visible.
                // zh-CN:
                // 使用 ErrorDialogActivity 代替直接显示 MaterialDialog,
                // 这样可以避免在非 UI 线程或 Activity 不可见状态下调用对话框的问题.
                ErrorDialogActivity.showErrorDialog(
                        mContext.getApplicationContext(),
                        R.string.text_invalid_project,
                        message,
                        R.string.dialog_button_dismiss
                );
            }
        }
    }

    private void stopScript(String viewId) {
        mScriptExecutions.stop(viewId);
    }

    /**
     * Stops the execution with this id while it runs. ScriptEngineService forgets an execution when its engine is removed, so a
     * finished script is not found. The engine is null until it is created (TypeScript preparation, a held debugging
     * start); there is nothing to stop yet.
     * zh-CN: 在该 id 的执行运行期间停止它. 引擎移除时 ScriptEngineService 会忘掉该执行, 因此找不到已结束的脚本.
     * 引擎创建之前 (TypeScript 准备, 挂起的调试启动) 为 null, 此时没有可停止的对象.
     */
    private static boolean stopExecution(int id) {
        ScriptExecution execution = AutoJs.getInstance().getScriptEngineService().getScriptExecution(id);
        ScriptEngine<? extends ScriptSource> engine = execution == null ? null : execution.getEngine();
        if (engine == null) {
            return false;
        }
        engine.forceStop();
        return true;
    }

    private String getName(JsonObject data) {
        JsonElement element = data.get("name");
        if (element == null || element instanceof JsonNull) {
            return null;
        }
        return element.getAsString();
    }

    /**
     * Optional workspace-relative path (forward slashes) sent by extension 1.1.0+ so that directory structure
     * is preserved when saving to the working directory (VSCode extension issue #37). Returns null if unsafe.
     * zh-CN: 插件 1.1.0+ 发送的相对工作区路径 (正斜杠), 用于按目录结构保存到工作目录 (VSCode 插件 issue #37). 不安全时返回 null.
     */
    private String getRelativePath(JsonObject data) {
        JsonElement element = data.get("path");
        if (element == null || !element.isJsonPrimitive()) {
            return null;
        }
        return sanitizeRelativePath(element.getAsString());
    }

    private static String sanitizeRelativePath(String path) {
        if (path == null) {
            return null;
        }
        String normalized = path.replace('\\', '/').trim();
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.isEmpty()) {
            return null;
        }
        for (String segment : normalized.split("/")) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) {
                return null;
            }
        }
        return normalized;
    }

    private static List<String> getDeletedFiles(JsonObject data) {
        List<String> result = new ArrayList<>();
        JsonElement element = data.get("deletedFiles");
        if (element == null || !element.isJsonArray()) {
            return result;
        }
        JsonArray array = element.getAsJsonArray();
        for (JsonElement item : array) {
            if (item != null && item.isJsonPrimitive()) {
                String sanitized = sanitizeRelativePath(item.getAsString());
                if (sanitized != null) {
                    result.add(sanitized);
                }
            }
        }
        return result;
    }

    private static void deleteRelativeFiles(File baseDir, List<String> relativePaths) {
        for (String relativePath : relativePaths) {
            File target = new File(baseDir, relativePath);
            if (target.exists()) {
                boolean deleted = target.isDirectory() ? PFiles.deleteRecursively(target) : target.delete();
                Log.d(TAG, "delete " + target.getPath() + ": " + deleted);
                pruneEmptyParents(baseDir, target.getParentFile());
            }
        }
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    private static void pruneEmptyParents(File baseDir, File dir) {
        while (dir != null && !dir.equals(baseDir) && dir.getPath().startsWith(baseDir.getPath())) {
            String[] children = dir.list();
            if (children == null || children.length > 0) {
                return;
            }
            dir.delete();
            dir = dir.getParentFile();
        }
    }

    private void saveFile(String name, String relativePath, String content) {
        if (TextUtils.isEmpty(name)) {
            name = getUntitledTitle();
        }
        name = PFiles.getName(name);

        // @Comment by SuperMonster003 on Jun 1, 2022.
        //  ! Keep the original extension name of source file.
        //  ! zh-CN: 源文件保留其原始扩展名.
        //  # name = PFiles.getNameWithoutExtension(name);
        //  # if (!name.endsWith(".js")) {
        //  #     name = name + ".js";
        //  # }

        File file = new File(WorkingDirectoryUtils.getPath(), relativePath != null ? relativePath : name);
        PFiles.ensureDir(file.getPath());
        PFiles.write(file, content);
        ViewUtils.showToast(mContext, R.string.text_remote_file_saved_to_local_storage_successfully, true);
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    @SuppressLint("CheckResult")
    private void saveProject(String name, String dir, List<String> deletedFiles) {
        if (TextUtils.isEmpty(name)) {
            name = getUntitledTitle();
        }
        name = PFiles.getName(name);

        File toDir = new File(WorkingDirectoryUtils.getPath(), name);

        Observable
                .fromCallable(() -> {
                    copyDir(new File(dir), toDir);
                    // Mirror deletions from the PC (VSCode extension issue #29).
                    // zh-CN: 同步 PC 侧的删除操作 (VSCode 插件 issue #29).
                    deleteRelativeFiles(toDir, deletedFiles);
                    return toDir.getPath();
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(
                        dest -> {
                            ViewUtils.showToast(mContext, mContext.getString(R.string.text_remote_project_saved_to_local_storage_successfully), true);
                            ExplorerRefreshNotifier.refreshWorkspace();
                        },
                        err -> {
                            var msg = mContext.getString(R.string.text_failed_to_save_remote_project_to_local_storage);
                            var e = err.getMessage();
                            if (e != null) msg += "\n" + e;

                            ErrorDialogActivity.showErrorDialog(
                                    mContext.getApplicationContext(),
                                    R.string.text_failed,
                                    msg,
                                    R.string.dialog_button_confirm
                            );
                        }
                );
    }

    @SuppressWarnings("ResultOfMethodCallIgnored")
    private void copyDir(File fromDir, File toDir) throws IOException {
        toDir.mkdirs();
        File[] files = fromDir.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (file.isDirectory()) {
                copyDir(file, new File(toDir, file.getName()));
            } else {
                try (FileInputStream fis = new FileInputStream(file);
                     FileOutputStream fos = new FileOutputStream(new File(toDir, file.getName()))) {
                    PFiles.write(fis, fos, false);
                } catch (FileNotFoundException e) {
                    throw e;
                }
            }
        }
    }

    private String getUntitledTitle() {
        return "untitled" + "-" + System.currentTimeMillis();
    }

}
