package org.autojs.autojs.core.companion.unattended

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.autojs.autojs.core.companion.CompanionApplyEngine
import org.autojs.autojs.core.companion.CompanionPack
import org.autojs.autojs.core.companion.CompanionPackException
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackPlanner
import org.autojs.autojs.core.companion.CompanionPackProgress
import org.autojs.autojs.core.companion.CompanionPackReader
import org.autojs.autojs.core.companion.CompanionPlan
import org.autojs.autojs.core.companion.CompanionRetiredPackages
import org.autojs.autojs.core.companion.SettingsStep
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.ApplyRequest
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Code
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Parsed
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Rejection
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.Section
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedContract.TaskState
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedReport.PasswordUse
import org.autojs.autojs.core.companion.unattended.CompanionUnattendedTasks.Record
import org.autojs.autojs.core.pref.archive.SettingsPassword
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.ui.companion.apply.CompanionApplyFacts
import org.autojs.autojs.ui.companion.export.CompanionExportSources
import org.autojs.autojs.ui.settings.transfer.SettingsImporter
import org.autojs.autojs.ui.settings.transfer.SettingsPasswords
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState
import org.autojs.autojs.util.WorkingDirectoryUtils
import org.autojs.autojs6.BuildConfig
import java.io.File
import java.io.FileInputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The unattended apply of companion packs behind `CompanionPackProvider` (docs/companion/ROADMAP.md P6.2 - P6.4, T13 -
 * T15, D9, D12): [call] answers the four methods of [CompanionUnattendedContract] for a caller the provider admitted
 * (R2). `apply` checks the request, reads and deletes the password file at once (T15), reads `pack.json` and starts one
 * task (one at a time, others are `BUSY`); the task verifies the pack, plans it offline without installing anything
 * (T33), checks the password before it changes anything, runs [CompanionApplyEngine] with [CompanionUnattendedSteps],
 * marks the first welcome done and records the result ([CompanionUnattendedReport]). Every change of phase is written to
 * [CompanionUnattendedTasks], so `status` answers after the process ended (`INTERRUPTED`). Nothing secret or a setting
 * value is logged or answered (R4).
 *
 * zh-CN: `CompanionPackProvider` 背后的伴生包无人值守应用 (ROADMAP P6.2 - P6.4, T13 - T15, D9, D12): [call] 为 provider 放行的调用方 (R2) 应答
 * [CompanionUnattendedContract] 的四个方法. `apply` 检查请求, 立即读取并删除口令文件 (T15), 读取 `pack.json` 后启动一个任务 (同一时间只有一个,
 * 其他调用得到 `BUSY`); 任务校验伴生包, 离线生成计划且不安装任何内容 (T33), 在做任何修改之前检查口令, 以 [CompanionUnattendedSteps] 运行
 * [CompanionApplyEngine], 把首次欢迎标记为完成, 并记录结果 ([CompanionUnattendedReport]). 每次切换阶段都写入 [CompanionUnattendedTasks], 因此进程结束后
 * `status` 仍能应答 (`INTERRUPTED`). 不记录也不应答任何秘密或设置值 (R4).
 */
object CompanionUnattended {

    private const val TAG = "CompanionUnattended"

    /** The cache of the settings archive copied out of a pack. zh-CN: 从伴生包复制出的设置归档所在的缓存目录. */
    private const val CACHE_DIRECTORY = "companion-unattended"

    /** The task records, under `filesDir`. zh-CN: 任务记录, 位于 `filesDir` 下. */
    private const val TASK_DIRECTORY = "companion/unattended"

    /** The largest password file read (a password is short). zh-CN: 读取的口令文件上限 (口令很短). */
    private const val MAX_PASSWORD_BYTES = 4096

    private val lock = Any()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The task of this process, while it runs. zh-CN: 本进程中运行中的任务. */
    @Volatile
    private var running: Running? = null

    private class Running(val id: String, val job: Job, val cancelled: AtomicBoolean, val pack: File) {
        @Volatile
        var phase: String = PHASE_VERIFY
    }

