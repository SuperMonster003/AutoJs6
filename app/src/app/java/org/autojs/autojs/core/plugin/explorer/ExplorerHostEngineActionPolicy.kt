package org.autojs.autojs.core.plugin.explorer

import org.autojs.plugin.explorer.api.ExplorerActionHostEngineIds
import org.autojs.plugin.explorer.api.ExplorerActionValues
import org.autojs.plugin.pdf.api.PdfIds

/**
 * Actions the host runs with its own code (docs/explorer/ROADMAP.md P8.2, appendix B Q52 (b), protocol v28,
 * `presentation = hostEngine`): the plugin only declares the menu entry; the host dispatches the action id to the
 * command of the same name ([ExplorerActionHostEngineIds]) and starts no plugin Activity. AutoJs4 Runtime 1.1.0 declares
 * "Run with AutoJs4" and "Run with AutoJs4 and compare" this way, which the host used to hold itself (the AutoJs4 shim
 * of T24, still used for AutoJs4 Runtime 1.0.1 and for the views without plugin actions); 3-Paper PDF 1.1.0 declares
 * "Make searchable PDF" (3-Paper PDF roadmap D67, P6.11), which the host runs with `pdf.makeSearchable` and its OCR
 * plugins. Each command is accepted only from its own package ([acceptsPackage]).
 *
 * Plain Kotlin without Android types.
 *
 * zh-CN: 由宿主用自己的代码运行的动作 (docs/explorer/ROADMAP.md P8.2, 附录 B Q52 (b), 协议 v28, `presentation = hostEngine`):
 * 插件只声明菜单项; 宿主把动作 id 分派到同名命令 ([ExplorerActionHostEngineIds]), 不启动插件 Activity. AutoJs4 Runtime 1.1.0 以此声明
 * "使用 AutoJs4 运行" 与 "使用 AutoJs4 运行并对照", 此前由宿主自己持有 (T24 的 AutoJs4 shim, 对 AutoJs4 Runtime 1.0.1 以及没有插件动作的视图仍然使用);
 * 3-Paper PDF 1.1.0 以此声明 "生成可搜索 PDF" (3-Paper PDF 路线图 D67, P6.11), 由宿主用 `pdf.makeSearchable` 与 OCR 插件执行. 每个命令只接受其所属包的声明
 * ([acceptsPackage]).
 *
 * 纯 Kotlin, 不依赖 Android 类型.
 */
internal object ExplorerHostEngineActionPolicy {

    /** The protocol version that defines the presentation. zh-CN: 定义该呈现方式的协议版本. */
    const val PROTOCOL_VERSION = 28

    /** The commands of AutoJs4 Runtime, in the order of the host's own items. zh-CN: AutoJs4 Runtime 的命令, 顺序同宿主自己的两项. */
    @JvmField
    val AUTOJS4_COMMANDS: Set<String> = linkedSetOf(ExplorerActionHostEngineIds.AUTOJS4_RUN, ExplorerActionHostEngineIds.AUTOJS4_COMPARE)

    /** The commands of the official 3-Paper PDF plugin (D67). zh-CN: 官方 3-Paper PDF 插件的命令 (D67). */
    @JvmField
    val PDF_COMMANDS: Set<String> = linkedSetOf(ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE)

    /** The host commands, by action id. zh-CN: 宿主命令, 以动作 id 表示. */
    @JvmField
    val COMMANDS: Set<String> = AUTOJS4_COMMANDS + PDF_COMMANDS

    @JvmStatic
    fun isHostEngine(descriptor: ExplorerActionDescriptor): Boolean =
        descriptor.presentation == ExplorerActionValues.PRESENTATION_HOST_ENGINE

    /**
     * Whether [descriptor] is one of the AutoJs4 commands, the only host engine actions that replace host items (the
     * shim) and that the host shows on project directories.
     * zh-CN: [descriptor] 是否为 AutoJs4 命令之一; 只有这些宿主引擎动作会替代宿主项 (shim), 并由宿主显示在项目目录上.
     */
    @JvmStatic
    fun isAutoJs4Command(descriptor: ExplorerActionDescriptor): Boolean =
        isHostEngine(descriptor) && descriptor.id in AUTOJS4_COMMANDS

    /**
     * The sort key of [descriptor] among the actions of its package: a host command takes its place in [COMMANDS]
     * ("Run with AutoJs4" before "Run with AutoJs4 and compare", as the host's own items were), any other action
     * [Int.MAX_VALUE], which leaves the order of other actions to their ids.
     * zh-CN: [descriptor] 在其所属包的动作中的排序键: 宿主命令取其在 [COMMANDS] 中的位置 ("使用 AutoJs4 运行" 在 "使用 AutoJs4 运行并对照"
     * 之前, 与宿主自己的两项相同), 其他动作为 [Int.MAX_VALUE], 因此其他动作仍按 id 排序.
     */
    @JvmStatic
    fun commandOrder(descriptor: ExplorerActionDescriptor): Int =
        COMMANDS.indexOf(descriptor.id).takeIf { it >= 0 && isHostEngine(descriptor) } ?: Int.MAX_VALUE

