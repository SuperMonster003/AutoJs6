package org.autojs.autojs.ui.companion.apply

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.autojs.autojs.core.companion.CompanionApplyResult
import org.autojs.autojs.core.companion.CompanionFileSelection
import org.autojs.autojs.core.companion.CompanionPackManifest
import org.autojs.autojs.core.companion.CompanionPackProgress
import org.autojs.autojs.core.companion.CompanionPermissionCollector
import org.autojs.autojs.core.companion.PluginAction
import org.autojs.autojs.core.companion.SettingsStep
import org.autojs.autojs.core.pref.SettingCategory
import org.autojs.autojs.core.pref.SettingsJson
import org.autojs.autojs.core.pref.archive.AndroidSettingsKeys
import org.autojs.autojs.core.pref.archive.SettingsArchive
import org.autojs.autojs.core.pref.archive.SettingsArchiveReader
import org.autojs.autojs.core.pref.archive.SettingsPassword
import org.autojs.autojs.core.pref.archive.SettingsSnapshotCodec
import org.autojs.autojs.storage.history.TrashRepository
import org.autojs.autojs.ui.companion.apply.CompanionApplyFlowModel.State
import org.autojs.autojs.ui.companion.apply.CompanionPackApplyModel.Check
import org.autojs.autojs.ui.companion.apply.CompanionPackApplyModel.Page
import org.autojs.autojs.ui.companion.export.CompanionExportFacts
import org.autojs.autojs.ui.companion.export.CompanionExportSources
import org.autojs.autojs.ui.companion.export.CompanionPackExportFragment
import org.autojs.autojs.ui.companion.export.CompanionPackExportState
import org.autojs.autojs.ui.companion.export.CompanionPackExportWizard
import org.autojs.autojs.ui.companion.export.CompanionPackExporter
import org.autojs.autojs.ui.settings.transfer.SettingsImporter
import org.autojs.autojs.ui.settings.transfer.SettingsPasswords
import org.autojs.autojs.ui.settings.transfer.SettingsTransferOutcome
import org.autojs.autojs.ui.settings.transfer.SettingsWizardState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * The device side of `tools/companion/device_pack_check.py` (docs/companion/ROADMAP.md P5.1). Both tests skip unless
 * the script passes their arguments, so a run of the whole test APK is not affected.
 *
 * - [exportSample]: a pack of the plugins named by the script (embedded and manifest-only), every settings category but
 *   the data ones and "other" with the plugin settings named by the script (sealed parts use the device slot only: no
 *   password ever reaches the test), the permissions the export preselects and a project folder in the working
 *   directory, written by the exporter of the wizard to the path the script gives; the folder is removed afterwards.
 * - [applyWithoutSystemConfirmations]: the page "Apply companion pack" opens that pack and is driven through its view
 *   models the way its buttons do (continue, every category and plugin ticked with `companion_settings=all`, file
 *   policy, confirm, apply). The plugins are on the device already
 *   (installed by adb), so the plan installs nothing and asks for no system confirmation; the settings are imported and
 *   the files written. The settings after the import are compared with the archive of the pack by digests (plain
 *   categories per key, sealed categories whole, plugin documents per JSON leaf apart from `exportedAt`).
 *
 * Each test writes one JSON file of counts, names and digests into `files/companion-p5/` of the host, read by the script
 * with run-as; no value of a setting, token or password is ever written (R4).
 *
 * zh-CN: `tools/companion/device_pack_check.py` 的设备端 (ROADMAP P5.1). 两个测试都只在脚本传入参数时运行, 整包运行测试 APK 时跳过.
 * [exportSample] 由导出向导的导出器写出样本包 (脚本指定的内嵌与仅清单插件, 除数据分类与 "other" 外的全部分类及脚本指定的插件设置, 加密部分只用
 * 设备槽, 测试从不接触口令; 导出预选的权限; 工作目录里的项目文件夹, 导出后删除). [applyWithoutSystemConfirmations] 打开该伴生包并按按钮的方式
 * 经视图模型驱动 "应用伴生包" (继续, 同名策略, 确认, 应用): 插件已由 adb 装好, 计划不安装任何插件也不需要系统确认; 导入设置并写入文件, 导入后的
 * 设置与包内归档按摘要比较. 每个测试在宿主 `files/companion-p5/` 写一个只含计数, 名称与摘要的 JSON, 不含设置值, 令牌与口令 (R4).
 */