    const val PHASE_VERIFY = "verify"
    const val PHASE_PLAN = "plan"
    const val PHASE_PREPARE = "prepare"
    const val PHASE_FINISH = "finish"

    /** Files of the private inbox older than this were written for an apply that never came. */
    private const val STALE_INBOX_MILLIS = 60L * 60 * 1000

    /** The inbox `adb push` writes to (T13), or null without external storage. zh-CN: `adb push` 写入的 inbox (T13), 没有外部存储时为 null. */
    @JvmStatic
    fun inbox(context: Context): File? = context.getExternalFilesDir(null)?.let { File(it, CompanionUnattendedContract.INBOX) }

    /**
     * The inbox `content write` writes to through the provider (P6.1: the shell of Android 11 cannot reach
     * `Android/data`), in the private storage of AutoJs6.
     * zh-CN: `content write` 经 provider 写入的 inbox (P6.1: Android 11 的 shell 无法访问 `Android/data`), 位于 AutoJs6 的私有存储中.
     */
    @JvmStatic
    fun privateInbox(context: Context): File = File(context.noBackupFilesDir, CompanionUnattendedContract.INBOX)

    /**
     * Opens the file [name] of the private inbox for a write through the provider (`content write`): the bytes go to
     * a partial file ([CompanionUnattendedContract.partialName]) that becomes [name] only when the writer closes it,
     * and is deleted when the writer fails or dies; null when the inbox cannot be made.
     * zh-CN: 为经 provider 的写入 (`content write`) 打开私有 inbox 中的文件 [name]: 字节先写入临时文件, 写入方关闭后才改名为 [name],
     * 写入方出错或进程结束时删除; inbox 无法创建时为 null.
     */
    @JvmStatic
    fun openInboxWrite(context: Context, name: String): ParcelFileDescriptor? {
        val directory = privateInbox(context)
        if (!directory.isDirectory && !directory.mkdirs()) return null
        val partial = File(directory, CompanionUnattendedContract.partialName(name))
        val target = File(directory, name)
        val mode = ParcelFileDescriptor.MODE_WRITE_ONLY or ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE
        return ParcelFileDescriptor.open(partial, mode, Handler(Looper.getMainLooper())) { failure ->
            if (failure == null && partial.renameTo(target)) return@open
            partial.delete()
            Log.w(TAG, "Inbox write of $name not completed${failure?.let { " (${it.javaClass.simpleName})" } ?: ""}")
        }
    }

    /** The complete files of both inboxes (P6.5: a client waits for its file here before `apply`). */
    private fun inboxFiles(app: Application, external: File?): List<Map<String, Any?>> =
        listOf(privateInbox(app) to "write", external to "push").flatMap { (directory, route) ->
            directory?.listFiles().orEmpty().filter { it.isFile && CompanionUnattendedContract.isFileName(it.name) }.sortedBy { it.name }
                .map { linkedMapOf("name" to it.name, "size" to it.length(), "route" to route) }
        }

    /**
     * The file [name] of an inbox: the private one first (`content write`), then the one of `adb push`; null when neither
     * has it.
     * zh-CN: inbox 中的文件 [name]: 先找私有 inbox (`content write`), 再找 `adb push` 的 inbox; 都没有时为 null.
     */
    private fun inboxFile(context: Context, name: String): File? =
        File(privateInbox(context), name).takeIf { it.isFile } ?: inbox(context)?.let { File(it, name) }?.takeIf { it.isFile }

    /** Deletes the files of the private inbox nobody applied (older than an hour), except [keep]. */
    private fun pruneInbox(context: Context, keep: File? = null) {
        val now = System.currentTimeMillis()
        privateInbox(context).listFiles()?.forEach { if (it != keep && now - it.lastModified() > STALE_INBOX_MILLIS) it.delete() }
    }

    private fun tasks(context: Context) = CompanionUnattendedTasks(File(context.filesDir, TASK_DIRECTORY))

