package org.autojs.autojs.core.plugin.center

import android.content.Context
import org.autojs.autojs6.R

/**
 * Turns index fetch issues into text that names every host tried, with the exception type or HTTP status and a
 * short hint, instead of a bare "unavailable" (feedback-680 P1.1).
 *
 * zh-CN: 把索引获取问题转成列出每个已尝试域名的文字, 附带异常类型或 HTTP 状态与简短提示, 取代笼统的 "不可用" (feedback-680 P1.1).
 */
object PluginIndexFetchIssueText {

    /**
     * One line per failed request: "- raw.githubusercontent.com: UnknownHostException, <hint>". With several
     * sources, each block starts with the source label.
     *
     * zh-CN: 每个失败的请求一行. 有多个源时, 每段以源名称开头.
     */
    fun hostLines(context: Context, issues: List<PluginIndexFetchIssue>): String {
        val labelled = issues.size > 1
        return issues.joinToString("\n") { issue ->
            val lines = issue.attempts.ifEmpty { null }?.joinToString("\n") { attempt -> "- " + attemptLine(context, attempt) }
                ?: "- ${issue.message}"
            if (labelled) sourceLabel(context, issue.source) + ":\n" + lines else lines
        }
    }

    fun attemptLine(context: Context, attempt: PluginIndexFetchAttempt): String {
        val hint = hint(context, attempt.kind)
        return "${attempt.host}: ${attempt.reason}" + (hint?.let { ", $it" } ?: "")
    }

    fun hint(context: Context, kind: NetworkFailureKind): String? = when (kind) {
        NetworkFailureKind.DNS -> context.getString(R.string.text_network_failure_kind_dns)
        NetworkFailureKind.TIMEOUT -> context.getString(R.string.text_network_failure_kind_timeout)
        NetworkFailureKind.TLS -> context.getString(R.string.text_network_failure_kind_tls)
        NetworkFailureKind.CONNECTION -> context.getString(R.string.text_network_failure_kind_connection)
        NetworkFailureKind.CONTENT -> context.getString(R.string.text_network_failure_kind_content)
        NetworkFailureKind.HTTP, NetworkFailureKind.OTHER -> null
    }

    fun sourceLabel(context: Context, source: PluginIndexSource): String = when (source) {
        PluginIndexSource.OFFICIAL -> context.getString(R.string.text_plugin_official)
        PluginIndexSource.THIRD_PARTY -> context.getString(R.string.text_plugin_third_party)
    }
}
