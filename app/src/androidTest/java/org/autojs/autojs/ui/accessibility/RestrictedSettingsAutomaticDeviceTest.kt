package org.autojs.autojs.ui.accessibility

import android.content.Intent
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.accessibility.control.RestrictedSettings
import org.autojs.autojs.core.accessibility.control.RestrictedSettingsChannels
import org.autojs.autojs.core.accessibility.control.RestrictedSettingsEcmProbe
import org.autojs.autojs.runtime.api.WrappedShizuku
import org.autojs.autojs.util.RootUtils
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in on a disposable Android 13/14 emulator with Shizuku already authorized for the host. */
@RunWith(AndroidJUnit4::class)
class RestrictedSettingsAutomaticDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @androidx.test.filters.SdkSuppress(minSdkVersion = 35)
    @Test fun ecmBridgeUsesThePlatformAccessibilitySetting() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("restrictedSettingsEcm") == "true")
        assumeTrue(Build.VERSION.SDK_INT >= 35 && Build.HARDWARE in setOf("ranchu", "goldfish"))
        val user = context.applicationInfo.uid / 100_000
        val initial = checkNotNull(RestrictedSettings.parseOpState(shell(RestrictedSettings.readCommand(context.packageName, user))))
        val command = RestrictedSettingsEcmProbe.command(context.applicationInfo.sourceDir, context.packageName, user)
        try {
            shell("cmd appops set --user $user ${context.packageName} ACCESS_RESTRICTED_SETTINGS allow")
            assertEquals(false, RestrictedSettingsEcmProbe.parse(shellScript(command)))
            shell("cmd appops set --user $user ${context.packageName} ACCESS_RESTRICTED_SETTINGS ignore")
            assertEquals(true, RestrictedSettingsEcmProbe.parse(shellScript(command)))
            shell("cmd appops set --user $user ${context.packageName} ACCESS_RESTRICTED_SETTINGS default")
            assertNotNull(RestrictedSettingsEcmProbe.parse(shellScript(command)))
            assertNull(RestrictedSettingsEcmProbe.parse(shellScript(RestrictedSettingsEcmProbe.command(
                context.applicationInfo.sourceDir, "org.autojs.missing.ecm.fixture", user))))
        } finally {
            shell("cmd appops set --user $user ${context.packageName} ACCESS_RESTRICTED_SETTINGS ${initial.mode.text}")
        }
    }

    @Test fun ecmBridgeRequiresOneUnambiguousAnswer() {
        assertEquals(true, RestrictedSettingsEcmProbe.parse("AUTOJS6_ECM_RESTRICTED=true\n"))
        assertEquals(false, RestrictedSettingsEcmProbe.parse("runtime notice\nAUTOJS6_ECM_RESTRICTED=false\n"))
        for (text in listOf(null, "", "AUTOJS6_ECM_RESTRICTED=unknown", "permission denied",
            "AUTOJS6_ECM_RESTRICTED=true\nAUTOJS6_ECM_RESTRICTED=false")) {
            assertNull(RestrictedSettingsEcmProbe.parse(text))
        }
    }

    @Test fun rootBridgeQuotesTheApkPathAndRejectsAnInvalidTarget() {
        val command = RestrictedSettingsEcmProbe.command("/data/app/it's/base.apk", context.packageName, 10)
        assertTrue(command.startsWith("CLASSPATH='/data/app/it'\\''s/base.apk' "))
        assertTrue(command.endsWith("'${context.packageName}' 10"))
        assertThrows(IllegalArgumentException::class.java) { RestrictedSettingsEcmProbe.command("/data/app/base.apk", "org.test;id", 0) }
        assertThrows(IllegalArgumentException::class.java) { RestrictedSettingsEcmProbe.command("/data/app/base.apk", context.packageName, -1) }
    }

    @Test fun resumingAutomaticallyClearsTheRealRestrictionWithoutEnablingTheService() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("restrictedSettingsPrivileged") == "true")
        assumeTrue(Build.VERSION.SDK_INT in 33..34 && Build.HARDWARE in setOf("ranchu", "goldfish"))
        val user = context.applicationInfo.uid / 100_000
        val read = RestrictedSettings.readCommand(context.packageName, user)
        val initial = checkNotNull(RestrictedSettings.parseOpState(shell(read)))
        val rootMode = RootUtils.getRootMode()
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        var activity: RestrictedSettingsProbeActivity? = null
        try {
            RootUtils.setRootMode(RootUtils.RootMode.FORCE_NON_ROOT, false)
            val readyBy = SystemClock.elapsedRealtime() + 15_000
            while (!WrappedShizuku.isOperational() && SystemClock.elapsedRealtime() < readyBy) SystemClock.sleep(50)
            assertTrue("Shizuku must already be authorized", WrappedShizuku.isOperational())
            shell("cmd appops set --user $user ${context.packageName} ACCESS_RESTRICTED_SETTINGS deny")
            assertTrue(checkNotNull(RestrictedSettingsChannels.probe(context)).restricted)
            activity = instrumentation.startActivitySync(Intent(context, RestrictedSettingsProbeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) as RestrictedSettingsProbeActivity
            val deadline = SystemClock.elapsedRealtime() + 15_000
            while (RestrictedSettings.parseOpState(shell(read))?.mode != RestrictedSettings.OpMode.ALLOW && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(100)
            }
            assertEquals(RestrictedSettings.OpMode.ALLOW, RestrictedSettings.parseOpState(shell(read))?.mode)
            assertFalse(checkNotNull(RestrictedSettingsChannels.probe(context)).restricted)
            assertEquals(enabled, Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES))
        } finally {
            activity?.let { owned -> instrumentation.runOnMainSync { owned.finish() } }
            shell("cmd appops set --user $user ${context.packageName} ACCESS_RESTRICTED_SETTINGS ${initial.mode.text}")
            RootUtils.setRootMode(rootMode, false)
        }
    }

    private fun shell(command: String): String = ParcelFileDescriptor.AutoCloseInputStream(
        instrumentation.uiAutomation.executeShellCommand(command)).bufferedReader().use { it.readText() }

    @androidx.annotation.RequiresApi(31)
    private fun shellScript(command: String): String {
        // UiAutomation's command string is tokenized by Runtime.exec; use stdin for shell syntax.
        val pipes = instrumentation.uiAutomation.executeShellCommandRw("sh")
        try {
            ParcelFileDescriptor.AutoCloseOutputStream(pipes[1]).use { it.write((command + "\nexit\n").toByteArray(Charsets.UTF_8)) }
            return ParcelFileDescriptor.AutoCloseInputStream(pipes[0]).bufferedReader().use { it.readText() }
        } finally { pipes.forEach { runCatching { it.close() } } }
    }
}
