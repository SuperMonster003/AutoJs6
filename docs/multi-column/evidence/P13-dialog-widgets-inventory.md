Controls that the dialog library tints: 154 in 142 dialogs (83 files); calls on other receivers (not builders): 13.

| Control | Color in the source | host | script | editor | library | total |
|---|---|---:|---:|---:|---:|---:|
| prompt check box | none | 2 | 1 | 0 | 0 | 3 |
| prompt check box | theme color (`widgetThemeColor`, `choiceWidgetThemeColor`) | 14 | 0 | 3 | 0 | 17 |
| single choice list | none | 8 | 3 | 0 | 1 | 12 |
| single choice list | theme color (`widgetThemeColor`, `choiceWidgetThemeColor`) | 22 | 0 | 3 | 0 | 25 |
| single choice list | another color | 1 | 0 | 0 | 0 | 1 |
| multiple choice list | none | 3 | 3 | 0 | 1 | 7 |
| multiple choice list | theme color (`widgetThemeColor`, `choiceWidgetThemeColor`) | 9 | 0 | 0 | 0 | 9 |
| input (underline, cursor, handles) | none | 10 | 5 | 2 | 1 | 18 |
| input (underline, cursor, handles) | theme color (`widgetThemeColor`, `choiceWidgetThemeColor`) | 20 | 0 | 3 | 0 | 23 |
| input (underline, cursor, handles) | another color | 1 | 0 | 0 | 0 | 1 |
| horizontal progress bar | none | 16 | 1 | 0 | 0 | 17 |
| horizontal progress bar | theme color (`widgetThemeColor`, `choiceWidgetThemeColor`) | 2 | 0 | 0 | 0 | 2 |
| circular progress bar | none | 7 | 0 | 0 | 0 | 7 |
| circular progress bar | theme color (`widgetThemeColor`, `choiceWidgetThemeColor`) | 9 | 0 | 0 | 0 | 9 |
| circular progress bar | another color | 2 | 0 | 0 | 0 | 2 |
| count of the input | none | 1 | 0 | 0 | 0 | 1 |
| checkable option of the title menu | (see the list below) | 4 | 0 | 0 | 0 | 4 |
| **all that are blue by default** | none | 46 | 13 | 2 | 3 | 64 |
| **all that are blue by default** | theme color (`widgetThemeColor`, `choiceWidgetThemeColor`) | 76 | 0 | 9 | 0 | 85 |
| **all that are blue by default** | another color | 4 | 0 | 0 | 0 | 4 |

Controls of custom contents (by file, static):

| Color in the source | host | packaged | script | editor | library |
|---|---:|---:|---:|---:|---:|
| none | 11 | 0 | 0 | 8 | 0 |
| theme color | 60 | 0 | 0 | 18 | 0 |
| palette of the layout inspector | 10 | 0 | 0 | 0 | 0 |

Controls without a color:

