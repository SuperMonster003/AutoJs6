package org.autojs.autojs.external.companion

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.autojs.autojs.core.companion.unattended.CompanionUnattended
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract
import java.io.FileNotFoundException

/**
 * The unattended entry of companion packs (docs/companion/ROADMAP.md P6.2, T13, R2; docs/dev/companion-unattended-contract-v1.md):
 * `adb shell content call --uri content://<package>.companion --method info|apply|status|cancel [--arg ...] [--extra ...]`.
 * The provider is exported, so it checks the caller itself before anything else: only the shell and root uids pass
 * ([CompanionUnattendedContract.isAllowedCaller]); any other caller gets a [SecurityException], whatever it asks, and
 * there is no other way in (no permission, file location or intent extra lets it pass, R2). The work runs with the
 * identity of AutoJs6 ([Binder.clearCallingIdentity]); the answer is the JSON text in the bundle key
 * [CompanionUnattendedContract.KEY_JSON] (T26). [openFile] lets adb write files into the private inbox (`content write`,
 * for devices whose shell cannot reach `Android/data`, P6.1); the other operations of a provider do nothing. Declared in the app
 * flavor only: packaged apps have no such entry (T32).
 *
 * zh-CN: 伴生包的无人值守入口 (ROADMAP P6.2, T13, R2; 契约文档 docs/dev/companion-unattended-contract-v1.md): `adb shell content call --uri
 * content://<包名>.companion --method info|apply|status|cancel [--arg ...] [--extra ...]`. provider 是导出的, 因此在做任何事之前自行检查调用方: 只放行
 * shell 与 root 的 uid ([CompanionUnattendedContract.isAllowedCaller]); 其他调用方无论请求什么都得到 [SecurityException], 也没有其他放行途径 (权限,
 * 文件位置或意图附加数据都不能放行, R2). 实际工作以 AutoJs6 自己的身份运行 ([Binder.clearCallingIdentity]); 应答为 Bundle 键
 * [CompanionUnattendedContract.KEY_JSON] 中的 JSON 文本 (T26). [openFile] 供 adb 把文件写入私有 inbox (`content write`, 用于 shell 无法访问
 * `Android/data` 的设备, P6.1); provider 的其他操作不做任何事. 只在 app 风味中声明: 打包应用没有该入口 (T32).
 */
class CompanionPackProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val uid = Binder.getCallingUid()
        if (!CompanionUnattendedContract.isAllowedCaller(uid)) throw SecurityException("Only adb (the shell or root) may call the companion pack entry")
        val context = context ?: throw IllegalStateException("The provider has no context yet")
        val values = extras?.let(::valuesOf).orEmpty()
        val token = Binder.clearCallingIdentity()
        val json = try {
            CompanionUnattended.call(context, uid, method, arg, values)
        } finally {
            Binder.restoreCallingIdentity(token)
        }
        return Bundle().apply { putString(CompanionUnattendedContract.KEY_JSON, json) }
    }

    /**
     * `adb shell content write --uri content://<package>.companion/inbox/<name>` (P6.1, T13): the file of the private
     * inbox, opened to be written, for the shell and root only (R2), never to be read.
     * zh-CN: `adb shell content write --uri content://<包名>.companion/inbox/<名称>` (P6.1, T13): 以写入方式打开私有 inbox 中的文件, 只对 shell 与
     * root 开放 (R2), 从不供读取.
     */
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val uid = Binder.getCallingUid()
        if (!CompanionUnattendedContract.isAllowedCaller(uid)) throw SecurityException("Only adb (the shell or root) may call the companion pack entry")
        val context = context ?: throw IllegalStateException("The provider has no context yet")
        val name = CompanionUnattendedContract.inboxWriteName(uri.pathSegments.orEmpty(), mode)
            ?: throw FileNotFoundException("Only files of the inbox can be written, with mode w")
        val token = Binder.clearCallingIdentity()
        try {
            return CompanionUnattended.openInboxWrite(context, name) ?: throw FileNotFoundException("The inbox cannot be created")
        } finally {
            Binder.restoreCallingIdentity(token)
        }
    }

    @Suppress("DEPRECATION")
    private fun valuesOf(bundle: Bundle): Map<String, Any?> = bundle.keySet().associateWith { bundle.get(it) }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
