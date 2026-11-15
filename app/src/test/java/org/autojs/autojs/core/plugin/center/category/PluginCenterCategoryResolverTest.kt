package org.autojs.autojs.core.plugin.center.category

import org.autojs.autojs.core.plugin.center.PluginCenterItem
import org.autojs.autojs.core.plugin.center.PluginIndexSource
import org.autojs.autojs.core.plugin.center.PluginMechanism
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCatalog
import org.autojs.autojs.core.plugin.center.wizard.PluginInstallWizardCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PluginCenterCategoryResolverTest {

    @Test
    fun anOfficialRowTakesTheCategoryOfTheCatalog() {
        assertEquals(PluginInstallWizardCategory.IMAGE, categoryOf(OFFICIAL_PREFIX + "opencv", PluginIndexSource.OFFICIAL))
        assertEquals(PluginInstallWizardCategory.TOOLS, categoryOf(OFFICIAL_PREFIX + "mcp.server", PluginIndexSource.OFFICIAL))
        assertEquals(PluginInstallWizardCategory.APK_BUILDER, categoryOf("org.autojs.plugin.apkbuilder.template", PluginIndexSource.OFFICIAL))
        // An installed plugin that the index does not list yet counts as official (the list default), so the catalog still decides.
        // zh-CN: 索引尚未收录的已安装插件按官方处理 (列表的默认值), 因此仍由目录决定.
        assertEquals(PluginInstallWizardCategory.RUNTIME, categoryOf(item(OFFICIAL_PREFIX + "nodejs")))
    }

    @Test
    fun theThreeFeaturedPluginsAddedToTheCatalogAreAScriptRuntimeAndScriptLibraries() {
        // Q31 B: the two libraries form "Script libraries", AutoJs4 Runtime stays a script runtime.
        // zh-CN: Q31 B: 两个库插件组成 "脚本库", AutoJs4 Runtime 仍为脚本运行时.
        assertEquals(PluginInstallWizardCategory.RUNTIME, categoryOf(OFFICIAL_PREFIX + "autojs4.runtime", PluginIndexSource.OFFICIAL))
        for (suffix in listOf("bundled.libraries", "java.libraries")) {
            assertEquals(suffix, PluginInstallWizardCategory.LIBRARY, categoryOf(OFFICIAL_PREFIX + suffix, PluginIndexSource.OFFICIAL))
        }
    }

    @Test
    fun anOfficialPluginOutsideTheCatalogIsOthers() {
        val unlisted = OFFICIAL_PREFIX + "unlisted.example"
        assertNull(PluginInstallWizardCatalog.find(unlisted))
        assertEquals(PluginInstallWizardCategory.OTHERS, categoryOf(unlisted, PluginIndexSource.OFFICIAL))
    }

    @Test
    fun aThirdPartyRowIsOthersEvenWithAPackageTheCatalogKnows() {
        assertEquals(PluginInstallWizardCategory.OTHERS, categoryOf("com.example.thirdparty.plugin", PluginIndexSource.THIRD_PARTY))
        assertEquals(PluginInstallWizardCategory.OTHERS, categoryOf(OFFICIAL_PREFIX + "opencv", PluginIndexSource.THIRD_PARTY))
    }

    @Test
    fun aLegacySdkPluginIsOthersUnlessItsIndexEntryIsAnOfficialPluginOfTheCatalog() {
        // Without an index entry, Plugin Center lists a legacy SDK plugin as third-party.
        // zh-CN: 没有索引条目时, 插件中心将旧 SDK 插件列为第三方.
        val legacy = item("org.autojs.plugin.legacy.ocr", source = PluginIndexSource.THIRD_PARTY, mechanism = PluginMechanism.SDK)
        assertEquals(PluginInstallWizardCategory.OTHERS, categoryOf(legacy))
        val legacyOfficial = item(OFFICIAL_PREFIX + "pinyin", source = PluginIndexSource.OFFICIAL, mechanism = PluginMechanism.SDK)
        assertEquals(PluginInstallWizardCategory.TEXT_CONVERSION, categoryOf(legacyOfficial))
    }

    private fun categoryOf(packageName: String, source: PluginIndexSource) = PluginCenterCategoryResolver.categoryOf(packageName, source)

    private fun categoryOf(item: PluginCenterItem) = PluginCenterCategoryResolver.categoryOf(item)

    private fun item(
        packageName: String,
        source: PluginIndexSource = PluginIndexSource.OFFICIAL,
        mechanism: PluginMechanism = PluginMechanism.AIDL,
    ) = PluginCenterItem(
        title = packageName, packageName = packageName, versionName = "1.0", isInstalled = true,
        source = source, mechanism = mechanism,
    )

    private companion object {
        const val OFFICIAL_PREFIX = "io.github.supermonster003.autojs6.plugin."
    }

}
