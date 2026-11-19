package org.autojs.autojs.runtime.api.modules.xlsx

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptInstall
import org.autojs.autojs.runtime.api.modules.ScriptInstallNames
import org.autojs.autojs.runtime.api.modules.ScriptModule
import org.autojs.autojs.runtime.api.modules.ScriptModuleInstallation
import org.autojs.autojs.runtime.api.modules.ScriptRuntimeFields

/**
 * `xlsx` (3-Tally Sheet roadmap P1.3, appendix B.1) on the script module layer: every method of the convenience layer and
 * the object layer entries with their `Async` forms, `isAvailable()` (no `Async` form), and `XlsxError` as a data property.
 * Every member hands its arguments unchanged to [Xlsx]; the arities are those its argument checks enforce.
 * zh-CN: 脚本模块层上的 `xlsx` (3-Tally Sheet 路线图 P1.3, 附录 B.1): 便捷层的每个方法与对象层入口及其 `Async` 形态, `isAvailable()` (无 `Async` 形态),
 * 以及作为数据属性的 `XlsxError`. 每个成员把参数原样交给 [Xlsx]; 参数个数即其参数检查所执行的范围.
 */
@ScriptModule(name = "xlsx")
class XlsxModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { Xlsx(runtime, ScriptRuntimeFields.xlsx(runtime)) }

    @ScriptInstall(names = [ScriptInstallNames(["XlsxError"])])
    fun install(installation: ScriptModuleInstallation) = installation.onBuilt { AugmentMembers.defineProperties(impl.scriptProperties, it) }

    @ScriptFunction(arity = [0])
    fun isAvailable(vararg args: Any?): Any? = impl.isAvailable(args)

    @ScriptFunction(arity = [1, 2])
    fun info(vararg args: Any?): Any? = impl.info(args)

    @ScriptFunction(arity = [1, 2])
    fun infoAsync(vararg args: Any?): Any? = impl.infoAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun sheetNames(vararg args: Any?): Any? = impl.sheetNames(args)

    @ScriptFunction(arity = [1, 2])
    fun sheetNamesAsync(vararg args: Any?): Any? = impl.sheetNamesAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun read(vararg args: Any?): Any? = impl.read(args)

    @ScriptFunction(arity = [1, 2])
    fun readAsync(vararg args: Any?): Any? = impl.readAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun readAll(vararg args: Any?): Any? = impl.readAll(args)

    @ScriptFunction(arity = [1, 2])
    fun readAllAsync(vararg args: Any?): Any? = impl.readAllAsync(args)

    @ScriptFunction(arity = [2, 3])
    fun write(vararg args: Any?): Any? = impl.write(args)

    @ScriptFunction(arity = [2, 3])
    fun writeAsync(vararg args: Any?): Any? = impl.writeAsync(args)

    @ScriptFunction(arity = [2, 3])
    fun writeAll(vararg args: Any?): Any? = impl.writeAll(args)

    @ScriptFunction(arity = [2, 3])
    fun writeAllAsync(vararg args: Any?): Any? = impl.writeAllAsync(args)

    @ScriptFunction(arity = [2, 3])
    fun append(vararg args: Any?): Any? = impl.append(args)

    @ScriptFunction(arity = [2, 3])
    fun appendAsync(vararg args: Any?): Any? = impl.appendAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun convert(vararg args: Any?): Any? = impl.convert(args)

    @ScriptFunction(arity = [1, 3])
    fun convertAsync(vararg args: Any?): Any? = impl.convertAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun toCsv(vararg args: Any?): Any? = impl.toCsv(args)

    @ScriptFunction(arity = [1, 3])
    fun toCsvAsync(vararg args: Any?): Any? = impl.toCsvAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun merge(vararg args: Any?): Any? = impl.merge(args)

    @ScriptFunction(arity = [1, 3])
    fun mergeAsync(vararg args: Any?): Any? = impl.mergeAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun split(vararg args: Any?): Any? = impl.split(args)

    @ScriptFunction(arity = [1, 3])
    fun splitAsync(vararg args: Any?): Any? = impl.splitAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun dedupe(vararg args: Any?): Any? = impl.dedupe(args)

    @ScriptFunction(arity = [1, 3])
    fun dedupeAsync(vararg args: Any?): Any? = impl.dedupeAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun recalc(vararg args: Any?): Any? = impl.recalc(args)

    @ScriptFunction(arity = [1, 2])
    fun recalcAsync(vararg args: Any?): Any? = impl.recalcAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun encrypt(vararg args: Any?): Any? = impl.encrypt(args)

    @ScriptFunction(arity = [1, 3])
    fun encryptAsync(vararg args: Any?): Any? = impl.encryptAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun decrypt(vararg args: Any?): Any? = impl.decrypt(args)

    @ScriptFunction(arity = [1, 3])
    fun decryptAsync(vararg args: Any?): Any? = impl.decryptAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun sniff(vararg args: Any?): Any? = impl.sniff(args)

    @ScriptFunction(arity = [1, 2])
    fun sniffAsync(vararg args: Any?): Any? = impl.sniffAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun open(vararg args: Any?): Any? = impl.open(args)

    @ScriptFunction(arity = [1, 2])
    fun openAsync(vararg args: Any?): Any? = impl.openAsync(args)

    @ScriptFunction(arity = [0, 1])
    fun create(vararg args: Any?): Any? = impl.create(args)

    @ScriptFunction(arity = [0, 1])
    fun createAsync(vararg args: Any?): Any? = impl.createAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun createWriter(vararg args: Any?): Any? = impl.createWriter(args)

    @ScriptFunction(arity = [1, 2])
    fun createWriterAsync(vararg args: Any?): Any? = impl.createWriterAsync(args)

    @ScriptFunction(arity = [1, 2])
    fun view(vararg args: Any?): Any? = impl.view(args)

    @ScriptFunction(arity = [1, 2])
    fun viewAsync(vararg args: Any?): Any? = impl.viewAsync(args)

    @ScriptFunction(arity = [3, 4])
    fun fill(vararg args: Any?): Any? = impl.fill(args)

    @ScriptFunction(arity = [3, 4])
    fun fillAsync(vararg args: Any?): Any? = impl.fillAsync(args)

    @ScriptFunction(arity = [1, 3])
    fun renderImage(vararg args: Any?): Any? = impl.renderImage(args)

    @ScriptFunction(arity = [1, 3])
    fun renderImageAsync(vararg args: Any?): Any? = impl.renderImageAsync(args)

}
