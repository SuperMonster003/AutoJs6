# inrt 清单审计

生成时间: 2026-11-18 19:10; 输入: AndroidManifest.xml; 包名 org.autojs.autojs6.inrt, 组件 136 个

结果: 不通过 (78 components outside the allowlist)

## 名单外的组件 (78)

按标注: A1 2, A2 4, A3 5, A5 1, B-launch 4, B-open 3, B-plugin 8, B-python 1, B-shortcut 2, B-ui 48

| 标注 | 类型 | 组件 | exported | 进程 | 权限 | action |
| --- | --- | --- | --- | --- | --- | --- |
| A1 | receiver | `~.external.widget.ScriptWidget` | false | - | - | android.appwidget.action.APPWIDGET_UPDATE |
| A1 | activity | `~.external.widget.ScriptWidgetSettingsActivity` | false | - | - | android.appwidget.action.APPWIDGET_CONFIGURE, A.CREATE_SHORTCUT |
| A2 | receiver | `~.external.tasker.FireSettingReceiver` | true | :background | - | com.twofortyfouram.locale.intent.action.FIRE_SETTING |
| A2 | activity-alias | `~.external.tasker.PluginActivity` | true | - | - | com.twofortyfouram.locale.intent.action.EDIT_SETTING |
| A2 | activity | `~.external.tasker.TaskPrefEditActivity` | implicit-false | - | - | - |
| A2 | activity | `~.external.tasker.TaskerScriptEditActivity` | implicit-false | - | - | - |
| A3 | activity | `~.external.open.EditIntentActivity` | true | - | - | A.EDIT, A.VIEW |
| A3 | activity | `~.external.open.ImportIntentActivity` | true | - | - | A.EDIT, A.VIEW |
| A3 | activity | `~.external.open.RunIntentActivity` | true | - | - | A.EDIT, A.VIEW |
| A3 | service | `~.external.tile.LayoutBoundsTile` | true | - | android.permission.BIND_QUICK_SETTINGS_TILE | android.service.quicksettings.action.QS_TILE |
| A3 | service | `~.external.tile.LayoutHierarchyTile` | true | - | android.permission.BIND_QUICK_SETTINGS_TILE | android.service.quicksettings.action.QS_TILE |
| A5 | activity | `~.ui.companion.apply.CompanionPackOpenActivity` | true | - | - | A.VIEW |
| B-launch | activity-alias | `~.launcher.AdaptiveIconAlias` | true | - | - | A.MAIN |
| B-launch | activity-alias | `~.launcher.TransparentBackgroundIconAlias` | true | - | - | A.MAIN |
| B-launch | activity | `~.ui.main.MainActivity` | true | - | - | - |
| B-launch | activity | `~.ui.splash.SplashActivity` | true | - | - | - |
| B-open | activity | `~.external.open.CreateScriptActivity` | true | - | org.autojs.permission.PLUGIN | org.autojs.autojs.action.CREATE_SCRIPT |
| B-open | activity | `~.external.open.ImportProjectIntentActivity` | true | - | - | - |
| B-open | activity | `~.external.open.RunProjectIntentActivity` | true | - | - | - |
| B-plugin | receiver | `~.core.plugin.agent.ThreeStoveAgentAttachRequestReceiver` | true | - | org.autojs.permission.PLUGIN | org.autojs.autojs6.action.THREE_STOVE_AGENT_ATTACH |
| B-plugin | activity | `~.core.plugin.center.PluginSettingsBridgeActivity` | true | - | org.autojs.permission.PLUGIN | org.autojs.autojs6.action.PLUGIN_SETTINGS |
| B-plugin | provider | `~.core.plugin.explorer.output.ExplorerActionOutputProvider` | false | - | - | - |
| B-plugin | activity | `~.core.plugin.explorer.output.ExplorerActionOutputProxyActivity` | false | - | - | - |
| B-plugin | provider | `~.core.plugin.settings.OfficialPluginSettingsProvider` | true | - | org.autojs.permission.PLUGIN | - |
| B-plugin | service | `~.core.ui.preview.UiPreviewService` | true | - | org.autojs.permission.PLUGIN | org.autojs.plugin.ui.PREVIEW |
| B-plugin | provider | `~.model.explorer.PrivilegedEditProvider` | false | - | - | - |
| B-plugin | provider | `~.model.explorer.PrivilegedViewProvider` | false | - | - | - |
| B-python | service | `~.external.foreground.PythonLongRunningForegroundService` | false | - | - | - |
| B-shortcut | activity | `~.external.shortcut.ShortcutActivity` | true | - | - | A.MAIN |
| B-shortcut | receiver | `~.external.shortcut.ShortcutPinnedReceiver` | false | - | - | - |
| B-ui | activity | `~.core.plugin.center.PluginAboutActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.core.plugin.center.PluginCenterActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.core.plugin.center.PluginCenterSettingsActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.core.plugin.center.PluginInstructionActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.core.plugin.center.PluginSettingsActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.core.plugin.center.PluginStorageAccessActivity` | false | - | - | - |
| B-ui | activity | `~.core.plugin.center.PluginVariantPriorityActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.ColorItemsActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.ColorLibrariesActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.ColorSearchHelpActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.ColorSelectActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.IntelligentLibrariesActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.IntelligentLibraryActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.IntelligentLibraryEditorActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.UserColorLibraryActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.theme.app.VirtualColorLibraryActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.autojs4.AutoJs4ComparisonActivity` | false | - | - | - |
| B-ui | activity | `~.ui.companion.apply.CompanionPackApplyActivity` | false | - | - | - |
| B-ui | activity | `~.ui.doc.DocumentationActivity` | true | - | - | - |
| B-ui | activity | `~.ui.edit.EditActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.edit.keyboard.SymbolsSettingsActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.keystore.ManageKeyStoreActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.log.LogActivity` | true | - | - | - |
| B-ui | activity | `~.ui.main.scripts.DisplayExifInfoActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.main.scripts.DisplayManifestActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.main.scripts.DisplayMediaInfoActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.project.BuildActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.project.ProjectConfigActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.qrcode.QrCodeScanActivity` | false | - | - | - |
| B-ui | activity | `~.ui.settings.AboutActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.settings.CodeEditorSettingsActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.settings.DeveloperOptionsActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.settings.DisplayReleaseHistoryActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.settings.ExplorerMenuCustomizationActivity` | false | - | - | - |
| B-ui | activity | `~.ui.settings.PreferencesActivity` | true | - | - | - |
| B-ui | activity | `~.ui.settings.TrashAndVersionHistorySettingsActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.settings.codegen.CodeGenModelsActivity` | false | - | - | - |
| B-ui | activity | `~.ui.settings.memory.MemoryDiagnosticsActivity` | false | - | - | - |
| B-ui | activity | `~.ui.settings.transfer.SettingsTransferActivity` | false | - | - | - |
| B-ui | activity | `~.ui.shortcut.AppsIconSelectActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.shortcut.ShortcutBackupActivity` | false | - | - | - |
| B-ui | activity | `~.ui.shortcut.ShortcutCreateActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.storage.BatchRenameHistoryActivity` | true | - | org.autojs.permission.PLUGIN | org.autojs.autojs6.action.RENAME_HISTORY |
| B-ui | activity | `~.ui.storage.DiffActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.storage.RevisionListActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.storage.TrashActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.storage.VersionHistoryActivity` | implicit-false | - | - | - |
| B-ui | activity | `~.ui.timing.TimedTaskSettingActivity` | implicit-false | - | - | - |

## 条件声明

- accessibility: `~.core.accessibility.AccessibilityServiceUsher` 声明
- notification-listener: `~.core.notification.NotificationListenerService` 声明
