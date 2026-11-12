package org.autojs.autojs.tool.hang

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Log
import org.autojs.autojs.AutoJs
import org.autojs.autojs.core.pref.keys.RunningKeys
import org.autojs.autojs.engine.ScriptEngineService
import org.autojs.autojs6.BuildConfig
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference

/**
 * Main thread watchdog of the main process (feedback-680 P14.2 / P14.3, roadmap D18). A daemon thread wakes about once
 * a second and posts a probe to the main thread. When the probe has waited 10 s it writes a report with all thread
 * stacks, the running scripts and the time of the last console log into `hang-reports/`; when it has waited the
 * threshold of "Restart when not responding" (60 s by default) it writes a report, schedules a broadcast that starts
 * the process again and kills the process. The new process runs the "run on startup" tasks again like any process
 * start. At most [HangRestartGuard.MAX_RESTARTS] restarts happen in [HangRestartGuard.WINDOW_MILLIS]; later episodes
 * are only recorded.
 *
 * A heartbeat gap that the process did not sleep through is recorded as a freeze ([HangDetector]); the next launch
 * tells the user about a restart or a long freeze once ([HangNotice]). Nothing is judged while a debugger is attached
 * or the main thread is paused at a breakpoint of the editor's debugger.
 *
 * zh-CN:
 *
 * 主进程的主线程看门狗 (feedback-680 P14.2 / P14.3, Roadmap D18). 守护线程大约每秒唤醒一次并向主线程投递探针. 探针等待 10 秒时,
 * 把全部线程栈, 运行中的脚本与最近一条控制台日志的时间写入 `hang-reports/`; 等待达到 "无响应时自动重启" 的阈值 (默认 60 秒) 时,
 * 写入报告, 安排一个重新启动进程的广播, 然后结束进程. 新进程与任何一次进程启动一样会重新运行 "启动时运行" 的任务.
 * [HangRestartGuard.WINDOW_MILLIS] 内最多重启 [HangRestartGuard.MAX_RESTARTS] 次, 之后的卡死只记录.
 *
 * 进程没有睡眠却出现的心跳间隔记为冻结 ([HangDetector]); 下次启动时对重启或长时间冻结提示一次 ([HangNotice]). 调试器连接期间,
 * 或主线程停在编辑器调试器的断点上时, 不作判定.
 */
object MainThreadWatchdog {

    private const val TAG = "MainThreadWatchdog"
    private const val THREAD_NAME = "AutoJs6-main-thread-watchdog"

    /** Waiting time for the parts of a report that take locks of other threads. zh-CN: 报告中需要其他线程的锁的部分的等待时间. */
    private const val HELPER_TIMEOUT_MILLIS = 2_000L
    private const val SETTING_REFRESH_TICKS = 10
    /**
     * Delay of a relaunch scheduled when the process is killed; the system makes it [HangRestartGuard.ALARM_MIN_FUTURITY_MILLIS].
     * zh-CN: 结束进程时安排的拉起的延迟; 系统会把它延长到 [HangRestartGuard.ALARM_MIN_FUTURITY_MILLIS].
     */
    private const val RELAUNCH_DELAY_MILLIS = 1_000L
    private const val RELAUNCH_REQUEST_CODE = 0x4a36

    /** Elapsed time of the armed relaunch, 0 for none. zh-CN: 预设拉起的 elapsed 时刻, 0 表示没有. */
    @Volatile
    private var mArmedAt = 0L

    /** A freeze this long with scripts running is told to the user once. zh-CN: 有脚本运行时冻结这么久会提示用户一次. */
    const val FREEZE_NOTICE_MILLIS = 60_000L

    const val ACTION_RELAUNCH = "org.autojs.autojs.action.HANG_RELAUNCH"

    private const val EXTRA_ARMED = "org.autojs.autojs.extra.HANG_RELAUNCH_ARMED"
    private const val EXTRA_HANG_PID = "org.autojs.autojs.extra.HANG_PID"
    private const val EXTRA_HANG_STARTED_AT = "org.autojs.autojs.extra.HANG_STARTED_AT"
    private const val EXTRA_REPORT_NAME = "org.autojs.autojs.extra.HANG_REPORT_NAME"

    fun isArmedRelaunch(intent: Intent) = intent.getBooleanExtra(EXTRA_ARMED, false)

    @Volatile
    private var mThread: Thread? = null

    @Volatile
    private var mPostedSeq = 0L

    @Volatile
    private var mAnsweredSeq = 0L

