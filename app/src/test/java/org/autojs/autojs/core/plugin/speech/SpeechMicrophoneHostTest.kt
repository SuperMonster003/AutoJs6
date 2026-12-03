package org.autojs.autojs.core.plugin.speech

import org.autojs.plugin.speech.api.SpeechContract
import org.autojs.plugin.speech.api.SpeechErrorCodes
import org.autojs.plugin.speech.api.SpeechResultKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The host side of microphone contention (3-Macaw Speech roadmap P15.4, D273 - D281): `MICROPHONE_BUSY` is a known code
 * with its own message, calls are stamped version 3 for a plugin of version 3 so it may send that code, `autoYield`
 * needs `speechAutoYield` only when it is true, and the resident answers carry `paused` / `autoYield` only when the
 * plugin gives them.
 * zh-CN: 麦克风占用的宿主侧 (3-Macaw Speech 路线图 P15.4, D273 - D281): `MICROPHONE_BUSY` 是已知错误码并有自己的信息, 对版本 3 的插件调用标为
 * 版本 3 以便它发送该错误码, `autoYield` 只在为 true 时需要 `speechAutoYield`, 常驻应答只在插件给出时才带 `paused` / `autoYield`.
 */
class SpeechMicrophoneHostTest {

    private val microphone = setOf(SpeechContract.FEATURE_PAUSE, SpeechContract.FEATURE_AUTO_YIELD)

    @Test
    fun microphoneBusyIsKnownAndHasItsOwnMessage() {
        assertTrue(SpeechErrorCodes.isKnown(SpeechErrorCodes.MICROPHONE_BUSY))
        val error = SpeechErrorMapper.normalize(SpeechErrorCodes.MICROPHONE_BUSY, null)
        assertEquals(SpeechErrorCodes.MICROPHONE_BUSY, error.code)
        assertTrue(error.message, error.message.contains("another app is recording"))
        // SESSION_BUSY stays the plugin's own sessions (D272). zh-CN: SESSION_BUSY 仍表示插件自己的会话 (D272).
        assertFalse(SpeechErrorMapper.defaultMessage(SpeechErrorCodes.SESSION_BUSY).contains("another app"))
        assertEquals(SpeechErrorCodes.MICROPHONE_BUSY, SpeechErrorMapper.encoded(IllegalStateException("MICROPHONE_BUSY: held by a call"))?.code)
    }

    @Test
    fun callsOfAVersionThreePluginAreStampedVersionThree() {
        // D274: the plugin sends MICROPHONE_BUSY only to calls of version 3. zh-CN: 插件只向版本 3 的调用发送 MICROPHONE_BUSY.
        assertEquals(SpeechContract.CALL_VERSION_3, SpeechBundles.callVersion(null, false, SpeechContract.CALL_VERSION_3))
        assertEquals(SpeechContract.CALL_VERSION_1, SpeechBundles.callVersion(null, false, SpeechContract.CALL_VERSION_1))
        assertEquals(SpeechContract.CALL_VERSION_1, SpeechBundles.callVersion(null, false, 2))
        // keepLoaded and background still need version 3 whatever the plugin is. zh-CN: keepLoaded 与 background 照旧需要版本 3.
        assertEquals(SpeechContract.CALL_VERSION_3, SpeechBundles.callVersion(5, false, SpeechContract.CALL_VERSION_1))
        assertEquals(SpeechContract.CALL_VERSION_3, SpeechBundles.callVersion(null, true, 2))
    }

