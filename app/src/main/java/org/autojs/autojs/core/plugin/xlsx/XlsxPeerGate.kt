package org.autojs.autojs.core.plugin.xlsx

import org.autojs.plugin.xlsx.api.XlsxContract
import org.autojs.plugin.xlsx.api.XlsxErrorCodes
import org.autojs.plugin.xlsx.api.XlsxIds
import org.autojs.plugin.xlsx.api.XlsxOps

/**
 * What one host call needs from the plugin beyond contract version 1 (3-Tally Sheet roadmap P11.1, D243): the contract 2
 * operation [op] (on a writer when [onWriter]), the formats it reads ([reads]) and writes ([writes]), and whether an ods
 * file of it carries a password ([encrypted]). [method] is the script method named in the refusal.
 * zh-CN: 一次宿主调用对插件在契约版本 1 之外的要求 (3-Tally Sheet 路线图 P11.1, D243): 契约 2 的操作 [op] (在写入器上时 [onWriter]), 读取的格式 [reads] 与
 * 写出的格式 [writes], 以及其中的 ods 文件是否带密码 ([encrypted]). [method] 是拒绝消息中写出的脚本方法.
 */
data class XlsxNeeds(
    val method: String,
    val op: String? = null,
    val onWriter: Boolean = false,
    val reads: Set<String> = emptySet(),
    val writes: Set<String> = emptySet(),
    val encrypted: Boolean = false,
) {

    val isEmpty: Boolean get() = op == null && reads.isEmpty() && writes.isEmpty()

    /** These needs together with [other] (the method of this one). zh-CN: 本需求与 [other] 的合并 (方法名取本需求的). */
    operator fun plus(other: XlsxNeeds): XlsxNeeds = XlsxNeeds(
        method = method.ifEmpty { other.method },
        op = op ?: other.op,
        onWriter = onWriter || other.onWriter,
        reads = reads + other.reads,
        writes = writes + other.writes,
        encrypted = encrypted || other.encrypted,
    )

    companion object {

        val NONE = XlsxNeeds("")

        /** The contract 2 operation [op] of [method]. zh-CN: [method] 的契约 2 操作 [op]. */
        fun op(method: String, op: String, onWriter: Boolean = false) = XlsxNeeds(method, op = op, onWriter = onWriter)

        /**
         * The contract 2 operation of each method of [XlsxScriptCapabilities.VERSION_2_METHODS], with whether it runs on a writer
         * (the writer `addChart` needs `writerCharts`); the plan step of a render shares the version and feature of `renderImage`.
         * zh-CN: [XlsxScriptCapabilities.VERSION_2_METHODS] 中每个方法对应的契约 2 操作, 以及它是否在写入器上执行 (写入器的 `addChart` 需要 `writerCharts`);
         * 渲染的计划步骤与 `renderImage` 的版本和特性相同.
         */
        val VERSION_2_OPS: Map<String, Pair<String, Boolean>> = linkedMapOf(
            "xlsx.fill" to (XlsxOps.FILL to false),
            "xlsx.renderImage" to (XlsxOps.RENDER_IMAGE to false),
            "Sheet.addChart" to (XlsxOps.ADD_CHART to false),
            "Sheet.charts" to (XlsxOps.GET_CHARTS to false),
            "Sheet.removeChart" to (XlsxOps.REMOVE_CHART to false),
            "Sheet.updateChart" to (XlsxOps.UPDATE_CHART to false),
            "Sheet.renderImage" to (XlsxOps.RENDER_IMAGE to false),
            "Writer.addChart" to (XlsxOps.ADD_CHART to true),
        )

        /** The operation needs of the contract 2 script [method] ([VERSION_2_OPS]). zh-CN: 契约 2 脚本方法 [method] 的操作需求 ([VERSION_2_OPS]). */
        fun forMethod(method: String): XlsxNeeds {
            val (op, onWriter) = requireNotNull(VERSION_2_OPS[method]) { "$method is not a method of xlsx contract version 2" }
            return op(method, op, onWriter)
        }

        /** [method] reads [reads] and writes [writes] (null formats are left out). zh-CN: [method] 读取 [reads] 并写出 [writes] (null 格式不计). */
        fun formats(method: String, reads: Collection<String?> = emptyList(), writes: Collection<String?> = emptyList(), encrypted: Boolean = false) =
            XlsxNeeds(method, reads = reads.filterNotNull().toSet(), writes = writes.filterNotNull().toSet(), encrypted = encrypted)
    }
}

