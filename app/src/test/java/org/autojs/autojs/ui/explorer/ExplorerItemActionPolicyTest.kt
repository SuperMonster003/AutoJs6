package org.autojs.autojs.ui.explorer

import android.content.ComponentName
import android.content.pm.ServiceInfo
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.allocate
import org.autojs.autojs.core.plugin.explorer.ExplorerActionDescriptor
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.util.FileUtils
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorerItemActionPolicyTest {

    @Test
    fun executableTextFilePrioritizesEditAndRunWithoutRedundantInfo() {
        val state = resolve(FileUtils.TYPE.JAVASCRIPT)

        assertNull(state.primaryAction)
        assertTrue(state.editVisible)
        assertTrue(state.runVisible)
        assertFalse(state.runAsMedia)
        assertFalse(state.installVisible)
        assertFalse(state.infoVisible)
    }

    @Test
    fun supportedAudioUsesPrimaryPlayerInsteadOfLegacyRunButton() {
        val state = resolve(FileUtils.TYPE.MP3)

        assertSame(ExplorerPrimaryAction.MEDIA_PLAY, state.primaryAction)
        assertFalse(state.editVisible)
        assertFalse(state.runVisible)
        assertFalse(state.runAsMedia)
        assertFalse(state.installVisible)
        assertTrue(state.infoVisible)
    }

    @Test
    fun playlistsKeepOnlyPlayAndEditEvenWithoutInstalledPlugins() {
        listOf(
            FileUtils.TYPE.M3U_AUDIO, FileUtils.TYPE.M3U_VIDEO, FileUtils.TYPE.M3U8_AUDIO,
            FileUtils.TYPE.M3U8_VIDEO, FileUtils.TYPE.PLS, FileUtils.TYPE.WAX, FileUtils.TYPE.WVX, FileUtils.TYPE.ASX,
        ).forEach { type ->
            val state = resolve(type)

            assertSame(ExplorerPrimaryAction.MEDIA_PLAY, state.primaryAction)
            assertTrue(state.editVisible)
            assertFalse(state.runVisible)
            assertFalse(state.runAsMedia)
            assertFalse(state.installVisible)
            assertFalse(state.infoVisible)
        }
    }

    @Test
    fun imageShowsEditBesideItsViewerInsteadOfInformation() {
        val state = resolve(FileUtils.TYPE.PNG)

        assertSame(ExplorerPrimaryAction.IMAGE_VIEW, state.primaryAction)
        assertTrue(state.editVisible)
        assertFalse(state.runVisible)
        assertFalse(state.infoVisible)
    }

    @Test
    fun imageViewerPluginStaysBehindTheHostViewButton() {
        val viewer = pluginAction(ExplorerActionValues.PRESENTATION_ACTIVITY)
        val state = resolve(FileUtils.TYPE.PNG, viewer)

        assertSame(ExplorerPrimaryAction.IMAGE_VIEW, state.primaryAction)
        assertSame(viewer, state.pluginPrimaryAction)
        assertTrue(state.editVisible)
        assertFalse(state.infoVisible)
    }

    @Test
    fun packageInspectorPluginGetsNoRowButtonAndLeavesInstallAndInformation() {
        listOf(
            FileUtils.TYPE.APK, FileUtils.TYPE.APKS, FileUtils.TYPE.APKM,
            FileUtils.TYPE.APKZ, FileUtils.TYPE.XAPK, FileUtils.TYPE.AAB,
        ).forEach { type ->
            val state = resolve(type, pluginAction(ExplorerActionValues.PRESENTATION_ACTIVITY))

            assertNull(type.name, state.primaryAction)
            assertNull(type.name, state.pluginPrimaryAction)
            assertTrue(type.name, state.installVisible)
            assertTrue(type.name, state.infoVisible)
        }
    }

    @Test
    fun pluginActionWithoutAHostIconGetsNoRowButton() {
        val state = resolve(FileUtils.TYPE.DEX, pluginAction(ExplorerActionValues.PRESENTATION_ACTIVITY))

        assertNull(state.primaryAction)
        assertNull(state.pluginPrimaryAction)
        assertFalse(state.infoVisible)
    }

    @Test
    fun archiveTheHostBrowsesKeepsItsViewButtonAndInformation() {
        val browser = pluginAction(ExplorerActionValues.PRESENTATION_HOST_EXPLORER)
        val state = resolve(FileUtils.TYPE.ZIP, browser)

        assertNull(state.primaryAction)
        assertSame(browser, state.pluginPrimaryAction)
        assertTrue(state.infoVisible)
    }

    @Test
    fun packagesImagesAndAudioOrVideoShowInformationOnClickOnTheMainFilePage() {
        listOf(
            FileUtils.TYPE.APK, FileUtils.TYPE.XAPK, FileUtils.TYPE.AAB,
            FileUtils.TYPE.PNG, FileUtils.TYPE.MP3, FileUtils.TYPE.MP4,
        ).forEach { type ->
            assertTrue(type.name, opensInformation(type, ExplorerSurface.MAIN_FILES))
            assertFalse(type.name, opensInformation(type, ExplorerSurface.UNSPECIFIED))
        }
    }

    @Test
    fun otherFilesKeepTheirClick() {
        listOf(
            FileUtils.TYPE.JAVASCRIPT, FileUtils.TYPE.PDF, FileUtils.TYPE.ZIP, FileUtils.TYPE.DEX,
            FileUtils.TYPE.M3U_AUDIO, FileUtils.TYPE.M3U8_VIDEO, FileUtils.TYPE.PLS,
        ).forEach { type ->
            assertFalse(type.name, opensInformation(type, ExplorerSurface.MAIN_FILES))
        }
    }

    private fun opensInformation(type: FileUtils.TYPE, surface: ExplorerSurface) =
        ExplorerItemActionPolicy.opensInformationOnClick(TestExplorerItem("/workspace/item.${type.typeName}", type), surface)

    private fun resolve(type: FileUtils.TYPE, pluginPrimaryAction: ResolvedExplorerAction? = null) =
        ExplorerItemActionPolicy.resolve(
            item = TestExplorerItem("/workspace/item.${type.typeName}", type),
            pluginPrimaryAction = pluginPrimaryAction,
        )

    private fun pluginAction(presentation: Int) = ResolvedExplorerAction(
        packageName = "test.plugin",
        component = allocate(ComponentName::class.java),
        actionLabel = "Action",
        menuTitle = "Action",
        descriptor = ExplorerActionDescriptor(
            protocolVersion = 22,
            id = "action",
            labelResourceName = null,
            labelFallback = "Action",
            activityClassName = "test.plugin.ActionActivity",
            priority = 0,
            targetKind = ExplorerActionValues.TARGET_FILE,
            cardinality = ExplorerActionValues.CARDINALITY_SINGLE,
            accessMode = ExplorerActionValues.ACCESS_READ_ONLY,
            placement = ExplorerActionValues.PLACEMENT_PRIMARY,
            presentation = presentation,
            mimeTypes = emptySet(),
            extensions = emptySet(),
            fileNameSuffixes = emptySet(),
            probeForActionId = null,
            outputMode = ExplorerActionValues.OUTPUT_NONE,
            outputMimeTypes = emptySet(),
            outputNameSuffix = null,
            maxOutputBytes = null,
            readSiblings = false,
            playbackProgress = false,
            relatedFileSuffixes = emptySet(),
        ),
        pluginTarget = AidlPluginHost.Discovered(allocate(ServiceInfo::class.java), pluginInfo = null, error = null),
    )
}
