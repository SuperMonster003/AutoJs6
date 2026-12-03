package org.autojs.autojs.runtime.api.modules.camera

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptInstall
import org.autojs.autojs.runtime.api.modules.ScriptInstallNames
import org.autojs.autojs.runtime.api.modules.ScriptModule
import org.autojs.autojs.runtime.api.modules.ScriptModuleInstallation

/**
 * `camera` / `$camera` (functions; CameraError as a data property) of 3-Prism Camera (roadmap P1.4, appendix A.1). Every
 * member hands its arguments to [Camera]; `open` answers a [CameraSession].
 *
 * zh-CN: 3-Prism Camera 的 `camera` / `$camera` (函数; CameraError 为数据属性) (路线图 P1.4, 附录 A.1). 每个成员把参数交给 [Camera]; `open` 返回
 * [CameraSession].
 */
@ScriptModule(name = "camera")
class CameraModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { Camera(runtime) }

    @ScriptInstall(names = [ScriptInstallNames(["CameraError"])])
    fun install(installation: ScriptModuleInstallation) = installation.onBuilt { AugmentMembers.defineProperties(impl.scriptProperties, it) }

    @ScriptFunction(arity = [0, 1])
    fun isAvailable(vararg args: Any?): Any? = impl.isAvailable(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun capabilities(vararg args: Any?): Any? = impl.capabilities(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun requestPermission(vararg args: Any?): Any? = impl.requestPermission(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun list(vararg args: Any?): Any? = impl.list(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun open(vararg args: Any?): Any? = impl.open(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun capture(vararg args: Any?): Any? = impl.capture(runtime, args)

    @ScriptFunction(arity = [0, 1])
    fun captureAsync(vararg args: Any?): Any? = impl.captureAsync(runtime, args)

}
