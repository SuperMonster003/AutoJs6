package org.autojs.autojs.ui.edit

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import androidx.test.platform.app.InstrumentationRegistry
import org.autojs.autojs.core.plugin.center.PluginEnableStore
import org.autojs.autojs.core.plugin.editor.AceEditorPluginStateMonitor
import org.autojs.autojs.core.pref.Pref
import org.autojs.autojs.core.pref.keys.EditorKeys
import org.autojs.autojs.ui.edit.editor.engine.AceScriptEditorEngine
import org.autojs.autojs.ui.edit.editor.engine.EditorEnginePreferences
import org.autojs.autojs.ui.edit.editor.engine.EditorEngineType
import org.autojs.autojs.ui.edit.editor.engine.ScriptEditorEngine
import org.autojs.autojs.ui.edit.theme.AceEditorThemes
import org.autojs.plugin.editor.api.EditorPluginContract
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicReference

/**
 * What the editor shows while its engine comes up, frame by frame (it is skipped without the Ace editor plugin).
 *
 * The view of the Ace plugin has colors of its own until the host tells it the editor theme: light ones unless the system is
 * in night mode. A frame drawn in between is a flash, a white one over a dark theme. It was seen on a Xiaomi Pad
 * (968e9f18, HyperOS, system in day mode, a dark editor theme) on every opening of a file: the plugin had been reinstalled
 * while AutoJs6 was running, every editor opened afterwards took that old change for a new one, threw its fresh Ace session
 * away and attached a second one, whose theme came one frame late. A device in night mode reloads just the same and only
 * hides it, so the tests look at the color of the engine view before every frame instead of at pixels, with a theme whose
 * background is neither of the plugin's own.
 *
 * zh-CN: 编辑器在引擎就绪过程中逐帧显示的内容 (未安装 Ace 编辑器插件时跳过).
 *
 * Ace 插件的视图在宿主告知编辑器主题之前显示它自己的颜色: 系统不在夜间模式时是浅色. 其间画出的一帧就是一次闪烁, 在深色主题上是白闪.
 * 它出现在一台小米平板 (968e9f18, HyperOS, 系统日间模式, 深色编辑器主题) 每次打开文件时: 插件在 AutoJs6 运行期间被重装过,
 * 此后打开的每个编辑器都把这次旧变更当成新变更, 丢弃刚建好的 Ace 会话并挂上第二个, 而后者的主题晚了一帧. 夜间模式的设备同样会重载,
 * 只是看不出来, 所以测试在每一帧之前检查引擎视图的颜色而不是像素, 并使用背景色与插件自带的两种颜色都不同的主题.
 */
class EditorEnginePresentationDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val application = context.applicationContext as Application

    private val themeKeys = listOf(EditorKeys.EDITOR_THEME, EditorKeys.EDITOR_THEME_LIGHT, EditorKeys.EDITOR_THEME_DARK)
    private var originalThemes: List<String?> = emptyList()
    private var originalEngine: String? = null
    private var originalSelectionMode: String? = null
    private var originalPluginEnabled = true
    private var preferencesCaptured = false

    private val recorder = AtomicReference<FrameRecorder?>()
    private val lifecycleCallbacks = object : Application.ActivityLifecycleCallbacks {
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

        // After onCreate has built the editor and before its first frame. zh-CN: 在 onCreate 建好编辑器之后, 第一帧之前.
        override fun onActivityStarted(activity: Activity) {
            if (activity !is EditActivity || recorder.get() != null) return
            val editorView = findEditorView(activity.window.decorView) ?: return
            recorder.set(FrameRecorder(editorView).also { editorView.viewTreeObserver.addOnPreDrawListener(it) })
        }

        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    private var activity: EditActivity? = null
    private var document: File? = null

    @Before
    fun setUp() {
        assumeTrue("Ace editor plugin is not installed", isPluginInstalled())
        runOnMainSync {
            originalThemes = themeKeys.map { it.storedOrNull() }
            originalEngine = Pref.get().getString(EditorEnginePreferences.KEY_EDITOR_ENGINE, null)
            originalSelectionMode = Pref.get().getString(EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE, null)
            originalPluginEnabled = PluginEnableStore.isEnabled(context, EditorPluginContract.DEFAULT_PACKAGE_NAME, defaultEnabled = true)
            preferencesCaptured = true
            PluginEnableStore.setEnabled(context, EditorPluginContract.DEFAULT_PACKAGE_NAME, true)
            AceEditorPluginStateMonitor.refresh(AceEditorPluginStateMonitor.Cause.PLUGIN_STATE_CHANGED)
        }
        instrumentation.waitForIdleSync()
        assumeTrue(
            "Installed Ace editor plugin is not eligible for host loading",
            runOnMainSync { AceEditorPluginStateMonitor.current(context).available },
        )
        val effectiveType = runOnMainSync {
            // The editor resolves its theme with the night mode of its activity, so the unified theme and both separate ones are set.
            // zh-CN: 编辑器按其 Activity 的夜间模式解析主题, 因此同时设置统一主题与分开的亮色 / 暗色主题.
            themeKeys.forEach { it.set(THEME_NAME, commit = true) }
            EditorEnginePreferences.selectByUser(context, EditorEngineType.ACE).effectiveType
        }
        assertEquals(EditorEngineType.ACE, effectiveType)
        document = File(context.cacheDir, "editor-engine-presentation-${SystemClock.uptimeMillis()}.js").apply {
            writeText(SOURCE_TEXT)
        }
        application.registerActivityLifecycleCallbacks(lifecycleCallbacks)
    }

    @After
    fun tearDown() {
        application.unregisterActivityLifecycleCallbacks(lifecycleCallbacks)
        activity?.let { launched ->
            runOnMainSync { if (!launched.isDestroyed) launched.finishAndRemoveTask() }
            instrumentation.waitForIdleSync()
        }
        if (preferencesCaptured) {
            runOnMainSync {
                themeKeys.forEachIndexed { index, key ->
                    originalThemes[index]?.let { key.set(it, commit = true) } ?: key.remove(commit = true)
                }
                Pref.get().edit().apply {
                    originalEngine?.let { putString(EditorEnginePreferences.KEY_EDITOR_ENGINE, it) }
                        ?: remove(EditorEnginePreferences.KEY_EDITOR_ENGINE)
                    originalSelectionMode?.let { putString(EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE, it) }
                        ?: remove(EditorEnginePreferences.KEY_EDITOR_ENGINE_SELECTION_MODE)
                }.commit()
                PluginEnableStore.setEnabled(context, EditorPluginContract.DEFAULT_PACKAGE_NAME, originalPluginEnabled)
                AceEditorPluginStateMonitor.refresh(AceEditorPluginStateMonitor.Cause.PLUGIN_STATE_CHANGED)
            }
        }
        document?.delete()
    }

    /**
     * The plugin package was replaced while AutoJs6 was running and before the editor opened: the session of the editor was
     * created from the replaced package already, so it stays, and Ace is loaded once.
     *
     * zh-CN: 插件包在 AutoJs6 运行期间, 编辑器打开之前被替换: 编辑器的会话本来就是从替换后的包创建的, 因此保留它, Ace 只加载一次.
     */
    @Test
    fun anEditorOpenedAfterThePluginWasReplacedKeepsItsSessionAndItsTheme() {
        runOnMainSync { AceEditorPluginStateMonitor.refresh(AceEditorPluginStateMonitor.Cause.PACKAGE_REPLACED) }
        assertTrue(
            "the replaced package is the latest plugin change and asks open editors for a new session",
            runOnMainSync { AceEditorPluginStateMonitor.latestChange(context).requiresSessionReload },
        )

        val editorView = launchEditor()
        val firstEngine = runOnMainSync { editorView.editor }
        assertEquals(EditorEngineType.ACE, firstEngine.engineType)
        awaitPresented(editorView)
        // A reload waits for the document and then for the text of the old session. zh-CN: 重载要等文档加载完, 再等旧会话交出文本.
        SystemClock.sleep(SETTLE_MILLIS)
        instrumentation.waitForIdleSync()
        awaitPresented(editorView)

        assertSame("the editor keeps the session it was opened with", firstEngine, runOnMainSync { editorView.editor })
        val frames = recordedFrames()
        assertEquals("one engine was shown: $frames", 1, frames.map(Frame::engine).distinct().size)
        assertThemedFrames(frames)
    }

    /**
     * The plugin package is replaced while the editor is open: the editor loads a new session, and the view of that session
     * has the editor theme in its first frame.
     *
     * zh-CN: 插件包在编辑器打开期间被替换: 编辑器加载新会话, 新会话的视图在它的第一帧就是编辑器主题.
     */
    @Test
    fun aSessionReloadedInAnOpenEditorIsThemedFromItsFirstFrame() {
        val editorView = launchEditor()
        val firstEngine = runOnMainSync { editorView.editor }
        assertEquals(EditorEngineType.ACE, firstEngine.engineType)
        awaitPresented(editorView)

        runOnMainSync { AceEditorPluginStateMonitor.refresh(AceEditorPluginStateMonitor.Cause.PACKAGE_REPLACED) }
        waitUntil("the open editor did not load a new Ace session after the plugin was replaced") {
            runOnMainSync { editorView.editor !== firstEngine }
        }
        awaitPresented(editorView)

        val secondEngine = runOnMainSync { editorView.editor }
        assertNotSame(firstEngine, secondEngine)
        assertEquals(EditorEngineType.ACE, secondEngine.engineType)
        assertEquals(SOURCE_TEXT, runOnMainSync { secondEngine.textSnapshot })
        val frames = recordedFrames()
        assertEquals("both sessions were shown: $frames", 2, frames.map(Frame::engine).distinct().size)
        assertThemedFrames(frames)
    }

    private fun launchEditor(): EditorView {
        val file = checkNotNull(document)
        val intent = Intent(context, EditActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EditorView.EXTRA_PATH, file.canonicalPath)
            .putExtra(EditorView.EXTRA_NAME, file.nameWithoutExtension)
        val launched = instrumentation.startActivitySync(intent) as EditActivity
        activity = launched
        instrumentation.waitForIdleSync()
        return runOnMainSync { checkNotNull(findEditorView(launched.window.decorView)) { "no EditorView in EditActivity" } }
    }

    /** Waits until the current engine shows the document: ready, loaded, and for Ace its first paint reported. */
    private fun awaitPresented(editorView: EditorView) {
        var state = ""
        val deadline = SystemClock.uptimeMillis() + PRESENTED_TIMEOUT_MILLIS
        while (SystemClock.uptimeMillis() < deadline) {
            val presented = runOnMainSync {
                val engine = editorView.editor
                val firstPaint = (engine as? AceScriptEditorEngine)?.createAceDiagnosticsSnapshot()?.lastFirstPaintAtUptimeMillis
                state = "engine=${engine.engineType},ready=${engine.isReady},loading=${engine.isLoadingText},firstPaint=$firstPaint"
                engine.isReady && !engine.isLoadingText && engine.textSnapshot == SOURCE_TEXT &&
                    (engine !is AceScriptEditorEngine || firstPaint != null)
            }
            if (presented) return
            SystemClock.sleep(50L)
        }
        fail("the editor did not show the document: $state")
    }

    private fun recordedFrames(): List<Frame> {
        instrumentation.waitForIdleSync()
        return checkNotNull(recorder.get()) { "no frame of the editor was observed" }.frames.toList()
    }

    private fun assertThemedFrames(frames: List<Frame>) {
        val expected = checkNotNull(AceEditorThemes.findByName(THEME_NAME)) { "no Ace theme $THEME_NAME" }.backgroundColor
        assumeTrue("the view of this Ace plugin has no plain background color", frames.any { it.background != null })
        val other = frames.withIndex().filter { it.value.background != expected }
        assertTrue(
            "frames whose engine view was not in the editor theme ${expected.hex()}: " +
                other.joinToString { "#${it.index} ${it.value}" } + " of ${frames.size}",
            other.isEmpty(),
        )
    }

    private fun findEditorView(view: View): EditorView? {
        if (view is EditorView) return view
        if (view !is ViewGroup) return null
        for (index in 0 until view.childCount) {
            findEditorView(view.getChildAt(index))?.let { return it }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun isPluginInstalled(): Boolean = try {
        context.packageManager.getApplicationInfo(EditorPluginContract.DEFAULT_PACKAGE_NAME, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun waitUntil(message: String, timeoutMillis: Long = PRESENTED_TIMEOUT_MILLIS, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return
            SystemClock.sleep(50L)
        }
        fail(message)
    }

    private fun <T> runOnMainSync(block: () -> T): T {
        val value = AtomicReference<T>()
        val error = AtomicReference<Throwable>()
        instrumentation.runOnMainSync {
            try {
                value.set(block())
            } catch (throwable: Throwable) {
                error.set(throwable)
            }
        }
        error.get()?.let { throw it }
        return value.get()
    }

    /** The engine on screen and the background of its view, taken before a frame is drawn. */
    private data class Frame(val engine: Int, val background: Int?) {
        override fun toString(): String = "engine@${Integer.toHexString(engine)}:${background?.hex() ?: "none"}"
    }

    private class FrameRecorder(private val editorView: EditorView) : ViewTreeObserver.OnPreDrawListener {
        val frames = CopyOnWriteArrayList<Frame>()

        override fun onPreDraw(): Boolean {
            val engine: ScriptEditorEngine = editorView.editor
            val view = engine.view
            if (engine.engineType == EditorEngineType.ACE && view.parent != null) {
                frames += Frame(System.identityHashCode(engine), (view.background as? ColorDrawable)?.color)
            }
            return true
        }
    }

    private companion object {
        // Background #1D1F21: neither the light (#F7F8FA) nor the dark (#1E1E1E) color of a plugin view without a theme.
        // zh-CN: 背景色 #1D1F21: 既不是未获主题的插件视图的浅色 (#F7F8FA), 也不是其深色 (#1E1E1E).
        const val THEME_NAME = "Tomorrow Night"
        const val SOURCE_TEXT = "console.log('first line');\nconsole.log('second line');\n"
        const val PRESENTED_TIMEOUT_MILLIS = 30_000L
        const val SETTLE_MILLIS = 3_000L

        fun Int.hex(): String = "#%08X".format(this)
    }
}