    /**
     * Answers [method] for the admitted caller [uid]; [extras] are the raw values of the bundle. Never throws: every
     * failure is an answer with its code (T26).
     * zh-CN: 为已放行的调用方 [uid] 应答 [method]; [extras] 为 Bundle 中的原始值. 从不抛异常: 每种失败都以带结果码的应答返回 (T26).
     */
    @JvmStatic
    fun call(context: Context, uid: Int, method: String, arg: String?, extras: Map<String, Any?>): String {
        val app = context.applicationContext as Application
        val answer = try {
            when (method) {
                CompanionUnattendedContract.METHOD_INFO -> info(app, uid, extras)
                CompanionUnattendedContract.METHOD_APPLY -> apply(app, arg, extras)
                CompanionUnattendedContract.METHOD_STATUS -> status(app, arg, extras)
                CompanionUnattendedContract.METHOD_CANCEL -> cancel(app, arg, extras)
                else -> CompanionUnattendedContract.rejected(Rejection(Code.UNKNOWN_METHOD, "info, apply, status or cancel"))
            }
        } catch (e: Exception) {
            Log.w(TAG, "$method failed: ${e.javaClass.simpleName}")
            CompanionUnattendedContract.rejected(Rejection(Code.INTERNAL_ERROR, e.javaClass.simpleName))
        }
        return CompanionUnattendedContract.json(answer)
    }

    private fun noExtras(extras: Map<String, Any?>, allowed: Set<String> = emptySet()): Rejection? =
        extras.keys.firstOrNull { it !in allowed }?.let { Rejection(Code.BAD_ARGUMENT, "$it: unknown extra") }

    /* info */

    private fun info(app: Application, uid: Int, extras: Map<String, Any?>): Map<String, Any?> {
        noExtras(extras)?.let { return CompanionUnattendedContract.rejected(it) }
        val inbox = inbox(app)?.apply { mkdirs() }
        val live = running
        pruneInbox(app, live?.pack)
        return CompanionUnattendedContract.answer(
            Code.OK,
            "host" to linkedMapOf(
                "packageName" to app.packageName,
                "versionName" to BuildConfig.VERSION_NAME,
                "versionCode" to BuildConfig.VERSION_CODE,
                "sdk" to Build.VERSION.SDK_INT,
            ),
            // Ready only when AutoJs6 created it: on Android 11 and later a directory adb made first stays out of reach
            // of the app (P6.1), so a client calls info before it pushes. zh-CN: 只有由 AutoJs6 创建时才可用: Android 11 起
            // adb 先建的目录应用无法访问 (P6.1), 因此客户端先调用 info 再推送.
            "inbox" to inbox?.absolutePath,
            "inboxReady" to (inbox?.isDirectory == true),
            "inboxUri" to "content://${app.packageName}${CompanionUnattendedContract.AUTHORITY_SUFFIX}/${CompanionUnattendedContract.INBOX_SEGMENT}/",
            // A file written with content write shows here once complete (adb exec-in returns earlier, P6.5).
            // zh-CN: content write 写入的文件完成后才出现在这里 (adb exec-in 会更早返回, P6.5).
            "inboxFiles" to inboxFiles(app, inbox),
            "caller" to linkedMapOf("uid" to uid),
            "task" to live?.let { linkedMapOf("id" to it.id, "state" to TaskState.RUNNING.id, "phase" to it.phase) },
            // What this host adds to contract 1 (T44), e.g. the plugins extra of apply (Q38 B).
            // zh-CN: 本宿主在契约 1 之上新增的能力 (T44), 例如 apply 的 plugins extra (Q38 B).
            "features" to CompanionUnattendedContract.FEATURES,
        )
    }

    /* apply */

