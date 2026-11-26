package org.autojs.autojs.runtime.exception

/**
 * Marks an exception whose message is the whole user-facing account of why a script ended: `ScriptEngineService` prints only
 * that message to the console, without the stack trace or the cause chain (docs/inrt-slim/ROADMAP.md P6.27). Implemented by
 * the JVM source failures of the app flavor (`JvmSourceUserFacingException`), whose engine has already streamed the provider
 * and compiler details; the shared source set only knows this marker.
 *
 * zh-CN: 标记其消息即为脚本结束原因的完整用户可见说明的异常: `ScriptEngineService` 只把该消息打印到控制台, 不打印堆栈与 cause 链
 * (docs/inrt-slim/ROADMAP.md P6.27). 由 app 风味的 JVM 源码失败 (`JvmSourceUserFacingException`) 实现, 其引擎已输出提供方与编译器的
 * 详细信息; 共用源集只知道这个标记.
 *
 * Created by Claude (Opus 5.5) on Nov 26, 2026.
 */
interface UserFacingScriptFailure
