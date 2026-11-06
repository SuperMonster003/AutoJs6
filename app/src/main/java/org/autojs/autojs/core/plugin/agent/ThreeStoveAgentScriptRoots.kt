package org.autojs.autojs.core.plugin.agent

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import org.autojs.autojs.project.AgentScriptCatalog
import org.autojs.plugin.three.stove.agent.api.ThreeStoveAgentContract
import java.io.File
import java.io.StringReader

/** The authenticated plugin may propose roots, never grants or other host configuration. */
internal object ThreeStoveAgentScriptRoots {
    fun configuration(json: String): String {
        require(json.toByteArray(Charsets.UTF_8).size <= ThreeStoveAgentContract.MAX_CONTEXT_BYTES)
        val roots = linkedSetOf<String>()
        JsonReader(StringReader(json)).use { reader ->
            @Suppress("DEPRECATION")
            reader.isLenient = false
            reader.beginObject()
            var seen = false
            while (reader.hasNext()) {
                require(reader.nextName() == "scriptRoots" && !seen)
                seen = true
                reader.beginArray()
                while (reader.hasNext()) {
                    require(reader.peek() == JsonToken.STRING && roots.size < 32)
                    val raw = reader.nextString()
                    require(raw.startsWith('/') && raw.toByteArray(Charsets.UTF_8).size <= 1024)
                    require(raw.none { it < ' ' || it == '\\' } && raw.split('/').none { it == "." || it == ".." })
                    val path = raw.trimEnd('/')
                    require(path.isNotEmpty() && roots.add(path))
                }
                reader.endArray()
            }
            reader.endObject()
            require(reader.peek() == JsonToken.END_DOCUMENT)
        }
        return JsonObject().apply { add("scriptRoots", JsonArray().apply { roots.sorted().forEach(::add) }) }.toString()
    }

    /**
     * Whether the host accepts the roots of a normalized [configuration] now, by the rule the link applies
     * when it prepares them ([AgentScriptCatalog]): each root is an existing directory under one of the
     * [visibleRoots] (outside hidden directories and Android/data or Android/obb) and not a parent of
     * [workingDirectory]; the working directory itself is accepted. Checked before a connection is attempted,
     * so a rejected directory is answered at once instead of surfacing as a failed attach (issue #589).
     */
    fun accepted(configuration: String, workingDirectory: File, visibleRoots: List<File>): Boolean = runCatching {
        val roots = JsonParser.parseString(configuration).asJsonObject.getAsJsonArray("scriptRoots").map { File(it.asString) }
        AgentScriptCatalog(workingDirectory, visibleRoots, roots)
    }.isSuccess
}
