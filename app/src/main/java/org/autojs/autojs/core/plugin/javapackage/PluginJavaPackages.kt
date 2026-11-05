package org.autojs.autojs.core.plugin.javapackage

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.PatternMatcher
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import dalvik.system.PathClassLoader
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs.core.plugin.center.PluginDefaultEnabledPolicy
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.center.PluginStateChangeRegistry
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Installed
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.NotInstalled
import org.autojs.autojs.core.plugin.javapackage.PluginJavaPackageState.Reason
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * The classes of [PluginJavaPackageCatalog] from the installed plugins. `AndroidClassLoader` asks [loadClass] only for
 * names that neither the host nor the loaded dex files have, so a script that names no such class pays nothing, and Rhino
 * keeps what it found. Nothing here binds a service or starts the plugin process: the classes are loaded from the plugin
 * APK into the host process by a [PathClassLoader] whose parent is the boot class loader, so the library resolves its
 * dependencies within the plugin APK, not against the host's copies.
 *
 * The state of a plugin is kept until a package broadcast for it or a Plugin Center switch ([PluginStateChangeRegistry])
 * clears it; one class loader is kept per installed package version, and the classes running scripts already resolved
 * keep their loader alive until those scripts end.
 *
 * zh-CN: 从已安装插件取得 [PluginJavaPackageCatalog] 中的类. `AndroidClassLoader` 只对宿主与已加载 dex 都没有的名字调用 [loadClass],
 * 因此不引用这类名字的脚本没有任何开销, 找到的结果由 Rhino 缓存. 这里不绑定服务, 也不启动插件进程: 类由父加载器为启动类加载器的
 * [PathClassLoader] 从插件 APK 加载到宿主进程, 库在插件 APK 内解析自己的依赖, 不使用宿主的副本.
 * 插件状态一直保留, 直到该插件的包广播或插件中心开关 ([PluginStateChangeRegistry]) 将其清除; 每个已安装的包版本保留一个类加载器,
 * 运行中的脚本已解析的类使其加载器存活到这些脚本结束.
 */
internal object PluginJavaPackages {

    private const val TAG = "PluginJavaPackages"

    private const val MISSES_KEPT = 32

    private class Loaded(val state: PluginJavaPackageState, val classLoader: ClassLoader?)

    private class VersionedLoader(val versionCode: Long, val lastUpdateTime: Long, val classLoader: ClassLoader)

    // Plugin package name -> its state, removed by the package and switch listeners.
    // zh-CN: 插件包名 -> 其状态, 由包广播与开关监听移除.
    private val loaded = ConcurrentHashMap<String, Loaded>()

    // Plugin package name -> the class loader of its installed version, replaced when the version changes.
    // zh-CN: 插件包名 -> 其已安装版本的类加载器, 版本变化时替换.
    private val classLoaders = ConcurrentHashMap<String, VersionedLoader>()

    // The latest catalog names no class was found for, oldest first, at most MISSES_KEPT; guarded by itself.
    // zh-CN: 最近未找到类的登记名字, 由旧到新, 最多 MISSES_KEPT 个; 以自身为锁.
    private val misses = LinkedHashSet<String>()

    @Volatile
    private var listening = false

    private val lock = Any()

    private val pluginStateChangedListener: (String) -> Unit = { packageName -> invalidate(packageName) }

