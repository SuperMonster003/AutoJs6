package org.autojs.plugin.debug.adapter.fake.service

import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.autojs.plugin.common.api.PluginCapabilityKeys
import org.autojs.plugin.common.api.PluginInfo
import org.autojs.plugin.debug.adapter.api.DebugAdapterCapabilityKeys
import org.autojs.plugin.debug.adapter.api.DebugAdapterIds
import org.autojs.plugin.debug.adapter.fake.FakeDebugAdapterFixture
import org.autojs.plugin.debug.adapter.fake.FakeDebugAdapterScenario
import org.autojs.plugin.debug.adapter.fake.FakeLoggedEvent
import java.io.ByteArrayOutputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import org.autojs.plugin.debug.adapter.api.DebugAdapterContract as C

/** Android-side assembly of the contract parcelables. */
internal object FakeDebugBundles {

    fun pluginInfo(scenario: FakeDebugAdapterScenario): PluginInfo = PluginInfo().apply {
        name = FakeDebugAdapterFixture.NAME
        description = FakeDebugAdapterFixture.DESCRIPTION
        instruction = null
        author = FakeDebugAdapterFixture.AUTHOR
        collaborators = null
        versionName = FakeDebugAdapterFixture.VERSION_NAME
        versionCode = FakeDebugAdapterFixture.VERSION_CODE
        versionDate = FakeDebugAdapterFixture.VERSION_DATE
        id = DebugAdapterIds.PLUGIN_ID
        engine = DebugAdapterIds.ENGINE
        variant = DebugAdapterIds.VARIANT_DEFAULT
        supportedAbis = emptyArray()
        capabilities = capabilities(scenario)
    }

    fun capabilities(scenario: FakeDebugAdapterScenario): Bundle = Bundle().apply {
        putLong(PluginCapabilityKeys.REQUIRES_HOST_VERSION, FakeDebugAdapterFixture.REQUIRED_HOST_VERSION)
        putInt(DebugAdapterCapabilityKeys.CONTRACT_VERSION, FakeDebugAdapterFixture.contractVersion(scenario, C.CONTRACT_VERSION))
        putStringArray(DebugAdapterCapabilityKeys.ENGINES, arrayOf(C.ENGINE_RHINO))
        // The optional parts of version 1 this fixture reads (roadmap T127). zh-CN: 本夹具读取的版本 1 可选部分 (路线图 T127).
        putStringArray(DebugAdapterCapabilityKeys.FEATURES, arrayOf(C.FEATURE_SOURCE_NAMES, C.FEATURE_NODE_CHILD_TARGETS))
        putBoolean(DebugAdapterCapabilityKeys.USER_STOPPED, false)
    }

    /** Validates the host's config bundle; returns the DAP and relay ports. */
    fun validatedPorts(config: Bundle?): Pair<Int, Int> {
        val bundle = config ?: throw IllegalArgumentException("${C.ERROR_INVALID_CONFIG}: config is required")
        val contractVersion = bundle.getInt(C.KEY_CONTRACT_VERSION, 0)
        if (!C.supportsContractVersion(contractVersion)) {
            throw IllegalArgumentException("${C.ERROR_UNSUPPORTED_CONTRACT}: config contract version $contractVersion")
        }
        val dap = bundle.getInt(C.KEY_SERVER_CONFIG_DAP_PORT, C.DEFAULT_DAP_PORT)
        val relay = bundle.getInt(C.KEY_SERVER_CONFIG_RELAY_PORT, C.DEFAULT_RELAY_PORT)
        if (dap !in C.MIN_PORT..C.MAX_PORT || relay !in C.MIN_PORT..C.MAX_PORT || dap == relay) {
            throw IllegalArgumentException("${C.ERROR_INVALID_CONFIG}: ports $dap / $relay")
        }
        return dap to relay
    }

    fun status(state: String, dapPort: Int, relayPort: Int, startedAt: Long, hostAvailable: Boolean): Bundle = Bundle().apply {
        putString(C.KEY_STATUS_STATE, state)
        putInt(C.KEY_CONTRACT_VERSION, C.CONTRACT_VERSION)
        putBoolean(C.KEY_STATUS_HOST_AVAILABLE, hostAvailable)
        if (state == C.STATE_RUNNING) {
            putInt(C.KEY_STATUS_DAP_PORT, dapPort)
            putInt(C.KEY_STATUS_RELAY_PORT, relayPort)
            putString(C.KEY_STATUS_BIND_SCOPE, C.BIND_SCOPE_LOOPBACK)
            putBoolean(C.KEY_STATUS_TOKEN_MODE, false)
            putStringArray(C.KEY_STATUS_ENDPOINTS, arrayOf("127.0.0.1:$dapPort"))
            putInt(C.KEY_STATUS_PAIRED_CLIENT_COUNT, 0)
            putInt(C.KEY_STATUS_ACTIVE_SESSION_COUNT, 0)
            putLong(C.KEY_STATUS_STARTED_AT, startedAt)
        }
    }

