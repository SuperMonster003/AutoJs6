package org.autojs.autojs.pluginclient

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import io.github.g00fy2.versioncompare.Version
import java.util.Locale

/**
 * Identity of the IDE client on the other end of a dev connection, read from its hello: `client` (`vscode`,
 * `jetbrains` or any other tool name), `clientVersion` and `ide`, next to the older `extensionVersion` and
 * `protocolVersion` (the VSCode extension's protocol.md, section 3; JetBrains plugin roadmap appendix B).
 * A hello without `client` comes from the VSCode extension, which is how 6.8.0 and earlier read every hello.
 * zh-CN: 开发连接对端 IDE 客户端的身份, 读自其 hello: `client` (`vscode`, `jetbrains` 或其他工具名), `clientVersion` 与 `ide`,
 * 以及原有的 `extensionVersion` 与 `protocolVersion` (VSCode 扩展 protocol.md 第 3 节; JetBrains 插件路线图附录 B).
 * 没有 `client` 的 hello 视为来自 VSCode 扩展, 与 6.8.0 及更早版本对所有 hello 的理解一致.
 *
 * Created by SuperMonster003 on Nov 18, 2026.
 */
class DevClientIdentity(
    /** `client` as sent (trimmed), or null when absent. zh-CN: 对端发送的 `client` (已去除首尾空白), 缺省为 null. */
    val client: String?,
    /** `clientVersion`: the client's own version. zh-CN: `clientVersion`: 客户端自身的版本. */
    val clientVersion: String?,
    /** `ide`: the IDE name, for display only (e.g. "WebStorm 2026.2"). zh-CN: `ide`: IDE 名称, 仅用于显示. */
    val ide: String?,
    /** `extensionVersion`: the VSCode extension version, or the one a third-party client reports for compatibility. zh-CN: VSCode 扩展版本, 或第三方客户端为兼容而报告的版本. */
    val extensionVersion: String?,
    val protocolVersion: Int,
) {

    enum class Kind { VSCODE, JETBRAINS, OTHER }

    val kind: Kind = when (client?.lowercase(Locale.ROOT)) {
        null, CLIENT_VSCODE -> Kind.VSCODE
        CLIENT_JETBRAINS -> Kind.JETBRAINS
        else -> Kind.OTHER
    }

    /** "VSCode", "JetBrains IDE", or `client` as sent. zh-CN: "VSCode", "JetBrains IDE", 或对端发送的 `client` 原文. */
    val typeName: String
        get() = when (kind) {
            Kind.VSCODE -> TYPE_NAME_VSCODE
            Kind.JETBRAINS -> TYPE_NAME_JETBRAINS
            Kind.OTHER -> client ?: TYPE_NAME_VSCODE
        }

    /** Name used in prompts: the IDE name when sent, otherwise [typeName]. zh-CN: 提示中使用的名称: 有 IDE 名称时用它, 否则为 [typeName]. */
    val displayName: String
        get() = ide ?: typeName

    /** Type with the IDE name, e.g. "JetBrains IDE (WebStorm 2026.2)". zh-CN: 类型与 IDE 名称, 如 "JetBrains IDE (WebStorm 2026.2)". */
    val description: String
        get() = if (ide == null || ide.equals(typeName, ignoreCase = true)) typeName else "$typeName ($ide)"

    /** Version shown for the client: `clientVersion`, else `extensionVersion`. zh-CN: 显示的客户端版本: `clientVersion`, 没有时为 `extensionVersion`. */
    val displayVersion: String?
        get() = clientVersion ?: extensionVersion

    /**
     * Minimum version check of a client mode handshake by client type: VSCode (or no `client`) compares
     * `extensionVersion` with [vscodeRequired], JetBrains compares `clientVersion` with [jetbrainsRequired],
     * other clients only need protocol version [MIN_PROTOCOL_VERSION_OF_OTHER_CLIENTS] or later.
     * zh-CN: 按客户端类型做客户端模式握手的最低版本检查: VSCode (或没有 `client`) 比较 `extensionVersion` 与 [vscodeRequired],
     * JetBrains 比较 `clientVersion` 与 [jetbrainsRequired], 其他客户端只要求协议版本不低于 [MIN_PROTOCOL_VERSION_OF_OTHER_CLIENTS].
     */
    fun check(vscodeRequired: String, jetbrainsRequired: String): HelloCheck = when (kind) {
        Kind.VSCODE -> checkVersion(extensionVersion, vscodeRequired)
        Kind.JETBRAINS -> checkVersion(clientVersion, jetbrainsRequired)
        Kind.OTHER -> when {
            protocolVersion >= MIN_PROTOCOL_VERSION_OF_OTHER_CLIENTS -> HelloCheck.Accepted
            else -> HelloCheck.ProtocolTooLow(MIN_PROTOCOL_VERSION_OF_OTHER_CLIENTS, protocolVersion)
        }
    }

    private fun checkVersion(current: String?, required: String): HelloCheck = when {
        current != null && isAtLeast(current, required) -> HelloCheck.Accepted
        else -> HelloCheck.VersionTooLow(required, current)
    }

    override fun toString() = "DevClientIdentity(client=$client, kind=$kind, clientVersion=$clientVersion, ide=$ide, extensionVersion=$extensionVersion, protocolVersion=$protocolVersion)"

    companion object {

        const val CLIENT_VSCODE = "vscode"
        const val CLIENT_JETBRAINS = "jetbrains"

        const val TYPE_NAME_VSCODE = "VSCode"
        const val TYPE_NAME_JETBRAINS = "JetBrains IDE"

        const val MIN_PROTOCOL_VERSION_OF_OTHER_CLIENTS = 2

        /** Longest `client` / `ide` kept for display. zh-CN: 显示时保留的 `client` / `ide` 最大长度. */
        private const val MAX_NAME_LENGTH = 64

        /** Before any hello: a VSCode extension of unknown version. zh-CN: 收到 hello 之前: 版本未知的 VSCode 扩展. */
        @JvmField
        val UNKNOWN = DevClientIdentity(null, null, null, null, 1)

        /**
         * Reads the identity from the `data` object of a hello; a missing or malformed protocol version counts as 1.
         * zh-CN: 从 hello 的 `data` 对象读取身份; 协议版本缺省或无法解析时视为 1.
         */
        @JvmStatic
        fun fromHelloData(data: JsonObject?): DevClientIdentity {
            if (data == null) return UNKNOWN
            return DevClientIdentity(
                client = optString(data["client"])?.take(MAX_NAME_LENGTH),
                clientVersion = optString(data["clientVersion"]),
                ide = optString(data["ide"])?.take(MAX_NAME_LENGTH),
                extensionVersion = optString(data["extensionVersion"]),
                protocolVersion = data["protocolVersion"]?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() } ?: 1,
            )
        }

        /** Whether [current] is at least [required]; an unreadable version is too low. zh-CN: [current] 是否不低于 [required]; 无法解析的版本视为过低. */
        @JvmStatic
        fun isAtLeast(current: String, required: String): Boolean = runCatching { Version(current).isAtLeast(required) }.getOrDefault(false)

        private fun optString(element: JsonElement?): String? {
            if (element == null || !element.isJsonPrimitive) return null
            return runCatching { element.asString.trim() }.getOrNull()?.takeIf { it.isNotEmpty() }
        }

    }

}

/** Result of [DevClientIdentity.check]. zh-CN: [DevClientIdentity.check] 的结果. */
sealed interface HelloCheck {

    object Accepted : HelloCheck

    /** The compared version is missing or lower than [required]. zh-CN: 被比较的版本缺省或低于 [required]. */
    data class VersionTooLow(val required: String, val current: String?) : HelloCheck

    /** A client of another type announced a protocol version lower than [required]. zh-CN: 其他类型的客户端声明的协议版本低于 [required]. */
    data class ProtocolTooLow(val required: Int, val current: Int) : HelloCheck

}
