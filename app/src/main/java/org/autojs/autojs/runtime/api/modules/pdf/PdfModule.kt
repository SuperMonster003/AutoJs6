package org.autojs.autojs.runtime.api.modules.pdf

import org.autojs.autojs.runtime.ScriptRuntime
import org.autojs.autojs.runtime.api.modules.AugmentMembers
import org.autojs.autojs.runtime.api.modules.ScriptFunction
import org.autojs.autojs.runtime.api.modules.ScriptInstall
import org.autojs.autojs.runtime.api.modules.ScriptInstallNames
import org.autojs.autojs.runtime.api.modules.ScriptModule
import org.autojs.autojs.runtime.api.modules.ScriptModuleInstallation

/**
 * `pdf` (3-Paper PDF roadmap P1.3; functions with their `Async` forms, `PdfError` as a data property) on the script
 * module layer. Every member hands its arguments unchanged to [Pdf], which checks them, so values, argument errors and
 * the coded `PdfError`s are those of [Pdf]; the arities below are the ones [Pdf] accepts (`ScriptModuleArityTest`).
 *
 * zh-CN: 脚本模块层上的 `pdf` (3-Paper PDF 路线图 P1.3; 函数及其 `Async` 形式, `PdfError` 为数据属性). 每个成员把参数原样交给 [Pdf] 检查, 因此取值,
 * 参数错误与带错误码的 `PdfError` 都是 [Pdf] 的; 下面的参数个数就是 [Pdf] 接受的个数 (`ScriptModuleArityTest`).
 */
@ScriptModule(name = "pdf")
class PdfModule(private val runtime: ScriptRuntime) {

    private val impl by lazy { Pdf(runtime) }

    @ScriptInstall(names = [ScriptInstallNames(["PdfError"])])
    fun install(installation: ScriptModuleInstallation) = installation.onBuilt { AugmentMembers.defineProperties(impl.scriptProperties, it) }

    @ScriptFunction(arity = [0])
    fun isAvailable(vararg args: Any?): Any? = impl.isAvailable(runtime, args)

    @ScriptFunction(arity = [0])
    fun isAvailableAsync(vararg args: Any?): Any? = impl.isAvailableAsync(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun info(vararg args: Any?): Any? = impl.info(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun infoAsync(vararg args: Any?): Any? = impl.infoAsync(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun text(vararg args: Any?): Any? = impl.text(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun textAsync(vararg args: Any?): Any? = impl.textAsync(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun outline(vararg args: Any?): Any? = impl.outline(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun outlineAsync(vararg args: Any?): Any? = impl.outlineAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun search(vararg args: Any?): Any? = impl.search(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun searchAsync(vararg args: Any?): Any? = impl.searchAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun render(vararg args: Any?): Any? = impl.render(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun renderAsync(vararg args: Any?): Any? = impl.renderAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun renderToFile(vararg args: Any?): Any? = impl.renderToFile(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun renderToFileAsync(vararg args: Any?): Any? = impl.renderToFileAsync(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun images(vararg args: Any?): Any? = impl.images(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun imagesAsync(vararg args: Any?): Any? = impl.imagesAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun extractImages(vararg args: Any?): Any? = impl.extractImages(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun extractImagesAsync(vararg args: Any?): Any? = impl.extractImagesAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun merge(vararg args: Any?): Any? = impl.merge(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun mergeAsync(vararg args: Any?): Any? = impl.mergeAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun split(vararg args: Any?): Any? = impl.split(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun splitAsync(vararg args: Any?): Any? = impl.splitAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun extract(vararg args: Any?): Any? = impl.extract(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun extractAsync(vararg args: Any?): Any? = impl.extractAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun delete(vararg args: Any?): Any? = impl.delete(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun deleteAsync(vararg args: Any?): Any? = impl.deleteAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun reorder(vararg args: Any?): Any? = impl.reorder(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun reorderAsync(vararg args: Any?): Any? = impl.reorderAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun rotate(vararg args: Any?): Any? = impl.rotate(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun rotateAsync(vararg args: Any?): Any? = impl.rotateAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun fromImages(vararg args: Any?): Any? = impl.fromImages(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun fromImagesAsync(vararg args: Any?): Any? = impl.fromImagesAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun fromText(vararg args: Any?): Any? = impl.fromText(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun fromTextAsync(vararg args: Any?): Any? = impl.fromTextAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun fromHtml(vararg args: Any?): Any? = impl.fromHtml(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun fromHtmlAsync(vararg args: Any?): Any? = impl.fromHtmlAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun encrypt(vararg args: Any?): Any? = impl.encrypt(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun encryptAsync(vararg args: Any?): Any? = impl.encryptAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun decrypt(vararg args: Any?): Any? = impl.decrypt(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun decryptAsync(vararg args: Any?): Any? = impl.decryptAsync(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun forms(vararg args: Any?): Any? = impl.forms(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun formsAsync(vararg args: Any?): Any? = impl.formsAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun fillForm(vararg args: Any?): Any? = impl.fillForm(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun fillFormAsync(vararg args: Any?): Any? = impl.fillFormAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun watermark(vararg args: Any?): Any? = impl.watermark(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun watermarkAsync(vararg args: Any?): Any? = impl.watermarkAsync(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun stamp(vararg args: Any?): Any? = impl.stamp(runtime, args)

    @ScriptFunction(arity = [2, 3])
    fun stampAsync(vararg args: Any?): Any? = impl.stampAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun addTextLayer(vararg args: Any?): Any? = impl.addTextLayer(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun addTextLayerAsync(vararg args: Any?): Any? = impl.addTextLayerAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun compress(vararg args: Any?): Any? = impl.compress(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun compressAsync(vararg args: Any?): Any? = impl.compressAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun setInfo(vararg args: Any?): Any? = impl.setInfo(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun setInfoAsync(vararg args: Any?): Any? = impl.setInfoAsync(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun setOutline(vararg args: Any?): Any? = impl.setOutline(runtime, args)

    @ScriptFunction(arity = [2, 4])
    fun setOutlineAsync(vararg args: Any?): Any? = impl.setOutlineAsync(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun makeSearchable(vararg args: Any?): Any? = impl.makeSearchable(runtime, args)

    @ScriptFunction(arity = [1, 3])
    fun makeSearchableAsync(vararg args: Any?): Any? = impl.makeSearchableAsync(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun open(vararg args: Any?): Any? = impl.open(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun openAsync(vararg args: Any?): Any? = impl.openAsync(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun view(vararg args: Any?): Any? = impl.view(runtime, args)

    @ScriptFunction(arity = [1, 2])
    fun viewAsync(vararg args: Any?): Any? = impl.viewAsync(runtime, args)
}
