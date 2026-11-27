package org.autojs.autojs.runtime.api.modules.alarms

import java.util.regex.Pattern

/**
 * A script `RegExp` in the value tree of the `alarms` module; only `filter.label` accepts it.
 *
 * zh-CN: `alarms` 模块值树中的脚本 `RegExp`; 只有 `filter.label` 接受它.
 */
internal class AlarmScriptRegex(val pattern: Pattern, private val literal: String) {
    override fun toString(): String = literal
}

/**
 * A script value with no place in an option (a function, a Java object, ...); [description] names it in the error.
 *
 * zh-CN: 在选项里没有位置的脚本值 (函数, Java 对象等); [description] 在错误信息里指称它.
 */
internal class AlarmScriptOpaque(private val description: String) {
    override fun toString(): String = description
}
