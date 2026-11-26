package org.autojs.autojs.runtime.api.modules

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.ScriptRuntimeHostServices
import org.autojs.autojs.runtime.api.ai.AiService
import org.autojs.autojs.runtime.api.epub.EpubService
import org.autojs.autojs.runtime.api.mail.MailService
import org.autojs.autojs.runtime.api.modules.compose.Compose
import org.autojs.autojs.runtime.api.speech.SpeechService
import org.autojs.autojs.runtime.api.tts.TtsService
import org.autojs.autojs.runtime.api.xlsx.XlsxService
import java.io.Closeable
import java.lang.reflect.Field

/**
 * The private fields of `ScriptRuntime` that the modules of roadmap P4.1 hand to the current augment modules: the
 * services of the plugin modules and the compose instance the host holds. They stay private because a script reaches
 * every public member of `runtime` (`AiInputParsingTest` keeps AiService out of them; a Kotlin `internal` member is
 * public in the bytecode), so they are read here as `TtsServices` reads the TTS service (P3.5).
 *
 * zh-CN: P4.1 的模块交给现有 augment 模块的 ScriptRuntime 私有字段: 插件模块的服务与宿主持有的 compose 实例. 它们保持私有, 因为脚本可以访问 runtime 的
 * 全部公开成员 (AiInputParsingTest 守护 AiService 不在其中; Kotlin 的 internal 成员在字节码中是公开的), 因此像 TtsServices 读取 TTS 服务 (P3.5) 一样在此读取.
 */
internal object ScriptRuntimeFields {

    private val ai = field("ai")
    private val tts = field("tts")
    private val mail = field("mail")
    private val epub = field("epub")
    private val xlsx = field("xlsx")
    private val speech = field("speech")
    private val compose = field("compose")
    private val hostServices = field("hostServices")

    fun ai(runtime: ScriptRuntime) = ai.get(runtime) as AiService

    fun tts(runtime: ScriptRuntime) = tts.get(runtime) as TtsService

    fun mail(runtime: ScriptRuntime) = mail.get(runtime) as MailService

    fun epub(runtime: ScriptRuntime) = epub.get(runtime) as EpubService

    fun xlsx(runtime: ScriptRuntime) = xlsx.get(runtime) as XlsxService

    fun speech(runtime: ScriptRuntime) = speech.get(runtime) as SpeechService

    /**
     * The service of [slot] that [runtime] holds, created by [factory] on first use: the modules of installer / gallery /
     * terminal pass their own factory, so the runtime does not reference those services (docs/inrt-slim/ROADMAP.md P6.24).
     *
     * zh-CN: [runtime] 持有的 [slot] 服务, 首次使用时由 [factory] 创建: installer / gallery / terminal 的模块传入各自的工厂, 因此运行时不引用这些服务
     * (docs/inrt-slim/ROADMAP.md P6.24).
     */
    fun <T : Closeable> hostService(runtime: ScriptRuntime, slot: ScriptRuntimeHostServices.Slot, factory: () -> T): T =
        (hostServices.get(runtime) as ScriptRuntimeHostServices).obtain(slot, factory)

    /** The service of [slot] if [runtime] created one, for tests. zh-CN: [runtime] 已创建的 [slot] 服务, 供测试使用. */
    fun peekHostService(runtime: ScriptRuntime, slot: ScriptRuntimeHostServices.Slot): Closeable? =
        (hostServices.get(runtime) as ScriptRuntimeHostServices).peek(slot)

    /** The compose instance of [runtime]: set by the old augment call, or by the new layer's ComposeModule. */
    fun compose(runtime: ScriptRuntime) = compose.get(runtime) as Compose?

    fun setCompose(runtime: ScriptRuntime, value: Compose) = compose.set(runtime, value)

    private fun field(name: String): Field = ScriptRuntime::class.java.getDeclaredField(name).apply { isAccessible = true }

}