    @Test
    fun autoYieldNeedsTheFeatureOnlyWhenTrue() {
        val old = SpeechPeer(3, setOf(SpeechContract.FEATURE_PREPARE, SpeechContract.FEATURE_RESIDENT, SpeechContract.FEATURE_BACKGROUND_WAKE))
        assertEquals(listOf(SpeechContract.FEATURE_AUTO_YIELD), old.missingFeatures(null, autoYield = true))
        // false asks for what an old plugin does anyway; null leaves it to the plugin (D279). zh-CN: false 即旧插件本来的表现; null 由插件决定.
        assertEquals(emptyList<String>(), old.missingFeatures(null, autoYield = false))
        assertEquals(emptyList<String>(), old.missingFeatures(null, autoYield = null))
        assertNull(old.sentAutoYield(false))
        assertNull(old.sentAutoYield(null))
        val new = SpeechPeer(3, old.features + microphone)
        assertEquals(emptyList<String>(), new.missingFeatures(-1, background = true, autoYield = true))
        assertEquals(true, new.sentAutoYield(true))
        assertEquals(false, new.sentAutoYield(false))
        assertNull(new.sentAutoYield(null))
        // A version 2 plugin that lists them anyway does not offer them (D193). zh-CN: 照样列出它们的版本 2 插件并不提供.
        assertFalse(SpeechPeer(2, microphone).supports(SpeechContract.FEATURE_PAUSE))
        assertFalse(SpeechPeer(2, microphone).supports(SpeechContract.FEATURE_AUTO_YIELD))
    }

    @Test
    fun featureUnavailableNamesThePluginVersion() {
        val pause = SpeechPeer(3, emptySet()).unavailable(SpeechContract.FEATURE_PAUSE, "speech.resident.pause")
        assertEquals(SpeechErrorCodes.FEATURE_UNAVAILABLE, pause.code)
        assertTrue(pause.error.message, pause.error.message.contains("speech.resident.pause"))
        assertTrue(pause.error.message, pause.error.message.contains(SpeechPeer.MICROPHONE_PLUGIN))
        val yieldOld = SpeechPeer(2, emptySet()).unavailable(SpeechContract.FEATURE_AUTO_YIELD, "speech.wake (autoYield)")
        assertTrue(yieldOld.error.message, yieldOld.error.message.contains(SpeechPeer.MICROPHONE_PLUGIN))
        // Features without a known first plugin keep the former message. zh-CN: 没有登记首个插件版本的功能保持原有信息.
        val prepare = SpeechPeer(3, emptySet()).unavailable(SpeechContract.FEATURE_PREPARE, "speech.prepare")
        assertFalse(prepare.error.message, prepare.error.message.contains("or later"))
    }

    @Test
    fun residentAnswersCarryPausedAndAutoYieldOnlyWhenGiven() {
        val old = SpeechBundles.residentConfig(mapOf(SpeechResultKeys.ENABLED to true, SpeechResultKeys.RULES to emptyList<Any>()))
        assertEquals(listOf(SpeechResultKeys.ENABLED, SpeechResultKeys.RULES), old.keys.toList())
        val new = SpeechBundles.residentConfig(
            mapOf(
                SpeechResultKeys.ENABLED to true,
                SpeechResultKeys.RULES to emptyList<Any>(),
                SpeechResultKeys.PAUSED to true,
                SpeechResultKeys.AUTO_YIELD to false,
            ),
        )
        assertEquals(listOf(SpeechResultKeys.ENABLED, SpeechResultKeys.RULES, SpeechResultKeys.PAUSED, SpeechResultKeys.AUTO_YIELD), new.keys.toList())
        assertEquals(true, new[SpeechResultKeys.PAUSED])
        assertEquals(false, new[SpeechResultKeys.AUTO_YIELD])
        // A value that is not a boolean true reads as false. zh-CN: 不是布尔 true 的值读作 false.
        assertEquals(false, SpeechBundles.residentConfig(mapOf(SpeechResultKeys.PAUSED to "yes"))[SpeechResultKeys.PAUSED])

        assertEquals(mapOf(SpeechResultKeys.PAUSED to true), SpeechBundles.residentPause(mapOf(SpeechResultKeys.PAUSED to true)))
        assertEquals(mapOf(SpeechResultKeys.PAUSED to false), SpeechBundles.residentPause(emptyMap()))
    }
}
