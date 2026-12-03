package org.autojs.autojs.core.plugin.center

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import android.os.SystemClock
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.afollestad.materialdialogs.DialogAction
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.flow.MutableStateFlow
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs6.R
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.lang.ref.WeakReference

/**
 * The "Deferred plugins" page (docs/plugin-center/ROADMAP.md P23.2 - P23.4): the menu item right below "Other plugin
 * variants" with the number of deferred plugins, the page listing them with the main action greyed out and the
 * requirement on each row, the details without an install button, the empty state and a cache written before the
 * deferred lists. The index is the asset pc-deferred/index.json, made from the index commit cde9970 (its six deferred
 * plugins and `publishedHost`, two of its items and an older 3-Chime Alarm release in the items); each test writes it as
 * the fresh cache of the official source (with an empty third-party source) and puts the cache found before back afterwards.
 *
 * zh-CN: "暂缓的插件" 页面 (docs/plugin-center/ROADMAP.md P23.2 - P23.4): 紧接 "其他插件变体" 之后, 带暂缓插件数的菜单项; 列出这些插件的
 * 页面, 主操作置灰, 每行注明要求; 没有安装按钮的详情; 空状态; 以及写入暂缓列表之前的缓存. 索引为资源 pc-deferred/index.json, 取自索引提交
 * cde9970 (其中的六个暂缓插件与 `publishedHost`, 两个普通条目, 以及普通条目中较旧的 3-Chime Alarm 发行版); 每个用例把它写为官方来源的新鲜缓存
 * (第三方来源为空), 结束后放回原有的缓存.
 */
