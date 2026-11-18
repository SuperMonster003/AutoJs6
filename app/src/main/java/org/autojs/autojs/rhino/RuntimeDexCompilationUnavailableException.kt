package org.autojs.autojs.rhino

import java.io.File
import java.io.IOException

/**
 * Thrown when class files would have to become DEX at runtime in an app without D8: a packaged app whose project did not
 * select "Runtime DEX compilation" (docs/inrt-slim/ROADMAP.md D3, P2.2). [input] is the jar or AAR the script asked for.
 * The jars and AARs inside the project are converted when the app is packaged (P2.5), so this is about files that only
 * appear at runtime (downloaded or written by the script).
 *
 * zh-CN: 在不带 D8 的应用里需要在运行时把 class 文件转换为 DEX 时抛出, 即项目未勾选 "运行时 DEX 编译" 的打包应用
 * (docs/inrt-slim/ROADMAP.md D3, P2.2). [input] 是脚本请求加载的 jar 或 AAR. 项目内的 jar 与 AAR 在打包时已经转换 (P2.5),
 * 所以这里涉及的是运行时才出现的文件 (下载的, 或脚本写出的).
 */
class RuntimeDexCompilationUnavailableException(val input: File, message: String) : IOException(message)
