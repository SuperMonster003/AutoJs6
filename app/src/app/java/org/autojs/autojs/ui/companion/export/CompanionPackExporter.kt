package org.autojs.autojs.ui.companion.export

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import org.autojs.autojs.core.companion.CompanionFileSelection
import org.autojs.autojs.core.companion.CompanionPackException.Reason
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackProgress
import org.autojs.autojs.core.companion.CompanionPackWriter
import org.autojs.autojs.core.companion.CompanionPermissionCollector
import org.autojs.autojs.core.companion.CompanionPluginCollector
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Failure
import org.autojs.autojs.ui.companion.export.CompanionPackExportState.Mode
import org.autojs.autojs.ui.settings.transfer.SettingsExporter
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.OutputStream

/**
 * What the export reads once per page (ROADMAP P2.1 - P2.3, T18): the offered plugins, the AutoJs6 package, the rows of
 * the permission wizard and the accessibility service.
 * zh-CN: 导出在每个页面读取一次的内容 (ROADMAP P2.1 - P2.3, T18): 提供的插件, AutoJs6 安装包, 权限向导的各行与无障碍服务.
 */
data class CompanionExportFacts(
    val plugins: CompanionPluginCollector.Result,
    val host: CompanionExportSources.HostApk,
    val permissionRows: List<CompanionPermissionCollector.Row>,
    val accessibility: Boolean,
) {
    fun plugin(packageName: String): CompanionPluginCollector.Plugin? = plugins.plugins.firstOrNull { it.packageName == packageName }

    /** Whether [packageName] can be embedded now. zh-CN: [packageName] 当前能否内嵌. */
    fun embeddable(packageName: String): Boolean = plugin(packageName)?.embeddable == true

    /** The estimate of the pack for [state] (P2.4). zh-CN: [state] 对应的伴生包预计大小 (P2.4). */
    fun estimate(state: CompanionPackExportState): Long {
        val ticked = state.plugins.orEmpty().mapNotNull { (name, mode) -> plugin(name)?.let { it to mode } }
        val embedded = ticked.filter { (plugin, mode) -> mode == Mode.EMBED && plugin.embeddable }.map { it.first.installed.apkSizeBytes }
        return CompanionPackExportState.estimate(
            embeddedBytes = embedded,
            hostBytes = host.sizeBytes.takeIf { state.includeHost && host.carriable },
            settingsBytes = state.settingsPart?.bytes,
            filesCount = state.filesCount,
            filesBytes = state.filesBytes,
            manifestOnly = ticked.size - embedded.size,
        )
    }
}

/**
 * Writes the pack of the export wizard (ROADMAP P2.5, R5): builds the [CompanionPackWriter.Draft] of the state
 * ([draft]), writes it to the document the user created (measuring the hashes and writing behind one progress, which
 * can be cancelled), and deletes the document when the pack is not complete: cancelled, storage full (checked before
 * writing where the free space can be read, and from the error otherwise), or a failed write. The settings archive was
 * written to the cache by the settings step; the plugin and AutoJs6 packages are read from their installed files, the
 * project files from the working directory. Nothing logs a setting (R4).
 *
 * zh-CN: 写出导出向导的伴生包 (ROADMAP P2.5, R5): 由状态构造 [CompanionPackWriter.Draft] ([draft]), 写到用户创建的文档 (哈希预计算与写出共用
 * 一个可取消的进度), 伴生包不完整时删除该文档: 取消, 存储空间不足 (能读出可用空间时在写出前检查, 否则由错误判断), 或写出失败. 设置归档已由
 * 设置步骤写到缓存; 插件与 AutoJs6 的安装包读取其已安装文件, 项目文件读取工作目录. 不记录任何设置值 (R4).
 */
object CompanionPackExporter {

    /** The entry name of an embedded plugin package (pack-format-v1.md 2.2). zh-CN: 内嵌插件安装包的条目文件名. */
    const val PLUGIN_APK = "base.apk"

    /** Free bytes kept besides the estimate. zh-CN: 预计大小之外保留的空闲字节数. */
    private const val SPACE_MARGIN = 1024L * 1024

    /**
     * What a write produced: the pack [Written], or [Failed] with the [failure], its [detail] and whether the
     * incomplete document was [deleted].
     * zh-CN: 写出结果: 已写出 [Written], 或失败 [Failed] (原因, 详情, 不完整的文档是否已删除).
     */
    sealed class Outcome {
        data class Written(val manifest: CompanionPackManifest, val bytes: Long) : Outcome()
        data class Failed(val failure: Failure, val detail: String, val deleted: Boolean, val needed: Long = 0, val free: Long = 0) : Outcome()
    }

