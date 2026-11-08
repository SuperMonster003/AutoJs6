package org.autojs.autojs.core.plugin.camera

import android.Manifest
import android.app.UiAutomation
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.SharedMemory
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.autojs.plugin.camera.api.CameraCapabilityKeys
import org.autojs.plugin.camera.api.CameraContract
import org.autojs.plugin.camera.api.CameraFrameKeys
import org.autojs.plugin.camera.api.CameraLimits
import org.autojs.plugin.camera.api.CameraPluginIds
import org.autojs.plugin.camera.api.CameraResultKeys
import org.autojs.plugin.camera.api.ICameraFrameCallback
import org.autojs.plugin.camera.api.ICameraPlugin
import org.autojs.plugin.camera.api.ICameraSession
import org.autojs.plugin.camera.api.ICameraSessionCallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The frame transport of the camera contract across two processes (3-Prism Camera roadmap P1.2, P2.2, appendix C): the
 * host binds the real 3-Prism Camera plugin, starts an analysis and maps the three `SharedMemory` blocks of the answer
 * read-only. [blocksCrossTheProcessBoundary] speaks the AIDL directly, so it sees the block index of every frame: ten
 * frames with increasing `seq`, every block reused, and never a block published again before the host released it.
 * [hostClientTakesTenFrames] goes through [CameraPluginHost.openSession] and [CameraSessionClient.takeFrame], the path of
 * the `camera` script module.
 *
 * Needs API 27+ (below that frames travel as files), the plugin installed and enabled, and the camera permission of the
 * plugin granted (`requestPermission`, the user confirms the system dialog); each test skips itself otherwise. Run with
 * the device unlocked:
 *
 * ```
 * adb shell am instrument -w -e class org.autojs.autojs.core.plugin.camera.CameraFrameTransportInstrumentedTest org.autojs.autojs6.test/androidx.test.runner.AndroidJUnitRunner
 * ```
 *
 * Key numbers go to logcat under the tag `CameraFrameTransportIT`.
 *
 * zh-CN: 相机契约的跨进程帧传输 (3-Prism Camera 路线图 P1.2, P2.2, 附录 C): 宿主绑定真实的 3-Prism Camera 插件, 开始分析, 以只读方式映射应答中的三个
 * `SharedMemory` 块. [blocksCrossTheProcessBoundary] 直接使用 AIDL, 因此能看到每一帧的块序号: 十帧 `seq` 递增, 每个块都被复用, 宿主归还之前插件从不
 * 再次发布同一个块. [hostClientTakesTenFrames] 经 [CameraPluginHost.openSession] 与 [CameraSessionClient.takeFrame], 即 `camera` 脚本模块的路径.
 *
 * 需要 API 27+ (更低版本以文件传帧), 已安装并启用插件, 且插件已获相机权限 (`requestPermission`, 由用户确认系统对话框); 否则相应用例自行跳过. 运行时
 * 设备须已解锁. 关键数值以标签 `CameraFrameTransportIT` 写入 logcat.
 */
class CameraFrameTransportInstrumentedTest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun assumeDevice() {
        assumeTrue("SharedMemory blocks need API 27+", Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1)
        val installed = try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(PLUGIN, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
        assumeTrue("Install 3-Prism Camera ($PLUGIN) to run this test", installed)
        assumeTrue(
            "Grant the camera permission to 3-Prism Camera (requestPermission) to run this test",
            context.packageManager.checkPermission(Manifest.permission.CAMERA, PLUGIN) == PackageManager.PERMISSION_GRANTED,
        )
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
        val shown = {
            ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("dumpsys activity activities")).use { it.readBytes().toString(Charsets.UTF_8) }
                .lineSequence().any { it.contains("ResumedActivity") && it.contains(context.packageName + "/") }
        }
        if (shown()) return
        val launcher = assertNotNullOf(context.packageManager.getLaunchIntentForPackage(context.packageName), "launcher intent")
        context.startActivity(launcher.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (!shown() && System.nanoTime() < deadline) Thread.sleep(200)
        assumeTrue("AutoJs6 has to be visible on API 34+ (unlock the device)", shown())
    }

