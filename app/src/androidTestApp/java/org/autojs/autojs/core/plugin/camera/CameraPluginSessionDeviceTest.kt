package org.autojs.autojs.core.plugin.camera

import android.Manifest
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.plugin.camera.api.CameraErrorCodes
import org.autojs.plugin.camera.api.CameraPluginIds
import org.autojs.plugin.camera.api.CameraResultKeys
import org.autojs.plugin.camera.api.ICameraCaptureCallback
import org.autojs.plugin.camera.api.ICameraPlugin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt

/**
 * Device checks of the 3-Prism Camera core (roadmap P2.1 - P2.5) driven through the host client of the camera
 * contract ([CameraPluginHost], [CameraSessionClient]). Each test logs its key numbers under the tag `CameraPluginDeviceIT`
 * and skips itself when the device is not in its state. `.python/device_camera_core.py` of the plugin repository runs
 * them, kills the host for the notification check and samples the CPU of the plugin around the `PERF_START` and
 * `PERF_END` lines.
 *
 * Instrumentation arguments: `prismSeconds` (analysis and preview runs, default 30), `prismWidth` / `prismHeight` (the
 * analysis size of [analysisRunsThirtySeconds], default 640 x 480), `prismUpright` (`false` takes its frames as the
 * sensor delivers them, without the upright turn), `prismPluginUpright` (`false` keeps the upright turn on the host
 * instead of asking the plugin for upright frames, roadmap appendix D Q66 (a)), `prismOrientation` (`portrait` or
 * `landscape`, the expected shape of the decoded picture), `prismExpectFocus` (`true` where the lens focuses),
 * `prismHold` (`true` runs [holdsASessionUntilKilled]), `prismRequestPermission` (`true` runs
 * [requestPermissionOpensTheSystemDialog], whose wait `prismPermissionWaitSeconds` defaults to 120).
 *
 * ```
 * adb shell am instrument -w -e class org.autojs.autojs.core.plugin.camera.CameraPluginSessionDeviceTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * zh-CN: 3-Prism Camera 相机核心的设备检查 (路线图 P2.1 - P2.5), 经相机契约的宿主客户端 ([CameraPluginHost], [CameraSessionClient]) 驱动. 每个用例以
 * 标签 `CameraPluginDeviceIT` 记录关键数值, 设备不处于所需状态时自行跳过. 插件仓库的 `.python/device_camera_core.py` 运行这些用例, 为通知检查结束宿主,
 * 并在 `PERF_START` 与 `PERF_END` 两行之间采样插件 CPU. 参数: `prismSeconds` (分析与预览时长, 默认 30), `prismWidth` / `prismHeight`
 * ([analysisRunsThirtySeconds] 的分析尺寸, 默认 640 x 480), `prismUpright` (`false` 时按传感器方向取帧, 不旋正), `prismPluginUpright` (`false` 时不请插件
 * 输出旋正帧, 仍由宿主旋正, 路线图附录 D Q66 (a)), `prismOrientation` (`portrait` 或 `landscape`,
 * 解码后照片应有的形状), `prismExpectFocus` (镜头可对焦时为 `true`), `prismHold` (`true` 时运行 [holdsASessionUntilKilled]), `prismRequestPermission`
 * (`true` 时运行 [requestPermissionOpensTheSystemDialog], 等待时长 `prismPermissionWaitSeconds` 默认 120).
 */
class CameraPluginSessionDeviceTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val arguments get() = InstrumentationRegistry.getArguments()

    private val seconds: Int get() = arguments.getString("prismSeconds")?.toIntOrNull()?.coerceIn(1, 600) ?: 30

    private fun installed(): Boolean = try {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(PLUGIN, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun granted(): Boolean = context.packageManager.checkPermission(Manifest.permission.CAMERA, PLUGIN) == PackageManager.PERMISSION_GRANTED

    private fun assumeReady() {
        assumeTrue("Install 3-Prism Camera ($PLUGIN) to run this test", installed())
        assumeTrue("Grant the camera permission to 3-Prism Camera (requestPermission) to run this test", granted())
        showHostOnApi34()
    }

    /**
     * API 34+: the plugin starts its camera foreground service from a transparent activity, which Android lets it start
     * only while the AutoJs6 that binds it is visible (roadmap D25); the instrumented host has no activity of its own,
     * so its launcher activity comes to the front first.
     * zh-CN: API 34+: 插件从透明 Activity 启动相机前台服务, 只有绑定它的 AutoJs6 可见时 Android 才允许插件启动该 Activity (路线图 D25); 被测宿主
     * 自身没有 Activity, 因此先把它的启动器活动切到前台.
     */
    private fun showHostOnApi34() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val automation = InstrumentationRegistry.getInstrumentation().getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        if (resumedActivity(automation).contains(context.packageName + "/")) return
        val launcher = assertNotNullOf(context.packageManager.getLaunchIntentForPackage(context.packageName), "launcher intent")
        context.startActivity(launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assumeTrue("AutoJs6 has to be visible on API 34+ (unlock the device)", waitUntil(10_000) { resumedActivity(automation).contains(context.packageName + "/") })
    }

    // ------------------------------------------------------------------ P2.1

    @Test
    fun permissionDeniedWithoutTheCameraPermission() = runBlocking<Unit> {
        assumeTrue("Install 3-Prism Camera ($PLUGIN) to run this test", installed())
        assumeTrue("The camera permission is granted already", !granted())
        val capabilities = CameraPluginHost.capabilities(context)
        val error = failureOf { CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = "prism-denied"), Listener()).close() }
        log("DENIED permissionGranted=${capabilities.permissionGranted} code=${error.code}")
        assertEquals(false, capabilities.permissionGranted)
        assertEquals(CameraErrorCodes.PERMISSION_DENIED, error.code)
    }

    /**
     * Opens the permission screen of the plugin and waits for the user to allow the camera (`prismRequestPermission=true`,
     * `prismPermissionWaitSeconds`, default 120; the device has to be unlocked, a person answers the system dialog).
     * zh-CN: 打开插件的授权页, 等待用户允许相机 (`prismRequestPermission=true`, `prismPermissionWaitSeconds` 默认 120; 设备须已解锁, 系统对话框由人操作).
     */
    @Test
    fun requestPermissionOpensTheSystemDialog() = runBlocking<Unit> {
        assumeTrue("Pass -e prismRequestPermission true", arguments.getString("prismRequestPermission") == "true")
        assumeTrue("Install 3-Prism Camera ($PLUGIN) to run this test", installed())
        assumeTrue("The camera permission is granted already", !granted())
        val launched = CameraPluginHost.requestPermission(context)
        log("PERMISSION_REQUESTED launched=$launched")
        assertTrue(launched)
        val wait = arguments.getString("prismPermissionWaitSeconds")?.toLongOrNull()?.coerceIn(10, 1800) ?: 120
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(wait)
        while (!granted() && System.nanoTime() < deadline) Thread.sleep(250)
        val capabilities = CameraPluginHost.capabilities(context)
        log("PERMISSION granted=${granted()} permissionGranted=${capabilities.permissionGranted}")
        assertTrue("the camera permission was not granted within $wait s", granted())
        assertEquals(true, capabilities.permissionGranted)
    }

    @Test
    fun secondOpenIsBusyAndNamesTheHolder() = runBlocking<Unit> {
        assumeReady()
        val first = CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = HOLDER_A), Listener())
        val error = try {
            failureOf { CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = HOLDER_B), Listener()).close() }
        } finally {
            first.close()
        }
        log("BUSY code=${error.code} holder=${error.holder}")
        assertEquals(CameraErrorCodes.CAMERA_BUSY, error.code)
        assertEquals(HOLDER_A, error.holder)
        val reopened = waitForOpen(HOLDER_B)
        reopened.close()
    }

    /** Opens a session with an analysis and waits to be killed (`prismHold=true`); the script kills the host. zh-CN: 打开带分析的会话并等待被结束. */
    @Test
    fun holdsASessionUntilKilled() = runBlocking<Unit> {
        assumeTrue("Pass -e prismHold true", arguments.getString("prismHold") == "true")
        assumeReady()
        val client = CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = "prism-hold"), Listener())
        val frames = Semaphore(0)
        client.startAnalysis(CameraAnalysisRequest(width = 320, height = 240), Frames(frames))
        assertTrue(frames.tryAcquire(10, TimeUnit.SECONDS))
        log("HOLDING pid=${Process.myPid()}")
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
        while (System.nanoTime() < deadline) {
            client.takeFrame()?.let { it.bitmap.recycle(); it.close() }
            Thread.sleep(50)
        }
        client.close()
    }

    // ------------------------------------------------------------------ P2.2

    /**
     * Analysis at `prismWidth` x `prismHeight` for `prismSeconds` (roadmap P2.2, P4.4). Besides fps and drops it logs the
     * segments of each frame on the host as P50 / P95 milliseconds (`PERF_SEGMENTS`): `sensorToHost` from the sensor
     * timestamp to the host's frame callback (exposure readout, plugin copy, Binder), `hostToFrame` from that callback to
     * the frame handed over (the wake-up of the taking thread plus the copy), `copy` the copy alone ([CameraSessionClient.takeFrame]),
     * `hostToRelease` from the callback to the frame closed and its block released. The arrival read just before the
     * take is that of the taken frame (the slot keeps the newest one); a frame arriving in the microseconds between that
     * read and the take can only make a sample longer.
     * zh-CN: 以 `prismWidth` x `prismHeight` 分析 `prismSeconds` 秒 (路线图 P2.2, P4.4). 除帧率与丢帧外, 以 P50 / P95 毫秒记录每帧在宿主的分段
     * (`PERF_SEGMENTS`): `sensorToHost` 为传感器时间戳到宿主帧回调 (曝光读出, 插件拷贝, Binder), `hostToFrame` 为该回调到帧交出 (取帧线程被唤醒加拷贝),
     * `copy` 只计拷贝 ([CameraSessionClient.takeFrame]), `hostToRelease` 为回调到帧关闭且块已归还. 取帧前读到的到达时刻就是被取帧的到达时刻 (槽位保留最新帧);
     * 在读取与取帧之间的几微秒内到达的新帧只会使样本偏长.
     */
    @Test
    fun analysisRunsThirtySeconds() = runBlocking<Unit> {
        assumeReady()
        val width = arguments.getString("prismWidth")?.toIntOrNull()?.coerceIn(64, 4096) ?: 640
        val height = arguments.getString("prismHeight")?.toIntOrNull()?.coerceIn(64, 4096) ?: 480
        val upright = arguments.getString("prismUpright")?.toBooleanStrictOrNull() ?: true
        val pluginUpright = arguments.getString("prismPluginUpright")?.toBooleanStrictOrNull() ?: true
        val client = CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = "prism-perf"), Listener())
        try {
            val available = Semaphore(0)
            val listener = Frames(available)
            val values = client.startAnalysis(CameraAnalysisRequest(width = width, height = height, upright = upright, pluginUpright = pluginUpright), listener)
            var frames = 0
            var pluginRotated = 0
            var frameSize = ""
            var firstSeq = -1L
            var lastSeq = 0L
            val sensorToHost = ArrayList<Long>()
            val hostToFrame = ArrayList<Long>()
            val copy = ArrayList<Long>()
            val hostToRelease = ArrayList<Long>()
            val runNanos = TimeUnit.SECONDS.toNanos(seconds.toLong())
            log("PERF_START")
            val startedAt = System.nanoTime()
            while (System.nanoTime() - startedAt < runNanos) {
                if (!available.tryAcquire(200, TimeUnit.MILLISECONDS)) continue
                val arrival = listener.lastArrival
                val takeStartedAt = System.nanoTime()
                val frame = client.takeFrame() ?: continue
                val takenAt = System.nanoTime()
                val timestampNanos = frame.timestampNanos
                frame.use {
                    assertTrue(it.seq > lastSeq)
                    if (firstSeq < 0) firstSeq = it.seq
                    lastSeq = it.seq
                    frames++
                    if (it.pluginRotated) pluginRotated++
                    frameSize = "${it.width}x${it.height}"
                    it.bitmap.recycle()
                }
                val releasedAt = System.nanoTime()
                copy += takenAt - takeStartedAt
                if (arrival != null) {
                    arrival.sensorDelay(timestampNanos)?.let { sensorToHost += it }
                    hostToFrame += takenAt - arrival.monotonic
                    hostToRelease += releasedAt - arrival.monotonic
                }
            }
            val elapsed = (System.nanoTime() - startedAt) / 1e9
            val state = client.getState()
            log("PERF_END")
            val fps = frames / elapsed
            log(
                "PERF size=${values[CameraResultKeys.WIDTH]}x${values[CameraResultKeys.HEIGHT]} sharedMemory=${values["cameraSharedMemory"]} " +
                    "actualFps=${values[CameraResultKeys.ACTUAL_FPS]} seconds=${"%.1f".format(elapsed)} frames=$frames fps=${"%.1f".format(fps)} " +
                    "published=${lastSeq - firstSeq + 1} dropped=${client.dropped} pluginFrames=${state[CameraResultKeys.FRAMES]} pluginDropped=${state[CameraResultKeys.DROPPED]}",
            )
            log(
                "PERF_SEGMENTS size=${values[CameraResultKeys.WIDTH]}x${values[CameraResultKeys.HEIGHT]} upright=$upright pluginUpright=$pluginUpright " +
                    "pluginRotated=$pluginRotated/$frames frame=$frameSize samples=${hostToFrame.size}/$frames " +
                    "sensorToHost=${percentiles(sensorToHost)} hostToFrame=${percentiles(hostToFrame)} copy=${percentiles(copy)} hostToRelease=${percentiles(hostToRelease)}",
            )
            assertTrue("fewer than 5 fps: $fps", fps >= 5.0)
            client.stopAnalysis()
        } finally {
            client.close()
        }
    }

    // ------------------------------------------------------------------ P2.3

    @Test
    fun capturesAnUprightPicture() = runBlocking<Unit> {
        assumeReady()
        val expected = arguments.getString("prismOrientation")
        val client = CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = "prism-capture"), Listener())
        try {
            Thread.sleep(1500)
            val capture = client.capture(CameraCaptureRequest(quality = 90), decode = true)
            val bitmap = assertNotNullOf(capture.bitmap, "decoded picture")
            val shape = if (bitmap.height >= bitmap.width) "portrait" else "landscape"
            log("CAPTURE bytes=${capture.byteCount} exif=${capture.exifOrientation} decoded=${bitmap.width}x${bitmap.height} shape=$shape expected=${expected ?: "-"} meta=${capture.meta.filterKeys { it != "jpeg" }}")
            assertTrue(capture.byteCount > 0)
            if (expected != null) assertEquals(expected, shape)
            bitmap.recycle()
        } finally {
            client.close()
        }
    }

    /**
     * The callback path of openCaptureUi (roadmap P2.3; the viewfinder screen itself is P3.1): the host brings its own
     * launcher activity to the front (the viewfinder needs a visible host), the viewfinder of the plugin resumes, a back
     * press closes it and the callback gets `CANCELLED` (null for scripts). The plugin advertises `captureUi` only with
     * P3.1 (D42), so [CameraPluginHost.openCaptureUi] still answers `UNSUPPORTED`: the test binds the plugin and calls
     * `ICameraPlugin.openCaptureUi` itself.
     * zh-CN: openCaptureUi 的回调路径 (路线图 P2.3; 取景页本身属于 P3.1): 宿主先把自己的启动器活动切到前台 (取景页要求宿主可见), 插件取景页进入
     * 前台后按返回键关闭, 回调得到 `CANCELLED` (脚本得到 null). 插件到 P3.1 才声明 `captureUi` (D42), [CameraPluginHost.openCaptureUi] 目前仍回答
     * `UNSUPPORTED`, 因此本用例自行绑定插件并调用 `ICameraPlugin.openCaptureUi`.
     */
    @Test
    fun captureUiAnswersNullWhenClosed() = runBlocking<Unit> {
        assumeReady()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES)
        val launcher = assertNotNullOf(context.packageManager.getLaunchIntentForPackage(context.packageName), "launcher intent")
        context.startActivity(launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val hostShown = waitUntil(10_000) { resumedActivity(automation).contains(context.packageName + "/") }
        val target = CameraPluginHost.selectOrThrow(context)
        val version = CameraPluginHost.peerOf(target).contractVersion
        val connection = PluginConnection()
        val component = ComponentName(target.serviceInfo.packageName, target.serviceInfo.name)
        assertTrue("bindService($component) refused", context.bindService(Intent(CameraPluginHost.ACTION_CAMERA).setComponent(component), connection, Context.BIND_AUTO_CREATE))
        try {
            val plugin = ICameraPlugin.Stub.asInterface(assertNotNullOf(connection.binder.poll(10, TimeUnit.SECONDS), "plugin binder"))
            val answers = LinkedBlockingQueue<String>()
            val callback = object : ICameraCaptureCallback.Stub() {
                override fun onCaptured(jpeg: ParcelFileDescriptor?, meta: Bundle?) {
                    runCatching { jpeg?.close() }
                    answers.offer("captured")
                }

                override fun onError(error: Bundle?) {
                    answers.offer(CameraBundles.errorOf(error)?.code ?: "no error code")
                }
            }
            val startedAt = System.nanoTime()
            val accepted = CameraBundles.errorOf(plugin.openCaptureUi(CameraCaptureRequest(quality = 90).validated().toBundle(version, viewfinder = true), callback))
            // A screen that was already open from the launcher resumes under the name of its launcher alias.
            // zh-CN: 已从启动器打开的界面以启动器别名的名称恢复.
            val shown = accepted == null && waitUntil(10_000) { resumedActivity(automation).contains(target.serviceInfo.packageName + "/") }
            val shownAfter = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
            // A back press that arrives before the window has focus is dropped (seen on the API 26 emulator): press again.
            // zh-CN: 窗口获得焦点前到达的返回键会被丢弃 (API 26 模拟器上出现过), 因此重按.
            var presses = 0
            var answer: String? = null
            while (shown && answer == null && presses < 3) {
                shell(automation, "input keyevent 4")
                presses += 1
                answer = answers.poll(4, TimeUnit.SECONDS)
            }
            val answeredAfter = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
            log(
                "CAPTURE_UI hostShown=$hostShown accepted=${accepted?.code ?: "ok"} shown=$shown shownAfterMs=$shownAfter " +
                    "presses=$presses answer=$answer answeredAfterMs=$answeredAfter",
            )
            assertNull("openCaptureUi was refused", accepted)
            assertTrue("the viewfinder did not come to the front", shown)
            assertEquals(CameraErrorCodes.CANCELLED, answer)
        } finally {
            context.unbindService(connection)
        }
    }

    // ------------------------------------------------------------------ P2.4

    @Test
    fun controlsChangeTheCamera() = runBlocking<Unit> {
        assumeReady()
        val client = CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = "prism-controls"), Listener())
        try {
            val available = Semaphore(0)
            client.startAnalysis(CameraAnalysisRequest(width = 320, height = 240), Frames(available))
            val initial = client.getState()
            val hasFlash = initial[CameraResultKeys.HAS_FLASH] == true
            val zoomMax = (initial[CameraResultKeys.ZOOM_MAX] as? Number)?.toFloat() ?: 1f
            val exposureMax = (initial[CameraResultKeys.EXPOSURE_MAX] as? Number)?.toInt() ?: 0
            val exposureStep = (initial[CameraResultKeys.EXPOSURE_STEP] as? Number)?.toFloat() ?: 0f
            val base = luminance(client, available)
            var torchState: Any? = "n/a"
            var torchLuminance = Double.NaN
            if (hasFlash) {
                torchState = client.setTorch(true)[CameraResultKeys.TORCH]
                torchLuminance = luminance(client, available)
                client.setTorch(false)
                assertEquals(true, torchState)
            }
            var zoomRatio: Any? = "n/a"
            if (zoomMax >= 2f) {
                zoomRatio = client.setZoom(ratio = 2f)[CameraResultKeys.ZOOM_RATIO]
                assertEquals(2.0, (zoomRatio as Number).toDouble(), 0.05)
                client.setZoom(ratio = 1f)
            }
            var exposureIndex = 0
            var exposed = Double.NaN
            var unexposed = Double.NaN
            if (exposureMax > 0 && exposureStep > 0f) {
                exposureIndex = (2f / exposureStep).roundToInt().coerceIn(1, exposureMax)
                client.setExposure(0)
                unexposed = luminance(client, available)
                assertEquals(exposureIndex, (client.setExposure(exposureIndex)[CameraResultKeys.EXPOSURE_INDEX] as Number).toInt())
                exposed = luminance(client, available)
                client.setExposure(0)
            }
            // A camera without AF / AE / AWB regions answers UNSUPPORTED (protocol "Per method").
            // zh-CN: 没有 AF / AE / AWB 区域的镜头应答 UNSUPPORTED (协议 "Per method" 一节).
            val focused: Any = try {
                client.focusAt(CameraFocusRequest(0.5f, 0.5f))
            } catch (e: CameraPluginException) {
                if (e.code != CameraErrorCodes.UNSUPPORTED) throw e
                CameraErrorCodes.UNSUPPORTED
            }
            log(
                "CONTROLS hasFlash=$hasFlash torch=$torchState luminance=${"%.1f".format(base)} torchLuminance=${"%.1f".format(torchLuminance)} " +
                    "zoomMax=$zoomMax zoom=$zoomRatio exposureStep=$exposureStep exposureIndex=$exposureIndex (${"%.2f".format(exposureIndex * exposureStep)} EV) " +
                    "exposure0=${"%.1f".format(unexposed)} exposurePlus=${"%.1f".format(exposed)} exposureJudged=${!EMULATOR} focused=$focused",
            )
            // The virtual scene of the emulator ignores exposure compensation; only a real lens is judged.
            // zh-CN: 模拟器的虚拟场景忽略曝光补偿; 只判断真实镜头.
            if (!unexposed.isNaN() && !EMULATOR) assertTrue("+${exposureIndex * exposureStep} EV is not brighter: $unexposed -> $exposed", exposed > unexposed)
            if (arguments.getString("prismExpectFocus") == "true") assertEquals("focusAt did not focus", true, focused)
            client.stopAnalysis()
        } finally {
            client.close()
        }
    }

    // ------------------------------------------------------------------ P2.5

    @Test
    fun previewsInAFloatingWindowWithAnalysisAndCapture() = runBlocking<Unit> {
        assumeReady()
        assumeTrue("AutoJs6 needs the overlay permission for the floating window", Settings.canDrawOverlays(context))
        val window = FloatingSurface(context)
        val client = CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = "prism-preview"), Listener())
        try {
            val surface = window.show()
            val rotation = window.displayRotation()
            val previewState = client.startPreview(surface, window.width, window.height, rotation)
            assertEquals(true, previewState[CameraResultKeys.PREVIEWING])
            val available = Semaphore(0)
            client.startAnalysis(CameraAnalysisRequest(width = 640, height = 480), Frames(available))
            log("PREVIEW_READY rotation=$rotation size=${window.width}x${window.height} mirrored=${previewState[CameraResultKeys.STATE_PREVIEW_MIRRORED]}")
            var frames = 0
            var captures = 0
            val startedAt = System.nanoTime()
            val runNanos = TimeUnit.SECONDS.toNanos(seconds.toLong())
            var nextCapture = startedAt + TimeUnit.SECONDS.toNanos(3)
            while (System.nanoTime() - startedAt < runNanos) {
                if (System.nanoTime() >= nextCapture) {
                    val capture = client.capture(CameraCaptureRequest(quality = 80), decode = false)
                    assertTrue(capture.byteCount > 0)
                    captures++
                    nextCapture += TimeUnit.SECONDS.toNanos(10)
                }
                if (!available.tryAcquire(200, TimeUnit.MILLISECONDS)) continue
                client.takeFrame()?.use { frames++; it.bitmap.recycle() }
            }
            val during = client.getState()
            assertEquals(true, during[CameraResultKeys.PREVIEWING])
            assertEquals(true, during[CameraResultKeys.ANALYZING])
            log("PREVIEW_RUN seconds=$seconds frames=$frames captures=$captures dropped=${client.dropped}")
            window.remove()
            surface.release()
            val stopped = waitForState(client) { it[CameraResultKeys.PREVIEWING] == false }
            var after = 0
            val afterStarted = System.nanoTime()
            while (after < 5 && System.nanoTime() - afterStarted < TimeUnit.SECONDS.toNanos(10)) {
                if (!available.tryAcquire(200, TimeUnit.MILLISECONDS)) continue
                client.takeFrame()?.use { after++; it.bitmap.recycle() }
            }
            val captureAfter = client.capture(CameraCaptureRequest(quality = 80), decode = false)
            log("PREVIEW_INVALID previewing=${stopped?.get(CameraResultKeys.PREVIEWING)} analyzing=${stopped?.get(CameraResultKeys.ANALYZING)} framesAfter=$after captureAfter=${captureAfter.byteCount}")
            assertNotNull("the preview did not stop after its surface was released", stopped)
            assertEquals(true, stopped!![CameraResultKeys.ANALYZING])
            assertEquals(5, after)
            assertTrue(captureAfter.byteCount > 0)
            client.stopAnalysis()
        } finally {
            window.remove()
            client.close()
        }
    }

    @Test
    fun frontPreviewIsMirrored() = runBlocking<Unit> {
        assumeReady()
        assumeTrue("AutoJs6 needs the overlay permission for the floating window", Settings.canDrawOverlays(context))
        val cameras = CameraPluginHost.listCameras(context)
        assumeTrue("No front camera", cameras.any { it[CameraResultKeys.FACING] == "front" })
        val window = FloatingSurface(context)
        val client = CameraPluginHost.openSession(context, CameraOpenRequest(facing = "front", holderLabel = "prism-front"), Listener())
        try {
            val surface = window.show()
            client.startPreview(surface, window.width, window.height, window.displayRotation())
            val state = waitForState(client) { it[CameraResultKeys.STATE_PREVIEW_MIRRORED] == true } ?: client.getState()
            log("FRONT facing=${state[CameraResultKeys.FACING]} previewMirrored=${state[CameraResultKeys.STATE_PREVIEW_MIRRORED]}")
            assertEquals(true, state[CameraResultKeys.STATE_PREVIEW_MIRRORED])
            client.stopPreview()
            surface.release()
        } finally {
            window.remove()
            client.close()
        }
    }

    /**
     * A front capture with `mirror` flips the EXIF orientation of the upright picture horizontally (protocol "Capture":
     * 1 <-> 2, 3 <-> 4, 5 <-> 6, 7 <-> 8) and reports `mirrored`; the decoded picture keeps its size.
     * zh-CN: 带 `mirror` 的前置拍照把旋正后照片的 EXIF 方向水平翻转 (协议 "Capture" 一节: 1 <-> 2, 3 <-> 4, 5 <-> 6, 7 <-> 8) 并报告 `mirrored`;
     * 解码后的尺寸不变.
     */
    @Test
    fun frontCaptureIsMirrored() = runBlocking<Unit> {
        assumeReady()
        val cameras = CameraPluginHost.listCameras(context)
        assumeTrue("No front camera", cameras.any { it[CameraResultKeys.FACING] == "front" })
        val client = CameraPluginHost.openSession(context, CameraOpenRequest(facing = "front", holderLabel = "prism-front-capture"), Listener())
        try {
            Thread.sleep(1500)
            val plain = client.capture(CameraCaptureRequest(quality = 90), decode = true)
            val mirrored = client.capture(CameraCaptureRequest(quality = 90, mirror = true), decode = true)
            val plainBitmap = assertNotNullOf(plain.bitmap, "decoded picture")
            val mirroredBitmap = assertNotNullOf(mirrored.bitmap, "decoded mirrored picture")
            log("FRONT_CAPTURE exif=${plain.exifOrientation} mirroredExif=${mirrored.exifOrientation} decoded=${plainBitmap.width}x${plainBitmap.height} " +
                "mirroredDecoded=${mirroredBitmap.width}x${mirroredBitmap.height} meta=${mirrored.meta.filterKeys { it != "jpeg" }}")
            assertEquals(mirroredOrientation(plain.exifOrientation), mirrored.exifOrientation)
            assertEquals(true, mirrored.meta[CameraResultKeys.MIRRORED])
            assertEquals(plainBitmap.width to plainBitmap.height, mirroredBitmap.width to mirroredBitmap.height)
            plainBitmap.recycle()
            mirroredBitmap.recycle()
        } finally {
            client.close()
        }
    }

    // ------------------------------------------------------------------ helpers

    private suspend fun waitForOpen(holder: String): CameraSessionClient {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (true) {
            try {
                return CameraPluginHost.openSession(context, CameraOpenRequest(holderLabel = holder), Listener())
            } catch (e: CameraPluginException) {
                if (e.code != CameraErrorCodes.CAMERA_BUSY || System.nanoTime() > deadline) throw e
                Thread.sleep(100)
            }
        }
    }

    private suspend fun waitForState(client: CameraSessionClient, accept: (Map<String, Any?>) -> Boolean): Map<String, Any?>? {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (System.nanoTime() < deadline) {
            client.getState().let { if (accept(it)) return it }
            Thread.sleep(100)
        }
        return null
    }

    /** Mean brightness (0 - 255) of five frames taken after a settling second. zh-CN: 稳定一秒后五帧的平均亮度 (0 - 255). */
    private fun luminance(client: CameraSessionClient, available: Semaphore): Double {
        val settle = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(1200)
        while (System.nanoTime() < settle) {
            available.tryAcquire(100, TimeUnit.MILLISECONDS)
            client.takeFrame()?.let { it.bitmap.recycle(); it.close() }
        }
        val values = ArrayList<Double>()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (values.size < 5 && System.nanoTime() < deadline) {
            if (!available.tryAcquire(200, TimeUnit.MILLISECONDS)) continue
            client.takeFrame()?.use { values += meanOf(it.bitmap); it.bitmap.recycle() }
        }
        assertTrue("no frames for the brightness", values.isNotEmpty())
        return values.average()
    }

    private class PluginConnection : ServiceConnection {
        val binder = LinkedBlockingQueue<IBinder>(1)
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            service?.let { binder.offer(it) }
        }

        override fun onServiceDisconnected(name: ComponentName?) = Unit
    }

    private fun waitUntil(millis: Long, accept: () -> Boolean): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis)
        while (System.nanoTime() < deadline) {
            if (accept()) return true
            Thread.sleep(200)
        }
        return false
    }

    /** The resumed-activity lines of `dumpsys activity activities`. zh-CN: `dumpsys activity activities` 中的前台活动行. */
    private fun resumedActivity(automation: UiAutomation): String =
        shell(automation, "dumpsys activity activities").lineSequence().filter { it.contains("ResumedActivity") }.joinToString("\n")

    private fun shell(automation: UiAutomation, command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use { it.readBytes().toString(Charsets.UTF_8) }

    private suspend fun failureOf(block: suspend () -> Unit): CameraError {
        try {
            block()
        } catch (e: CameraPluginException) {
            return e.error
        }
        throw AssertionError("expected a camera failure")
    }

    private class Listener : CameraSessionListener {
        override fun onStateChanged(state: Map<String, Any?>) = Unit
        override fun onError(error: CameraError) = Unit
        override fun onClosed(close: CameraClose) = Unit
    }

    private class Frames(private val available: Semaphore) : CameraFrameListener {

        /** When the host last accepted a frame (on the Binder thread). zh-CN: 宿主最近一次接收帧的时刻 (在 Binder 线程). */
        @Volatile
        var lastArrival: Arrival? = null

        override fun onFrameAvailable() {
            lastArrival = Arrival(SystemClock.elapsedRealtimeNanos(), System.nanoTime())
            available.release()
        }
    }

    /** One frame arrival on both clocks a camera may stamp its frames with. zh-CN: 一次帧到达, 记录相机可能使用的两种时钟. */
    private class Arrival(val realtime: Long, val monotonic: Long) {

        /**
         * Nanoseconds from the sensor timestamp to this arrival; the timestamp is on the realtime or the monotonic clock
         * depending on the camera, the clock giving a delay below 2 s is taken. Null when neither does.
         * zh-CN: 传感器时间戳到本次到达的纳秒数; 时间戳取自 realtime 或 monotonic 时钟, 视镜头而定, 取延迟小于 2 秒的那个. 两者都不符合时为 null.
         */
        fun sensorDelay(timestampNanos: Long): Long? {
            val limit = TimeUnit.SECONDS.toNanos(2)
            val onRealtime = realtime - timestampNanos
            val onMonotonic = monotonic - timestampNanos
            return when {
                onRealtime in 0 until limit -> onRealtime
                onMonotonic in 0 until limit -> onMonotonic
                else -> null
            }
        }
    }

    /** A SurfaceView in an overlay window (the floating window case of roadmap P2.5). zh-CN: 悬浮窗中的 SurfaceView (路线图 P2.5 的悬浮窗场景). */
    private class FloatingSurface(private val context: Context) {

        private val main = Handler(Looper.getMainLooper())
        private val manager = context.getSystemService(WindowManager::class.java)
        private var view: SurfaceView? = null
        val width = 720
        val height = 960

        fun show(): android.view.Surface {
            val created = CountDownLatch(1)
            val surface = AtomicReference<android.view.Surface>()
            main.post {
                val surfaceView = SurfaceView(context)
                surfaceView.holder.setFixedSize(width, height)
                surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        surface.set(holder.surface)
                        created.countDown()
                    }

                    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
                    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                })
                @Suppress("DEPRECATION")
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
                val params = WindowManager.LayoutParams(width / 2, height / 2, type, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT)
                params.gravity = Gravity.TOP or Gravity.START
                params.x = 40
                params.y = 200
                manager.addView(surfaceView, params)
                view = surfaceView
            }
            assertTrue("the floating surface was not created", created.await(5, TimeUnit.SECONDS))
            return surface.get()
        }

        @Suppress("DEPRECATION")
        fun displayRotation(): Int = manager.defaultDisplay.rotation

        fun remove() {
            val done = CountDownLatch(1)
            main.post {
                view?.let { runCatching { manager.removeViewImmediate(it) } }
                view = null
                done.countDown()
            }
            done.await(5, TimeUnit.SECONDS)
        }
    }

    private companion object {
        const val TAG = "CameraPluginDeviceIT"
        const val HOLDER_A = "prism-busy-a"
        const val HOLDER_B = "prism-busy-b"
        val EMULATOR: Boolean = Build.HARDWARE == "ranchu" || Build.HARDWARE == "goldfish" || Build.FINGERPRINT.startsWith("generic")
        val PLUGIN: String = CameraPluginIds.OFFICIAL_PACKAGE_NAME

        fun log(line: String) {
            Log.i(TAG, line)
        }

        fun <T : Any> assertNotNullOf(value: T?, what: String): T = value ?: throw AssertionError("missing $what")

        /** P50 / P95 of [nanos] in milliseconds, `-` without samples. zh-CN: [nanos] 的 P50 / P95 (毫秒), 没有样本时为 `-`. */
        fun percentiles(nanos: List<Long>): String {
            if (nanos.isEmpty()) return "-"
            val sorted = nanos.sorted()
            fun at(p: Double) = sorted[(p * sorted.size).toInt().coerceAtMost(sorted.size - 1)] / 1e6
            return String.format(Locale.ROOT, "%.2f/%.2f", at(0.5), at(0.95))
        }

        /** EXIF orientation of the horizontally mirrored upright picture; 0 (undefined) reads as 1. zh-CN: 旋正后水平镜像的 EXIF 方向; 0 (未定义) 按 1 处理. */
        fun mirroredOrientation(orientation: Int): Int = when (orientation) {
            0, 1 -> 2
            2 -> 1
            3 -> 4
            4 -> 3
            5 -> 6
            6 -> 5
            7 -> 8
            8 -> 7
            else -> throw AssertionError("EXIF orientation $orientation")
        }

        fun meanOf(bitmap: Bitmap): Double {
            val stepX = (bitmap.width / 32).coerceAtLeast(1)
            val stepY = (bitmap.height / 32).coerceAtLeast(1)
            var sum = 0L
            var count = 0
            for (y in 0 until bitmap.height step stepY) {
                for (x in 0 until bitmap.width step stepX) {
                    val pixel = bitmap.getPixel(x, y)
                    sum += ((pixel shr 16 and 0xff) * 299 + (pixel shr 8 and 0xff) * 587 + (pixel and 0xff) * 114) / 1000
                    count++
                }
            }
            return if (count == 0) 0.0 else sum.toDouble() / count
        }
    }
}
