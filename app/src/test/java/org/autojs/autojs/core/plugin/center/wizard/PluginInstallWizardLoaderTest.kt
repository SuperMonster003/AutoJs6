package org.autojs.autojs.core.plugin.center.wizard

import org.autojs.autojs.core.plugin.center.PluginIndexEntry
import org.autojs.autojs.core.plugin.center.PluginIndexRelease
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import org.junit.Test

class PluginInstallWizardLoaderTest {

    @Test
    fun descriptionsAndDetailMetadataSurviveLoading() {
        val entry = entry(unknownFeatured, title = "Previewer").copy(
            description = "Preview **Markdown** documents", author = "Author", collaborators = listOf("Contributor"),
        )
        val item = PluginInstallWizardLoader.buildItems(listOf(entry), { false }, listOf("arm64-v8a"), 4096L).single()
        assertEquals(entry.description, item.description)
        assertSame(entry, item.indexEntry)
    }

    private val opencv = "io.github.supermonster003.autojs6.plugin.opencv"
    private val aceEditor = "io.github.supermonster003.autojs6.plugin.ace.editor"
    private val unknownFeatured = "io.github.supermonster003.autojs6.plugin.brand.new"
    private val unknownVariant = "io.github.supermonster003.autojs6.plugin.paddleocr.v5.server"

    @Test
    fun onlineIndexIsNeededWhenCacheIsEmptyOrIncomplete() {
        assertTrue(PluginInstallWizardLoader.needsOnlineIndex(emptyList()))
        assertTrue(PluginInstallWizardLoader.needsOnlineIndex(listOf(entry(opencv))))
        val complete = PluginInstallWizardCatalog.entries.map { entry(it.packageName) }
        assertFalse(PluginInstallWizardLoader.needsOnlineIndex(complete))
    }

    @Test
    fun itemsFollowCatalogOrderAndAppendUnknownFeaturedEntries() {
        val entries = listOf(
            entry(unknownVariant, title = "Paddle OCR (PP-OCRv5 Server)", isFeatured = false),
            entry(opencv, title = "OpenCV", release = release("https://example.com/opencv.apk", 12_345L)),
            entry(unknownFeatured, title = "Brand New"),
            entry(aceEditor, title = "Ace-Editor", release = release("https://example.com/ace.apk")),
            entry("third.party.pkg", source = PluginIndexSource.THIRD_PARTY),
        )

        val items = PluginInstallWizardLoader.buildItems(
            entries = entries,
            isInstalled = { it == aceEditor },
            deviceAbis = listOf("arm64-v8a"),
            pageSize = 4096L,
        )

        assertEquals(listOf(aceEditor, opencv, unknownFeatured), items.map { it.packageName })

        val ace = items[0]
        assertEquals("Ace-Editor", ace.title)
        assertEquals(PluginInstallWizardCategory.EDITOR, ace.category)
        assertTrue(ace.inMinimal && ace.inStandard)
        assertTrue(ace.isInstalled)
        assertFalse(ace.isSelectable)

        val cv = items[1]
        assertEquals(PluginInstallWizardCategory.IMAGE, cv.category)
        assertEquals("https://example.com/opencv.apk", cv.apkUrl)
        assertEquals(12_345L, cv.apkSizeBytes)
        assertTrue(cv.isSelectable)

        val extra = items[2]
        assertEquals(PluginInstallWizardCategory.OTHERS, extra.category)
        assertFalse(extra.inStandard)
        assertFalse(extra.hasInstallableApk)
        assertFalse(extra.isSelectable)
    }

    @Test
    fun indexTitleFallsBackToCatalogTitle() {
        val items = PluginInstallWizardLoader.buildItems(
            entries = listOf(entry(opencv, title = "")),
            isInstalled = { false },
            deviceAbis = listOf("arm64-v8a"),
            pageSize = 4096L,
        )
        assertEquals("OpenCV", items.single().title)
    }

    @Test
    fun paddleLiteRowFollowsTheOnnxRuntimePaddleOcrRow() {
        val prefix = "io.github.supermonster003.autojs6.plugin."
        val items = PluginInstallWizardLoader.buildItems(
            entries = listOf(
                entry(prefix + "paddleocr.v4.mobile"),
                entry(prefix + "paddleocr.v3.paddlelite", title = ""),
                entry(prefix + "paddleocr.v3"),
            ),
            isInstalled = { false },
            deviceAbis = listOf("arm64-v8a"),
            pageSize = 4096L,
        )
        assertEquals(
            listOf("paddleocr.v3", "paddleocr.v3.paddlelite", "paddleocr.v4.mobile").map { prefix + it },
            items.map { it.packageName },
        )
        val lite = items[1]
        assertEquals("Paddle OCR PP OCRv3 Paddle Lite", lite.title)
        assertEquals(PluginInstallWizardCategory.IMAGE, lite.category)
        assertFalse(lite.inStandard || lite.inMinimal)
    }

