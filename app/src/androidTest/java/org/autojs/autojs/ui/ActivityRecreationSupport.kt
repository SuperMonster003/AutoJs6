package org.autojs.autojs.ui

import android.app.Activity
import android.app.ActivityManager
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Parcel
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.fail
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.util.concurrent.atomic.AtomicReference

/**
 * Brings an activity back from its saved instance state, the way feedback-680 P4.2 needs it.
 *
 * [Path.RECREATE] relaunches the activity inside the process (configuration change path).
 * [Path.DONT_KEEP_ACTIVITIES] turns on "Don't keep activities", leaves through the home screen and returns
 * through the task, so the state travels through the system server (parceled) exactly as it does before a
 * process is killed in the background. A real process kill cannot happen inside an instrumentation run,
 * because the runner lives in the target process; device scripts cover that round trip.
 *
 * zh-CN:
 * 让活动从保存的实例状态中恢复, 供 feedback-680 P4.2 使用.
 *
 * [Path.RECREATE] 在进程内重启活动 (与配置变更同一路径).
 * [Path.DONT_KEEP_ACTIVITIES] 打开 "不保留活动", 经主屏离开后再经任务返回, 状态经系统服务 (序列化) 往返,
 * 与后台进程被杀前的保存过程一致. instrumentation 运行在目标进程内, 无法在同一次运行中真正杀掉进程,
 * 该往返由设备脚本覆盖.
 */
class ActivityRecreationSupport(private val instrumentation: Instrumentation) {

    enum class Path { RECREATE, DONT_KEEP_ACTIVITIES }

    private val context: Context get() = instrumentation.targetContext

    /** Returns the new activity instance once it is resumed. zh-CN: 新的活动实例进入 resumed 状态后返回它. */
    fun <T : Activity> recreate(path: Path, old: T, type: Class<T>): T {
        ensureResumed(old)
        return when (path) {
            Path.RECREATE -> {
                onMain { old.recreate() }
                awaitResumedReplacement(old, type)
            }
            Path.DONT_KEEP_ACTIVITIES -> withAlwaysFinish {
                val taskId = onMain { old.taskId }
                context.startActivity(
                    Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                waitUntil("${type.simpleName} should be destroyed in the background while keeping its task", BACKGROUND_TIMEOUT_MS) {
                    onMain { old.isDestroyed && !old.isFinishing }
                }
                val manager = context.getSystemService(ActivityManager::class.java)
                val task = manager.appTasks.firstOrNull { it.taskInfo?.taskId == taskId }
                    ?: throw AssertionError("The task $taskId of ${type.simpleName} should still exist")
                task.moveToFront()
                awaitResumedReplacement(old, type)
            }
        }
    }

    /**
     * A launch monitor returns the activity once it is created, and the task of the previous test may still be
     * leaving: an activity recreated before it is resumed comes back stopped. So wait for it, and bring its task to
     * the front if something else took it.
     *
     * zh-CN:
     * 启动监视器在活动创建后即返回, 上一个用例的任务可能仍在退出: 在 resumed 之前重建的活动会以 stopped 状态回来.
     * 因此先等它进入 resumed, 若前台被占则把它的任务移到前台.
     */
    fun ensureResumed(activity: Activity) {
        val resumed = { onMain { ActivityLifecycleMonitorRegistry.getInstance().getLifecycleStageOf(activity) } == Stage.RESUMED }
        val deadline = SystemClock.uptimeMillis() + FRONT_TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            if (resumed()) return
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        val taskId = onMain { activity.taskId }
        context.getSystemService(ActivityManager::class.java).appTasks
            .firstOrNull { it.taskInfo?.taskId == taskId }
            ?.moveToFront()
        waitUntil("${activity.javaClass.simpleName} should be resumed before it is recreated", RESUME_TIMEOUT_MS) { resumed() }
    }

    /**
     * Captures what the activity would hand to the system now, and the parceled size of it.
     * zh-CN: 获取活动此刻会交给系统的保存状态, 以及它序列化后的大小.
     */
    fun captureSavedState(activity: Activity): Pair<Bundle, Int> {
        val state = Bundle()
        onMain { instrumentation.callActivityOnSaveInstanceState(activity, state) }
        val parcel = Parcel.obtain()
        return try {
            parcel.writeBundle(state)
            state to parcel.dataSize()
        } finally {
            parcel.recycle()
        }
    }

    private fun <T : Activity> awaitResumedReplacement(old: T, type: Class<T>): T {
        val replacement = AtomicReference<T>()
        waitUntil("A new ${type.simpleName} should be resumed", RESUME_TIMEOUT_MS) {
            onMain {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance(type)
                    .firstOrNull { it !== old }
                    ?.also { replacement.set(it) } != null
            }
        }
        return replacement.get()
    }

    /**
     * Runs [block] with "Don't keep activities" on. Writing the global setting alone takes effect only after a
     * reboot, so the activity manager is told directly through the shell (which holds SET_ALWAYS_FINISH).
     * zh-CN: 在 "不保留活动" 打开时执行 [block]. 仅写全局设置要重启后才生效, 因此经 shell (持有 SET_ALWAYS_FINISH) 直接通知活动管理器.
     */
    fun <R> withAlwaysFinish(block: () -> R): R {
        val previous = shell("settings get global $ALWAYS_FINISH_KEY").trim()
        setAlwaysFinish(true)
        try {
            check(shell("settings get global $ALWAYS_FINISH_KEY").trim() == "1") {
                "\"Don't keep activities\" should be on"
            }
            return block()
        } finally {
            setAlwaysFinish(previous == "1")
            if (previous == "null" || previous.isEmpty()) {
                shell("settings delete global $ALWAYS_FINISH_KEY")
            }
        }
    }

    private fun setAlwaysFinish(enabled: Boolean) {
        shell("service call activity $setAlwaysFinishTransaction i32 ${if (enabled) 1 else 0}")
    }

    private val setAlwaysFinishTransaction: Int by lazy {
        HiddenApiBypass.addHiddenApiExemptions("Landroid/app/IActivityManager")
        Class.forName("android.app.IActivityManager\$Stub")
            .getDeclaredField("TRANSACTION_setAlwaysFinish")
            .apply { isAccessible = true }
            .getInt(null)
    }

    fun shell(command: String): String {
        val descriptor = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes().toString(Charsets.UTF_8) }
    }

    fun waitUntil(message: String, timeoutMillis: Long = DEFAULT_TIMEOUT_MS, condition: () -> Boolean) {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        var lastError: Throwable? = null
        while (SystemClock.uptimeMillis() < deadline) {
            val satisfied = try {
                condition()
            } catch (throwable: Throwable) {
                lastError = throwable
                false
            }
            if (satisfied) {
                return
            }
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        lastError?.let { throw AssertionError("$message: ${it.message}", it) }
        fail(message)
    }

    fun <T> onMain(block: () -> T): T {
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

    companion object {
        private const val ALWAYS_FINISH_KEY = "always_finish_activities"
        const val DEFAULT_TIMEOUT_MS = 15_000L
        private const val BACKGROUND_TIMEOUT_MS = 15_000L
        private const val RESUME_TIMEOUT_MS = 30_000L
        private const val FRONT_TIMEOUT_MS = 5_000L
        private const val POLL_INTERVAL_MS = 50L
    }

}
