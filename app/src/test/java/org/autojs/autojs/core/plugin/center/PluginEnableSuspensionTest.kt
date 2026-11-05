package org.autojs.autojs.core.plugin.center

import org.autojs.autojs.core.plugin.center.PluginEnableSuspension.State
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginEnableSuspensionTest {

    private val enabled = State(enabled = true, suspended = false)
    private val disabledByUser = State(enabled = false, suspended = false)
    private val suspended = State(enabled = false, suspended = true)

    @Test
    fun aTransientFailureSuspendsAnEnabledPluginUntilItIsReachableAgain() {
        val afterFailure = PluginEnableSuspension.onUnreachable(enabled)
        assertEquals(suspended, afterFailure)
        // Repeated failures keep it suspended; a refusal by policy keeps it off for now.
        assertEquals(suspended, PluginEnableSuspension.onUnreachable(afterFailure))
        assertEquals(suspended, PluginEnableSuspension.onReachable(afterFailure, usable = false))
        assertEquals(enabled, PluginEnableSuspension.onReachable(afterFailure, usable = true))
    }

    @Test
    fun theUsersOwnChoiceIsNeverRestoredOrSuspended() {
        assertEquals(disabledByUser, PluginEnableSuspension.onUnreachable(disabledByUser))
        assertEquals(disabledByUser, PluginEnableSuspension.onReachable(disabledByUser, usable = true))
        assertEquals(enabled, PluginEnableSuspension.onReachable(enabled, usable = true))
    }

    @Test
    fun aDecisionReplacesTheStateAndClearsTheSuspension() {
        // Switching a suspended plugin off by hand must stick, even when it becomes reachable again.
        val switchedOff = PluginEnableSuspension.onDecision(false)
        assertEquals(disabledByUser, switchedOff)
        assertEquals(disabledByUser, PluginEnableSuspension.onReachable(switchedOff, usable = true))
        assertEquals(enabled, PluginEnableSuspension.onDecision(true))
    }

    /** No stored state from the installation until the automatic enable completes is a lasting off (java-libraries ROADMAP Q8). */
    @Test
    fun aFreshInstallationStoresNoLastingOffBeforeTheAutomaticEnable() {
        for (earlier in listOf(disabledByUser, suspended)) {
            // The off of an earlier installation is forgotten: no record, so the default (on) applies at once.
            val atInstall = PluginEnableSuspension.onFreshInstall(earlier, eligible = true)
            assertNull(atInstall)
            // The fresh package does not answer yet: the discovery suspends it (the default counts as enabled).
            val unreachable = PluginEnableSuspension.onUnreachable(atInstall ?: enabled)
            assertEquals(suspended, unreachable)
            // The automatic enable may proceed, and its probe keeps the suspension until it succeeds.
            assertTrue(PluginEnableSuspension.mayAutoEnable(atInstall, unreachable))
            val afterProbe = PluginEnableSuspension.onDecision(true)
            for (state in listOf(atInstall, unreachable, afterProbe)) {
                assertNotEquals("lasting off after a fresh installation of $earlier", disabledByUser, state)
            }
            assertEquals(enabled, afterProbe)
        }
        // An earlier on stays on.
        assertEquals(enabled, PluginEnableSuspension.onFreshInstall(enabled, eligible = true))
    }

    @Test
    fun anInstallationThatIsNotEligibleKeepsTheEarlierSwitch() {
        // The Agent's saved opt-out, an unknown signer, an update (not a fresh installation).
        for (earlier in listOf(disabledByUser, suspended, enabled, null)) {
            assertEquals(earlier, PluginEnableSuspension.onFreshInstall(earlier, eligible = false))
        }
        assertNull(PluginEnableSuspension.onFreshInstall(null, eligible = true))
    }

    @Test
    fun theUsersOffIsNotOverriddenByTheAutomaticEnable() {
        // Switched off after the installation was observed (with no record, or while the plugin was suspended),
        // including while the probe of the automatic enable ran.
        for (atInstall in listOf(null, suspended)) {
            val switchedOff = PluginEnableSuspension.onDecision(false)
            assertFalse("$atInstall", PluginEnableSuspension.mayAutoEnable(atInstall, switchedOff))
        }
        // No decision since the installation: the automatic enable may switch the plugin on.
        assertTrue(PluginEnableSuspension.mayAutoEnable(null, null))
        assertTrue(PluginEnableSuspension.mayAutoEnable(null, suspended))
        assertTrue(PluginEnableSuspension.mayAutoEnable(suspended, suspended))
        // An earlier off kept because the installation was not eligible behaves as before the change.
        assertTrue(PluginEnableSuspension.mayAutoEnable(disabledByUser, disabledByUser))
        // An installed plugin the user switched off stays off through later discoveries.
        assertEquals(disabledByUser, PluginEnableSuspension.onReachable(disabledByUser, usable = true))
        assertEquals(disabledByUser, PluginEnableSuspension.onUnreachable(disabledByUser))
    }

    @Test
    fun aScriptCallReconnectsOnlyASuspendedPlugin() {
        // docs/feedback-680/ROADMAP.md F21 / P9.2: Plugin Center could not reach the plugin once, so it was suspended;
        // the next script call may connect to it and switch it back on.
        assertTrue(PluginEnableSuspension.mayReconnectOnUse(suspended))
        assertEquals(enabled, PluginEnableSuspension.onReachable(suspended, usable = true))
        // The user's own off, an enabled plugin and a plugin without a record are left to the plain selection.
        assertFalse(PluginEnableSuspension.mayReconnectOnUse(disabledByUser))
        assertFalse(PluginEnableSuspension.mayReconnectOnUse(enabled))
        assertFalse(PluginEnableSuspension.mayReconnectOnUse(null))
        // Switching a suspended plugin off by hand ends the reconnecting for good.
        assertFalse(PluginEnableSuspension.mayReconnectOnUse(PluginEnableSuspension.onDecision(false)))
    }

    @Test
    fun aSuspendedPluginThatDiscoveryCannotReachIsReportedRatherThanTriedAgain() {
        // The selection's discovery read the info: connect once more and switch the plugin back on.
        assertTrue(PluginEnableSuspension.reconnectsOnUse(suspended, infoRead = true))
        assertFalse(PluginEnableSuspension.reportsSuspendedOnUse(suspended, infoRead = true))
        // The discovery, its wake included, could not reach it: report it as suspended at once.
        assertFalse(PluginEnableSuspension.reconnectsOnUse(suspended, infoRead = false))
        assertTrue(PluginEnableSuspension.reportsSuspendedOnUse(suspended, infoRead = false))
        // The user's own off, an enabled plugin and a plugin without a record take neither path.
        for (state in listOf(disabledByUser, enabled, null)) {
            for (infoRead in listOf(true, false)) {
                assertFalse("$state $infoRead", PluginEnableSuspension.reconnectsOnUse(state, infoRead))
                assertFalse("$state $infoRead", PluginEnableSuspension.reportsSuspendedOnUse(state, infoRead))
            }
        }
    }

    @Test
    fun onlyASignerThatWasReadRevokesTheSwitch() {
        // An unauthorized signer or a withdrawn grant: the plugin is switched off for good.
        assertTrue(PluginEnableSuspension.revokesWhenAuthorizationRequired(signerRead = true))
        // Signatures that cannot be read right now (the package is being replaced): the stored switch is kept.
        assertFalse(PluginEnableSuspension.revokesWhenAuthorizationRequired(signerRead = false))
    }
}