    /**
     * A broker request from a control frame; with [FakeDebugAdapterFixture.KEY_CALL_USE_PIPE] the arguments go through a
     * pipe whose write side is filled on [writePipe] (returned so the caller can close it on failure).
     */
    fun request(frame: Bundle, requestId: Long, writePipe: (ParcelFileDescriptor, ByteArray) -> Unit): Bundle = Bundle().apply {
        val method = frame.getString(FakeDebugAdapterFixture.KEY_CALL_METHOD)
            ?: throw IllegalArgumentException("${FakeDebugAdapterFixture.KEY_CALL_METHOD} is required")
        putLong(C.KEY_REQUEST_ID, requestId)
        putInt(C.KEY_REQUEST_SESSION_ID, frame.getInt(FakeDebugAdapterFixture.KEY_CALL_SESSION_ID, 1))
        putString(C.KEY_REQUEST_METHOD, method)
        putString(C.KEY_REQUEST_CLIENT_NAME, "debug-adapter-conformance")
        val arguments = frame.getString(FakeDebugAdapterFixture.KEY_CALL_ARGUMENTS_JSON)
        if (arguments != null && frame.getBoolean(FakeDebugAdapterFixture.KEY_CALL_USE_PIPE, false)) {
            val bytes = arguments.toByteArray(Charsets.UTF_8)
            val pipe = ParcelFileDescriptor.createPipe()
            putParcelable(C.KEY_REQUEST_ARGUMENTS_FD, pipe[0])
            putLong(C.KEY_PAYLOAD_BYTES, bytes.size.toLong())
            writePipe(pipe[1], bytes)
        } else if (arguments != null) {
            putString(C.KEY_REQUEST_ARGUMENTS_JSON, arguments)
        }
    }

    fun writeAll(fd: ParcelFileDescriptor, bytes: ByteArray) {
        FileOutputStream(fd.fileDescriptor).use { it.write(bytes) }
        fd.close()
    }

    /** The answer frame for [callId] from a broker response bundle; a piped result is read to the end here. */
    fun answer(callId: Long, response: Bundle?): Bundle = Bundle().apply {
        putLong(FakeDebugAdapterFixture.KEY_CALL_ID, callId)
        if (response == null) {
            putBoolean(FakeDebugAdapterFixture.KEY_RESPONSE_OK, false)
            putString(FakeDebugAdapterFixture.KEY_ERROR_CODE, C.ERROR_INTERNAL)
            putString(FakeDebugAdapterFixture.KEY_ERROR_MESSAGE, "no response bundle")
            return@apply
        }
        val ok = response.getBoolean(C.KEY_RESPONSE_OK, false)
        putBoolean(FakeDebugAdapterFixture.KEY_RESPONSE_OK, ok)
        if (!ok) {
            putString(FakeDebugAdapterFixture.KEY_ERROR_CODE, response.getString(C.KEY_ERROR_CODE))
            putString(FakeDebugAdapterFixture.KEY_ERROR_MESSAGE, response.getString(C.KEY_ERROR_MESSAGE))
            return@apply
        }
        @Suppress("DEPRECATION")
        val fd = response.getParcelable<ParcelFileDescriptor>(C.KEY_RESPONSE_RESULT_FD)
        if (fd != null) {
            putBoolean(FakeDebugAdapterFixture.KEY_RESPONSE_VIA_PIPE, true)
            putString(FakeDebugAdapterFixture.KEY_RESPONSE_JSON, readAll(fd, response.getLong(C.KEY_PAYLOAD_BYTES, -1L)))
        } else {
            putString(FakeDebugAdapterFixture.KEY_RESPONSE_JSON, response.getString(C.KEY_RESPONSE_RESULT_JSON) ?: "{}")
        }
    }

    private fun readAll(fd: ParcelFileDescriptor, expected: Long): String = fd.use {
        val out = ByteArrayOutputStream()
        FileInputStream(it.fileDescriptor).use { input -> input.copyTo(out) }
        val bytes = out.toByteArray()
        check(expected < 0 || bytes.size.toLong() == expected) { "piped result has ${bytes.size} bytes, expected $expected" }
        String(bytes, Charsets.UTF_8)
    }

    fun loggedEvent(event: Bundle): FakeLoggedEvent = FakeLoggedEvent(
        type = event.getString(C.KEY_DEBUG_EVENT_TYPE) ?: "?",
        sessionId = if (event.containsKey(C.KEY_DEBUG_EVENT_SESSION_ID)) event.getInt(C.KEY_DEBUG_EVENT_SESSION_ID) else null,
        sequence = event.getLong(C.KEY_DEBUG_EVENT_SEQUENCE, -1L),
        targetId = event.getString(C.KEY_DEBUG_EVENT_TARGET_ID),
        droppedCount = event.getInt(C.KEY_DEBUG_EVENT_DROPPED_COUNT, 0),
        bodyJson = event.getString(C.KEY_DEBUG_EVENT_BODY_JSON),
    )
}