    private val packageChangedReceiver by lazy {
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                intent.data?.schemeSpecificPart?.let(::invalidate)
            }
        }
    }

    /**
     * The class [name] of [item] (`PluginJavaPackageCatalog.itemOf(name)`) from the plugin, or null when the plugin cannot be
     * used now or has no such class, and always for a retired package.
     * zh-CN: 从插件取得 [item] (`PluginJavaPackageCatalog.itemOf(name)`) 中的类 [name]; 插件当前不能使用或没有该类时为 null,
     * 已不再内置的包总是 null.
     */
    fun loadClass(name: String, item: PluginJavaPackageCatalog.Item): Class<*>? {
        val entry = item as? PluginJavaPackageCatalog.Entry ?: return null.also { missed(name) }
        val context = applicationContext() ?: return null
        val current = load(context, entry.packageName)
        val found = if (current.state.unavailableReason(entry) != null) null else try {
            current.classLoader?.loadClass(name)
        } catch (_: ClassNotFoundException) {
            null
        }
        if (found == null) missed(name)
        return found
    }

    /**
     * The latest catalog names [loadClass] found no class for, oldest first. Rhino names no package where a script calls one
     * (`<name> is not a function, it is object.`) or looks a name up in an imported one (`"<name>" is not defined.`), so the
     * guidance finds the full name here.
     * zh-CN: [loadClass] 最近未找到类的登记名字, 由旧到新. 脚本调用一个包 (`<name> is not a function, it is object.`) 或在导入的包中
     * 查找名字 (`"<name>" is not defined.`) 时, Rhino 的消息不带包名, 指引从这里取得完整名字.
     */
    fun recentMisses(): List<String> = synchronized(misses) { misses.toList() }

    private fun missed(name: String) {
        synchronized(misses) {
            misses.remove(name)
            misses.add(name)
            if (misses.size > MISSES_KEPT) misses.iterator().run { next(); remove() }
        }
    }

    /**
     * The entry of [name] and why its classes cannot be loaded now, or null when [name] is not in the catalog or they can.
     * zh-CN: [name] 的登记项及其类当前不能加载的原因; [name] 不在登记表中或可以加载时为 null.
     */
    fun unavailable(name: String): Pair<PluginJavaPackageCatalog.Entry, Reason>? {
        val entry = PluginJavaPackageCatalog.entryOf(name) ?: return null
        val context = applicationContext() ?: return null
        val reason = load(context, entry.packageName).state.unavailableReason(entry) ?: return null
        return entry to reason
    }

    fun invalidate(packageName: String) {
        loaded.remove(packageName)
    }

    private fun applicationContext(): Context? = runCatching { GlobalAppContext.get() }.getOrNull()

    private fun load(context: Context, packageName: String): Loaded {
        loaded[packageName]?.let { return it }
        synchronized(lock) {
            loaded[packageName]?.let { return it }
            listen(context)
            return build(context, packageName).also { loaded[packageName] = it }
        }
    }

    /**
     * The state of the installed plugin [packageName] now, read from the PackageManager and the Plugin Center stores, not
     * cached; the APK builder asks it for the plugins a packaged app takes along (Java Libraries roadmap P2.1).
     * zh-CN: 已安装插件 [packageName] 当前的状态, 从 PackageManager 与插件中心的存储读取, 不缓存; APK 构建器以此判断打包应用带上的插件
     * (Java Libraries ROADMAP P2.1).
     */
    fun installedState(context: Context, packageName: String): PluginJavaPackageState {
        val packageInfo = try {
            context.packageManager.getPackageInfo(packageName, PackageManager.GET_META_DATA)
        } catch (_: PackageManager.NameNotFoundException) {
            return NotInstalled
        }
        val applicationInfo = packageInfo.applicationInfo ?: return NotInstalled
        if (!applicationInfo.enabled) return NotInstalled
        val engine = PluginJavaPackageCatalog.ENTRIES.firstOrNull { it.packageName == packageName }?.engine
        return Installed(
            versionCode = PackageInfoCompat.getLongVersionCode(packageInfo),
            lastUpdateTime = packageInfo.lastUpdateTime,
            authorized = PluginTrustManager.isAuthorized(context, packageName),
            pluginEnabled = PluginEnableStore.isEnabled(context, packageName, PluginDefaultEnabledPolicy.isEnabledByDefault(context, engine, packageName)),
            exports = PluginJavaPackageCatalog.parseExports(applicationInfo.metaData?.getString(PluginJavaPackageCatalog.META_DATA_EXPORTS)),
            codePaths = buildList {
                applicationInfo.sourceDir?.takeIf(String::isNotBlank)?.let(::add)
                applicationInfo.splitSourceDirs?.filter(String::isNotBlank)?.let(::addAll)
            }.distinct(),
            versionName = packageInfo.versionName.orEmpty(),
        )
    }

    private fun build(context: Context, packageName: String): Loaded {
        val state = installedState(context, packageName) as? Installed ?: return notInstalled(packageName)
        val entries = PluginJavaPackageCatalog.ENTRIES.filter { it.packageName == packageName }
        val usable = entries.any { state.unavailableReason(it) == null }
        Log.i(TAG, "$packageName: v${state.versionCode}, authorized ${state.authorized}, enabled ${state.pluginEnabled}, exports ${state.exports}, usable $usable")
        return Loaded(state, if (usable) classLoaderOf(packageName, state) else null)
    }

    /** The plugin is gone: its class loader is kept only by the classes running scripts still use. */
    private fun notInstalled(packageName: String): Loaded {
        classLoaders.remove(packageName)
        return Loaded(NotInstalled, null)
    }

    private fun classLoaderOf(packageName: String, state: Installed): ClassLoader {
        classLoaders[packageName]
            ?.takeIf { it.versionCode == state.versionCode && it.lastUpdateTime == state.lastUpdateTime }
            ?.let { return it.classLoader }
        val classLoader = PathClassLoader(state.codePaths.joinToString(File.pathSeparator), null, Context::class.java.classLoader)
        classLoaders[packageName] = VersionedLoader(state.versionCode, state.lastUpdateTime, classLoader)
        return classLoader
    }

    private fun listen(context: Context) {
        if (listening) return
        listening = true
        PluginStateChangeRegistry.addListener(pluginStateChangedListener)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
            PluginJavaPackageCatalog.PACKAGE_NAMES.forEach { addDataSchemeSpecificPart(it, PatternMatcher.PATTERN_LITERAL) }
        }
        val appContext = context.applicationContext ?: context
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(packageChangedReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(packageChangedReceiver, filter)
            }
        }.onFailure { Log.e(TAG, "Unable to register the package monitor of ${PluginJavaPackageCatalog.PACKAGE_NAMES}", it) }
    }

}
