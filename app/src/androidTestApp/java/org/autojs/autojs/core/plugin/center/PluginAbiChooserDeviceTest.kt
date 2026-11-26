package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.AndroidUtils
import org.autojs.autojs6.R
import kotlinx.coroutines.runBlocking
import org.autojs.plugin.imagequant.api.ImageQuantPluginContract
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/**
 * "Choose ABI to download and install" on a real device (docs/feedback-680/ROADMAP.md P31.2 / P31.3, Q175 / Q176 / Q178),
 * judged by the ABIs of the device and of the AutoJs6 process the test runs in: the items, their labels ("Recommended" when
 * the process ABI and the preferred ABI of the device are the same, otherwise one label each), the greyed items with their
 * reason, a plugin loaded into the process, the start of the download after choosing, the remembered choice with the
 * preselection, the "Chosen ABI" row and "Automatic", updates reusing the choice, and the fallback with its notice.
 *
 * zh-CN: 真机上的 "选择 ABI 下载安装" (docs/feedback-680/ROADMAP.md P31.2 / P31.3, Q175 / Q176 / Q178), 按设备与运行测试的 AutoJs6 进程的 ABI 判断:
 * 各项及其标注 (进程的 ABI 与设备首选 ABI 相同时标 "推荐", 否则各标一项), 灰显项及原因, 加载进进程的插件, 选中后开始下载,
 * 记住的选择与预选, "所选 ABI" 一行与 "自动", 更新沿用所选 ABI, 以及回落与说明.
 */
class PluginAbiChooserDeviceTest {

    private val base = "https://example.test/plugin/releases/download/v1.2.0"
    private val processAbis = AndroidUtils.processAbiList
    private val deviceAbis = AndroidUtils.deviceFilteredAbiList

    private fun asset(abi: String) = PluginIndexReleaseAsset(
        name = "plugin-1.2.0-$abi.apk",
        url = "$base/plugin-1.2.0-$abi.apk",
        sizeBytes = 1_000L + abi.length,
        sha256 = abi.hashCode().toUInt().toString(16).padStart(8, '0').repeat(8),
        signerSha256 = emptyList(),
    )

    /** A release with a package of every ABI and a universal one, its members the automatic pick. zh-CN: 每个 ABI 各有一个安装包外加通用包的版本, 其成员为自动挑选的结果. */
    private fun release(choices: List<String> = PluginAbiChoicePolicy.CHOICES, inProcess: Boolean = false): PluginIndexRelease {
        val draft = PluginIndexRelease(versionName = "1.2.0", versionCode = 12L, apkUrl = "", assets = choices.map(::asset))
        val auto = PluginAbiChoicePolicy.entries(draft, processAbis, deviceAbis, inProcess).first().asset!!
        return draft.copy(apkUrl = auto.url, apkSha256 = auto.sha256, apkSizeBytes = auto.sizeBytes)
    }

    private fun item(
        packageName: String = OWN_PROCESS,
        source: PluginIndexSource = PluginIndexSource.OFFICIAL,
        release: PluginIndexRelease = release(inProcess = PluginInProcessCatalog.isInProcess(packageName, source)),
    ) = PluginCenterItem(
        title = "ABI fixture", packageName = packageName, versionName = "1.2.0", versionCode = 12L, isInstalled = false,
        installableApkUrl = release.apkUrl, source = source, abiChoiceRelease = release,
    )

    @Before
    @After
    fun clearChoices() {
        PluginAbiChoiceStore.clear(OWN_PROCESS)
        PluginAbiChoiceStore.clear(IN_PROCESS)
    }

    /** The rows of [dialog] as bound by its adapter: text and whether the row can be chosen. zh-CN: 由适配器绑定的 [dialog] 各行: 文字以及能否选择. */
    private fun rowsOf(dialog: MaterialDialog): List<Pair<String, Boolean>> {
        @Suppress("UNCHECKED_CAST")
        val adapter = dialog.recyclerView.adapter as RecyclerView.Adapter<RecyclerView.ViewHolder>
        val items = requireNotNull(dialog.items) { "dialog items" }
        return items.indices.map { index ->
            val holder = adapter.onCreateViewHolder(dialog.recyclerView, adapter.getItemViewType(index))
            adapter.onBindViewHolder(holder, index)
            items[index].toString() to holder.itemView.isEnabled
        }
    }

    private fun labeled(context: Context, choice: String, labelRes: Int) =
        context.getString(R.string.text_plugin_abi_labeled, PluginAbiChooserDialog.nameOf(context, choice), context.getString(labelRes))

