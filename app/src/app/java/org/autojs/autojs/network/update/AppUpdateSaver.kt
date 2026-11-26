package org.autojs.autojs.network.update

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.autojs.autojs.runtime.api.Mime
import java.io.File
import java.io.IOException

/**
 * "Save to Download" of the downloaded update package (plugin-center P11.4, D21, T23): a copy in the public Download
 * directory under the asset name. Android 10 (API 29) and later insert it through MediaStore, which needs no storage
 * permission and gives an existing name a number; earlier versions write the file directly (storage permission needed) and
 * number the name themselves. An existing file is never overwritten.
 *
 * zh-CN: 已下载的更新安装包的 "保存到 Download" (plugin-center P11.4, D21, T23): 以资产名复制到公共 Download 目录. Android 10 (API 29) 及以上经 MediaStore 插入,
 * 不需要存储权限, 重名时由系统加序号; 更早的版本直接写文件 (需要存储权限), 重名时自行加序号. 从不覆盖已有文件.
 *
 * Created by Claude (Opus 5.5) on Nov 16, 2026.
 */
object AppUpdateSaver {

    sealed interface Result {
        /** Saved as [displayName]; [location] is the path or the content URI. zh-CN: 已保存为 [displayName]; [location] 为路径或内容 URI. */
        data class Saved(val displayName: String, val location: String) : Result

        /** Before Android 10 without the storage permission. zh-CN: Android 10 之前且没有存储权限. */
        data object NeedsPermission : Result

        data class Failed(val message: String) : Result
    }

    /** Whether saving needs the storage permission that is missing. zh-CN: 保存是否需要尚未授予的存储权限. */
    @JvmStatic
    fun needsPermission(context: Context): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED

    /** Copies the package of [key] in the update store to Download as [displayName]. zh-CN: 把更新仓库中 [key] 的安装包以 [displayName] 复制到 Download. */
    suspend fun save(context: Context, key: String, displayName: String): Result = withContext(Dispatchers.IO) {
        if (needsPermission(context)) return@withContext Result.NeedsPermission
        val store = AppUpdates.downloader(context).store
        runCatching {
            store.usingKey(key) {
                val file = store.file(key)
                if (!file.isFile) throw IOException("No downloaded package")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveThroughMediaStore(context, file, displayName) else saveAsFile(context, file, displayName)
            }
        }.getOrElse { Result.Failed(it.message?.takeIf { m -> m.isNotBlank() } ?: it.javaClass.simpleName) }.also {
            AppUpdates.log("App update: save to Download: $it")
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun saveThroughMediaStore(context: Context, file: File, displayName: String): Result {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, Mime.APPLICATION_VND_ANDROID_PACKAGE_ARCHIVE)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IOException("MediaStore refused the new item")
        try {
            val output = resolver.openOutputStream(uri, "w") ?: throw IOException("Cannot open $uri")
            output.use { out -> file.inputStream().use { it.copyTo(out) } }
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        val name = resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } ?: displayName
        return Result.Saved(name, uri.toString())
    }

    @Suppress("DEPRECATION")
    private fun saveAsFile(context: Context, file: File, displayName: String): Result {
        val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create $directory")
        val target = reserve(directory, displayName)
        try {
            target.outputStream().use { out -> file.inputStream().use { it.copyTo(out) } }
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
        MediaScannerConnection.scanFile(context.applicationContext, arrayOf(target.path), arrayOf(Mime.APPLICATION_VND_ANDROID_PACKAGE_ARCHIVE), null)
        return Result.Saved(target.name, target.path)
    }

    /**
     * Creates a new empty file named [displayName] in [directory], or `name (1).apk`, `name (2).apk` ... when taken.
     * zh-CN: 在 [directory] 中新建名为 [displayName] 的空文件; 已被占用时依次尝试 `name (1).apk`, `name (2).apk` ...
     */
    @JvmStatic
    fun reserve(directory: File, displayName: String): File {
        val dot = displayName.lastIndexOf('.').takeIf { it > 0 } ?: displayName.length
        val base = displayName.substring(0, dot)
        val extension = displayName.substring(dot)
        for (n in 0..MAX_NUMBER) {
            val candidate = File(directory, if (n == 0) displayName else "$base ($n)$extension")
            if (candidate.createNewFile()) return candidate
        }
        throw IOException("No free name for $displayName in $directory")
    }

    private const val MAX_NUMBER = 999
}
