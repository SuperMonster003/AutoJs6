package org.autojs.plugin.common.api

import org.junit.Assert.assertEquals
import org.junit.Test
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/** The wire names and limits of the plugin settings transfer protocol v1 (docs/settings/ROADMAP.md T22) never change. */
class AutoJs6PluginSettingsTransferContractTest {

    @Test
    fun wireNamesAndLimits() {
        assertEquals("org.autojs.plugin.contract.SETTINGS_TRANSFER", Contract.META_DATA_SETTINGS_TRANSFER)
        assertEquals(".autojs6.settings", Contract.AUTHORITY_SUFFIX)
        assertEquals("org.autojs.permission.PLUGIN", Contract.PLUGIN_PERMISSION)
        assertEquals(AutoJs6HostSettingsContract.PLUGIN_PERMISSION, Contract.PLUGIN_PERMISSION)
        assertEquals(1, Contract.PROTOCOL_VERSION)
        assertEquals("exportSettings", Contract.METHOD_EXPORT_SETTINGS)
        assertEquals("importSettings", Contract.METHOD_IMPORT_SETTINGS)
        assertEquals(
            listOf("protocolVersion", "hostPackageName", "hostVersionCode", "purpose", "payload"),
            Contract.run { listOf(KEY_PROTOCOL_VERSION, KEY_HOST_PACKAGE_NAME, KEY_HOST_VERSION_CODE, KEY_PURPOSE, KEY_PAYLOAD) },
        )
        assertEquals(
            listOf("entries", "sensitive", "written", "skipped", "restartNeeded", "error"),
            Contract.run { listOf(KEY_ENTRIES, KEY_SENSITIVE, KEY_WRITTEN, KEY_SKIPPED, KEY_RESTART_NEEDED, KEY_ERROR) },
        )
        assertEquals(listOf("export", "backup"), listOf(Contract.PURPOSE_EXPORT, Contract.PURPOSE_BACKUP))
        assertEquals(
            listOf("UNSUPPORTED_PROTOCOL", "INVALID_PAYLOAD", "NEWER_FORMAT", "TOO_LARGE", "BUSY", "FAILED"),
            Contract.run { listOf(ERROR_UNSUPPORTED_PROTOCOL, ERROR_INVALID_PAYLOAD, ERROR_NEWER_FORMAT, ERROR_TOO_LARGE, ERROR_BUSY, ERROR_FAILED) },
        )
        assertEquals("autojs6-plugin-settings", Contract.PAYLOAD_FORMAT)
        assertEquals(1, Contract.PAYLOAD_FORMAT_VERSION)
        assertEquals(
            listOf("format", "formatVersion", "packageName", "versionCode", "versionName", "exportedAt", "entries", "settings"),
            Contract.run {
                listOf(
                    PAYLOAD_KEY_FORMAT, PAYLOAD_KEY_FORMAT_VERSION, PAYLOAD_KEY_PACKAGE_NAME, PAYLOAD_KEY_VERSION_CODE,
                    PAYLOAD_KEY_VERSION_NAME, PAYLOAD_KEY_EXPORTED_AT, PAYLOAD_KEY_ENTRIES, PAYLOAD_KEY_SETTINGS,
                )
            },
        )
        assertEquals(
            listOf("t", "v", "bool", "int", "long", "float", "string", "stringSet", "json"),
            Contract.run { listOf(VALUE_KEY_TYPE, VALUE_KEY_VALUE, TYPE_BOOL, TYPE_INT, TYPE_LONG, TYPE_FLOAT, TYPE_STRING, TYPE_STRING_SET, TYPE_JSON) },
        )
        assertEquals(262144, Contract.MAX_PAYLOAD_BYTES)
        assertEquals(10000L, Contract.CALL_TIMEOUT_MILLIS)
        assertEquals("org.autojs.plugin.sample.autojs6.settings", Contract.authorityOf("org.autojs.plugin.sample"))
        assertEquals("content://org.autojs.plugin.sample.autojs6.settings", Contract.contentUriOf("org.autojs.plugin.sample"))
    }
}
