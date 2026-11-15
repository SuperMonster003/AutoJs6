package org.autojs.autojs.project

import com.google.gson.JsonObject
import com.google.gson.JsonPrimitive
import com.google.gson.annotations.SerializedName
import org.autojs.autojs.annotation.SerializedNameCompatible
import org.autojs.autojs.annotation.SerializedNameCompatible.With
import org.autojs.autojs.app.GlobalAppContext
import org.autojs.autojs6.R
import java.util.LinkedHashMap

/**
 * Created by Stardust on Jan 25, 2018.
 * Created by SuperMonster003 on Jan 15, 2025.
 * Modified by SuperMonster003 as of Mar 8, 2026.
 * Modified by JetBrains AI Assistant (GPT-5.3-Codex (xhigh)) as of Mar 9, 2026.
 */
class LaunchConfig : FuzzyDeserializer.OriginalJsonKeyAware {

    @Transient
    private val mContext = GlobalAppContext.get()
    @Transient
    private val mOriginalJsonKeys = LinkedHashMap<String, String>()
    @Transient
    private val mReversedJsonKeys = HashSet<String>()

    @SerializedName("logsVisible")
    @field:SerializedNameCompatible(
        With(value = "showLogs"),
        With(value = "hideLogs", target = ["AutoJs4", "AutoX"], isReversed = true),
        With(value = "displayLogs"),
    )
    var isLogsVisible = true

    @SerializedName("splashVisible")
    @field:SerializedNameCompatible(
        With(value = "showSplash"),
        With(value = "hideSplash", isReversed = true),
        With(value = "displaySplash", target = ["AutoX"]),
    )
    var isSplashVisible = true

    @SerializedName("launcherVisible")
    @field:SerializedNameCompatible(
        With(value = "showLauncher"),
        With(value = "hideLauncher", target = ["AutoX"], isReversed = true),
        With(value = "displayLauncher"),
    )
    var isLauncherVisible = true

    @SerializedName("logShortcutVisible")
    @field:SerializedNameCompatible(
        With(value = "showLogShortcut"),
        With(value = "hideLogShortcut", isReversed = true),
        With(value = "displayLogShortcut"),
    )
    var isLogShortcutVisible = false

    @SerializedName("settingsShortcutVisible")
    @field:SerializedNameCompatible(
        With(value = "showSettingsShortcut"),
        With(value = "hideSettingsShortcut", isReversed = true),
        With(value = "displaySettingsShortcut"),
    )
    var isSettingsShortcutVisible = false

    @SerializedName("runOnBoot")
    @field:SerializedNameCompatible(
        With(value = "bootRun"),
        With(value = "autoRunOnBoot"),
        With(value = "bootAutoStart"),
        With(value = "autoStartOnBoot"),
    )
    var isRunOnBoot = false

    @SerializedName("requiresSharedStorage")
    var requiresSharedStorage = false

    @SerializedName("slug")
    @field:SerializedNameCompatible(
        With(value = "slugText"),
        With(value = "splashText", target = ["AutoX"]),
    )
    var slug = mContext.getString(R.string.text_powered_by_autojs)

    override fun recordOriginalJsonKey(canonicalKey: String, originalKey: String) {
        recordOriginalJsonKey(canonicalKey, originalKey, false)
    }

    override fun recordOriginalJsonKey(canonicalKey: String, originalKey: String, isReversed: Boolean) {
        // The last recorded key wins, so a later non-reversed key clears the reversed mark.
        // zh-CN: 以最后记录的 key 为准, 之后记录的非反向 key 会清除反向标记.
        mOriginalJsonKeys[canonicalKey] = originalKey
        if (isReversed) mReversedJsonKeys.add(canonicalKey) else mReversedJsonKeys.remove(canonicalKey)
    }

    fun applyOriginalJsonKeys(json: JsonObject, detectConflicts: Boolean) {
        mOriginalJsonKeys.forEach { (canonicalKey, originalKey) ->
            if (canonicalKey == originalKey) {
                return@forEach
            }
            if (!json.has(canonicalKey)) {
                return@forEach
            }
            if (json.has(originalKey)) {
                if (detectConflicts) {
                    throw IllegalStateException("Conflicting keys when serializing launchConfig: \"$canonicalKey\" and \"$originalKey\"")
                }
                json.remove(canonicalKey)
                return@forEach
            }
            val value = json.remove(canonicalKey)
            // A reversed alias (e.g. hideLogs) holds the negation of the canonical value (issue #596).
            // zh-CN: 反向别名 (例如 hideLogs) 保存的是 canonical 值的取反 (issue #596).
            val isReversedBoolean = canonicalKey in mReversedJsonKeys && value.isJsonPrimitive && value.asJsonPrimitive.isBoolean
            json.add(originalKey, if (isReversedBoolean) JsonPrimitive(!value.asBoolean) else value)
        }
    }

    /**
     * The recorded keys written differently from their canonical keys (canonical key -> original key), see [ProjectConfig.getAliasKeys] (D16).
     * zh-CN: 写法与规范键不同的已记录键 (规范键 -> 原键), 见 [ProjectConfig.getAliasKeys] (D16).
     */
    fun aliasedJsonKeys(): Map<String, String> = mOriginalJsonKeys.filter { (canonicalKey, originalKey) -> canonicalKey != originalKey }

    /**
     * Forgets the recorded original keys, so that serialization writes canonical keys from now on (D16).
     * zh-CN: 清除记录的原键名, 此后序列化只写规范键 (D16).
     */
    fun forgetOriginalJsonKeys() {
        mOriginalJsonKeys.clear()
        mReversedJsonKeys.clear()
    }

}
