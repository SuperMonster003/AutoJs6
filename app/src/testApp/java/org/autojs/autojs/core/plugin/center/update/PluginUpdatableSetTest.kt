package org.autojs.autojs.core.plugin.center.update

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.update.PluginUpdatableSet.Incompatibility
import org.autojs.plugin.imagequant.api.ImageQuantPluginContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * plugin-center P5.2 (T15, D15): the plugins "Update all" offers. A downgrade that needs a reinstall and a plugin whose
 * "Check for updates" switch is off are left out; an update that may not fit the device is listed but not ticked; a
 * plugin that is switched off is listed, ticked and marked.
 * zh-CN: plugin-center P5.2 (T15, D15): "全部更新" 提供的插件. 需要重新安装的降级与关闭了 "检查更新" 的插件被排除; 可能不适用本机的更新列出但不勾选;
 * 已关闭的插件列出, 勾选并标出.
 */
class PluginUpdatableSetTest {

    private val arm64 = listOf("arm64-v8a", "armeabi-v7a", "armeabi")
    private val pageSize4k = 4096L
    private val pageSize16k = 16384L
    private val allOn: (String) -> Boolean = { true }

    private fun updatable(
        name: String,
        title: String = name,
        installed: Long = 10L,
        update: Long? = 20L,
        size: Long? = 1_000L,
        enabled: Boolean = true,
        url: String? = "https://example.com/$name-$update.apk",
        downgrade: Boolean = false,
        abis: List<String>? = null,
        alignment: Long? = null,
        isInstalled: Boolean = true,
    ) = PluginCenterItem(
        title = title, packageName = "org.example.$name", versionName = "1.0", versionCode = installed, isInstalled = isInstalled,
        updatableVersionName = update?.let { "v$it" }, updatableVersionCode = update, updatableApkUrl = url,
        updatableApkSha256 = "a".repeat(64), updatableApkSizeBytes = size, requiresDowngradeReinstall = downgrade,
        supportedAbis = abis, updatableNativePageAlignment = alignment, isEnabled = enabled,
    )

    private fun names(entries: List<PluginUpdatableSet.Entry>) = entries.map { it.packageName.removePrefix("org.example.") }

    @Test
    fun aDowngradeThatNeedsAReinstallIsLeftOut() {
        val items = listOf(
            updatable("plain"),
            updatable("matched", installed = 40L, update = 26L, downgrade = true),
            // A lower version without the reinstall flag is no update either. zh-CN: 没有重新安装标记的更低版本同样不是更新.
            updatable("lower", installed = 40L, update = 26L),
        )
        assertEquals(listOf("plain"), names(PluginUpdatableSet.of(items, allOn, arm64, pageSize4k)))
    }

    @Test
    fun aPluginWhoseCheckForUpdatesIsOffIsLeftOut() {
        val items = listOf(updatable("on"), updatable("off"))
        val entries = PluginUpdatableSet.of(items, { it != "org.example.off" }, arm64, pageSize4k)
        assertEquals(listOf("on"), names(entries))
    }

    @Test
    fun anIncompatibleUpdateIsListedButNotTicked() {
        val items = listOf(
            updatable("fits", abis = listOf("arm64-v8a")),
            updatable("x86only", abis = listOf("x86_64")),
            // Unknown ABIs of the item fall back to those in the package URL. zh-CN: 条目的 ABI 未知时取安装包 URL 中的 ABI.
            updatable("urlabi", url = "https://example.com/urlabi-x86_64-20.apk"),
            updatable("aligned4k", alignment = 4096L),
            updatable("universal", abis = listOf("universal")),
        )
        val on4k = PluginUpdatableSet.of(items, allOn, arm64, pageSize4k).associateBy { it.packageName.removePrefix("org.example.") }
        assertEquals(5, on4k.size)
        assertEquals(setOf(Incompatibility.ABI), on4k.getValue("x86only").incompatibilities)
        assertEquals(setOf(Incompatibility.ABI), on4k.getValue("urlabi").incompatibilities)
        assertFalse(on4k.getValue("x86only").isSelectedByDefault)
        assertFalse(on4k.getValue("urlabi").isSelectedByDefault)
        assertTrue("4 KB alignment fits 4 KB pages", on4k.getValue("aligned4k").isSelectedByDefault)
        assertTrue(on4k.getValue("fits").isSelectedByDefault)
        assertTrue(on4k.getValue("universal").isSelectedByDefault)

        val on16k = PluginUpdatableSet.of(items, allOn, arm64, pageSize16k).associateBy { it.packageName.removePrefix("org.example.") }
        assertEquals(setOf(Incompatibility.NATIVE_PAGE_SIZE), on16k.getValue("aligned4k").incompatibilities)
        assertFalse(on16k.getValue("aligned4k").isSelectedByDefault)
        assertTrue(on16k.getValue("fits").isSelectedByDefault)
    }

