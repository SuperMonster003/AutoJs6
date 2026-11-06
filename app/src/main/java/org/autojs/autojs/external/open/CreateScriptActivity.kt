package org.autojs.autojs.external.open

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.common.api.AutoJs6CreateScriptContract
import java.io.Closeable
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * "New script" entry for official plugins (3-Slate Studio roadmap D19, P1.4): opens [AutoJs6CreateScriptContract.EXTRA_CODE]
 * in the editor as a new, unsaved file in the scripts directory. Nothing is written until the user saves; a name taken in
 * the scripts directory gets a sequence number, and code over [AutoJs6CreateScriptContract.MAX_CODE_BYTES] UTF-8 bytes or
 * [AutoJs6CreateScriptContract.MAX_CODE_CHARS] chars is refused with a message. The manifest protects the entry with
 * `org.autojs.permission.PLUGIN` (signature level).
 *
 * Larger code comes as [AutoJs6CreateScriptContract.EXTRA_CODE_URI] (P1.7, board Q28 (C)): the content is copied off the
 * main thread into a private cache file, with [AutoJs6CreateScriptContract.MAX_CODE_URI_BYTES] as the cap and
 * [AutoJs6CreateScriptContract.CODE_URI_TIMEOUT_MILLIS] as the deadline, and the editor opens that copy as the same kind of
 * unsaved new file. The editor deletes the copy when the document gets its file or the editor closes.
 *
 * zh-CN: 官方插件的 "新建脚本" 入口 (3-Slate Studio 路线图 D19, P1.4): 把代码在编辑器中以脚本目录下未保存的新文件打开.
 * 用户保存前不写入任何文件; 与脚本目录中的文件重名时加序号, 超过上限的代码拒绝并提示. 清单以 signature 级的 `org.autojs.permission.PLUGIN` 保护此入口.
 *
 * 更大的代码经 [AutoJs6CreateScriptContract.EXTRA_CODE_URI] 传入 (P1.7, 看板 Q28 (C)): 在主线程外把内容复制为私有缓存文件, 上限为
 * [AutoJs6CreateScriptContract.MAX_CODE_URI_BYTES], 时限为 [AutoJs6CreateScriptContract.CODE_URI_TIMEOUT_MILLIS], 编辑器把该副本作为
 * 同样的未保存新文件打开. 文档获得文件或编辑器关闭时, 编辑器删除副本.
 */
class CreateScriptActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        val codeUri = try {
            IntentCompat.getParcelableExtra(intent, AutoJs6CreateScriptContract.EXTRA_CODE_URI, Uri::class.java)
        } catch (e: Exception) {
            Log.w(TAG, "Unreadable CREATE_SCRIPT request", e)
            refuse(AutoJs6CreateScriptContract.ERROR_INVALID_REQUEST, getString(R.string.text_create_script_invalid_request))
            finish()
            return
        }
        if (codeUri == null && intent.hasExtra(AutoJs6CreateScriptContract.EXTRA_CODE_URI)) {
            // Present but not a Uri. zh-CN: 存在但不是 Uri.
            refuse(AutoJs6CreateScriptContract.ERROR_INVALID_REQUEST, getString(R.string.text_create_script_invalid_request))
            finish()
            return
        }
        if (codeUri == null) {
            handle(intent)
            finish()
            return
        }
        handleUri(intent, codeUri)
    }

    private fun handle(intent: Intent) {
        val outcome = try {
            CreateScriptRequest.resolve(
                code = intent.getStringExtra(AutoJs6CreateScriptContract.EXTRA_CODE),
                suggestedName = intent.getStringExtra(AutoJs6CreateScriptContract.EXTRA_SUGGESTED_NAME),
                source = intent.getStringExtra(AutoJs6CreateScriptContract.EXTRA_SOURCE),
                directory = File(Pref.getScriptDirPath()),
            )
        } catch (e: Exception) {
            // A malformed extra (for example a non-String value) is a caller error.
            // zh-CN: 格式不对的 extra (例如非 String 值) 属于调用方错误.
            Log.w(TAG, "Unreadable CREATE_SCRIPT request", e)
            refuse(AutoJs6CreateScriptContract.ERROR_EDITOR_UNAVAILABLE, getString(R.string.text_create_script_editor_unavailable))
            return
        }
        deliver(outcome)
    }

    /**
     * Reads [codeUri] on an IO thread that does not belong to this activity, so a copy finished after the deadline or after
     * the activity went away is still found and deleted. Exactly one side takes the copy: [deliver] when it arrives in
     * time, the abandon path otherwise (the reader stores its result before it checks the state, the abandon path sets the
     * state before it checks the result, so at least one of them sees the other).
     *
     * zh-CN: 在不属于本 Activity 的 IO 线程上读取 [codeUri], 使超时后或 Activity 销毁后才完成的副本仍会被找到并删除. 副本恰由一方接收:
     * 按时到达时由 [deliver] 接收, 否则由放弃路径接收 (读取方先存结果再查状态, 放弃方先设状态再查结果, 两者至少有一方看到对方).
     */
    private fun handleUri(intent: Intent, codeUri: Uri) {
        val stream = AtomicReference<Closeable?>()
        val state = AtomicInteger(PENDING)
        val completed = AtomicReference<CreateScriptRequest.Outcome?>()
        val result = CompletableDeferred<CreateScriptRequest.Outcome>()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val outcome = readUri(intent, codeUri, stream, state)
            completed.set(outcome)
            if (state.get() == ABANDONED) discard(outcome) else result.complete(outcome)
        }
        mAbandon = {
            if (state.compareAndSet(PENDING, ABANDONED)) {
                stream.getAndSet(null)?.let { runCatching { it.close() } }
                completed.get()?.let(::discard)
            }
        }
        lifecycleScope.launch {
            val outcome = withTimeoutOrNull(AutoJs6CreateScriptContract.CODE_URI_TIMEOUT_MILLIS) { result.await() }
            if (outcome != null && state.compareAndSet(PENDING, TAKEN)) {
                deliver(outcome)
            } else {
                Log.w(TAG, "CREATE_SCRIPT content URI not read within the deadline")
                mAbandon?.invoke()
                refuse(AutoJs6CreateScriptContract.ERROR_CODE_URI_UNREADABLE, getString(R.string.text_create_script_code_uri_unreadable))
            }
            mAbandon = null
            finish()
        }
    }

    private fun readUri(intent: Intent, codeUri: Uri, stream: AtomicReference<Closeable?>, state: AtomicInteger): CreateScriptRequest.Outcome {
        val contentDirectory = File(cacheDir, CreateScriptRequest.CONTENT_DIRECTORY)
        runCatching { CreateScriptRequest.pruneStale(contentDirectory, System.currentTimeMillis()) }
        return try {
            CreateScriptRequest.resolveUri(
                scheme = codeUri.scheme,
                authority = codeUri.authority,
                hasCode = intent.hasExtra(AutoJs6CreateScriptContract.EXTRA_CODE),
                suggestedName = intent.getStringExtra(AutoJs6CreateScriptContract.EXTRA_SUGGESTED_NAME),
                source = intent.getStringExtra(AutoJs6CreateScriptContract.EXTRA_SOURCE),
                directory = File(Pref.getScriptDirPath()),
                contentDirectory = contentDirectory,
                ownsAuthority = ::ownsAuthority,
                size = { querySize(codeUri) },
                open = {
                    contentResolver.openInputStream(codeUri)?.also { input ->
                        stream.set(input)
                        // Abandoned while the provider opened it. zh-CN: provider 打开期间已被放弃.
                        if (state.get() == ABANDONED) input.close()
                    }
                },
            )
        } catch (e: Exception) {
            Log.w(TAG, "Unreadable CREATE_SCRIPT request", e)
            CreateScriptRequest.Outcome.Invalid(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun querySize(codeUri: Uri): Long? =
        contentResolver.query(codeUri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (column >= 0 && cursor.moveToFirst() && !cursor.isNull(column)) cursor.getLong(column).takeIf { it >= 0 } else null
        }

    /** A provider of the host itself would let a caller read host files through the host. zh-CN: 宿主自己的 provider 会让调用方借宿主读取宿主文件. */
    @Suppress("DEPRECATION")
    private fun ownsAuthority(authority: String): Boolean =
        packageManager.resolveContentProvider(authority, 0)?.packageName == packageName

    private fun discard(outcome: CreateScriptRequest.Outcome) {
        (outcome as? CreateScriptRequest.Outcome.AcceptedFile)?.contentFile?.delete()
    }

    private fun deliver(outcome: CreateScriptRequest.Outcome) {
        when (outcome) {
            is CreateScriptRequest.Outcome.TooLarge -> refuse(
                AutoJs6CreateScriptContract.ERROR_CODE_TOO_LARGE,
                getString(R.string.text_create_script_code_too_large, kibibytes(outcome.bytes), outcome.limit / 1024),
            )
            is CreateScriptRequest.Outcome.TooLong -> refuse(
                AutoJs6CreateScriptContract.ERROR_CODE_TOO_LARGE,
                getString(R.string.text_create_script_code_too_long, outcome.chars, outcome.limit),
            )
            is CreateScriptRequest.Outcome.UriTooLarge -> refuse(
                AutoJs6CreateScriptContract.ERROR_CODE_TOO_LARGE,
                getString(R.string.text_create_script_code_uri_too_large, outcome.limit / 1024),
            )
            is CreateScriptRequest.Outcome.UriDenied -> {
                Log.w(TAG, "CREATE_SCRIPT content URI denied: ${outcome.reason}")
                refuse(AutoJs6CreateScriptContract.ERROR_CODE_URI_DENIED, getString(R.string.text_create_script_code_uri_denied))
            }
            is CreateScriptRequest.Outcome.UriUnreadable -> {
                Log.w(TAG, "CREATE_SCRIPT content URI unreadable: ${outcome.reason}")
                refuse(AutoJs6CreateScriptContract.ERROR_CODE_URI_UNREADABLE, getString(R.string.text_create_script_code_uri_unreadable))
            }
            is CreateScriptRequest.Outcome.Invalid -> {
                Log.w(TAG, "Invalid CREATE_SCRIPT request: ${outcome.reason}")
                refuse(AutoJs6CreateScriptContract.ERROR_INVALID_REQUEST, getString(R.string.text_create_script_invalid_request))
            }
            is CreateScriptRequest.Outcome.Accepted -> {
                if (!EditActivity.editUnsavedScript(this, outcome.target.path, outcome.code)) {
                    refuse(AutoJs6CreateScriptContract.ERROR_EDITOR_UNAVAILABLE, getString(R.string.text_create_script_editor_unavailable))
                    return
                }
                accept(outcome.source)
            }
            is CreateScriptRequest.Outcome.AcceptedFile -> {
                if (!EditActivity.editUnsavedScriptFile(this, outcome.target.path, outcome.contentFile)) {
                    outcome.contentFile.delete()
                    refuse(AutoJs6CreateScriptContract.ERROR_EDITOR_UNAVAILABLE, getString(R.string.text_create_script_editor_unavailable))
                    return
                }
                accept(outcome.source)
            }
        }
    }

    private fun accept(source: String?) {
        val hint = source?.let { getString(R.string.text_create_script_unsaved_from, it) }
            ?: getString(R.string.text_create_script_unsaved)
        ViewUtils.showToast(this, hint, true)
        setResult(Activity.RESULT_OK)
        Log.i(TAG, "CREATE_SCRIPT accepted")
    }

    private fun refuse(error: String, message: String) {
        // The result code in the log as well: callers started with startActivity, such as scripts, get no result.
        // zh-CN: 结果码也写入日志: 以 startActivity 启动的调用方 (例如脚本) 收不到结果.
        Log.i(TAG, "CREATE_SCRIPT refused: $error")
        ViewUtils.showToast(this, message, true)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AutoJs6CreateScriptContract.EXTRA_ERROR, error))
    }

    private fun kibibytes(bytes: Long) = (bytes + 1023) / 1024

    override fun onDestroy() {
        // Gone before the read finished (for example the caller's task was removed). zh-CN: 读取完成前已销毁 (例如调用方任务被移除).
        mAbandon?.invoke()
        mAbandon = null
        super.onDestroy()
    }

    @Volatile
    private var mAbandon: (() -> Unit)? = null

    private companion object {
        const val TAG = "CreateScriptActivity"
        const val PENDING = 0
        const val TAKEN = 1
        const val ABANDONED = 2
    }
}
