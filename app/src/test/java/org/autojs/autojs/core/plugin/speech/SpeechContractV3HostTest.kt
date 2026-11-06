package org.autojs.autojs.core.plugin.speech

import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechResultKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The host side of contract version 3 (3-Macaw Speech roadmap P11.1.2 - P11.1.3, D193, D194, D198): the new features
 * count only from version 3 and only when declared, a plugin without them is refused with `FEATURE_UNAVAILABLE` before
 * any call, and the plugin's answers become the script values of `speech.resident`.
 * zh-CN: 契约版本 3 的宿主侧 (3-Macaw Speech 路线图 P11.1.2 - P11.1.3, D193, D194, D198): 新功能只从版本 3 起且只在声明时才算数, 不提供它们的
 * 插件在任何调用之前以 `FEATURE_UNAVAILABLE` 拒绝, 插件的应答转换为 `speech.resident` 的脚本值.
 */
class SpeechContractV3HostTest {

    private val v3Features = setOf(SpeechContract.FEATURE_PREPARE, SpeechContract.FEATURE_RESIDENT, SpeechContract.FEATURE_BACKGROUND_WAKE)

    @Test
    fun versionThreeFeaturesNeedVersionThreeAndADeclaration() {
        val v3 = SpeechPeer(3, v3Features)
        v3Features.forEach { assertTrue(it, v3.supports(it)) }
        // A version 2 plugin that lists them anyway does not offer them (D193). zh-CN: 照样列出它们的版本 2 插件并不提供 (D193).
        val v2 = SpeechPeer(2, v3Features)
        v3Features.forEach { assertFalse(it, v2.supports(it)) }
        // A version 3 plugin that does not declare them, such as 3-Macaw Speech 1.6.0 of P11.1, does not offer them.
        // zh-CN: 未声明它们的版本 3 插件 (例如 P11.1 的 3-Macaw Speech 1.6.0) 不提供.
        val bare = SpeechPeer(3, emptySet())
        v3Features.forEach { assertFalse(it, bare.supports(it)) }
        assertFalse(SpeechPeer.LEGACY.supports(SpeechContract.FEATURE_PREPARE))
    }

    @Test
    fun missingFeaturesFollowKeepLoadedAndBackground() {
        val bare = SpeechPeer(3, emptySet())
        assertEquals(emptyList<String>(), bare.missingFeatures(null))
        assertEquals(listOf(SpeechContract.FEATURE_PREPARE), bare.missingFeatures(30))
        assertEquals(listOf(SpeechContract.FEATURE_BACKGROUND_WAKE), bare.missingFeatures(null, background = true))
        assertEquals(
            listOf(SpeechContract.FEATURE_PREPARE, SpeechContract.FEATURE_BACKGROUND_WAKE),
            bare.missingFeatures(-1, background = true),
        )
        assertEquals(emptyList<String>(), SpeechPeer(3, v3Features).missingFeatures(-1, background = true))
    }

    @Test
    fun featureUnavailableNamesTheReason() {
        val old = SpeechPeer(2, setOf("speechSpeakers")).unavailable(SpeechContract.FEATURE_PREPARE, "speech.prepare")
        assertEquals(SpeechErrorCodes.FEATURE_UNAVAILABLE, old.code)
        assertTrue(old.error.message, old.error.message.contains("speech.prepare"))
        assertTrue(old.error.message, old.error.message.contains("version 2"))
        assertTrue(old.error.message, old.error.message.contains("version 3"))
        val undeclared = SpeechPeer(3, emptySet()).unavailable(SpeechContract.FEATURE_RESIDENT, "speech.resident.get")
        assertEquals(SpeechErrorCodes.FEATURE_UNAVAILABLE, undeclared.code)
        assertTrue(undeclared.error.message, undeclared.error.message.contains("does not declare \"${SpeechContract.FEATURE_RESIDENT}\""))
    }

    @Test
    fun residentAnswersBecomeScriptValues() {
        val config = SpeechBundles.residentConfig(
            mapOf(
                SpeechResultKeys.ENABLED to true,
                SpeechResultKeys.RULES to listOf(
                    mapOf(SpeechResultKeys.KEYWORD to "hello"),
                    mapOf(
                        SpeechResultKeys.KEYWORD to "run it",
                        SpeechResultKeys.ACTION to SpeechContract.RESIDENT_ACTION_SCRIPT,
                        SpeechResultKeys.SCRIPT to "/sdcard/a.js",
                        SpeechResultKeys.ARGUMENTS to "x",
                    ),
                ),
            ),
        )
        assertEquals(listOf(SpeechResultKeys.ENABLED, SpeechResultKeys.RULES), config.keys.toList())
        assertEquals(true, config[SpeechResultKeys.ENABLED])
        val rules = config[SpeechResultKeys.RULES] as List<*>
        assertEquals(mapOf(SpeechResultKeys.KEYWORD to "hello", SpeechResultKeys.ACTION to SpeechContract.RESIDENT_ACTION_OPEN), rules[0])
        assertEquals(listOf("keyword", "action", "script", "arguments"), (rules[1] as Map<*, *>).keys.toList())
        assertEquals(false, SpeechBundles.residentConfig(emptyMap())[SpeechResultKeys.ENABLED])

        assertEquals(
            mapOf(SpeechResultKeys.STARTED to true, SpeechResultKeys.RESTART_NEEDED to false),
            SpeechBundles.residentSwitch(mapOf(SpeechResultKeys.STARTED to true)),
        )

        val hit = SpeechBundles.residentHit(mapOf(SpeechResultKeys.KEYWORD to "hello", SpeechResultKeys.TIME_MILLIS to 12L))
        assertEquals(listOf("keyword", "action", "timeMillis"), hit.keys.toList())
        assertEquals(SpeechContract.RESIDENT_ACTION_OPEN, hit[SpeechResultKeys.ACTION])
        val matched = SpeechBundles.residentHit(
            mapOf(SpeechResultKeys.KEYWORD to "hello", SpeechResultKeys.MATCHED_TEXT to "hello there", SpeechResultKeys.TIME_MILLIS to 12L),
        )
        assertEquals(listOf("keyword", "matchedText", "action", "timeMillis"), matched.keys.toList())
    }
}
