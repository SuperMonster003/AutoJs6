package org.autojs.autojs.core.accessibility.control

import android.os.Build
import android.os.IBinder
import android.os.Process
import androidx.annotation.Keep
import androidx.annotation.RequiresApi
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.lang.reflect.Method

/** Read-only ECM bridge for a Root app_process; no application startup or permission writes. */
@Keep
object RestrictedSettingsEcmProbe {
    private const val MAIN_CLASS = "org.autojs.autojs.core.accessibility.control.RestrictedSettingsEcmProbe"
    private const val PREFIX = "AUTOJS6_ECM_RESTRICTED="
    // ECM identifies accessibility by its app-op string.
    private const val ACCESSIBILITY_SETTING = "android:bind_accessibility_service"

    @JvmStatic
    fun main(args: Array<String>) {
        val restricted = runCatching {
            if (Build.VERSION.SDK_INT < RestrictedSettings.ECM_SDK || Process.myUid() !in setOf(0, 2000) || args.size != 2) return@runCatching null
            val user = args[1].toInt()
            RestrictedSettings.readCommand(args[0], user) // Validate the closed target syntax.
            val manager = Class.forName("android.os.ServiceManager")
            val binder = methods(manager).first { it.name == "getService" && it.parameterCount == 1 }
                .invoke(null, "ecm_enhanced_confirmation") as? IBinder ?: return@runCatching null
            query(binder, args[0], user)
        }.getOrNull()
        println(PREFIX + (restricted?.toString() ?: "unknown"))
    }

    fun command(apkPath: String, packageName: String, userId: Int): String {
        require(apkPath.isNotBlank() && apkPath.none { it.code == 0 })
        RestrictedSettings.readCommand(packageName, userId)
        return "CLASSPATH=${quote(apkPath)} /system/bin/app_process /system/bin $MAIN_CLASS ${quote(packageName)} $userId"
    }

    private fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"

    fun parse(output: String?): Boolean? = output?.lineSequence()?.map(String::trim)
        ?.filter { it.startsWith(PREFIX) }?.toList()?.singleOrNull()?.removePrefix(PREFIX)?.toBooleanStrictOrNull()

    @RequiresApi(35)
    fun query(binder: IBinder, packageName: String, userId: Int): Boolean? = runCatching {
        val type = Class.forName("android.app.ecm.IEnhancedConfirmationManager")
        val stub = Class.forName("android.app.ecm.IEnhancedConfirmationManager\$Stub")
        val asInterface = methods(stub).first { it.name == "asInterface" }
        val query = methods(type).first { it.name == "isRestricted" && it.parameterCount == 3 }
        query.invoke(asInterface.invoke(null, binder), packageName, ACCESSIBILITY_SETTING, userId) as Boolean
    }.getOrNull()

    @RequiresApi(35)
    private fun methods(type: Class<*>) = HiddenApiBypass.getDeclaredMethods(type).filterIsInstance<Method>()
}
