package org.autojs.autojs.core.plugin.javapackage

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * The payloads of [PackagedJavaPackages] on the device of a packaged app (Java Libraries roadmap P2.2, D14): a payload is
 * extracted from the app's assets on first use to one file per plugin, checked against the SHA-256 and size of its
 * descriptor and made read-only, as Android 14 requires of the dex files an app loads. A file that no longer matches
 * (an updated app, a damaged copy) is extracted again. Pure file work, tested on the JVM.
 *
 * zh-CN: 打包应用设备上的 [PackagedJavaPackages] 载荷 (Java Libraries ROADMAP P2.2, D14): 首次使用时从应用的 assets 解出, 每个插件一个文件,
 * 按说明中的 SHA-256 与大小校验, 并设为只读 (Android 14 要求应用加载的 dex 文件只读). 不再匹配的文件 (应用已更新, 副本损坏) 重新解出.
 * 只有文件操作, 在 JVM 上测试.
 */
internal object PackagedJavaPackageAssets {

    /**
     * The payload file of [descriptor] in [dir], read-only: the existing one when it matches, else extracted from [open]
     * (the asset). Null when the asset does not match [descriptor]; no partial file is left behind then.
     * zh-CN: [dir] 中 [descriptor] 对应的只读载荷文件: 已有文件匹配时直接使用, 否则从 [open] (资源) 解出. 资源与 [descriptor] 不符时为 null,
     * 此时不留下不完整的文件.
     */
    @Throws(IOException::class)
    fun extract(dir: File, descriptor: PackagedJavaPackages.Descriptor, open: () -> InputStream): File? {
        val target = File(dir, PackagedJavaPackages.zipName(descriptor.packageName))
        if (matches(target, descriptor)) {
            if (target.canWrite()) target.setReadOnly()
            return target
        }
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("Unable to create $dir")
        val temp = File(dir, "${target.name}.${System.nanoTime()}.tmp")
        try {
            val (size, sha256) = open().use { input -> temp.outputStream().use { output -> digest(input, output, descriptor.size) } }
            if (size != descriptor.size || sha256 != descriptor.sha256) return null
            if (target.exists()) {
                target.setWritable(true)
                if (!target.delete()) throw IOException("Unable to replace $target")
            }
            if (!temp.renameTo(target)) throw IOException("Unable to move $temp to $target")
            target.setReadOnly()
            return target
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    /** Whether [file] is the payload of [descriptor]: same size and SHA-256. zh-CN: [file] 是否为 [descriptor] 的载荷: 大小与 SHA-256 均相同. */
    fun matches(file: File, descriptor: PackagedJavaPackages.Descriptor): Boolean {
        if (!file.isFile || file.length() != descriptor.size) return false
        val (size, sha256) = try {
            file.inputStream().use { digest(it, null, descriptor.size) }
        } catch (_: IOException) {
            return false
        }
        return size == descriptor.size && sha256 == descriptor.sha256
    }

    /**
     * Reads [input] to its end or until it passes [limit] bytes, writing it to [output]: the bytes read and their SHA-256.
     * zh-CN: 读取 [input] 至末尾或超过 [limit] 字节为止, 同时写入 [output]: 返回读取的字节数及其 SHA-256.
     */
    private fun digest(input: InputStream, output: OutputStream?, limit: Long): Pair<Long, String> {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var size = 0L
        while (size <= limit) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
            output?.write(buffer, 0, read)
            size += read
        }
        return size to digest.digest().joinToString("") { "%02x".format(it) }
    }

}