    private fun apply(app: Application, arg: String?, extras: Map<String, Any?>): Map<String, Any?> {
        val request = when (val parsed = CompanionUnattendedContract.parseApply(arg, extras)) {
            is Parsed.Rejected -> return CompanionUnattendedContract.rejected(parsed.rejection)
            is Parsed.Request -> parsed.request
        }
        // The password file goes first: whatever happens next, it does not stay on the device (T15, R4).
        // zh-CN: 先处理口令文件: 无论之后结果如何, 它都不会留在设备上 (T15, R4).
        val password = request.passwordFile?.let { name ->
            when (val read = readPassword(inboxFile(app, name))) {
                is PasswordRead.Failed -> return CompanionUnattendedContract.rejected(read.rejection, "passwordFileDeleted" to read.deleted)
                is PasswordRead.Read -> read
            }
        }
        var token: String? = password?.let { SettingsPasswords.remember(it.password) }
        try {
            synchronized(lock) {
                running?.let { return CompanionUnattendedContract.rejected(Rejection(Code.BUSY, "another task runs"), "taskId" to it.id) }
                val pack = inboxFile(app, request.pack) ?: return CompanionUnattendedContract.rejected(Rejection(Code.NOT_FOUND, "arg: no such file in the inbox"))
                val manifest = try {
                    CompanionPackReader({ FileInputStream(pack) }).manifest()
                } catch (e: CompanionPackException) {
                    return CompanionUnattendedContract.rejected(Rejection(Code.INVALID_PACK, e.reason.name))
                }
                val id = UUID.randomUUID().toString()
                val now = System.currentTimeMillis()
                val record = Record(id, TaskState.RUNNING, PHASE_VERIFY, now, now, request.toJson())
                tasks(app).save(record)
                val cancelled = AtomicBoolean(false)
                val passwordToken = token
                token = null
                lateinit var live: Running
                val job = scope.launch(start = CoroutineStart.LAZY) {
                    try {
                        run(app, live, record, pack, manifest, request, passwordToken)
                    } finally {
                        SettingsPasswords.forget(passwordToken)
                        synchronized(lock) { if (running === live) running = null }
                    }
                }
                live = Running(id, job, cancelled, pack)
                running = live
                job.start()
                Log.i(TAG, "Task $id started")
                return CompanionUnattendedContract.answer(
                    Code.STARTED,
                    "taskId" to id,
                    "passwordFileDeleted" to password?.deleted,
                )
            }
        } finally {
            SettingsPasswords.forget(token)
        }
    }

    private sealed class PasswordRead {
        class Read(val password: SettingsPassword, val deleted: Boolean) : PasswordRead()
        class Failed(val rejection: Rejection, val deleted: Boolean) : PasswordRead()
    }

    /**
     * Reads the password file and deletes it at once (T15): its text without a final line break, as UTF-8; the bytes
     * are cleared after use. The password is never logged or answered (R4).
     * zh-CN: 读取口令文件并立即删除 (T15): 按 UTF-8 读取, 去掉末尾的换行; 用后清除字节. 口令从不记录也不应答 (R4).
     */
    private fun readPassword(file: File?): PasswordRead {
        if (file == null || !file.isFile) return PasswordRead.Failed(Rejection(Code.PASSWORD_FILE_MISSING, "passwordFile: no such file in the inbox"), false)
        val bytes = try {
            if (file.length() > MAX_PASSWORD_BYTES) null else file.readBytes()
        } catch (_: Exception) {
            null
        }
        val deleted = file.delete() || !file.exists()
        if (bytes == null) return PasswordRead.Failed(Rejection(Code.BAD_ARGUMENT, "passwordFile: unreadable or too large"), deleted)
        try {
            var end = bytes.size
            while (end > 0 && (bytes[end - 1] == '\n'.code.toByte() || bytes[end - 1] == '\r'.code.toByte())) end--
            if (end == 0) return PasswordRead.Failed(Rejection(Code.PASSWORD_EMPTY, "passwordFile: empty"), deleted)
            val chars = Charsets.UTF_8.decode(java.nio.ByteBuffer.wrap(bytes, 0, end))
            val password = try {
                SettingsPassword.of(chars)
            } finally {
                java.util.Arrays.fill(chars.array(), 0.toChar())
            } ?: return PasswordRead.Failed(Rejection(Code.PASSWORD_EMPTY, "passwordFile: empty"), deleted)
            return PasswordRead.Read(password, deleted)
        } finally {
            java.util.Arrays.fill(bytes, 0)
        }
    }

