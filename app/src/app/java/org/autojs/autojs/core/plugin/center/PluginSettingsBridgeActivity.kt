package org.autojs.autojs.core.plugin.center

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.ui.BaseActivity
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.common.api.AutoJs6PluginSettingsPageContract

/**
 * The exported entry to the plugin settings page of AutoJs6 (plugin-center T58, P17.4, red line 16): a plugin with a
 * settings page of its own opens the page AutoJs6 keeps for it with [AutoJs6PluginSettingsPageContract.ACTION_PLUGIN_SETTINGS]
 * and its package name. The manifest protects the entry with `org.autojs.permission.PLUGIN` (signature level). Only a
 * package that Plugin Center lists as an installed plugin (hidden and legacy ones included) is accepted; the page is built
 * from that item as from the Plugin Center row, and no other extra, component or page of the request is read.
 * [PluginSettingsActivity] itself stays private. When the latest plugin settings page of the caller's task belongs to the
 * same plugin, that page comes back (T66) instead of a new one.
 *
 * zh-CN: AutoJs6 插件通用设置页的导出入口 (plugin-center T58, P17.4, 红线 16): 有自定义设置页的插件以
 * [AutoJs6PluginSettingsPageContract.ACTION_PLUGIN_SETTINGS] 与自己的包名打开 AutoJs6 为它保留的设置页. 清单以 signature 级的
 * `org.autojs.permission.PLUGIN` 保护此入口. 只接受插件中心列为已安装插件的包 (含已隐藏与旧版插件); 页面按该条目构建, 与插件中心的行一致,
 * 不读取请求中的其他 extra, 组件或页面. [PluginSettingsActivity] 本身仍不导出. 调用方任务中最近的插件设置页属于同一插件时回到那一页 (T66),
 * 不新开.
 */
class PluginSettingsBridgeActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            finish()
            return
        }
        // getStringExtra gives null for a value of another type. zh-CN: 值为其他类型时 getStringExtra 返回 null.
        val packageName = PluginSettingsBridgeRequest.packageNameOf(
            runCatching { intent.getStringExtra(AutoJs6PluginSettingsPageContract.EXTRA_PACKAGE_NAME) }.getOrNull(),
        )
        if (packageName == null) {
            refuse(AutoJs6PluginSettingsPageContract.ERROR_INVALID_REQUEST)
            finish()
            return
        }
        lifecycleScope.launch {
            val items = runCatching {
                withContext(Dispatchers.IO) {
                    PluginCenterViewModel().snapshotItems(applicationContext, includeHidden = true, includeLegacy = true)
                }
            }.onFailure { Log.w(TAG, "PLUGIN_SETTINGS: Plugin Center snapshot failed", it) }.getOrDefault(emptyList())
            val item = PluginSettingsBridgeRequest.installedItem(items, packageName)
            if (item == null) {
                refuse(AutoJs6PluginSettingsPageContract.ERROR_NOT_A_PLUGIN)
            } else {
                open(item, PluginSettingsBridgeRequest.engineInstalledCount(items, item))
            }
            finish()
        }
    }

    private fun open(item: PluginCenterItem, engineInstalledCount: Int) {
        val intent = PluginSettingsActivity.intentFor(this, item, engineInstalledCount)
        if (PluginSettingsNavigation.latestPageInTaskIs(taskId, item.packageName)) {
            intent.addFlags(PluginSettingsNavigation.RETURN_FLAGS)
        }
        val started = runCatching { startActivity(intent) }
            .onFailure { Log.w(TAG, "PLUGIN_SETTINGS: cannot open the page of ${item.packageName}", it) }
            .isSuccess
        if (started) {
            Log.i(TAG, "PLUGIN_SETTINGS opened ${item.packageName}")
            setResult(Activity.RESULT_OK)
        } else {
            refuse(AutoJs6PluginSettingsPageContract.ERROR_NOT_A_PLUGIN)
        }
    }

    private fun refuse(error: String) {
        // In the log as well: callers started with startActivity get no result. zh-CN: 同时写入日志: 以 startActivity 启动的调用方收不到结果.
        Log.i(TAG, "PLUGIN_SETTINGS refused: $error")
        ViewUtils.showToast(this, R.string.text_plugin_settings_request_refused, true)
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AutoJs6PluginSettingsPageContract.EXTRA_ERROR, error))
    }

    private companion object {
        const val TAG = "PluginSettingsBridge"
    }
}

/**
 * The checks of the bridge entry (T58) without Android types, so that they run on the JVM.
 * zh-CN: 桥接入口 (T58) 的校验, 不含 Android 类型, 以便在 JVM 上运行.
 */
internal object PluginSettingsBridgeRequest {

    // Two or more segments of a letter followed by letters, digits or underscores, as Android requires of package names.
    // zh-CN: 两段或更多, 每段以字母开头, 后接字母, 数字或下划线, 与 Android 对包名的要求一致.
    private val PACKAGE_NAME = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")

    /**
     * The package name in the extra, or null when it is missing, not a String or not a package name (for example a
     * component name such as `pkg/.Activity`).
     * zh-CN: extra 中的包名; 缺失, 不是 String 或不是包名 (例如 `pkg/.Activity` 这样的组件名) 时为 null.
     */
    fun packageNameOf(extra: Any?): String? = (extra as? String)?.takeIf { it.length <= 255 && PACKAGE_NAME.matches(it) }

    /** The installed Plugin Center item of [packageName], or null. zh-CN: [packageName] 的已安装插件条目, 没有时为 null. */
    fun installedItem(items: List<PluginCenterItem>, packageName: String): PluginCenterItem? =
        items.firstOrNull { it.packageName == packageName && it.isInstalled }

    /** As the Plugin Center row counts it for the variant priority. zh-CN: 与插件中心的行为变体优先级所计的数量一致. */
    fun engineInstalledCount(items: List<PluginCenterItem>, item: PluginCenterItem): Int =
        item.engine?.takeIf { it.isNotBlank() }?.let { engine -> items.count { it.isInstalled && it.engine == engine } } ?: 0
}