@RunWith(AndroidJUnit4::class)
class CompanionPackDeviceTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val args get() = InstrumentationRegistry.getArguments()
    private val outDir get() = File(context.filesDir, OUT_DIR).apply { mkdirs() }

    @Test
    fun exportSample() {
        val path = args.getString(ARG_EXPORT)
        assumeTrue("runs only when $ARG_EXPORT is given", path != null)
        val embed = list(ARG_EMBED)
        val manifestOnly = list(ARG_MANIFEST_ONLY)
        val pluginSettings = list(ARG_PLUGIN_SETTINGS)
        val out = JSONObject()
        val facts = CompanionExportFacts(
            CompanionExportSources.installedPlugins(context),
            CompanionExportSources.hostApk(context),
            CompanionExportSources.permissionRows(context),
            CompanionExportSources.accessibilityEnabled(context),
        )
        val notEmbeddable = embed.filterNot { facts.embeddable(it) }
        val notOffered = manifestOnly.filter { facts.plugin(it) == null }
        out.put("notEmbeddable", JSONArray(notEmbeddable)).put("notOffered", JSONArray(notOffered))
        assertTrue("not embeddable: $notEmbeddable, not offered: $notOffered", notEmbeddable.isEmpty() && notOffered.isEmpty())

        val categories = SettingCategory.ALL.map { it.id }.filter { !it.startsWith("data_") && it != "other" }
        val settingsState = SettingsWizardState(SettingsWizardState.Kind.EXPORT, SettingsWizardState.Step.PICK_CATEGORIES, selected = categories, plugins = pluginSettings)
        val archive = File(CompanionPackExportFragment.cacheDir(context), "settings.zip")
        // A password made here for the password slot, kept only in the private directory of the host (R4).
        // zh-CN: 口令槽的口令在此生成, 只保存在宿主私有目录 (R4).
        val password = if (args.getString(ARG_PASSWORD) == "generate") {
            val bytes = ByteArray(18).also(SecureRandom()::nextBytes)
            Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).also { File(outDir, PASSWORD_FILE).writeText(it) }
        } else null
        val part = CompanionPackExportWizard.writeSettingsArchive(context, archive, settingsState, password?.let { SettingsPassword.of(it) })

        val root = CompanionExportSources.workingDirectory()
        out.put("workingDirectory", root.file.path)
        val fixture = File(root.file, FIXTURE)
        fixture.deleteRecursively()
        FIXTURE_FILES.forEach { (name, text) -> File(fixture, name).apply { parentFile?.mkdirs() }.writeText(text) }
        val resolved = CompanionFileSelection.resolve(root, listOf(FIXTURE))
        val permissions = CompanionPermissionCollector.preselect(facts.permissionRows)
        try {
            val state = CompanionPackExportState.fromText(
                JSONObject()
                    .put("step", "write")
                    .put("plugins", JSONArray(embed.map { JSONArray(listOf(it, "embed")) } + manifestOnly.map { JSONArray(listOf(it, "manifest")) }))
                    .put("settings", JSONObject(settingsState.toText()))
                    .put("settingsPart", JSONObject(SettingsJson.stringify(part.toJson())))
                    .put("permissions", JSONArray(permissions))
                    .put("accessibility", facts.accessibility)
                    .put("files", JSONArray(listOf(FIXTURE)))
                    .put("filesCount", resolved.count)
                    .put("filesBytes", resolved.bytes)
                    .put("includeHost", false)
                    .put("name", "P5 device check")
                    .toString(),
            ) ?: error("export state unreadable")
            val created = OffsetDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"))
            val draft = CompanionPackExporter.draft(state, facts, created, CompanionExportSources.device(), resolved)
            val target = File(path!!).apply { parentFile?.mkdirs(); delete() }
            val started = SystemClock.elapsedRealtime()
            val outcome = CompanionPackExporter.write(context, Uri.fromFile(target), draft, facts.estimate(state), CompanionPackProgress.NONE)
            out.put("millis", SystemClock.elapsedRealtime() - started)
            if (outcome !is CompanionPackExporter.Outcome.Written) {
                out.put("failure", (outcome as CompanionPackExporter.Outcome.Failed).failure.name)
                fail("the export failed: ${outcome.failure}")
                return
            }
            val manifest = outcome.manifest
            out.put("bytes", outcome.bytes)
                .put("embedded", manifest.plugins.count { it.apk != null })
                .put("manifestOnly", manifest.plugins.count { it.apk == null })
                .put("plugins", JSONArray(manifest.plugins.map { JSONObject().put("pkg", it.packageName).put("versionCode", it.versionCode).put("embedded", it.apk != null) }))
                .put("categories", part.categories)
                .put("pluginSettings", part.plugins)
                .put("sealed", part.sealed)
                .put("passwordSlot", part.passwordSlot)
                .put("permissions", JSONArray(manifest.permissions?.entries.orEmpty()))
                .put("files", JSONArray(manifest.files?.entries.orEmpty().map { JSONObject().put("path", it.path).put("sha256", it.sha256).put("size", it.sizeBytes) }))
        } finally {
            fixture.deleteRecursively()
            archive.delete()
            File(outDir, "export.json").writeText(out.toString())
        }
    }

    @Test
    fun applyWithoutSystemConfirmations() {
        val path = args.getString(ARG_PACK)
        assumeTrue("runs only when $ARG_PACK is given", path != null)
        val run = args.getString(ARG_RUN) ?: "apply"
        val policy = CompanionPackManifest.FilePolicy.entries.first { it.id == (args.getString(ARG_POLICY) ?: "skip") }
        val out = JSONObject().put("run", run).put("policy", policy.id).put("workingDirectory", CompanionExportSources.workingDirectory().file.path)
        val resultFile = File(outDir, "$run.json").apply { delete() }
        val intent = CompanionPackApplyActivity.intent(context, File(path!!)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val opened = SystemClock.elapsedRealtime()
        val activity = instrumentation.startActivitySync(intent)
        try {
            val provider = onMain { ViewModelProvider(activity as CompanionPackApplyActivity) }
            val model = onMain { provider[CompanionPackApplyModel::class.java] }
            val flow = onMain { provider[CompanionApplyFlowModel::class.java] }
            val overview = waitFor("the integrity check", 180_000) {
                when (val page = model.page.value) {
                    is Page.Failed -> fail("the pack failed: ${page.failure.code}").let { null }
                    is Page.Overview -> page.takeIf { it.check is Check.Passed }
                    else -> null
                }
            }
            out.put("checkMillis", SystemClock.elapsedRealtime() - opened)
            val verified = (overview.check as Check.Passed).verified
            // The password of another device's pack: read once from the private directory and deleted (R4).
            // zh-CN: 其他设备导出的伴生包的口令: 从私有目录读取一次后即删除 (R4).
            val password = args.getString(ARG_PASSWORD_FILE)?.let { name ->
                val file = File(outDir, name)
                val text = file.readText().trim().also { file.delete() }
                SettingsPassword.of(text) ?: fail("unusable password").let { return }
            }
            // The archive copy goes with the page: its digests are taken now. zh-CN: 归档副本随页面删除, 现在取摘要.
            val sourceDigests = verified.settingsArchive?.let { digestsOf(it, password) }
            onMain { flow.start(overview.source, overview.description.name, verified.manifest, verified.settingsArchive, null) }
            val select = waitState<State.Select>(flow, 60_000)
            if (args.getString(ARG_SETTINGS) == "all") {
                // Every category and plugin of the archive, as a person ticking all of them in "Choose categories...":
                // the sealed parts open with the device slot when the pack was made on this device (no password).
                // zh-CN: 勾选归档中的全部分类与插件, 如同用户在 "选择分类..." 中全选; 包在本机导出时加密部分由设备槽打开 (无口令).
                val settings = select.view.settings ?: fail("the settings of the pack are unreadable").let { return }
                val inspection = settings.inspection
                out.put("inspection", JSONObject()
                    .put("password", inspection.password.size).put("passwordPlugins", inspection.passwordPlugins.size)
                    .put("locked", inspection.locked.size).put("lockedPlugins", inspection.lockedPlugins.size))
                val categories = inspection.manifest.categories.map { it.id }
                val plugins = inspection.manifest.plugins.map { it.id }
                val token = password?.let { SettingsPasswords.remember(it) }
                onMain { flow.updateSettings(settings.state.copy(selected = categories, plugins = plugins, password = token ?: settings.state.password)) }
                val ticked = waitFor("every category and plugin ticked", 60_000) {
                    (flow.state.value as? State.Select)?.view?.settings?.takeIf {
                        it.state.selected.size == categories.size && it.state.selectedPlugins.size == plugins.size && (token == null || it.state.password == token)
                    }
                }
                out.put("unlocked", JSONObject()
                    .put("password", ticked.inspection.password.size).put("passwordPlugins", ticked.inspection.passwordPlugins.size)
                    .put("locked", ticked.inspection.locked.size).put("lockedPlugins", ticked.inspection.lockedPlugins.size))
            }
            onMain { flow.update { it.copy(filePolicy = policy) } }
            onMain { flow.toConfirm() }
            val view = waitState<State.Confirm>(flow, 60_000).view
            val plan = view.plan
            out.put("plan", JSONObject()
                .put("plugins", JSONArray(plan.plugins.map { JSONObject().put("pkg", it.packageName).put("action", it.action.name).put("reason", it.reason.name) }))
                .put("installs", plan.installs.size)
                .put("confirmations", plan.systemConfirmations)
                .put("settings", plan.settings.action.name)
                .put("permissions", plan.permissions.preselect.size)
                .put("files", JSONArray(plan.files.map { JSONObject().put("path", it.path).put("action", it.action.name) })))
            val selectedCategories = view.settings?.state?.selected.orEmpty()
            val selectedPlugins = view.settings?.state?.selectedPlugins.orEmpty()
            out.put("selected", JSONObject().put("categories", selectedCategories.size).put("plugins", selectedPlugins.size))
            assertEquals("installs of a plan whose plugins adb installed", 0, plan.installs.size)
            assertEquals("system confirmations", 0, plan.systemConfirmations)
            val undo = args.getString(ARG_UNDO) == "true"
            val beforeDigests = if (undo) currentDigests(selectedCategories, selectedPlugins) else null

            val started = SystemClock.elapsedRealtime()
            onMain { flow.apply() }
            val result = waitState<State.Result>(flow, 600_000).result
            out.put("millis", SystemClock.elapsedRealtime() - started)
            out.put("result", resultJson(result))

            if (sourceDigests != null && plan.settings.action == SettingsStep.Action.IMPORT) {
                out.put("settingsCompare", compare(sourceDigests.only(selectedCategories, selectedPlugins), currentDigests(selectedCategories, selectedPlugins)))
            }
            if (beforeDigests != null) {
                // "Undo last import" as the settings page offers it after an import (T9). zh-CN: 设置页在导入后提供的 "撤销上次导入" (T9).
                val last = SettingsImporter.lastOperation(context)
                out.put("undoOffered", last != null && result.settingsUndoable)
                if (last != null) {
                    val undone = runBlocking { withContext(Dispatchers.Main) { SettingsImporter.undo(context) } }
                    out.put("undo", JSONObject().put("categories", undone.categories).put("written", undone.written).put("changed", undone.changed)
                        .put("plugins", JSONArray(undone.plugins.map { JSONObject().put("pkg", it.packageName).put("written", it.written).put("failure", it.failure ?: JSONObject.NULL).put("notUndone", it.notUndone) }))
                        .put("compareWithBefore", compare(beforeDigests, currentDigests(selectedCategories, selectedPlugins))))
                }
            }
            assertTrue("the run was not cancelled", !result.cancelled)
        } finally {
            resultFile.writeText(out.toString())
            onMain {
                (ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED) +
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.PAUSED) +
                    ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.STOPPED) + listOf(activity))
                    .filterIsInstance<CompanionPackApplyActivity>().filterNot(Activity::isFinishing).forEach { it.finishAndRemoveTask() }
            }
        }
    }

    private fun resultJson(r: CompanionApplyResult): JSONObject {
        val trash = TrashRepository(context)
        val outcome = r.settings.report as? SettingsTransferOutcome
        return JSONObject()
            .put("cancelled", r.cancelled).put("clean", r.clean).put("retryable", r.retryable)
            .put("plugins", JSONArray(r.plugins.map {
                JSONObject().put("pkg", it.step.packageName).put("outcome", it.outcome.name).put("ready", it.ready ?: JSONObject.NULL).put("enabled", it.enabled ?: JSONObject.NULL)
            }))
            .put("updates", JSONArray(r.updates.map { it.step.packageName }))
            .put("permissions", JSONObject().put("state", r.permissions.state.name).put("missing", JSONArray(r.permissions.missing.map { it.id }))
                .put("accessibility", r.permissions.accessibility.name))
            .put("settings", JSONObject().put("state", r.settings.state.name)
                .put("categories", outcome?.categories ?: JSONObject.NULL).put("written", outcome?.written ?: JSONObject.NULL)
                .put("changed", outcome?.changed ?: JSONObject.NULL).put("failedEffects", outcome?.failedEffects?.size ?: JSONObject.NULL)
                .put("restartNeeded", outcome?.restartNeeded ?: JSONObject.NULL).put("undoable", r.settingsUndoable)
                .put("credentialsLocked", outcome?.credentialsLocked ?: JSONObject.NULL)
                .put("skips", JSONObject(outcome?.skips.orEmpty().mapKeys { it.key.name }))
                .put("plugins", JSONArray(outcome?.plugins.orEmpty().map {
                    JSONObject().put("pkg", it.packageName).put("written", it.written).put("skipped", it.skipped).put("failure", it.failure ?: JSONObject.NULL)
                })))
            .put("files", JSONArray(r.files.map { f ->
                val item = f.trashId?.let { trash.findTrashItem(it) }
                JSONObject().put("path", f.path).put("outcome", f.outcome.name).put("failure", f.failure?.name ?: JSONObject.NULL)
                    .put("trashed", f.trashId != null)
                    .put("trashDigest", item?.let { trash.blobFileOf(it) }?.takeIf(File::isFile)?.let { sha256(it.readBytes()) } ?: JSONObject.NULL)
            }))
    }

    /* Settings digests: names leave the device, values never do (R4). zh-CN: 设置摘要: 离开设备的只有名称, 不含值 (R4). */

    private class Digests(
        val plain: Map<String, Map<String, String>>,
        val sealed: Map<String, String>,
        val plugins: Map<String, Map<String, String>>,
        val locked: List<String>,
    ) {
        fun only(categories: Collection<String>, plugins: Collection<String>) =
            Digests(plain.filterKeys { it in categories }, sealed.filterKeys { it in categories }, this.plugins.filterKeys { it in plugins }, locked)
    }

    /** The digests of the settings of this device now: a fresh export of [categories] and [plugins]. zh-CN: 本机当前设置的摘要. */
    private fun currentDigests(categories: List<String>, plugins: List<String>): Digests {
        val now = File(context.cacheDir, "companion-p5-now.zip")
        try {
            val state = SettingsWizardState(SettingsWizardState.Kind.EXPORT, SettingsWizardState.Step.PICK_CATEGORIES, selected = categories, plugins = plugins)
            CompanionPackExportWizard.writeSettingsArchive(context, now, state, null)
            return digestsOf(now)
        } finally {
            now.delete()
        }
    }

    private fun digestsOf(file: File, password: SettingsPassword? = null): Digests {
        val reader = SettingsArchiveReader({ FileInputStream(file) }, SettingsArchive.MAX_BYTES, AndroidSettingsKeys.device(context), password)
        val manifest = reader.manifest()
        val plain = LinkedHashMap<String, Map<String, String>>()
        val sealed = LinkedHashMap<String, String>()
        val plugins = LinkedHashMap<String, Map<String, String>>()
        val locked = ArrayList<String>()
        for (entry in manifest.categories) {
            if (reader.isLocked(entry.id)) {
                locked += entry.id
                continue
            }
            val category = reader.category(entry.id).category
            if (entry.sensitive) {
                sealed[entry.id] = sha256(SettingsSnapshotCodec.categoryText(category).toByteArray())
            } else {
                plain[entry.id] = category.stores.flatMap { (store, values) ->
                    values.map { (key, value) -> "$store:$key" to sha256(SettingsJson.stringify(SettingsSnapshotCodec.encodeValue(value)).toByteArray()) }
                }.toMap()
            }
        }
        for (entry in manifest.plugins) {
            if (reader.isPluginLocked(entry.id)) {
                locked += entry.id
                continue
            }
            plugins[entry.id] = leaves(reader.plugin(entry.id))
        }
        return Digests(plain, sealed, plugins, locked)
    }

    private fun compare(before: Digests, after: Digests): JSONObject {
        var total = 0
        var same = 0
        val differing = ArrayList<String>()
        for ((id, keys) in before.plain) {
            val other = after.plain[id].orEmpty()
            for ((key, digest) in keys) {
                total++
                if (other[key] == digest) same++ else differing += "$id/$key"
            }
            other.keys.filterNot { it in keys }.forEach { total++; differing += "$id/$it (only after)" }
        }
        val sealedSame = before.sealed.count { (id, digest) -> after.sealed[id] == digest }
        val plugins = JSONArray(before.plugins.map { (id, leaves) ->
            val other = after.plugins[id].orEmpty()
            val all = (leaves.keys + other.keys).filterNot { it == "/exportedAt" }.toSet()
            val changed = all.filter { leaves[it] != other[it] }
            JSONObject().put("pkg", id).put("leaves", all.size).put("same", all.size - changed.size).put("differ", JSONArray(changed.take(20)))
        })
        return JSONObject()
            .put("categories", before.plain.size).put("values", total).put("valuesSame", same).put("differ", JSONArray(differing.take(20)))
            .put("sealed", before.sealed.size).put("sealedSame", sealedSame).put("sealedIds", JSONArray(before.sealed.keys))
            .put("plugins", plugins).put("lockedBefore", before.locked.size).put("lockedAfter", after.locked.size)
    }

    /** The digest of each leaf of a JSON document by its path. zh-CN: JSON 文档每个叶子按路径的摘要. */
    private fun leaves(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        fun walk(value: Any?, path: String) {
            when (value) {
                is JSONObject -> if (value.length() == 0) out[path] = sha256("{}".toByteArray()) else value.keys().forEach { walk(value.opt(it), "$path/$it") }
                is JSONArray -> if (value.length() == 0) out[path] = sha256("[]".toByteArray()) else (0 until value.length()).forEach { walk(value.opt(it), "$path/$it") }
                else -> out[path] = sha256(value.toString().toByteArray())
            }
        }
        walk(runCatching { JSONTokener(text).nextValue() }.getOrDefault(text), "")
        return out
    }

    private fun list(name: String): List<String> = args.getString(name).orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)

    private fun <T> onMain(block: () -> T): T {
        var value: Result<T>? = null
        instrumentation.runOnMainSync { value = runCatching(block) }
        return value!!.getOrThrow()
    }

    private inline fun <reified S : State> waitState(flow: CompanionApplyFlowModel, timeoutMillis: Long): S = waitFor("state ${S::class.simpleName}", timeoutMillis) {
        when (val state = flow.state.value) {
            is State.Failed -> fail("the flow failed: ${state.message}").let { null }
            is S -> state
            else -> null
        }
    }

    private fun <T : Any> waitFor(what: String, timeoutMillis: Long, probe: () -> T?): T {
        val end = SystemClock.elapsedRealtime() + timeoutMillis
        while (SystemClock.elapsedRealtime() < end) {
            probe()?.let { return it }
            SystemClock.sleep(250)
        }
        fail("timed out waiting for $what")
        error("unreachable")
    }

    private companion object {
        const val OUT_DIR = "companion-p5"
        const val ARG_EXPORT = "companion_export"
        const val ARG_EMBED = "companion_embed"
        const val ARG_MANIFEST_ONLY = "companion_manifest_only"
        const val ARG_PLUGIN_SETTINGS = "companion_plugin_settings"
        const val ARG_PACK = "companion_pack"
        const val ARG_POLICY = "companion_policy"
        const val ARG_RUN = "companion_run"
        const val ARG_SETTINGS = "companion_settings"
        const val ARG_PASSWORD = "companion_password"
        const val ARG_PASSWORD_FILE = "companion_password_file"
        const val ARG_UNDO = "companion_undo"
        const val PASSWORD_FILE = "password.txt"
        const val FIXTURE = "p5-fixture"
        val FIXTURE_FILES = linkedMapOf(
            "main.js" to "console.log(\"p5 main\");\n",
            "project.json" to "{\"name\": \"p5-fixture\", \"main\": \"main.js\"}\n",
            "lib/util.js" to "module.exports = { twice: function (x) { return x * 2; } };\n",
            "res/notes.txt" to "p5 fixture notes\n",
        )

        fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}
