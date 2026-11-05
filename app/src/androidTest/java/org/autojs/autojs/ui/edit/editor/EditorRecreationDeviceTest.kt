package org.autojs.autojs.ui.edit.editor

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.storage.file.StableDraftFileHelper
import org.autojs.autojs.ui.ActivityRecreationSupport
import org.autojs.autojs.ui.ActivityRecreationSupport.Path
import org.autojs.autojs.ui.edit.EditActivity
import org.autojs.autojs.ui.edit.EditorView
import org.autojs.autojs.ui.edit.editor.engine.EditorEnginePreferences
import org.autojs.autojs.ui.edit.editor.engine.EditorEngineType
import org.autojs.autojs6.R
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * feedback-680 P4.2: an editor with unsaved changes comes back with its draft, its file and its selection after
 * the activity is recreated from saved state. Small drafts travel inside the saved state (Bundle), large ones
 * through a draft file whose path is saved instead.
 *
 * zh-CN:
 * feedback-680 P4.2: 有未保存修改的编辑器从保存状态重建后, 草稿, 文件与选区都应恢复. 小草稿随保存状态 (Bundle) 传递,
 * 大草稿写入草稿文件, 保存状态只记录其路径.
 */
@RunWith(AndroidJUnit4::class)
class EditorRecreationDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val support = ActivityRecreationSupport(instrumentation)
    private val previousPreferences = PREFERENCE_KEYS.associateWith { key ->
        Pref.get().contains(key) to Pref.get().getString(key, null)
    }
    private val activities = CopyOnWriteArrayList<EditActivity>()
    private val files = CopyOnWriteArrayList<File>()

    @After
    fun tearDown() {
        support.onMain {
            activities.filterNot { it.isDestroyed }.forEach { it.finishAndRemoveTask() }
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(ACTIVITY_FINISH_DELAY_MS)
        files.forEach { file ->
            StableDraftFileHelper(context, file.absolutePath).deleteDraft()
            file.delete()
        }
        Pref.get().edit().apply {
            previousPreferences.forEach { (key, previous) ->
                if (previous.first) putString(key, previous.second) else remove(key)
            }
        }.commit()
    }

    @Test
    fun smallDraftSurvivesInProcessRecreation() = verifyDraftRoundTrip(Path.RECREATE, SMALL_BASELINE)

    @Test
    fun largeDraftSurvivesInProcessRecreation() = verifyDraftRoundTrip(Path.RECREATE, buildText(LARGE_DRAFT_CHARS))

    @Test
    fun smallDraftSurvivesDontKeepActivities() = verifyDraftRoundTrip(Path.DONT_KEEP_ACTIVITIES, SMALL_BASELINE)

    @Test
    fun largeDraftSurvivesDontKeepActivities() = verifyDraftRoundTrip(Path.DONT_KEEP_ACTIVITIES, buildText(LARGE_DRAFT_CHARS))

    /**
     * The largest draft that still travels inside the saved state must survive the trip through the system server.
     * zh-CN: 仍随保存状态传递的最大草稿, 也必须能经系统服务往返.
     */
    @Test
    fun largestBundleDraftSurvivesDontKeepActivities() =
        verifyDraftRoundTrip(Path.DONT_KEEP_ACTIVITIES, buildText(BUNDLE_DRAFT_LIMIT_CHARS).take(BUNDLE_DRAFT_LIMIT_CHARS - UNSAVED_EDIT.length - 1))

    /**
     * A draft just below the former 256 K-character Bundle limit made a saved state of about 524 KB, and the app
     * crashed with TransactionTooLargeException once the editor stopped (feedback-680 P4.1); it now goes to a draft file.
     * zh-CN: 略低于原 256 K 字符 Bundle 上限的草稿会产生约 524 KB 的保存状态, 编辑器一停止应用即因
     * TransactionTooLargeException 崩溃 (feedback-680 P4.1); 现在它写入草稿文件.
     */
    @Test
    fun draftBelowFormerBundleLimitSurvivesDontKeepActivities() =
        verifyDraftRoundTrip(Path.DONT_KEEP_ACTIVITIES, buildText(FORMER_BUNDLE_DRAFT_LIMIT_CHARS).take(FORMER_BUNDLE_DRAFT_LIMIT_CHARS - UNSAVED_EDIT.length - 1))

    private fun verifyDraftRoundTrip(path: Path, baseline: String) {
        val file = File(context.cacheDir, "p4-recreation-${SystemClock.uptimeMillis()}.js").apply { writeText(baseline) }
        files += file
        val first = launch(file)
        val editor = editorOf(first)
        awaitState(editor, baseline, dirty = false, "The editor should load ${file.name} cleanly")

        val expected = baseline + UNSAVED_EDIT
        val large = expected.length >= BUNDLE_DRAFT_LIMIT_CHARS
        support.onMain {
            editor.editor.jumpToEnd()
            editor.editor.insert(UNSAVED_EDIT)
        }
        awaitState(editor, expected, dirty = true, "The unsaved edit should mark the editor dirty")
        val selection = SELECTION_START to SELECTION_START + 11
        support.onMain { editor.editor.selectRange(selection.first, selection.second) }

        val (state, parcelSize) = support.captureSavedState(first)
        Log.i(TAG, "path=$path large=$large textLength=${expected.length} savedStateParcelBytes=$parcelSize")
        assertTrue(
            "The saved state ($parcelSize bytes) should stay below $SAVED_STATE_BUDGET_BYTES bytes, it travels through a shared binder buffer",
            parcelSize < SAVED_STATE_BUDGET_BYTES,
        )
        if (large) {
            val draftPath = state.getString(STATE_DRAFT_PATH)
            assertNotNull("A large draft should be saved to a draft file", draftPath)
            assertFalse("A large draft should not travel inside the saved state", state.containsKey(STATE_DRAFT_TEXT))
            assertEquals(expected, File(draftPath!!).readText())
        } else {
            assertEquals(expected, state.getString(STATE_DRAFT_TEXT))
        }

        val restoredActivity = support.recreate(path, first, EditActivity::class.java)
        activities += restoredActivity
        val restored = editorOf(restoredActivity)
        awaitState(restored, expected, dirty = true, "The recreated editor should show the unsaved draft ($path)")
        support.waitUntil("The recreated editor should restore the selection ($path)") {
            support.onMain { restored.editor.selection.let { it.startOffset to it.endOffset } } == selection
        }
        assertEquals(file.absolutePath, support.onMain { restored.uri?.path })
        assertEquals(file.nameWithoutExtension, support.onMain { restored.name })
        assertTrue("The recreated editor should still offer saving", support.onMain { restored.shouldSaveDraft() })
        assertEquals("The file on disk should stay untouched", baseline, file.readText())
    }

    private fun launch(file: File): EditActivity {
        EditorEnginePreferences.set(EditorEngineType.NATIVE)
        val intent = Intent(context, EditActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EditorView.EXTRA_PATH, file.absolutePath)
            .putExtra(EditorView.EXTRA_NAME, file.nameWithoutExtension)
        val monitor = instrumentation.addMonitor(EditActivity::class.java.name, null, false)
        val launched = try {
            context.startActivity(intent)
            instrumentation.waitForMonitorWithTimeout(monitor, LAUNCH_TIMEOUT_MS) as? EditActivity
        } finally {
            instrumentation.removeMonitor(monitor)
        }
        assertNotNull("EditActivity should launch for ${file.name}", launched)
        activities += launched!!
        return launched
    }

    private fun editorOf(activity: EditActivity): EditorView =
        support.onMain { activity.findViewById<EditorView>(R.id.editor_view) }

    private fun awaitState(editor: EditorView, text: String, dirty: Boolean, message: String) {
        support.waitUntil(message, LOAD_TIMEOUT_MS) {
            support.onMain {
                editor.editor.isReady &&
                    !editor.editor.isLoadingText &&
                    editor.isTextChanged == dirty &&
                    editor.editor.textSnapshot == text
            }
        }
    }

    private fun buildText(minimumLength: Int): String = buildString(minimumLength + 64) {
        var index = 0
        while (length < minimumLength) {
            append("log(\"p4 draft line ").append(index.toString().padStart(6, '0')).append("\");\n")
            index++
        }
    }

    private companion object {
        private const val TAG = "P4Recreation"
        private val PREFERENCE_KEYS = listOf(
            EditorEnginePreferences.KEY_EDITOR_ENGINE,
            EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE,
        )

        /** Keys written by EditorDraftService. zh-CN: EditorDraftService 写入的键. */
        private const val STATE_DRAFT_TEXT = "text"
        private const val STATE_DRAFT_PATH = "path"

        private const val SMALL_BASELINE = "var p4 = \"baseline\";\nlog(p4);\n"
        private const val UNSAVED_EDIT = "// p4 unsaved edit\n"

        /** SMALL_DRAFT_TEXT_THRESHOLD of EditorDraftService. zh-CN: EditorDraftService 的 SMALL_DRAFT_TEXT_THRESHOLD. */
        private const val BUNDLE_DRAFT_LIMIT_CHARS = 16 * 1024

        /** The Bundle limit before feedback-680 P4.3. zh-CN: feedback-680 P4.3 之前的 Bundle 上限. */
        private const val FORMER_BUNDLE_DRAFT_LIMIT_CHARS = 256 * 1024

        /** Above both Bundle limits, below the large file threshold. zh-CN: 超过新旧两个 Bundle 上限, 低于大文件阈值. */
        private const val LARGE_DRAFT_CHARS = 300 * 1024

        /**
         * Android suggests keeping saved state under 50 KB; the editor's own views take about 12 KB.
         * zh-CN: Android 建议保存状态低于 50 KB; 编辑器自身的视图约占 12 KB.
         */
        private const val SAVED_STATE_BUDGET_BYTES = 64 * 1024

        private const val SELECTION_START = 4
        private const val LAUNCH_TIMEOUT_MS = 45_000L
        private const val LOAD_TIMEOUT_MS = 45_000L
        private const val ACTIVITY_FINISH_DELAY_MS = 500L
    }

}
