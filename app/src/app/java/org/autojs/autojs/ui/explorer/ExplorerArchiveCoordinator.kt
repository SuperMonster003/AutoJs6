package org.autojs.autojs.ui.explorer

import android.content.Context
import android.text.InputFilter
import android.text.InputType
import android.util.Log
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.afollestad.materialdialogs.MaterialDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.autojs.autojs.core.plugin.explorer.ExplorerActionEntryPoint
import org.autojs.autojs.core.plugin.explorer.ExplorerActionFailureReason
import org.autojs.autojs.core.plugin.explorer.ExplorerSurface
import org.autojs.autojs.core.plugin.explorer.ResolvedExplorerAction
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerFileItem
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerItem
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerPage
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveExplorerProvider
import org.autojs.autojs.core.plugin.explorer.archive.ArchiveEntryTooLargeException
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveExtractionFailure
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveExtractionListener
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveExtractionProgress
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveExtractionRequestOptions
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveExtractionResult
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveMutationFailure
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveMutationListener
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveMutationProgress
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveMutationResult
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenInteractionException
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveOpenRequestOptions
import org.autojs.autojs.core.plugin.explorer.archive.ExplorerArchiveSessionConnection
import org.autojs.autojs.core.plugin.explorer.explorerArchiveFailureReason
import org.autojs.autojs.model.explorer.ExplorerDirPage
import org.autojs.autojs.model.explorer.ExplorerItem
import org.autojs.autojs.model.explorer.Explorers
import org.autojs.autojs.model.script.ScriptFile
import org.autojs.autojs.pio.PFiles
import org.autojs.autojs.ui.explorer.ExplorerActionFailureText.ArchiveOperation
import org.autojs.autojs.ui.filechooser.FileChooserDialogBuilder
import org.autojs.autojs.util.DialogUtils
import org.autojs.autojs.util.DialogUtils.choiceWidgetThemeColor
import org.autojs.autojs.util.ViewUtils
import org.autojs.autojs6.R
import org.autojs.plugin.explorer.api.ExplorerActionProtocol
import org.autojs.plugin.explorer.api.ExplorerArchiveOpenValues
import org.autojs.plugin.explorer.api.ExplorerArchiveSessionValues
import java.io.File
import java.io.InterruptedIOException

/** Result of rebuilding an archive index with a different filename charset. */
internal data class ExplorerArchiveReindexResult(
    val restoredPages: List<ArchiveExplorerPage>,
    val restoredSelection: List<ArchiveExplorerItem>,
    val exactPageRestored: Boolean,
    val previousScrollY: Int,
    val previousDirsCollapsed: Boolean,
    val previousFilesCollapsed: Boolean,
)

/**
 * What opened an archive session, kept with its navigation so that the session can be opened again from the directory
 * access panel (3-Tally Sheet Q287 (a)). [folderNames] are the names of the folders below the archive root to return to
 * once the session is open again; empty for the root. The password is not kept: an archive that needs one asks again.
 *
 * zh-CN: 打开压缩包会话的请求, 随导航状态保存, 以便从目录访问面板重新打开该会话 (3-Tally Sheet Q287 (a)). [folderNames] 为重新打开后要回到的
 * 压缩包根目录以下各级文件夹名; 根目录为空. 密码不保存: 需要密码的压缩包会再次询问.
 */
internal data class ExplorerArchiveOpenRequest(
    val provider: ExplorerPluginActionProvider,
    val surface: ExplorerSurface,
    val entryPoint: ExplorerActionEntryPoint,
    val item: ExplorerItem,
    val action: ResolvedExplorerAction,
    val folderNames: List<String> = emptyList(),
)

/**
 * Narrow bridge from the archive workflow into [ExplorerView]. Navigation remains owned by the
 * view, while jobs, dialogs, password lifetime and extraction retry state remain owned here.
 */
internal interface ExplorerArchiveCoordinatorHost {
    val archiveContext: Context
    val archiveLifecycleOwner: LifecycleOwner?

    fun setArchiveBusy(busy: Boolean)
    fun postArchiveUi(action: () -> Unit)
    fun onArchiveOpened(connection: ExplorerArchiveSessionConnection, request: ExplorerArchiveOpenRequest)
    fun isArchiveProviderActive(provider: ArchiveExplorerProvider): Boolean
    fun cancelExplorerRefresh()
    fun applyArchiveReindex(result: ExplorerArchiveReindexResult)
    fun refreshArchivePage()
    fun openMaterializedArchiveEntry(file: File, displayName: String, action: ExplorerPrimaryAction?)
    fun onArchiveWorkflowStateChanged()
}

/**
 * Coordinates archive-specific asynchronous UI workflows.
 *
 * This component intentionally does not own Explorer page navigation. Its responsibility is the
 * lifecycle of one archive operation: start, user interaction, retry, cancellation and terminal
 * cleanup. Keeping that state out of [ExplorerView] prevents unrelated navigation and row binding
 * code from mutating operation jobs or retaining password buffers.
 */