    @Test
    fun aPluginLoadedInTheProcessHasToFitTheProcessAbi() {
        // feedback-680 P31.4 (Q177): on an x86_64 emulator with ARM translation AutoJs6 runs as x86_64, so an arm64 update of
        // ImageQuant does not fit, while a plugin with its own process may use the translated ARM ABIs.
        // zh-CN: feedback-680 P31.4 (Q177): 在带 ARM 转译的 x86_64 模拟器上 AutoJs6 以 x86_64 运行, 因此 ImageQuant 的 arm64 更新不适用, 而有自己进程的插件可以用转译的 ARM ABI.
        val translated = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
        val items = listOf(
            updatable("own", abis = listOf("arm64-v8a")),
            updatable("imagequant", abis = listOf("arm64-v8a")).copy(packageName = ImageQuantPluginContract.DEFAULT_PACKAGE_NAME),
        )
        val entries = PluginUpdatableSet.of(items, allOn, translated, pageSize4k, processAbis = listOf("x86_64")).associateBy { it.packageName }
        assertEquals(emptySet<Incompatibility>(), entries.getValue("org.example.own").incompatibilities)
        assertEquals(setOf(Incompatibility.ABI), entries.getValue(ImageQuantPluginContract.DEFAULT_PACKAGE_NAME).incompatibilities)
        // An unknown process ABI judges by the device. zh-CN: 进程的 ABI 未知时按设备判断.
        val unknown = PluginUpdatableSet.of(items, allOn, translated, pageSize4k, processAbis = emptyList())
        assertTrue(unknown.all { it.incompatibilities.isEmpty() })
    }

    @Test
    fun aPluginThatIsSwitchedOffIsListedTickedAndMarked() {
        val entries = PluginUpdatableSet.of(listOf(updatable("on"), updatable("off", enabled = false)), allOn, arm64, pageSize4k)
        val off = entries.single { it.packageName == "org.example.off" }
        assertTrue(off.isDisabled)
        assertTrue(off.isSelectedByDefault)
        assertFalse(entries.single { it.packageName == "org.example.on" }.isDisabled)
    }

    @Test
    fun onlyInstalledPluginsWithAnUpdatePackageAreOfferedOncePerPackageInTitleOrder() {
        val items = listOf(
            updatable("zeta", title = "zeta"),
            updatable("alpha", title = "Alpha"),
            updatable("none", update = null),
            updatable("nourl", url = " "),
            updatable("fresh", isInstalled = false),
            updatable("alpha", title = "Alpha", update = 30L),
        )
        val entries = PluginUpdatableSet.of(items, allOn, arm64, pageSize4k)
        assertEquals(listOf("alpha", "zeta"), names(entries))
        assertEquals("The first item of a package wins", 20L, entries.first().versionCode)
    }

    @Test
    fun theSummaryCountsSizesTheIndexGives() {
        val entries = PluginUpdatableSet.of(
            listOf(updatable("a", size = 1_500_000L), updatable("b", size = 2_500_000L), updatable("c", size = null), updatable("d", size = 0L)),
            allOn, arm64, pageSize4k,
        )
        assertEquals(PluginUpdatableSet.Summary(4, 4_000_000L, 2), PluginUpdatableSet.Summary.of(entries))
        assertTrue(PluginUpdatableSet.Summary.of(emptyList()).isEmpty)
    }
}