@RunWith(AndroidJUnit4::class)
class PluginCenterDeferredPageDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private var savedCache: List<Pair<File, ByteArray?>> = emptyList()

    @Before
    fun saveTheCache() {
        savedCache = PluginIndexRepository.cacheFiles(context).map { it to it.takeIf(File::isFile)?.readBytes() }
    }

    @After
    fun restoreTheCache() {
        PluginIndexRepository.clearCache(context)
        savedCache.forEach { (file, bytes) ->
            if (bytes != null) {
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }
        }
    }

    @Test
    fun theMenuItemFollowsTheVariantsAndCountsTheDeferredPlugins() {
        writeCache(fixture())
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.await({ "count ${page.model.deferredCount.value}" }) { page.model.indexLoaded.value && page.model.deferredCount.value == DEFERRED.size }
            page.onMain {
                val ids = page.visibleMenuItems().map { it.itemId }
                val variants = ids.indexOf(R.id.action_additional_plugin_variants)
                assertTrue("Menu ${page.visibleMenuItems().map { it.title }}", variants >= 0)
                assertEquals("Right below the variants: ${page.visibleMenuItems().map { it.title }}", variants + 1, ids.indexOf(R.id.action_deferred_plugins))
                val item = page.menuItem(R.id.action_deferred_plugins)
                assertEquals(context.getString(R.string.text_plugin_deferred_plugins_with_count, DEFERRED.size), item.title.toString())
                assertTrue(item.isEnabled)
            }
            // The main list keeps the release of the items and never lists a deferred-only plugin (T107).
            // zh-CN: 主列表保留普通条目中的发行版, 从不列出只在暂缓列表中的插件 (T107).
            page.await({ "rows ${page.rows().map { it.packageName to it.versionName }}" }) {
                page.rows().any { it.packageName == CHIME && it.versionName == "1.2.0" }
            }
            val listed = page.rows().map { it.packageName }.toSet()
            assertEquals("Deferred-only packages in the main list: $listed", emptySet<String>(), (DEFERRED.toSet() - CHIME) intersect listed)
            page.onMain { assertFalse("The empty hint over ${page.rows().size} rows", page.emptyHintShown()) }
        }
    }

    @Test
    fun thePageListsTheDeferredPluginsWithTheMainActionGreyedOut() {
        writeCache(fixture())
        ActivityScenario.launch<PluginCenterActivity>(PluginCenterActivity.deferredIntent(context)).use { scenario ->
            val page = Page(scenario)
            page.awaitRows(DEFERRED.size)
            page.onMain {
                assertEquals(context.getString(R.string.text_plugin_deferred_plugins), page.toolbar().title.toString())
                // The page offers neither itself nor the variants, and shows no category chips (T105).
                // zh-CN: 页面不再提供自身与其他插件变体的入口, 也没有分类标签行 (T105).
                assertFalse(page.menuItem(R.id.action_deferred_plugins).isVisible)
                assertFalse(page.menuItem(R.id.action_additional_plugin_variants).isVisible)
                assertFalse(page.fragment.requireView().findViewById<View>(R.id.plugin_center_category_bar).isVisible)
                val notice = page.fragment.requireView().findViewById<TextView>(R.id.plugin_center_deferred_notice)
                assertTrue(notice.isVisible)
                assertEquals(context.getString(R.string.text_plugin_deferred_notice_with_published_host, "6.8.0", 6640L), notice.text.toString())
                // The cached index loads before the first rows are in the list; the empty hint shown then stayed over them.
                // zh-CN: 缓存索引在首批行进入列表之前就加载完成; 当时显示的空状态提示曾一直压在这些行上.
                assertFalse("The empty hint over ${page.rows().size} rows", page.emptyHintShown())
            }
            assertEquals(DEFERRED.toSet(), page.rows().map { it.packageName }.toSet())
            // The row of a package in both lists shows the deferred release. zh-CN: 两个列表都有的包, 行显示暂缓的发行版.
            assertEquals("1.3.0", page.rows().single { it.packageName == CHIME }.versionName)
            val requirement = context.getString(R.string.text_plugin_deferred_requires_host_version, 6641L)
            page.await({ "notes ${page.shownRows().map { it.note }}" }) { page.shownRows().size >= 3 && page.shownRows().all { requirement in it.note } }
            page.onMain {
                page.shownRows().forEach { row ->
                    assertFalse("${row.packageName}: the main action is enabled", row.button.isEnabled)
                    assertEquals(context.getString(R.string.text_plugin_download_cd_deferred, row.title), row.button.contentDescription?.toString())
                }
            }
        }
    }

    @Test
    fun theDetailsHaveNoInstallButtonAndTheIconOpensThem() {
        writeCache(fixture())
        ActivityScenario.launch<PluginCenterActivity>(PluginCenterActivity.deferredIntent(context)).use { scenario ->
            val page = Page(scenario)
            page.awaitRows(DEFERRED.size)
            page.await({ "shown ${page.shownRows().size}" }) { page.shownRows().isNotEmpty() }
            for (open in listOf<(Page.Row) -> Unit>({ it.textArea.performClick() }, { it.icon.performLongClick() })) {
                var title = ""
                page.onMain {
                    val row = page.shownRows().first()
                    title = row.title
                    open(row)
                }
                page.await({ "no dialog for $title" }) { shownDialog()?.isShowing == true }
                page.onMain {
                    val dialog = shownDialog()!!
                    assertFalse("An install button", dialog.getActionButton(DialogAction.POSITIVE)?.isVisible == true)
                    assertEquals(context.getString(R.string.dialog_button_release_history), dialog.getActionButton(DialogAction.NEUTRAL)?.text?.toString())
                    assertEquals(context.getString(R.string.dialog_button_dismiss), dialog.getActionButton(DialogAction.NEGATIVE)?.text?.toString())
                    val texts = texts(dialog.view)
                    val requirement = context.getString(R.string.text_plugin_deferred_requires_host_version, 6641L)
                    assertTrue("Texts $texts", texts.any { requirement in it })
                    assertTrue("Texts $texts", texts.any { context.getString(R.string.text_not_installed) in it })
                    dialog.dismiss()
                }
            }
        }
    }

    @Test
    fun anInstalledPluginIsNamedOnItsRow() {
        writeCache(fixture())
        ActivityScenario.launch<PluginCenterActivity>(PluginCenterActivity.deferredIntent(context)).use { scenario ->
            val page = Page(scenario)
            page.awaitRows(DEFERRED.size)
            page.await({ "shown ${page.shownRows().size}" }) { page.shownRows().isNotEmpty() }
            var packageName = ""
            page.onMain {
                packageName = page.shownRows().first().packageName
                page.markInstalled(packageName, "1.2.0 (80)")
            }
            val installed = context.getString(R.string.text_plugin_deferred_installed_version, "1.2.0 (80)")
            page.await({ "notes ${page.shownRows().map { it.note }}" }) {
                page.shownRows().first { it.packageName == packageName }.note.startsWith(installed)
            }
            page.onMain { assertFalse(page.shownRows().first { it.packageName == packageName }.button.isEnabled) }
        }
    }

    @Test
    fun aKnownEmptyListDisablesTheMenuItemAndShowsTheEmptyHint() {
        writeCache(fixture().apply { put("deferredItems", JSONArray()) })
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.await({ "count ${page.model.deferredCount.value}" }) { page.model.indexLoaded.value && page.model.deferredCount.value == 0 }
            page.onMain {
                val item = page.menuItem(R.id.action_deferred_plugins)
                assertTrue(item.isVisible)
                assertFalse(item.isEnabled)
                assertEquals(context.getString(R.string.text_plugin_deferred_plugins_with_count, 0), item.title.toString())
            }
        }
        ActivityScenario.launch<PluginCenterActivity>(PluginCenterActivity.deferredIntent(context)).use { scenario ->
            val page = Page(scenario)
            page.await({ "loaded ${page.model.indexLoaded.value}" }) { page.model.indexLoaded.value }
            page.await({ "the empty hint" }) {
                page.fragment.requireView().findViewById<TextView>(R.id.plugin_center_empty_hint).let {
                    it.isVisible && it.text.toString() == context.getString(R.string.text_plugin_deferred_empty_hint)
                }
            }
            assertEquals(0, page.rows().size)
        }
    }

    @Test
    fun aCacheWrittenBeforeTheDeferredListsLeavesTheCountUnknown() {
        writeCache(fixture(), deferredKnown = false)
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.await({ "loaded ${page.model.indexLoaded.value}" }) { page.model.indexLoaded.value }
            page.onMain {
                assertEquals(null, page.model.deferredCount.value)
                val item = page.menuItem(R.id.action_deferred_plugins)
                assertTrue(item.isVisible)
                assertTrue(item.isEnabled)
                assertEquals(context.getString(R.string.text_plugin_deferred_plugins), item.title.toString())
            }
        }
    }

    /**
     * Screenshots for the evidence file: run with `-e pc_deferred_shots <dir>` and `-e pc_deferred_tag <prefix>`
     * (tools/plugin-center/pc_deferred_check.py sets the language, the theme and the size of the screen before each run).
     * zh-CN: 证据文件用的截图: 以 `-e pc_deferred_shots <目录>` 与 `-e pc_deferred_tag <前缀>` 运行 (tools/plugin-center/pc_deferred_check.py
     * 在每次运行前设置语言, 主题与屏幕尺寸).
     */
    @Test
    fun captureEvidenceScreenshots() {
        val arguments = InstrumentationRegistry.getArguments()
        val dir = arguments.getString("pc_deferred_shots")
        assumeTrue("Only with -e pc_deferred_shots <dir>", !dir.isNullOrBlank())
        val tag = arguments.getString("pc_deferred_tag").orEmpty().ifBlank { "shot" }
        val output = File(dir!!).let { if (it.isAbsolute) it else File(context.getExternalFilesDir(null), dir) }.apply { mkdirs() }
        fun shot(name: String) {
            instrumentation.waitForIdleSync()
            SystemClock.sleep(1200L)
            val bitmap = instrumentation.uiAutomation.takeScreenshot()
            File(output, "$tag-$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        writeCache(fixture())
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.await({ "count" }) { page.model.indexLoaded.value && page.model.deferredCount.value == DEFERRED.size }
            page.onMain { page.toolbar().showOverflowMenu() }
            shot("menu")
            page.onMain { page.toolbar().hideOverflowMenu() }
        }
        ActivityScenario.launch<PluginCenterActivity>(PluginCenterActivity.deferredIntent(context)).use { scenario ->
            val page = Page(scenario)
            page.awaitRows(DEFERRED.size)
            page.await({ "shown" }) { page.shownRows().isNotEmpty() }
            shot("page")
            var packageName = ""
            page.onMain {
                packageName = page.shownRows().first().packageName
                page.markInstalled(packageName, "1.2.0 (80)")
            }
            page.await({ "installed note" }) { page.shownRows().first { it.packageName == packageName }.note.isNotEmpty() }
            shot("page-installed")
            page.onMain { page.shownRows().first { it.packageName == packageName }.textArea.performClick() }
            page.await({ "dialog" }) { shownDialog()?.isShowing == true }
            shot("details")
            page.onMain { shownDialog()?.dismiss() }
        }
        writeCache(fixture().apply { put("deferredItems", JSONArray()) })
        ActivityScenario.launch(PluginCenterActivity::class.java).use { scenario ->
            val page = Page(scenario)
            page.await({ "count" }) { page.model.indexLoaded.value && page.model.deferredCount.value == 0 }
            page.onMain { page.toolbar().showOverflowMenu() }
            shot("menu-empty")
            page.onMain { page.toolbar().hideOverflowMenu() }
        }
        ActivityScenario.launch<PluginCenterActivity>(PluginCenterActivity.deferredIntent(context)).use { scenario ->
            val page = Page(scenario)
            page.await({ "loaded" }) { page.model.indexLoaded.value }
            shot("page-empty")
        }
    }

    private fun fixture(): JSONObject = JSONObject(instrumentation.context.assets.open("pc-deferred/index.json").bufferedReader().use { it.readText() })

    /**
     * Writes [index] as the cache of the official source (the third-party source empty), fetched now in the language of the
     * host, so the pages read it without going online. Without [deferredKnown] the cache is one written before the deferred lists (P23.1).
     * zh-CN: 把 [index] 写为官方来源的缓存 (第三方来源为空), 获取时间为现在, 语言与宿主一致, 页面因此直接读取而不联网. [deferredKnown] 为 false 时, 缓存相当于
     * 写入暂缓列表之前的缓存 (P23.1).
     */
    private fun writeCache(index: JSONObject, deferredKnown: Boolean = true) {
        val languageTag = Language.getPrefLanguage().getLocalCompatibleLanguageTag().trim().replace('_', '-').lowercase()
        val parse = PluginIndexRepository::class.java.getDeclaredMethod(
            "parseIndexDocument", JSONObject::class.java, PluginIndexSource::class.java, String::class.java,
        ).apply { isAccessible = true }
        val document = parse.invoke(PluginIndexRepository(), index, PluginIndexSource.OFFICIAL, languageTag) as PluginIndexDocument
        val now = System.currentTimeMillis()
        // Every source counts as fetched now (the third-party one empty): a source the cache lacks would make the pages fetch
        // the real index, the third-party source being on by default.
        // zh-CN: 所有来源都记为刚刚获取 (第三方来源为空): 缓存缺少某个来源时页面会获取真实索引, 而第三方来源默认开启.
        val documents = PluginIndexSource.entries.associateWith { if (it == PluginIndexSource.OFFICIAL) document else PluginIndexDocument(emptyList()) }
        val snapshot = PluginIndexRepository.mergeFetched(
            null, documents, documents.keys, languageTag, documents.keys.associateWith { now },
        ).let { if (deferredKnown) it else it.copy(deferredEntries = emptyList(), deferredSources = emptySet(), publishedHosts = emptyMap()) }
        PluginIndexRepository.clearCache(context)
        PluginIndexRepository.cacheFiles(context).first().apply { parentFile?.mkdirs() }.writeText(PluginIndexRepository.encodeCache(snapshot))
    }

    /** The information dialog shown by [PluginInfoDialogManager] (private there). zh-CN: [PluginInfoDialogManager] 显示的信息对话框 (在其中为私有). */
    private fun shownDialog(): MaterialDialog? {
        val current = PluginInfoDialogManager::class.java.getDeclaredField("current").apply { isAccessible = true }.get(PluginInfoDialogManager) as? WeakReference<*>
        val shown = current?.get() ?: return null
        return shown.javaClass.getDeclaredMethod("getDialog").apply { isAccessible = true }.invoke(shown) as MaterialDialog
    }

    private fun texts(view: View): List<String> = when (view) {
        is TextView -> listOf(view.text.toString())
        is ViewGroup -> (0 until view.childCount).flatMap { texts(view.getChildAt(it)) }
        else -> emptyList()
    }

    private class Page(val scenario: ActivityScenario<PluginCenterActivity>) {
        lateinit var activity: PluginCenterActivity
        lateinit var fragment: PluginCenterFragment
        lateinit var model: PluginCenterViewModel

        init {
            scenario.onActivity { a ->
                a.supportFragmentManager.executePendingTransactions()
                activity = a
                fragment = a.supportFragmentManager.findFragmentById(R.id.fragment_plugin_center) as PluginCenterFragment
                model = ViewModelProvider(fragment)[PluginCenterViewModel::class.java]
            }
        }

        /** A bound row of the list. zh-CN: 列表中已绑定的一行. */
        class Row(val packageName: String, val title: String, val button: View, val textArea: View, val icon: View, val note: String)

        fun onMain(block: () -> Unit) = scenario.onActivity { block() }

        fun toolbar(): Toolbar = activity.findViewById(R.id.toolbar)

        fun menuItem(id: Int): MenuItem = toolbar().menu.findItem(id) ?: throw AssertionError("No menu item ${activity.resources.getResourceEntryName(id)}")

        fun visibleMenuItems(): List<MenuItem> = toolbar().menu.let { menu -> (0 until menu.size()).map(menu::getItem).filter { it.isVisible } }

        private fun list(): RecyclerView = fragment.requireView().findViewById(R.id.plugin_center_recycler_view)

        /** Whether the empty hint shows, on the main thread. zh-CN: 空状态提示是否显示, 在主线程调用. */
        fun emptyHintShown(): Boolean = fragment.requireView().findViewById<View>(R.id.plugin_center_empty_hint).isVisible

        /** The rows of the adapter, read on the main thread from any thread. zh-CN: 适配器中的行, 可从任意线程调用, 在主线程读取. */
        fun rows(): List<PluginCenterItem> {
            if (Looper.myLooper() == Looper.getMainLooper()) return (list().adapter as PluginCenterItemAdapter).items()
            var rows = emptyList<PluginCenterItem>()
            onMain { rows = (list().adapter as PluginCenterItemAdapter).items() }
            return rows
        }

        fun shownRows(): List<Row> {
            val list = list()
            val items = (list.adapter as PluginCenterItemAdapter).items()
            return (0 until list.childCount).map(list::getChildAt).mapNotNull { child ->
                val position = list.getChildViewHolder(child).bindingAdapterPosition
                val item = items.getOrNull(position) ?: return@mapNotNull null
                val status = child.findViewById<View>(R.id.download_status)
                val note = status?.takeIf { it.isVisible }?.findViewById<TextView>(R.id.download_status_text)?.text?.toString().orEmpty()
                Row(item.packageName, item.title, child.findViewById(R.id.download_button), child.findViewById(R.id.text_area), child.findViewById(R.id.icon), note)
            }
        }

        /** Names [packageName] as installed in the page state, as a plugin installed meanwhile does (Q207). zh-CN: 在页面状态中把 [packageName] 标为已安装, 与期间安装了插件相同 (Q207). */
        @Suppress("UNCHECKED_CAST")
        fun markInstalled(packageName: String, version: String) {
            val state = model.javaClass.getDeclaredField("_deferredPage").apply { isAccessible = true }.get(model) as MutableStateFlow<PluginDeferredPage.State>
            val row = state.value.rows[packageName] ?: PluginDeferredPage.Row(null)
            state.value = state.value.copy(rows = state.value.rows + (packageName to row.copy(installedVersion = version)))
        }

        fun awaitRows(count: Int) = await({ "rows ${rows().map { it.packageName }}" }, timeoutMs = 30_000L) { model.indexLoaded.value && rows().size == count }

        /** Polls [condition] on the main thread. zh-CN: 在主线程轮询 [condition]. */
        fun await(message: () -> String, timeoutMs: Long = 20_000L, condition: () -> Boolean) {
            val deadline = SystemClock.uptimeMillis() + timeoutMs
            while (true) {
                var met = false
                onMain { met = condition() }
                if (met) return
                if (SystemClock.uptimeMillis() > deadline) throw AssertionError("Timed out: ${message()}")
                SystemClock.sleep(100L)
            }
        }
    }

    private companion object {
        const val PREFIX = "io.github.supermonster003.autojs6.plugin."
        const val CHIME = "${PREFIX}three.chime.alarm"
        val DEFERRED = listOf("java.libraries", "three.chime.alarm", "three.paper.pdf", "three.prism.camera", "three.slate.studio", "three.tally.sheet").map { PREFIX + it }
    }
}
