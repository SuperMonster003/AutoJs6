package org.autojs.autojs.core.plugin.explorer

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.autojs.core.plugin.center.PluginResourceResolver
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs.core.pref.keys.AppearanceKeys
import org.autojs.autojs.model.explorer.ExplorerFileItem
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.pdf.api.PdfIds
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The file manager actions of a plugin after the host language changes (3-Paper PDF Q328 (a)), with 3-Paper PDF
 * installed and enabled (skipped otherwise): the next refresh rebuilds the snapshot, so the menu shows the titles in
 * the new language at once, and the action a menu built before the change still holds launches on the first tap
 * (the plugin's activity comes to the front) instead of failing as outdated; an action whose behavior changed still
 * fails as outdated. The language is switched through the host's language setting, which plugin titles resolve in;
 * the setting is restored afterwards.
 * zh-CN: 宿主语言变化后插件的文件管理器动作 (3-Paper PDF Q328 (a)), 需要已安装并启用 3-Paper PDF (否则跳过): 下一次刷新会重建快照, 菜单立即
 * 显示新语言的标题; 变化之前建立的菜单所持有的动作第一次点按即可启动 (插件的 Activity 来到前台), 不再判为过期; 行为变化了的动作仍判为过期.
 * 语言通过宿主的语言设置切换 (插件标题按它解析), 结束后恢复.
 */
@RunWith(AndroidJUnit4::class)
class ExplorerActionLanguageDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private var savedLanguage: String? = null
    private lateinit var directory: File

    @Before
    fun setUp() {
        val installed = runCatching { context.packageManager.getPackageInfo(PdfIds.OFFICIAL_PACKAGE, 0) }.isSuccess
        assumeTrue("3-Paper PDF is not installed", installed)
        savedLanguage = AppearanceKeys.APP_LANGUAGE.storedKey()
        directory = File(context.getExternalFilesDir(null), "q328-${System.nanoTime()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        if (!::directory.isInitialized) return
        AppearanceKeys.APP_LANGUAGE.set(savedLanguage)
        runBlocking { ExplorerActionRegistry.refresh(context) }
        directory.deleteRecursively()
    }

    @Test
    fun aLanguageChangeRetitlesTheMenuAndTheHeldActionLaunchesOnTheFirstTap() {
        val item = ExplorerFileItem(File(directory, "scan.pdf").apply { writeText(MINIMAL_PDF) }, null)

        AppearanceKeys.APP_LANGUAGE.set(Language.EN.getKey())
        runBlocking { ExplorerActionRegistry.refresh(context) }
        val held = compressAction(item)
        assertNotNull("3-Paper PDF offers no activity action for a PDF (is it enabled?)", held)
        held!!

        AppearanceKeys.APP_LANGUAGE.set(Language.ZH_HANS.getKey())
        assertTrue("a language change must rebuild the snapshot", runBlocking { ExplorerActionRegistry.refresh(context) })
        val current = checkNotNull(compressAction(item)) { "the action is gone after the refresh" }
        val expected = PluginResourceResolver.resolve(
            context, PdfIds.OFFICIAL_PACKAGE, checkNotNull(current.descriptor.labelResourceName) to PluginResourceResolver.ResType.STRING,
        )?.let { ExplorerActionCatalogPolicy.sanitizeDisplayText(it, org.autojs.plugin.explorer.api.ExplorerActionProtocol.MAX_LABEL_LENGTH) }
        assertEquals("the menu title is the one of the new language", expected, current.menuTitle)
        assertNotEquals("3-Paper PDF translates the title", held.menuTitle, current.menuTitle)
        assertTrue(ExplorerActionSnapshotPolicy.isSameAction(held, current))

        // The menu built before the change holds `held`: its first tap launches. zh-CN: 变化之前建立的菜单持有 `held`: 第一次点按即启动.
        val outdated = held.copy(descriptor = held.descriptor.copy(mimeTypes = held.descriptor.mimeTypes + "application/x-q328"))
        val refused = ExplorerActionRegistry.launch(context, ExplorerSurface.MAIN_FILES, ExplorerActionEntryPoint.OVERFLOW_MENU, listOf(item), outdated)
        assertEquals(
            "an action whose behavior changed is outdated",
            ExplorerActionFailureReason.ACTION_OUTDATED,
            (refused.exceptionOrNull() as? ExplorerActionStateException)?.reason,
        )
        val launched = ExplorerActionRegistry.launch(context, ExplorerSurface.MAIN_FILES, ExplorerActionEntryPoint.OVERFLOW_MENU, listOf(item), held)
        assertTrue("the held action launches: ${launched.exceptionOrNull()}", launched.isSuccess)
        assertTrue("the activity of 3-Paper PDF comes to the front", awaitForeground(PdfIds.OFFICIAL_PACKAGE))
        instrumentation.uiAutomation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        SystemClock.sleep(1_000)
    }

    /** The "Compress PDF" action of 3-Paper PDF for [item], else its first activity action. zh-CN: 3-Paper PDF 对 [item] 的 "压缩 PDF" 动作, 否则为其第一个 Activity 动作. */
    private fun compressAction(item: ExplorerFileItem): ResolvedExplorerAction? {
        val actions = ExplorerActionRegistry.actionsFor(ExplorerSurface.MAIN_FILES, ExplorerActionEntryPoint.OVERFLOW_MENU, listOf(item))
            .filter { it.packageName == PdfIds.OFFICIAL_PACKAGE && it.descriptor.presentation == ExplorerActionValues.PRESENTATION_ACTIVITY }
        return actions.firstOrNull { it.descriptor.labelResourceName == COMPRESS_LABEL } ?: actions.firstOrNull()
    }

    private fun awaitForeground(packageName: String): Boolean {
        val deadline = SystemClock.elapsedRealtime() + 15_000
        while (SystemClock.elapsedRealtime() < deadline) {
            if (instrumentation.uiAutomation.rootInActiveWindow?.packageName == packageName) return true
            SystemClock.sleep(200)
        }
        return false
    }

    private companion object {
        const val COMPRESS_LABEL = "explorer_action_compress"
        const val MINIMAL_PDF = "%PDF-1.4\n1 0 obj <</Type/Catalog/Pages 2 0 R>> endobj\n2 0 obj <</Type/Pages/Kids[3 0 R]/Count 1>> endobj\n" +
            "3 0 obj <</Type/Page/Parent 2 0 R/MediaBox[0 0 200 200]>> endobj\ntrailer <</Root 1 0 R>>\n%%EOF\n"
    }
}
