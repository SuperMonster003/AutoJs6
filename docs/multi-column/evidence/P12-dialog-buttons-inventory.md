Builder constructions: 511 in 191 files; buttons: 923; calls that belong to no dialog: 0.

| Color in the source | Buttons of the dialog | positive | negative (Cancel) | negative (other) | neutral |
|---|---|---:|---:|---:|---:|
| none | one | 27 | 17 | 5 | 3 |
| none | two or more | 56 | 62 | 15 | 18 |
| `dialog_button_default` | one | 51 | 8 | 14 | 2 |
| `dialog_button_default` | two or more | 24 | 174 | 32 | 10 |
| another color | one | 18 | 4 | 11 | 2 |
| another color | two or more | 255 | 8 | 21 | 86 |

Buttons without a color: 203 (editor 13, host 168, library 17, script 5).

Negative button of several that is not Cancel (no color): 15

- A/core/plugin/center/PluginInfoDialogManager.kt:186 negative `dialog_button_dismiss`
- A/ui/common/ScriptOperations.java:218 negative `dialog_button_back`
- A/ui/edit/editor/service/EditorFileService.kt:222 negative `text_privileged_backups`
- A/ui/explorer/PrivilegedBackupUi.kt:368 negative `dialog_button_close`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:507 negative `dialog_button_dismiss`
- A/ui/project/BuildActivity.java:3238 negative `""`
- A/ui/settings/AboutActivity.kt:173 negative `dialog_button_dismiss`
- A/ui/shortcut/ShortcutBackupActivity.kt:316 negative `if (restoring) R.string.text_skip else R.string.dialog_bu...`
- A/ui/shortcut/ShortcutBackupActivity.kt:389 negative `text_stop`
- M/inrt/launch/AssetsProjectLauncher.kt:145 negative `text_exit`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/color/ColorChooserDialog.java:352 negative `builder.cancelBtn`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:120 negative `getBuilder().cancelButton`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialDialogPreference.java:85 negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialEditTextPreference.java:128 negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialMultiSelectListPreference.java:88 negative `getNegativeButtonText()`

Cancel that is not the negative button (no color): 0


Negative button alone (no color): 22

- A/core/plugin/center/PluginInfoDialogManager.kt:132 negative `dialog_button_dismiss`
- A/ui/accessibility/RootManagerAppsDialog.kt:182 negative `dialog_button_cancel`
- A/ui/edit/EditorView.kt:6027 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:713 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:928 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerCrossPaneTransfer.kt:135 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerDirectoryAccessUi.kt:127 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerPdfSearchableUi.kt:208 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerShortcutPageView.kt:309 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:272 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:284 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:324 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:338 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:193 negative `dialog_button_cancel`
- A/ui/floating/codegen/ModelTransferDialog.kt:79 negative `dialog_button_cancel`
- A/ui/settings/ExplorerMenuCustomizationFragment.kt:240 negative `dialog_button_cancel`
- A/ui/settings/WorkingDirectoryPreference.kt:89 negative `dialog_button_back`
- A/ui/settings/codegen/CodeGenModelsActivity.kt:296 negative `text_close`
- A/ui/settings/codegen/CodeGenModelsActivity.kt:523 negative `dialog_button_cancel`
- A/ui/shortcut/ShortcutBackupActivity.kt:295 negative `dialog_button_cancel`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FileChooserDialog.java:172 negative `getBuilder().cancelButton`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialListPreference.java:107 negative `getNegativeButtonText()`

Neutral button (no color): 21

