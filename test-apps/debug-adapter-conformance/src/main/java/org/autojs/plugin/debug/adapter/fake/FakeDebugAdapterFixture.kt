package org.autojs.plugin.debug.adapter.fake

/** The scenarios, one service each, selected by the component's `SCENARIO` meta-data. */
enum class FakeDebugAdapterScenario(val key: String) {

    /** Relays control frames to the host broker and logs every broker event. */
    RELAY("relay"),

    /** Declares a contract version one above the newest the host supports. */
    WRONG_CONTRACT_VERSION("wrong-contract-version"),

    /** Reports running, then kills its own process while the host still holds the session. */
    DEATH("death");

    companion object {
        fun of(key: String?): FakeDebugAdapterScenario? = entries.firstOrNull { it.key == key }
    }
}

/** Pure values of the fixture (no Android types, unit-tested on the JVM). */
object FakeDebugAdapterFixture {

    const val HOST_PACKAGE_NAME = "org.autojs.autojs6"

    const val NAME = "AutoJs6 Debug Adapter Conformance"
    const val DESCRIPTION = "Test-only Binder conformance fixture of the debug adapter contract"
    const val AUTHOR = "AutoJs6 conformance"
    const val VERSION_NAME = "1.0.0"
    const val VERSION_CODE = 1L
    const val VERSION_DATE = "Nov 14, 2026"

    /** The host requirement the production plugin declares (DebugAdapterIds.REQUIRED_HOST_VERSION_CODE). */
    const val REQUIRED_HOST_VERSION = 6641L

    const val SCENARIO_META_DATA = "org.autojs.plugin.debug.adapter.fake.SCENARIO"

    /** Milliseconds between `running` and the self-kill of the death scenario. */
    const val DEATH_DELAY_MS = 400L

    /** Events kept for [KEY_EVENT_LOG_JSON]; older ones are dropped and counted. */
    const val MAX_LOGGED_EVENTS = 256

    /** Characters of an event body kept in the log. */
    const val MAX_LOGGED_BODY_CHARS = 4096

    // Control frames (host -> fixture), sent with IDebugAdapterSession.sendTunnelFrame.
    const val KEY_CALL_ID = "fakeCallId"
    const val KEY_CALL_METHOD = "fakeCallMethod"
    const val KEY_CALL_ARGUMENTS_JSON = "fakeCallArgumentsJson"
    const val KEY_CALL_SESSION_ID = "fakeCallSessionId"
    const val KEY_CALL_USE_PIPE = "fakeCallUsePipe"

    // Answers (fixture -> host), delivered with IDebugAdapterCallback.onTunnelFrame.
    const val KEY_RESPONSE_OK = "fakeResponseOk"
    const val KEY_RESPONSE_JSON = "fakeResponseJson"
    const val KEY_RESPONSE_VIA_PIPE = "fakeResponseViaPipe"
    const val KEY_ERROR_CODE = "fakeErrorCode"
    const val KEY_ERROR_MESSAGE = "fakeErrorMessage"

    // Fixture-only status keys, added to every getStatus() bundle.
    const val KEY_SCENARIO = "fakeScenario"
    const val KEY_BROKER_INFO_RECEIVED = "fakeBrokerInfoReceived"
    const val KEY_BROKER_CONTRACT_VERSION = "fakeBrokerContractVersion"
    const val KEY_BROKER_METHOD_COUNT = "fakeBrokerMethodCount"
    const val KEY_BROKER_FEATURES = "fakeBrokerFeatures"
    const val KEY_EVENT_COUNT = "fakeEventCount"
    const val KEY_EVENT_LOG_JSON = "fakeEventLogJson"
    const val KEY_CALL_COUNT = "fakeCallCount"
    const val KEY_STATUS_CALLBACKS = "fakeStatusCallbacks"

    /**
     * `tunnelPeerAddress` of the last tunnel `open` frame the fixture received (Q137 A); empty when that frame had none,
     * absent before the first one.
     */
    const val KEY_TUNNEL_PEER_ADDRESS = "fakeTunnelPeerAddress"

    fun contractVersion(scenario: FakeDebugAdapterScenario, newest: Int): Int =
        if (scenario == FakeDebugAdapterScenario.WRONG_CONTRACT_VERSION) newest + 1 else newest
}

/** One broker event as the fixture received it. */
data class FakeLoggedEvent(
    val type: String,
    val sessionId: Int?,
    val sequence: Long,
    val targetId: String?,
    val droppedCount: Int,
    val bodyJson: String?,
)

/** The bounded, thread-safe log behind [FakeDebugAdapterFixture.KEY_EVENT_LOG_JSON]. */
class FakeEventLog(private val capacity: Int = FakeDebugAdapterFixture.MAX_LOGGED_EVENTS) {

    private val events = ArrayDeque<FakeLoggedEvent>()
    private var total = 0

    @Synchronized
    fun add(event: FakeLoggedEvent) {
        total++
        events.addLast(event)
        while (events.size > capacity) events.removeFirst()
    }

    @Synchronized
    fun count(): Int = total

    @Synchronized
    fun snapshot(): List<FakeLoggedEvent> = events.toList()

    /** `{"total":n,"events":[{"type":..,"session":..,"sequence":..,"target":..,"dropped":..,"body":..}]}`; body is raw JSON. */
    @Synchronized
    fun toJson(): String = buildString {
        append("{\"total\":").append(total).append(",\"events\":[")
        events.forEachIndexed { index, event ->
            if (index > 0) append(',')
            append("{\"type\":").append(quote(event.type))
            append(",\"session\":").append(event.sessionId?.toString() ?: "null")
            append(",\"sequence\":").append(event.sequence)
            append(",\"target\":").append(event.targetId?.let(::quote) ?: "null")
            append(",\"dropped\":").append(event.droppedCount)
            append(",\"body\":").append(bodyOf(event.bodyJson))
            append('}')
        }
        append("]}")
    }

    private fun bodyOf(body: String?): String = when {
        body.isNullOrBlank() -> "null"
        body.length > FakeDebugAdapterFixture.MAX_LOGGED_BODY_CHARS -> quote(body.take(FakeDebugAdapterFixture.MAX_LOGGED_BODY_CHARS))
        else -> body
    }

    companion object {
        fun quote(text: String): String = buildString {
            append('"')
            text.forEach { c ->
                when {
                    c == '"' -> append("\\\"")
                    c == '\\' -> append("\\\\")
                    c == '\n' -> append("\\n")
                    c == '\r' -> append("\\r")
                    c == '\t' -> append("\\t")
                    c < ' ' -> append("\\u").append(String.format("%04x", c.code))
                    else -> append(c)
                }
            }
            append('"')
        }
    }
}
