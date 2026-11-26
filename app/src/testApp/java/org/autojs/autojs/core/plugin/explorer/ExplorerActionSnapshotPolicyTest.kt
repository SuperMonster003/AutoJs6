package org.autojs.autojs.core.plugin.explorer

import android.content.ComponentName
import android.content.pm.ServiceInfo
import org.autojs.autojs.core.plugin.AidlPluginHost
import org.autojs.autojs.core.plugin.allocate
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The file manager action snapshot after a language change (3-Paper PDF Q328 (a)): the refresh fingerprint carries the
 * language, so the titles are resolved again; an action held from a menu built before the refresh (other titles, another
 * discovery handle) still names the same action of the new snapshot, while another package, component, id or a change
 * of behavior makes it outdated.
 * zh-CN: 语言变化后的文件管理器动作快照 (3-Paper PDF Q328 (a)): 刷新指纹包含语言, 因此会重新解析标题; 按刷新之前建立的菜单持有的动作
 * (标题不同, 发现句柄不同) 仍对应新快照中的同一个动作, 而包名, 组件, id 不同或行为变化时判为过期.
 */
class ExplorerActionSnapshotPolicyTest {

    private val component = allocate(ComponentName::class.java)

    private fun stamp(versionCode: Long = 1, enabled: Boolean = true) = ExplorerActionRefreshStamp(
        packageName = PACKAGE,
        serviceName = "$PACKAGE.ExplorerActionService",
        versionCode = versionCode,
        lastUpdateTime = 1_000L,
        enabled = enabled,
        authorized = true,
    )

    @Test
    fun aLanguageChangeAloneRebuildsTheSnapshot() {
        val english = ExplorerActionRefreshKey("en", listOf(stamp()))
        assertTrue(ExplorerActionSnapshotPolicy.needsRefresh(english, ExplorerActionRefreshKey("zh-Hans", listOf(stamp()))))
        assertTrue(ExplorerActionSnapshotPolicy.needsRefresh(english, ExplorerActionRefreshKey("ar", listOf(stamp()))))
        assertFalse(ExplorerActionSnapshotPolicy.needsRefresh(english, ExplorerActionRefreshKey("en", listOf(stamp()))))
    }

    @Test
    fun aServiceChangeAFirstRefreshAndAnUnreadableKeyRebuildTheSnapshot() {
        val key = ExplorerActionRefreshKey("en", listOf(stamp()))
        assertTrue(ExplorerActionSnapshotPolicy.needsRefresh(key, ExplorerActionRefreshKey("en", listOf(stamp(versionCode = 2)))))
        assertTrue(ExplorerActionSnapshotPolicy.needsRefresh(key, ExplorerActionRefreshKey("en", listOf(stamp(enabled = false)))))
        assertTrue(ExplorerActionSnapshotPolicy.needsRefresh(key, ExplorerActionRefreshKey("en", emptyList())))
        assertTrue(ExplorerActionSnapshotPolicy.needsRefresh(null, key))
        assertTrue(ExplorerActionSnapshotPolicy.needsRefresh(key, null))
    }

    @Test
    fun anActionWithOtherTitlesAndAnotherDiscoveryHandleIsTheSameAction() {
        val held = action(title = "Compress PDF", group = "3-Paper PDF")
        val current = action(title = "压缩 PDF", group = "3-Paper PDF (zh)", labelFallback = "压缩 PDF")
        assertTrue(ExplorerActionSnapshotPolicy.isSameAction(held, current))
        assertSame(current, ExplorerActionSnapshotPolicy.currentOf(held, listOf(action(id = "split"), current)))
    }

    @Test
    fun anotherPackageIdOrComponentIsOutdated() {
        val held = action()
        assertFalse(ExplorerActionSnapshotPolicy.isSameAction(held, action(packageName = "other.plugin")))
        assertFalse(ExplorerActionSnapshotPolicy.isSameAction(held, action(id = "split")))
        // Another activity class is another component (and another descriptor).
        // zh-CN: 另一个 Activity 类即另一个组件 (描述符也不同).
        assertFalse(ExplorerActionSnapshotPolicy.isSameAction(held, action(activityClassName = "$PACKAGE.OtherActivity")))
        assertNull(ExplorerActionSnapshotPolicy.currentOf(held, listOf(action(id = "split"))))
        assertNull(ExplorerActionSnapshotPolicy.currentOf(held, emptyList()))
    }

    @Test
    fun aChangeOfBehaviorIsOutdated() {
        val held = action()
        assertFalse(ExplorerActionSnapshotPolicy.isSameAction(held, action(presentation = ExplorerActionValues.PRESENTATION_HOST_EXPLORER)))
        assertFalse(ExplorerActionSnapshotPolicy.isSameAction(held, action(mimeTypes = setOf("application/pdf", "image/png"))))
        assertFalse(ExplorerActionSnapshotPolicy.isSameAction(held, action(protocolVersion = 27)))
        assertFalse(ExplorerActionSnapshotPolicy.isSameAction(held, action(outputMode = ExplorerActionValues.OUTPUT_CREATE_SIBLING)))
    }

    private fun action(
        packageName: String = PACKAGE,
        id: String = "compress",
        title: String = "Compress PDF",
        group: String = "3-Paper PDF",
        labelFallback: String = "Compress PDF",
        activityClassName: String = "$PACKAGE.PdfToolActivity",
        presentation: Int = ExplorerActionValues.PRESENTATION_ACTIVITY,
        mimeTypes: Set<String> = setOf("application/pdf"),
        protocolVersion: Int = 28,
        outputMode: Int = ExplorerActionValues.OUTPUT_NONE,
    ) = ResolvedExplorerAction(
        packageName = packageName,
        component = component,
        actionLabel = title,
        menuTitle = title,
        descriptor = ExplorerActionDescriptor(
            protocolVersion = protocolVersion,
            id = id,
            labelResourceName = "explorer_action_$id",
            labelFallback = labelFallback,
            activityClassName = activityClassName,
            priority = 0,
            targetKind = ExplorerActionValues.TARGET_FILE,
            cardinality = ExplorerActionValues.CARDINALITY_SINGLE,
            accessMode = ExplorerActionValues.ACCESS_READ_ONLY,
            placement = ExplorerActionValues.PLACEMENT_OVERFLOW,
            presentation = presentation,
            mimeTypes = mimeTypes,
            extensions = setOf("pdf"),
            fileNameSuffixes = emptySet(),
            probeForActionId = null,
            outputMode = outputMode,
            outputMimeTypes = emptySet(),
            outputNameSuffix = null,
            maxOutputBytes = null,
            readSiblings = false,
            playbackProgress = false,
            relatedFileSuffixes = emptySet(),
        ),
        // A new discovery handle for every action, as after every refresh. zh-CN: 每个动作都有新的发现句柄, 与每次刷新之后相同.
        pluginTarget = AidlPluginHost.Discovered(allocate(ServiceInfo::class.java), null, null),
        pluginTitle = group,
        menuGroupTitle = group,
    )

    private companion object {
        const val PACKAGE = "io.github.supermonster003.autojs6.plugin.three.paper.pdf"
    }
}
