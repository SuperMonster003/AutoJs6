package org.autojs.autojs.apkbuilder.template

import org.autojs.plugin.apkbuilder.template.ApkBuilderTemplateCapabilityKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * docs/inrt-slim/ROADMAP.md P1.5, P2.6, P3.3: the build page shows an option only when the APK Builder plugin
 * advertises it (contract `build-options-contract.md` in the board notes).
 */
class ApkBuildOptionCapabilitiesTest {

    @Test
    fun keysMatchTheContract() {
        assertEquals("supportsProjectLocales", ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_LOCALES)
        assertEquals("supportsProjectServiceDeclarations", ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_SERVICE_DECLARATIONS)
        assertEquals("supportsDexCompilerAddon", ApkBuilderTemplateCapabilityKeys.SUPPORTS_DEX_COMPILER_ADDON)
    }

    @Test
    fun missingFlagsShowNothing() {
        val none = ApkBuildOptionCapabilities.from { null }
        assertEquals(ApkBuildOptionCapabilities.NONE, none)
        assertFalse(none.any)
    }

    @Test
    fun eachFlagIsReadOnItsOwn() {
        val values = mapOf<String, Any?>(
            ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_LOCALES to true,
            ApkBuilderTemplateCapabilityKeys.SUPPORTS_PROJECT_SERVICE_DECLARATIONS to "false",
            ApkBuilderTemplateCapabilityKeys.SUPPORTS_DEX_COMPILER_ADDON to null,
        )
        val capabilities = ApkBuildOptionCapabilities.from { values[it] }
        assertTrue(capabilities.projectLocales)
        assertFalse(capabilities.serviceDeclarations)
        assertFalse(capabilities.dexCompilerAddon)
        assertTrue(capabilities.any)
    }

    @Test
    fun booleanLikeValuesAreAccepted() {
        assertTrue(ApkBuildOptionCapabilities.coerceBoolean("TRUE "))
        assertTrue(ApkBuildOptionCapabilities.coerceBoolean(1))
        assertFalse(ApkBuildOptionCapabilities.coerceBoolean(0L))
        assertFalse(ApkBuildOptionCapabilities.coerceBoolean("no"))
        assertFalse(ApkBuildOptionCapabilities.coerceBoolean(Any()))
    }
}
