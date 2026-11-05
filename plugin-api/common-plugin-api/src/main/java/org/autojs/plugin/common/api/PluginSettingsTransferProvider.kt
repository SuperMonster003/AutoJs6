package org.autojs.plugin.common.api

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import kotlin.system.exitProcess
import org.autojs.plugin.common.api.AutoJs6PluginSettingsTransferContract as Contract

/**
 * The plugin side of the plugin settings transfer protocol v1 ([AutoJs6PluginSettingsTransferContract],
 * docs/dev/plugin-settings-transfer-protocol-v1.md).
 *
 * A plugin subclasses it, implements [exportSettings] and [importSettings], and declares it in its manifest:
 *
 * ```xml
 * <provider
 *     android:name=".SettingsTransferProvider"
 *     android:authorities="${applicationId}.autojs6.settings"
 *     android:exported="true"
 *     android:permission="org.autojs.permission.PLUGIN" />
 * <meta-data
 *     android:name="org.autojs.plugin.contract.SETTINGS_TRANSFER"
 *     android:value="1" />
 * ```
 *
 * [call] checks the caller before anything else (a package name, and [Contract.PLUGIN_PERMISSION], which
 * `android:permission` does not enforce for `call`; otherwise [SecurityException]), checks the protocol version,
 * builds and checks the payload envelope, enforces [Contract.MAX_PAYLOAD_BYTES], and maps exceptions to error codes:
 * [PluginSettingsTransferException] to its code, a `JSONException` of [importSettings] to
 * [Contract.ERROR_INVALID_PAYLOAD], a [SecurityException] is thrown on to the caller, anything else is logged and
 * answered with [Contract.ERROR_FAILED]. The provider serves no other method: [query], [getType] and [insert] return
 * null, [update] and [delete] throw [UnsupportedOperationException].
 *
 * Both abstract methods run on a Binder thread of the plugin, must return within [Contract.CALL_TIMEOUT_MILLIS] and
 * must not show any UI. [SharedPreferencesSettingsTransfer] implements them for SharedPreferences.
 */
abstract class PluginSettingsTransferProvider : ContentProvider() {

    /**
     * What AutoJs6 asked: who called and why. [purpose] is [Contract.PURPOSE_EXPORT] or [Contract.PURPOSE_BACKUP] for
     * [exportSettings] (as the host sent it), and since common-plugin-api 1.1.1 [Contract.PURPOSE_IMPORT] or
     * [Contract.PURPOSE_UNDO] for [importSettings] (an older host sends none, read as an import); it was null for
     * imports in 1.1.0. A plugin that ignores it behaves as before.
     */
    class Request(
        val hostPackageName: String,
        val hostVersionCode: Long,
        val purpose: String?,
    ) {
        /**
         * True when [importSettings] is called by "Undo last import": the document is the internal backup AutoJs6 took
         * on this device just before that import, not an archive from elsewhere.
         */
        val isUndo: Boolean
            get() = purpose == Contract.PURPOSE_UNDO
    }

    /**
     * The plugin's settings for [exportSettings]: [settings] becomes the `settings` member of the payload, [entries]
     * is the number of entries it holds ("N items" in the wizards), [sensitive] is true when it holds secrets (tokens,
     * passwords, API keys, pairing keys), which makes AutoJs6 seal the document in the archive; a plugin may instead
     * leave its secrets out and answer false.
     */
    class Exported @JvmOverloads constructor(
        val settings: JSONObject,
        val entries: Int,
        val sensitive: Boolean = false,
    ) {
        init {
            require(entries >= 0) { "entries must not be negative: $entries" }
        }
    }

    /** The envelope of the document handed to [importSettings]: the plugin version that wrote it, for migrations. */
    class Source(
        val packageName: String,
        val versionCode: Long?,
        val versionName: String?,
        val exportedAt: String?,
    )

    /**
     * What [importSettings] did: [written] entries taken, [skipped] entries left as they were (unknown, invalid, of a
     * newer schema), [restartNeeded] when some entries apply only after the plugin restarts.
     */
    class Imported @JvmOverloads constructor(
        val written: Int,
        val skipped: Int,
        val restartNeeded: Boolean = false,
    ) {
        init {
            require(written >= 0 && skipped >= 0) { "written and skipped must not be negative: $written, $skipped" }
        }
    }

    /**
     * When true, the plugin process exits about [RESTART_DELAY_MILLIS] after it answered an import whose result has
     * `restartNeeded`, unless an activity of the plugin is in the foreground ([hasForegroundActivity]); AutoJs6 only
     * tells the user that the plugin applies some settings after a restart and never restarts it. False by default.
     */
    protected open val restartProcessAfterImport: Boolean
        get() = false

    /**
     * The settings the user chose, not caches, records of this device, downloaded files, models or history. The
     * document must not depend on [Request.purpose]. Throw [PluginSettingsTransferException] for a contract error
     * code.
     */
    @Throws(Exception::class)
    protected abstract fun exportSettings(request: Request): Exported