    @Test
    fun blocksCrossTheProcessBoundary() = runBlocking<Unit> {
        val target = CameraPluginHost.selectOrThrow(context)
        val version = CameraPluginHost.peerOf(target).contractVersion
        val component = ComponentName(target.serviceInfo.packageName, target.serviceInfo.name)
        val connection = Connection()
        assertTrue("bindService($component) refused", context.bindService(Intent(CameraPluginHost.ACTION_CAMERA).setComponent(component), connection, Context.BIND_AUTO_CREATE))
        try {
            val plugin = ICameraPlugin.Stub.asInterface(connection.await())
            val closed = AtomicReference<Bundle?>(null)
            val events = object : ICameraSessionCallback.Stub() {
                override fun onStateChanged(state: Bundle?) = Unit
                override fun onError(error: Bundle?) = Unit
                override fun onClosed(reason: Bundle?) = closed.set(reason ?: Bundle())
            }
            val opened = CameraBundles.answer(plugin.openSession(CameraOpenRequest(holderLabel = HOLDER).validated().toBundle(version), events), "openSession")
            val session = ICameraSession.Stub.asInterface(assertNotNullOf(opened.getBinder(CameraResultKeys.SESSION), "session binder"))
            try {
                val outstanding = HashSet<Int>()
                val violations = ArrayList<String>()
                val frames = LinkedBlockingQueue<Bundle>()
                val callback = object : ICameraFrameCallback.Stub() {
                    override fun onFrame(frame: Bundle?) {
                        frame ?: return
                        val index = CameraBundles.intOf(frame, CameraFrameKeys.BUFFER_INDEX)
                        synchronized(outstanding) {
                            if (index != null && !outstanding.add(index)) violations += "block $index published while the host holds it"
                        }
                        frames.put(frame)
                    }

                    override fun onDropped(info: Bundle?) = Unit
                }
                val answer = CameraBundles.answer(session.startAnalysis(CameraAnalysisRequest(width = 640, height = 480).validated().toBundle(version), callback), "startAnalysis")
                @Suppress("DEPRECATION")
                val blocks = answer.getParcelableArray(CameraResultKeys.BUFFERS)
                assertNotNull("startAnalysis answer carries no buffers on API ${Build.VERSION.SDK_INT}", blocks)
                assertEquals(CameraLimits.FRAME_BUFFER_COUNT, blocks!!.size)
                assertTrue(blocks.all { it is SharedMemory })
                val transport = CameraFrameTransport.open(answer)
                try {
                    assertTrue(transport.sharedMemory)
                    val geometry = transport.geometry
                    val sizes = blocks.map { (it as SharedMemory).size }
                    assertTrue("blocks $sizes smaller than ${geometry.byteCount} B", sizes.all { it >= geometry.byteCount })
                    val seqs = ArrayList<Long>()
                    val indices = ArrayList<Int>()
                    var lastSeq = 0L
                    var litFrames = 0
                    var applied: Int? = null
                    val startedAt = System.nanoTime()
                    repeat(FRAME_COUNT) { n ->
                        val bundle = frames.poll(FRAME_TIMEOUT_SECONDS, TimeUnit.SECONDS) ?: fail("no frame ${n + 1} within $FRAME_TIMEOUT_SECONDS s")
                        val pending = CameraPendingFrame.of(bundle) ?: fail("frame ${n + 1} has no complete header: ${describe(bundle)}")
                        val header = pending.header
                        assertNull(geometry.checkFrame(header, lastSeq))
                        assertTrue("seq ${header.seq} after $lastSeq", header.seq > lastSeq)
                        lastSeq = header.seq
                        seqs += header.seq
                        indices += header.bufferIndex
                        // The request asks outputUpright (roadmap appendix D Q66 (a)): a newer plugin turns the frame, an older one
                        // sends the sensor image; the frame keeps the size of its header either way.
                        // zh-CN: 请求带 outputUpright (路线图附录 D Q66 (a)): 新插件旋正帧, 旧插件发送传感器图像; 两种情况帧都保持帧头的尺寸.
                        applied = header.appliedRotationDegrees
                        val bitmap = transport.copy(pending, CameraPixelTransform.IDENTITY)
                        try {
                            assertEquals(geometry.frameWidth(header.appliedRotationDegrees), bitmap.width)
                            assertEquals(geometry.frameHeight(header.appliedRotationDegrees), bitmap.height)
                            if (isLit(bitmap)) litFrames++
                        } finally {
                            bitmap.recycle()
                        }
                        synchronized(outstanding) { outstanding.remove(header.bufferIndex) }
                        session.releaseFrame(header.bufferIndex, header.seq)
                    }
                    val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt)
                    val reused = indices.groupingBy { it }.eachCount()
                    Log.i(TAG, "blocks=${blocks.size} sizes=$sizes geometry=${geometry.width}x${geometry.height} applied=$applied stride=${geometry.rowStride} seq=$seqs index=$indices reuse=$reused lit=$litFrames/$FRAME_COUNT elapsed=${elapsedMillis}ms")
                    synchronized(outstanding) { assertTrue(violations.joinToString(), violations.isEmpty()) }
                    assertEquals("every block carries frames: $reused", CameraLimits.FRAME_BUFFER_COUNT, reused.size)
                    assertTrue("a block is reused after releaseFrame: $reused", reused.values.any { it >= 2 })
                    assertTrue("frames are not all black ($litFrames / $FRAME_COUNT lit)", litFrames > 0)
                } finally {
                    CameraBundles.answer(session.stopAnalysis(), "stopAnalysis")
                    transport.close()
                }
            } finally {
                runCatching { session.close() }
            }
            assertNotNull("onClosed after close", waitFor { closed.get() })
        } finally {
            context.unbindService(connection)
        }
    }

    @Test
    fun hostClientTakesTenFrames() = runBlocking<Unit> {
        val closed = AtomicReference<CameraClose?>(null)
        val client = CameraPluginHost.openSession(
            context,
            CameraOpenRequest(holderLabel = HOLDER),
            object : CameraSessionListener {
                override fun onStateChanged(state: Map<String, Any?>) = Unit
                override fun onError(error: CameraError) = Unit
                override fun onClosed(close: CameraClose) = closed.set(close)
            },
        )
        try {
            val available = Semaphore(0)
            val values = client.startAnalysis(
                CameraAnalysisRequest(width = 640, height = 480),
                object : CameraFrameListener {
                    override fun onFrameAvailable() = available.release()
                },
            )
            assertEquals(true, values[CameraCapabilityKeys.SHARED_MEMORY])
            val width = (values[CameraResultKeys.WIDTH] as Number).toInt()
            val height = (values[CameraResultKeys.HEIGHT] as Number).toInt()
            val seqs = ArrayList<Long>()
            var lastSeq = 0L
            var rotation = 0
            repeat(FRAME_COUNT) { n ->
                var frame: CameraFrame? = client.takeFrame()
                while (frame == null) {
                    if (!available.tryAcquire(FRAME_TIMEOUT_SECONDS, TimeUnit.SECONDS)) fail("no frame ${n + 1} within $FRAME_TIMEOUT_SECONDS s")
                    frame = client.takeFrame()
                }
                frame.use {
                    assertTrue("seq ${it.seq} after $lastSeq", it.seq > lastSeq)
                    lastSeq = it.seq
                    seqs += it.seq
                    rotation = it.rotationDegrees
                    val quarter = it.rotationDegrees == 90 || it.rotationDegrees == 270
                    assertEquals(if (quarter) height else width, it.width)
                    assertEquals(if (quarter) width else height, it.height)
                    it.bitmap.recycle()
                }
            }
            Log.i(TAG, "client size=${width}x$height rotation=$rotation seq=$seqs dropped=${client.dropped} fps=${values[CameraResultKeys.ACTUAL_FPS]}")
            client.stopAnalysis()
        } finally {
            client.close()
        }
        // `close()` is the script's close; `closeByHost()` would report the host. zh-CN: `close()` 是脚本的关闭; `closeByHost()` 才报告宿主.
        assertEquals(CameraContract.CLOSE_REASON_SCRIPT, waitFor { closed.get() }?.reason)
    }

    private class Connection : ServiceConnection {
        private val binder = LinkedBlockingQueue<IBinder>(1)
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            service?.let { binder.offer(it) }
        }

        override fun onServiceDisconnected(name: ComponentName?) = Unit
        fun await(): IBinder = binder.poll(BIND_TIMEOUT_SECONDS, TimeUnit.SECONDS) ?: fail("plugin not bound within $BIND_TIMEOUT_SECONDS s")
    }

    private companion object {
        const val TAG = "CameraFrameTransportIT"
        const val HOLDER = "CameraFrameTransportInstrumentedTest"
        const val FRAME_COUNT = 10
        const val FRAME_TIMEOUT_SECONDS = 10L
        const val BIND_TIMEOUT_SECONDS = 10L
        val PLUGIN: String = CameraPluginIds.OFFICIAL_PACKAGE_NAME

        fun <T : Any> assertNotNullOf(value: T?, what: String): T = value ?: fail("missing $what")

        /** The keys and values of a callback Bundle, for a failure message. zh-CN: 回调 Bundle 的键与值, 用于失败信息. */
        @Suppress("DEPRECATION")
        fun describe(bundle: Bundle): String = bundle.keySet().sorted().joinToString { "$it=${bundle.get(it)}" }

        fun fail(message: String): Nothing {
            org.junit.Assert.fail(message)
            throw AssertionError(message)
        }

        /** Whether a sparse sample of [bitmap] has a pixel brighter than near black. zh-CN: [bitmap] 的稀疏采样中是否有比近黑更亮的像素. */
        fun isLit(bitmap: android.graphics.Bitmap): Boolean {
            val stepX = (bitmap.width / 16).coerceAtLeast(1)
            val stepY = (bitmap.height / 16).coerceAtLeast(1)
            for (y in 0 until bitmap.height step stepY) {
                for (x in 0 until bitmap.width step stepX) {
                    val pixel = bitmap.getPixel(x, y)
                    if ((pixel shr 16 and 0xff) + (pixel shr 8 and 0xff) + (pixel and 0xff) > 3 * 16) return true
                }
            }
            return false
        }

        fun <T> waitFor(read: () -> T?): T? {
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
            while (System.nanoTime() < deadline) {
                read()?.let { return it }
                Thread.sleep(20)
            }
            return read()
        }
    }
}