    /**
     * The draft for [state]: the ticked plugins in the order of the state (embedded ones with their installed APK as
     * `base.apk`), the settings archive of [CompanionPackExportState.settingsPart], the permission profile, the files
     * [files] resolved, and the AutoJs6 package when ticked and carriable. A plugin no longer offered is left out.
     * zh-CN: [state] 对应的待写内容: 按状态顺序的已勾选插件 (内嵌的以已安装 APK 作为 `base.apk`), [CompanionPackExportState.settingsPart] 的设置
     * 归档, 权限配置, 解析后的文件 [files], 以及勾选且可携带时的 AutoJs6 安装包. 已不再提供的插件略去.
     */
    @JvmStatic
    fun draft(
        state: CompanionPackExportState,
        facts: CompanionExportFacts,
        createdAt: String,
        device: CompanionPackManifest.Device,
        files: CompanionFileSelection.Result?,
    ): CompanionPackWriter.Draft {
        val host = facts.host
        val plugins = state.plugins.orEmpty().mapNotNull { (name, mode) ->
            val plugin = facts.plugin(name) ?: return@mapNotNull null
            val apk = plugin.installed.apkPath?.takeIf { mode == Mode.EMBED && plugin.embeddable }?.let { path ->
                CompanionPackWriter.Source.of(File(path), PLUGIN_APK)
            }
            CompanionPackWriter.Plugin(CompanionPluginCollector.manifestPlugin(plugin), apk)
        }
        val settings = state.settingsPart?.let {
            CompanionPackWriter.Settings(CompanionPackWriter.Source.of(File(it.file)), it.categories, it.plugins, it.sealed, it.passwordSlot)
        }
        val fileEntries = files?.entries.orEmpty().map { entry ->
            CompanionPackWriter.Files.Entry(entry.path, CompanionPackWriter.Source(entry.path.substringAfterLast('/'), entry.sizeBytes) { entry.node.open() })
        }
        return CompanionPackWriter.Draft(
            createdAt = createdAt,
            name = state.name.trim(),
            host = CompanionPackManifest.Host(host.packageName, host.versionCode, host.versionName, host.abis, host.signerSha256),
            device = device,
            plugins = plugins,
            hostApk = host.path?.takeIf { state.includeHost && host.carriable }?.let { CompanionPackWriter.Source.of(File(it), hostApkName(host.versionName)) },
            settings = settings,
            permissions = CompanionPermissionCollector.toManifest(facts.permissionRows, state.permissions.orEmpty(), state.accessibility == true),
            files = fileEntries.takeIf { it.isNotEmpty() }?.let { CompanionPackWriter.Files(it) },
        )
    }

    /**
     * The entry file name of the AutoJs6 package for [versionName], for example `autojs6-v6.8.1.apk` (characters the
     * format does not take become `-`).
     * zh-CN: [versionName] 对应的 AutoJs6 安装包条目文件名, 例如 `autojs6-v6.8.1.apk` (格式不接受的字符换成 `-`).
     */
    @JvmStatic
    fun hostApkName(versionName: String): String =
        "autojs6-v" + versionName.replace(Regex("[^A-Za-z0-9._+-]"), "-").take(64) + ".apk"

    /** The failure of a [CompanionPackWriter.Result.Failed]. zh-CN: 写入器失败结果对应的失败原因. */
    @JvmStatic
    fun failureOf(result: CompanionPackWriter.Result.Failed): Failure = when (result.reason) {
        Reason.CANCELLED -> Failure.CANCELLED
        Reason.TOO_LARGE -> Failure.TOO_LARGE
        Reason.SOURCE_CHANGED -> Failure.SOURCE_CHANGED
        Reason.INVALID_MANIFEST -> Failure.INVALID
        else -> if (isNoSpace(result.cause)) Failure.NO_SPACE else Failure.IO
    }

    /** Whether [error] (or a cause of it) says the storage is full (ENOSPC). zh-CN: [error] (或其原因) 是否表示存储空间已满 (ENOSPC). */
    @JvmStatic
    fun isNoSpace(error: Throwable?): Boolean = generateSequence(error) { it.cause }.take(8).any { e ->
        val message = e.message.orEmpty()
        message.contains("ENOSPC") || message.contains("No space left", ignoreCase = true)
    }