- host (46)
  - A/core/plugin/center/PluginAbiChooserDialog.kt:48 single
  - A/core/plugin/center/PluginAbiCompatibilityPrompt.kt:87 [NotAskAgainDialog.Builder] prompt
  - A/core/plugin/center/PluginCenterFragment.kt:1094 [NotAskAgainDialog.Builder] prompt
  - A/core/plugin/center/PluginInstaller.kt:283 horizontal
  - A/core/plugin/center/PluginInstaller.kt:498 horizontal
  - A/core/plugin/center/batch/PluginBatchProgress.kt:40 horizontal
  - A/network/update/AppUpdateUi.kt:254 horizontal
  - A/storage/history/TrashRestoreController.kt:303 horizontal
  - A/storage/history/TrashRestoreController.kt:437 horizontal
  - A/theme/app/ColorItemsActivity.kt:154 single
  - A/theme/app/ColorLibraryDialogs.kt:29 input
  - A/theme/app/ColorLibraryDialogs.kt:90 multi
  - A/theme/app/ColorLibraryExchange.kt:225 multi
  - A/theme/app/IntelligentConditionDialogs.kt:130 single
  - A/theme/app/IntelligentConditionDialogs.kt:196 single
  - A/theme/app/IntelligentConditionDialogs.kt:212 input
  - A/theme/app/IntelligentConditionDialogs.kt:239 input
  - A/theme/app/IntelligentConditionDialogs.kt:424 single
  - A/theme/app/IntelligentLibraryEditorActivity.kt:275 single
  - A/theme/app/IntelligentLibraryEditorActivity.kt:458 single
  - A/ui/common/ScriptOperations.java:770 horizontal, circular
  - A/ui/common/ScriptOperations.java:821 horizontal, circular
  - A/ui/common/ScriptOperations.java:1448 horizontal
  - A/ui/common/ScriptOperations.java:1532 horizontal, circular
  - A/ui/common/ScriptOperations.java:1689 horizontal
  - A/ui/common/ScriptOperations.java:1739 horizontal
  - A/ui/explorer/ExplorerArchiveCoordinator.kt:343 input
  - A/ui/explorer/ExplorerArchiveCoordinator.kt:387 input
  - A/ui/explorer/ExplorerArchiveCoordinator.kt:549 input
  - A/ui/explorer/ExplorerArchiveCoordinator.kt:702 circular
  - A/ui/explorer/ExplorerArchiveCoordinator.kt:924 horizontal
  - A/ui/explorer/ExplorerArchiveCoordinator.kt:1125 input
  - A/ui/explorer/PrivilegedBackupUi.kt:345 circular
  - A/ui/explorer/PrivilegedExplorerOperationsController.kt:189 horizontal
  - A/ui/explorer/PrivilegedExplorerOperationsController.kt:293 input
  - A/ui/explorer/PrivilegedExplorerOperationsController.kt:384 circular
  - A/ui/settings/ExplorerMenuCustomizationFragment.kt:245 input
  - A/ui/settings/ExplorerMenuCustomizationFragment.kt:263 input
  - A/ui/settings/NodeDoctorReportPreference.kt:49 circular
  - A/ui/settings/RestartStrategyPreference.kt:29 [super.getBuilder] single
  - A/ui/settings/WorkingDirectoryPreference.kt:241 horizontal
  - A/ui/shortcut/ShortcutBackupActivity.kt:247 multi
  - A/ui/storage/BatchRenameHistoryActivity.kt:139 horizontal
- script (13)
  - M/runtime/api/Dialogs.java:38 [dialogBuilder] input
  - M/runtime/api/Dialogs.java:87 [dialogBuilder] single
  - M/runtime/api/Dialogs.java:97 [dialogBuilder] multi
  - M/runtime/api/Dialogs.java:107 [dialogBuilder] input
  - M/runtime/api/Dialogs.java:115 [BlockedMaterialDialog.Builder] input, multi, single
  - M/runtime/api/modules/dialogs/Dialogs.kt:518 [builder] input, single, multi, horizontal, prompt
  - M/runtime/api/modules/dialogs/DialogsModule.kt:62 [Dialogs.input] input
- editor (2)
  - A/ui/edit/debug/EditorDebugPanelController.kt:461 input
  - A/ui/edit/debug/EditorDebugPanelController.kt:501 input
- library (3)
  - modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/folderselector/FolderChooserDialog.java:146 input
  - modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialListPreference.java:84 single
  - modules/material-dialogs/src/main/java/com/afollestad/materialdialogs/prefs/MaterialMultiSelectListPreference.java:85 multi

Controls with a color:

