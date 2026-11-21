package org.autojs.autojs.engine

import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * The argument file channel of the Node and Bun capability bridges (3-Paper PDF Q320 (c), board Q330 - Q332). A call whose
 * UTF-8 JSON arguments exceed the inline ceiling of its operation ([NodeCapabilityBrokerPolicy.OperationDeclaration.maxArgsBytes])
 * reaches the host as a read-only descriptor of a file in the runtime plugin's private storage, at most
 * [NodeCapabilityBrokerPolicy.OperationDeclaration.maxUploadArgsBytes] of the operation. The brokers read it here before
 * anything else looks at the call ([NodeJsHostCapabilityBroker], [BunHostCapabilityBroker]), so the call that goes on is the
 * inline one: the same preflight, capability checks, grants and dispatch, only with the file channel ceiling. The descriptor
 * is closed once read; the plugin deletes its file. Nothing here logs the content.
 *
 * zh-CN: Node 与 Bun 能力桥的参数文件通道 (3-Paper PDF Q320 (c), 看板 Q330 - Q332). UTF-8 JSON 参数超过所属操作内联上限
 * ([NodeCapabilityBrokerPolicy.OperationDeclaration.maxArgsBytes]) 的调用, 以运行时插件私有存储中文件的只读描述符送达宿主, 至多为该操作的
 * [NodeCapabilityBrokerPolicy.OperationDeclaration.maxUploadArgsBytes]. broker 在其他环节查看调用之前就在这里读出参数 ([NodeJsHostCapabilityBroker],
 * [BunHostCapabilityBroker]), 因此后续的调用与内联时相同: 同样的预检, 能力检查, 授权与分发, 只是上限换成文件通道的上限. 描述符读完即关闭, 文件由插件删除.
 * 这里不记录内容.
 */
internal object NodeBridgeArgsUpload {

    /** The declared size is above the ceiling of the operation. zh-CN: 声明的大小超过该操作的上限. */
    class LimitExceeded(message: String) : IOException(message)

    /**
     * Reads exactly [byteCount] bytes of UTF-8 text from [input]; [label] names the operation in the messages. A size of
     * 0 or above [maxBytes] fails before reading, a short file or invalid UTF-8 after.
     * zh-CN: 从 [input] 读出恰好 [byteCount] 字节的 UTF-8 文本; [label] 在消息中指代操作. 大小为 0 或超过 [maxBytes] 时在读取前失败,
     * 文件不足或不是有效 UTF-8 时在读取后失败.
     */
    fun readText(input: InputStream, byteCount: Long, maxBytes: Long, label: String): String {
        if (byteCount > maxBytes) {
            throw LimitExceeded("$label: arguments through the file channel are $byteCount bytes, limit $maxBytes.")
        }
        if (byteCount <= 0L) throw IllegalArgumentException("$label: the file channel declared $byteCount bytes of arguments.")
        val bytes = ByteArray(byteCount.toInt())
        var offset = 0
        while (offset < bytes.size) {
            val read = input.read(bytes, offset, bytes.size - offset)
            if (read < 0) throw IllegalArgumentException("$label: the argument file ended after $offset of $byteCount bytes.")
            offset += read
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            throw IllegalArgumentException("$label: the argument file is not valid UTF-8.")
        }
    }

    /**
     * The Node request [parsed] (`"args": []`, `"argsUpload": true`) with its arguments read from [open] ([byteCount] bytes,
     * null when the request came without a descriptor), marked [NodeBridgeRequest.argsUploaded]. The caller closes the
     * descriptor.
     * zh-CN: 从 [open] 读出参数 ([byteCount] 字节, 请求不带描述符时为 null) 后的 Node 请求 [parsed] (`"args": []`, `"argsUpload": true`),
     * 并标记 [NodeBridgeRequest.argsUploaded]. 描述符由调用方关闭.
     */
    fun materialize(parsed: NodeBridgeRequest, byteCount: Long, open: (() -> InputStream)?): NodeBridgeRequest {
        val label = "${parsed.module}.${parsed.method}"
        requireNotNull(open) { "$label: argsUpload needs the request upload descriptor." }
        require(parsed.argsJson == "[]") { "$label: argsUpload requests carry their arguments only in the upload." }
        val maxBytes = maxBytesOf(parsed.module, parsed.method)
        require(maxBytes > 0) { "$label: the operation does not take arguments through the file channel." }
        val text = open().use { input -> readText(input, byteCount, maxBytes.toLong(), label) }
        return parsed.copy(argsJson = text, argsUploaded = true, upload = null)
    }

    /**
     * The file channel ceiling of `module.method`, 0 when the operation does not take the channel.
     * zh-CN: `module.method` 的文件通道上限, 不接受该通道时为 0.
     */
    fun maxBytesOf(module: String, method: String): Int =
        NodeCapabilityBrokerPolicy.declarationFor(module, method)?.maxUploadArgsBytes ?: 0
}
