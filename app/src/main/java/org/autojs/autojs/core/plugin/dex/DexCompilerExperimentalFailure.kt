package org.autojs.autojs.core.plugin.dex

// Stays in the main source set: the local D8 route of runtime.loadJar uses it in packaged apps too, while the DEX
// compiler provider client moves to the app flavor (docs/inrt-slim/ROADMAP.md P6.13, D39).
// zh-CN: 留在 main 源集: 打包应用里 runtime.loadJar 的本地 D8 路线也用到它, DEX 编译器 provider 客户端则移到 app 风味
// (docs/inrt-slim/ROADMAP.md P6.13, D39).

internal enum class DexCompilerExperimentalFailure {
    EXPERIMENT_DISABLED,
    MAIN_THREAD_SYNC_FAIL_OPEN,
    INPUT_REJECTED,
    PLUGIN_UNAVAILABLE,
    IDENTITY_DRIFT,
    HANDSHAKE_REJECTED,
    BIND_FAILED,
    DISPATCH_FAILED,
    BINDER_DIED,
    TRANSPORT_VIOLATION,
    CALLBACK_VIOLATION,
    REMOTE_FAILED,
    REMOTE_CANCELLED,
    TIMEOUT,
    OUTPUT_REJECTED,
    WORKER_REJECTED,
    BLOCKING_EXECUTOR_REJECTED,
    BUSY,
}
