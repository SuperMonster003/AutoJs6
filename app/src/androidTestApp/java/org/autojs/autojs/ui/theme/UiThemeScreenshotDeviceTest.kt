package org.autojs.autojs.ui.theme

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.viewpager.widget.ViewPager
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.console.ConsoleImpl
import org.autojs.autojs.core.plugin.center.PluginCenterFragment
import org.autojs.autojs.core.plugin.center.PluginIndexRepository
import org.autojs.autojs.core.pref.Language
import org.autojs.autojs.core.pref.PrefKey
import org.autojs.autojs.core.pref.keys.ExplorerKeys
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.core.pref.keys.PluginCenterKeys
import org.autojs.autojs.core.pref.keys.UpdatesKeys
import org.autojs.autojs.leakcanary.LeakCanarySetup
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.theme.ThemeColor
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.ui.main.MainActivity
import org.autojs.autojs.util.LocaleUtils
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.R
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Screenshot regression of the host pages (docs/ui-theme/ROADMAP.md P0.5, T13), driven by `tools/ui-theme/screenshots.py`,
 * which also puts the device into a fixed state (system dark mode, app language, animations off, font scale 1.0, time zone,
 * status bar demo mode, error dialogs hidden, network off, permissions). One run covers one style x language x mode; the pages come from
 * `tools/ui-theme/pages.json` (instrumentation argument `pages`, Base64 JSON), each page is opened with
 * [ActivityScenario], prepared by its steps (main page tab, drawer) and captured once three captures in a row are
 * identical: the window buffer with PixelCopy by default (`capture=window`), or the whole screen with UiAutomation
 * (`capture=screen`, also per page). A guard of a page that sees a known transient defect has it repaired first. The pictures and `result.json` go to `files/ui-theme-shots/<out>/` of the host's external files.
 *
 * What would change between runs is fixed here, on the test side, and put back afterwards: the welcome snackbar and the
 * automatic update check of the main page, a working directory with fixed files and times, log entries with fixed
 * timestamps, a fresh Plugin Center index cache with fixed entries (no network), the default theme color, the app
 * language before API 33 and LeakCanary heap dumps. Only the classic style exists before P1; another `style` fails the run.
 *
 * zh-CN: 宿主页面的截图回归 (docs/ui-theme/ROADMAP.md P0.5, T13), 由 `tools/ui-theme/screenshots.py` 驱动, 该脚本还负责把设备置于
 * 固定状态 (系统深色模式, 应用语言, 关闭动画, 字体缩放 1.0, 时区, 状态栏演示模式, 隐藏错误对话框, 断网, 权限). 一次运行对应一种 风格 x 语言 x 明暗; 页面来自
 * `tools/ui-theme/pages.json` (插桩参数 `pages`, Base64 编码的 JSON), 每页用 [ActivityScenario] 打开, 按其步骤准备 (主页标签页, 抽屉),
 * 连续三次截取结果一致后保存: 默认用 PixelCopy 复制窗口缓冲区 (`capture=window`), 或用 UiAutomation 截取整个屏幕 (`capture=screen`, 也可按页指定).
 * 页面的防护发现已知的瞬时缺陷时先修复. 图片与 `result.json` 写入宿主外部文件目录的 `files/ui-theme-shots/<out>/`.
 * 运行之间会变化的内容在测试侧固定, 结束后恢复: 主页的欢迎提示条与自动检查更新, 内容与时间固定的工作目录, 时间戳固定的日志条目,
 * 条目固定且新鲜的插件中心索引缓存 (不联网), 默认主题色, API 33 之前的应用语言与 LeakCanary 堆转储. P1 之前只有经典风格, 其他 `style` 使本次运行失败.
 */