    /**
     * Writes [draft] to the document [uri] (truncated first) with [progress]; deletes the document unless the pack is
     * complete, unless [deleteOnFailure] says otherwise (a write stopped by the recreation of the page is written again
     * there). [needed] is checked against the free space of the storage of [uri] first, where it can be read. Runs on a
     * background thread.
     * zh-CN: 把 [draft] 写到文档 [uri] (先截断), 进度经 [progress] 报告; 伴生包不完整时删除该文档. 能读出 [uri] 所在存储的可用空间时, 先以
     * [needed] 检查. 在后台线程调用.
     */
    @JvmStatic
    fun write(
        context: Context,
        uri: Uri,
        draft: CompanionPackWriter.Draft,
        needed: Long,
        progress: CompanionPackProgress,
        deleteOnFailure: () -> Boolean = { true },
    ): Outcome {
        val free = freeBytes(uri)
        if (free != null && free < needed + SPACE_MARGIN) {
            return Outcome.Failed(Failure.NO_SPACE, "", delete(context, uri), needed, free)
        }
        val result = try {
            openTruncated(context, uri).use { CompanionPackWriter().write(draft, it, progress) }
        } catch (e: IOException) {
            CompanionPackWriter.Result.Failed(Reason.IO_ERROR, e.message ?: e.javaClass.simpleName, null, true, e)
        } catch (e: SecurityException) {
            CompanionPackWriter.Result.Failed(Reason.IO_ERROR, e.message ?: e.javaClass.simpleName, null, false, e)
        }
        return when (result) {
            is CompanionPackWriter.Result.Written -> Outcome.Written(result.manifest, result.bytes)
            is CompanionPackWriter.Result.Failed -> {
                val failure = failureOf(result)
                Outcome.Failed(failure, result.message, deleteOnFailure() && delete(context, uri), needed, free ?: 0)
            }
        }
    }

    /** "wt" where the provider has it; a document created just now is empty anyway. zh-CN: 提供方支持时用 "wt"; 刚创建的文档本就为空. */
    private fun openTruncated(context: Context, uri: Uri): OutputStream {
        val resolver = context.contentResolver
        val stream = try {
            resolver.openOutputStream(uri, "wt")
        } catch (_: FileNotFoundException) {
            resolver.openOutputStream(uri, "w")
        } catch (_: IllegalArgumentException) {
            resolver.openOutputStream(uri, "w")
        }
        return stream ?: throw IOException("No output stream for $uri")
    }

    /**
     * Deletes the document [uri] (a `file` URI or a document of a provider); true when it is gone.
     * zh-CN: 删除文档 [uri] (`file` URI 或提供方的文档); 文档已不存在时为 true.
     */
    @JvmStatic
    fun delete(context: Context, uri: Uri): Boolean = when (uri.scheme) {
        "file" -> uri.path?.let { File(it) }?.let { !it.exists() || it.delete() } ?: false
        else -> runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
    }

    /**
     * Free bytes of the storage holding [uri] where they can be read: a `file` URI, or a document of the external
     * storage provider on the primary volume (`primary:` / `home:`) or of the downloads provider; null otherwise.
     * zh-CN: 能读出时为 [uri] 所在存储的可用字节数: `file` URI, 或位于主存储 (`primary:` / `home:`) 的外部存储提供方文档, 或下载提供方的文档;
     * 其他情况为 null.
     */
    @JvmStatic
    fun freeBytes(uri: Uri): Long? = runCatching {
        val dir: File? = when (uri.scheme) {
            "file" -> uri.path?.let { File(it).absoluteFile.parentFile }
            "content" -> when (uri.authority) {
                "com.android.externalstorage.documents" -> DocumentsContract.getDocumentId(uri).takeIf { it.startsWith("primary:") || it.startsWith("home:") }
                    ?.let { Environment.getExternalStorageDirectory() }
                "com.android.providers.downloads.documents" -> Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                else -> null
            }
            else -> null
        }
        dir?.takeIf { it.exists() }?.let { StatFs(it.path).availableBytes }
    }.getOrNull()

    /** The display name of [uri]. zh-CN: [uri] 的显示名称. */
    @JvmStatic
    fun displayName(context: Context, uri: Uri): String = when (uri.scheme) {
        "file" -> uri.lastPathSegment.orEmpty()
        else -> SettingsExporter.displayName(context, uri) ?: uri.lastPathSegment.orEmpty()
    }

    /** The counts of the done page for the [manifest] written. zh-CN: 由写出的清单得出完成页的计数. */
    @JvmStatic
    fun written(fileName: String, bytes: Long, manifest: CompanionPackManifest): CompanionPackExportState.Written = CompanionPackExportState.Written(
        fileName = fileName,
        bytes = bytes,
        embedded = manifest.plugins.count { it.apk != null },
        manifestOnly = manifest.plugins.count { it.apk == null },
        categories = manifest.settings?.categories ?: 0,
        pluginSettings = manifest.settings?.plugins ?: 0,
        permissions = manifest.permissions?.entries?.size ?: 0,
        accessibility = manifest.permissions?.accessibilityService == true,
        files = manifest.files?.entries?.size ?: 0,
        filesBytes = manifest.files?.entries?.sumOf { it.sizeBytes } ?: 0,
        host = manifest.host.apk != null,
    )
}
