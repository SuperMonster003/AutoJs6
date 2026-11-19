package org.autojs.autojs.storage.history

import java.io.File

// The progress callbacks of moving files to the trash, formerly nested in ScriptOperations; here so that the trash
// shared with packaged applications reaches no explorer dialog code (docs/inrt-slim/ROADMAP.md P4.2).
// zh-CN: 移入回收站的进度回调, 原先嵌套在 ScriptOperations 中; 放在这里, 使打包应用共用的回收站代码不引用文件管理器对话框代码
// (docs/inrt-slim/ROADMAP.md P4.2).
//
// Created by Claude (Opus 5.5) on Nov 19, 2026.

/** Called with each file being processed. zh-CN: 以正在处理的每个文件调用. */
fun interface FileProgressCallback {
    fun onFile(currentFile: File)
}

/** Called with the processed and total sizes. zh-CN: 以已处理量与总量调用. */
fun interface ProgressCallback {
    fun onProgress(processed: Long, total: Long)
}