@RunWith(AndroidJUnit4::class)
class UiThemeScreenshotDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext
    private val arguments = InstrumentationRegistry.getArguments()

    @Test
    fun capturesPages() {
        val style = arguments.getString(ARG_STYLE) ?: STYLE_CLASSIC
        val mode = arguments.getString(ARG_MODE) ?: MODE_LIGHT
        val language = arguments.getString(ARG_LANGUAGE) ?: "en"
        val timeZone = arguments.getString(ARG_TIME_ZONE) ?: DEFAULT_TIME_ZONE
        val captureMode = arguments.getString(ARG_CAPTURE) ?: CAPTURE_WINDOW
        val outputName = arguments.getString(ARG_OUTPUT)?.takeIf { OUTPUT_NAME.matches(it) }
            ?: error("instrumentation argument '$ARG_OUTPUT' must match ${OUTPUT_NAME.pattern}")
        val pages = parsePages(arguments.getString(ARG_PAGES) ?: error("instrumentation argument '$ARG_PAGES' is missing"))
        val output = File(context.getExternalFilesDir(null), "$OUTPUT_ROOT/$outputName").apply {
            deleteRecursively()
            mkdirs()
        }
        val result = JSONObject().put("style", style).put("mode", mode).put("language", language)
        val pageResults = JSONArray()
        val fixtures = Fixtures()
        try {
            check(style == STYLE_CLASSIC) { "style '$style' is not available before P1 (only '$STYLE_CLASSIC')" }
            check(mode == MODE_LIGHT || mode == MODE_DARK) { "mode must be '$MODE_LIGHT' or '$MODE_DARK'" }
            check(captureMode in CAPTURE_MODES) { "capture must be one of $CAPTURE_MODES" }
            // Connect UiAutomation before any page view exists (see LogActivity / popup tests of the host).
            // zh-CN: 在任何页面视图创建之前连接 UiAutomation (见宿主的日志页 / 弹出菜单测试).
            checkNotNull(instrumentation.uiAutomation)
            fixtures.apply(language)
            result.put("environment", environment(timeZone, language).put("capture", captureMode))
            pages.forEach { page ->
                pageResults.put(capture(page, output, mode, language, page.capture ?: captureMode) {
                    page.fixtures.forEach { fixtures.refresh(it) }
                })
            }
        } catch (t: Throwable) {
            Log.e(TAG, "run failed", t)
            result.put("error", describe(t))
        } finally {
            fixtures.restore()
            result.put("pages", pageResults)
            File(output, RESULT_FILE).writeText(result.toString(2))
        }
        val failed = (0 until pageResults.length()).map { pageResults.getJSONObject(it) }
            .filterNot { it.optBoolean("ok") }.map { it.optString("id") }
        assertTrue("run error: ${result.optString("error")}", !result.has("error"))
        assertTrue("pages that failed: $failed (details in $output/$RESULT_FILE)", failed.isEmpty())
    }

    // ========== Pages / 页面 ==========

    private class PageSpec(
        val id: String,
        val activity: String,
        val steps: List<JSONObject>,
        val extras: JSONObject?,
        val fixtures: List<String>,
        val guards: List<String>,
        val capture: String?,
    )

    private fun parsePages(encoded: String): List<PageSpec> {
        val text = String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
        val array = JSONArray(text)
        return (0 until array.length()).map { index ->
            val page = array.getJSONObject(index)
            val id = page.getString("id")
            check(PAGE_ID.matches(id)) { "page id '$id' must match ${PAGE_ID.pattern}" }
            val steps = page.optJSONArray("steps")?.let { list -> (0 until list.length()).map { list.getJSONObject(it) } }.orEmpty()
            val fixtures = page.optJSONArray("fixtures")?.let { list -> (0 until list.length()).map { list.getString(it) } }.orEmpty()
            fixtures.forEach { check(it in REFRESHABLE_FIXTURES) { "page $id: unknown fixture '$it'" } }
            val guards = page.optJSONArray("guards")?.let { list -> (0 until list.length()).map { list.getString(it) } }.orEmpty()
            guards.forEach { check(it in GUARDS) { "page $id: unknown guard '$it'" } }
            val capture = page.optString("capture").takeIf { it.isNotEmpty() }
            capture?.let { check(it in CAPTURE_MODES) { "page $id: capture must be one of $CAPTURE_MODES" } }
            PageSpec(id, page.getString("activity"), steps, page.optJSONObject("extras"), fixtures, guards, capture)
        }
    }

    /**
     * Opens [page] and saves its settled picture. When a guard of the page sees a known transient defect in the settled
     * page, the defect is repaired ([repair]) and the page settles again (`repaired` in the result); a defect still there
     * after that closes the page and opens it again (at most [GUARD_ATTEMPTS] times, `guardHits`).
     * zh-CN: 打开 [page] 并保存其稳定后的图片. 页面的某个防护在稳定后的页面上发现已知的瞬时缺陷时, 先修复 ([repair]) 并重新等待稳定 (结果中的
     * `repaired`); 修复后仍存在时关闭页面重新打开 (最多 [GUARD_ATTEMPTS] 次, `guardHits`).
     */
    private fun capture(page: PageSpec, output: File, mode: String, language: String, captureMode: String, beforeAttempt: () -> Unit): JSONObject {
        val guardHits = JSONArray()
        var result = JSONObject()
        for (attempt in 1..GUARD_ATTEMPTS) {
            beforeAttempt()
            val (attemptResult, hit) = captureOnce(page, output, mode, language, captureMode)
            result = attemptResult
            if (hit == null) break
            guardHits.put("attempt $attempt: $hit")
            if (attempt == GUARD_ATTEMPTS) result.put("ok", false).put("error", "guard hit on every attempt: $hit")
        }
        if (guardHits.length() > 0) result.put("guardHits", guardHits)
        return result.put("capture", captureMode)
    }

    private fun captureOnce(page: PageSpec, output: File, mode: String, language: String, captureMode: String): Pair<JSONObject, String?> {
        val result = JSONObject().put("id", page.id).put("activity", page.activity)
        var guardHit: String? = null
        val started = SystemClock.elapsedRealtime()
        try {
            val intent = Intent().setClassName(context, page.activity).apply { page.extras?.let { putExtras(this, it) } }
            ActivityScenario.launch<Activity>(intent).use { scenario ->
                result.put("ms", SystemClock.elapsedRealtime() - started)
                lateinit var activity: Activity
                scenario.onActivity {
                    activity = it
                    page.steps.forEach { step -> runStep(it, step) }
                }
                instrumentation.waitForIdleSync()
                SystemClock.sleep(FIRST_CAPTURE_DELAY_MS)
                val problems = mutableListOf<String>()
                instrumentation.runOnMainSync {
                    hideCarets(activity.window.decorView)
                    val night = ViewUtils.isNightModeYes(activity)
                    val locale = activity.resources.configuration.locales[0]
                    result.put("night", night).put("locale", locale.toLanguageTag())
                    result.put("themeColor", hex(ThemeColorManager.currentThemeColor.colorPrimary))
                    if (night != (mode == MODE_DARK)) problems += "night mode is $night, expected $mode (does the app follow the system?)"
                    if (!sameLanguage(locale, language)) problems += "locale is ${locale.toLanguageTag()}, expected $language"
                    if (activity.javaClass.name != page.activity) problems += "page is ${activity.javaClass.name}"
                }
                val shoot = {
                    redraw(activity)
                    if (captureMode == CAPTURE_SCREEN) screenshot() else windowShot(activity)
                }
                var settled = settle(shoot)
                var bitmap = settled.bitmap
                if (bitmap != null && page.guards.isNotEmpty()) {
                    // A known transient defect is repaired the way the page itself would, then the page settles again.
                    // zh-CN: 已知的瞬时缺陷按页面自身的方式修复, 然后重新等待页面稳定.
                    var repaired: String? = null
                    instrumentation.runOnMainSync {
                        page.guards.firstNotNullOfOrNull { name -> guard(name, activity)?.let { name to it } }?.let { (name, hit) ->
                            repair(name, activity)
                            repaired = hit
                        }
                    }
                    if (repaired != null) {
                        result.put("repaired", repaired)
                        bitmap.recycle()
                        instrumentation.waitForIdleSync()
                        SystemClock.sleep(FIRST_CAPTURE_DELAY_MS)
                        settled = settle(shoot)
                        bitmap = settled.bitmap
                    }
                }
                result.put("captures", settled.captures).put("settleMs", settled.elapsedMs)
                if (bitmap == null) {
                    problems += settled.problem ?: "no picture"
                } else {
                    instrumentation.runOnMainSync { guardHit = page.guards.firstNotNullOfOrNull { guard(it, activity) } }
                    result.put("width", bitmap.width).put("height", bitmap.height)
                    if (guardHit == null) {
                        File(output, "${page.id}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                    bitmap.recycle()
                }
                result.put("ok", problems.isEmpty())
                if (problems.isNotEmpty()) result.put("error", problems.joinToString("; "))
            }
        } catch (t: Throwable) {
            Log.e(TAG, "page ${page.id} failed", t)
            result.put("ok", false).put("error", describe(t))
        }
        instrumentation.waitForIdleSync()
        SystemClock.sleep(BETWEEN_PAGES_MS)
        return result to guardHit
    }

    /**
     * Known transient defects of the pages, checked on the main thread once a page settled; a description when present.
     * `pluginCenterEmptyHint`: Plugin Center (and the Plugins tab of the main page) shows "No plugins currently installed"
     * over a list that has items. PluginCenterFragment shows the hint when the index finishes loading while the first list
     * is still waiting for the initial viewport (the adapter is empty then), and nothing hides it after the list is
     * submitted; a fast (cached) index makes this likely (ui-theme board Q50). Fixed since: the pane decides the hint by the
     * rows it took ([PluginCenterPane.refreshEmptyHint]); the guard stays, so a regression shows in `guardHits`.
     * zh-CN: 页面已知的瞬时缺陷, 页面稳定后在主线程检查; 存在时返回其描述.
     * `pluginCenterEmptyHint`: 插件中心 (以及主页的插件标签页) 在有条目的列表上显示 "当前没有已安装的插件". PluginCenterFragment 在索引加载完成时,
     * 若第一份列表仍在等待初始视口 (此时适配器为空) 就显示该提示, 列表提交后没有任何地方再隐藏它; 索引很快 (有缓存) 时容易出现 (ui-theme 看板 Q50).
     * 现已修复: 栏按其接收的行决定提示 ([PluginCenterPane.refreshEmptyHint]); 检查保留, 回归时会出现在 `guardHits` 中.
     */
    private fun guard(name: String, activity: Activity): String? = when (name) {
        GUARD_PLUGIN_CENTER_EMPTY_HINT -> {
            val roots = mutableListOf<View>()
            collect(activity.window.decorView, R.id.plugin_center_root, roots)
            roots.firstNotNullOfOrNull { root ->
                val hint = root.findViewById<View>(R.id.plugin_center_empty_hint)
                val list = root.findViewById<RecyclerView>(R.id.plugin_center_recycler_view)
                val items = list?.adapter?.itemCount ?: 0
                if (hint != null && hint.isShown && hint.getGlobalVisibleRect(Rect()) && items > 0) {
                    "the empty hint of Plugin Center is shown over $items items"
                } else null
            }
        }
        else -> error("unknown guard '$name'")
    }

    /**
     * Repairs what [guard] found. `pluginCenterEmptyHint`: `PluginCenterFragment.setQuery(null)` (the query is empty
     * already) renders the list again, which decides the hint by the list itself, as the Plugins tab of the main page does
     * when it clears its search.
     * zh-CN: 修复 [guard] 发现的问题. `pluginCenterEmptyHint`: `PluginCenterFragment.setQuery(null)` (查询本来就为空) 重新渲染列表,
     * 由列表本身决定提示, 与主页插件标签页清除搜索时的做法相同.
     */
    private fun repair(name: String, activity: Activity) = when (name) {
        GUARD_PLUGIN_CENTER_EMPTY_HINT -> fragments(activity).filterIsInstance<PluginCenterFragment>().forEach { it.setQuery(null) }
        else -> error("unknown guard '$name'")
    }

    private fun fragments(activity: Activity): List<Fragment> {
        val all = mutableListOf<Fragment>()
        fun walk(list: List<Fragment>) {
            list.forEach {
                all += it
                if (it.isAdded) walk(it.childFragmentManager.fragments)
            }
        }
        (activity as? FragmentActivity)?.let { walk(it.supportFragmentManager.fragments) }
        return all
    }

    private fun collect(view: View, id: Int, into: MutableList<View>) {
        if (view.id == id) into += view
        if (view is ViewGroup) for (i in 0 until view.childCount) collect(view.getChildAt(i), id, into)
    }

    private fun putExtras(intent: Intent, extras: JSONObject) {
        extras.keys().forEach { key ->
            when (val value = extras.get(key)) {
                is Boolean -> intent.putExtra(key, value)
                is Int -> intent.putExtra(key, value)
                is Long -> intent.putExtra(key, value)
                is String -> intent.putExtra(key, value)
                else -> error("extra '$key' has an unsupported type ${value.javaClass.simpleName}")
            }
        }
    }

    /**
     * The steps a page may have: `{"tab": n}` selects page n of the first ViewPager without scrolling, `{"drawer": "start"}`
     * opens the drawer of the first DrawerLayout without animation.
     * zh-CN: 页面可用的步骤: `{"tab": n}` 不滚动地选中第一个 ViewPager 的第 n 页, `{"drawer": "start"}` 无动画打开第一个 DrawerLayout 的抽屉.
     */
    private fun runStep(activity: Activity, step: JSONObject) {
        val root = activity.window.decorView
        when {
            step.has("tab") -> (find<ViewPager>(root) ?: error("no ViewPager for step $step")).setCurrentItem(step.getInt("tab"), false)
            step.has("drawer") -> {
                val gravity = when (step.getString("drawer")) {
                    "start" -> GravityCompat.START
                    "end" -> GravityCompat.END
                    else -> error("drawer must be 'start' or 'end' in step $step")
                }
                (find<DrawerLayout>(root) ?: error("no DrawerLayout for step $step")).openDrawer(gravity, false)
            }
            else -> error("unknown step $step")
        }
    }

    private inline fun <reified T : View> find(view: View): T? = T::class.java.cast(findOf(T::class.java, view))

    private fun findOf(type: Class<out View>, view: View): View? {
        if (type.isInstance(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findOf(type, view.getChildAt(i))?.let { return it }
        return null
    }

    /** A blinking caret would never let the page settle. zh-CN: 闪烁的光标会让页面始终无法稳定. */
    private fun hideCarets(view: View) {
        if (view is EditText) view.isCursorVisible = false
        if (view is ViewGroup) for (i in 0 until view.childCount) hideCarets(view.getChildAt(i))
    }

    // ========== Capture / 截图 ==========

    private class Settled(val bitmap: Bitmap?, val captures: Int, val elapsedMs: Long, val problem: String?)

    /**
     * Captures until [STABLE_CAPTURES] captures in a row are identical; the bounds of the last difference are reported
     * when the page keeps changing (an animation, a caret, content arriving late), so the source can be fixed.
     * zh-CN: 反复截取, 直到连续 [STABLE_CAPTURES] 次结果一致; 页面一直在变 (动画, 光标, 迟到的内容) 时报告最后一次差异的范围, 以便固定其来源.
     */
    private fun settle(capture: () -> Bitmap): Settled {
        val started = SystemClock.elapsedRealtime()
        var previous = capture()
        var captures = 1
        var stable = 1
        var lastDifference: String? = null
        while (stable < STABLE_CAPTURES) {
            if (SystemClock.elapsedRealtime() - started > SETTLE_TIMEOUT_MS) {
                previous.recycle()
                return Settled(null, captures, SystemClock.elapsedRealtime() - started,
                    "the page did not settle within $SETTLE_TIMEOUT_MS ms; last difference $lastDifference")
            }
            SystemClock.sleep(CAPTURE_INTERVAL_MS)
            instrumentation.waitForIdleSync()
            val next = capture()
            captures++
            if (next.sameAs(previous)) {
                stable++
            } else {
                stable = 1
                lastDifference = difference(previous, next)
            }
            previous.recycle()
            previous = next
        }
        return Settled(previous, captures, SystemClock.elapsedRealtime() - started, null)
    }

    private fun screenshot(): Bitmap {
        repeat(5) {
            val shot = instrumentation.uiAutomation.takeScreenshot()
            if (shot != null) {
                if (shot.config == Bitmap.Config.ARGB_8888) return shot
                return shot.copy(Bitmap.Config.ARGB_8888, false).also { shot.recycle() }
            }
            SystemClock.sleep(CAPTURE_INTERVAL_MS)
        }
        error("UiAutomation returned no screenshot")
    }

    /**
     * Has the whole window of [activity] drawn again and waits until that frame is committed. Without it a capture now and
     * then gets the last buffer the window queued before its layout settled, scaled to the window by the readback (or by
     * SurfaceFlinger for a screen capture): every edge of the page then differs by 1 - 4 levels, while the page itself
     * never changes again (P0.5: the Documentation tab of the main page had two such variants in turn).
     * zh-CN: 让 [activity] 的整个窗口重新绘制一帧, 并等待这一帧提交. 不这样做时, 截取偶尔得到窗口在布局稳定之前排队的最后一个缓冲区, 由读回
     * (整屏截图时由 SurfaceFlinger) 缩放到窗口大小: 页面每条边缘相差 1 - 4 个色阶, 而页面本身之后不再变化 (P0.5: 主页的文档标签页轮流出现两种结果).
     */
    private fun redraw(activity: Activity) {
        val committed = CountDownLatch(1)
        instrumentation.runOnMainSync {
            val decor = activity.window.decorView
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) decor.viewTreeObserver.registerFrameCommitCallback { committed.countDown() }
            decor.invalidate()
        }
        if (!committed.await(FRAME_TIMEOUT_MS, TimeUnit.MILLISECONDS)) SystemClock.sleep(CAPTURE_INTERVAL_MS)
    }

    /**
     * The window buffer of [activity] as the app drew it, copied with [PixelCopy] before composition (no system bar icons,
     * no other window); the system bars show only the backgrounds the app draws behind them.
     * zh-CN: 用 [PixelCopy] 在合成之前复制 [activity] 的窗口缓冲区, 即应用画出的内容 (没有系统栏图标, 也没有其他窗口); 系统栏处只有应用在其下方绘制的背景.
     */
    private fun windowShot(activity: Activity): Bitmap {
        val decor = activity.window.decorView
        var width = 0
        var height = 0
        instrumentation.runOnMainSync {
            width = decor.width
            height = decor.height
        }
        check(width > 0 && height > 0) { "the window has no size yet" }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val done = CountDownLatch(1)
        var outcome = PixelCopy.ERROR_UNKNOWN
        PixelCopy.request(activity.window, bitmap, { code ->
            outcome = code
            done.countDown()
        }, copyHandler)
        check(done.await(PIXEL_COPY_TIMEOUT_MS, TimeUnit.MILLISECONDS)) { "PixelCopy did not finish within $PIXEL_COPY_TIMEOUT_MS ms" }
        if (outcome != PixelCopy.SUCCESS) {
            bitmap.recycle()
            error("PixelCopy failed with code $outcome")
        }
        return bitmap
    }

    private val copyHandler: Handler by lazy { Handler(HandlerThread("ui-theme-pixel-copy").apply { start() }.looper) }

    private fun difference(a: Bitmap, b: Bitmap): String {
        if (a.width != b.width || a.height != b.height) return "size ${a.width}x${a.height} -> ${b.width}x${b.height}"
        val width = a.width
        val rowA = IntArray(width)
        val rowB = IntArray(width)
        val bounds = Rect()
        var count = 0
        for (y in 0 until a.height) {
            a.getPixels(rowA, 0, width, 0, y, width, 1)
            b.getPixels(rowB, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                if (rowA[x] != rowB[x]) {
                    if (count++ == 0) bounds.set(x, y, x + 1, y + 1) else bounds.union(x, y)
                }
            }
        }
        return "$count px in [${bounds.left}, ${bounds.top}, ${bounds.right}, ${bounds.bottom})"
    }

    // ========== Environment / 环境 ==========

    private fun environment(timeZone: String, language: String): JSONObject {
        val configuration = context.resources.configuration
        val metrics = context.resources.displayMetrics
        val zone = TimeZone.getDefault()
        val environment = JSONObject()
            .put("sdk", Build.VERSION.SDK_INT)
            .put("timeZone", zone.id)
            .put("fontScale", configuration.fontScale.toDouble())
            .put("densityDpi", metrics.densityDpi)
            .put("locale", configuration.locales[0].toLanguageTag())
            .put("themeColor", hex(ThemeColorManager.currentThemeColor.colorPrimary))
            .put("derivedThemeColors", ThemeColorManager.isDerivationEnabled)
        val problems = mutableListOf<String>()
        if (!zone.hasSameRules(TimeZone.getTimeZone(timeZone))) problems += "time zone is ${zone.id}, expected $timeZone"
        if (configuration.fontScale != 1f) problems += "font scale is ${configuration.fontScale}, expected 1.0"
        if (!sameLanguage(configuration.locales[0], language)) problems += "app locale is ${configuration.locales[0]}, expected $language"
        check(problems.isEmpty()) { problems.joinToString("; ") }
        return environment
    }

    private fun sameLanguage(actual: Locale, expected: String): Boolean {
        val wanted = Locale.forLanguageTag(expected)
        return actual.language == wanted.language && (wanted.country.isEmpty() || actual.country == wanted.country)
    }

    // ========== Fixtures / 固定手段 ==========

    /**
     * Applies the fixed state and remembers how to put every part back ([restore], in reverse order).
     * zh-CN: 应用固定状态, 并记住每一部分的恢复方式 ([restore], 逆序执行).
     */
    private inner class Fixtures {

        private val restores = ArrayDeque<Pair<String, () -> Unit>>()
        private var savedConsole: List<ConsoleImpl.LogEntry>? = null
        private var savedIndex: Map<File, ByteArray?>? = null

        fun apply(language: String) {
            leakCanary()
            preference(MiscStateKeys.SETUP_WIZARD_WELCOME_DONE, true)
            preference(UpdatesKeys.AUTO_CHECK_FOR_UPDATES, false)
            preference(PluginCenterKeys.PLUGIN_CENTER_SHOW_OFFICIAL_PLUGINS, true)
            preference(PluginCenterKeys.PLUGIN_CENTER_SHOW_THIRD_PARTY_PLUGINS, false)
            preference(PluginCenterKeys.PLUGIN_CENTER_AUTO_CHECK_UPDATES, false)
            MainActivity.shouldRecreateMainActivity = false
            locale(language)
            themeColor()
            workingDirectory()
            refresh(FIXTURE_CONSOLE)
            refresh(FIXTURE_PLUGIN_INDEX)
        }

        /** Applies a fixture again right before the page that shows it. zh-CN: 在展示它的页面之前重新应用某个固定手段. */
        fun refresh(name: String) = when (name) {
            FIXTURE_CONSOLE -> console()
            FIXTURE_PLUGIN_INDEX -> pluginIndex()
            else -> error("unknown fixture '$name'")
        }

        fun restore() {
            while (restores.isNotEmpty()) {
                val (name, action) = restores.removeLast()
                runCatching(action).onFailure { Log.e(TAG, "restoring $name failed", it) }
            }
        }

        private fun onRestore(name: String, action: () -> Unit) {
            restores += name to action
        }

        private fun <T : Any> preference(key: PrefKey<T>, value: T) {
            val stored = key.storedOrNull()
            key.set(value, commit = true)
            onRestore(key.name) { key.set(stored, commit = true) }
        }

        private fun leakCanary() {
            // The debug LeakCanarySetup keeps its state in a private field; the release one has none and does nothing.
            // zh-CN: debug 的 LeakCanarySetup 把状态存在私有字段里; release 的没有该字段, 也什么都不做.
            val field = runCatching { LeakCanarySetup::class.java.getDeclaredField("isEnabled").apply { isAccessible = true } }.getOrNull()
            val enabled = field?.let { runCatching { it.getBoolean(null) }.getOrNull() } ?: false
            if (enabled) {
                LeakCanarySetup.apply(false)
                onRestore("LeakCanary") { LeakCanarySetup.apply(true) }
            }
        }

        /**
         * On API 33+ the app language is the per-app locale of the system, which the driver sets with `cmd locale
         * set-app-locales` before the process starts: set from inside the process it reaches the application but not the
         * pages opened afterwards. Older releases keep the language in AppCompat, set here and put back afterwards.
         * zh-CN: API 33 起应用语言是系统的分应用语言, 由驱动在进程启动之前用 `cmd locale set-app-locales` 设置: 在进程内设置时只作用于
         * application, 之后打开的页面不受影响. 更早的版本把语言存在 AppCompat 中, 在这里设置并在结束后恢复.
         */
        private fun locale(language: String) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                val original = AppCompatDelegate.getApplicationLocales().toLanguageTags()
                instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language)) }
                waitUntil("app locale $language", LOCALE_TIMEOUT_MS) { sameLanguage(context.resources.configuration.locales[0], language) }
                onRestore("app locale") {
                    instrumentation.runOnMainSync { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(original)) }
                }
            }
            val actual = context.resources.configuration.locales[0]
            check(sameLanguage(actual, language)) {
                "app locale is ${actual.toLanguageTag()}, expected $language (set it with cmd locale set-app-locales before the run)"
            }
            LocaleUtils.syncPrefWithCurrentStateIfNeeded(context)
        }

        private fun themeColor() {
            val expected = ThemeColorManager.defaultThemeColor
            val current = ThemeColorManager.currentThemeColor
            val same = current.colorPrimary == expected.colorPrimary && current.colorPrimaryDark == expected.colorPrimaryDark &&
                    current.colorAccent == expected.colorAccent
            if (same) return
            val saved = ThemeColor(current.colorPrimary, current.colorPrimaryDark, current.colorAccent)
            instrumentation.runOnMainSync { ThemeColorManager.setThemeColor(ThemeColor(expected.colorPrimary, expected.colorPrimaryDark, expected.colorAccent)) }
            onRestore("theme color") { instrumentation.runOnMainSync { ThemeColorManager.setThemeColor(saved) } }
        }

        private fun workingDirectory() {
            @Suppress("DEPRECATION")
            val root = File(Environment.getExternalStorageDirectory(), WORKING_DIRECTORY)
            root.deleteRecursively()
            check(root.mkdirs() || root.isDirectory) { "cannot create $root (is all files access granted?)" }
            val times = linkedMapOf<File, Long>()
            WORKING_DIRECTORY_FILES.forEachIndexed { index, (path, text) ->
                File(root, path).apply {
                    parentFile!!.mkdirs()
                    writeText(text)
                    times[this] = FIXED_TIME_MS + index * 60_000L
                }
            }
            // Directories last: creating a child touches its parent.
            // zh-CN: 最后处理目录: 创建子项会改动父目录的时间.
            root.walkBottomUp().filter { it.isDirectory }.forEach { times[it] = FIXED_TIME_MS }
            times.forEach { (file, time) -> file.setLastModified(time) }
            val wrong = times.filter { (file, time) -> kotlin.math.abs(file.lastModified() - time) >= 1_000L }.keys.map { it.name }
            check(wrong.isEmpty()) { "modification times were not kept for $wrong" }
            val stored = ExplorerKeys.WORKING_DIRECTORY.storedOrNull()
            WorkingDirectoryUtils.setAbsolutePath(root.path)
            instrumentation.runOnMainSync { Explorers.workspace().refreshAll() }
            onRestore("working directory") {
                ExplorerKeys.WORKING_DIRECTORY.set(stored, commit = true)
                instrumentation.runOnMainSync { Explorers.workspace().refreshAll() }
                root.deleteRecursively()
            }
        }

        private fun console() {
            val console = AutoJs.instance.globalConsole
            waitUntil("restored log entries", CONSOLE_RESTORE_TIMEOUT_MS) { console.restoredEntryCount != null }
            if (savedConsole == null) {
                savedConsole = console.snapshotLogEntries()
                onRestore("log entries") {
                    console.clear()
                    synchronized(console.logEntries) { console.logEntries.addAll(savedConsole.orEmpty()) }
                }
            }
            console.clear()
            CONSOLE_LINES.forEach { (level, text) -> console.println(level, text) }
            // Same ids and texts, fixed times (the log page shows the time of each entry).
            // zh-CN: id 与文本不变, 时间固定 (日志页显示每条的时间).
            synchronized(console.logEntries) {
                val fixed = console.logEntries.mapIndexed { index, entry ->
                    ConsoleImpl.LogEntry(entry.id, entry.level, entry.content, FIXED_TIME_MS + index * 1_250L)
                }
                console.logEntries.clear()
                console.logEntries.addAll(fixed)
            }
        }

        private fun pluginIndex() {
            val files = PluginIndexRepository.cacheFiles(context)
            if (savedIndex == null) {
                savedIndex = files.associateWith { file -> file.takeIf { it.isFile }?.readBytes() }
                onRestore("plugin index cache") {
                    PluginIndexRepository.clearCache(context)
                    savedIndex.orEmpty().forEach { (file, bytes) ->
                        if (bytes != null) {
                            file.parentFile?.mkdirs()
                            file.writeBytes(bytes)
                        }
                    }
                }
            }
            PluginIndexRepository.clearCache(context)
            files.first().apply {
                parentFile!!.mkdirs()
                writeText(pluginIndexCache(System.currentTimeMillis()).toString())
            }
        }

        /**
         * A cache in the format of `PluginIndexRepository.encodeCache` that the repository takes as fresh and complete
         * (fetched just now in the current language, every ABI known, deferred entries known), so Plugin Center never goes
         * online; the entries have no icon addresses.
         * zh-CN: 采用 `PluginIndexRepository.encodeCache` 格式的缓存, 仓库会认为它新鲜且完整 (刚以当前语言获取, 每个 ABI 已知, 暂缓条目已知),
         * 插件中心因此不会联网; 条目没有图标地址.
         */
        private fun pluginIndexCache(now: Long): JSONObject {
            val abis = JSONArray(listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64"))
            val items = JSONArray()
            PLUGIN_ENTRIES.forEachIndexed { index, entry ->
                items.put(JSONObject()
                    .put("packageName", entry.packageName)
                    .put("forceIgnoreLocalIcon", false)
                    .put("title", entry.title)
                    .put("description", entry.description)
                    .put("author", "AutoJs6")
                    .put("collaborators", JSONArray())
                    .put("featured", true)
                    .put("supportedAbis", abis)
                    .put("tags", JSONArray(entry.tags))
                    .put("source", "OFFICIAL")
                    .put("releases", JSONArray().put(JSONObject()
                        .put("versionName", entry.versionName)
                        .put("versionCode", 10 + index)
                        .put("versionDate", "2026-01-0${index + 1}")
                        .put("compatibilityMatrixMatched", false))))
            }
            return JSONObject()
                .put("fetchedAtMs", JSONObject().put("OFFICIAL", now))
                .put("languageTag", Language.getPrefLanguage().getLocalCompatibleLanguageTag())
                .put("items", items)
                .put("fetchedSources", JSONArray().put("OFFICIAL"))
                .put("deferredSources", JSONArray().put("OFFICIAL"))
                .put("deferredItems", JSONArray())
        }
    }

    private class PluginEntry(val packageName: String, val title: String, val description: String, val versionName: String, val tags: List<String>)

    private fun waitUntil(what: String, timeoutMs: Long, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (!condition()) {
            check(SystemClock.elapsedRealtime() < deadline) { "timed out after $timeoutMs ms waiting for $what" }
            SystemClock.sleep(100)
        }
    }

    private fun describe(t: Throwable) = "${t.javaClass.simpleName}: ${t.message}".take(600)

    private fun hex(color: Int) = String.format(Locale.ROOT, "#%08X", color)

    companion object {

        private const val TAG = "UiThemeScreenshots"

        const val ARG_PAGES = "pages"
        const val ARG_STYLE = "style"
        const val ARG_MODE = "mode"
        const val ARG_LANGUAGE = "lang"
        const val ARG_TIME_ZONE = "timezone"
        const val ARG_OUTPUT = "out"
        const val ARG_CAPTURE = "capture"

        /** The window buffer ([PixelCopy]); `screen` is the whole display (UiAutomation). zh-CN: 窗口缓冲区 ([PixelCopy]); `screen` 为整个屏幕 (UiAutomation). */
        const val CAPTURE_WINDOW = "window"
        const val CAPTURE_SCREEN = "screen"
        private val CAPTURE_MODES = setOf(CAPTURE_WINDOW, CAPTURE_SCREEN)

        private const val GUARD_PLUGIN_CENTER_EMPTY_HINT = "pluginCenterEmptyHint"
        private val GUARDS = setOf(GUARD_PLUGIN_CENTER_EMPTY_HINT)
        private const val GUARD_ATTEMPTS = 3

        const val STYLE_CLASSIC = "classic"
        const val MODE_LIGHT = "light"
        const val MODE_DARK = "dark"
        const val DEFAULT_TIME_ZONE = "Etc/UTC"

        const val OUTPUT_ROOT = "ui-theme-shots"
        const val RESULT_FILE = "result.json"

        private const val FIXTURE_CONSOLE = "console"
        private const val FIXTURE_PLUGIN_INDEX = "pluginIndex"
        private val REFRESHABLE_FIXTURES = setOf(FIXTURE_CONSOLE, FIXTURE_PLUGIN_INDEX)

        private val OUTPUT_NAME = Regex("[A-Za-z0-9._-]{1,80}")
        private val PAGE_ID = Regex("[a-z0-9][a-z0-9-]{0,63}")

        private const val FIRST_CAPTURE_DELAY_MS = 1_000L
        private const val CAPTURE_INTERVAL_MS = 400L
        private const val STABLE_CAPTURES = 3
        private const val SETTLE_TIMEOUT_MS = 20_000L
        private const val BETWEEN_PAGES_MS = 500L
        private const val LOCALE_TIMEOUT_MS = 15_000L
        private const val CONSOLE_RESTORE_TIMEOUT_MS = 15_000L
        private const val PIXEL_COPY_TIMEOUT_MS = 5_000L
        private const val FRAME_TIMEOUT_MS = 2_000L

        /** 2026-01-01 08:00:00 UTC. */
        private const val FIXED_TIME_MS = 1_767_254_400_000L

        private const val WORKING_DIRECTORY = "UiThemeFixture"

        private val WORKING_DIRECTORY_FILES = listOf(
            "modules/strings.js" to "module.exports = { greeting: 'Hello' };\n",
            "modules/layout.js" to "module.exports = function () { return 'layout'; };\n",
            "hello.js" to "console.log('Hello, AutoJs6');\n",
            "click-helper.js" to "auto.waitFor();\nclick('OK');\n",
            "ui-demo.js" to "'ui';\nui.layout(<vertical><text text=\"Demo\"/></vertical>);\n",
            "notes.md" to "# Notes\n\nFixture of the screenshot regression.\n",
            "settings.json" to "{\n  \"interval\": 1000\n}\n",
        )

        private val CONSOLE_LINES = listOf(
            Log.VERBOSE to "Verbose: screenshot regression fixture",
            Log.DEBUG to "Debug: 3 tasks in the queue",
            Log.INFO to "Info: script started (hello.js)",
            Log.WARN to "Warning: accessibility service is not running",
            Log.ERROR to "Error: Wrapped java.lang.IllegalStateException: example",
            Log.INFO to "Info: script finished in 1.25 s",
        )

        private val PLUGIN_ENTRIES = listOf(
            PluginEntry("org.autojs.uitheme.fixture.ocr", "Fixture OCR", "Recognizes text in images.", "2.1.0", listOf("ocr")),
            PluginEntry("org.autojs.uitheme.fixture.archive", "Fixture Archive", "Creates and extracts archives.", "1.4.2", listOf("file")),
            PluginEntry("org.autojs.uitheme.fixture.speech", "Fixture Speech", "Speech recognition and synthesis.", "1.0.0", listOf("media")),
            PluginEntry("org.autojs.uitheme.fixture.sheet", "Fixture Sheet", "Reads and writes spreadsheets.", "3.0.1", listOf("document")),
        )
    }

}
