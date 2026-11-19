package org.autojs.autojs.apkbuilder.template

import org.autojs.autojs.apkbuilder.template.RemoteBuildResultNotices.Notice
import org.junit.Assert.assertEquals
import org.junit.Test

class RemoteBuildResultNoticesTest {

    /** The warnings exactly as RemoteApkLightweightBuilder of the APK Builder Template plugin 1.3.0 (3650174) writes them. */
    private val lightweight = "Remote APK build currently uses a lightweight plugin-side builder."
    private val addonMissing = "Runtime DEX Compilation is selected, but this Runtime Kit has no dex-compiler add-on; " +
            "the template is packaged as it is."
    private val ignoredLocales = "Project locales not provided by the template were ignored: de, pt-BR"

    @Test
    fun recognizesTheIgnoredLocalesAndTheMissingAddOn() {
        assertEquals(
            listOf(Notice.DexCompilerAddonMissing, Notice.IgnoredLocales(listOf("de", "pt-BR"))),
            RemoteBuildResultNotices.parse(listOf(lightweight, addonMissing, ignoredLocales)),
        )
    }

    @Test
    fun leavesOutTheLightweightLineAndHostCompatibilityWarnings() {
        assertEquals(
            emptyList<Notice>(),
            RemoteBuildResultNotices.parse(
                listOf(
                    lightweight,
                    "Host versionName mismatch: plugin=6.8.0, host=6.8.1",
                    "Plugin was not built for this AutoJs6 host version.",
                ),
            ),
        )
    }

    @Test
    fun listsEachNoticeOnceAndSkipsAnEmptyLocaleList() {
        assertEquals(
            listOf(Notice.DexCompilerAddonMissing),
            RemoteBuildResultNotices.parse(
                listOf(addonMissing, addonMissing, RemoteBuildResultNotices.IGNORED_LOCALES_PREFIX + " , "),
            ),
        )
    }
}