    @Volatile
    private var mAnsweredAt = HangDetector.NONE

    private val mProbe = Runnable {
        mAnsweredAt = SystemClock.uptimeMillis()
        mAnsweredSeq = mPostedSeq
    }

    @Volatile
    private var mTicks = 0L

    @Volatile
    private var mTickNanosTotal = 0L

    @Volatile
    private var mTickNanosMax = 0L

    @Volatile
    private var mFreezes = 0

    @Volatile
    private var mLongestFreezeMillis = 0L

    /**
     * True when a notice may wait for the user: at process start, and after a freeze notice was written. The launch
     * notice clears it once it has looked, so that it does not read the file on every resume.
     * zh-CN: 可能有提示等待用户时为 true: 进程启动时, 以及写入冻结提示之后. 启动提示查看过后清除, 以免每次恢复界面都读文件.
     */
    @Volatile
    @JvmField
    var noticeMayBePending = true

    fun reportDirectory(context: Context) = File(context.filesDir, HangReportStore.DIRECTORY_NAME)

    fun store(context: Context) = HangReportStore(reportDirectory(context))

    /** Starts the watchdog once per process. zh-CN: 每个进程只启动一次. */
    @JvmStatic
    @Synchronized
    fun install(context: Context) {
        if (mThread != null) return
        val appContext = context.applicationContext
        val thread = Thread({ loop(appContext) }, THREAD_NAME).apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
        mThread = thread
        thread.start()
    }

    /**
     * Heartbeat statistics of this process, for reports and the overhead check of P14.2.
     * zh-CN: 本进程的心跳统计, 用于报告与 P14.2 的开销检查.
     */
    @JvmStatic
    fun statsLine(): String {
        val ticks = mTicks
        val average = if (ticks > 0) mTickNanosTotal / ticks / 1000.0 else 0.0
        return String.format(
            Locale.US, "%d heartbeats, %.1f us average and %.1f us max per heartbeat, %d freezes (longest %s)",
            ticks, average, mTickNanosMax / 1000.0, mFreezes, HangReportFormatter.duration(mLongestFreezeMillis),
        )
    }

    private fun loop(context: Context) {
        // A relaunch armed by an earlier process is not needed once this process runs.
        // zh-CN: 本进程已运行, 之前的进程预设的拉起不再需要.
        cancelRelaunch(context)
        val handler = Handler(Looper.getMainLooper())
        val detector = HangDetector()
        val store = store(context)
        var restartAfter = readRestartAfter()
        var ticksSinceSetting = 0
        while (true) {
            try {
                Thread.sleep(detector.config.tickMillis)
            } catch (_: InterruptedException) {
                return
            }
            val start = System.nanoTime()
            if (++ticksSinceSetting >= SETTING_REFRESH_TICKS) {
                ticksSinceSetting = 0
                restartAfter = readRestartAfter()
            }
            val answeredAt = if (mAnsweredSeq == mPostedSeq) mAnsweredAt else HangDetector.NONE
            val debugger = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
            val tick = detector.onTick(SystemClock.uptimeMillis(), SystemClock.elapsedRealtime(), answeredAt, debugger, restartAfter)
            if (tick.postProbe) {
                mPostedSeq += 1
                handler.post(mProbe)
            }
            val cost = System.nanoTime() - start
            mTicks += 1
            mTickNanosTotal += cost
            if (cost > mTickNanosMax) mTickNanosMax = cost
            if (tick.events.isEmpty()) continue
            for (event in tick.events) {
                runCatching { handle(context, store, detector, event, restartAfter) }.onFailure { Log.w(TAG, "Failed to handle $event", it) }
            }
            detector.rebase(SystemClock.uptimeMillis(), SystemClock.elapsedRealtime())
        }
    }

    private fun handle(context: Context, store: HangReportStore, detector: HangDetector, event: HangDetector.Event, restartAfter: Long) {
        when (event) {
            is HangDetector.Event.Frozen -> onFrozen(store, event)
            is HangDetector.Event.Unresponsive -> {
                if (isPausedAtBreakpoint()) return
                Log.w(TAG, "Main thread has not responded for ${event.blockedMillis} ms")
                val report = writeReport(store, HangReportStore.Kind.UNRESPONSIVE, event.blockedMillis, detector, restartAfter)
                armRelaunch(context, store, event.blockedMillis, restartAfter, report?.name)
            }
            is HangDetector.Event.RestartDue -> {
                if (isPausedAtBreakpoint()) return
                restart(context, store, detector, event.blockedMillis, restartAfter)
            }
            is HangDetector.Event.Recovered -> {
                Log.i(TAG, "Main thread responds again after ${event.blockedMillis} ms")
                cancelRelaunch(context)
            }
        }
    }

