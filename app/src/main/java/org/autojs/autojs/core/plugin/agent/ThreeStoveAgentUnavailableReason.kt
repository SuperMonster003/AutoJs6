package org.autojs.autojs.core.plugin.agent

import androidx.annotation.StringRes
import org.autojs.autojs6.R
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentActions
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentContract as C

/**
 * Why a connection to 3-Stove Agent could not be made (feedback-680 P3.2). Scripts read [code] as
 * `reason` next to PLUGIN_UNAVAILABLE in `ai.agent.status()`, the plugin gets it as the reply of an
 * ordered attach request, and a dropped plugin request writes [nextStep] to the global console.
 * The contract version is unchanged.
 * zh-CN: 无法连接 3-Stove Agent 的原因 (feedback-680 P3.2). 脚本在 `ai.agent.status()` 中与 PLUGIN_UNAVAILABLE 一起读到 [code] (`reason`),
 * 插件从有序连接请求的回复中读到它, 宿主丢弃插件请求时把 [nextStep] 写进全局日志. 契约版本不变.
 */
enum class ThreeStoveAgentUnavailableReason(val code: String, @StringRes val nextStep: Int) {
    NOT_INSTALLED(C.UNAVAILABLE_REASON_NOT_INSTALLED, R.string.text_three_stove_agent_unavailable_not_installed),
    NOT_TRUSTED(C.UNAVAILABLE_REASON_NOT_TRUSTED, R.string.text_three_stove_agent_unavailable_not_trusted),
    DISABLED(C.UNAVAILABLE_REASON_DISABLED, R.string.text_three_stove_agent_unavailable_disabled),
    NOT_ACTIVATED(C.UNAVAILABLE_REASON_NOT_ACTIVATED, R.string.text_three_stove_agent_unavailable_not_activated),
    INCOMPATIBLE(C.UNAVAILABLE_REASON_INCOMPATIBLE, R.string.text_three_stove_agent_unavailable_incompatible),
    /** The plugin's service could not be bound, or its process ended while linked. */
    NO_RESPONSE(C.UNAVAILABLE_REASON_NO_RESPONSE, R.string.text_three_stove_agent_unavailable_no_response),
    /** The attach request failed its identity proof or carried an invalid configuration. */
    REQUEST_DROPPED(C.UNAVAILABLE_REASON_REQUEST_DROPPED, R.string.text_three_stove_agent_unavailable_request_dropped),
    /** A requested script root is missing, outside shared storage, or a parent of the working directory (issue #589). */
    ROOTS_REJECTED(C.UNAVAILABLE_REASON_ROOTS_REJECTED, R.string.text_three_stove_agent_unavailable_roots_rejected);

    companion object {
        /** Null for states in which a connection can proceed (or is already up). */
        fun of(state: ThreeStoveAgentUiState): ThreeStoveAgentUnavailableReason? = when (state) {
            ThreeStoveAgentUiState.NOT_INSTALLED -> NOT_INSTALLED
            ThreeStoveAgentUiState.APPLICATION_DISABLED, ThreeStoveAgentUiState.PLUGIN_DISABLED -> DISABLED
            ThreeStoveAgentUiState.AUTHORIZATION_REQUIRED, ThreeStoveAgentUiState.TRUST_CONFIRMATION_REQUIRED -> NOT_TRUSTED
            ThreeStoveAgentUiState.ACTIVATION_REQUIRED -> NOT_ACTIVATED
            ThreeStoveAgentUiState.INCOMPATIBLE -> INCOMPATIBLE
            ThreeStoveAgentUiState.FAILED -> NO_RESPONSE
            ThreeStoveAgentUiState.AVAILABLE, ThreeStoveAgentUiState.ATTACHING, ThreeStoveAgentUiState.ATTACHED,
            ThreeStoveAgentUiState.HOST_UNAVAILABLE, ThreeStoveAgentUiState.DETACHED -> null
        }

        /**
         * What the receiver decides before any connection work. An unproven sender, an unauthorized
         * plugin, an invalid configuration and rejected script roots end the request; everything else
         * goes on to connect.
         */
        fun ofRequest(
            identityProven: Boolean, authorized: Boolean, configurationValid: Boolean, rootsAccepted: Boolean = true,
        ): ThreeStoveAgentUnavailableReason? = when {
            !identityProven -> REQUEST_DROPPED
            !authorized -> NOT_TRUSTED
            !configurationValid -> REQUEST_DROPPED
            !rootsAccepted -> ROOTS_REJECTED
            else -> null
        }

        /** The reason a published link status names, or null for a missing or unknown code. */
        fun ofCode(code: String?): ThreeStoveAgentUnavailableReason? = entries.firstOrNull { it.code == code }

        /**
         * Result data of an ordered attach request that went on to connect. A stopped plugin is woken
         * by the connection itself, so only states it cannot get past are reported.
         */
        fun replyFor(state: ThreeStoveAgentUiState): String =
            of(state)?.takeUnless { it == NOT_ACTIVATED }?.code ?: ThreeStoveAgentActions.ATTACH_REPLY_ACCEPTED
    }
}
