package org.autojs.plugin.three.stove.agent.api

import org.autojs.plugin.common.api.PluginActions

/** Frozen discovery and attach intent names. Exported entries require PLUGIN_PERMISSION. */
object ThreeStoveAgentActions {
    const val INFO = PluginActions.INFO
    const val SERVICE_ACTION = "org.autojs.plugin.THREE_STOVE_AGENT"
    const val SERVICE_CATEGORY = "three-stove-agent"
    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"
    const val ACTION_ATTACH_REQUEST = "org.autojs.autojs6.action.THREE_STOVE_AGENT_ATTACH"
    /** Boolean extra on the host's existing launcher intent; requests the same attach flow. */
    const val EXTRA_THREE_STOVE_AGENT_ATTACH = "org.autojs.autojs6.extra.THREE_STOVE_AGENT_ATTACH"
    /**
     * Required immutable PendingIntent proof in attach broadcasts. The host verifies its
     * creatorPackage/creatorUid against the trusted plugin identity and never sends this token.
     * This authenticates the sender on Android versions without reliable broadcast sender UIDs.
     */
    const val EXTRA_ATTACH_IDENTITY = "org.autojs.autojs6.extra.THREE_STOVE_AGENT_ATTACH_IDENTITY"

    /**
     * Optional reply to an attach broadcast that the plugin sends ordered (hosts since 6.8.1). The host
     * sets this result code with result data [ATTACH_REPLY_ACCEPTED] or one of
     * ThreeStoveAgentContract.UNAVAILABLE_REASONS; plain broadcasts and older hosts leave the sender's
     * initial result. The contract version is unchanged.
     */
    const val ATTACH_RESULT_ANSWERED = 1
    /** Reply data: the host is connecting; the link status tells the outcome. */
    const val ATTACH_REPLY_ACCEPTED = "ACCEPTED"
    /**
     * Receiver meta-data (value 1) of hosts that answer ordered attach broadcasts. A plugin that finds it
     * but gets the initial result back knows the request did not reach the host (for example, the system
     * did not let it start).
     */
    const val META_ATTACH_REPLY = "org.autojs.autojs6.meta.THREE_STOVE_AGENT_ATTACH_REPLY"
}
