package org.autojs.autojs.core.pref.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.archive.SettingsArchiveWriter
import org.autojs.autojs.external.shortcut.ShortcutBackupState
import org.autojs.autojs.theme.library.ColorLibraryJson
import org.autojs.autojs.theme.library.ColorLibraryRepository
import org.autojs.autojs6.BuildConfig

/**
 * The data files of the data categories (docs/settings/ROADMAP.md D21 / T19) as their pages would export them now:
 * `data/shortcuts.zip` as the page "Shortcut backup" exports it ([ShortcutDataCodec]), and `data/color-library.json`
 * with the user color libraries, plain and intelligent, as the page "Color libraries" exports them
 * ([ColorLibraryDataCodec], the presets are not exported). The automatic backups (T20, P9.1) take them with the
 * settings.
 *
 * zh-CN: 数据分类 (ROADMAP D21 / T19) 当前按各自页面导出所得的数据文件: `data/shortcuts.zip` 同 "快捷方式备份" 页面的导出
 * ([ShortcutDataCodec]), `data/color-library.json` 为全部用户颜色库 (含普通库与智能库), 同 "颜色库" 页面的导出 ([ColorLibraryDataCodec],
 * 预设库不导出). 自动备份 (T20, P9.1) 与设置一起写入它们.
 */
object SettingsDataCapture {

    private const val TAG = "SettingsDataCapture"

    @Volatile
    private var shortcutReader: ((Context) -> ShortcutBackupState)? = null

    /**
     * Registered by the app flavor (docs/inrt-slim/ROADMAP.md S2, P4.2): reads the shortcut backup state as the page
     * "Shortcut backup" does. A packaged application registers none and has no shortcut data, so [readAll] leaves
     * [SettingCategory.DATA_SHORTCUTS] null there, which [capture] leaves out as before.
     * zh-CN: 由 app 风味注册 (docs/inrt-slim/ROADMAP.md S2, P4.2): 按 "快捷方式备份" 页面的方式读取快捷方式备份状态. 打包应用不注册,
     * 也没有快捷方式数据, 因此 [readAll] 在其中把 [SettingCategory.DATA_SHORTCUTS] 记为 null, [capture] 与以前一样略去它.
     */
    internal fun registerShortcutReader(reader: (Context) -> ShortcutBackupState) {
        shortcutReader = reader
    }

    /**
     * The data files of the data categories among [categories], [time] being the export time of the archive; call it
     * off the main thread. A category without entries is left out, as the export wizard does (a color library document
     * without libraries cannot be imported). A category that cannot be read is left out and logged, so that the
     * settings are backed up all the same; the shortcuts are read as stored while the device is locked.
     * zh-CN: [categories] 中数据分类的数据文件, [time] 为归档的导出时间; 不在主线程调用. 没有条目的分类与导出向导一样略去 (没有颜色库的文档
     * 无法导入). 无法读取的分类会被略过并记录日志, 设置照常备份; 设备锁定时快捷方式按已存储的状态读取.
     */
    @JvmStatic
    fun capture(context: Context, categories: Collection<SettingCategory>, time: Long): List<SettingsArchiveWriter.DataFile> =
        readAll(context, categories, time).values.filterNotNull().filter { it.entries > 0 }

    /**
     * The data file of each data category among [categories], with or without entries, null for a category that cannot
     * be read, so that the export wizard can tell the two apart. [time] and the threading are those of [capture].
     * zh-CN: [categories] 中每个数据分类的数据文件, 不论有无条目, 无法读取的分类为 null, 以便导出向导区分两者. [time] 与线程要求同 [capture].
     */
    @JvmStatic
    fun readAll(context: Context, categories: Collection<SettingCategory>, time: Long): Map<SettingCategory, SettingsArchiveWriter.DataFile?> {
        val app = context.applicationContext
        return listOfNotNull(
            SettingCategory.DATA_SHORTCUTS.takeIf { it in categories }?.let { category ->
                category to shortcutReader?.let { reader -> read(category) { ShortcutDataCodec.encode(reader(app), time) } }
            },
            SettingCategory.DATA_COLOR_LIBRARY.takeIf { it in categories }?.let { category -> category to read(category) { colorLibraries(app, time) } },
        ).toMap()
    }

    private fun read(category: SettingCategory, read: () -> SettingsArchiveWriter.DataFile) = runCatching(read)
        .onFailure { Log.w(TAG, "Data category ${category.id} is left out: $it") }
        .getOrNull()

    private fun colorLibraries(context: Context, time: Long): SettingsArchiveWriter.DataFile = runBlocking {
        val repository = ColorLibraryRepository.get(context)
        val libraries = repository.listLibraries().mapNotNull { library ->
            when {
                library.isIntelligent -> repository.loadIntelligent(library.id)?.let {
                    ColorLibraryJson.IntelligentLibrary(it.name, it.config, it.groups)
                }
                else -> ColorLibraryJson.PlainLibrary(
                    library.name,
                    repository.listColors(library.id).map { ColorLibraryJson.Color(it.color, it.name, it.createdTime, it.modifiedTime) },
                )
            }
        }
        ColorLibraryDataCodec.encode(libraries, time, app = ColorLibraryJson.AppInfo(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE))
    }
}
