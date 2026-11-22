package org.autojs.autojs.ui.explorer

import org.autojs.autojs.core.plugin.explorer.ExplorerActionArgumentException
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason
import org.autojs.autojs.core.plugin.explorer.ExplorerActionStateException
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenRemoteFailure
import org.autojs.autojs.core.plugin.explorer.checkExplorerAction
import org.autojs.autojs.core.plugin.explorer.explorerActionError
import org.autojs.autojs.core.plugin.explorer.explorerActionFailureReason
import org.autojs.autojs.core.plugin.explorer.explorerArchiveFailureReason
import org.autojs.autojs.core.plugin.explorer.requireExplorerAction
import org.autojs.autojs.ui.explorer.ExplorerActionFailureText.ArchiveOperation
import org.autojs.autojs6.R
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale

/**
 * 3-Tally Sheet Q254 (a): the toast of a plugin action that cannot start in the file manager is a sentence in the interface
 * language. Every failure reason (and an unclassified failure) has its own string in the 11 values directories of the app
 * flavor, with the same placeholders as the default resource (the plugin name `%1$s` where the remedy concerns the plugin),
 * no English left in other languages and short enough for the two lines of a toast; the exceptions keep their types and
 * English messages. 3-Tally Sheet Q286 (a) extends this to the operations in an archive session an action opened (with a
 * general text for each operation and none of the plugin's own text).
 *
 * zh-CN: 3-Tally Sheet Q254 (a): 文件管理器中插件动作无法启动时的提示使用界面语言. 每种失败原因 (以及未归类的失败) 在 app 风味的
 * 11 个 values 目录中都有自己的字符串, 占位符与默认资源相同 (处理办法与插件有关时以 `%1$s` 带插件名), 其他语言没有遗留英文, 长度不超过 toast 的两行;
 * 异常的类型与英文 message 保持不变. 3-Tally Sheet Q286 (a) 把它扩展到动作打开的压缩包会话中的操作 (每种操作有通用文字, 不显示插件自己的文字).
 */
class ExplorerActionFailureTextTest {

    private val res = File("src/app/res")

    @Test
    fun everyReasonHasItsOwnText() {
        val reasons: List<ExplorerActionFailureReason?> = ExplorerActionFailureReason.entries + null
        val ids = reasons.map(ExplorerActionFailureText::stringRes)
        assertEquals(ids.toString(), reasons.size, ids.toSet().size)
        assertEquals(R.string.error_explorer_action_launch_failed, ExplorerActionFailureText.stringRes(null))
        val archiveTexts = ArchiveOperation.entries.map { ExplorerActionFailureText.archiveStringRes(null, it) } +
                R.string.error_explorer_action_archive_reload_failed
        val all = ids + archiveTexts
        assertEquals(all.toString(), all.size, all.toSet().size)
        assertEquals(NAMES.sorted(), all.map(::nameOf).sorted())
    }

    @Test
    fun archiveOperationsUseTheirReasonsOrGeneralTexts() {
        // 3-Tally Sheet Q286 (a). zh-CN: 压缩包会话中的操作失败使用原因的文字, 没有可用原因时使用该操作的通用文字.
        val reasons = ExplorerActionFailureText.ARCHIVE_OPERATION_REASONS
        val archiveReasons = ExplorerActionFailureReason.entries.filter { it.name.startsWith("ARCHIVE_") } - ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED
        assertTrue(reasons.containsAll(archiveReasons))
        assertTrue(ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED !in reasons)
        (ExplorerActionFailureReason.entries + null).forEach { reason ->
            ArchiveOperation.entries.forEach { operation ->
                val expected = if (reason != null && reason in reasons) {
                    ExplorerActionFailureText.stringRes(reason)
                } else {
                    ExplorerActionFailureText.archiveStringRes(null, operation)
                }
                assertEquals("$reason / $operation", expected, ExplorerActionFailureText.archiveStringRes(reason, operation))
            }
        }
        // archiveMessage passes no plugin name, so none of these texts may name the plugin.
        // zh-CN: archiveMessage 不传插件名, 因此这些文字都不能含插件名.
        val texts = reasons.map(ExplorerActionFailureText::stringRes) +
                ArchiveOperation.entries.map { ExplorerActionFailureText.archiveStringRes(null, it) } +
                R.string.error_explorer_action_archive_reload_failed
        texts.map(::nameOf).forEach { name -> assertTrue(name, name !in WITH_PLUGIN_NAME) }
        assertEquals(ExplorerActionProtocol.MAX_ARCHIVE_EXTRACTION_TARGETS, ArchiveOperation.EXTRACT.targetLimit)
        assertEquals(ExplorerActionProtocol.MAX_ARCHIVE_MUTATION_TARGETS, ArchiveOperation.MODIFY.targetLimit)
    }