    /* The task. zh-CN: 任务. */

    private suspend fun run(app: Application, live: Running, first: Record, pack: File, manifest: CompanionPackManifest, request: ApplyRequest, passwordToken: String?) {
        val store = tasks(app)
        var record = first
        fun save(change: (Record) -> Record) {
            record = change(record).copy(updatedAt = System.currentTimeMillis())
            live.phase = record.phase
            runCatching { store.save(record) }.onFailure { Log.w(TAG, "Task ${record.id}: record not written (${it.javaClass.simpleName})") }
        }
        fun end(state: TaskState, code: Code?, detail: String?, result: Map<String, Any?>? = null) {
            save { it.copy(state = state, phase = PHASE_FINISH, code = code, detail = detail, result = result) }
            Log.i(TAG, "Task ${record.id} ${state.id}${code?.let { " ($it)" } ?: ""}")
        }

        val settingsCopy = manifest.settings?.takeIf { Section.SETTINGS in request.sections }?.let {
            File(File(app.cacheDir, CACHE_DIRECTORY).apply { mkdirs() }, "${record.id}-settings.zip")
        }
        try {
            // 1. The whole pack (T3): sizes, CRCs and the digests of the settings archive and the files.
            val verified = try {
                CompanionPackReader({ FileInputStream(pack) }).verify(settingsCopy, hashPackages = false, progress = object : CompanionPackProgress {
                    override fun isCancelled(): Boolean = live.cancelled.get()
                })
            } catch (e: CompanionPackException) {
                if (e.reason == CompanionPackException.Reason.CANCELLED) return end(TaskState.CANCELLED, Code.CANCELLED, PHASE_VERIFY)
                return end(TaskState.FAILED, Code.INVALID_PACK, e.reason.name)
            }
            if (live.cancelled.get()) return end(TaskState.CANCELLED, Code.CANCELLED, PHASE_VERIFY)

            // 2. The plan, offline and without installing (T33).
            save { it.copy(phase = PHASE_PLAN) }
            val filePolicy = request.filePolicy ?: manifest.files?.policyHint ?: CompanionPackManifest.FilePolicy.SKIP
            val workingDirectory = File(WorkingDirectoryUtils.path)
            val plan = plan(app, verified.manifest, request, filePolicy, workingDirectory)
            if (live.cancelled.get()) return end(TaskState.CANCELLED, Code.CANCELLED, PHASE_PLAN)

            // 3. The password, before anything changes (T15, D9).
            save { it.copy(phase = PHASE_PREPARE) }
            val archive = verified.settingsArchive?.takeIf { plan.settings.action == SettingsStep.Action.IMPORT }
            val use = if (archive == null) {
                if (passwordToken != null) PasswordUse.UNUSED else PasswordUse.NONE
            } else {
                checkPassword(app, archive, request.pack, passwordToken) ?: return end(TaskState.FAILED, Code.PASSWORD_WRONG, "the password opens no sealed part")
            }
            if (live.cancelled.get()) return end(TaskState.CANCELLED, Code.CANCELLED, PHASE_PREPARE)

            // 4. The engine (T8): permissions, plugins, settings, files.
            val steps = CompanionUnattendedSteps(
                app, pack, verified.manifest, workingDirectory, filePolicy,
                archive?.let { CompanionUnattendedSteps.Settings(it, request.pack, request.categories, passwordToken.takeIf { use == PasswordUse.USED }, use, request.plugins) },
                live.cancelled,
            )
            var phases = emptyMap<String, Any?>()
            val result = CompanionApplyEngine(steps).run(plan) { p ->
                val key = p.section.name.lowercase()
                val previous = phases[key]
                phases = phases + (key to linkedMapOf("phase" to p.phase.name, "done" to p.done, "total" to p.total))
                if ((previous as? Map<*, *>)?.get("phase") != p.phase.name) save { it.copy(phase = key, progress = phases) }
            }

            // 5. The first welcome is done: the device was set up from the pack (P6.3).
            val welcome = runCatching { MiscStateKeys.SETUP_WIZARD_WELCOME_DONE.set(true) }.isSuccess
            val details = steps.settingsDetails ?: archive?.let { CompanionUnattendedReport.SettingsDetails(emptyList(), emptyList(), password = use) }
            val report = CompanionUnattendedReport.of(result, steps.notInstalled, details, welcome)
            end(if (result.cancelled) TaskState.CANCELLED else TaskState.DONE, if (result.cancelled) Code.CANCELLED else Code.OK, null, report)
        } catch (e: CancellationException) {
            end(TaskState.FAILED, Code.INTERRUPTED, record.phase)
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Task ${record.id} failed in ${record.phase}: ${e.javaClass.simpleName}")
            end(TaskState.FAILED, Code.INTERNAL_ERROR, "${record.phase}: ${e.javaClass.simpleName}")
        } finally {
            settingsCopy?.delete()
            // The pack was pushed for this apply: it does not stay in the inbox (a client pushes it again to retry).
            // zh-CN: 伴生包是为本次应用推送的, 不留在 inbox 中 (客户端重试时再次推送).
            pack.delete()
        }
    }