    /**
     * Arms the relaunch at the first report (feedback-680 Q92). The system may end a process whose main thread does
     * not respond before the threshold is reached (on Android 13 an ANR of a background job ends it after about 40 s),
     * and nothing of the process is left to restart it then. The alarm fires [HangRestartGuard.ARMED_RELAUNCH_SLACK_MILLIS]
     * after the threshold; the restart of the watchdog itself keeps it when it is due soon, which starts the new process
     * earlier than a new alarm ([HangRestartGuard.keepsArmedRelaunch]), and replaces it otherwise; a recovery or the
     * storm protection cancels it.
     *
     * zh-CN: 在首份报告时预设拉起 (feedback-680 Q92). 主线程无响应的进程可能在到达阈值之前就被系统结束 (Android 13 上后台任务的
     * ANR 约 40 秒后结束进程), 此时进程里已没有任何东西能重启它. 闹钟在阈值之后 [HangRestartGuard.ARMED_RELAUNCH_SLACK_MILLIS]
     * 触发; 看门狗自己重启时, 它即将到期则保留, 这比新安排的闹钟更早启动新进程 ([HangRestartGuard.keepsArmedRelaunch]), 否则替换它;
     * 主线程恢复或风暴保护会取消它.
     */
    private fun armRelaunch(context: Context, store: HangReportStore, blockedMillis: Long, restartAfter: Long, reportName: String?) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val at = HangRestartGuard.armedRelaunchAt(nowElapsed, blockedMillis, restartAfter) ?: return
        if (!HangRestartGuard.allowsRestart(store.listRestarts(), nowElapsed)) return
        val intent = relaunchIntent(context)
            .putExtra(EXTRA_ARMED, true)
            .putExtra(EXTRA_HANG_PID, Process.myPid())
            .putExtra(EXTRA_HANG_STARTED_AT, System.currentTimeMillis() - blockedMillis)
            .putExtra(EXTRA_REPORT_NAME, reportName)
        mArmedAt = if (scheduleRelaunch(context, intent, at)) at else 0L
    }

    /**
     * Called by [HangRelaunchReceiver] for the relaunch armed at the first report: the hung process ended before the
     * watchdog restarted it, so the new process records the restart (storm protection) and the notice in its place.
     * zh-CN: 由 [HangRelaunchReceiver] 为首份报告时预设的拉起调用: 卡住的进程在看门狗重启它之前就结束了, 于是由新进程代为记录这次重启
     * (风暴保护) 与提示.
     */
    fun onArmedRelaunch(context: Context, intent: Intent) {
        val hangPid = intent.getIntExtra(EXTRA_HANG_PID, 0)
        val uptime = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        if (hangPid == Process.myPid() || !HangRestartGuard.isFreshProcess(uptime)) {
            Log.i(TAG, "Armed relaunch reached a process that did not start for it (uptime $uptime ms)")
            return
        }
        val store = store(context)
        val nowElapsed = SystemClock.elapsedRealtime()
        if (HangRestartGuard.restartedJustNow(store.listRestarts(), nowElapsed)) {
            Log.i(TAG, "Armed relaunch after a restart the watchdog of process $hangPid recorded itself")
            return
        }
        val wallTime = System.currentTimeMillis()
        val exit = processExit(context, hangPid)
        val startedAt = intent.getLongExtra(EXTRA_HANG_STARTED_AT, 0L)
        val blockedMillis = if (startedAt > 0) ((exit?.timestamp ?: wallTime) - startedAt).coerceAtLeast(0L) else 0L
        Log.w(TAG, "Process $hangPid ended while its main thread was not responding (${exit?.description ?: "exit reason unknown"}), started again")
        store.appendRestart(HangReportStore.RestartRecord(nowElapsed, wallTime))
        store.writeNotice(HangReportStore.Notice(HangReportStore.NOTICE_RESTART, wallTime, blockedMillis, intent.getStringExtra(EXTRA_REPORT_NAME)))
        noticeMayBePending = true
    }

    private class ProcessExit(val timestamp: Long, val description: String)

    private fun processExit(context: Context, pid: Int): ProcessExit? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || pid <= 0) return null
        val activityManager = context.getSystemService(ActivityManager::class.java) ?: return null
        return runCatching {
            activityManager.getHistoricalProcessExitReasons(context.packageName, pid, 1).firstOrNull()?.let {
                ProcessExit(it.timestamp, "reason ${it.reason}, ${it.description}")
            }
        }.getOrNull()
    }

    private fun onFrozen(store: HangReportStore, event: HangDetector.Event.Frozen) {
        mFreezes += 1
        if (event.frozenMillis > mLongestFreezeMillis) mLongestFreezeMillis = event.frozenMillis
        val now = System.currentTimeMillis()
        val scripts = withTimeout { runningScripts()?.size } ?: 0
        val startedAt = now - event.frozenMillis - event.deepSleepMillis
        Log.w(TAG, "Process was frozen for ${event.frozenMillis} ms (deep sleep ${event.deepSleepMillis} ms, $scripts running scripts)")
        store.appendFreeze(HangReportStore.Freeze(startedAt, event.frozenMillis, scripts))
        if (event.frozenMillis >= FREEZE_NOTICE_MILLIS && scripts > 0) {
            store.writeNotice(HangReportStore.Notice(HangReportStore.NOTICE_FREEZE, startedAt, event.frozenMillis))
            noticeMayBePending = true
        }
    }

    private fun restart(context: Context, store: HangReportStore, detector: HangDetector, blockedMillis: Long, restartAfter: Long) {
        val nowElapsed = SystemClock.elapsedRealtime()
        val records = store.listRestarts()
        if (!HangRestartGuard.allowsRestart(records, nowElapsed)) {
            Log.w(TAG, "Main thread has not responded for $blockedMillis ms, restart skipped by storm protection")
            cancelRelaunch(context)
            writeReport(
                store, HangReportStore.Kind.RESTART_SKIPPED, blockedMillis, detector, restartAfter,
                note = "restart skipped: ${HangRestartGuard.recentRestarts(records, nowElapsed)} automatic restarts in the last " +
                        "${HangReportFormatter.duration(HangRestartGuard.WINDOW_MILLIS)}, this episode is only recorded",
            )
            return
        }
        Log.w(TAG, "Main thread has not responded for $blockedMillis ms, restarting the process")
        val report = writeReport(store, HangReportStore.Kind.RESTART, blockedMillis, detector, restartAfter, note = "the process is killed and started again")
        val wallTime = System.currentTimeMillis()
        store.appendRestart(HangReportStore.RestartRecord(nowElapsed, wallTime))
        store.writeNotice(HangReportStore.Notice(HangReportStore.NOTICE_RESTART, wallTime, blockedMillis, report?.name))
        val killAt = SystemClock.elapsedRealtime()
        if (HangRestartGuard.keepsArmedRelaunch(mArmedAt, killAt)) {
            // The new process sees the restart recorded above and does not record it again.
            // zh-CN: 新进程能看到上面记录的重启, 不会重复记录.
            Log.i(TAG, "Keeping the relaunch armed at the first report, due in ${mArmedAt - killAt} ms")
        } else {
            // Replaces the armed relaunch, including its extras: this restart is recorded already.
            // zh-CN: 替换预设的拉起及其附加数据: 这次重启已经记录.
            scheduleRelaunch(context, relaunchIntent(context), killAt + RELAUNCH_DELAY_MILLIS)
        }
        Process.killProcess(Process.myPid())
    }

    private fun relaunchIntent(context: Context) = Intent(context, HangRelaunchReceiver::class.java).setAction(ACTION_RELAUNCH)

    /**
     * Cancels a relaunch that is no longer needed: the main thread responds again, the storm protection skips the
     * restart, or a new process started before the alarm fired.
     * zh-CN: 取消不再需要的拉起: 主线程恢复响应, 风暴保护跳过了重启, 或在闹钟触发之前已有新进程启动.
     */
    private fun cancelRelaunch(context: Context) {
        mArmedAt = 0L
        val pendingIntent = PendingIntent.getBroadcast(
            context, RELAUNCH_REQUEST_CODE, relaunchIntent(context), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        runCatching {
            context.getSystemService(AlarmManager::class.java)?.cancel(pendingIntent)
            pendingIntent.cancel()
        }.onFailure { Log.w(TAG, "Failed to cancel the relaunch", it) }
    }

    /**
     * Schedules the relaunch; true when it is an exact alarm that fires at [at].
     * zh-CN: 安排拉起; 是在 [at] 触发的精确闹钟时返回 true.
     */
    private fun scheduleRelaunch(context: Context, intent: Intent, at: Long): Boolean {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return false
        val pendingIntent = PendingIntent.getBroadcast(
            context, RELAUNCH_REQUEST_CODE, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        return runCatching {
            if (exact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pendingIntent)
            }
            exact
        }.onFailure { Log.w(TAG, "Failed to schedule the relaunch", it) }.getOrDefault(false)
    }

    private fun writeReport(
        store: HangReportStore,
        kind: HangReportStore.Kind,
        blockedMillis: Long,
        detector: HangDetector,
        restartAfter: Long,
        note: String? = null,
    ): File? = runCatching {
        val wallTime = System.currentTimeMillis()
        val snapshot = HangReportFormatter.Snapshot(
            kind = kind,
            wallTime = wallTime,
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.BUILD_TYPE}",
            device = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            pid = Process.myPid(),
            processUptimeMillis = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime(),
            blockedMillis = blockedMillis,
            reportAfterMillis = detector.config.reportAfterMillis,
            restartAfterMillis = restartAfter,
            lastLogWallTime = withTimeout { lastLogWallTime() },
            scripts = withTimeout { runningScripts() },
            threads = threadInfos(),
            recentFreezes = store.listFreezes().take(5),
            recentRestarts = HangRestartGuard.recentRestarts(store.listRestarts(), SystemClock.elapsedRealtime()),
            watchdogStats = statsLine(),
            note = note,
        )
        store.writeReport(kind, wallTime, HangReportFormatter.format(snapshot))
    }.onFailure { Log.w(TAG, "Failed to write a hang report", it) }.getOrNull()

    private fun threadInfos(): List<HangReportFormatter.ThreadInfo> {
        val mainThread = Looper.getMainLooper().thread
        val traces = Thread.getAllStackTraces().toMutableMap()
        if (mainThread !in traces) traces[mainThread] = mainThread.stackTrace
        return traces.map { (thread, frames) ->
            HangReportFormatter.ThreadInfo(
                name = thread.name,
                id = thread.id,
                state = thread.state.name,
                daemon = thread.isDaemon,
                isMain = thread === mainThread,
                frames = frames.map { it.toString() },
            )
        }
    }

    /** 0 when nothing was logged in this process. zh-CN: 本进程没有日志时为 0. */
    private fun lastLogWallTime(): Long = AutoJs.instance.globalConsole.snapshotLogEntries()
        .lastOrNull { it.id >= 0 }?.timestamp ?: 0L

    private fun runningScripts(): List<HangReportFormatter.ScriptInfo>? {
        val service = ScriptEngineService.getInstance() ?: return null
        return service.scriptExecutions.filterNot { it.isFinished }.map { execution ->
            val source = runCatching { execution.source }.getOrNull()
            val name = runCatching { source?.let { "${it.name} (${it.fullPath})" } }.getOrNull() ?: source.toString()
            HangReportFormatter.ScriptInfo(execution.id, name)
        }
    }

    /**
     * The editor's Rhino debugger keeps a script paused at a breakpoint inside `Dim` frames; a script on the main
     * thread then blocks it on purpose.
     * zh-CN: 编辑器的 Rhino 调试器让停在断点上的脚本停留在 `Dim` 的栈帧中; 主线程上的脚本此时是有意阻塞主线程.
     */
    private fun isPausedAtBreakpoint(): Boolean =
        Looper.getMainLooper().thread.stackTrace.any { it.className.startsWith(DEBUGGER_CLASS_PREFIX) }

    private const val DEBUGGER_CLASS_PREFIX = "org.autojs.autojs.rhino.debug."

    /**
     * Runs [block] on a helper thread and gives up after [HELPER_TIMEOUT_MILLIS], so that a lock held by the blocked
     * main thread cannot stop the watchdog.
     * zh-CN: 在辅助线程上运行 [block], 超过 [HELPER_TIMEOUT_MILLIS] 即放弃, 以免被阻塞的主线程持有的锁卡住看门狗.
     */
    private fun <T : Any> withTimeout(block: () -> T?): T? {
        val result = AtomicReference<T?>()
        val helper = Thread({ result.set(runCatching(block).getOrNull()) }, "$THREAD_NAME-helper").apply { isDaemon = true }
        helper.start()
        helper.join(HELPER_TIMEOUT_MILLIS)
        return result.get()
    }

    private fun readRestartAfter(): Long = runCatching { RunningKeys.hangAutoRestartMillis() }.getOrDefault(0L)
}
