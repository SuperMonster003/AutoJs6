package org.autojs.autojs.service

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.core.activity.StartForResultActivity
import org.autojs.autojs.core.image.capture.ScreenCaptureRequester
import org.autojs.autojs.core.image.capture.ScreenCapturerForegroundService
import org.autojs.autojs.core.plugin.python.PythonLongRunningExecutionController
import org.autojs.autojs.core.plugin.python.PythonLongRunningExecutionRegistry
import org.autojs.autojs.core.plugin.python.PythonRuntimeHostError
import org.autojs.autojs.core.plugin.python.PythonRuntimeHostException
import org.autojs.autojs.engine.NodeAudioRecordingService
import org.autojs.autojs.engine.RuntimeWebMediaService
import org.autojs.autojs.external.foreground.PythonLongRunningForegroundService
import org.autojs.autojs.inrt.SettingsActivity
import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.autojs.autojs.service.ForegroundServicePermissionGuard.FOREGROUND_SERVICE_CAMERA
import org.autojs.autojs.service.ForegroundServicePermissionGuard.FOREGROUND_SERVICE_MEDIA_PROJECTION
import org.autojs.autojs.service.ForegroundServicePermissionGuard.FOREGROUND_SERVICE_MICROPHONE
import org.autojs.autojs6.R
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * The other foreground service entries of Q8 (docs/issues/ROADMAP.md P7, T10 / T11) refuse to start when the manifest lacks
 * their permissions: long-running Python, Node web media, Node audio recording and screen capture give a failure that names
 * the missing permissions, register nothing, start no service, and the process lives on past the start timeout of a
 * foreground service. With the complete manifest of the host they behave as before. The "Run on boot" switch of the
 * packaged app settings is disabled with a hint when `RECEIVE_BOOT_COMPLETED` is missing (D12).
 *
 * A missing permission is simulated with [ForegroundServiceManifest.requestedPermissionsOverride], read by the same checks
 * that a packaged app runs, because the host itself always requests every foreground service permission (ROADMAP 1.5).
 * The test runs in the host process, so a process killed by the system would end the run instead of passing it.
 *
 * zh-CN:
 *
 * Q8 的其他前台服务入口 (docs/issues/ROADMAP.md P7, T10 / T11) 在清单缺少所需权限时拒绝启动: Python 长时运行, Node 网页媒体,
 * Node 录音与截图给出写明所缺权限的失败, 不登记, 不启动服务, 进程在前台服务启动超时之后仍然存活. 宿主清单齐全时行为与修前相同.
 * 缺少 `RECEIVE_BOOT_COMPLETED` 时, 打包应用设置页的 "开机运行" 开关禁用并给出提示 (D12).
 *
 * 宿主自身始终申请全部前台服务权限 (ROADMAP 1.5), 所以用 [ForegroundServiceManifest.requestedPermissionsOverride] 模拟缺权限,
 * 打包应用运行的是同一套检查. 测试在宿主进程内运行, 进程若被系统结束, 本次运行会中断而不是通过.
 */
