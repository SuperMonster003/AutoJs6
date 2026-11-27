package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.resource.RuntimeResourceScope.Stage
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The camera sessions of one script runtime (3-Prism Camera roadmap P1.4): the first session registers [closeAll] in
 * [Stage.CAMERA] of the runtime's resource scope, so every session still open when the script exits closes after the
 * `exit` handlers (which may close it themselves) and before the threads end; the frames the script did not recycle go
 * with the images of the runtime in the later [Stage.IMAGES] (`ImageWrapper.recycleAll`).
 *
 * zh-CN: 一个脚本运行时的相机会话 (3-Prism Camera 路线图 P1.4): 第一个会话把 [closeAll] 登记到运行时资源作用域的 [Stage.CAMERA], 因此脚本退出时仍打开的会话
 * 在 `exit` 处理器 (它们可能自行关闭会话) 之后, 线程结束之前关闭; 脚本未回收的帧随运行时的图像在其后的 [Stage.IMAGES] (`ImageWrapper.recycleAll`) 中回收.
 */
internal class CameraService(private val scriptRuntime: ScriptRuntime) {

    private val sessions = CopyOnWriteArrayList<CameraSession>()

    /** The open session of this script, if any (the plugin allows one session at a time). zh-CN: 本脚本打开的会话 (如有; 插件同一时间只允许一个会话). */
    val holding: CameraSession?
        get() = sessions.firstOrNull { !it.isClosed() }

    fun register(session: CameraSession) {
        scriptRuntime.resourceScope.ownOnce(Stage.CAMERA, "camera.close") { closeAll() }
        sessions += session
        if (session.isClosed()) sessions -= session
    }

    fun unregister(session: CameraSession) {
        sessions -= session
    }

    /** Closes every session of this script (reason `script`); runs at script exit. zh-CN: 关闭本脚本的全部会话 (原因 `script`); 在脚本退出时运行. */
    fun closeAll() {
        val open = sessions.toList()
        sessions.clear()
        open.forEach { session -> runCatching { session.closeForExit() } }
    }
}
