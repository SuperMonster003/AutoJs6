package org.autojs.autojs.core.plugin.agent

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.util.Log
import org.autojs.autojs.core.plugin.center.PluginTrustManager
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentActions
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentContract
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentIds
import java.io.File

/**
 * Protected by the PLUGIN permission. Intent package extras are not proof
 * of caller identity, and Binder.getCallingUid() in onReceive identifies the delivery process.
 * The plugin supplies an immutable PendingIntent created in its own UID as an identity token.
 * It is never sent or retained. This also works on Android versions without sentFromUid.
 *
 * A request that ends here is recorded as the `reason` of `ai.agent.status()` and named in one global
 * log line. When the plugin sends the request ordered (3-Stove Agent 1.4.0+), the result carries
 * [ThreeStoveAgentActions.ATTACH_REPLY_ACCEPTED] or that reason (feedback-680 P3.2). Script roots the
 * host would not accept end the request here as well, so the plugin learns of them from the reply
 * instead of a connection that never completes (issue #589).
 */
class ThreeStoveAgentAttachRequestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val proven = hasPluginIdentity(context, intent)
        val authorized = proven && isAuthorized(context)
        val configuration = if (authorized) requestedConfiguration(intent).getOrNull() else null
        val rootsAccepted = configuration?.value?.let { rootsAccepted(it) } != false
        val owner = ThreeStoveAgentConnectionOwner.get(context)
        ThreeStoveAgentUnavailableReason.ofRequest(proven, authorized, configuration != null, rootsAccepted)?.let { reason ->
            // Neither extras nor parser exceptions belong in the host log.
            Log.i(TAG, "Attach request dropped: ${reason.code}")
            reply(reason.code)
            owner.requestDropped(reason)
            return
        }
        if (isOrderedBroadcast) {
            // Package metadata only; the connection itself runs off the main thread.
            reply(ThreeStoveAgentUnavailableReason.replyFor(runCatching { ThreeStoveAgentPluginInspector.inspect(context) }
                .getOrDefault(ThreeStoveAgentInspection(ThreeStoveAgentUiState.FAILED)).state))
        }
        owner.requestFromPlugin(requireNotNull(configuration).value)
    }

    /** Plain broadcasts (3-Stove Agent before 1.4.0) take no result. */
    private fun reply(data: String) {
        if (isOrderedBroadcast) setResult(ThreeStoveAgentActions.ATTACH_RESULT_ANSWERED, data, null)
    }

    /** What the plugin's "Open AutoJs6" request asks of the main activity. */
    sealed interface ForegroundRequest {
        /** A proven plugin that is not authorized yet: show it in Plugin Center. */
        object Unauthorized : ForegroundRequest
        data class Attach(val configuration: String?) : ForegroundRequest
        /** A request the host does not act on, such as one with rejected script roots: record and log the reason. */
        data class Dropped(val reason: ThreeStoveAgentUnavailableReason) : ForegroundRequest
    }

    companion object {
        private const val TAG = "ThreeStoveAgentAttach"

        /**
         * The existing main activity is the foreground fallback; it requires the same proof.
         * The request extras are removed so that recreating the activity does not repeat it.
         */
        fun takeForegroundRequest(context: Context, intent: Intent?): ForegroundRequest? {
            if (intent?.getBooleanExtra(ThreeStoveAgentActions.EXTRA_THREE_STOVE_AGENT_ATTACH, false) != true) return null
            val request = Intent(intent).setAction(ThreeStoveAgentActions.ACTION_ATTACH_REQUEST).setPackage(context.packageName)
            intent.removeExtra(ThreeStoveAgentActions.EXTRA_THREE_STOVE_AGENT_ATTACH)
            intent.removeExtra(ThreeStoveAgentActions.EXTRA_ATTACH_IDENTITY)
            intent.removeExtra(ThreeStoveAgentContract.KEY_LINK_CONFIG_JSON)
            if (!hasPluginIdentity(context, request)) return null
            if (!isAuthorized(context)) return ForegroundRequest.Unauthorized
            val configuration = requestedConfiguration(request).getOrNull() ?: return null
            if (configuration.value?.let { rootsAccepted(it) } == false) return ForegroundRequest.Dropped(ThreeStoveAgentUnavailableReason.ROOTS_REJECTED)
            return ForegroundRequest.Attach(configuration.value)
        }

        private val FOREGROUND_EXTRAS = setOf(
            ThreeStoveAgentActions.EXTRA_THREE_STOVE_AGENT_ATTACH,
            ThreeStoveAgentActions.EXTRA_ATTACH_IDENTITY,
            ThreeStoveAgentContract.KEY_LINK_CONFIG_JSON,
        )

        /**
         * The plugin opens the host through its launcher entry, which is the splash screen.
         * Hand only the request extras on to the main activity; nothing else is forwarded.
         */
        fun forwardForegroundRequest(from: Intent?, to: Intent): Intent {
            if (from?.getBooleanExtra(ThreeStoveAgentActions.EXTRA_THREE_STOVE_AGENT_ATTACH, false) != true) return to
            val extras = Bundle(from.extras ?: return to)
            extras.keySet().toList().filter { it !in FOREGROUND_EXTRAS }.forEach(extras::remove)
            return to.putExtras(extras)
        }

        private class Requested(val value: String?)

        /** No extra keeps the saved roots; an invalid configuration rejects the whole request. */
        private fun requestedConfiguration(intent: Intent): Result<Requested> = runCatching {
            Requested(if (intent.hasExtra(ThreeStoveAgentContract.KEY_LINK_CONFIG_JSON)) {
                ThreeStoveAgentScriptRoots.configuration(requireNotNull(intent.getStringExtra(ThreeStoveAgentContract.KEY_LINK_CONFIG_JSON)))
            } else null)
        }

        /**
         * The rule the link applies when it prepares the roots, run before any connection work so that
         * a rejected directory is answered at once (issue #589). At most 32 directory checks on the caller's thread.
         */
        private fun rootsAccepted(configuration: String): Boolean = ThreeStoveAgentScriptRoots.accepted(
            configuration,
            File(runCatching { WorkingDirectoryUtils.path }.getOrDefault("")),
            listOf(Environment.getExternalStorageDirectory()),
        )

        internal fun isAuthorizedRequest(context: Context, intent: Intent): Boolean =
            hasPluginIdentity(context, intent) && isAuthorized(context)

        @Suppress("DEPRECATION")
        private fun hasPluginIdentity(context: Context, intent: Intent): Boolean = runCatching {
            if (intent.action != ThreeStoveAgentActions.ACTION_ATTACH_REQUEST || intent.`package` != context.packageName) return false
            val identity = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(ThreeStoveAgentActions.EXTRA_ATTACH_IDENTITY, PendingIntent::class.java)
            } else {
                intent.getParcelableExtra<PendingIntent>(ThreeStoveAgentActions.EXTRA_ATTACH_IDENTITY)
            } ?: return false
            if (Build.VERSION.SDK_INT >= 31 && !identity.isImmutable) return false
            val expectedUid = context.packageManager.getApplicationInfo(ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME, 0).uid
            identity.creatorPackage == ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME && identity.creatorUid == expectedUid
        }.getOrDefault(false)

        private fun isAuthorized(context: Context): Boolean = runCatching {
            val trust = PluginTrustManager.resolveTrustInfo(context, ThreeStoveAgentIds.DEFAULT_PACKAGE_NAME)
            trust.authorizedState != org.autojs.autojs.core.plugin.center.PluginAuthorizedState.REQUIRED
        }.getOrDefault(false)
    }
}