- A/app/tool/JsonSocketClientTool.kt:229 input (theme, host)
- A/app/tool/JsonSocketClientTool.kt:656 prompt (theme, host)
- A/core/plugin/autojs4/AutoJs4Comparison.kt:87 circular (theme, host)
- A/core/plugin/center/PluginAboutActivity.kt:216 prompt (theme, host)
- A/core/plugin/center/PluginInstallActions.kt:23 input (theme, host)
- A/core/plugin/center/PluginSettingsFragment.kt:887 prompt (theme, host)
- A/core/plugin/python/PythonInteractiveInput.kt:207 input (theme, host)
- A/core/plugin/python/PythonInteractiveInput.kt:272 input (theme, host)
- A/core/record/GlobalActionRecorder.java:170 single (theme, host)
- A/storage/history/TrashRestoreController.kt:70 single (theme, host)
- A/storage/history/TrashRestoreController.kt:145 single (theme, host)
- A/storage/history/VersionHistoryController.kt:256 input (theme, host)
- A/storage/history/VersionHistoryController.kt:441 prompt (theme, host)
- A/theme/app/DerivedColorsSetting.kt:27 single (theme, host)
- A/theme/app/VirtualColorLibraryActivity.kt:205 single (theme, host)
- A/theme/preference/MaterialListPreference.kt:112 single (theme, host)
- A/theme/preference/MaterialListPreference.kt:143 prompt (theme, host)
- A/timing/ExactAlarmPermissionHelper.kt:39 prompt (theme, host)
- A/ui/accessibility/A11yServiceManagerDialog.kt:267 circular (theme, host)
- A/ui/common/ScriptOperations.java:173 input (theme, host)
- A/ui/common/ScriptOperations.java:176 prompt (theme, host)
- A/ui/common/ScriptOperations.java:207 single (theme, host)
- A/ui/common/ScriptOperations.java:357 input (theme, host)
- A/ui/common/ScriptOperations.java:1254 single (theme, host)
- A/ui/common/ScriptOperations.java:1289 single (theme, host)
- A/ui/companion/apply/CompanionPackDiscovery.kt:146 single (theme, host)
- A/ui/companion/export/CompanionPackExportWizard.kt:144 circular (theme, host)
- A/ui/companion/export/CompanionPackExportWizard.kt:399 circular (theme, host)
- A/ui/companion/export/CompanionPackExportWizard.kt:757 horizontal (theme, host)
- A/ui/edit/EditorMenu.java:160 prompt (theme, editor)
- A/ui/edit/EditorMenu.java:369 input (theme, editor)
- A/ui/edit/EditorView.kt:6293 input (theme, editor)
- A/ui/edit/EditorView.kt:6478 prompt (theme, editor)
- A/ui/edit/EditorView.kt:7242 single (theme, editor)
- A/ui/edit/editor/ace/AceEditorFontDialog.kt:442 prompt (theme, editor)
- A/ui/edit/editor/ace/AceEditorFontDialog.kt:462 single (theme, editor)
- A/ui/edit/editor/ace/AceEditorFontDialog.kt:841 single (theme, editor)
- A/ui/edit/editor/service/EditorVersionHistoryService.kt:97 input (theme, editor)
- A/ui/edit/keyboard/SymbolsSettingsActivity.kt:773 input (theme, host)
- A/ui/edit/keyboard/SymbolsSettingsActivity.kt:822 single (theme, host)
- A/ui/edit/keyboard/SymbolsSettingsActivity.kt:868 input (theme, host)
- A/ui/edit/keyboard/SymbolsSettingsActivity.kt:1311 input (theme, host)
- A/ui/explorer/ExplorerArchiveCoordinator.kt:1364 single (theme, host)
- A/ui/explorer/ExplorerPathMenu.kt:754 single (theme, host)
- A/ui/explorer/ExplorerPdfSearchableUi.kt:203 single (theme, host)
- A/ui/explorer/ExplorerPdfSearchableUi.kt:294 horizontal (theme, host)
- A/ui/explorer/ExplorerShortcutPageView.kt:252 single (theme, host)
- A/ui/explorer/ExplorerShortcutPageView.kt:300 prompt (theme, host)
- A/ui/floating/codegen/CodeGenerateDialog.kt:238 circular (other, host)
- A/ui/main/drawer/DrawerMenuToggleableItem.kt:230 prompt (theme, host)
- A/ui/project/BuildActivity.java:1008 input (theme, host)
- A/ui/project/BuildActivity.java:1109 input (theme, host)
- A/ui/project/BuildActivity.java:1459 input (theme, host)
- A/ui/project/BuildActivity.java:1783 prompt (theme, host)
- A/ui/project/BuildActivity.java:2023 multi (theme, host)
- A/ui/project/ProjectConfigFields.kt:299 input (theme, host)
- A/ui/project/ProjectConfigFields.kt:348 multi (theme, host)
- A/ui/project/ProjectConfigFields.kt:370 single (theme, host)
- A/ui/settings/AboutActivity.kt:217 prompt (theme, host)
- A/ui/settings/AceLspDeclarationGroupsPreference.kt:62 multi (theme, host)
- A/ui/settings/AceLspFileTypesPreference.kt:58 multi (theme, host)
- A/ui/settings/AceSemanticLanguagesPreference.kt:73 multi (theme, host)
- A/ui/settings/DexCompilerPreference.kt:76 single (theme, host)
- A/ui/settings/DisplayReleaseHistoryActivity.kt:289 multi (theme, host)
- A/ui/settings/EditorPinchToZoomPreference.kt:47 single (theme, host)
- A/ui/settings/EditorThemePreference.kt:87 single (theme, host)
- A/ui/settings/GitHubTokenPreference.kt:53 input (theme, host)
- A/ui/settings/LauncherIconPreference.kt:87 prompt (theme, host)
- A/ui/settings/LauncherIconPreference.kt:109 prompt (theme, host)
- A/ui/settings/R8CompilerPreference.kt:72 single (theme, host)
- A/ui/settings/RetentionLimitDialogBuilder.kt:19 input (theme, host)
- A/ui/settings/RetentionLimitPreference.kt:41 input (theme, host)
- A/ui/settings/ScriptModuleDebugPrintModulesPreference.kt:78 multi (theme, host)
- A/ui/settings/codegen/CodeGenModelsActivity.kt:522 circular (other, host)
- A/ui/settings/transfer/SettingsCategoryPickerStep.kt:435 circular (theme, host)
- A/ui/settings/transfer/SettingsCategoryPickerStep.kt:481 multi (theme, host)
- A/ui/settings/transfer/SettingsExportWizard.kt:137 circular (theme, host)
- A/ui/settings/transfer/SettingsImportWizard.kt:115 circular (theme, host)
- A/ui/settings/transfer/SettingsOperationSteps.kt:57 circular (theme, host)
- A/ui/storage/BatchRenameHistoryActivity.kt:195 single (theme, host)
- A/ui/storage/RevisionListActivity.kt:282 input (theme, host)
- A/ui/wizard/SetupWizards.kt:172 multi (theme, host)
- A/ui/wizard/WizardProfileController.kt:208 input (theme, host)
- M/core/console/ConsoleImpl.kt:563 prompt (theme, host)
- M/core/console/ConsoleSettingsDialog.kt:117 single (theme, host)
- M/core/console/ConsoleSettingsDialog.kt:138 input (theme, host)
- M/ui/accessibility/A11yRestrictedSettingsGuide.kt:258 circular (theme, host)
- M/ui/floating/layoutinspector/NodeInfoDialog.kt:67 single (other, host)
- M/ui/floating/layoutinspector/search/FilterProfileDialog.kt:498 input (other, host)

