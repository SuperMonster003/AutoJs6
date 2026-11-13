package org.autojs.plugin.debug.adapter.api

import java.lang.reflect.Modifier

/** Reflects the `const val` members (String, Int, Long) of the contract objects for the tests. */
internal object ContractConstants {

    val OBJECTS: List<Class<*>> = listOf(
        DebugAdapterActions::class.java,
        DebugAdapterIds::class.java,
        DebugAdapterCapabilityKeys::class.java,
        DebugAdapterContract::class.java,
        DebugAdapterFields::class.java,
    )

    private val CONSTANT_TYPES: Set<Class<*>> = setOf(
        String::class.java,
        Int::class.javaPrimitiveType!!,
        Long::class.javaPrimitiveType!!,
    )

    /** Constant name to value, in declaration order. */
    fun of(type: Class<*>): Map<String, Any> =
        type.declaredFields
            .filter { field ->
                Modifier.isStatic(field.modifiers) &&
                    Modifier.isFinal(field.modifiers) &&
                    Modifier.isPublic(field.modifiers) &&
                    field.type in CONSTANT_TYPES
            }
            .associateTo(LinkedHashMap<String, Any>()) { field -> field.name to checkNotNull(field.get(null)) { field.name } }

    fun strings(type: Class<*>): Map<String, String> =
        of(type).filterValues { it is String }.mapValues { (_, value) -> value as String }

    fun stringsWithPrefix(type: Class<*>, prefix: String): Map<String, String> =
        strings(type).filterKeys { it.startsWith(prefix) }
}
