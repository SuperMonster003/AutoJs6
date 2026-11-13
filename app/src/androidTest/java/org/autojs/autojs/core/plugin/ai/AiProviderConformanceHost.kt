package org.autojs.autojs.core.plugin.ai

import org.autojs.plugin.ai.provider.api.AiProviderCapabilities

/**
 * The host side of the Android AI provider conformance classes.
 *
 * [capabilities] is the declaration the production host sends to every provider (`HOST_CAPABILITIES` of
 * `ProcessAiPluginAskRunner` in `AndroidAiPluginAskRunner.kt`), so the handshakes, target listings and sessions of
 * the conformance classes negotiate exactly what the production host negotiates. The classes used to keep their own
 * copies; two of them kept the narrow declaration from before production added vision, persistent sessions and the
 * protocol limits, so their negotiated capabilities differed from production (no vision, at most 8 tool rounds), and
 * a narrow copy makes the host reject real targets that advertise vision or persistent sessions as
 * `TARGET_DESCRIPTOR_MISMATCH`.
 *
 * The production class is file-private and the constant is private, so it is read reflectively instead of copied:
 * when either is renamed or moved, every conformance case fails with the message below rather than silently testing
 * an outdated declaration.
 */
internal object AiProviderConformanceHost {
    private const val PRODUCTION_CLASS = "org.autojs.autojs.core.plugin.ai.ProcessAiPluginAskRunner"
    private const val PRODUCTION_FIELD = "HOST_CAPABILITIES"

    val capabilities: AiProviderCapabilities by lazy {
        val field = try {
            Class.forName(PRODUCTION_CLASS).getDeclaredField(PRODUCTION_FIELD)
        } catch (error: ReflectiveOperationException) {
            throw AssertionError(
                "$PRODUCTION_CLASS.$PRODUCTION_FIELD is gone; point AiProviderConformanceHost at the " +
                    "capabilities the production host declares to AI providers",
                error,
            )
        }
        field.isAccessible = true
        field.get(null) as AiProviderCapabilities
    }
}