    @Test
    fun compatibilityFlagsComeFromAbisAndNativeAlignment() {
        val items = PluginInstallWizardLoader.buildItems(
            entries = listOf(
                entry(opencv, supportedAbis = listOf("x86_64"), release = release("https://example.com/a.apk", alignment = 4096L)),
                entry(aceEditor, supportedAbis = listOf("arm64-v8a"), release = release("https://example.com/b.apk", alignment = 16384L)),
            ),
            isInstalled = { false },
            deviceAbis = listOf("arm64-v8a"),
            pageSize = 16384L,
        )
        val cv = items.single { it.packageName == opencv }
        assertTrue(cv.isAbiMismatch)
        assertTrue(cv.isNativeAlignmentMismatch)
        assertTrue(cv.isPossiblyIncompatible)

        val ace = items.single { it.packageName == aceEditor }
        assertFalse(ace.isAbiMismatch)
        assertFalse(ace.isNativeAlignmentMismatch)
        assertFalse(ace.isPossiblyIncompatible)
    }

    // A plugin that needs a higher AutoJs6 version could not be enabled once installed: its row says so and cannot be
    // ticked; installed plugins, satisfied requirements and an unknown AutoJs6 version change nothing (maintainer 2026-11-18).
    // zh-CN: 需要更高 AutoJs6 版本的插件安装后无法启用: 其所在行给出说明且不能勾选; 已安装的插件, 已满足的要求以及未知的 AutoJs6 版本不改变任何行为.
    @Test
    fun pluginsThatNeedAHigherHostVersionCannotBeTicked() {
        val entries = listOf(
            entry(opencv, release = release("https://example.com/a.apk")).copy(requiresHostVersion = 6641L),
            entry(aceEditor, release = release("https://example.com/b.apk")).copy(requiresHostVersion = 6640L),
            entry(unknownFeatured, release = release("https://example.com/c.apk")),
        )
        fun build(hostVersionCode: Long?, installed: Set<String> = emptySet()) = PluginInstallWizardLoader.buildItems(
            entries = entries,
            isInstalled = { it in installed },
            deviceAbis = listOf("arm64-v8a"),
            pageSize = 4096L,
            hostVersionCode = hostVersionCode,
        ).associateBy { it.packageName }

        val onOlderHost = build(6640L)
        assertTrue(onOlderHost.getValue(opencv).isHostVersionTooLow)
        assertFalse(onOlderHost.getValue(opencv).isSelectable)
        assertFalse(onOlderHost.getValue(opencv).isPossiblyIncompatible)
        assertFalse(onOlderHost.getValue(aceEditor).isHostVersionTooLow)
        assertTrue(onOlderHost.getValue(aceEditor).isSelectable)
        assertFalse(onOlderHost.getValue(unknownFeatured).isHostVersionTooLow)
        assertTrue(onOlderHost.getValue(unknownFeatured).isSelectable)

        assertTrue(build(6641L).getValue(opencv).isSelectable)
        assertFalse(build(6640L, installed = setOf(opencv)).getValue(opencv).isHostVersionTooLow)
        assertTrue(build(null).getValue(opencv).isSelectable)
    }

    private fun entry(
        packageName: String,
        title: String = packageName,
        isFeatured: Boolean = true,
        release: PluginIndexRelease? = null,
        supportedAbis: List<String>? = null,
        source: PluginIndexSource = PluginIndexSource.OFFICIAL,
    ) = PluginIndexEntry(
        packageName = packageName,
        title = title,
        isFeatured = isFeatured,
        releases = listOfNotNull(release),
        supportedAbis = supportedAbis,
        source = source,
    )

    private fun release(apkUrl: String, sizeBytes: Long? = null, alignment: Long? = null) = PluginIndexRelease(
        versionName = "1.0.0",
        versionCode = 1L,
        apkUrl = apkUrl,
        apkSizeBytes = sizeBytes,
        nativePageAlignment = alignment,
    )

}
