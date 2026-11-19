package org.autojs.autojs.core.companion

import org.autojs.autojs.core.companion.CompanionPermissionCollector.Row
import org.autojs.autojs.ui.wizard.permission.PermissionWizardEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The permission profile of a companion pack (ROADMAP P2.2, D14): the 13 entries of the permission wizard are valid
 * ids of the format, the granted ones are ticked at first, the choice becomes `permissions` in wizard order, nothing
 * chosen means no profile, and the rows this device does not show come last.
 * zh-CN: 伴生包的权限配置 (ROADMAP P2.2, D14): 权限向导的 13 个条目都是格式允许的 id, 初始勾选已授予的, 选择按向导顺序转为 `permissions`,
 * 什么都不选即不带权限配置, 本机不显示的行排在最后.
 */
class CompanionPermissionCollectorTest {

    private val ids = PermissionWizardEntry.entries.map { it.id }

    private fun rows(granted: Set<String>, hidden: Set<String> = emptySet()) = ids.map { Row(it, it !in hidden, it in granted) }

    @Test
    fun theThirteenEntriesOfTheWizardAreIdsOfTheFormat() {
        assertEquals(13, ids.size)
        assertEquals(ids, ids.distinct())
        ids.forEach { assertTrue(it, CompanionPack.isPermissionId(it)) }
    }

    @Test
    fun theGrantedEntriesAreTickedAtFirstInWizardOrder() {
        val rows = rows(setOf("display_over_other_apps", "post_notifications", "all_files_access", "xiaomi_background_popup"), hidden = setOf("xiaomi_background_popup"))
        assertEquals(listOf("post_notifications", "all_files_access", "display_over_other_apps"), CompanionPermissionCollector.preselect(rows))
        assertEquals(emptyList<String>(), CompanionPermissionCollector.preselect(rows(emptySet())))
    }

    @Test
    fun theChoiceBecomesThePermissionsOfTheManifestInWizardOrder() {
        val rows = rows(emptySet())
        val permissions = CompanionPermissionCollector.toManifest(rows, listOf("shizuku", "post_notifications", "unknown_id", "Bad-Id"), accessibility = true)
        assertEquals(CompanionPackManifest.Permissions(listOf("post_notifications", "shizuku"), true), permissions)
        assertEquals(CompanionPackManifest.Permissions(emptyList(), true), CompanionPermissionCollector.toManifest(rows, emptyList(), accessibility = true))
        assertEquals(CompanionPackManifest.Permissions(listOf("usage_stats"), false), CompanionPermissionCollector.toManifest(rows, setOf("usage_stats"), accessibility = false))
        assertNull(CompanionPermissionCollector.toManifest(rows, emptyList(), accessibility = false))
        assertNull(CompanionPermissionCollector.toManifest(rows, listOf("unknown_id"), accessibility = false))
    }

    @Test
    fun aHiddenEntryCanStillBeChosenForAnotherDevice() {
        val rows = rows(emptySet(), hidden = setOf("vivo_background_popup", "local_network"))
        assertEquals(CompanionPackManifest.Permissions(listOf("vivo_background_popup")), CompanionPermissionCollector.toManifest(rows, listOf("vivo_background_popup"), false))
        val order = CompanionPermissionCollector.displayOrder(rows).map { it.id }
        assertEquals(ids - setOf("vivo_background_popup", "local_network") + listOf("local_network", "vivo_background_popup"), order)
    }

    @Test
    fun togglingKeepsWizardOrder() {
        val rows = rows(emptySet())
        var chosen = emptyList<String>()
        chosen = CompanionPermissionCollector.toggled(rows, chosen, "shizuku")
        chosen = CompanionPermissionCollector.toggled(rows, chosen, "post_notifications")
        assertEquals(listOf("post_notifications", "shizuku"), chosen)
        assertEquals(listOf("post_notifications"), CompanionPermissionCollector.toggled(rows, chosen, "shizuku"))
    }

    @Test
    fun theProfileOfAllEntriesIsValidInAManifest() {
        val permissions = CompanionPermissionCollector.toManifest(rows(ids.toSet()), ids, accessibility = true)!!
        CompanionPackManifest(
            CompanionPackTestKit.TIME, "", CompanionPackManifest.Host(CompanionPackTestKit.HOST, 6641, "6.8.1"),
            CompanionPackManifest.Device("m", 35, listOf("x86_64")), emptyList(), permissions = permissions,
        ).validate()
        assertEquals(ids, permissions.entries)
    }
}