internal class ExplorerArchiveCoordinator(
    private val host: ExplorerArchiveCoordinatorHost,
) {

    private var openJob: Job? = null
    private var openUiState: ArchiveOpenUiState? = null
    private var entryOpenJob: Job? = null
    private var filenameReindexJob: Job? = null
    private var extractionStartJob: Job? = null
    private var extractionUiState: ArchiveExtractionUiState? = null
    private var mutationStartJob: Job? = null
    private var mutationRefreshJob: Job? = null
    private var mutationUiState: ArchiveMutationUiState? = null

    val isEntryOpening: Boolean
        get() = entryOpenJob?.isActive == true

    val isFilenameReindexing: Boolean
        get() = filenameReindexJob?.isActive == true

    val isExtracting: Boolean
        get() = extractionUiState != null

    val isMutating: Boolean
        get() = mutationUiState != null

    fun openArchive(
        provider: ExplorerPluginActionProvider,
        surface: ExplorerSurface,
        entryPoint: ExplorerActionEntryPoint,
        item: ExplorerItem,
        action: ResolvedExplorerAction,
    ): Result<Unit> = openArchive(ExplorerArchiveOpenRequest(provider, surface, entryPoint, item, action))

    /**
     * Opens the archive of [request] (again, from the directory access panel, Q287 (a)): the same flow as the first open,
     * so an archive that needs a password asks for it and a failure shows the open failure toast; once open, the
     * navigation returns to [ExplorerArchiveOpenRequest.folderNames].
     * zh-CN: 打开 [request] 的压缩包 (从目录访问面板重新打开, Q287 (a)): 流程与首次打开相同, 需要密码的压缩包会询问密码, 失败时显示打开失败的提示;
     * 打开后导航回到 [ExplorerArchiveOpenRequest.folderNames].
     */
    fun openArchive(request: ExplorerArchiveOpenRequest): Result<Unit> {
        if (host.archiveLifecycleOwner == null) {
            return Result.failure(IllegalStateException("Explorer lifecycle is unavailable"))
        }
        if (openUiState != null || openJob?.isActive == true) return Result.success(Unit)
        val uiState = ArchiveOpenUiState(request)
        openUiState = uiState
        startArchiveOpenAttempt(request.provider, uiState)
        return Result.success(Unit)
    }

    fun openEntry(
        provider: ArchiveExplorerProvider,
        item: ArchiveExplorerFileItem,
        action: ExplorerPrimaryAction?,
    ) {
        if (!item.canOpenEntry) {
            ViewUtils.showToast(host.archiveContext, R.string.text_unavailable)
            return
        }
        val maxBytes = when (action) {
            ExplorerPrimaryAction.DOCUMENT_PREVIEWER ->
                ExplorerDocumentPreviewerPluginUi.maximumArchiveDocumentBytes(item.type.previewerType)
            ExplorerPrimaryAction.IMAGE_VIEW,
            ExplorerPrimaryAction.IMAGE_VIEW_EXTERNAL,
            -> MAX_ARCHIVE_IMAGE_PREVIEW_BYTES
            ExplorerPrimaryAction.MEDIA_PLAY -> MAX_ARCHIVE_MEDIA_PREVIEW_BYTES
            null -> MAX_ARCHIVE_MEDIA_PREVIEW_BYTES
        }
        if (item.size > maxBytes) {
            ViewUtils.showToast(
                host.archiveContext,
                host.archiveContext.getString(
                    R.string.error_document_preview_file_too_large,
                    PFiles.formatSizeWithUnit(maxBytes),
                ),
                true,
            )
            return
        }
        if (entryOpenJob?.isActive == true) return
        val lifecycleOwner = host.archiveLifecycleOwner ?: return
        entryOpenJob = lifecycleOwner.lifecycleScope.launch {
            val openingJob = coroutineContext[Job]
            try {
                host.setArchiveBusy(true)
                val materialized = withContext(Dispatchers.IO) {
                    provider.materializeEntry(item, maxBytes)
                }
                if (!host.isArchiveProviderActive(provider)) return@launch
                host.openMaterializedArchiveEntry(materialized, item.name, action)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (host.isArchiveProviderActive(provider)) {
                    Log.e(LOG_TAG, "Failed to open archive entry", error)
                    val message = if (error is ArchiveEntryTooLargeException) {
                        host.archiveContext.getString(
                            R.string.error_document_preview_file_too_large,
                            PFiles.formatSizeWithUnit(error.limitBytes),
                        )
                    } else {
                        host.archiveContext.getString(R.string.text_cannot_read_file)
                    }
                    ViewUtils.showToast(host.archiveContext, message, true)
                }
            } finally {
                if (entryOpenJob === openingJob) {
                    host.setArchiveBusy(false)
                    entryOpenJob = null
                    stateChanged()
                }
            }
        }
        stateChanged()
    }

    fun showFilenameEncodingDialog(
        provider: ArchiveExplorerProvider,
        page: ArchiveExplorerPage,
        selectedItems: List<ArchiveExplorerItem>,
        previousScrollY: Int,
        previousDirsCollapsed: Boolean,
        previousFilesCollapsed: Boolean,
    ) {
        val charsetNames = provider.filenameCharsetNames
        if (charsetNames.isEmpty() || isFilenameReindexing || isEntryOpening || isExtracting) return
        val defaultLabel = buildString {
            append(host.archiveContext.getString(R.string.dialog_button_use_default))
            if (provider.filenameCharsetOverride == null) {
                provider.filenameCharsetName?.let { detected ->
                    append(" (")
                    append(detected)
                    append(')')
                }
            }
        }
        val choices = listOf(defaultLabel) + charsetNames
        val selectedIndex = provider.filenameCharsetOverride
            ?.let { selected ->
                charsetNames.indexOfFirst { name -> name.equals(selected, ignoreCase = true) }
                    .takeIf { it >= 0 }
                    ?.plus(1)
            }
            ?: 0
        filenameEncodingDialog(host.archiveContext, choices, selectedIndex)
            .onPositive { dialog, _ ->
                val requested = dialog.selectedIndex
                    .takeIf { it > 0 }
                    ?.let { index -> charsetNames.getOrNull(index - 1) }
                if (requested != provider.filenameCharsetOverride) {
                    reindexFilenameCharset(
                        provider = provider,
                        page = page,
                        selectedItems = selectedItems,
                        filenameCharsetName = requested,
                        previousScrollY = previousScrollY,
                        previousDirsCollapsed = previousDirsCollapsed,
                        previousFilesCollapsed = previousFilesCollapsed,
                    )
                }
            }
            .show()
    }

    fun startExtraction(
        provider: ArchiveExplorerProvider,
        items: List<ArchiveExplorerItem>,
        onDestinationSelected: () -> Unit = {},
    ) {
        if (extractionUiState != null || items.isEmpty() || host.archiveLifecycleOwner == null) return
        val selectedItems = items.toList()
        FileChooserDialogBuilder(host.archiveContext)
            .title(R.string.text_archive_extraction_destination)
            .dir("/", provider.sourceDirectory.path)
            .chooseDir()
            .singleChoice { directory ->
                if (!host.isArchiveProviderActive(provider) || extractionUiState != null) return@singleChoice
                val destination = runCatching { directory.canonicalFile }.getOrNull()
                if (destination == null || !destination.isDirectory || !destination.canWrite()) {
                    ViewUtils.showToast(host.archiveContext, R.string.error_explorer_action_archive_write_failed, true)
                    return@singleChoice
                }
                val uiState = ArchiveExtractionUiState(provider, selectedItems, destination, directory.path)
                onDestinationSelected()
                extractionUiState = uiState
                stateChanged()
                startExtractionAttempt(uiState)
            }
            .show()
    }

    fun confirmDeletion(
        provider: ArchiveExplorerProvider,
        items: List<ArchiveExplorerItem>,
        page: ArchiveExplorerPage,
        selectedItems: List<ArchiveExplorerItem>,
        previousScrollY: Int,
        previousDirsCollapsed: Boolean,
        previousFilesCollapsed: Boolean,
    ) {
        if (items.isEmpty() || isMutating || isExtracting || isFilenameReindexing) return
        MaterialDialog.Builder(host.archiveContext)
            .title(if (items.size == 1) R.string.text_delete else R.string.text_delete_items)
            .content(R.string.text_confirm_to_delete)
            .positiveText(R.string.text_delete)
            .negativeText(R.string.dialog_button_cancel)
            .onPositive { _, _ ->
                startMutation(
                    provider = provider,
                    command = ArchiveMutationCommand.Delete(items.toList()),
                    navigation = mutationNavigationSnapshot(
                        provider,
                        page,
                        selectedItems,
                        previousScrollY,
                        previousDirsCollapsed,
                        previousFilesCollapsed,
                    ),
                )
            }
            .show()
    }

    fun showRenameDialog(
        provider: ArchiveExplorerProvider,
        item: ArchiveExplorerItem,
        page: ArchiveExplorerPage,
        selectedItems: List<ArchiveExplorerItem>,
        previousScrollY: Int,
        previousDirsCollapsed: Boolean,
        previousFilesCollapsed: Boolean,
    ) {
        if (isMutating || isExtracting || isFilenameReindexing || !item.canRenameEntry) return
        val dialog = MaterialDialog.Builder(host.archiveContext)
            .title(R.string.text_rename)
            .input(host.archiveContext.getString(R.string.text_name), item.name, false) { _, input ->
                val newName = input?.toString().orEmpty()
                if (newName != item.name) {
                    startMutation(
                        provider = provider,
                        command = ArchiveMutationCommand.Rename(item, newName),
                        navigation = mutationNavigationSnapshot(
                            provider,
                            page,
                            selectedItems,
                            previousScrollY,
                            previousDirsCollapsed,
                            previousFilesCollapsed,
                        ),
                    )
                }
            }
            .positiveText(R.string.dialog_button_confirm)
            .negativeText(R.string.dialog_button_cancel)
            .show()
        dialog.inputEditText?.filters = arrayOf(
            InputFilter.LengthFilter(ExplorerActionProtocol.MAX_ARCHIVE_MUTATION_NAME_LENGTH),
        )
    }

    fun showCreateDirectoryDialog(
        provider: ArchiveExplorerProvider,
        page: ArchiveExplorerPage,
        selectedItems: List<ArchiveExplorerItem>,
        previousScrollY: Int,
        previousDirsCollapsed: Boolean,
        previousFilesCollapsed: Boolean,
    ) {
        if (
            isMutating ||
            isExtracting ||
            isFilenameReindexing ||
            !provider.canCreateDirectory ||
            !page.canCreateChildren
        ) {
            return
        }
        val dialog = MaterialDialog.Builder(host.archiveContext)
            .title(R.string.text_new_folder)
            .input(
                host.archiveContext.getString(R.string.text_please_input_name),
                "",
                false,
            ) { _, input ->
                val newName = input?.toString().orEmpty()
                if (newName.isNotBlank()) {
                    startMutation(
                        provider = provider,
                        command = ArchiveMutationCommand.CreateDirectory(page, newName),
                        navigation = mutationNavigationSnapshot(
                            provider,
                            page,
                            selectedItems,
                            previousScrollY,
                            previousDirsCollapsed,
                            previousFilesCollapsed,
                        ),
                    )
                }
            }
            .positiveText(R.string.dialog_button_confirm)
            .negativeText(R.string.dialog_button_cancel)
            .show()
        dialog.inputEditText?.filters = arrayOf(
            InputFilter.LengthFilter(ExplorerActionProtocol.MAX_ARCHIVE_MUTATION_NAME_LENGTH),
        )
    }

    fun showAddEntriesDialog(
        provider: ArchiveExplorerProvider,
        page: ArchiveExplorerPage,
        selectedItems: List<ArchiveExplorerItem>,
        previousScrollY: Int,
        previousDirsCollapsed: Boolean,
        previousFilesCollapsed: Boolean,
    ) {
        if (
            isMutating ||
            isExtracting ||
            isFilenameReindexing ||
            !provider.canAddEntries ||
            !page.canAddChildren
        ) {
            return
        }
        FileChooserDialogBuilder(host.archiveContext)
            .title(R.string.text_add_files_or_folders)
            .chooseFilesAndDirectories()
            .requireExplicitSelection()
            .multiChoice(ExplorerActionProtocol.MAX_ARCHIVE_INPUT_ROOTS) { selected ->
                if (selected.isEmpty()) {
                    ViewUtils.showToast(
                        host.archiveContext,
                        R.string.error_archive_input_selection_empty,
                    )
                    return@multiChoice
                }
                startMutation(
                    provider = provider,
                    command = ArchiveMutationCommand.AddEntries(
                        parent = page,
                        selectedRoots = selected.map { file -> File(file.path) },
                    ),
                    navigation = mutationNavigationSnapshot(
                        provider,
                        page,
                        selectedItems,
                        previousScrollY,
                        previousDirsCollapsed,
                        previousFilesCollapsed,
                    ),
                )
            }
            .show()
    }

    /** Cancels work tied to the currently displayed archive without cancelling a new open request. */
    fun closeArchiveContent() {
        entryOpenJob?.cancel()
        entryOpenJob = null
        filenameReindexJob?.cancel()
        filenameReindexJob = null
        extractionStartJob?.cancel()
        extractionStartJob = null
        dismissExtractionUi()
        mutationStartJob?.cancel()
        mutationStartJob = null
        mutationRefreshJob?.cancel()
        mutationRefreshJob = null
        dismissMutationUi()
        host.setArchiveBusy(false)
        stateChanged()
    }

    /** Releases every plugin workflow when the Explorer view is detached or changes provider. */
    fun release() {
        cancelOpen()
        closeArchiveContent()
    }

    private fun startArchiveOpenAttempt(
        provider: ExplorerPluginActionProvider,
        uiState: ArchiveOpenUiState,
    ) {
        if (openUiState !== uiState || openJob?.isActive == true) return
        val lifecycleOwner = host.archiveLifecycleOwner ?: run {
            finishOpenUi(uiState)
            return
        }
        openJob = lifecycleOwner.lifecycleScope.launch {
            val openingJob = coroutineContext[Job]
            var connection: ExplorerArchiveSessionConnection? = null
            var options: ExplorerArchiveOpenRequestOptions? = null
            try {
                host.setArchiveBusy(true)
                val requestOptions = uiState.requestOptions()
                options = requestOptions
                connection = provider.openArchive(
                    context = host.archiveContext,
                    surface = uiState.surface,
                    entryPoint = uiState.entryPoint,
                    item = uiState.item,
                    action = uiState.action,
                    options = requestOptions,
                )
                host.onArchiveOpened(connection, uiState.request)
                connection = null
                finishOpenUi(uiState)
            } catch (error: CancellationException) {
                finishOpenUi(uiState)
                throw error
            } catch (error: ExplorerArchiveOpenInteractionException) {
                showOpenPasswordDialog(
                    provider = provider,
                    uiState = uiState,
                    wrongPassword = error.interactionKind == ExplorerArchiveOpenValues.ERROR_WRONG_PASSWORD,
                )
            } catch (error: Throwable) {
                Log.e(LOG_TAG, "Failed to open host archive session", error)
                finishOpenUi(uiState)
                ExplorerActionFailureText.showToast(host.archiveContext, error, uiState.action)
            } finally {
                options?.close()
                connection?.close()
                host.setArchiveBusy(false)
                if (openJob === openingJob) openJob = null
                stateChanged()
            }
        }
        stateChanged()
    }

    private fun showOpenPasswordDialog(
        provider: ExplorerPluginActionProvider,
        uiState: ArchiveOpenUiState,
        wrongPassword: Boolean,
    ) {
        if (openUiState !== uiState) return
        uiState.replacePassword(null)
        val dialog = MaterialDialog.Builder(host.archiveContext)
            .title(R.string.dialog_title_archive_password)
            .content(
                if (wrongPassword) {
                    R.string.error_archive_password_incorrect
                } else {
                    R.string.dialog_message_archive_open_password_required
                },
            )
            .inputType(
                InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            )
            .input(host.archiveContext.getString(R.string.hint_archive_password), "", false) { current, input ->
                val password = input?.let { value -> CharArray(value.length) { index -> value[index] } }
                current.inputEditText?.text?.clear()
                if (openUiState === uiState && password != null && password.isNotEmpty()) {
                    uiState.replacePassword(password)
                    uiState.interactionDialog = null
                    current.dismiss()
                    startArchiveOpenAttempt(provider, uiState)
                }
                password?.fill('\u0000')
            }
            .positiveText(R.string.dialog_button_continue)
            .negativeText(R.string.dialog_button_cancel)
            .onNegative { current, _ ->
                current.inputEditText?.text?.clear()
                uiState.interactionDialog = null
                current.dismiss()
                finishOpenUi(uiState)
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()
        dialog.inputEditText?.filters = arrayOf(
            InputFilter.LengthFilter(ExplorerActionProtocol.MAX_ARCHIVE_PASSWORD_LENGTH),
        )
        uiState.interactionDialog = dialog
    }

    private fun finishOpenUi(uiState: ArchiveOpenUiState) {
        if (openUiState !== uiState) return
        openUiState = null
        uiState.interactionDialog?.inputEditText?.text?.clear()
        uiState.interactionDialog?.dismiss()
        uiState.interactionDialog = null
        uiState.close()
        stateChanged()
    }

    private fun cancelOpen() {
        openJob?.cancel()
        openJob = null
        openUiState?.let(::finishOpenUi)
    }

    private fun reindexFilenameCharset(
        provider: ArchiveExplorerProvider,
        page: ArchiveExplorerPage,
        selectedItems: List<ArchiveExplorerItem>,
        filenameCharsetName: String?,
        previousScrollY: Int,
        previousDirsCollapsed: Boolean,
        previousFilesCollapsed: Boolean,
    ) {
        if (filenameReindexJob?.isActive == true) return
        val lifecycleOwner = host.archiveLifecycleOwner ?: return
        val pageLocator = provider.locatorFor(page)
        val selectionLocators = selectedItems.map(provider::locatorFor)
        host.cancelExplorerRefresh()
        filenameReindexJob = lifecycleOwner.lifecycleScope.launch {
            val reindexingJob = coroutineContext[Job]
            var refreshStarted = false
            try {
                host.setArchiveBusy(true)
                stateChanged()
                val restored = withContext(Dispatchers.IO) {
                    provider.reindexFilenameCharset(filenameCharsetName)
                    val restoredPages = runCatching { provider.restorePage(pageLocator) }
                        .getOrElse { listOf(provider.rootPage) }
                    val restoredSelection = selectionLocators.mapNotNull { locator ->
                        runCatching { provider.restoreItem(locator) }.getOrNull()
                    }
                    Pair(restoredPages, restoredSelection)
                }
                if (!host.isArchiveProviderActive(provider)) return@launch
                val restoredPage = restored.first.last()
                host.applyArchiveReindex(
                    ExplorerArchiveReindexResult(
                        restoredPages = restored.first,
                        restoredSelection = restored.second,
                        exactPageRestored = restoredPage.entryId == pageLocator.lastOrNull(),
                        previousScrollY = previousScrollY,
                        previousDirsCollapsed = previousDirsCollapsed,
                        previousFilesCollapsed = previousFilesCollapsed,
                    ),
                )
                refreshStarted = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (host.isArchiveProviderActive(provider)) {
                    Log.e(LOG_TAG, "Failed to rebuild archive filename index", error)
                    ExplorerActionFailureText.showArchiveToast(host.archiveContext, error.explorerArchiveFailureReason(), ArchiveOperation.REINDEX)
                    host.refreshArchivePage()
                    refreshStarted = true
                }
            } finally {
                if (filenameReindexJob === reindexingJob) filenameReindexJob = null
                if (!refreshStarted) host.setArchiveBusy(false)
                stateChanged()
            }
        }
        stateChanged()
    }

    private fun mutationNavigationSnapshot(
        provider: ArchiveExplorerProvider,
        page: ArchiveExplorerPage,
        selectedItems: List<ArchiveExplorerItem>,
        previousScrollY: Int,
        previousDirsCollapsed: Boolean,
        previousFilesCollapsed: Boolean,
    ) = ArchiveMutationNavigationSnapshot(
        pageLocator = provider.locatorFor(page),
        selectionLocators = selectedItems.map(provider::locatorFor),
        previousScrollY = previousScrollY,
        previousDirsCollapsed = previousDirsCollapsed,
        previousFilesCollapsed = previousFilesCollapsed,
    )

    private fun startMutation(
        provider: ArchiveExplorerProvider,
        command: ArchiveMutationCommand,
        navigation: ArchiveMutationNavigationSnapshot,
    ) {
        if (mutationUiState != null || host.archiveLifecycleOwner == null) return
        val controller = DialogUtils.OperationController()
        val progressSession = DialogUtils.ProgressDialogSession(controller)
        val uiState = ArchiveMutationUiState(
            provider = provider,
            command = command,
            navigation = navigation,
            controller = controller,
            progressSession = progressSession,
        )
        mutationUiState = uiState
        host.cancelExplorerRefresh()
        host.setArchiveBusy(true)
        stateChanged()
        progressSession.scheduleShow(
            MaterialDialog.Builder(host.archiveContext)
                .title(
                    when (command) {
                        is ArchiveMutationCommand.Delete -> R.string.text_deleting
                        is ArchiveMutationCommand.Rename -> R.string.text_rename
                        is ArchiveMutationCommand.CreateDirectory -> R.string.text_new_folder
                        is ArchiveMutationCommand.AddEntries -> R.string.text_add_files_or_folders
                    },
                )
                .content(R.string.text_preparing)
                .progress(true, 0, true)
                .negativeText(R.string.dialog_button_cancel)
                .onNegative { _, _ -> requestMutationCancellation(uiState) }
                .cancelable(false)
                .autoDismiss(false),
        )
        val listener = object : ExplorerArchiveMutationListener {
            override fun onProgress(progress: ExplorerArchiveMutationProgress) {
                host.postArchiveUi { renderMutationProgress(uiState, progress) }
            }

            override fun onCompleted(result: ExplorerArchiveMutationResult) {
                host.postArchiveUi { completeMutation(uiState, result) }
            }

            override fun onFailed(failure: ExplorerArchiveMutationFailure) {
                Log.w(LOG_TAG, "Archive mutation failed (code ${failure.code}): ${failure.message}")
                host.postArchiveUi { failMutation(uiState, failure) }
            }
        }
        val lifecycleOwner = requireNotNull(host.archiveLifecycleOwner)
        mutationStartJob = lifecycleOwner.lifecycleScope.launch {
            val startingJob = coroutineContext[Job]
            try {
                val operationId = withContext(Dispatchers.IO) {
                    when (command) {
                        is ArchiveMutationCommand.Delete ->
                            provider.startDeletion(command.items, listener)
                        is ArchiveMutationCommand.Rename ->
                            provider.startRename(command.item, command.newName, listener)
                        is ArchiveMutationCommand.CreateDirectory ->
                            provider.startCreateDirectory(
                                command.parent,
                                command.newName,
                                listener,
                            )
                        is ArchiveMutationCommand.AddEntries ->
                            provider.startAddEntries(
                                parent = command.parent,
                                selectedRoots = command.selectedRoots,
                                checkCancelled = {
                                    if (controller.cancelled.get()) {
                                        throw InterruptedIOException(
                                            "Archive input scan was cancelled",
                                        )
                                    }
                                },
                                listener = listener,
                            )
                    }
                }
                uiState.operationId = operationId
                if (controller.cancelled.get()) {
                    withContext(Dispatchers.IO) { provider.cancelMutation(operationId) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Log.e(LOG_TAG, "Failed to start host archive mutation", error)
                failMutation(
                    uiState,
                    ExplorerArchiveMutationFailure(
                        if (controller.cancelled.get()) {
                            ExplorerArchiveSessionValues.MUTATION_ERROR_CANCELLED
                        } else {
                            ExplorerArchiveSessionValues.MUTATION_ERROR_UNKNOWN
                        },
                        error.message ?: error.toString(),
                    ),
                    error.explorerArchiveFailureReason(),
                )
            } finally {
                if (mutationStartJob === startingJob) mutationStartJob = null
            }
        }
    }

    private fun requestMutationCancellation(uiState: ArchiveMutationUiState) {
        if (mutationUiState !== uiState) return
        uiState.controller.cancel()
        val operationId = uiState.operationId ?: return
        host.archiveLifecycleOwner?.lifecycleScope?.launch(Dispatchers.IO) {
            runCatching { uiState.provider.cancelMutation(operationId) }
                .onFailure { error -> Log.w(LOG_TAG, "Failed to cancel archive mutation", error) }
        }
    }

    private fun renderMutationProgress(
        uiState: ArchiveMutationUiState,
        progress: ExplorerArchiveMutationProgress,
    ) {
        if (mutationUiState !== uiState) return
        val content = buildList {
            add(
                host.archiveContext.getString(
                    if (progress.phase == ExplorerArchiveSessionValues.MUTATION_PHASE_PREPARING) {
                        R.string.text_preparing
                    } else {
                        R.string.text_processing
                    },
                ),
            )
            progress.currentEntry?.let(::add)
        }.toMutableList()
        uiState.progressSession.setContentThrottled(content)
    }

    private fun completeMutation(
        uiState: ArchiveMutationUiState,
        @Suppress("UNUSED_PARAMETER") result: ExplorerArchiveMutationResult,
    ) {
        if (mutationUiState !== uiState || mutationRefreshJob?.isActive == true) return
        val lifecycleOwner = host.archiveLifecycleOwner ?: run {
            finishMutationUi(uiState)
            return
        }
        mutationRefreshJob = lifecycleOwner.lifecycleScope.launch {
            val refreshingJob = coroutineContext[Job]
            var refreshStarted = false
            try {
                val restored = withContext(Dispatchers.IO) {
                    uiState.provider.reloadAfterMutation()
                    val pages = runCatching {
                        uiState.provider.restorePage(uiState.navigation.pageLocator)
                    }.getOrElse { listOf(uiState.provider.rootPage) }
                    val selection = uiState.navigation.selectionLocators.mapNotNull { locator ->
                        runCatching { uiState.provider.restoreItem(locator) }.getOrNull()
                    }
                    pages to selection
                }
                if (!host.isArchiveProviderActive(uiState.provider)) return@launch
                finishMutationUi(uiState, clearBusy = false)
                host.applyArchiveReindex(
                    ExplorerArchiveReindexResult(
                        restoredPages = restored.first,
                        restoredSelection = restored.second,
                        exactPageRestored =
                            restored.first.last().entryId ==
                                uiState.navigation.pageLocator.lastOrNull(),
                        previousScrollY = uiState.navigation.previousScrollY,
                        previousDirsCollapsed = uiState.navigation.previousDirsCollapsed,
                        previousFilesCollapsed = uiState.navigation.previousFilesCollapsed,
                    ),
                )
                refreshStarted = true
                ViewUtils.showToast(host.archiveContext, R.string.text_operation_is_completed)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (host.isArchiveProviderActive(uiState.provider)) {
                    Log.e(LOG_TAG, "Failed to reload archive after mutation", error)
                    finishMutationUi(uiState)
                    ViewUtils.showToast(host.archiveContext, R.string.error_explorer_action_archive_reload_failed, true)
                    host.refreshArchivePage()
                    refreshStarted = true
                }
            } finally {
                if (mutationRefreshJob === refreshingJob) mutationRefreshJob = null
                if (!refreshStarted && mutationUiState === uiState) finishMutationUi(uiState)
            }
        }
    }

    /** [reason] is that of the failure code, or of the exception that kept the mutation from starting. */
    private fun failMutation(
        uiState: ArchiveMutationUiState,
        failure: ExplorerArchiveMutationFailure,
        reason: ExplorerActionFailureReason? = failure.reason,
    ) {
        if (mutationUiState !== uiState) return
        finishMutationUi(uiState)
        ViewUtils.showToast(
            host.archiveContext,
            if (failure.code == ExplorerArchiveSessionValues.MUTATION_ERROR_CANCELLED) {
                host.archiveContext.getString(R.string.text_operation_aborted)
            } else {
                ExplorerActionFailureText.archiveMessage(host.archiveContext, reason, ArchiveOperation.MODIFY, failure.userMessage)
            },
            failure.code != ExplorerArchiveSessionValues.MUTATION_ERROR_CANCELLED,
        )
    }

    private fun finishMutationUi(
        uiState: ArchiveMutationUiState,
        clearBusy: Boolean = true,
    ) {
        if (mutationUiState !== uiState) return
        mutationUiState = null
        uiState.controller.cancel()
        uiState.progressSession.dismissSafely()
        if (clearBusy) host.setArchiveBusy(false)
        stateChanged()
    }

    private fun dismissMutationUi() {
        val uiState = mutationUiState ?: return
        uiState.controller.cancel()
        finishMutationUi(uiState)
    }

    private fun startExtractionAttempt(uiState: ArchiveExtractionUiState) {
        if (extractionUiState !== uiState || uiState.attempt != null) return
        val lifecycleOwner = host.archiveLifecycleOwner ?: run {
            finishExtractionUi(uiState)
            return
        }
        val controller = DialogUtils.OperationController()
        val progressSession = DialogUtils.ProgressDialogSession(controller)
        val attempt = ArchiveExtractionAttempt(controller, progressSession)
        uiState.attempt = attempt

        progressSession.scheduleShow(
            MaterialDialog.Builder(host.archiveContext)
                .title(R.string.text_extracting_archive)
                .content(R.string.text_preparing_archive_extraction)
                .progress(false, DialogUtils.PROGRESS_MAX_LARGE, true)
                .negativeText(R.string.dialog_button_cancel)
                .onNegative { _, _ -> requestExtractionCancellation(uiState, attempt) }
                .cancelable(false)
                .autoDismiss(false),
        )

        val listener = object : ExplorerArchiveExtractionListener {
            override fun onProgress(progress: ExplorerArchiveExtractionProgress) {
                host.postArchiveUi { renderExtractionProgress(uiState, attempt, progress) }
            }

            override fun onCompleted(result: ExplorerArchiveExtractionResult) {
                host.postArchiveUi { completeExtraction(uiState, attempt, result) }
            }

            override fun onFailed(failure: ExplorerArchiveExtractionFailure) {
                Log.w(LOG_TAG, "Archive extraction failed (code ${failure.code}): ${failure.message}")
                host.postArchiveUi { failExtraction(uiState, attempt, failure) }
            }
        }
        extractionStartJob = lifecycleOwner.lifecycleScope.launch {
            val startingJob = coroutineContext[Job]
            var options: ExplorerArchiveExtractionRequestOptions? = null
            try {
                val requestOptions = uiState.requestOptions()
                options = requestOptions
                val operationId = withContext(Dispatchers.IO) {
                    uiState.provider.startExtraction(uiState.items, requestOptions, listener)
                }
                attempt.operationId = operationId
                if (controller.cancelled.get()) {
                    withContext(Dispatchers.IO) { uiState.provider.cancelExtraction(operationId) }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Log.e(LOG_TAG, "Failed to start host archive extraction", error)
                failExtraction(
                    uiState,
                    attempt,
                    ExplorerArchiveExtractionFailure(
                        ExplorerArchiveSessionValues.EXTRACTION_ERROR_UNKNOWN,
                        error.message ?: error.toString(),
                    ),
                    error.explorerArchiveFailureReason(),
                )
            } finally {
                options?.close()
                if (extractionStartJob === startingJob) extractionStartJob = null
            }
        }
    }

    private fun requestExtractionCancellation(
        uiState: ArchiveExtractionUiState,
        attempt: ArchiveExtractionAttempt,
    ) {
        if (extractionUiState !== uiState || uiState.attempt !== attempt) return
        attempt.controller.cancel()
        attempt.progressSession.setContentThrottled(
            mutableListOf(host.archiveContext.getString(R.string.text_cancelling_archive_extraction)),
        )
        val operationId = attempt.operationId ?: return
        host.archiveLifecycleOwner?.lifecycleScope?.launch(Dispatchers.IO) {
            runCatching { uiState.provider.cancelExtraction(operationId) }
                .onFailure { error -> Log.w(LOG_TAG, "Failed to cancel archive extraction", error) }
        }
    }

    private fun renderExtractionProgress(
        uiState: ArchiveExtractionUiState,
        attempt: ArchiveExtractionAttempt,
        progress: ExplorerArchiveExtractionProgress,
    ) {
        if (extractionUiState !== uiState || uiState.attempt !== attempt) return
        val content = when (progress.phase) {
            ExplorerArchiveSessionValues.EXTRACTION_PHASE_PREPARING ->
                mutableListOf(host.archiveContext.getString(R.string.text_preparing_archive_extraction))
            ExplorerArchiveSessionValues.EXTRACTION_PHASE_EXTRACTING -> buildList {
                add(
                    host.archiveContext.getString(
                        R.string.text_archive_extraction_progress,
                        progress.completedEntries,
                        progress.totalEntries,
                    ),
                )
                progress.currentEntry?.let(::add)
            }.toMutableList()
            ExplorerArchiveSessionValues.EXTRACTION_PHASE_COMMITTING ->
                mutableListOf(host.archiveContext.getString(R.string.text_committing_archive_extraction))
            ExplorerArchiveSessionValues.EXTRACTION_PHASE_CLEANING_UP ->
                mutableListOf(host.archiveContext.getString(R.string.text_cleaning_archive_extraction))
            else -> return
        }
        attempt.progressSession.setContentThrottled(content)
        if (progress.totalBytes > 0L) {
            attempt.progressSession.setProgressThrottled(progress.bytesWritten, progress.totalBytes)
        }
    }

    private fun completeExtraction(
        uiState: ArchiveExtractionUiState,
        attempt: ArchiveExtractionAttempt,
        result: ExplorerArchiveExtractionResult,
    ) {
        if (extractionUiState !== uiState || uiState.attempt !== attempt) return
        finishExtractionUi(uiState)
        ViewUtils.showToast(
            host.archiveContext,
            host.archiveContext.getString(R.string.text_archive_extraction_completed, result.outputDisplayPath),
        )
    }

    /**
     * Tells the explorers that the destination directory changed, so that a pane showing it lists the extracted entries,
     * or no longer lists the partial ones (docs/multi-column/ROADMAP.md T13, T54). Called by [finishExtractionUi], so every
     * end of an extraction does it: completed, failed, cancelled, or cancelled in a question such as the password. The panes
     * compare paths as strings, so the directory is told both as picked and as its canonical path, which differ when the
     * pick went through a link (such as /sdcard, or /data/user/0 for /data/data).
     * zh-CN: 告知各文件管理器目标目录已变化, 使显示该目录的栏列出解压出的条目, 或不再列出未完成的条目 (docs/multi-column/ROADMAP.md
     * T13, T54). 由 [finishExtractionUi] 调用, 所以解压的每种结束都会告知: 完成, 失败, 取消, 以及在密码等询问中取消. 各栏按字符串比较路径,
     * 所以选中时的路径与规范路径都会告知, 二者在经由链接选择时不同 (例如 /sdcard, 或指向 /data/data 的 /data/user/0).
     */
    private fun notifyDestinationChanged(uiState: ArchiveExtractionUiState) {
        listOf(uiState.destinationDirectory.path, uiState.chosenDirectoryPath).distinct().forEach { path ->
            Explorers.workspace().notifyChildrenChanged(ExplorerDirPage(ScriptFile(path), null))
        }
    }

    /** [reason] is that of the failure code, or of the exception that kept the extraction from starting. */
    private fun failExtraction(
        uiState: ArchiveExtractionUiState,
        attempt: ArchiveExtractionAttempt,
        failure: ExplorerArchiveExtractionFailure,
        reason: ExplorerActionFailureReason? = failure.reason,
    ) {
        if (extractionUiState !== uiState || uiState.attempt !== attempt) return
        if (
            failure.code == ExplorerArchiveSessionValues.EXTRACTION_ERROR_INTERACTION_REQUIRED &&
            failure.interactionKind != ExplorerArchiveSessionValues.EXTRACTION_INTERACTION_NONE
        ) {
            finishExtractionAttempt(uiState, attempt)
            showExtractionInteraction(uiState, failure.interactionKind)
            return
        }
        finishExtractionUi(uiState)
        val message = when (failure.code) {
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_CANCELLED ->
                host.archiveContext.getString(R.string.text_archive_extraction_cancelled)
            ExplorerArchiveSessionValues.EXTRACTION_ERROR_INTERACTION_REQUIRED ->
                host.archiveContext.getString(R.string.error_archive_extraction_requires_interaction)
            else -> ExplorerActionFailureText.archiveMessage(host.archiveContext, reason, ArchiveOperation.EXTRACT, failure.userMessage)
        }
        ViewUtils.showToast(
            host.archiveContext,
            message,
            failure.code != ExplorerArchiveSessionValues.EXTRACTION_ERROR_CANCELLED,
        )
    }

    private fun showExtractionInteraction(uiState: ArchiveExtractionUiState, interactionKind: Int) {
        if (extractionUiState !== uiState) return
        when (interactionKind) {
            ExplorerArchiveSessionValues.EXTRACTION_INTERACTION_PASSWORD_REQUIRED,
            ExplorerArchiveSessionValues.EXTRACTION_INTERACTION_WRONG_PASSWORD,
            -> showExtractionPasswordDialog(
                uiState,
                wrongPassword = interactionKind == ExplorerArchiveSessionValues.EXTRACTION_INTERACTION_WRONG_PASSWORD,
            )
            ExplorerArchiveSessionValues.EXTRACTION_INTERACTION_UNSAFE_PATHS ->
                showExtractionConfirmation(
                    uiState,
                    R.string.dialog_title_archive_unsafe_paths,
                    R.string.dialog_message_archive_skip_unsafe_paths,
                ) { uiState.skipUnsafePaths = true }
            ExplorerArchiveSessionValues.EXTRACTION_INTERACTION_RESOURCE_BUDGET ->
                showExtractionConfirmation(
                    uiState,
                    R.string.dialog_title_archive_resource_budget,
                    R.string.dialog_message_archive_resource_budget,
                ) { uiState.allowResourceBudgetOverride = true }
            else -> {
                finishExtractionUi(uiState)
                ViewUtils.showToast(
                    host.archiveContext,
                    R.string.error_archive_extraction_requires_interaction,
                    true,
                )
            }
        }
    }

    private fun showExtractionPasswordDialog(
        uiState: ArchiveExtractionUiState,
        wrongPassword: Boolean,
    ) {
        uiState.replacePassword(null)
        val dialog = MaterialDialog.Builder(host.archiveContext)
            .title(R.string.dialog_title_archive_password)
            .content(
                if (wrongPassword) {
                    R.string.error_archive_password_incorrect
                } else {
                    R.string.dialog_message_archive_password_required
                },
            )
            .inputType(
                InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            )
            .input(host.archiveContext.getString(R.string.hint_archive_password), "", false) { current, input ->
                val password = input?.let { value -> CharArray(value.length) { index -> value[index] } }
                current.inputEditText?.text?.clear()
                if (extractionUiState === uiState && password != null && password.isNotEmpty()) {
                    uiState.replacePassword(password)
                    uiState.interactionDialog = null
                    current.dismiss()
                    startExtractionAttempt(uiState)
                }
                password?.fill('\u0000')
            }
            .positiveText(R.string.dialog_button_continue)
            .negativeText(R.string.dialog_button_cancel)
            .onNegative { current, _ ->
                current.inputEditText?.text?.clear()
                uiState.interactionDialog = null
                current.dismiss()
                finishExtractionUi(uiState)
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()
        dialog.inputEditText?.filters = arrayOf(
            InputFilter.LengthFilter(ExplorerActionProtocol.MAX_ARCHIVE_PASSWORD_LENGTH),
        )
        uiState.interactionDialog = dialog
    }

    private fun showExtractionConfirmation(
        uiState: ArchiveExtractionUiState,
        title: Int,
        message: Int,
        confirm: () -> Unit,
    ) {
        val dialog = MaterialDialog.Builder(host.archiveContext)
            .title(title)
            .content(message)
            .positiveText(R.string.dialog_button_continue)
            .negativeText(R.string.dialog_button_cancel)
            .onPositive { current, _ ->
                if (extractionUiState === uiState) {
                    confirm()
                    uiState.interactionDialog = null
                    current.dismiss()
                    startExtractionAttempt(uiState)
                }
            }
            .onNegative { current, _ ->
                uiState.interactionDialog = null
                current.dismiss()
                finishExtractionUi(uiState)
            }
            .cancelable(false)
            .autoDismiss(false)
            .show()
        uiState.interactionDialog = dialog
    }

    private fun finishExtractionAttempt(
        uiState: ArchiveExtractionUiState,
        attempt: ArchiveExtractionAttempt,
    ) {
        if (uiState.attempt !== attempt) return
        uiState.attempt = null
        attempt.progressSession.dismissImmediately()
    }

    private fun finishExtractionUi(uiState: ArchiveExtractionUiState) {
        if (extractionUiState !== uiState) return
        extractionUiState = null
        uiState.attempt?.let { attempt ->
            attempt.controller.cancel()
            attempt.progressSession.dismissSafely()
        }
        uiState.attempt = null
        uiState.interactionDialog?.inputEditText?.text?.clear()
        uiState.interactionDialog?.dismiss()
        uiState.interactionDialog = null
        uiState.close()
        notifyDestinationChanged(uiState)
        stateChanged()
    }

    private fun dismissExtractionUi() {
        val uiState = extractionUiState ?: return
        uiState.attempt?.controller?.cancel()
        finishExtractionUi(uiState)
    }

    private fun stateChanged() = host.onArchiveWorkflowStateChanged()

    private class ArchiveOpenUiState(
        val request: ExplorerArchiveOpenRequest,
    ) : AutoCloseable {
        val surface: ExplorerSurface get() = request.surface
        val entryPoint: ExplorerActionEntryPoint get() = request.entryPoint
        val item: ExplorerItem get() = request.item
        val action: ResolvedExplorerAction get() = request.action

        var interactionDialog: MaterialDialog? = null
        private var passwordValue: CharArray? = null

        @Synchronized
        fun replacePassword(password: CharArray?) {
            passwordValue?.fill('\u0000')
            passwordValue = password?.takeIf(CharArray::isNotEmpty)?.clone()
        }

        @Synchronized
        fun requestOptions(): ExplorerArchiveOpenRequestOptions {
            val password = passwordValue?.clone()
            return try {
                ExplorerArchiveOpenRequestOptions(password)
            } finally {
                password?.fill('\u0000')
            }
        }

        @Synchronized
        override fun close() {
            passwordValue?.fill('\u0000')
            passwordValue = null
        }
    }

    private class ArchiveExtractionAttempt(
        val controller: DialogUtils.OperationController,
        val progressSession: DialogUtils.ProgressDialogSession,
    ) {
        @Volatile
        var operationId: String? = null
    }

    private class ArchiveExtractionUiState(
        val provider: ArchiveExplorerProvider,
        val items: List<ArchiveExplorerItem>,
        val destinationDirectory: File,
        /** The directory as picked in the chooser, before [File.getCanonicalFile]. zh-CN: 选择对话框中选中的目录, 未经规范化. */
        val chosenDirectoryPath: String,
    ) : AutoCloseable {
        var attempt: ArchiveExtractionAttempt? = null
        var interactionDialog: MaterialDialog? = null
        var skipUnsafePaths: Boolean = false
        var allowResourceBudgetOverride: Boolean = false
        private var passwordValue: CharArray? = null

        @Synchronized
        fun replacePassword(password: CharArray?) {
            passwordValue?.fill('\u0000')
            passwordValue = password?.takeIf(CharArray::isNotEmpty)?.clone()
        }

        @Synchronized
        fun requestOptions(): ExplorerArchiveExtractionRequestOptions {
            val password = passwordValue?.clone()
            return try {
                ExplorerArchiveExtractionRequestOptions(
                    password = password,
                    skipUnsafePaths = skipUnsafePaths,
                    allowResourceBudgetOverride = allowResourceBudgetOverride,
                    destinationDirectory = destinationDirectory,
                )
            } finally {
                password?.fill('\u0000')
            }
        }

        @Synchronized
        override fun close() {
            passwordValue?.fill('\u0000')
            passwordValue = null
        }
    }

    private sealed interface ArchiveMutationCommand {
        data class Delete(val items: List<ArchiveExplorerItem>) : ArchiveMutationCommand
        data class Rename(
            val item: ArchiveExplorerItem,
            val newName: String,
        ) : ArchiveMutationCommand
        data class CreateDirectory(
            val parent: ArchiveExplorerPage,
            val newName: String,
        ) : ArchiveMutationCommand
        data class AddEntries(
            val parent: ArchiveExplorerPage,
            val selectedRoots: List<File>,
        ) : ArchiveMutationCommand
    }

    private data class ArchiveMutationNavigationSnapshot(
        val pageLocator: List<String>,
        val selectionLocators: List<List<String>>,
        val previousScrollY: Int,
        val previousDirsCollapsed: Boolean,
        val previousFilesCollapsed: Boolean,
    )

    private class ArchiveMutationUiState(
        val provider: ArchiveExplorerProvider,
        val command: ArchiveMutationCommand,
        val navigation: ArchiveMutationNavigationSnapshot,
        val controller: DialogUtils.OperationController,
        val progressSession: DialogUtils.ProgressDialogSession,
    ) {
        @Volatile
        var operationId: String? = null
    }

    private companion object {
        private const val LOG_TAG = "ExplorerArchive"
        private const val MAX_ARCHIVE_IMAGE_PREVIEW_BYTES = 256L * 1024L * 1024L
        private const val MAX_ARCHIVE_MEDIA_PREVIEW_BYTES = 512L * 1024L * 1024L
    }
}

/**
 * The dialog that chooses the encoding of the file names in an archive, without its confirm action; the choices in the
 * theme color (docs/multi-column/ROADMAP.md P7.2).
 * zh-CN: 选择压缩包内文件名编码的对话框, 不含确认操作; 选项使用主题色 (docs/multi-column/ROADMAP.md P7.2).
 */
internal fun filenameEncodingDialog(context: Context, choices: List<String>, selectedIndex: Int): MaterialDialog.Builder =
    MaterialDialog.Builder(context)
        .title(R.string.text_file_encoding)
        .items(choices)
        .itemsCallbackSingleChoice(selectedIndex) { _, _, _, _ -> true }
        .choiceWidgetThemeColor()
        .negativeText(R.string.dialog_button_cancel)
        .positiveText(R.string.dialog_button_confirm)
