package org.autojs.autojs.core.plugin.explorer

import org.autojs.plugin.explorer.api.ExplorerActionCatalogKeys
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/explorer/ROADMAP.md P7.5 (D21 / T24, protocol v27): the first-level menu of a plugin, from a new catalog that
 * declares `menuGroupLabel` and from an old one that does not.
 *
 * zh-CN: ROADMAP P7.5 (D21 / T24, 协议 v27): 插件的一级菜单, 分别来自声明了 `menuGroupLabel` 的新 catalog 与未声明的旧 catalog.
 */
class ExplorerActionMenuGroupPolicyTest {

    private fun descriptor(protocolVersion: Int, placement: Int, presentation: Int? = null) =
        ExplorerActionCatalogPolicy.normalizeDescriptor(
            protocolVersion = protocolVersion,
            packageName = "org.example.zip",
            id = "add",
            labelResourceName = null,
            labelFallback = "Add to archive",
            activityClassName = ".AddActivity",
            priority = 0,
            targetKind = ExplorerActionValues.TARGET_FILE,
            cardinality = ExplorerActionValues.CARDINALITY_SINGLE,
            accessMode = ExplorerActionValues.ACCESS_READ_ONLY,
            placement = placement,
            presentation = presentation,
            mimeTypes = listOf("text/*"),
            extensions = emptyList(),
        )!!

    @Test
    fun theProtocolDefinesTheKeys() {
        // v27 defines the keys; later versions keep them (v28 adds the host engine presentation, P8.2).
        // zh-CN: v27 定义这两个键; 之后的版本保留它们 (v28 增加宿主引擎呈现方式, P8.2).
        assertEquals(27, ExplorerActionMenuGroupPolicy.PROTOCOL_VERSION)
        assertTrue(ExplorerActionProtocol.VERSION >= ExplorerActionMenuGroupPolicy.PROTOCOL_VERSION)
        assertEquals("menuGroupLabelResourceName", ExplorerActionCatalogKeys.MENU_GROUP_LABEL_RESOURCE_NAME)
        assertEquals("menuGroupLabelFallback", ExplorerActionCatalogKeys.MENU_GROUP_LABEL_FALLBACK)
    }

    @Test
    fun aNewCatalogNamesItsMenu() {
        val label = ExplorerActionMenuGroupPolicy.label(" menu_group_archive ", " Archive\n")
        assertEquals(ExplorerActionMenuGroupPolicy.Label("menu_group_archive", "Archive"), label)
        // The resource as the plugin resolves it wins over the plugin name.
        // zh-CN: 插件解析出的资源优先于插件名.
        assertEquals("Compress", ExplorerActionMenuGroupPolicy.title("Compress", "3-Stack Archive", "org.example.zip"))
        assertFalse(ExplorerActionMenuGroupPolicy.isLabelMissing(27, listOf(descriptor(27, ExplorerActionValues.PLACEMENT_OVERFLOW)), label))
        // Only one part is enough; an invalid resource name or a blank fallback is no label.
        // zh-CN: 只给一部分也可以; 无效的资源名或空白的备用文本不算菜单名.
        assertEquals(ExplorerActionMenuGroupPolicy.Label(null, "Archive"), ExplorerActionMenuGroupPolicy.label("Bad Name", "Archive"))
        assertNull(ExplorerActionMenuGroupPolicy.label("Bad Name", " \u0000 "))
    }

    @Test
    fun anOldCatalogGetsAMenuNamedAfterThePlugin() {
        assertNull(ExplorerActionMenuGroupPolicy.label(null, null))
        assertEquals("3-Stack Archive", ExplorerActionMenuGroupPolicy.title(null, "3-Stack Archive", "org.example.zip"))
        assertEquals("org.example.zip", ExplorerActionMenuGroupPolicy.title(" ", null, "org.example.zip"))
        // Before v27 the omission is no fault; a v27 catalog with file menu actions must declare the label.
        // zh-CN: v27 之前缺少不算错误; 有文件菜单动作的 v27 catalog 必须声明菜单名.
        assertFalse(ExplorerActionMenuGroupPolicy.isLabelMissing(26, listOf(descriptor(26, ExplorerActionValues.PLACEMENT_OVERFLOW)), null))
        assertTrue(ExplorerActionMenuGroupPolicy.isLabelMissing(27, listOf(descriptor(27, ExplorerActionValues.PLACEMENT_OVERFLOW)), null))
        assertFalse(ExplorerActionMenuGroupPolicy.isLabelMissing(27, emptyList(), null))
    }

    @Test
    fun fileMenuActionsAreOverflowAndHostArchiveActions() {
        assertTrue(ExplorerActionMenuGroupPolicy.isFileMenuAction(descriptor(27, ExplorerActionValues.PLACEMENT_OVERFLOW)))
        assertFalse(ExplorerActionMenuGroupPolicy.isFileMenuAction(descriptor(27, ExplorerActionValues.PLACEMENT_PRIMARY)))
        assertTrue(
            ExplorerActionMenuGroupPolicy.isFileMenuAction(
                descriptor(27, ExplorerActionValues.PLACEMENT_PRIMARY, ExplorerActionValues.PRESENTATION_HOST_EXPLORER),
            ),
        )
    }
}
