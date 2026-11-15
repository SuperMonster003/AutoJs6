package org.autojs.autojs.core.companion

/**
 * The permission profile of a companion pack (ROADMAP P2.2, D14): the entries of the permission wizard (13 of them,
 * `PermissionWizardEntry` in drawer order) and whether the accessibility service is on. The export lists every entry,
 * the ones this device shows first, and ticks the ones granted here ([preselect]); the user adds or removes entries,
 * and [toManifest] turns the choice into the `permissions` of the manifest, in wizard order. Pure (R9); the rows come
 * from `CompanionExportSources.permissionRows` on the device.
 *
 * zh-CN: 伴生包的权限配置 (ROADMAP P2.2, D14): 权限向导的条目 (共 13 项, 按抽屉顺序的 `PermissionWizardEntry`) 与无障碍服务是否开启. 导出列出
 * 全部条目, 本机显示的在前, 并预选本机已授予的 ([preselect]); 用户可以增减, [toManifest] 把选择按向导顺序转为清单的 `permissions`. 纯 JVM
 * (R9); 设备上的行来自 `CompanionExportSources.permissionRows`.
 */
object CompanionPermissionCollector {

    /**
     * One entry of the permission wizard on this device: [visible] when the drawer shows it here (some are
     * ROM-specific), [granted] when it is granted now.
     * zh-CN: 本机上权限向导的一个条目: 抽屉在本机显示该项时 [visible] 为 true (部分条目只在特定 ROM 上显示), 当前已授予时 [granted] 为 true.
     */
    data class Row(val id: String, val visible: Boolean, val granted: Boolean)

    /** The rows in display order: the visible ones first, each group in wizard order. zh-CN: 显示顺序: 本机显示的在前, 各组内按向导顺序. */
    @JvmStatic
    fun displayOrder(rows: List<Row>): List<Row> = rows.filter { it.visible } + rows.filterNot { it.visible }

    /**
     * The ids ticked at first (D14): the granted entries, in wizard order. A hidden entry is never granted here.
     * zh-CN: 初始勾选的 id (D14): 已授予的条目, 按向导顺序. 本机不显示的条目不会被视为已授予.
     */
    @JvmStatic
    fun preselect(rows: List<Row>): List<String> = rows.filter { it.visible && it.granted }.map { it.id }

    /**
     * The `permissions` of the manifest for the [chosen] ids and the [accessibility] switch, the entries in the order
     * of [rows] (wizard order); ids that are not entries of [rows] or not valid ids are dropped. Null when nothing is
     * chosen: the pack then has no permission profile.
     * zh-CN: 由所选 id [chosen] 与无障碍开关 [accessibility] 得出清单的 `permissions`, 条目按 [rows] 的顺序 (向导顺序); 不属于 [rows] 或不合法的
     * id 略去. 什么都没选时为 null, 即伴生包不带权限配置.
     */
    @JvmStatic
    fun toManifest(rows: List<Row>, chosen: Collection<String>, accessibility: Boolean): CompanionPackManifest.Permissions? {
        val wanted = chosen.toSet()
        val entries = rows.map { it.id }.distinct().filter { it in wanted && CompanionPack.isPermissionId(it) }
        return if (entries.isEmpty() && !accessibility) null else CompanionPackManifest.Permissions(entries, accessibility)
    }

    /**
     * [chosen] with [id] ticked or unticked, kept in the order of [rows].
     * zh-CN: 勾选或取消勾选 [id] 之后的 [chosen], 保持 [rows] 的顺序.
     */
    @JvmStatic
    fun toggled(rows: List<Row>, chosen: List<String>, id: String): List<String> {
        val next = if (id in chosen) chosen - id else chosen + id
        return rows.map { it.id }.filter { it in next }
    }
}