Links (what makes links of the text of a dialog or of another view in these files): 11

- A/core/plugin/center/PluginCenterDialogs.kt:561 `autoLinkMask=` (host)
- A/network/UpdateChecker.java:151 `Html.fromHtml` (host)
- A/network/UpdateChecker.java:454 `Html.fromHtml` (host)
- A/network/UpdateChecker.java:478 `Html.fromHtml` (host)
- A/ui/project/BuildActivity.java:1798 `Linkify.addLinks` (host)
- A/ui/settings/DisplayReleaseHistoryActivity.kt:320 `autoLinkMask=` (host)
- M/pluginclient/JsonSocketClient.kt:292 `autoLinkMask=` (host)
- M/runtime/api/modules/dialogs/Dialogs.kt:640 `autoLinkMask=` (script)
- M/runtime/api/modules/dialogs/Dialogs.kt:652 `autoLinkMask=` (script)
- M/util/DialogUtils.kt:456 `autoLinkMask=` (host)
- M/util/DialogUtils.kt:472 `autoLinkMask=` (host)

Checkable options of the title menu: 4

- A/core/plugin/center/wizard/PluginInstallWizardDialog.kt:240 (host)
- A/core/plugin/center/wizard/PluginInstallWizardDialog.kt:250 (host)
- A/core/plugin/center/wizard/PluginInstallWizardDialog.kt:256 (host)
- A/ui/wizard/permission/PermissionWizardDialog.kt:159 (host)

Controls of custom contents without a color: 19

