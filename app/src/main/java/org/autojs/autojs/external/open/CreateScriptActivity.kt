package org.autojs.autojs.external.open

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.common.api.AutoJs6CreateScriptContract
import java.io.File

/**
 * "New script" entry for official plugins (3-Slate Studio roadmap D19, P1.4): opens [AutoJs6CreateScriptContract.EXTRA_CODE]
 * in the editor as a new, unsaved file in the scripts directory. Nothing is written until the user saves; a name taken in
 * the scripts directory gets a sequence number, and code over [AutoJs6CreateScriptContract.MAX_CODE_BYTES] UTF-8 bytes or
 * [AutoJs6CreateScriptContract.MAX_CODE_CHARS] chars is refused with a message. The manifest protects the entry with
 * `org.autojs.permission.PLUGIN` (signature level).
 *
 * zh-CN: 官方插件的 "新建脚本" 入口 (3-Slate Studio 路线图 D19, P1.4): 把代码在编辑器中以脚本目录下未保存的新文件打开.
 * 用户保存前不写入任何文件; 与脚本目录中的文件重名时加序号, 超过上限的代码拒绝并提示. 清单以 signature 级的 `org.autojs.permission.PLUGIN` 保护此入口.
 */
class CreateScriptActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            handle(intent)
        }
        finish()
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
        when (outcome) {
            is CreateScriptRequest.Outcome.TooLarge -> refuse(
                AutoJs6CreateScriptContract.ERROR_CODE_TOO_LARGE,
                getString(R.string.text_create_script_code_too_large, kibibytes(outcome.bytes), outcome.limit / 1024),
            )
            is CreateScriptRequest.Outcome.TooLong -> refuse(
                AutoJs6CreateScriptContract.ERROR_CODE_TOO_LARGE,
                getString(R.string.text_create_script_code_too_long, outcome.chars, outcome.limit),
            )
            is CreateScriptRequest.Outcome.Accepted -> {
                if (!EditActivity.editUnsavedScript(this, outcome.target.path, outcome.code)) {
                    refuse(AutoJs6CreateScriptContract.ERROR_EDITOR_UNAVAILABLE, getString(R.string.text_create_script_editor_unavailable))
                    return
                }
                val hint = outcome.source?.let { getString(R.string.text_create_script_unsaved_from, it) }
                    ?: getString(R.string.text_create_script_unsaved)
                ViewUtils.showToast(this, hint, true)
                setResult(Activity.RESULT_OK)
            }
        }
    }

    private fun refuse(error: String, message: String) {
        ViewUtils.showToast(this, message, true)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AutoJs6CreateScriptContract.EXTRA_ERROR, error))
    }

    private fun kibibytes(bytes: Long) = (bytes + 1023) / 1024

    private companion object {
        const val TAG = "CreateScriptActivity"
    }
}
