package org.autojs.autojs.core.plugin.installer

import org.autojs.autojs.core.plugin.installer.PackageInstallRouter.SystemInstaller
import org.autojs.autojs.core.plugin.installer.PackageInstallRouter.SystemInstaller.Candidate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which package the APK intent of the system path names (companion Q22 A); the candidates are those seen on the test phones. */
class PackageInstallRouterSystemInstallerTest {

    @Test
    fun `the only system installer is named and the chooser stays when there is no single one`() {
        // XQ-AT72: the Google package installer, MT Manager and the app freezer "web1n.stopapp" all take the intent.
        val sony = listOf(
            Candidate("com.google.android.packageinstaller", system = true, installs = true),
            Candidate("bin.mt.plus", system = false, installs = false),
            Candidate("web1n.stopapp", system = false, installs = false),
        )
        assertEquals("com.google.android.packageinstaller", SystemInstaller.pick(sony))

        // Xiaomi Pad: the installer plugins of AutoJs6 take it too, still one system app.
        val pad = listOf(
            Candidate("com.android.packageinstaller", system = true, installs = true),
            Candidate("io.github.supermonster003.autojs6.plugin.apkinspector", system = false, installs = false),
            Candidate("io.github.supermonster003.autojs6.plugin.three.setup.installer", system = false, installs = false),
        )
        assertEquals("com.android.packageinstaller", SystemInstaller.pick(pad))

        // Two activities of the same package count once.
        assertEquals("com.android.packageinstaller", SystemInstaller.pick(pad + Candidate("com.android.packageinstaller", system = true, installs = true)))

        // Two system apps: the one holding INSTALL_PACKAGES, not a preinstalled file manager.
        val twoSystem = listOf(Candidate("com.android.packageinstaller", true, true), Candidate("com.oem.filemanager", true, false))
        assertEquals("com.android.packageinstaller", SystemInstaller.pick(twoSystem))

        // Still ambiguous, or no system app at all: leave the choice to the system.
        assertNull(SystemInstaller.pick(listOf(Candidate("com.android.packageinstaller", true, true), Candidate("com.google.android.packageinstaller", true, true))))
        assertNull(SystemInstaller.pick(listOf(Candidate("web1n.stopapp", false, false))))
        assertNull(SystemInstaller.pick(emptyList()))
    }
}