- A/theme/app/IntelligentConditionDialogs.kt:154 AppCompatEditText `` (host)
- A/theme/app/IntelligentConditionDialogs.kt:311 AppCompatEditText `` (host)
- A/theme/app/IntelligentConditionDialogs.kt:367 AppCompatEditText `` (host)
- A/theme/app/IntelligentLibraryEditorActivity.kt:366 AppCompatEditText `valueInput` (host)
- A/theme/app/IntelligentLibraryEditorActivity.kt:502 AppCompatEditText `nameInput` (host)
- A/theme/app/SeedLibraryWizard.kt:102 AppCompatEditText `nameInput` (host)
- A/ui/accessibility/RootManagerAppsDialog.kt:158 AppCompatEditText `` (host)
- A/ui/companion/export/CompanionPackExportWizard.kt:301 TextInputLayout `dialog_companion_export_form#companion_form_name_layout` (host)
- A/ui/companion/export/CompanionPackExportWizard.kt:301 TextInputEditText `dialog_companion_export_form#companion_form_name` (host)
- A/ui/edit/ClassSearchDialogBuilder.java:61 MaterialProgressBar `dialog_class_search#progress_bar` (editor)
- A/ui/edit/debug/CodeEvaluateDialogBuilder.java:31 EditText `dialog_code_evaluate#code` (editor)
- A/ui/edit/debug/EditorBreakpointDialogs.kt:126 RadioButton `dialog_editor_breakpoint#breakpoint_kind_breakpoint` (editor)
- A/ui/edit/debug/EditorBreakpointDialogs.kt:126 RadioButton `dialog_editor_breakpoint#breakpoint_kind_logpoint` (editor)
- A/ui/edit/debug/EditorBreakpointDialogs.kt:126 EditText `dialog_editor_breakpoint#breakpoint_log_message` (editor)
- A/ui/edit/debug/EditorBreakpointDialogs.kt:126 EditText `dialog_editor_breakpoint#breakpoint_condition` (editor)
- A/ui/edit/debug/EditorBreakpointDialogs.kt:126 EditText `dialog_editor_breakpoint#breakpoint_hit_condition` (editor)
- A/ui/edit/debug/EditorBreakpointDialogs.kt:126 CheckBox `dialog_editor_breakpoint#breakpoint_enabled_check` (editor)
- A/ui/project/BuildActivity.java:1255 CheckBox `checkBox` (host)
- A/ui/settings/transfer/DeploymentProgressDialog.kt:62 ProgressBar `bar` (host)

Elsewhere:

- AlertDialog (AppCompat / framework): 7
  - A/engine/RuntimeAgentAccessActivity.kt:26
  - A/engine/RuntimeAgentAccessActivity.kt:53
  - A/engine/RuntimeAgentAccessActivity.kt:61
  - M/engine/NodeDialogs.kt:139
  - M/engine/RuntimeWebActionActivity.kt:145
  - M/inrt/InrtLaunchGate.kt:105
  - modules/color-picker/src/main/java/com/jaredrummler/android/colorpicker/ColorPickerDialog.java:212
- time / date pickers of the framework: 1
  - A/theme/app/IntelligentConditionDialogs.kt:60
- pickers of material-date-time-picker: 3
  - A/ui/timing/TimedTaskSettingActivity.kt:520
  - A/ui/timing/TimedTaskSettingActivity.kt:534
  - A/ui/timing/TimedTaskSettingActivity.kt:566
- inputs of the palette (modules/color-picker): 1
  - modules/color-picker/src/main/java/com/jaredrummler/android/colorpicker/ColorPickerDialog.java:338
- controls tinted after the dialog is built: 7
  - A/core/plugin/center/PluginInstaller.kt:316
  - A/core/plugin/center/PluginInstaller.kt:513
  - A/core/plugin/center/batch/PluginBatchProgress.kt:53
  - A/network/update/AppUpdateUi.kt:273
  - A/ui/explorer/ExplorerPdfSearchableUi.kt:304
  - M/util/DialogUtils.kt:414
  - M/util/DialogUtils.kt:620
- color state lists of the theme color in other code: 8
  - A/core/plugin/center/PluginCenterDialogs.kt:37
  - A/core/plugin/center/PluginCenterDialogs.kt:311
  - A/ui/edit/editor/ace/AceEditorFontDialog.kt:315
  - A/ui/edit/editor/encoding/EditorEncodingDialog.kt:44
  - A/ui/settings/ExplorerPaneStartDirectoryPreference.kt:101
  - A/ui/widget/ColumnsDialog.kt:410
  - M/util/DialogUtils.kt:404
  - M/util/DialogUtils.kt:409