    /**
     * Takes [settings] (the `settings` member of a document [exportSettings] returned, on this or another device, by
     * this or another version of the plugin; the envelope has already been checked): leniently, counting unknown or
     * invalid entries as skipped, keeping keys the document does not mention, writing all entries at once, safe to
     * repeat with the same document. [Request.isUndo] tells "Undo last import" (the document came from this device just
     * before that import) from an import of an archive; a plugin that refuses some entries of an archive may take them
     * back on an undo. Throw [PluginSettingsTransferException] for a contract error code.
     */
    @Throws(Exception::class)
    protected abstract fun importSettings(settings: JSONObject, source: Source, request: Request): Imported

    /**
     * Whether an activity of the plugin is started (visible), as seen by the activity lifecycle callbacks registered
     * in [onCreate] for the provider's process. Override it when the plugin's activities run in another process.
     */
    protected open fun hasForegroundActivity(): Boolean = ForegroundActivities.started > 0

    /** Registers the activity tracking of [hasForegroundActivity]; an override must call super. */
    override fun onCreate(): Boolean {
        (context?.applicationContext as? Application)?.let(ForegroundActivities::register)
        return true
    }

    final override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: throw IllegalStateException("The provider is not attached")
        val engine = PluginSettingsTransferEngine(
            identity = { identityOf(context) },
            exporter = { request -> exportSettings(request) },
            importer = { settings, source, request -> importSettings(settings, source, request) },
            log = { message, throwable -> Log.w(TAG, message, throwable) },
        )
        val callingPackage = callingPackage
        val permitted = context.checkCallingPermission(Contract.PLUGIN_PERMISSION) == PackageManager.PERMISSION_GRANTED
        val result = engine.call(method, callingPackage, permitted, readExtras(extras)) ?: return null
        if (method == Contract.METHOD_IMPORT_SETTINGS && engine.shouldRestart(result, restartProcessAfterImport)) {
            scheduleRestart()
        }
        return toBundle(result)
    }

    final override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    final override fun getType(uri: Uri): String? = null

    final override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    final override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("The plugin settings transfer provider serves call() only")

    final override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("The plugin settings transfer provider serves call() only")

    private fun scheduleRestart() {
        Handler(Looper.getMainLooper()).postDelayed({
            if (!hasForegroundActivity()) {
                Log.i(TAG, "Restarting the plugin process after an import of settings")
                exitProcess(0)
            }
        }, RESTART_DELAY_MILLIS)
    }

    private fun identityOf(context: Context): PluginSettingsTransferEngine.Identity {
        val packageName = context.packageName
        val info = runCatching { context.packageManager.getPackageInfo(packageName, 0) }.getOrNull()
        val versionCode = when {
            info == null -> 0L
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> info.longVersionCode
            else -> @Suppress("DEPRECATION") info.versionCode.toLong()
        }
        return PluginSettingsTransferEngine.Identity(packageName, versionCode, info?.versionName)
    }

    @Suppress("DEPRECATION")
    private fun readExtras(extras: Bundle?): PluginSettingsTransferEngine.CallExtras {
        if (extras == null) return PluginSettingsTransferEngine.CallExtras()
        return PluginSettingsTransferEngine.CallExtras(
            protocolVersion = (extras.get(Contract.KEY_PROTOCOL_VERSION) as? Int),
            hostPackageName = extras.get(Contract.KEY_HOST_PACKAGE_NAME) as? String,
            hostVersionCode = (extras.get(Contract.KEY_HOST_VERSION_CODE) as? Number)?.toLong(),
            purpose = extras.get(Contract.KEY_PURPOSE) as? String,
            payload = extras.get(Contract.KEY_PAYLOAD) as? String,
        )
    }

    private fun toBundle(result: PluginSettingsTransferEngine.CallResult) = Bundle().apply {
        putInt(Contract.KEY_PROTOCOL_VERSION, result.protocolVersion)
        result.payload?.let { putString(Contract.KEY_PAYLOAD, it) }
        result.entries?.let { putInt(Contract.KEY_ENTRIES, it) }
        result.sensitive?.let { putBoolean(Contract.KEY_SENSITIVE, it) }
        result.written?.let { putInt(Contract.KEY_WRITTEN, it) }
        result.skipped?.let { putInt(Contract.KEY_SKIPPED, it) }
        result.restartNeeded?.let { putBoolean(Contract.KEY_RESTART_NEEDED, it) }
        result.error?.let { putString(Contract.KEY_ERROR, it) }
    }

    /** Started activities of this process, counted by lifecycle callbacks registered once. */
    private object ForegroundActivities : Application.ActivityLifecycleCallbacks {

        @Volatile
        var started = 0
            private set

        private var registered = false

        @Synchronized
        fun register(application: Application) {
            if (registered) return
            registered = true
            application.registerActivityLifecycleCallbacks(this)
        }

        @Synchronized
        override fun onActivityStarted(activity: Activity) {
            started++
        }

        @Synchronized
        override fun onActivityStopped(activity: Activity) {
            if (started > 0) started--
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    companion object {

        private const val TAG = "PluginSettingsTransfer"

        /** Delay between answering an import and exiting the process ([restartProcessAfterImport]). */
        const val RESTART_DELAY_MILLIS = 500L
    }
}