    private fun log(title: String, rows: List<Pair<String, Boolean>>) {
        Log.i(TAG, "$title: process=$processAbis, device=$deviceAbis")
        rows.forEach { (text, enabled) -> Log.i(TAG, "  [${if (enabled) "x" else " "}] ${text.replace('\n', '|')}") }
    }

    @Test
    fun theSelectorListsEveryAbiWithItsLabelsAndGreysWhatCannotRun() {
        assertTrue("device ABIs", deviceAbis.isNotEmpty())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val dialog = PluginAbiChooserDialog.show(activity, item())
                assertNotNull(dialog)
                try {
                    assertEquals(activity.getString(R.string.text_plugin_choose_abi_to_install), dialog!!.titleView.text.toString())
                    assertEquals(activity.getString(R.string.text_plugin_download_and_install), dialog.getActionButton(DialogAction.POSITIVE).text.toString())
                    val rows = rowsOf(dialog)
                    log("own process", rows)
                    assertEquals(1 + PluginAbiChoicePolicy.CHOICES.size, rows.size)
                    // Nothing remembered: "Automatic" is preselected. zh-CN: 没有记住的选择: 预选 "自动".
                    assertEquals(0, dialog.selectedIndex)
                    val auto = PluginAbiChoicePolicy.choiceOf(PluginAbiChoicePolicy.entries(item().abiChoiceRelease!!, processAbis, deviceAbis, false).first().asset!!)
                    assertEquals(activity.getString(R.string.text_plugin_abi_choice_auto, PluginAbiChooserDialog.nameOf(activity, auto)), rows[0].first)
                    assertTrue(rows[0].second)

                    val recommended = activity.getString(R.string.text_recommended)
                    val processLabel = activity.getString(R.string.text_plugin_abi_label_process)
                    val deviceLabel = activity.getString(R.string.text_plugin_abi_label_device)
                    val texts = rows.drop(1).map { it.first.substringBefore('\n') }
                    val a = processAbis.firstOrNull()
                    val b = deviceAbis.first()
                    if (a == b) {
                        // Q175: one item, "(Recommended)". zh-CN: Q175: 一项, 标 "(推荐)".
                        assertEquals(listOf(labeled(activity, b, R.string.text_recommended)), texts.filter { it.contains(recommended) })
                        assertTrue(texts.none { it.contains(processLabel) || it.contains(deviceLabel) })
                    } else {
                        assertTrue(texts.none { it.contains(recommended) })
                        assertEquals(listOf(labeled(activity, b, R.string.text_plugin_abi_label_device)), texts.filter { it.contains(deviceLabel) })
                        if (a != null) assertEquals(listOf(labeled(activity, a, R.string.text_plugin_abi_label_process)), texts.filter { it.contains(processLabel) })
                    }

                    // A plugin with its own process: every ABI of the device and the universal package can be chosen.
                    // zh-CN: 有自己进程的插件: 设备的每个 ABI 与通用包都能选择.
                    val unsupported = activity.getString(R.string.text_plugin_abi_reason_unsupported)
                    PluginAbiChoicePolicy.CHOICES.forEachIndexed { index, choice ->
                        val (text, enabled) = rows[index + 1]
                        val runs = choice == PluginAbiUtils.ABI_UNIVERSAL || choice in deviceAbis
                        assertEquals(choice, runs, enabled)
                        assertEquals(choice, if (runs) null else unsupported, text.substringAfter('\n', "").ifEmpty { null })
                    }
                } finally {
                    dialog?.dismiss()
                }
            }
        }
    }

    @Test
    fun pluginsLoadedInTheProcessOnlyOfferTheAbiOfTheProcess() {
        assumeTrue("process ABI unknown", processAbis.isNotEmpty())
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val inProcessReason = activity.getString(R.string.text_plugin_abi_reason_in_process)
                val unsupported = activity.getString(R.string.text_plugin_abi_reason_unsupported)
                // A third-party SDK plugin (loaded by `plugins.load`) and the ImageQuant package (shown only, nothing chosen).
                // zh-CN: 第三方 SDK 插件 (由 `plugins.load` 加载) 与 ImageQuant 的包 (只显示, 不选择).
                listOf(
                    item(IN_PROCESS, PluginIndexSource.THIRD_PARTY),
                    item(ImageQuantPluginContract.DEFAULT_PACKAGE_NAME),
                ).forEach { item ->
                    val dialog = PluginAbiChooserDialog.show(activity, item)
                    assertNotNull(item.packageName, dialog)
                    try {
                        val rows = rowsOf(dialog!!)
                        log(item.packageName, rows)
                        PluginAbiChoicePolicy.CHOICES.forEachIndexed { index, choice ->
                            val (text, enabled) = rows[index + 1]
                            val reason = text.substringAfter('\n', "").ifEmpty { null }
                            val expected = when {
                                choice == PluginAbiUtils.ABI_UNIVERSAL || choice in processAbis -> null
                                choice !in deviceAbis -> unsupported
                                else -> inProcessReason
                            }
                            assertEquals("${item.packageName} $choice", expected, reason)
                            assertEquals("${item.packageName} $choice", expected == null, enabled)
                        }
                        // The automatic pick is a package of the process. zh-CN: 自动挑选的是进程的包.
                        val auto = PluginAbiChoicePolicy.entries(item.abiChoiceRelease!!, processAbis, deviceAbis, true).first().asset!!
                        assertTrue(auto.url, auto.isUniversal || auto.abis.any { it in processAbis })
                    } finally {
                        dialog?.dismiss()
                    }
                }
            }
        }
    }

    @Test
    fun choosingAnAbiRemembersItAndStartsItsDownload() {
        val started = mutableListOf<Pair<String, String?>>()
        val original = PluginAbiChooserDialog.startDownload
        PluginAbiChooserDialog.startDownload = { _, url, sha256 -> started += url to sha256 }
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val item = item()
                    val entries = PluginAbiChoicePolicy.entries(item.abiChoiceRelease!!, processAbis, deviceAbis, false)
                    val autoChoice = PluginAbiChoicePolicy.choiceOf(entries.first().asset!!)
                    // An ABI other than the automatic pick, so that the remembered choice is visible; universal otherwise.
                    // zh-CN: 选一个不同于自动挑选的 ABI, 使记住的选择能被看出; 没有时选通用包.
                    val chosen = entries.drop(1).firstOrNull { it.isEnabled && it.choice != autoChoice && it.choice != PluginAbiUtils.ABI_UNIVERSAL }
                        ?: entries.single { it.choice == PluginAbiUtils.ABI_UNIVERSAL }
                    var starts = 0

                    val first = PluginAbiChooserDialog.show(activity, item) { starts++ }!!
                    try {
                        first.selectedIndex = entries.indexOf(chosen)
                        assertEquals(0, starts)
                        first.getActionButton(DialogAction.POSITIVE).performClick()
                        assertFalse(first.isShowing)
                    } finally {
                        first.dismiss()
                    }
                    // Q176: remembered for the plugin, and its package is downloaded. zh-CN: Q176: 为该插件记住, 并下载其安装包.
                    assertEquals(1, starts)
                    assertEquals(listOf(chosen.asset!!.url to chosen.asset!!.sha256), started)
                    assertEquals(chosen.choice, PluginAbiChoiceStore.get(OWN_PROCESS))
                    assertEquals(PluginAbiChooserDialog.nameOf(activity, chosen.choice!!), PluginAbiChooserDialog.chosenText(activity, item))
                    Log.i(TAG, "chosen ${chosen.choice}, download ${chosen.asset!!.name}")

                    // Opened again: the remembered choice is preselected; "Automatic" clears it. zh-CN: 再次打开: 预选记住的选择; 选 "自动" 则清除.
                    val second = PluginAbiChooserDialog.show(activity, item) { starts++ }!!
                    try {
                        assertEquals(entries.indexOf(chosen), second.selectedIndex)
                        second.selectedIndex = 0
                        second.getActionButton(DialogAction.POSITIVE).performClick()
                    } finally {
                        second.dismiss()
                    }
                    assertEquals(2, starts)
                    assertEquals(entries.first().asset!!.url, started.last().first)
                    assertNull(PluginAbiChoiceStore.get(OWN_PROCESS))
                    assertNull(PluginAbiChooserDialog.chosenText(activity, item))

                    // Cancel neither remembers nor downloads. zh-CN: 取消既不记住也不下载.
                    val cancelled = PluginAbiChooserDialog.show(activity, item) { starts++ }!!
                    try {
                        cancelled.selectedIndex = entries.indexOf(chosen)
                        cancelled.getActionButton(DialogAction.NEGATIVE).performClick()
                    } finally {
                        cancelled.dismiss()
                    }
                    assertEquals(2, starts)
                    assertEquals(2, started.size)
                    assertNull(PluginAbiChoiceStore.get(OWN_PROCESS))
                }
            }
        } finally {
            PluginAbiChooserDialog.startDownload = original
        }
    }

    @Test
    fun updatesReuseTheRememberedAbiAndFallBackWithANoticeWhenAVersionLacksIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val auto = PluginAbiChoicePolicy.choiceOf(release().assets.first { it.url == release().apkUrl })
        val choice = PluginAbiChoicePolicy.CHOICES.firstOrNull { it in deviceAbis && it != auto } ?: PluginAbiUtils.ABI_UNIVERSAL
        PluginAbiChoiceStore.set(OWN_PROCESS, choice)
        val repository = PluginIndexRepository()
        fun entry(release: PluginIndexRelease) = PluginIndexEntry(packageName = OWN_PROCESS, title = "ABI fixture", releases = listOf(release))

        // The repository applies the choice to the releases, so updates, "Update all" and the prefetch download its package.
        // zh-CN: 仓库把所选 ABI 套用到各版本, 因此更新, "全部更新" 与预取都下载对应的安装包.
        val applied = repository.withAbiChoicesNow(listOf(entry(release()))).single().releases.single()
        val expected = asset(choice)
        assertEquals(expected.url, applied.apkUrl)
        assertEquals(expected.sha256, applied.apkSha256)
        assertEquals(expected.sizeBytes, applied.apkSizeBytes)
        assertNull(applied.abiChoiceMissing)
        Log.i(TAG, "update with $choice: ${applied.apkUrl?.substringAfterLast('/')}")

        // A version without that package: the automatic one this time, with the notice in the update dialog and "Update all".
        // zh-CN: 没有该安装包的版本: 本次用自动挑选的包, 更新对话框与 "全部更新" 中给出说明.
        val lacking = release(PluginAbiChoicePolicy.CHOICES - choice)
        val fallen = repository.withAbiChoicesNow(listOf(entry(lacking))).single().releases.single()
        assertEquals(lacking.apkUrl, fallen.apkUrl)
        assertEquals(choice, fallen.abiChoiceMissing)
        val autoName = PluginAbiChooserDialog.nameOf(context, PluginAbiChoicePolicy.choiceOf(lacking.assets.first { it.url == lacking.apkUrl }))
        val notice = context.getString(R.string.text_plugin_abi_choice_fell_back, PluginAbiChooserDialog.nameOf(context, choice), autoName)
        val update = item(release = fallen).copy(isInstalled = true, versionCode = 11L, updatableVersionCode = 12L, updatableApkUrl = fallen.apkUrl)
        assertEquals(notice, PluginAbiChooserDialog.updateFallbackNotice(context, update))
        assertEquals(notice, PluginAbiChooserDialog.chosenText(context, update))
        // The choice stays remembered for later versions. zh-CN: 所选 ABI 仍为之后的版本保留.
        assertEquals(choice, PluginAbiChoiceStore.get(OWN_PROCESS))
        Log.i(TAG, "fallback: $notice")

        // "Automatic" leaves the releases as the repository picked them. zh-CN: "自动" 时版本保持仓库挑选的结果.
        PluginAbiChoiceStore.set(OWN_PROCESS, null)
        assertEquals(release(), repository.withAbiChoicesNow(listOf(entry(release()))).single().releases.single())

        // An ABI imported from another device that this one cannot run reads as "Automatic". zh-CN: 从另一台设备导入且本机无法运行的 ABI 读作 "自动".
        val foreign = PluginAbiChoicePolicy.CHOICES.firstOrNull { it != PluginAbiUtils.ABI_UNIVERSAL && it !in deviceAbis }
        if (foreign != null) {
            PluginAbiChoiceStore.set(OWN_PROCESS, foreign)
            assertNull(PluginAbiChoiceStore.get(OWN_PROCESS))
            assertEquals(release(), repository.withAbiChoicesNow(listOf(entry(release()))).single().releases.single())
        }
    }

    /**
     * For the evidence only: with `-e abiChooserHoldMs <milliseconds>` the selector stays on screen that long (with
     * `-e abiChooserInProcess true` for a plugin loaded into the process), so that a screenshot can be taken from outside
     * (`adb exec-out screencap -p`); skipped otherwise.
     * zh-CN: 仅用于取证: 带 `-e abiChooserHoldMs <毫秒>` 时选择器在屏幕上保持这么久 (带 `-e abiChooserInProcess true` 时为加载进进程的插件),
     * 以便从外部截图 (`adb exec-out screencap -p`); 否则跳过.
     */
    @Test
    fun holdsTheSelectorOnScreenForAScreenshot() {
        val arguments = InstrumentationRegistry.getArguments()
        val holdMillis = arguments.getString("abiChooserHoldMs")?.toLongOrNull()
        assumeTrue("abiChooserHoldMs not given", holdMillis != null && holdMillis > 0L)
        val inProcess = arguments.getString("abiChooserInProcess").toBoolean()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            var dialog: MaterialDialog? = null
            scenario.onActivity { activity ->
                dialog = PluginAbiChooserDialog.show(
                    activity,
                    if (inProcess) item(IN_PROCESS, PluginIndexSource.THIRD_PARTY) else item(),
                )
            }
            try {
                assertNotNull(dialog)
                SystemClock.sleep(holdMillis!!)
            } finally {
                scenario.onActivity { dialog?.dismiss() }
            }
        }
    }

    /**
     * For the evidence only: with `-e abiChooserLiveIndex true` the official index is fetched (or read from a fresh cache)
     * and the selector items of the plugins in `-e abiChooserPackages` (comma separated; default OpenCV, ImageQuant,
     * 3-Block Compose and QuickJS Runtime) are logged with the automatic pick and checked like the fixtures; skipped
     * otherwise, since it needs the network.
     * zh-CN: 仅用于取证: 带 `-e abiChooserLiveIndex true` 时获取官方索引 (或读取新鲜的缓存), 把 `-e abiChooserPackages` 中插件 (逗号分隔;
     * 默认 OpenCV, ImageQuant, 3-Block Compose 与 QuickJS Runtime) 在选择器中的各项连同自动挑选写入日志, 并像夹具一样核对; 需要联网, 否则跳过.
     */
    @Test
    fun liveIndexItemsForTheEvidence() {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("abiChooserLiveIndex not given", arguments.getString("abiChooserLiveIndex").toBoolean())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packages = arguments.getString("abiChooserPackages")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: LIVE_PACKAGES
        val index = runBlocking {
            PluginIndexRepository().fetchOnlineIndex(context, forceRefresh = false, enabledSources = setOf(PluginIndexSource.OFFICIAL))
        }
        packages.forEach { packageName ->
            val entry = index.firstOrNull { it.packageName == packageName }
            assertNotNull(packageName, entry)
            val release = entry!!.releases.first()
            val inProcess = PluginInProcessCatalog.isInProcess(packageName, entry.source)
            val items = PluginAbiChoicePolicy.entries(release, processAbis, deviceAbis, inProcess)
            val auto = items.first().asset
            Log.i(TAG, "live $packageName ${release.versionName}: inProcess=$inProcess, process=$processAbis, device=$deviceAbis, auto=${auto?.name}")
            items.drop(1).forEach { item ->
                Log.i(TAG, "  [${if (item.isEnabled) "x" else " "}] ${item.choice} ${item.labels} ${item.disabledReason ?: ""} ${item.asset?.name ?: "-"}")
            }
            assertNotNull(packageName, auto)
            // Without a remembered choice the repository installs the automatic pick. zh-CN: 没有记住的选择时, 仓库安装自动挑选的包.
            if (PluginAbiChoiceStore.get(packageName) == null) assertEquals(packageName, auto!!.url, release.apkUrl)
            val recommended = items.count { PluginAbiChoicePolicy.Label.RECOMMENDED in it.labels }
            assertEquals(packageName, if (processAbis.firstOrNull() == deviceAbis.firstOrNull()) 1 else 0, recommended)
            if (inProcess && processAbis.isNotEmpty()) {
                assertTrue("$packageName ${auto!!.name}", auto.isUniversal || auto.abis.any { it in processAbis })
            }
        }
    }

    private companion object {
        const val TAG = "PluginAbiChooserTest"
        const val OWN_PROCESS = "example.abi.fixture"
        const val IN_PROCESS = "example.abi.fixture.sdk"
        val LIVE_PACKAGES = listOf(
            "io.github.supermonster003.autojs6.plugin.opencv",
            ImageQuantPluginContract.DEFAULT_PACKAGE_NAME,
            "io.github.supermonster003.autojs6.plugin.three.block.compose",
            "io.github.supermonster003.autojs6.plugin.quickjs.runtime",
        )
    }
}
