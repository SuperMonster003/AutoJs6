package org.autojs.plugin.debug.adapter.api

import org.autojs.plugin.common.api.PluginActions
import org.autojs.plugin.common.api.PluginCapabilityKeys
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugAdapterContractTest {

    @Test
    fun identityAndDiscoveryLiteralsAreStable() {
        assertEquals(PluginActions.INFO, DebugAdapterActions.INFO)
        assertEquals("org.autojs.plugin.DEBUG_ADAPTER", DebugAdapterActions.SERVICE_ACTION)
        assertEquals("debug-adapter", DebugAdapterActions.SERVICE_CATEGORY)
        assertEquals("org.autojs.permission.PLUGIN", DebugAdapterActions.PLUGIN_PERMISSION)
        assertEquals("org.autojs.plugin.debug.adapter.action.OPEN_SETTINGS", DebugAdapterActions.OPEN_SETTINGS)

        assertEquals("three-probe-debugger", DebugAdapterIds.PLUGIN_ID)
        assertEquals("debug-adapter", DebugAdapterIds.ENGINE)
        assertEquals("default", DebugAdapterIds.VARIANT_DEFAULT)
        assertEquals("io.github.supermonster003.autojs6.plugin.three.probe.debugger", DebugAdapterIds.DEFAULT_PACKAGE_NAME)
        assertEquals(6641L, DebugAdapterIds.REQUIRED_HOST_VERSION_CODE)

        assertEquals(PluginCapabilityKeys.REQUIRES_HOST_VERSION, DebugAdapterCapabilityKeys.REQUIRES_HOST_VERSION)
        assertEquals("debugAdapterContractVersion", DebugAdapterCapabilityKeys.CONTRACT_VERSION)
        assertEquals("debugAdapterEngines", DebugAdapterCapabilityKeys.ENGINES)
        assertEquals("debugAdapterFeatures", DebugAdapterCapabilityKeys.FEATURES)
    }

    @Test
    fun controlPlaneLiteralsMatchTheTemporaryPluginCopy() {
        // The plugin shipped these literals before P2.1 (roadmap P0.4); they must not move.
        assertEquals("statusState", C.KEY_STATUS_STATE)
        assertEquals("statusLastErrorCode", C.KEY_STATUS_LAST_ERROR_CODE)
        assertEquals("statusLastError", C.KEY_STATUS_LAST_ERROR)
        assertEquals("errorCode", C.KEY_ERROR_CODE)
        assertEquals("errorMessage", C.KEY_ERROR_MESSAGE)
        assertEquals(setOf("stopped", "starting", "running", "stopping", "failed"), C.STATES)
        assertEquals(
            setOf("unsupported_contract", "invalid_config", "port_in_use", "bind_failed", "already_open", "internal"),
            C.ERRORS,
        )
        assertEquals(8347, C.DEFAULT_DAP_PORT)
        assertEquals(8348, C.DEFAULT_RELAY_PORT)
    }

    @Test
    fun contractVersionAndPortsIncludeTheirBoundsAndRejectNeighbours() {
        assertEquals(1, C.CONTRACT_VERSION)
        assertTrue(C.supportsContractVersion(C.MIN_CONTRACT_VERSION))
        assertTrue(C.supportsContractVersion(C.MAX_CONTRACT_VERSION))
        assertFalse(C.supportsContractVersion(C.MIN_CONTRACT_VERSION - 1))
        assertFalse(C.supportsContractVersion(C.MAX_CONTRACT_VERSION + 1))

        assertTrue(C.isValidPort(C.MIN_PORT))
        assertTrue(C.isValidPort(C.MAX_PORT))
        assertFalse(C.isValidPort(C.MIN_PORT - 1))
        assertFalse(C.isValidPort(C.MAX_PORT + 1))
        assertTrue(C.isValidPort(C.DEFAULT_DAP_PORT))
        assertTrue(C.isValidPort(C.DEFAULT_RELAY_PORT))
        assertTrue(C.DEFAULT_DAP_PORT != C.DEFAULT_RELAY_PORT)

        assertTrue(C.isKnownState(C.STATE_FAILED))
        assertFalse(C.isKnownState("paused"))
        assertFalse(C.isKnownState(null))
        assertTrue(C.isActiveState(C.STATE_STARTING))
        assertTrue(C.isActiveState(C.STATE_RUNNING))
        assertFalse(C.isActiveState(C.STATE_STOPPING))
    }

    @Test
    fun closedSetsEqualTheirPrefixedConstants() {
        CLOSED_SETS.forEach { (prefix, set) ->
            val constants = ContractConstants.stringsWithPrefix(C::class.java, prefix)
            assertTrue("no constant with prefix $prefix", constants.isNotEmpty())
            assertEquals("values of $prefix are not unique", constants.size, constants.values.toSet().size)
            val expected = if (prefix == "DEBUG_ERROR_") constants.values.toSet() + C.ERROR_INTERNAL else constants.values.toSet()
            assertEquals("closed set of $prefix", expected, set)
        }
        assertEquals(C.ENGINES + C.LAUNCH_ENGINE_AUTO, C.LAUNCH_ENGINES)
        assertTrue(C.METHODS.containsAll(C.RESERVED_METHODS))
        assertTrue(C.FEATURES.containsAll(C.RESERVED_FEATURES))
        assertTrue(C.STOP_REASONS.contains(C.STOP_REASON_DATA_BREAKPOINT))
    }

    @Test
    fun everyStringConstantBelongsToAKeyFamilyOrAClosedSet() {
        val prefixes = CLOSED_SETS.keys + "KEY_" + "LAUNCH_ENGINE_"
        val orphans = ContractConstants.strings(C::class.java).keys.filter { name -> prefixes.none(name::startsWith) }
        assertEquals("constants outside every family", emptyList<String>(), orphans)
    }

    @Test
    fun bundleKeysAndJsonFieldsAreUnique() {
        val keys = ContractConstants.stringsWithPrefix(C::class.java, "KEY_").values.toList() +
            ContractConstants.strings(DebugAdapterCapabilityKeys::class.java).values
        assertEquals("duplicate Bundle key", keys.size, keys.toSet().size)

        val fields = ContractConstants.strings(DebugAdapterFields::class.java).values.toList()
        assertEquals("duplicate JSON field", fields.size, fields.toSet().size)
        fields.forEach { field -> assertTrue("field $field is not lowerCamelCase", Regex("[a-z][A-Za-z]*").matches(field)) }

        val methods = C.METHODS.toList()
        methods.forEach { method -> assertTrue("method $method", Regex("[a-z]+(\\.[a-z][A-Za-z]*)?").matches(method)) }
    }

    @Test
    fun ceilingsKeepTheirDecidedValues() {
        assertEquals(512 * 1024, C.MAX_INLINE_JSON_BYTES)
        assertEquals(8 * 1024 * 1024, C.MAX_PAYLOAD_BYTES)
        assertEquals(C.MAX_INLINE_JSON_BYTES, C.MAX_TUNNEL_FRAME_BYTES)
        assertEquals(4, C.MAX_SESSIONS)
        assertEquals(8, C.MAX_CONCURRENT_CALLS_PER_SESSION)
        assertEquals(100, C.MAX_VARIABLES_PAGE)
        assertEquals(4096, C.MAX_VALUE_BYTES)
        assertEquals(5000L, C.MAX_EVALUATE_TIMEOUT_MS)
        assertEquals(60_000L, C.DEFAULT_UI_THREAD_PAUSE_TIMEOUT_MS)
        assertEquals(600_000L, C.MAX_TARGET_WAIT_MS)
        assertTrue(C.CHILD_HOLD_TIMEOUT_MS < C.MAX_TARGET_WAIT_MS)
        assertTrue(C.MAX_OUTPUT_EVENT_BYTES < C.MAX_INLINE_JSON_BYTES)
    }

    private companion object {
        val CLOSED_SETS: Map<String, Set<String>> = linkedMapOf(
            "BIND_SCOPE_" to C.BIND_SCOPES,
            "START_REASON_" to C.START_REASONS,
            "STATE_" to C.STATES,
            "ERROR_" to C.ERRORS,
            "REASON_" to C.REASONS,
            "EVENT_" to C.EVENTS,
            "TUNNEL_FRAME_" to C.TUNNEL_FRAME_KINDS,
            "FEATURE_" to C.FEATURES,
            "ENGINE_" to C.ENGINES,
            "PROTOCOL_" to C.PROTOCOLS,
            "METHOD_" to C.METHODS,
            "DEBUG_ERROR_" to C.DEBUG_ERRORS,
            "DEBUG_EVENT_" to C.DEBUG_EVENTS,
            "TARGET_STATE_" to C.TARGET_STATES,
            "HOLD_REASON_" to C.HOLD_REASONS,
            "CONTROLLER_" to C.CONTROLLERS,
            "THREAD_ROLE_" to C.THREAD_ROLES,
            "THREAD_STATE_" to C.THREAD_STATES,
            "STOP_REASON_" to C.STOP_REASONS,
            "CONTINUE_REASON_" to C.CONTINUE_REASONS,
            "EXCEPTION_FILTER_" to C.EXCEPTION_FILTERS,
            "BREAK_MODE_" to C.BREAK_MODES,
            "EVALUATE_CONTEXT_" to C.EVALUATE_CONTEXTS,
            "VARIABLES_FILTER_" to C.VARIABLES_FILTERS,
            "SCOPE_KIND_" to C.SCOPE_KINDS,
            "SOURCE_ORIGIN_" to C.SOURCE_ORIGINS,
            "LANGUAGE_" to C.LANGUAGES,
            "FRAME_HINT_" to C.FRAME_HINTS,
            "OUTPUT_CATEGORY_" to C.OUTPUT_CATEGORIES,
            "OUTPUT_LEVEL_" to C.OUTPUT_LEVELS,
            "CHANGE_REASON_" to C.CHANGE_REASONS,
            "BREAKPOINT_REASON_" to C.BREAKPOINT_REASONS,
            "DATA_ACCESS_TYPE_" to C.DATA_ACCESS_TYPES,
            "NODE_WAIT_ACTION_" to C.NODE_WAIT_ACTIONS,
        )
    }
}
