package org.autojs.autojs.external

import android.content.Intent
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.script.JavaScriptFileSource
import org.autojs.autojs.script.SequenceScriptSource
import org.autojs.autojs.script.StringScriptSource
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScriptIntentLaunchCompatibilityTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule
    val temporaryFolder = TemporaryFolder(context.cacheDir)

    @Test
    fun bareDataPathAndFileUriResolveToTheSameScript() {
        val file = temporaryFolder.newFile("外部脚本 with spaces.js").apply {
            writeText("// issue 587\nvar result = 587;")
        }
        val barePath = prepare(Intent().setData(Uri.parse(file.path)))
        val fileUri = prepare(Intent().setData(Uri.fromFile(file)))

        for (prepared in listOf(barePath, fileUri)) {
            val source = prepared.launch.source as JavaScriptFileSource
            assertEquals(file.canonicalFile, source.file.canonicalFile)
            assertEquals(file.readText(), source.script)
            assertEquals(file.parent, prepared.launch.workingDirectory)
            assertEquals(file.parent, prepared.config.workingDirectory)
        }
    }

    @Test
    fun bareDataPathPreservesPreExecuteScriptAndExecutionOptions() {
        val file = temporaryFolder.newFile("main.js").apply { writeText("before += 1;") }
        val prefix = "var before = 586;\n"
        val intent = Intent().setData(Uri.parse(file.path))
            .putExtra(ScriptIntents.EXTRA_KEY_PRE_EXECUTE_SCRIPT, prefix)
            .putExtra(ScriptIntents.EXTRA_KEY_DELAY, 25L)
            .putExtra(ScriptIntents.EXTRA_KEY_LOOP_TIMES, 3)
            .putExtra(ScriptIntents.EXTRA_KEY_LOOP_INTERVAL, 50L)

        val prepared = prepare(intent)
        val source = prepared.launch.source as SequenceScriptSource
        assertEquals(prefix, source.firstScriptSource.script)
        assertEquals(file.readText(), source.secondScriptSource.script)
        assertEquals(25L, prepared.config.delay)
        assertEquals(3, prepared.config.loopTimes)
        assertEquals(50L, prepared.config.interval)
        assertSame(intent, prepared.config.getArgument("intent"))
    }

    @Test
    fun pathJsonAndInlineScriptExtrasRemainSupportedWithoutData() {
        val file = temporaryFolder.newFile("main.js").apply { writeText("// legacy extras") }
        val json = JSONObject().put(ScriptIntents.EXTRA_KEY_PATH, file.path).toString()
        for (intent in listOf(
            Intent().putExtra(ScriptIntents.EXTRA_KEY_PATH, file.path),
            Intent().putExtra(ScriptIntents.EXTRA_KEY_JSON, json),
        )) {
            val source = prepare(intent).launch.source as JavaScriptFileSource
            assertEquals(file.canonicalFile, source.file.canonicalFile)
        }
        val script = "var result = 587;"
        val source = prepare(Intent().putExtra(ScriptIntents.EXTRA_KEY_PRE_EXECUTE_SCRIPT, script))
            .launch.source as StringScriptSource
        assertEquals(script, source.script)
    }

    @Test
    fun unsupportedSchemesAndConflictingPayloadsRemainRejected() {
        for (scheme in listOf("https", "ftp", "custom")) {
            val failure = assertThrows(ScriptIntentBoundaryException::class.java) {
                prepare(Intent().setData(Uri.parse("$scheme://example.com/main.js")))
            }
            assertSame(ScriptIntentBoundaryError.URI_SCHEME_UNSUPPORTED, failure.error)
        }
        for (key in listOf(ScriptIntents.EXTRA_KEY_PATH, ScriptIntents.EXTRA_KEY_JSON)) {
            val failure = assertThrows(ScriptIntentBoundaryException::class.java) {
                prepare(Intent().setData(Uri.parse("/sdcard/main.js")).putExtra(key, "other"))
            }
            assertSame(ScriptIntentBoundaryError.URI_PAYLOAD_CONFLICT, failure.error)
        }
    }

    private fun prepare(intent: Intent) = requireNotNull(ScriptIntents.prepareLaunch(context, intent))
}