    /**
     * The password use for [archive]: [PasswordUse.NONE] without a password, [PasswordUse.UNUSED] when nothing needs
     * one, [PasswordUse.USED] when it opens the sealed parts that need it, null when it opens none of them (one
     * file decides: the archive has one password for all of them).
     * zh-CN: [archive] 的口令使用情况: 没有口令为 [PasswordUse.NONE], 没有需要口令的部分为 [PasswordUse.UNUSED], 能打开需要口令的加密部分为
     * [PasswordUse.USED], 打不开为 null (由一个文件判定: 归档的全部加密部分共用一个口令).
     */
    private fun checkPassword(app: Application, archive: File, fileName: String, token: String?): PasswordUse? {
        val password = SettingsPasswords.find(token) ?: return PasswordUse.NONE
        val state = SettingsWizardState(SettingsWizardState.Kind.IMPORT, SettingsWizardState.Step.PICK_CATEGORIES, archive = archive.path, fileName = fileName)
        val inspection = SettingsImporter.inspect(app, state)
        val category = inspection.password.firstOrNull()
        val plugin = inspection.passwordPlugins.firstOrNull()
        if (category == null && plugin == null) return PasswordUse.UNUSED
        val opens = if (category != null) SettingsImporter.checkPassword(app, state, category, password) else SettingsImporter.checkPluginPassword(app, state, plugin!!, password)
        return if (opens) PasswordUse.USED else null
    }

    /** The plan of [manifest] on this device: offline (no index) and installing nothing itself (T33). */
    private fun plan(app: Application, manifest: CompanionPackManifest, request: ApplyRequest, filePolicy: CompanionPackManifest.FilePolicy, workingDirectory: File): CompanionPlan {
        val rows = CompanionExportSources.permissionRows(app)
        val device = CompanionPackPlanner.Device(
            sdk = Build.VERSION.SDK_INT,
            abis = Build.SUPPORTED_ABIS.orEmpty().filter(CompanionPack::isAbi).distinct(),
            hostPackageName = app.packageName,
            hostVersionCode = BuildConfig.VERSION_CODE.toLong(),
            permissionIds = rows.filter { it.visible }.map { it.id }.toSet(),
        )
        val installed = manifest.plugins.mapNotNull { CompanionApplyFacts.installedOf(app, it.packageName) }.associateBy { it.packageName }
        val choices = CompanionPackPlanner.Choices(
            useLatest = false,
            filePolicy = filePolicy,
            settings = Section.SETTINGS in request.sections,
            permissions = Section.PERMISSIONS in request.sections,
            files = Section.FILES in request.sections,
        )
        return CompanionPackPlanner.plan(
            manifest, device, installed, CompanionPackPlanner.InstallCapability(false), index = null, choices = choices,
            existing = existing(workingDirectory, manifest.files?.entries.orEmpty()), retired = CompanionRetiredPackages.REPLACEMENTS,
        )
    }