    @Test
    fun textsExistInEveryLanguage() {
        val default = stringsOf("values")
        val problems = mutableListOf<String>()
        NAMES.forEach { name ->
            val english = default[name]
            if (english.isNullOrBlank()) {
                problems += "values: $name missing"
                return@forEach
            }
            if (english.contains("%1\$s") != (name in WITH_PLUGIN_NAME)) problems += "values: $name plugin name"
            LANGUAGES.forEach { dir ->
                val value = stringsOf(dir)[name]
                when {
                    value.isNullOrBlank() -> problems += "$dir: $name missing"
                    placeholders(value) != placeholders(english) -> problems += "$dir: $name placeholders ${placeholders(value)}"
                    dir == "values-en" && value != english -> problems += "$dir: $name differs from values"
                    dir != "values-en" && value == english -> problems += "$dir: $name left in English"
                    dir in NON_LATIN && ENGLISH_WORDS.containsMatchIn(withoutNames(value)) -> problems += "$dir: $name has English words: $value"
                    FULL_WIDTH_PUNCTUATION.containsMatchIn(value) -> problems += "$dir: $name has non-ASCII punctuation: $value"
                    toastLines(value) > 2 -> problems += "$dir: $name takes ${toastLines(value)} toast lines: $value"
                }
            }
        }
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems)
    }

    @Test
    fun toastLinesFollowTheEmulator() {
        // On the API 33 emulator this text took two lines, broken before "Refresh". zh-CN: 该文字在 API 33 模拟器上占两行, 在 "Refresh" 之前换行.
        val outdated = "The files or the plugin have changed. Refresh the list and try again."
        assertEquals(1, toastLines("The files or the plugin have changed."))
        assertEquals(2, toastLines("The files or the plugin have changed. Refresh"))
        assertEquals(2, toastLines(outdated))
        assertEquals(4, toastLines("$outdated $outdated"))
    }

    @Test
    fun textsFormatWithThePluginNameAndTheTargetLimit() {
        val limit = ExplorerActionProtocol.MAX_TARGETS_PER_REQUEST
        (listOf("values") + LANGUAGES).forEach { dir ->
            val strings = stringsOf(dir)
            NAMES.forEach { name ->
                // As ExplorerActionFailureText.message passes them. zh-CN: 与 ExplorerActionFailureText.message 的传参一致.
                val text = String.format(Locale.ROOT, unescape(strings.getValue(name)), PLUGIN, limit)
                assertEquals("$dir: $name: $text", name in WITH_PLUGIN_NAME, text.contains(PLUGIN))
                assertTrue("$dir: $name: $text", !text.contains("%"))
                if (name == "error_explorer_action_too_many_targets") assertTrue("$dir: $text", text.contains(limit.toString()))
            }
        }
    }

    @Test
    fun classifiedFailuresKeepTheirTypesAndMessages() {
        val argument = runCatching { requireExplorerAction(false, ExplorerActionFailureReason.TOO_MANY_TARGETS) { "Explorer Action target count is invalid" } }
            .exceptionOrNull()!!
        assertTrue(argument is IllegalArgumentException && argument is ExplorerActionArgumentException)
        assertEquals("Explorer Action target count is invalid", argument.message)
        assertEquals(ExplorerActionFailureReason.TOO_MANY_TARGETS, argument.explorerActionFailureReason())

        val state = runCatching { checkExplorerAction(false, ExplorerActionFailureReason.PLUGIN_DISABLED) { "Explorer Action plugin is disabled: a.b" } }
            .exceptionOrNull()!!
        assertTrue(state is IllegalStateException && state is ExplorerActionStateException)
        assertEquals("Explorer Action plugin is disabled: a.b", state.message)

        val error = runCatching { explorerActionError(ExplorerActionFailureReason.ACTION_UNAVAILABLE, "Explorer Action activity is unavailable: a/b") }
            .exceptionOrNull()!!
        assertTrue(error is IllegalStateException)
        assertEquals("Explorer Action activity is unavailable: a/b", error.message)
        assertEquals(ExplorerActionFailureReason.ACTION_UNAVAILABLE, error.explorerActionFailureReason())

        requireExplorerAction(true, ExplorerActionFailureReason.TOO_MANY_TARGETS) { error("not evaluated") }
        checkExplorerAction(true, ExplorerActionFailureReason.PLUGIN_DISABLED) { error("not evaluated") }
    }

    @Test
    fun reasonsAreFoundThroughCausesAndUnknownFailuresFallBack() {
        val wrapped = RuntimeException("outer", ExplorerActionStateException(ExplorerActionFailureReason.PLUGIN_NOT_AUTHORIZED, "inner"))
        assertEquals(ExplorerActionFailureReason.PLUGIN_NOT_AUTHORIZED, wrapped.explorerActionFailureReason())
        assertEquals(R.string.error_explorer_action_plugin_not_authorized, ExplorerActionFailureText.stringRes(wrapped.explorerActionFailureReason()))

        val unknown = IllegalStateException("Explorer Action target has no parent directory: x")
        assertNull(unknown.explorerActionFailureReason())
        assertEquals(R.string.error_explorer_action_launch_failed, ExplorerActionFailureText.stringRes(unknown.explorerActionFailureReason()))
    }

    @Test
    fun archiveOpenFailuresShowNoPluginText() {
        // The official archive plugin sends an English diagnostic; it stays in the message for the log (Q286 (a)).
        // zh-CN: \u5B98\u65B9\u538B\u7F29\u5305\u63D2\u4EF6\u53D1\u6765\u7684\u662F\u82F1\u6587\u8BCA\u65AD\u4FE1\u606F, \u7559\u5728 message \u4E2D\u4F9B\u65E5\u5FD7\u4F7F\u7528 (Q286 (a)).
        val diagnostic = "Format: ZIP; Stage: INDEX; Code: MALFORMED_ARCHIVE; Reason: Bad header"
        val failure = ExplorerArchiveOpenRemoteFailure(errorCode = 11_000, message = diagnostic, pluginMessage = diagnostic)
        assertEquals(diagnostic, failure.message)
        assertEquals(ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED, failure.explorerActionFailureReason())
        assertEquals(ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED, IllegalStateException("outer", failure).explorerActionFailureReason())
        assertEquals(R.string.error_explorer_action_archive_open_failed, ExplorerActionFailureText.stringRes(failure.explorerActionFailureReason()))
        val source = File("src/app/java/org/autojs/autojs/ui/explorer/ExplorerActionFailureText.kt").readText()
        assertTrue(!source.contains("pluginMessage") && !source.contains("_with_detail"))
    }

    @Test
    fun archiveFailuresShowTheSentenceThePluginSentForTheUser() {
        // 3-Tally Sheet Q288 (c): `errorUserMessage` replaces the text of the reason when present, the diagnostic stays in the log.
        // zh-CN: 3-Tally Sheet Q288 (c): 插件发来 `errorUserMessage` 时代替按原因的文字显示, 诊断信息仍只进日志.
        val diagnostic = "Format: ZIP; Stage: INDEX; Code: MALFORMED_ARCHIVE; Reason: Bad header"
        val sentence = "The archive is damaged or incomplete."
        val withSentence = ExplorerArchiveOpenRemoteFailure(11_000, diagnostic, diagnostic, sentence)
        assertEquals(sentence, ExplorerActionFailureText.userMessage(withSentence))
        assertEquals(sentence, ExplorerActionFailureText.userMessage(IllegalStateException("outer", withSentence)))
        assertEquals(ExplorerActionFailureReason.ARCHIVE_OPEN_FAILED, withSentence.explorerActionFailureReason())
        assertNull(ExplorerActionFailureText.userMessage(ExplorerArchiveOpenRemoteFailure(11_000, diagnostic, diagnostic)))
        assertNull(ExplorerActionFailureText.userMessage(IllegalStateException(diagnostic)))
        // The extraction and mutation failures pass theirs; cancellations and interactions keep the host's texts.
        // zh-CN: 解压与变更失败传入各自的句子; 取消与需要交互时仍用宿主的文字.
        val coordinator = File("src/app/java/org/autojs/autojs/ui/explorer/ExplorerArchiveCoordinator.kt").readText()
        assertTrue(coordinator.contains("archiveMessage(host.archiveContext, reason, ArchiveOperation.MODIFY, failure.userMessage)"))
        assertTrue(coordinator.contains("archiveMessage(host.archiveContext, reason, ArchiveOperation.EXTRACT, failure.userMessage)"))
        val text = File("src/app/java/org/autojs/autojs/ui/explorer/ExplorerActionFailureText.kt").readText()
        assertTrue(text.contains("userMessage(error)?.let { return it }"))
        assertTrue(text.contains("): String = userMessage ?: context.getString(archiveStringRes(reason, operation), \"\", operation.targetLimit)"))
    }

    @Test
    fun archiveSessionToastsNoLongerShowExceptionMessages() {
        // 3-Tally Sheet Q286 (a): the texts the plugin sent and the exception messages only reach the log.
        // zh-CN: 3-Tally Sheet Q286 (a): \u63D2\u4EF6\u53D1\u6765\u7684\u6587\u5B57\u4E0E\u5F02\u5E38 message \u53EA\u8FDB\u5165\u65E5\u5FD7.
        val lines = File("src/app/java/org/autojs/autojs/ui/explorer/ExplorerArchiveCoordinator.kt").readLines()
        val failureMessages = lines.filter { "failure.message" in it }
        assertEquals(failureMessages.joinToString("\n"), 2, failureMessages.size)
        assertTrue(failureMessages.joinToString("\n"), failureMessages.all { "Log.w(LOG_TAG," in it })
        // An exception message is only kept in the failure object of a start that failed (it is logged before).
        // zh-CN: \u5F02\u5E38 message \u53EA\u4FDD\u5B58\u5728\u542F\u52A8\u5931\u8D25\u65F6\u751F\u6210\u7684\u5931\u8D25\u5BF9\u8C61\u4E2D (\u6B64\u524D\u5DF2\u5199\u8FDB\u65E5\u5FD7).
        val errorMessages = lines.filter { "error.message" in it }
        assertEquals(errorMessages.joinToString("\n"), 2, errorMessages.size)
        assertTrue(errorMessages.joinToString("\n"), errorMessages.all { it.trim() == "error.message ?: error.toString()," })
        assertTrue(lines.none { "showToast(" in it && ".message" in it.substringAfter("showToast(") })
        assertTrue(lines.none { "error_archive_extraction_failed" in it })
        val text = lines.joinToString("\n")
        assertEquals(2, Regex("ExplorerActionFailureText\\.archiveMessage\\(").findAll(text).count())
        assertEquals(1, Regex("ExplorerActionFailureText\\.showArchiveToast\\(").findAll(text).count())
        assertEquals(3, Regex("error\\.explorerArchiveFailureReason\\(\\)").findAll(text).count())
    }

    @Test
    fun theArchiveListingPanelNamesOnlyTheReasonsOfAListing() {
        // 3-Tally Sheet Q287 (a): the directory access panel of a folder in an archive explains a lost connection, a
        // changed archive or a running operation, and shows no explanation (not the English message) otherwise.
        // zh-CN: 3-Tally Sheet Q287 (a): 压缩包中文件夹的目录访问面板说明连接断开, 压缩包已变化或另一项操作尚未结束; 其他情况不显示说明 (不显示英文信息).
        val reasons = ExplorerActionFailureText.ARCHIVE_LISTING_REASONS
        assertEquals(
            setOf(
                ExplorerActionFailureReason.ARCHIVE_BUSY,
                ExplorerActionFailureReason.ARCHIVE_CHANGED,
                ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST,
            ),
            reasons,
        )
        (ExplorerActionFailureReason.entries + null).forEach { reason ->
            val expected = if (reason != null && reason in reasons) ExplorerActionFailureText.stringRes(reason) else null
            assertEquals("$reason", expected, ExplorerActionFailureText.archiveListingStringRes(reason))
        }
        val closed = ExplorerActionStateException(ExplorerActionFailureReason.ARCHIVE_CONNECTION_LOST, "Archive session is closed")
        assertEquals(
            R.string.error_explorer_action_archive_connection_lost,
            ExplorerActionFailureText.archiveListingStringRes(RuntimeException("outer", closed).explorerArchiveFailureReason()),
        )
        assertEquals("Archive session is closed", closed.message)
        assertNull(ExplorerActionFailureText.archiveListingStringRes(IllegalStateException("Archive session returned an oversized page").explorerArchiveFailureReason()))
        reasons.map { nameOf(ExplorerActionFailureText.stringRes(it)) }.forEach { name -> assertTrue(name, name !in WITH_PLUGIN_NAME) }
    }

    @Test
    fun theArchiveListingPanelTextsExistInEveryLanguage() {
        // 3-Tally Sheet Q287 (a): the title (with the location in the archive) and the button "Reopen archive".
        // zh-CN: 3-Tally Sheet Q287 (a): 标题 (含压缩包内的位置) 与 "重新打开压缩包" 按钮.
        val names = mapOf("text_explorer_access_archive_failed" to listOf("%1\$s"), "text_explorer_access_reopen_archive" to emptyList())
        val pattern = Regex("<string name=\"(text_explorer_access_[a-z_]+)\">(.*?)</string>")
        fun panelStrings(dir: String) = pattern.findAll(File(res, "$dir/strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }
        val default = panelStrings("values")
        val problems = mutableListOf<String>()
        names.forEach { (name, expectedPlaceholders) ->
            val english = default[name]
            if (english.isNullOrBlank() || placeholders(english) != expectedPlaceholders) problems += "values: $name: $english"
            LANGUAGES.forEach { dir ->
                val value = panelStrings(dir)[name]
                when {
                    value.isNullOrBlank() -> problems += "$dir: $name missing"
                    placeholders(value) != expectedPlaceholders -> problems += "$dir: $name placeholders ${placeholders(value)}"
                    dir == "values-en" && value != english -> problems += "$dir: $name differs from values"
                    dir != "values-en" && value == english -> problems += "$dir: $name left in English"
                    dir in NON_LATIN && ENGLISH_WORDS.containsMatchIn(withoutNames(value)) -> problems += "$dir: $name has English words: $value"
                    FULL_WIDTH_PUNCTUATION.containsMatchIn(value) -> problems += "$dir: $name has non-ASCII punctuation: $value"
                    "archive-session" in value -> problems += "$dir: $name names the synthetic path"
                }
            }
        }
        assertEquals(problems.joinToString("\n"), emptyList<String>(), problems)
    }

    @Test
    fun launchFailureToastsNoLongerShowExceptionMessages() {
        val dir = File("src/app/java/org/autojs/autojs/ui/explorer")
        val sources = listOf("ExplorerView.kt", "ExplorerItemViewHolder.kt", "ExplorerPageViewHolder.kt", "ExplorerArchiveCoordinator.kt")
            .associateWith { File(dir, it).readText() }
        sources.forEach { (file, text) ->
            val uses = Regex("ExplorerActionFailureText\\.showToast\\(").findAll(text).count()
            assertTrue("$file uses ExplorerActionFailureText $uses times", uses >= 1)
            assertTrue(file, !Regex("dispatchPluginAction\\([^}]*?showToast\\([^,]+, error\\.message", RegexOption.DOT_MATCHES_ALL).containsMatchIn(text))
        }
        // Two plugin actions and "Reopen archive" of the directory access panel (Q287 (a)).
        // zh-CN: 两处插件动作, 以及目录访问面板的 "重新打开压缩包" (Q287 (a)).
        assertEquals(3, Regex("ExplorerActionFailureText\\.showToast\\(").findAll(sources.getValue("ExplorerView.kt")).count())
        val archive = sources.getValue("ExplorerArchiveCoordinator.kt")
        val openFailure = archive.substringAfter("\"Failed to open host archive session\"").substringBefore("} finally")
        assertTrue(openFailure, openFailure.contains("ExplorerActionFailureText.showToast(") && !openFailure.contains("error.message"))
    }

    private fun nameOf(id: Int): String = R.string::class.java.fields.first { it.getInt(null) == id }.name

    private fun stringsOf(dir: String): Map<String, String> {
        val text = File(res, "$dir/strings.xml").readText()
        return STRING.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }

    private fun placeholders(value: String): List<String> = PLACEHOLDER.findAll(value).map { it.value }.toList().sorted()

    private fun withoutNames(value: String): String = PLACEHOLDER.replace(value, " ").replace("Android", " ").replace("AutoJs6", " ")

    /**
     * The lines [value] takes in an Android 12+ text toast on a phone, by a greedy wrap at spaces and between East Asian wide
     * letters, with the plugin name "File Inspector" and the plugin text "Unsupported format". Advance widths are those of
     * the system fonts at size 100 (Roboto, Noto Sans CJK, Noto Naskh Arabic) grouped into a few classes; a line holds
     * [TOAST_LINE_WIDTH]. Texts at least this short were shown in full on an API 33 emulator; in the first drafts, the
     * longer ones this counts as three lines were cut after the second line.
     * zh-CN: [value] 在手机上 Android 12 起的文字 toast 中所占的行数: 在空格处与东亚宽字符之间贪心换行, 插件名取 "File Inspector",
     * 插件原文取 "Unsupported format". 字宽取系统字体 (Roboto, Noto Sans CJK, Noto Naskh Arabic) 在 100 号字下的宽度并归为几类,
     * 每行容纳 [TOAST_LINE_WIDTH]. 在 API 33 模拟器上, 不超过这一长度的文字完整显示; 初稿中被算成三行的较长文字在第二行之后被截断.
     */
    private fun toastLines(value: String): Int {
        val text = unescape(value)
            .replace("%1\$s", "File Inspector")
            .replace("%2\$d", "128")
            .replace("%2\$s", "Unsupported format")
        var lines = 1
        var width = 0
        tokens(text).forEach { token ->
            val advance = token.sumOf(::advance)
            when {
                token == " " -> width += advance
                width > 0 && width + advance > TOAST_LINE_WIDTH -> width = advance.also { lines += 1 }
                else -> width += advance
            }
        }
        return lines
    }

    /**
     * Words, spaces and single East Asian wide letters: the places a line may break. zh-CN: 单词, 空格与单个东亚宽字符, 即可以换行的位置.
     */
    private fun tokens(text: String): List<String> {
        val tokens = mutableListOf<String>()
        val word = StringBuilder()
        text.forEach { char ->
            if (char == ' ' || isWide(char)) {
                if (word.isNotEmpty()) tokens += word.toString().also { word.clear() }
                tokens += char.toString()
            } else {
                word.append(char)
            }
        }
        if (word.isNotEmpty()) tokens += word.toString()
        return tokens
    }

    private fun isWide(char: Char): Boolean = char.code in 0x1100..0x115F || char.code in 0x2E80..0xA4CF ||
            char.code in 0xAC00..0xD7A3 || char.code in 0xF900..0xFAFF || char.code in 0xFF00..0xFF60

    private fun advance(char: Char): Int = when {
        isWide(char) -> 100
        char == ' ' -> 25
        char in NARROW_LETTERS -> 27
        char.code in WIDE_LETTERS -> 82
        char.code in 0x0600..0x06FF -> 60
        char.isUpperCase() -> 64
        char.isDigit() -> 56
        else -> 54
    }

    private fun unescape(value: String): String = value
        .replace("\\\"", "\"")
        .replace("\\'", "'")
        .replace("&lt;", "<")
        .replace("&amp;", "&")

    private companion object {

        const val PLUGIN = "3-Tally Sheet"

        val NAMES = listOf(
            "error_explorer_action_archive_busy",
            "error_explorer_action_archive_changed",
            "error_explorer_action_archive_connection_lost",
            "error_explorer_action_archive_extract_failed",
            "error_explorer_action_archive_input_changed",
            "error_explorer_action_archive_input_too_large",
            "error_explorer_action_archive_input_unreadable",
            "error_explorer_action_archive_invalid_name",
            "error_explorer_action_archive_modify_failed",
            "error_explorer_action_archive_open_failed",
            "error_explorer_action_archive_reindex_failed",
            "error_explorer_action_archive_reload_failed",
            "error_explorer_action_archive_request_rejected",
            "error_explorer_action_archive_unsupported",
            "error_explorer_action_archive_write_failed",
            "error_explorer_action_folder_not_writable",
            "error_explorer_action_insufficient_storage",
            "error_explorer_action_launch_failed",
            "error_explorer_action_outdated",
            "error_explorer_action_plugin_disabled",
            "error_explorer_action_plugin_not_authorized",
            "error_explorer_action_request_too_large",
            "error_explorer_action_single_target_only",
            "error_explorer_action_target_unreadable",
            "error_explorer_action_targets_in_different_folders",
            "error_explorer_action_too_many_targets",
            "error_explorer_action_unavailable",
        )

        val LANGUAGES = listOf(
            "values-en", "values-zh", "values-zh-rHK", "values-zh-rTW", "values-ja", "values-ko",
            "values-fr", "values-es", "values-ru", "values-ar",
        )

        /** The texts whose remedy concerns the plugin itself. zh-CN: 处理办法与插件本身有关的文字. */
        val WITH_PLUGIN_NAME = setOf(
            "error_explorer_action_archive_open_failed",
            "error_explorer_action_launch_failed",
            "error_explorer_action_plugin_disabled",
            "error_explorer_action_plugin_not_authorized",
            "error_explorer_action_unavailable",
        )

        /**
         * The width of a toast line on an API 33 emulator (1080 x 2400, 420 dpi) at size 100: "文件或插件已发生变化. 请刷新列表后重" fitted
         * on the first line and one more letter did not. zh-CN: API 33 模拟器 (1080 x 2400, 420 dpi) 上 toast 一行在 100 号字下的宽度:
         * "文件或插件已发生变化. 请刷新列表后重" 排在第一行, 再多一个字就换行.
         */
        const val TOAST_LINE_WIDTH = 1751

        /** Letters about half as wide as a lower-case Latin letter. zh-CN: 约为拉丁小写字母一半宽的字符. */
        const val NARROW_LETTERS = "ijlfrtI.,:;'\"!|()-"

        /** m, w and their Cyrillic counterparts, half again as wide. zh-CN: m, w 及西里尔字母中同样宽的字母, 约宽一半. */
        val WIDE_LETTERS = setOf(
            'm'.code, 'w'.code, 'M'.code, 'W'.code,
            0x0436, 0x043C, 0x0448, 0x0449, 0x044B, 0x044E, 0x0416, 0x041C, 0x0428, 0x0429, 0x042B, 0x042E,
        )

        val NON_LATIN = setOf("values-zh", "values-zh-rHK", "values-zh-rTW", "values-ja", "values-ko", "values-ru", "values-ar")

        val STRING = Regex("<string name=\"(error_explorer_action_[a-z_]+)\">(.*?)</string>")
        val PLACEHOLDER = Regex("%\\d\\$[sd]")
        val ENGLISH_WORDS = Regex("[A-Za-z]{2,}")
        val FULL_WIDTH_PUNCTUATION = Regex("[\u3000-\u303F\uFF00-\uFFEF\u060C\u061B\u061F\u2018\u2019\u201C\u201D\u00AB\u00BB\u2026]")
    }
}