/**
 * The check of [XlsxNeeds] against the negotiated [XlsxPeer], made before any plugin call: a plugin of contract version 1
 * answers a transaction code it does not know with an empty reply, so the host never calls first and judges afterwards
 * (3-Tally Sheet roadmap D243). A refusal is `UNSUPPORTED` naming the plugin version that brings the feature
 * ([XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME]).
 * zh-CN: 在任何插件调用之前, 以协商得到的 [XlsxPeer] 检查 [XlsxNeeds]: 契约版本 1 的插件对不认识的事务码返回空回复, 因此宿主绝不先调用再判断 (3-Tally Sheet
 * 路线图 D243). 拒绝时报 `UNSUPPORTED`, 并写明带来该功能的插件版本 ([XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME]).
 */
object XlsxPeerGate {

    /** The contract version that brings ods (roadmap D234). zh-CN: 带来 ods 的契约版本 (路线图 D234). */
    const val ODS_CONTRACT_VERSION = 2

    private const val PLUGIN = "3-Tally Sheet"

    /** The refusal message for [needs] with [peer], null when the plugin can serve it. zh-CN: [peer] 无法满足 [needs] 时的拒绝消息, 能满足时为 null. */
    fun refusal(peer: XlsxPeer, needs: XlsxNeeds): String? {
        needs.op?.let { op ->
            val required = XlsxOps.contractVersionOf(op)
            if (required > peer.contractVersion) return versionMessage(needs.method, required, peer)
            val feature = XlsxOps.featureOf(op, needs.onWriter)
            if (feature != null && !peer.supports(feature)) return featureMessage(needs.method, feature)
        }
        val ods = XlsxContract.FORMAT_ODS
        val readsOds = ods in needs.reads
        val writesOds = ods in needs.writes
        if (!readsOds && !writesOds) return null
        val subject = "${needs.method} with an ods file"
        if (peer.contractVersion < ODS_CONTRACT_VERSION) return versionMessage(subject, ODS_CONTRACT_VERSION, peer)
        if (readsOds && ods !in peer.formatsRead) return "$subject needs $PLUGIN ${XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME} or later; the installed plugin does not read ods"
        if (writesOds && ods !in peer.formatsWrite) return "$subject needs $PLUGIN ${XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME} or later; the installed plugin does not write ods"
        if (needs.encrypted && !peer.supports(XlsxContract.FEATURE_ODS_ENCRYPTION)) return featureMessage("${needs.method} with a password-protected ods file", XlsxContract.FEATURE_ODS_ENCRYPTION)
        return null
    }

    /** Throws `UNSUPPORTED` when [peer] cannot serve [needs]. zh-CN: [peer] 无法满足 [needs] 时抛出 `UNSUPPORTED`. */
    fun check(peer: XlsxPeer, needs: XlsxNeeds) {
        if (needs.isEmpty) return
        refusal(peer, needs)?.let { throw XlsxErrorMapper.failure(XlsxErrorCodes.UNSUPPORTED, it) }
    }

    /** Whether [peer] reads [format] (ods needs contract version 2 and the format listed). zh-CN: [peer] 是否读取 [format] (ods 需要契约版本 2 且列出该格式). */
    fun reads(peer: XlsxPeer, format: String): Boolean = refusal(peer, XlsxNeeds.formats("read", reads = listOf(format))) == null

    private fun versionMessage(subject: String, required: Int, peer: XlsxPeer): String =
        "$subject needs $PLUGIN ${XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME} or later (xlsx contract version $required); the installed plugin speaks contract version ${peer.contractVersion}"

    private fun featureMessage(subject: String, feature: String): String =
        "$subject needs $PLUGIN ${XlsxIds.CONTRACT_2_PLUGIN_VERSION_NAME} or later; the installed plugin does not report the '$feature' feature"
}
