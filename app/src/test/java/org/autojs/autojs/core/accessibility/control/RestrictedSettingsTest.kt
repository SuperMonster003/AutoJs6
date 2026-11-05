package org.autojs.autojs.core.accessibility.control

import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Channel
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.ChannelKind
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.OpMode
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.OpState
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Output
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.UnlockResult
import org.autojs.autojs.core.accessibility.control.RestrictedSettings.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RestrictedSettingsTest {

    @Test
    fun belowAndroid13NothingIsRestricted() {
        assertEquals(Verdict.NOT_APPLICABLE, RestrictedSettings.assess(32, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertEquals(Verdict.NOT_APPLICABLE, RestrictedSettings.assess(24, null))
        assertFalse(Verdict.NOT_APPLICABLE.mayBeRestricted)
    }

    @Test
    fun storeInstallsAreExempt() {
        assertEquals(Verdict.UNLIKELY, RestrictedSettings.assess(33, RestrictedSettings.PACKAGE_SOURCE_STORE))
        assertEquals(Verdict.UNLIKELY, RestrictedSettings.assess(37, RestrictedSettings.PACKAGE_SOURCE_STORE))
        assertFalse(Verdict.UNLIKELY.mayBeRestricted)
    }

    @Test
    fun fileInstallsAreLikelyRestricted() {
        assertEquals(Verdict.LIKELY, RestrictedSettings.assess(33, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertEquals(Verdict.LIKELY, RestrictedSettings.assess(36, RestrictedSettings.PACKAGE_SOURCE_DOWNLOADED_FILE))
        assertTrue(Verdict.LIKELY.mayBeRestricted)
    }

    // adb install -r over a restricted sideload gives source 0 (API 33) or 1 (API 36) and keeps the restriction (p8-reproduce.md).
    @Test
    fun unknownSourcesMayStillBeRestricted() {
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(33, RestrictedSettings.PACKAGE_SOURCE_UNSPECIFIED))
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(36, RestrictedSettings.PACKAGE_SOURCE_OTHER))
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(36, null))
        assertEquals(Verdict.POSSIBLE, RestrictedSettings.assess(36, 99))
        assertTrue(Verdict.POSSIBLE.mayBeRestricted)
    }

    @Test
    fun guideShowsOncePerPeriodWhileTheServiceIsOff() {
        val period = 1_762_339_421_000L
        assertTrue(RestrictedSettings.shouldGuide(Verdict.LIKELY, serviceEnabled = false, period = period, shownForPeriod = -1L))
        assertTrue(RestrictedSettings.shouldGuide(Verdict.POSSIBLE, serviceEnabled = false, period = period, shownForPeriod = period - 1))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.LIKELY, serviceEnabled = false, period = period, shownForPeriod = period))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.LIKELY, serviceEnabled = true, period = period, shownForPeriod = -1L))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.UNLIKELY, serviceEnabled = false, period = period, shownForPeriod = -1L))
        assertFalse(RestrictedSettings.shouldGuide(Verdict.NOT_APPLICABLE, serviceEnabled = false, period = period, shownForPeriod = -1L))
    }

    @Test
    fun guideFollowsAPreciseAnswer() {
        val period = 1_762_339_421_000L
        assertTrue(RestrictedSettings.shouldGuide(restricted = true, serviceEnabled = false, period = period, shownForPeriod = -1L))
        assertFalse(RestrictedSettings.shouldGuide(restricted = false, serviceEnabled = false, period = period, shownForPeriod = -1L))
        assertFalse(RestrictedSettings.shouldGuide(restricted = true, serviceEnabled = false, period = period, shownForPeriod = period))
        assertFalse(RestrictedSettings.shouldGuide(restricted = true, serviceEnabled = true, period = period, shownForPeriod = -1L))
    }

    // Outputs of `cmd appops get org.autojs.autojs6 ACCESS_RESTRICTED_SETTINGS` on AVD API 33 / 36 (evidence/p8.4-*.md).

    @Test
    fun parsesAnEntryOfThePackage() {
        assertEquals(OpState(OpMode.DENY, explicit = true), RestrictedSettings.parseOpState("ACCESS_RESTRICTED_SETTINGS: deny; time=+38s752ms ago\n"))
        assertEquals(OpState(OpMode.IGNORE, explicit = true), RestrictedSettings.parseOpState("ACCESS_RESTRICTED_SETTINGS: ignore; time=+1m2s706ms ago; rejectTime=+8s123ms ago"))
        assertEquals(OpState(OpMode.DEFAULT, explicit = true), RestrictedSettings.parseOpState("ACCESS_RESTRICTED_SETTINGS: default; rejectTime=+34s333ms ago"))
        assertEquals(OpState(OpMode.ALLOW, explicit = true), RestrictedSettings.parseOpState("ACCESS_RESTRICTED_SETTINGS: allow; rejectTime=+3s313ms ago"))
        assertEquals(OpState(OpMode.FOREGROUND, explicit = true), RestrictedSettings.parseOpState("  ACCESS_RESTRICTED_SETTINGS: foreground\r\n"))
    }

    @Test
    fun parsesTheDefaultModeWhenThePackageHasNoEntry() {
        assertEquals(OpState(OpMode.ALLOW, explicit = false), RestrictedSettings.parseOpState("No operations.\nDefault mode: allow\n"))
        assertEquals(OpState(OpMode.DEFAULT, explicit = false), RestrictedSettings.parseOpState("No operations.\nDefault mode: default\n"))
        assertEquals(OpState(OpMode.DEFAULT, explicit = false), RestrictedSettings.parseOpState("No operations.\n"))
    }

    @Test
    fun aRestrictingUidModeWins() {
        val output = "Uid mode: ACCESS_RESTRICTED_SETTINGS: ignore\nACCESS_RESTRICTED_SETTINGS: allow; time=+5s ago\n"
        assertEquals(OpState(OpMode.IGNORE, explicit = true), RestrictedSettings.parseOpState(output))
        val allowedUid = "Uid mode: ACCESS_RESTRICTED_SETTINGS: allow\nACCESS_RESTRICTED_SETTINGS: deny\n"
        assertEquals(OpState(OpMode.DENY, explicit = true), RestrictedSettings.parseOpState(allowedUid))
        assertEquals(OpState(OpMode.ALLOW, explicit = true), RestrictedSettings.parseOpState("Uid mode: ACCESS_RESTRICTED_SETTINGS: allow\n"))
    }

    @Test
    fun anythingElseIsNotAListing() {
        assertNull(RestrictedSettings.parseOpState(null))
        assertNull(RestrictedSettings.parseOpState(""))
        assertNull(RestrictedSettings.parseOpState("  \n"))
        assertNull(RestrictedSettings.parseOpState("Error: Unknown operation string: ACCESS_RESTRICTED_SETTINGS"))
        assertNull(RestrictedSettings.parseOpState("Security exception: uid 10156 does not have android.permission.MANAGE_APP_OPS_MODES."))
        assertNull(RestrictedSettings.parseOpState("ACCESS_RESTRICTED_SETTINGS: errored"))
        assertNull(RestrictedSettings.parseOpState("No operations.\nDefault mode: errored"))
    }

    @Test
    fun allowIsFreeAndDenyOrIgnoreRestricted() {
        for (sdk in listOf(33, 34, 35, 36)) {
            for (source in listOf(null, RestrictedSettings.PACKAGE_SOURCE_OTHER, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE)) {
                assertEquals(false, RestrictedSettings.isRestricted(sdk, OpState(OpMode.ALLOW, explicit = true), source))
                assertEquals(true, RestrictedSettings.isRestricted(sdk, OpState(OpMode.DENY, explicit = true), source))
                assertEquals(true, RestrictedSettings.isRestricted(sdk, OpState(OpMode.IGNORE, explicit = true), source))
                assertNull(RestrictedSettings.isRestricted(sdk, OpState(OpMode.FOREGROUND, explicit = true), source))
            }
        }
    }

    // API 33: a fresh adb install has no entry (default mode allow) and is free, an explicit default is restricted.
    @Test
    fun beforeAndroid15AnExplicitDefaultIsRestricted() {
        assertEquals(true, RestrictedSettings.isRestricted(33, OpState(OpMode.DEFAULT, explicit = true), RestrictedSettings.PACKAGE_SOURCE_UNSPECIFIED))
        assertEquals(true, RestrictedSettings.isRestricted(34, OpState(OpMode.DEFAULT, explicit = true), RestrictedSettings.PACKAGE_SOURCE_STORE))
        assertEquals(false, RestrictedSettings.isRestricted(33, OpState(OpMode.DEFAULT, explicit = false), null))
    }

    // API 36: default leaves it to the install source; source 1 after an adb install is free, source 3 after a sideload restricted.
    @Test
    fun fromAndroid15TheDefaultModeFollowsTheInstallSource() {
        for (explicit in listOf(true, false)) {
            val state = OpState(OpMode.DEFAULT, explicit)
            assertEquals(false, RestrictedSettings.isRestricted(36, state, RestrictedSettings.PACKAGE_SOURCE_OTHER))
            assertEquals(false, RestrictedSettings.isRestricted(35, state, RestrictedSettings.PACKAGE_SOURCE_UNSPECIFIED))
            assertEquals(false, RestrictedSettings.isRestricted(36, state, RestrictedSettings.PACKAGE_SOURCE_STORE))
            assertEquals(true, RestrictedSettings.isRestricted(36, state, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
            assertEquals(true, RestrictedSettings.isRestricted(37, state, RestrictedSettings.PACKAGE_SOURCE_DOWNLOADED_FILE))
            assertNull(RestrictedSettings.isRestricted(36, state, null))
        }
    }

    private class FakeShell(private val answer: (String) -> Output) : RestrictedSettings.Shell {
        val commands = mutableListOf<String>()
        override fun run(command: String): Output = answer(command).also { commands += command }
    }

    private val pkg = "org.autojs.autojs6"

    @Test
    fun probeTakesTheFirstChannelThatAnswers() {
        val shizuku = FakeShell { Output("", "java.lang.IllegalStateException: Shizuku service may be not running") }
        val root = FakeShell { Output("ACCESS_RESTRICTED_SETTINGS: deny; time=+38s752ms ago\n", "") }
        val probe = RestrictedSettings.probe(33, pkg, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE, listOf(Channel(ChannelKind.SHIZUKU, shizuku), Channel(ChannelKind.ROOT, root)))!!
        assertEquals(ChannelKind.ROOT, probe.channel.kind)
        assertEquals(OpState(OpMode.DENY, explicit = true), probe.state)
        assertTrue(probe.restricted)
        assertEquals(listOf("cmd appops get $pkg ACCESS_RESTRICTED_SETTINGS"), shizuku.commands)
        assertEquals(listOf("cmd appops get $pkg ACCESS_RESTRICTED_SETTINGS"), root.commands)
    }

    @Test
    fun probeGivesUpWithoutADecision() {
        val free = FakeShell { Output("No operations.\nDefault mode: default\n", "") }
        assertFalse(RestrictedSettings.probe(36, pkg, RestrictedSettings.PACKAGE_SOURCE_OTHER, listOf(Channel(ChannelKind.SHIZUKU, free)))!!.restricted)
        assertNull(RestrictedSettings.probe(36, pkg, null, listOf(Channel(ChannelKind.SHIZUKU, free))))
        assertNull(RestrictedSettings.probe(32, pkg, null, listOf(Channel(ChannelKind.SHIZUKU, free))))
        assertNull(RestrictedSettings.probe(33, pkg, null, emptyList()))
        val throwing = FakeShell { throw IllegalStateException("binder died") }
        assertNull(RestrictedSettings.probe(33, pkg, null, listOf(Channel(ChannelKind.SHIZUKU, throwing))))
    }

    @Test
    fun unlockSetsAllowAndTrustsOnlyTheStateReadBack() {
        var mode = "ignore"
        // Through Shizuku any stderr makes the exit code 1; the state read back decides.
        val shell = FakeShell { command ->
            if (command.startsWith("cmd appops set ")) { mode = command.substringAfterLast(' '); Output("", "W/AppOps: noise") }
            else Output("ACCESS_RESTRICTED_SETTINGS: $mode; rejectTime=+5s411ms ago\n", "")
        }
        val result = RestrictedSettings.unlock(36, pkg, RestrictedSettings.PACKAGE_SOURCE_OTHER, Channel(ChannelKind.SHIZUKU, shell))
        assertEquals(UnlockResult.Unlocked(OpState(OpMode.ALLOW, explicit = true)), result)
        assertEquals(listOf("cmd appops set $pkg ACCESS_RESTRICTED_SETTINGS allow", "cmd appops get $pkg ACCESS_RESTRICTED_SETTINGS"), shell.commands)
    }

    @Test
    fun unlockReportsWhyItFailed() {
        val refused = FakeShell { command ->
            if (command.startsWith("cmd appops set ")) Output("", "Security exception: shell does not have android.permission.MANAGE_APP_OPS_MODES.")
            else Output("ACCESS_RESTRICTED_SETTINGS: deny\n", "")
        }
        assertEquals(
            UnlockResult.Failed("Security exception: shell does not have android.permission.MANAGE_APP_OPS_MODES."),
            RestrictedSettings.unlock(33, pkg, RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE, Channel(ChannelKind.ROOT, refused)),
        )
        val silent = FakeShell { command -> if (command.startsWith("cmd appops set ")) Output("", "") else Output("ACCESS_RESTRICTED_SETTINGS: ignore\n", "") }
        assertEquals(UnlockResult.Failed("ACCESS_RESTRICTED_SETTINGS: ignore"), RestrictedSettings.unlock(33, pkg, null, Channel(ChannelKind.ROOT, silent)))
        val unreadable = FakeShell { Output("", "su: not found") }
        assertEquals(UnlockResult.Failed("su: not found"), RestrictedSettings.unlock(33, pkg, null, Channel(ChannelKind.ROOT, unreadable)))
        val throwing = FakeShell { throw IllegalStateException("binder died") }
        assertEquals(UnlockResult.Failed("binder died"), RestrictedSettings.unlock(33, pkg, null, Channel(ChannelKind.SHIZUKU, throwing)))
    }

}