- A/app/tool/McpServerTool.kt:128 neutral `text_go_to_settings`
- A/external/open/ImportProjectIntentActivity.kt:49 neutral `dialog_button_save_as`
- A/theme/preference/MaterialDialogPreference.kt:126 neutral `neutralTextShort!! / it`
- A/ui/edit/EditActivity.kt:621 neutral `dialog_button_back`
- A/ui/edit/editor/service/EditorFileService.kt:227 neutral `text_copy_all`
- A/ui/explorer/ExplorerDirectoryAccessUi.kt:446 neutral `text_copy_path`
- A/ui/explorer/PrivilegedBackupUi.kt:175 neutral `text_explorer_access_mode`
- A/ui/explorer/PrivilegedBackupUi.kt:373 neutral `text_explorer_access_mode / text_explorer_access_mode`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:444 neutral `text_explorer_access_options`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:508 neutral `text_explorer_access_options`
- A/ui/floating/codegen/ModelDuplicateDialog.kt:57 neutral `text_codegen_model_keep_both`
- A/ui/main/drawer/DrawerFragment.kt:322 neutral `text_settings`
- A/ui/main/drawer/DrawerFragment.kt:457 neutral `text_settings`
- A/ui/project/BuildActivity.java:3237 neutral `""`
- A/ui/shortcut/ShortcutBackupActivity.kt:262 neutral `shortcut_backup_ignore`
- A/ui/shortcut/ShortcutBackupActivity.kt:311 neutral `dialog_button_use_default`
- M/app/tool/DebugAdapterTool.kt:116 neutral `text_go_to_settings`
- M/app/tool/DebugAdapterTool.kt:154 neutral `text_settings`
- M/permission/LocalNetworkPermission.kt:112 neutral `dialog_button_system_settings`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/color/ColorChooserDialog.java:354 neutral `builder.allowUserCustom ? builder.customBtn : 0`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:122 neutral `getBuilder().newFolderButton`

Text decided at run time (no color): 21

