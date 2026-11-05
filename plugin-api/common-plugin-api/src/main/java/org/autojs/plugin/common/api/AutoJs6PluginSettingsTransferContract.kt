package org.autojs.plugin.common.api

/**
 * Plugin settings transfer protocol v1 (docs/dev/plugin-settings-transfer-protocol-v1.md, normative since
 * common-plugin-api 1.1.0): an official plugin hands its own settings to AutoJs6 as one JSON document when the user
 * exports the AutoJs6 settings ([METHOD_EXPORT_SETTINGS]) and takes such a document back when the user imports them
 * ([METHOD_IMPORT_SETTINGS]).
 *
 * The plugin declares the application meta-data [META_DATA_SETTINGS_TRANSFER] with the highest protocol version it
 * serves and exports a ContentProvider with the authority `<packageName>`[AUTHORITY_SUFFIX], declared with
 * `android:permission="org.autojs.permission.PLUGIN"` ([PLUGIN_PERMISSION]). AutoJs6 calls it with
 * `ContentResolver.call()` from a worker thread, at most [CALL_TIMEOUT_MILLIS] per call, with payloads of at most
 * [MAX_PAYLOAD_BYTES]. [PluginSettingsTransferProvider] implements the plugin side.
 *
 * This is the reverse direction of [AutoJs6HostSettingsContract], where AutoJs6 exposes the provider.
 */
object AutoJs6PluginSettingsTransferContract {

    /** Application meta-data (`Int`): the highest protocol version the plugin serves, `1` for this contract. */
    const val META_DATA_SETTINGS_TRANSFER = "org.autojs.plugin.contract.SETTINGS_TRANSFER"

    /** Suffix of the provider authority: `<packageName>.autojs6.settings`. */
    const val AUTHORITY_SUFFIX = ".autojs6.settings"

    /** The permission that protects the provider and that the calling AutoJs6 holds. */
    const val PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN"

    /** Version of the request and result Bundles. */
    const val PROTOCOL_VERSION = 1

    const val METHOD_EXPORT_SETTINGS = "exportSettings"
    const val METHOD_IMPORT_SETTINGS = "importSettings"

    // Request keys.
    /** `Int`, in every request and every result. */
    const val KEY_PROTOCOL_VERSION = "protocolVersion"
    /** `String`: application id of the calling AutoJs6. */
    const val KEY_HOST_PACKAGE_NAME = "hostPackageName"
    /** `Long`: version code of the calling AutoJs6. */
    const val KEY_HOST_VERSION_CODE = "hostVersionCode"
    /**
     * `String`, why AutoJs6 calls: for [METHOD_EXPORT_SETTINGS] [PURPOSE_EXPORT] or [PURPOSE_BACKUP]; for
     * [METHOD_IMPORT_SETTINGS] (optional, since common-plugin-api 1.1.1) [PURPOSE_IMPORT] or [PURPOSE_UNDO], absent or
     * any other value read as [PURPOSE_IMPORT].
     */
    const val KEY_PURPOSE = "purpose"
    /** `String`: the payload document, in the result of an export and in the request of an import. */
    const val KEY_PAYLOAD = "payload"

    // Result keys.
    /** `Int`, export result: number of entries the document holds, shown by the wizards as "N items". */
    const val KEY_ENTRIES = "entries"
    /** `Boolean`, export result: the document holds secrets, AutoJs6 seals it in the archive. */
    const val KEY_SENSITIVE = "sensitive"
    /** `Int`, import result: entries taken. */
    const val KEY_WRITTEN = "written"
    /** `Int`, import result: entries left as they were. */
    const val KEY_SKIPPED = "skipped"
    /** `Boolean`, import result: some entries apply only after the plugin restarts. */
    const val KEY_RESTART_NEEDED = "restartNeeded"
    /** `String`: one of the `ERROR_*` codes, present only on failure. */
    const val KEY_ERROR = "error"

    /** Purpose of an archive the user saves (the export wizard, the script API). */
    const val PURPOSE_EXPORT = "export"
    /** Purpose of an internal backup (before an import, periodic backups). */
    const val PURPOSE_BACKUP = "backup"
    /** Import purpose (since common-plugin-api 1.1.1): a document of an archive the user imports, the default. */
    const val PURPOSE_IMPORT = "import"
    /**
     * Import purpose (since common-plugin-api 1.1.1): "Undo last import" hands back the document of the internal
     * backup AutoJs6 took on this device just before that import ([PURPOSE_BACKUP]), so a plugin may take settings it
     * refuses from an archive, such as a permission the user granted on this device.
     */
    const val PURPOSE_UNDO = "undo"

    /** The request's protocol version is not one the plugin serves. */
    const val ERROR_UNSUPPORTED_PROTOCOL = "UNSUPPORTED_PROTOCOL"
    /** The import document cannot be read as a whole. */
    const val ERROR_INVALID_PAYLOAD = "INVALID_PAYLOAD"
    /** The import document is of a newer format or plugin schema, and nothing could be taken. */
    const val ERROR_NEWER_FORMAT = "NEWER_FORMAT"
    /** The document exceeds [MAX_PAYLOAD_BYTES]. */
    const val ERROR_TOO_LARGE = "TOO_LARGE"
    /** The plugin cannot export or import now; AutoJs6 may retry once. */
    const val ERROR_BUSY = "BUSY"
    /** Any other failure. */
    const val ERROR_FAILED = "FAILED"

    // Payload document.
    const val PAYLOAD_FORMAT = "autojs6-plugin-settings"
    const val PAYLOAD_FORMAT_VERSION = 1
    const val PAYLOAD_KEY_FORMAT = "format"
    const val PAYLOAD_KEY_FORMAT_VERSION = "formatVersion"
    const val PAYLOAD_KEY_PACKAGE_NAME = "packageName"
    const val PAYLOAD_KEY_VERSION_CODE = "versionCode"
    const val PAYLOAD_KEY_VERSION_NAME = "versionName"
    const val PAYLOAD_KEY_EXPORTED_AT = "exportedAt"
    const val PAYLOAD_KEY_ENTRIES = "entries"
    const val PAYLOAD_KEY_SETTINGS = "settings"

    // Typed values of the recommended `settings` shape: store name -> key -> { "t": tag, "v": value }.
    const val VALUE_KEY_TYPE = "t"
    const val VALUE_KEY_VALUE = "v"
    const val TYPE_BOOL = "bool"
    const val TYPE_INT = "int"
    const val TYPE_LONG = "long"
    const val TYPE_FLOAT = "float"
    const val TYPE_STRING = "string"
    const val TYPE_STRING_SET = "stringSet"
    const val TYPE_JSON = "json"

    /** Limit of a payload in UTF-8 bytes (256 KiB). */
    const val MAX_PAYLOAD_BYTES = 262144

    /** Time AutoJs6 waits for one call. */
    const val CALL_TIMEOUT_MILLIS = 10000L

    /** The provider authority of [packageName]. */
    @JvmStatic
    fun authorityOf(packageName: String): String = packageName + AUTHORITY_SUFFIX

    /** The content URI string of the provider of [packageName], for `Uri.parse`. */
    @JvmStatic
    fun contentUriOf(packageName: String): String = "content://" + authorityOf(packageName)
}