    /**
     * Whether a descriptor of [protocolVersion] with these properties may use the presentation: a known command,
     * declared by a v28 or later catalog as a single-target, read-only overflow action without output; the AutoJs4
     * commands on files, directories or both (`TARGET_MIXED`: its matchers select the files, the host selects the
     * directories, [appliesTo]), the PDF command on files only.
     * zh-CN: 具有这些属性的 [protocolVersion] 版本描述符能否使用该呈现方式: 已知命令, 由 v28 及以后的 catalog 声明, 单目标, 只读, 溢出菜单, 不带输出;
     * AutoJs4 命令作用于文件, 目录或两者 (`TARGET_MIXED`: 匹配条件选择文件, 宿主选择目录, [appliesTo]), PDF 命令只作用于文件.
     */
    @JvmStatic
    @Suppress("LongParameterList")
    fun allows(
        protocolVersion: Int,
        id: String,
        targetKind: Int,
        cardinality: Int,
        accessMode: Int,
        placement: Int,
        outputMode: Int,
    ): Boolean = protocolVersion >= PROTOCOL_VERSION &&
        id in COMMANDS &&
        (
            targetKind == ExplorerActionValues.TARGET_FILE ||
                id in AUTOJS4_COMMANDS && (targetKind == ExplorerActionValues.TARGET_DIRECTORY || targetKind == ExplorerActionValues.TARGET_MIXED)
            ) &&
        cardinality == ExplorerActionValues.CARDINALITY_SINGLE &&
        accessMode == ExplorerActionValues.ACCESS_READ_ONLY &&
        placement == ExplorerActionValues.PLACEMENT_OVERFLOW &&
        outputMode == ExplorerActionValues.OUTPUT_NONE

    /**
     * Whether [packageName] may declare the host command [id]: the AutoJs4 commands only from the package that provides
     * the AutoJs4 engine ([engineProviderPackage], null while AutoJs4 Runtime is not installed), the PDF command only
     * from the official 3-Paper PDF package ([PdfIds.OFFICIAL_PACKAGE]), so no other plugin can put the host's commands
     * into its own menu. An unknown id is refused.
     * zh-CN: [packageName] 能否声明宿主命令 [id]: AutoJs4 命令只接受提供 AutoJs4 引擎的包 ([engineProviderPackage], 未安装 AutoJs4 Runtime 时为 null),
     * PDF 命令只接受官方 3-Paper PDF 包 ([PdfIds.OFFICIAL_PACKAGE]), 其他插件不能把宿主命令放进自己的菜单. 未知 id 一律拒绝.
     */
    @JvmStatic
    fun acceptsPackage(id: String, packageName: String, engineProviderPackage: String?): Boolean = when (id) {
        in AUTOJS4_COMMANDS -> engineProviderPackage != null && packageName == engineProviderPackage
        in PDF_COMMANDS -> packageName == PdfIds.OFFICIAL_PACKAGE
        else -> false
    }

    /**
     * Whether a host engine action applies to a row beyond what its catalog matchers say: AutoJs4 runs `.js` and
     * `.auto` files ([autoJs4File]) and project directories ([project]: project recognition on and a `project.json`).
     * Other actions, the PDF command included (its matchers select the PDF files), always apply.
     * zh-CN: 宿主引擎动作在 catalog 匹配条件之外是否适用于该行: AutoJs4 运行 `.js` 与 `.auto` 文件 ([autoJs4File]) 以及项目目录
     * ([project]: 开启了项目识别且含 `project.json`). 其他动作 (包括由匹配条件选择 PDF 文件的 PDF 命令) 总是适用.
     */
    @JvmStatic
    fun appliesTo(descriptor: ExplorerActionDescriptor, directory: Boolean, autoJs4File: Boolean, project: Boolean): Boolean {
        if (!isAutoJs4Command(descriptor)) return true
        return if (directory) project else autoJs4File
    }

    /**
     * Whether the host's own AutoJs4 items (the shim of T24) give way to the catalog: true when [fileMenuActions], the
     * file menu actions of this view, include the AutoJs4 commands (AutoJs4 Runtime 1.1.0 or later); other host engine
     * actions (3-Paper PDF) do not count. The two sources are never shown together; views without plugin actions get
     * none and keep the shim.
     * zh-CN: 宿主自己的 AutoJs4 项 (T24 的 shim) 是否让位于 catalog: [fileMenuActions] (本视图的文件菜单动作) 含有 AutoJs4 命令
     * (AutoJs4 Runtime 1.1.0 及以后) 时为 true; 其他宿主引擎动作 (3-Paper PDF) 不算. 两个来源从不同时显示; 没有插件动作的视图得不到这些动作, 仍使用 shim.
     */
    @JvmStatic
    fun supersedesShim(fileMenuActions: List<ExplorerActionDescriptor>): Boolean = fileMenuActions.any(::isAutoJs4Command)

    /**
     * Where the AutoJs4 entries of a menu come from: none while AutoJs4 Runtime is not installed, the catalog when it
     * declares them ([supersedesShim]), else the host's shim (AutoJs4 Runtime 1.0.1).
     * zh-CN: 菜单中 AutoJs4 项的来源: 未安装 AutoJs4 Runtime 时没有; 其 catalog 声明了这些项时 ([supersedesShim]) 来自 catalog;
     * 否则来自宿主的 shim (AutoJs4 Runtime 1.0.1).
     */
    @JvmStatic
    fun autoJs4Source(installed: Boolean, fileMenuActions: List<ExplorerActionDescriptor>): AutoJs4Source = when {
        !installed -> AutoJs4Source.NONE
        supersedesShim(fileMenuActions) -> AutoJs4Source.CATALOG
        else -> AutoJs4Source.SHIM
    }

    enum class AutoJs4Source { NONE, SHIM, CATALOG }
}