@RunWith(AndroidJUnit4::class)
class ForegroundServiceEntryPermissionDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val sdk = Build.VERSION.SDK_INT

    @After
    fun clearOverride() {
        ForegroundServiceManifest.requestedPermissionsOverride = null
    }

    @Test
    fun noForegroundServicePermissionRefusesEveryEntry() {
        assumeTrue("Android 9+ requires FOREGROUND_SERVICE", sdk >= Build.VERSION_CODES.P)
        // The manifest of the host without any FOREGROUND_SERVICE* entry, like a packaged app built with a custom list.
        // zh-CN: 去掉全部 FOREGROUND_SERVICE* 项的宿主清单, 相当于用自定义清单打包的应用.
        ForegroundServiceManifest.requestedPermissionsOverride = manifestWithout { it.startsWith(FOREGROUND_SERVICE_PREFIX) }
        val typed = sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        fun expected(vararg types: String) = listOf(RuntimeRequiredPermissions.FOREGROUND_SERVICE) + if (typed) types.toList() else emptyList()
        refuseAll(
            mapOf(
                ENTRY_PYTHON to expected(RuntimeRequiredPermissions.FOREGROUND_SERVICE_SPECIAL_USE),
                ENTRY_WEB_MEDIA to expected(FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE),
                ENTRY_AUDIO to expected(FOREGROUND_SERVICE_MICROPHONE),
                ENTRY_SCREEN_CAPTURE to expected(FOREGROUND_SERVICE_MEDIA_PROJECTION),
            ),
            "noFgs",
        )
    }

    @Test
    fun missingTypePermissionRefusesEveryEntry() {
        assumeTrue("The type permissions are required from Android 14", sdk >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        // Only the type permissions are missing: what a packaged app with a custom list keeps since 6.8.1 (FOREGROUND_SERVICE
        // and FOREGROUND_SERVICE_SPECIAL_USE are always kept, P2.2), e.g. a list without FOREGROUND_SERVICE_MEDIA_PROJECTION.
        // zh-CN: 只缺类型权限: 6.8.1 起用自定义清单打包的应用保留的内容 (FOREGROUND_SERVICE 与 FOREGROUND_SERVICE_SPECIAL_USE 始终保留, P2.2),
        // zh-CN: 例如不含 FOREGROUND_SERVICE_MEDIA_PROJECTION 的清单.
        val types = setOf(FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE, FOREGROUND_SERVICE_MEDIA_PROJECTION)
        ForegroundServiceManifest.requestedPermissionsOverride = manifestWithout { it in types }
        refuseAll(
            mapOf(
                ENTRY_WEB_MEDIA to listOf(FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE),
                ENTRY_AUDIO to listOf(FOREGROUND_SERVICE_MICROPHONE),
                ENTRY_SCREEN_CAPTURE to listOf(FOREGROUND_SERVICE_MEDIA_PROJECTION),
            ),
            "typeOnly",
        )
        // Long-running Python only needs FOREGROUND_SERVICE_SPECIAL_USE, which is kept here.
        // zh-CN: Python 长时运行只需要 FOREGROUND_SERVICE_SPECIAL_USE, 这里保留着.
        assertEquals(emptyList<String>(), ForegroundServiceManifest.missingPermissions(context))
        // Web media asks only for the types it records: camera alone misses only the camera permission.
        // zh-CN: 网页媒体只按本次录制的类型要求权限: 只录相机时只缺相机权限.
        assertEquals(listOf(FOREGROUND_SERVICE_CAMERA), reasonPermissions(webMedia(camera = true, microphone = false)))
    }

    @Test
    fun completeManifestKeepsThePreviousBehaviour() {
        ForegroundServiceManifest.requestedPermissionsOverride = null
        val requested = requireNotNull(ForegroundServiceManifest.requestedPermissions(context))
        val all = listOf(
            RuntimeRequiredPermissions.FOREGROUND_SERVICE,
            RuntimeRequiredPermissions.FOREGROUND_SERVICE_SPECIAL_USE,
            FOREGROUND_SERVICE_CAMERA,
            FOREGROUND_SERVICE_MICROPHONE,
            FOREGROUND_SERVICE_MEDIA_PROJECTION,
            RuntimeRequiredPermissions.RECEIVE_BOOT_COMPLETED,
        )
        assertEquals("The host requests every permission", emptyList<String>(), all.filter { it !in requested })
        listOf(
            ForegroundServicePermissionGuard.SPECIAL_USE,
            listOf(FOREGROUND_SERVICE_CAMERA, FOREGROUND_SERVICE_MICROPHONE),
            listOf(FOREGROUND_SERVICE_MICROPHONE),
            listOf(FOREGROUND_SERVICE_MEDIA_PROJECTION),
        ).forEach { types ->
            assertEquals("$types", emptyList<String>(), ForegroundServiceManifest.missingPermissions(context, types))
        }

        // Long-running Python starts its foreground service and leaves when closed, as before. The other three entries go on
        // to the unchanged code after the check, which needs a runtime permission or the screen capture consent; their full
        // start is covered by RecordingKernelDeviceTest and the bridge memory gate.
        // zh-CN: Python 长时运行照旧启动前台服务, 关闭后退出. 其余三个入口检查通过后走未改动的代码, 需要运行时权限或录屏授权,
        // zh-CN: 完整启动由 RecordingKernelDeviceTest 与桥接内存门禁覆盖.
        assertEquals(0, PythonLongRunningExecutionRegistry.recordCount())
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            lateinit var controller: PythonLongRunningExecutionController
            scenario.onActivity { activity -> controller = PythonLongRunningExecutionController.start(activity, "Q8 complete manifest") {} }
            try {
                assertEquals(1, PythonLongRunningExecutionRegistry.recordCount())
                assertTrue("The Python service enters the foreground", waitFor(SERVICE_TIMEOUT_MILLIS) { foreground(PythonLongRunningForegroundService::class.java) == true })
            } finally {
                controller.close()
            }
            assertEquals(0, PythonLongRunningExecutionRegistry.recordCount())
            assertTrue("The Python service leaves after close()", waitFor(SERVICE_TIMEOUT_MILLIS) { foreground(PythonLongRunningForegroundService::class.java) == null })
        }
        Log.i(TAG, "$MARK complete " + JSONObject().put("sdk", sdk).put("python", "started and stopped"))
    }

    @Test
    fun runOnBootSwitchFollowsTheManifest() {
        ForegroundServiceManifest.requestedPermissionsOverride = manifestWithout { it == RuntimeRequiredPermissions.RECEIVE_BOOT_COMPLETED }
        runOnBootPreference().let { (enabled, summary) ->
            assertFalse("Without RECEIVE_BOOT_COMPLETED the switch is disabled", enabled)
            assertEquals(context.getString(R.string.summary_run_on_boot_missing_permission), summary)
        }
        ForegroundServiceManifest.requestedPermissionsOverride = null
        runOnBootPreference().let { (enabled, summary) ->
            assertTrue("With RECEIVE_BOOT_COMPLETED the switch stays enabled", enabled)
            assertFalse("No hint with the permission", summary == context.getString(R.string.summary_run_on_boot_missing_permission))
        }
    }

    /**
     * Calls each entry once, checks the refusal, then waits past the start timeout of a foreground service and checks again.
     * zh-CN: 逐个调用入口并核对拒绝结果, 然后等过前台服务的启动超时再核对一次.
     */
    private fun refuseAll(expected: Map<String, List<String>>, label: String) {
        val summary = JSONObject().put("sdk", sdk).put("case", label)
        expected.forEach { (entry, permissions) ->
            val reason = when (entry) {
                ENTRY_PYTHON -> python()
                ENTRY_WEB_MEDIA -> webMedia(camera = true, microphone = true)
                ENTRY_AUDIO -> audio()
                ENTRY_SCREEN_CAPTURE -> screenCapture()
                else -> error(entry)
            }
            assertEquals("$entry: $reason", permissions, reasonPermissions(reason))
            assertTrue("$entry: $reason", reason.contains("not started: the manifest of this app does not request"))
            summary.put(entry, permissions.joinToString(",") { it.substringAfterLast('.') })
        }
        assertNothingStarted("right after the calls")
        SystemClock.sleep(START_TIMEOUT_MILLIS)
        assertNothingStarted("after ${START_TIMEOUT_MILLIS / 1000} s")
        assertTrue("No consent screen", consentScreens().isEmpty())
        Log.i(TAG, "$MARK refused " + summary.put("waitedMillis", START_TIMEOUT_MILLIS))
    }

    private fun assertNothingStarted(moment: String) {
        assertEquals("Python records $moment", 0, PythonLongRunningExecutionRegistry.recordCount())
        assertEquals("Web media entries $moment", 0, RuntimeWebMediaService.entryCount())
        assertEquals("Recording entries $moment", 0, NodeAudioRecordingService.entryCount())
        SERVICES.forEach { service -> assertEquals("${service.simpleName} listed $moment", null, foreground(service)) }
    }

    // Long-running Python needs a live Activity of the host process; the inrt settings page is a light one. The fixture
    // activities of the test APK run in the test process, which ActivityScenario refuses here.
    // zh-CN: Python 长时运行需要宿主进程中存活的 Activity, 打包应用设置页较轻. 测试 APK 的夹具 Activity 运行在测试进程,
    // zh-CN: ActivityScenario 在这里会拒绝启动.
    private fun python(): String {
        var reason: String? = null
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                try {
                    PythonLongRunningExecutionController.start(activity, "Q8 missing permission") {}.close()
                    reason = "started"
                } catch (e: PythonRuntimeHostException) {
                    assertEquals(PythonRuntimeHostError.LONG_RUNNING_NOT_ALLOWED, e.error)
                    reason = e.message
                }
            }
        }
        return requireNotNull(reason)
    }

    private fun webMedia(camera: Boolean, microphone: Boolean): String {
        val result = CompletableFuture<Result<Unit>>()
        RuntimeWebMediaService.acquire(context, camera, microphone, { result.complete(it) }, {}).close()
        return failureMessage(result.get(CALLBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS))
    }

    private fun audio(): String {
        val result = CompletableFuture<Result<Unit>>()
        NodeAudioRecordingService.acquire(context, "q8-missing-permission", { result.complete(it) }, {})
        return failureMessage(result.get(CALLBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS))
    }

    private fun screenCapture(): String {
        val result = CompletableFuture<String>()
        val requester = ScreenCaptureRequester()
        instrumentation.runOnMainSync {
            requester.request(context, object : ScreenCaptureRequester.Callback {
                override fun onRequestError(t: Throwable) {
                    assertTrue("$t", t is SecurityException)
                    result.complete(t.message.orEmpty())
                }

                override fun onRequestResult(resultCode: Int, intent: Intent?) {
                    result.complete("consent result $resultCode")
                }
            })
        }
        // The error comes before anything is shown, so a second request on the same requester is still allowed.
        // zh-CN: 错误在显示任何界面之前给出, 所以同一个请求器还能再次请求.
        val second = CompletableFuture<String>()
        instrumentation.runOnMainSync {
            requester.request(context, object : ScreenCaptureRequester.Callback {
                override fun onRequestError(t: Throwable) {
                    second.complete(t.message.orEmpty())
                }

                override fun onRequestResult(resultCode: Int, intent: Intent?) {
                    second.complete("consent result $resultCode")
                }
            })
        }
        val reason = result.get(CALLBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        assertEquals(reason, second.get(CALLBACK_TIMEOUT_SECONDS, TimeUnit.SECONDS))
        return reason
    }

    private fun failureMessage(result: Result<Unit>): String {
        val error = result.exceptionOrNull()
        assertNotNull("The entry must fail", error)
        assertTrue("$error", error is SecurityException)
        return error!!.message.orEmpty()
    }

    private fun reasonPermissions(reason: String) =
        Regex("""does not request ([A-Za-z0-9_., ]+?)\. """).find(reason)?.groupValues?.get(1)?.split(", ").orEmpty()

    private fun manifestWithout(predicate: (String) -> Boolean): Set<String> =
        requireNotNull(ForegroundServiceManifest.requestedPermissions(context)).filterNot(predicate).toSet()

    /** Null when the service is not listed, otherwise whether it is in the foreground. zh-CN: 服务未列出时为 null, 否则为是否在前台. */
    private fun foreground(service: Class<*>): Boolean? {
        val manager = context.getSystemService(ActivityManager::class.java)
        @Suppress("DEPRECATION")
        return manager.getRunningServices(Int.MAX_VALUE).firstOrNull { it.service.className == service.name }?.foreground
    }

    private fun consentScreens(): List<String> {
        val names = mutableListOf<String>()
        instrumentation.runOnMainSync {
            val registry = ActivityLifecycleMonitorRegistry.getInstance()
            Stage.values().forEach { stage ->
                registry.getActivitiesInStage(stage).filterIsInstance<StartForResultActivity>().forEach { names += "${it.javaClass.simpleName}:$stage" }
            }
        }
        return names
    }

    private fun runOnBootPreference(): Pair<Boolean, String?> {
        var state: Pair<Boolean, String?>? = null
        ActivityScenario.launch(SettingsActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.supportFragmentManager.executePendingTransactions()
                val fragment = activity.supportFragmentManager.fragments.filterIsInstance<PreferenceFragmentCompat>().single()
                val preference = requireNotNull(fragment.findPreference<Preference>(activity.getString(R.string.key_run_on_boot_inrt)))
                state = preference.isEnabled to preference.summary?.toString()
            }
        }
        return requireNotNull(state)
    }

    private fun waitFor(timeoutMillis: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        while (SystemClock.uptimeMillis() < deadline) {
            if (condition()) return true
            SystemClock.sleep(200)
        }
        return condition()
    }

    private companion object {
        const val TAG = "Q8EntryPermission"
        const val MARK = "Q8_ENTRY_RESULT"
        const val FOREGROUND_SERVICE_PREFIX = "android.permission.FOREGROUND_SERVICE"
        const val ENTRY_PYTHON = "python"
        const val ENTRY_WEB_MEDIA = "webMedia"
        const val ENTRY_AUDIO = "audio"
        const val ENTRY_SCREEN_CAPTURE = "screenCapture"
        const val CALLBACK_TIMEOUT_SECONDS = 5L
        const val SERVICE_TIMEOUT_MILLIS = 10_000L

        // Longer than the 10 s within which a service started by startForegroundService() must call startForeground().
        // zh-CN: 长于经 startForegroundService() 启动的服务必须调用 startForeground() 的 10 秒时限.
        const val START_TIMEOUT_MILLIS = 12_000L

        val SERVICES = listOf(
            PythonLongRunningForegroundService::class.java,
            RuntimeWebMediaService::class.java,
            NodeAudioRecordingService::class.java,
            ScreenCapturerForegroundService::class.java,
        )
    }

}
