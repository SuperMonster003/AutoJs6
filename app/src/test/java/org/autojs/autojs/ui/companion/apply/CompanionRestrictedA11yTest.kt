package org.autojs.autojs.ui.companion.apply

import org.autojs.autojs.core.accessibility.control.RestrictedSettings
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When the result page tells about restricted settings of an accessibility plugin (companion Q23 B, T40); sources as measured in P5.2. */
class CompanionRestrictedA11yTest {

    private fun judge(sdk: Int = 35, service: Boolean = true, enabled: Boolean = false, source: Int?) =
        CompanionRestrictedA11y.isLikelyRestricted(sdk, service, enabled, source)

    @Test
    fun `a plugin installed from a file with a service that is off is named, the others are not`() {
        // HyperOS installer and 3-Setup Installer through Shizuku record a local file: restricted on the tablet and the Redmi.
        assertTrue(judge(source = RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertTrue(judge(sdk = 33, source = RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertTrue(judge(source = RestrictedSettings.PACKAGE_SOURCE_DOWNLOADED_FILE))
        // ColorOS installer records no source and does not restrict; an app store does not either.
        assertFalse(judge(source = RestrictedSettings.PACKAGE_SOURCE_UNSPECIFIED))
        assertFalse(judge(source = RestrictedSettings.PACKAGE_SOURCE_STORE))
        assertFalse(judge(source = null))
        // Below Android 13, without an accessibility service, or with the service already on: nothing to tell.
        assertFalse(judge(sdk = 32, source = RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertFalse(judge(service = false, source = RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
        assertFalse(judge(enabled = true, source = RestrictedSettings.PACKAGE_SOURCE_LOCAL_FILE))
    }
}