- A/app/tool/McpServerTool.kt:122 positive `positive`
- A/theme/preference/MaterialDialogPreference.kt:126 neutral `neutralTextShort!! / it`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:510 positive `if (previous == null) R.string.text_refresh else R.string...`
- A/ui/project/BuildActivity.java:3238 negative `""`
- A/ui/project/BuildActivity.java:3237 neutral `""`
- A/ui/shortcut/ShortcutBackupActivity.kt:316 negative `if (restoring) R.string.text_skip else R.string.dialog_bu...`
- M/app/tool/DebugAdapterTool.kt:111 positive `positive`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/color/ColorChooserDialog.java:353 positive `builder.doneBtn`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/color/ColorChooserDialog.java:352 negative `builder.cancelBtn`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/color/ColorChooserDialog.java:354 neutral `builder.allowUserCustom ? builder.customBtn : 0`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FileChooserDialog.java:172 negative `getBuilder().cancelButton`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:119 positive `getBuilder().chooseButton`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:120 negative `getBuilder().cancelButton`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:122 neutral `getBuilder().newFolderButton`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialDialogPreference.java:84 positive `getPositiveButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialDialogPreference.java:85 negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialEditTextPreference.java:127 positive `getPositiveButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialEditTextPreference.java:128 negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialListPreference.java:107 negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialMultiSelectListPreference.java:89 positive `getPositiveButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialMultiSelectListPreference.java:88 negative `getNegativeButtonText()`

Button shown under a condition (no color): 10

- A/app/tool/McpServerTool.kt:128 neutral `text_go_to_settings`
- A/core/plugin/python/PythonInteractiveInput.kt:248 positive `dialog_button_confirm / dialog_button_confirm / dialog_button_confirm`
- A/core/plugin/python/PythonInteractiveInput.kt:257 negative `dialog_button_cancel / dialog_button_cancel / dialog_button_cancel`
- A/theme/preference/MaterialDialogPreference.kt:126 neutral `neutralTextShort!! / it`
- A/ui/devplugin/ServerModeStartFailureDialog.kt:41 positive `dialog_button_authorize / dialog_button_retry / dialog_button_retry`
- A/ui/explorer/PrivilegedBackupUi.kt:373 neutral `text_explorer_access_mode / text_explorer_access_mode`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:444 neutral `text_explorer_access_options`
- M/app/tool/DebugAdapterTool.kt:116 neutral `text_go_to_settings`
- M/app/tool/DebugAdapterTool.kt:166 positive `text_go_to_settings`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:122 neutral `getBuilder().newFolderButton`

Dialogs with a button without a color (`*` has a color, `?` is shown under a condition):

- A/app/tool/JsonSocketClientTool.kt:322 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/app/tool/McpServerTool.kt:119 positive `positive`, negative `dialog_button_cancel`, neutral `text_go_to_settings`?
- A/core/debug/ui/DebugRun.kt:79 positive `text_run_directly`, negative `dialog_button_cancel`
- A/core/plugin/center/PluginCenterFragment.kt:602 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/core/plugin/center/PluginCenterItem.kt:134 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/core/plugin/center/PluginInfoDialogManager.kt:124 [InfoDialog] negative `dialog_button_dismiss`
- A/core/plugin/center/PluginInfoDialogManager.kt:178 [InfoDialog] negative `dialog_button_dismiss`, neutral `dialog_button_release_history`*
- A/core/plugin/center/PluginInfoDialogManager.kt:664 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/core/plugin/center/PluginInfoDialogManager.kt:807 positive `dialog_button_dismiss`
- A/core/plugin/center/PluginInstallActions.kt:38 positive `dialog_button_dismiss`
- A/core/plugin/center/PluginInstaller.kt:100 positive `dialog_button_dismiss`
- A/core/plugin/center/PluginNativeAlignmentPrompt.kt:20 positive `dialog_button_continue`, negative `dialog_button_cancel`
- A/core/plugin/center/PluginSettingsFragment.kt:1034 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/core/plugin/center/batch/PluginBatchInstaller.kt:254 positive `dialog_button_dismiss`
- A/core/plugin/python/PythonInteractiveInput.kt:204 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/core/plugin/python/PythonInteractiveInput.kt:240 positive `dialog_button_confirm / dialog_button_confirm / dialog_button_confirm`?, negative `dialog_button_cancel / dialog_button_cancel / dialog_button_cancel`?
- A/external/open/ImportProjectIntentActivity.kt:45 positive `text_overwrite`, negative `dialog_button_cancel`, neutral `dialog_button_save_as`
- A/network/UpdateChecker.java:865 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/theme/preference/MaterialDialogPreference.kt:124 [builder] neutral `neutralTextShort!! / it`?
- A/ui/accessibility/RootManagerAppsDialog.kt:179 negative `dialog_button_cancel`
- A/ui/common/ScriptOperations.java:169 positive `dialog_button_confirm`*, negative `dialog_button_cancel`, neutral `dialog_button_default_prefix`*
- A/ui/common/ScriptOperations.java:200 positive `dialog_button_confirm`*, negative `dialog_button_back`
- A/ui/common/ScriptOperations.java:353 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/common/ScriptOperations.java:620 positive `dialog_button_dismiss`
- A/ui/common/ScriptOperations.java:663 positive `dialog_button_dismiss`
- A/ui/common/ScriptOperations.java:861 positive `dialog_button_dismiss`
- A/ui/common/ScriptOperations.java:1247 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/common/ScriptOperations.java:1282 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/devplugin/ServerModeStartFailureDialog.kt:34 positive `dialog_button_authorize / dialog_button_retry / dialog_button_retry`?, negative `dialog_button_cancel`
- A/ui/edit/EditActivity.kt:618 positive `text_save_and_exit`*, negative `text_exit_directly`*, neutral `dialog_button_back`
- A/ui/edit/EditorMenu.java:436 [FindOrReplaceDialogBuilder] positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/edit/EditorView.kt:4949 positive `dialog_button_confirm`
- A/ui/edit/EditorView.kt:6008 negative `dialog_button_cancel`
- A/ui/edit/EditorView.kt:6191 positive `dialog_button_save_as`*, negative `dialog_button_cancel`
- A/ui/edit/EditorView.kt:6246 positive `dialog_button_reload`, negative `dialog_button_cancel`
- A/ui/edit/EditorView.kt:6265 [FindOrReplaceDialogBuilder] positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/edit/FindOrReplaceDialogBuilder.kt:24 [FindOrReplaceDialogBuilder] positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/edit/editor/service/EditorFileService.kt:218 positive `dialog_button_dismiss`, negative `text_privileged_backups`, neutral `text_copy_all`
- A/ui/edit/keyboard/SymbolsSettingsActivity.kt:770 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/edit/keyboard/SymbolsSettingsActivity.kt:915 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:311 positive `text_delete`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:343 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:387 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:549 positive `dialog_button_continue`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:702 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:924 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:1125 positive `dialog_button_continue`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:1173 positive `dialog_button_continue`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerArchiveCoordinator.kt:1361 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerCrossPaneTransfer.kt:107 positive `dialog_button_dismiss`
- A/ui/explorer/ExplorerCrossPaneTransfer.kt:130 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerDirectoryAccessUi.kt:124 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerDirectoryAccessUi.kt:438 positive `dialog_button_dismiss`, neutral `text_copy_path`
- A/ui/explorer/ExplorerPathMenu.kt:751 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerPdfSearchableUi.kt:200 negative `dialog_button_cancel`
- A/ui/explorer/ExplorerPdfSearchableUi.kt:397 positive `dialog_button_close`
- A/ui/explorer/ExplorerShortcutPageView.kt:240 positive `dialog_button_dismiss`
- A/ui/explorer/ExplorerShortcutPageView.kt:249 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/explorer/ExplorerShortcutPageView.kt:296 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:93 positive `dialog_button_close`
- A/ui/explorer/PrivilegedBackupUi.kt:163 positive `dialog_button_close`, neutral `text_explorer_access_mode`
- A/ui/explorer/PrivilegedBackupUi.kt:195 positive `text_restore`*, negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:220 positive `text_delete`*, negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:238 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:265 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:277 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:287 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:306 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:329 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedBackupUi.kt:365 positive `text_refresh`, negative `dialog_button_close`, neutral `text_explorer_access_mode / text_explorer_access_mode`?
- A/ui/explorer/PrivilegedBackupUi.kt:385 positive `dialog_button_close`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:171 positive `text_open`*, negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:189 negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:293 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:317 positive `text_delete`*, negative `dialog_button_cancel`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:372 positive `dialog_button_dismiss`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:439 positive `dialog_button_dismiss`, neutral `text_explorer_access_options`?
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:473 positive `dialog_button_dismiss`
- A/ui/explorer/PrivilegedExplorerOperationsController.kt:504 positive `if (previous == null) R.string.text_refresh else R.string...`, negative `dialog_button_dismiss`, neutral `text_explorer_access_options`
- A/ui/floating/codegen/ModelDuplicateDialog.kt:28 [modelDialogBuilder] positive `text_codegen_model_replace`, negative `dialog_button_cancel`, neutral `text_codegen_model_keep_both`
- A/ui/floating/codegen/ModelDuplicateDialog.kt:72 [modelDialogBuilder] positive `text_codegen_model_got_it`
- A/ui/floating/codegen/ModelTransferDialog.kt:36 [modelDialogBuilder] negative `dialog_button_cancel`
- A/ui/main/drawer/DrawerFragment.kt:322 [onTitleContainerClickListener {}] neutral `text_settings`
- A/ui/main/drawer/DrawerFragment.kt:448 [McpServerTool] neutral `text_settings`
- A/ui/main/scripts/MediaInfoDialogManager.kt:50 [InfoDialog] positive `ellipsis_six`*, negative `text_cancel`, neutral `ellipsis_six`*
- A/ui/project/BuildActivity.java:3234 positive `dialog_button_abort`*, negative `""`, neutral `""`
- A/ui/settings/AboutActivity.kt:164 negative `dialog_button_dismiss`, neutral `dialog_button_copy`*
- A/ui/settings/ExplorerMenuCustomizationFragment.kt:81 positive `dialog_button_close`
- A/ui/settings/ExplorerMenuCustomizationFragment.kt:233 negative `dialog_button_cancel`
- A/ui/settings/ExplorerMenuCustomizationFragment.kt:245 positive `android:ok`, negative `dialog_button_cancel`
- A/ui/settings/ExplorerMenuCustomizationFragment.kt:263 positive `android:ok`, negative `dialog_button_cancel`
- A/ui/settings/ExplorerMenuCustomizationFragment.kt:276 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/settings/ExplorerMenuCustomizationFragment.kt:289 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/settings/ExplorerPaneStartDirectoryPreference.kt:252 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/settings/McpServerSettingsLauncher.kt:40 positive `text_plugin_center`, negative `dialog_button_cancel`
- A/ui/settings/ThreeStoveAgentGuide.kt:65 positive `dialog_button_confirm`, negative `dialog_button_cancel`
- A/ui/settings/ThreeStoveAgentLauncher.kt:28 positive `text_plugin_center`, negative `dialog_button_cancel`
- A/ui/settings/WorkingDirectoryPreference.kt:74 positive `dialog_button_confirm`*, negative `dialog_button_cancel`, neutral `dialog_button_history`*
- A/ui/settings/WorkingDirectoryPreference.kt:82 negative `dialog_button_back`
- A/ui/settings/WorkingDirectoryPreference.kt:123 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- A/ui/settings/codegen/CodeGenModelsActivity.kt:293 [modelDialogBuilder] negative `text_close`
- A/ui/settings/codegen/CodeGenModelsActivity.kt:319 [modelDialogBuilder] positive `text_delete`, negative `dialog_button_cancel`
- A/ui/settings/codegen/CodeGenModelsActivity.kt:340 [modelDialogBuilder] positive `text_close`
- A/ui/settings/codegen/CodeGenModelsActivity.kt:520 [modelDialogBuilder] negative `dialog_button_cancel`
- A/ui/settings/codegen/CodeGenModelsActivity.kt:621 [modelDialogBuilder] positive `text_close`
- A/ui/shortcut/ShortcutBackupActivity.kt:247 positive `dialog_button_restore`, negative `dialog_button_cancel`, neutral `shortcut_backup_ignore`
- A/ui/shortcut/ShortcutBackupActivity.kt:287 negative `dialog_button_cancel`
- A/ui/shortcut/ShortcutBackupActivity.kt:302 positive `text_select_icon`, negative `if (restoring) R.string.text_skip else R.string.dialog_bu...`, neutral `dialog_button_use_default`
- A/ui/shortcut/ShortcutBackupActivity.kt:385 positive `text_skip`, negative `text_stop`
- A/ui/widget/ColumnsDialog.kt:88 positive `dialog_button_close`
- A/util/UpdateUtils.kt:106 positive `dialog_button_confirm`*, negative `dialog_button_cancel`
- M/app/tool/DebugAdapterTool.kt:108 positive `positive`, negative `dialog_button_cancel`, neutral `text_go_to_settings`?
- M/app/tool/DebugAdapterTool.kt:153 [builder] positive `text_go_to_settings`?, neutral `text_settings`
- M/core/console/ConsoleSettingsDialog.kt:135 positive `dialog_button_confirm`, negative `dialog_button_cancel`*
- M/core/plugin/center/PluginLocalNetworkPermission.kt:47 positive `dialog_button_authorize`, negative `dialog_button_cancel`
- M/core/plugin/center/PluginStorageAccessActivity.kt:20 positive `dialog_button_authorize`, negative `dialog_button_cancel`
- M/inrt/launch/AssetsProjectLauncher.kt:141 positive `text_download`, negative `text_exit`
- M/permission/LocalNetworkPermission.kt:82 positive `dialog_button_continue`, negative `dialog_button_cancel`
- M/permission/LocalNetworkPermission.kt:107 positive `dialog_button_revoke_and_exit`, negative `dialog_button_cancel`, neutral `dialog_button_system_settings`
- M/permission/LocalNetworkPermission.kt:176 positive `dialog_button_system_settings`, negative `dialog_button_cancel`
- M/runtime/api/Dialogs.java:46 [dialogBuilder] positive `dialog_button_dismiss`
- M/runtime/api/Dialogs.java:58 [dialogBuilder] positive `dialog_button_confirm`, negative `dialog_button_cancel`
- M/runtime/api/Dialogs.java:87 [dialogBuilder] positive `dialog_button_confirm`
- M/runtime/api/Dialogs.java:97 [dialogBuilder] positive `dialog_button_confirm`
- M/util/IntentUtils.kt:541 positive `dialog_button_dismiss`
- M/util/IntentUtils.kt:548 positive `dialog_button_dismiss`, neutral `dialog_button_copy`*
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/color/ColorChooserDialog.java:348 positive `builder.doneBtn`, negative `builder.cancelBtn`, neutral `builder.allowUserCustom ? builder.customBtn : 0`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FileChooserDialog.java:143 positive `android:ok`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FileChooserDialog.java:159 negative `getBuilder().cancelButton`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:82 positive `android:ok`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:98 positive `getBuilder().chooseButton`, negative `getBuilder().cancelButton`, neutral `getBuilder().newFolderButton`?
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:146 positive `android:ok`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialDialogPreference.java:60 positive `getPositiveButtonText()`, negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialEditTextPreference.java:124 positive `getPositiveButtonText()`, negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialListPreference.java:84 negative `getNegativeButtonText()`
- modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialMultiSelectListPreference.java:85 positive `getPositiveButtonText()`, negative `getNegativeButtonText()`

Elsewhere:

- AlertDialog (AppCompat / framework) built in code: 7
  - A/engine/RuntimeAgentAccessActivity.kt:25
  - A/engine/RuntimeAgentAccessActivity.kt:51
  - A/engine/RuntimeAgentAccessActivity.kt:59
  - M/engine/NodeDialogs.kt:139
  - M/engine/RuntimeWebActionActivity.kt:145
  - M/inrt/InrtLaunchGate.kt:104
  - modules/color-picker/src/main/java/com/jaredrummler/android/colorpicker/ColorPickerDialog.java:212
- time / date pickers of the framework: 1
  - A/theme/app/IntelligentConditionDialogs.kt:59
- buttons whose text changes after the dialog is built (setActionButton): 16
  - A/core/plugin/center/update/PluginUpdateAllDialog.kt:199
  - A/core/plugin/center/wizard/PluginInstallWizardDialog.kt:298
  - A/ui/accessibility/A11yEventMonitorDialog.kt:179
  - A/ui/floating/codegen/ModelTransferDialog.kt:125
  - A/ui/floating/codegen/ModelTransferDialog.kt:126
  - A/ui/floating/codegen/ModelTransferDialog.kt:127
  - A/ui/floating/codegen/ModelTransferDialog.kt:138
  - A/ui/floating/codegen/ModelTransferDialog.kt:139
  - A/ui/floating/codegen/ModelTransferDialog.kt:140
  - A/ui/wizard/permission/PermissionWizardDialog.kt:193
  - M/core/console/ConsoleImpl.kt:628
  - M/core/console/ConsoleImpl.kt:629
  - M/ui/floating/layoutinspector/NodeInfoDialog.kt:57
  - M/ui/floating/layoutinspector/NodeInfoDialog.kt:58
  - M/ui/floating/layoutinspector/NodeInfoDialog.kt:59
  - M/ui/floating/layoutinspector/search/FilterProfileDialog.kt:366
- buttons whose color is set after the dialog is built: 5
  - A/core/plugin/center/PluginInfoDialogManager.kt:206
  - A/network/UpdateChecker.java:637
  - A/ui/edit/theme/EditorMaterialDialogThemeDelegate.kt:169
  - A/ui/edit/theme/EditorMaterialDialogThemeDelegate.kt:172
  - A/ui/edit/theme/EditorMaterialDialogThemeDelegate.kt:175