    /** What the paths of [entries] and their directories are now (as the apply wizard reads them). */
    private fun existing(root: File, entries: List<CompanionPackManifest.FileEntry>): Map<String, CompanionPackPlanner.PathKind> {
        val result = HashMap<String, CompanionPackPlanner.PathKind>()
        entries.forEach { entry ->
            val segments = entry.path.split('/')
            for (i in 1..segments.size) {
                val path = segments.take(i).joinToString("/")
                if (path in result) continue
                val file = File(root, path)
                when {
                    file.isFile -> result[path] = CompanionPackPlanner.PathKind.FILE
                    file.isDirectory -> result[path] = CompanionPackPlanner.PathKind.DIRECTORY
                    else -> break
                }
            }
        }
        return result
    }

    /* status */

    private fun status(app: Application, arg: String?, extras: Map<String, Any?>): Map<String, Any?> {
        noExtras(extras, setOf(CompanionUnattendedContract.EXTRA_WAIT))?.let { return CompanionUnattendedContract.rejected(it) }
        val wait = CompanionUnattendedContract.parseWait(extras[CompanionUnattendedContract.EXTRA_WAIT])
            ?: return CompanionUnattendedContract.rejected(Rejection(Code.BAD_ARGUMENT, "${CompanionUnattendedContract.EXTRA_WAIT}: milliseconds"))
        if (arg != null && !CompanionUnattendedContract.isTaskId(arg)) return CompanionUnattendedContract.rejected(Rejection(Code.BAD_ARGUMENT, "arg: not a task id"))
        val store = tasks(app)
        val id = arg ?: store.latest()?.id ?: return CompanionUnattendedContract.rejected(Rejection(Code.NO_TASK, "no task yet"))
        val live = running?.takeIf { it.id == id }
        if (live != null && wait > 0) {
            // Long polling: the call holds the provider, which keeps AutoJs6 in the foreground meanwhile.
            // zh-CN: 长轮询: 调用期间 provider 被持有, AutoJs6 因此保持前台优先级.
            runBlocking { withTimeoutOrNull(wait) { live.job.join() } }
        }
        val record = store.load(id) ?: return CompanionUnattendedContract.rejected(Rejection(Code.NO_TASK, "no task of that id"))
        val current = if (record.state == TaskState.RUNNING && running?.id != record.id) store.interrupted(record, System.currentTimeMillis()) else record
        return CompanionUnattendedContract.answer(Code.OK, "task" to current.toJson())
    }

    /* cancel */

    private fun cancel(app: Application, arg: String?, extras: Map<String, Any?>): Map<String, Any?> {
        noExtras(extras)?.let { return CompanionUnattendedContract.rejected(it) }
        if (arg == null || !CompanionUnattendedContract.isTaskId(arg)) return CompanionUnattendedContract.rejected(Rejection(Code.BAD_ARGUMENT, "arg: the task id"))
        val live = running?.takeIf { it.id == arg }
        if (live != null) {
            live.cancelled.set(true)
            return CompanionUnattendedContract.answer(Code.OK, "taskId" to arg, "cancelRequested" to true, "state" to TaskState.RUNNING.id)
        }
        val record = tasks(app).load(arg) ?: return CompanionUnattendedContract.rejected(Rejection(Code.NO_TASK, "no task of that id"))
        return CompanionUnattendedContract.answer(Code.OK, "taskId" to arg, "cancelRequested" to false, "state" to record.state.id)
    }
}
