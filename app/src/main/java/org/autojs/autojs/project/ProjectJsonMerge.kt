package org.autojs.autojs.project

import com.google.gson.GsonBuilder
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.annotations.SerializedName
import org.autojs.autojs.annotation.SerializedNameCompatible
import org.autojs.autojs.pio.PFiles
import java.io.File
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * Writes a [ProjectConfig] back into the project.json it came from without losing what ProjectConfig does not model
 * (maintainer, 2026-11-19): a key ProjectConfig does not know (for example `entryMode` of a Python project, `scripts` of
 * AutoJs4, or a key of another tool) stays where it was, also inside a nested object such as `launchConfig` or `agent`.
 * A key ProjectConfig writes takes the new value at its old position, a new key goes to the end, and a key ProjectConfig
 * models but no longer writes (a value cleared to null, or a second spelling of the same key) is removed.
 *
 * zh-CN:
 *
 * 把 [ProjectConfig] 写回它所来自的 project.json, 不丢失 ProjectConfig 不认识的内容 (维护者, 2026-11-19): ProjectConfig 不认识的键
 * (例如 Python 项目的 `entryMode`, AutoJs4 的 `scripts`, 其他工具的键) 原样留在原位置, 在 `launchConfig`, `agent` 等嵌套对象中也是如此.
 * ProjectConfig 写出的键在原位置取新值, 新出现的键放在末尾; ProjectConfig 认识但不再写出的键 (值被清空, 或同一个键的另一种写法) 被删除.
 */
object ProjectJsonMerge {

    private val gson = GsonBuilder().setPrettyPrinting().create()

    private val NON_ALPHANUMERIC = Regex("[^a-zA-Z0-9]")

    // Classes read with FuzzyDeserializer (see ProjectConfig): their keys match ignoring case and non-alphanumerics.
    // zh-CN: 经 FuzzyDeserializer 读取的类 (见 ProjectConfig): 键名匹配时忽略大小写与非字母数字字符.
    private val FUZZY_MODELS = setOf<Class<*>>(ProjectConfig::class.java, LaunchConfig::class.java, ScriptConfig::class.java, BuildInfo::class.java)

    /**
     * The text to write: [written] (what [ProjectConfig.toJson] produced) merged into [original] (the file before the save).
     * Without an original file, or when either text is not a JSON object, it is [written] itself.
     *
     * zh-CN: 要写入的文本: 把 [written] ([ProjectConfig.toJson] 的结果) 并入 [original] (保存前的文件内容). 没有原文件,
     * 或任一文本不是 JSON 对象时, 就是 [written] 本身.
     */
    @JvmStatic
    fun merge(original: String?, written: String): String {
        val source = original?.let(::parseObject) ?: return written
        val target = parseObject(written) ?: return written
        return gson.toJson(mergeObject(source, target, Model.of(ProjectConfig::class.java)))
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { JsonParser.parseString(text) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject

    /**
     * Writes [written] merged into the project.json at [path] (see [merge]) and returns the text written.
     *
     * zh-CN: 把 [written] 并入 [path] 处的 project.json 后写入 (见 [merge]), 返回写入的文本.
     */
    @JvmStatic
    fun write(path: String, written: String): String {
        val file = File(path)
        val original = if (file.isFile) runCatching { file.readText() }.getOrNull() else null
        return merge(original, written).also { PFiles.write(path, it) }
    }

    private fun mergeObject(source: JsonObject, target: JsonObject, model: Model?): JsonObject {
        val result = JsonObject()
        source.entrySet().forEach { (key, value) ->
            val field = model?.field(key)
            when {
                target.has(key) -> result.add(key, mergeValue(value, target.get(key), field))
                // A key the model reads but the save no longer writes, or writes with another spelling ("Use canonical keys"),
                // which then takes its place. zh-CN: 模型会读取但保存时不再写出, 或改用另一种写法写出 ("改用规范键名") 的键;
                // 后者占据它的位置.
                field != null -> target.keySet()
                    .firstOrNull { it !in source.keySet() && !result.has(it) && model.field(it) == field }
                    ?.let { renamed -> result.add(renamed, mergeValue(value, target.get(renamed), field)) }
                // A key nothing here reads. zh-CN: 此处无人读取的键.
                else -> result.add(key, value)
            }
        }
        target.entrySet().forEach { (key, value) ->
            if (!result.has(key)) result.add(key, value)
        }
        return result
    }

    private fun mergeValue(old: JsonElement, new: JsonElement, field: Field?): JsonElement {
        if (!old.isJsonObject || !new.isJsonObject) return new
        // An object of a known class drops the keys that class no longer writes; any other object keeps its old keys.
        // zh-CN: 已知类的对象删去该类不再写出的键; 其他对象保留原有的键.
        return mergeObject(old.asJsonObject, new.asJsonObject, field?.type?.let(Model::of))
    }

    private class Model(private val fuzzy: Boolean, private val fields: Map<String, Field>) {

        fun field(key: String): Field? = fields[normalize(key, fuzzy)]

        companion object {

            fun of(type: Class<*>): Model? {
                if (type.isPrimitive || type.isArray || !type.name.startsWith("org.autojs.")) return null
                val fuzzy = type in FUZZY_MODELS
                val fields = LinkedHashMap<String, Field>()
                type.declaredFields
                    .filterNot { Modifier.isStatic(it.modifiers) || Modifier.isTransient(it.modifiers) || it.isSynthetic }
                    .forEach { field ->
                        val serializedName = field.getAnnotation(SerializedName::class.java)
                        val names = listOf(serializedName?.value ?: field.name) +
                                serializedName?.alternate.orEmpty() +
                                field.getAnnotation(SerializedNameCompatible::class.java)?.with?.map { it.value }.orEmpty()
                        names.forEach { fields.putIfAbsent(normalize(it, fuzzy), field) }
                    }
                return Model(fuzzy, fields)
            }

        }

    }

    private fun normalize(key: String, fuzzy: Boolean) = if (fuzzy) key.replace(NON_ALPHANUMERIC, "").lowercase() else key

}
