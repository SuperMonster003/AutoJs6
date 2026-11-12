package org.autojs.autojs.runtime.api.modules.http

import org.mozilla.javascript.Undefined
import org.mozilla.javascript.Wrapper
import java.net.InetSocketAddress
import java.net.Proxy

/**
 * Values of the http options `client.proxy` (kept for later requests of the same client) and `proxy` (this request only),
 * feedback-680 P19.4, Q111. Besides a `java.net.Proxy`, a script may name a proxy as a string or as an object literal.
 * Host names stay unresolved here; OkHttp resolves them when it connects.
 *
 * zh-CN: http 选项 `client.proxy` (同一客户端的后续请求沿用) 与 `proxy` (仅本次请求) 的取值, feedback-680 P19.4, Q111. 除 `java.net.Proxy` 外, 脚本
 * 可以用字符串或对象字面量指定代理. 这里不解析主机名, 由 OkHttp 在连接时解析.
 */
object HttpProxyOption {

    const val ACCEPTED_FORMS = "a java.net.Proxy, \"host:port\", \"http://host:port\", \"socks5://host:port\" (or \"socks://host:port\"), " +
            "\"direct\", or an object { host, port, type } whose type is \"http\" (default), \"socks\" or \"direct\""

    private val SCHEMES = mapOf("http" to Proxy.Type.HTTP, "socks" to Proxy.Type.SOCKS, "socks5" to Proxy.Type.SOCKS)
    private val TYPES = SCHEMES + mapOf("direct" to Proxy.Type.DIRECT)
    private val OBJECT_KEYS = setOf("host", "port", "type")
    private val SCHEME_PREFIX = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://(.*)$", RegexOption.DOT_MATCHES_ALL)

    /**
     * Converts [value] into a proxy, or throws an [IllegalArgumentException] that names [option] and lists the accepted forms.
     *
     * zh-CN: 把 [value] 转换为代理, 不能转换时抛出 [IllegalArgumentException], 信息里写明选项名 [option] 并列出可用写法.
     */
    @JvmStatic
    fun parse(value: Any?, option: String): Proxy {
        val unwrapped = if (value is Wrapper) value.unwrap() else value
        return when (unwrapped) {
            is Proxy -> unwrapped
            is CharSequence -> fromString(unwrapped.toString().trim(), value, option)
            is Map<*, *> -> fromObject(unwrapped, value, option)
            else -> throw invalid(value, option)
        }
    }

    private fun fromString(text: String, value: Any?, option: String): Proxy {
        if (text.equals("direct", ignoreCase = true)) return Proxy.NO_PROXY
        val match = SCHEME_PREFIX.matchEntire(text)
        val type = match?.let {
            val scheme = it.groupValues[1].lowercase()
            SCHEMES[scheme] ?: throw invalid(value, option, "the scheme \"$scheme\" is not supported")
        } ?: Proxy.Type.HTTP
        val authority = (match?.groupValues?.get(2) ?: text).removeSuffix("/")
        if (authority.contains('@')) throw invalid(value, option, "credentials are not accepted here, use client.proxyAuthenticator")
        if (authority.any { it == '/' || it == '?' || it == '#' }) throw invalid(value, option, "a proxy takes no path")
        val host: String
        val portText: String?
        if (authority.startsWith("[")) {
            val end = authority.indexOf(']')
            if (end < 0) throw invalid(value, option, "the IPv6 address has no closing bracket")
            host = authority.substring(1, end)
            portText = authority.substring(end + 1).takeIf { it.startsWith(":") }?.substring(1)
        } else {
            val colon = authority.lastIndexOf(':')
            host = if (colon < 0) authority else authority.substring(0, colon)
            portText = if (colon < 0) null else authority.substring(colon + 1)
            if (host.contains(':')) throw invalid(value, option, "an IPv6 address needs brackets, as in \"[::1]:8080\"")
        }
        return address(type, host, port(portText, value, option), value, option)
    }

    private fun fromObject(map: Map<*, *>, value: Any?, option: String): Proxy {
        val unknown = map.keys.map { it.toString() }.filter { it !in OBJECT_KEYS }
        if (unknown.isNotEmpty()) throw invalid(value, option, "unknown key${if (unknown.size > 1) "s" else ""} ${unknown.joinToString { "\"$it\"" }}")
        val type = when (val rawType = map["type"].orNullIfUndefined()) {
            null -> Proxy.Type.HTTP
            is Proxy.Type -> rawType
            is CharSequence -> TYPES[rawType.toString().trim().lowercase()]
                ?: throw invalid(value, option, "the type \"$rawType\" is not supported")
            else -> throw invalid(value, option, "the type must be a string")
        }
        if (type == Proxy.Type.DIRECT) return Proxy.NO_PROXY
        val host = when (val rawHost = map["host"].orNullIfUndefined()) {
            is CharSequence -> rawHost.toString().trim().removeSurrounding("[", "]")
            null -> throw invalid(value, option, "the host is missing")
            else -> throw invalid(value, option, "the host must be a string")
        }
        val portText = when (val rawPort = map["port"].orNullIfUndefined()) {
            null -> null
            is Number -> rawPort.toDouble().let { d -> if (d % 1.0 == 0.0 && d in 0.0..1e6) d.toLong().toString() else d.toString() }
            is CharSequence -> rawPort.toString().trim()
            else -> throw invalid(value, option, "the port must be a number")
        }
        return address(type, host, port(portText, value, option), value, option)
    }

    private fun address(type: Proxy.Type, host: String, port: Int, value: Any?, option: String): Proxy {
        if (host.isEmpty()) throw invalid(value, option, "the host is empty")
        return Proxy(type, InetSocketAddress.createUnresolved(host, port))
    }

    private fun port(text: String?, value: Any?, option: String): Int {
        if (text.isNullOrEmpty()) throw invalid(value, option, "the port is missing")
        return text.toIntOrNull()?.takeIf { it in 1..65535 }
            ?: throw invalid(value, option, "the port must be an integer from 1 to 65535")
    }

    private fun Any?.orNullIfUndefined() = takeUnless { it == null || it is Undefined }

    private fun invalid(value: Any?, option: String, reason: String? = null) = IllegalArgumentException(
        "Invalid proxy ${describe(value)} for the http option \"$option\"${reason?.let { ", $it" } ?: ""}. Accepted forms: $ACCEPTED_FORMS"
    )

    private fun describe(value: Any?): String {
        val unwrapped = if (value is Wrapper) value.unwrap() else value
        return when (unwrapped) {
            null -> "null"
            is Undefined -> "undefined"
            is CharSequence -> "\"$unwrapped\""
            is Number -> unwrapped.toDouble().let { if (it % 1.0 == 0.0 && kotlin.math.abs(it) < 1e15) it.toLong().toString() else it.toString() }
            is Boolean -> unwrapped.toString()
            is Map<*, *> -> "{ ${unwrapped.keys.joinToString { it.toString() }} }"
            else -> unwrapped.javaClass.name
        }
    }

}
