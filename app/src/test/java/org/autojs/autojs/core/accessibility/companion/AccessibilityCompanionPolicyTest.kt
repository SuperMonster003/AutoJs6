package org.autojs.autojs.core.accessibility.companion

import org.autojs.autojs.core.accessibility.companion.AccessibilityCompanionPolicy.Decision
import org.autojs.plugin.common.api.AutoJs6AccessibilityCompanionContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityCompanionPolicyTest {

    private val packageName = "io.example.companion"
    private val component = "$packageName/com.example.CompanionService"

    @Test
    fun companionRequiresAKnownPolicyAndAComponentOfItsOwnPackage() {
        val companion = AccessibilityCompanionPolicy.companionOf(packageName, " $component ", "follow-host")
        assertNotNull(companion)
        assertEquals(component, companion!!.serviceComponent)
        assertTrue(companion.followsHost)
        assertFalse(AccessibilityCompanionPolicy.companionOf(packageName, component, "enabled")!!.followsHost)

        assertNull("pre-contract plugin", AccessibilityCompanionPolicy.companionOf(packageName, component, null))
        assertNull("unknown policy", AccessibilityCompanionPolicy.companionOf(packageName, component, "FOLLOW_HOST"))
        assertNull("foreign package", AccessibilityCompanionPolicy.companionOf(packageName, "other.package/com.example.Service", "follow-host"))
        assertNull("not a component", AccessibilityCompanionPolicy.companionOf(packageName, packageName, "follow-host"))
        assertNull("blank component", AccessibilityCompanionPolicy.companionOf(packageName, " ", "follow-host"))
    }

    @Test
    fun followHostMirrorsTheListedStateOfTheHostService() {
        val companion = AccessibilityCompanionPolicy.companionOf(packageName, component, "follow-host")!!
        assertEquals(Decision.ATTACH, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = true, companionServiceEnabled = false))
        assertEquals(Decision.DETACH, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = false, companionServiceEnabled = true))
        assertEquals(Decision.NONE, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = true, companionServiceEnabled = true))
        assertEquals(Decision.NONE, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = false, companionServiceEnabled = false))
    }

    @Test
    fun aListedButUnboundCompanionIsRepairedWhileTheHostServiceIsListed() {
        val companion = AccessibilityCompanionPolicy.companionOf(packageName, component, "follow-host")!!
        assertEquals(Decision.REPAIR, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = true, companionServiceEnabled = true, companionServiceBound = false))
        assertEquals(Decision.NONE, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = true, companionServiceEnabled = true, companionServiceBound = true))
        assertEquals(Decision.DETACH, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = false, companionServiceEnabled = true, companionServiceBound = false))
        val enabled = AccessibilityCompanionPolicy.companionOf(packageName, component, "enabled")!!
        assertEquals(Decision.NONE, AccessibilityCompanionPolicy.decide(enabled, hostServiceEnabled = true, companionServiceEnabled = true, companionServiceBound = false))
    }

    @Test
    fun restoreOnlyPassesBringBackAForceStoppedOrCrashedCompanion() {
        val companion = AccessibilityCompanionPolicy.companionOf(packageName, component, "follow-host")!!
        fun restore(
            listed: Boolean,
            bound: Boolean = listed,
            stopped: Boolean = false,
            host: Boolean = true,
            of: AccessibilityCompanionPolicy.Companion = companion,
        ) = AccessibilityCompanionPolicy.restoreDecision(of, host, listed, bound, stopped)

        assertEquals("force stopped", Decision.ATTACH, restore(listed = false, stopped = true))
        assertEquals("switched off by the user, still running", Decision.NONE, restore(listed = false, stopped = false))
        assertEquals("killed, kept as crashed", Decision.REPAIR, restore(listed = true, bound = false))
        assertEquals("running", Decision.NONE, restore(listed = true, bound = true))
        assertEquals("host service not listed", Decision.NONE, restore(listed = false, stopped = true, host = false))
        assertEquals("host service not listed", Decision.NONE, restore(listed = true, bound = false, host = false))
        listOf("enabled", "disabled").forEach { policy ->
            val explicit = AccessibilityCompanionPolicy.companionOf(packageName, component, policy)!!
            assertEquals(policy, Decision.NONE, restore(listed = false, stopped = true, of = explicit))
            assertEquals(policy, Decision.NONE, restore(listed = true, bound = false, of = explicit))
        }
    }

    @Test
    fun aFullPassIsNeverDowngradedByARestoreOnlyTrigger() {
        val startup = AccessibilityCompanionPolicy.TRIGGER_STARTUP
        val binding = AccessibilityCompanionPolicy.TRIGGER_HOST_BINDING
        val settings = AccessibilityCompanionPolicy.TRIGGER_SETTINGS
        val services = AccessibilityCompanionPolicy.TRIGGER_SERVICES
        assertTrue(AccessibilityCompanionPolicy.isRestoreOnly(settings))
        assertTrue(AccessibilityCompanionPolicy.isRestoreOnly(services))
        assertFalse(AccessibilityCompanionPolicy.isRestoreOnly(startup))
        assertFalse(AccessibilityCompanionPolicy.isRestoreOnly(binding))

        assertEquals(settings, AccessibilityCompanionPolicy.mergeTriggers(null, settings))
        assertEquals(binding, AccessibilityCompanionPolicy.mergeTriggers(binding, settings))
        assertEquals(binding, AccessibilityCompanionPolicy.mergeTriggers(binding, services))
        assertEquals(binding, AccessibilityCompanionPolicy.mergeTriggers(settings, binding))
        assertEquals(binding, AccessibilityCompanionPolicy.mergeTriggers(startup, binding))
        assertEquals(services, AccessibilityCompanionPolicy.mergeTriggers(settings, services))
    }

    @Test
    fun explicitCompanionChoicesAreNeverOverridden() {
        listOf("enabled", "disabled").forEach { policy ->
            val companion = AccessibilityCompanionPolicy.companionOf(packageName, component, policy)!!
            assertEquals(policy, Decision.NONE, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = true, companionServiceEnabled = false))
            assertEquals(policy, Decision.NONE, AccessibilityCompanionPolicy.decide(companion, hostServiceEnabled = false, companionServiceEnabled = true))
        }
    }

    @Test
    fun theHostChecksBackOnlyWhenItCouldNotWriteForAStoppedOrCrashedCompanion() {
        assertEquals(10_000L, AccessibilityCompanionPolicy.NOTICE_CHECK_DELAY_MILLIS)
        fun check(decision: Decision, hostWrote: Boolean, stopped: Boolean) =
            AccessibilityCompanionPolicy.needsNoticeCheck(decision, hostWrote, stopped)

        assertTrue("force stop, only a broadcast", check(Decision.ATTACH, hostWrote = false, stopped = true))
        assertTrue("killed process, only a broadcast", check(Decision.REPAIR, hostWrote = false, stopped = false))
        assertFalse("written back by the host", check(Decision.ATTACH, hostWrote = true, stopped = true))
        assertFalse("repaired by the host", check(Decision.REPAIR, hostWrote = true, stopped = false))
        // Q127: a companion that left the list while its package runs was switched off by the user.
        assertFalse("switched off by the user", check(Decision.ATTACH, hostWrote = false, stopped = false))
        assertFalse("detach", check(Decision.DETACH, hostWrote = false, stopped = false))
        assertFalse("nothing to do", check(Decision.NONE, hostWrote = false, stopped = true))
    }

    @Test
    fun aNoticeIsShownOnceWhenTheCompanionStaysStoppedAndClearedOnceItRunsAgain() {
        val companion = AccessibilityCompanionPolicy.companionOf(packageName, component, "follow-host")!!
        fun notice(
            host: Boolean = true,
            listed: Boolean,
            bound: Boolean = listed,
            stopped: Boolean = !listed,
            shown: Boolean = false,
            due: Boolean = false,
            target: AccessibilityCompanionPolicy.Companion = companion,
        ) = AccessibilityCompanionPolicy.notice(target, host, listed, bound, stopped, shown, due)

        val show = AccessibilityCompanionPolicy.Notice.SHOW
        val clear = AccessibilityCompanionPolicy.Notice.CLEAR
        val none = AccessibilityCompanionPolicy.Notice.NONE

        assertEquals("still not listed and still stopped 10 s later", show, notice(listed = false, due = true))
        assertEquals("listed but still not bound 10 s later", show, notice(listed = true, bound = false, stopped = false, due = true))
        assertEquals("restored by the companion within 10 s", none, notice(listed = true, due = true))
        // Q127: back in time, then switched off by the user before the check (the package runs, the service is not listed).
        assertEquals("switched off by the user meanwhile", none, notice(listed = false, stopped = false, due = true))
        assertEquals("host service left the list meanwhile", none, notice(host = false, listed = false, due = true))
        assertEquals("only the check shows a notice", none, notice(listed = false))
        assertEquals("once per stop, also after it was dismissed", none, notice(listed = false, shown = true, due = true))

        assertEquals("runs again", clear, notice(listed = true, shown = true))
        assertEquals("listed but not bound yet", none, notice(listed = true, bound = false, shown = true))
        assertEquals("host service left the list", clear, notice(host = false, listed = false, shown = true))
        listOf("enabled", "disabled").forEach { policy ->
            val explicit = AccessibilityCompanionPolicy.companionOf(packageName, component, policy)!!
            assertEquals(policy, none, notice(listed = false, due = true, target = explicit))
            assertEquals(policy, clear, notice(listed = false, shown = true, target = explicit))
        }
    }

    @Test
    fun knownPoliciesMatchTheSharedContract() {
        assertEquals(
            setOf(
                AutoJs6AccessibilityCompanionContract.SERVICE_POLICY_FOLLOW_HOST,
                AutoJs6AccessibilityCompanionContract.SERVICE_POLICY_ENABLED,
                AutoJs6AccessibilityCompanionContract.SERVICE_POLICY_DISABLED,
            ),
            AccessibilityCompanionPolicy.KNOWN_POLICIES,
        )
        assertEquals("org.autojs.plugin.category.ACCESSIBILITY_COMPANION", AutoJs6AccessibilityCompanionContract.INFO_CATEGORY)
        assertEquals(
            "org.autojs.autojs6/org.autojs.autojs.core.accessibility.AccessibilityServiceUsher",
            AutoJs6AccessibilityCompanionContract.HOST_SERVICE_COMPONENT,
        )
    }
}
