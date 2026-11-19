# Explorer Action protocol v28

## Purpose

Protocol v28 lets a plugin declare file menu entries that the host runs with its own script engine
(docs/explorer/ROADMAP.md P8.2, appendix B Q52 (b)). Until v27 an action could only start an Activity of the plugin or
open a read-only archive in the host's view, so the AutoJs4 Runtime items "Run with AutoJs4" and "Run with AutoJs4 and
compare", which the host executes, were held by the host itself (the AutoJs4 shim of
[protocol v27](explorer-action-protocol-v27.md)). With v28 the plugin declares them in its catalog like any other
plugin action; the host dispatches the action id to the matching host command and starts no plugin Activity.

## Status

Complete on the host (explorer P8c). `ExplorerActionProtocol.VERSION` is 28. AutoJs4 Runtime 1.1.0 is the first
plugin that declares host engine actions. 3-Paper PDF 1.1.0 adds the command `pdf-make-searchable` within v28 (3-Paper
PDF roadmap D67, P6.11; see [Commands added within v28](#commands-added-within-v28)).

## The presentation

| Constant | Value | Meaning |
| --- | --- | --- |
| `ExplorerActionValues.PRESENTATION_HOST_ENGINE` | 3 | The host runs the action with its own engine; the plugin only declares the menu entry |
| `ExplorerActionHostEngineIds.AUTOJS4_RUN` | `autojs4-run` | Run the selected `.js` / `.auto` file, or project directory, with the AutoJs4 engine |
| `ExplorerActionHostEngineIds.AUTOJS4_COMPARE` | `autojs4-compare` | Run it with AutoJs6 and AutoJs4 and compare the results |
| `ExplorerActionHostEngineIds.PDF_MAKE_SEARCHABLE` | `pdf-make-searchable` | Make a searchable copy of the selected PDF (`pdf.makeSearchable` with an OCR plugin) |

The action id names the host command. A host engine action is accepted only when all of these hold; otherwise the host
drops that action and keeps the rest of the catalog:

- the catalog is v28 or later;
- the id is one of `ExplorerActionHostEngineIds`;
- the package declaring it is the one the host ties the command to (for the AutoJs4 commands: the package of the
  AutoJs4 Runtime service, `org.autojs.plugin.autojs4.RUNTIME`; for `pdf-make-searchable`: the official 3-Paper PDF
  package `PdfIds.OFFICIAL_PACKAGE`), so no other plugin can put the host's commands into its own menu;
- target kind `TARGET_FILE`, `TARGET_DIRECTORY` or `TARGET_MIXED` (`pdf-make-searchable`: `TARGET_FILE` only),
  cardinality single, `ACCESS_READ_ONLY`,
  `PLACEMENT_OVERFLOW`, no output and no session capability (`readSiblings`, `filesystemPath`, `targetTrash`,
  `targetRename`, ...).

`activityClassName` is not needed (an Activity given anyway is ignored). Labels and the first-level menu name
(`menuGroupLabelResourceName` / `menuGroupLabelFallback`, v27) work as for any action.

The matchers of a host engine action describe its files; directories are the host's decision. For the AutoJs4 commands
the host adds its own conditions: they show for files AutoJs4 runs (`.js` and `.auto`) and for project directories
(project recognition on and a `project.json`); other directories never show them. One `TARGET_MIXED` action per command
thus covers both menus with one menu entry id, as the host's own items did. Within the plugin's group the host
commands keep the host's order (`autojs4-run` before `autojs4-compare`, as listed in `ExplorerActionHostEngineIds`)
instead of the id order that sorts the actions of other plugins.

## Commands added within v28

A new host command is a new id in `ExplorerActionHostEngineIds`, not a new protocol version: a v28 host that does not
know an id drops that action alone (the second condition above) and keeps the rest of the catalog, which is what a
plugin declaring a newer command needs on older hosts. A new protocol version would instead make every host below it skip
the plugin's whole catalog. The plugin cannot tell whether the host knows the command, so it declares it unconditionally.

| Id | Since | Declared by | Host behavior |
| --- | --- | --- | --- |
| `pdf-make-searchable` | AutoJs6 6.8.1 (3-Paper PDF roadmap D67, P6.11) | official 3-Paper PDF 1.1.0, one `TARGET_FILE` action matching `.pdf` | a dialog with the output name (`<source name>-searchable.pdf` beside the source, numbered when taken) and, under "Advanced", page range, DPI, OCR engine and "also pages with text"; per-page progress that cancels the run and deletes the unfinished output when closed; the result with "Open"; without an OCR plugin a guide to Plugin Center. It never replaces host items and does not move the plugin's group |

## Binary compatibility

No Binder transaction changes. A host before v28 (AutoJs6 6.8.0 supports up to v26) skips a plugin that advertises v28
as a whole, without a message, and keeps showing its own AutoJs4 items; a plugin that only declares host engine actions
therefore does not need a newer minimum host. Within v28, an unknown presentation value drops only that action.

## The AutoJs4 shim from v28 on

The host's own AutoJs4 items remain for the plugin versions without the catalog (AutoJs4 Runtime 1.0.1) and for the
views that offer no plugin actions (only the main file manager does). In a menu the two sources never show together:

| AutoJs4 Runtime | Main file manager | Other views (floating script list, file choosers) |
| --- | --- | --- |
| not installed | no AutoJs4 entry | no AutoJs4 entry |
| 1.0.1 (no Explorer Action service) | host items under "AutoJs4" | host items under "AutoJs4" |
| 1.1.0 (v28 catalog) | catalog items under the plugin's menu "AutoJs4" | host items under "AutoJs4" |

Both sources use the plugin's group id `group:plugin:<package>`, so a group the user moved on the "Customize menu items"
page stays in place after the upgrade. The items themselves change ids, from the host's
`action_run_with_autojs4` / `action_compare_with_autojs4` to `plugin:<package>/autojs4-run` /
`plugin:<package>/autojs4-compare`; a position the user gave a single item at 1.0.1 is not carried over. The plugin's
group comes first among the plugin groups of the default layout, where the host put its own AutoJs4 group.

## Example: AutoJs4 Runtime 1.1.0

```kotlin
fun action(id: String, label: String, fallback: String) = Bundle().apply {
    putString(ExplorerActionCatalogKeys.ID, id)
    putString(ExplorerActionCatalogKeys.LABEL_RESOURCE_NAME, label)
    putString(ExplorerActionCatalogKeys.LABEL_FALLBACK, fallback)
    putInt(ExplorerActionCatalogKeys.PRESENTATION, ExplorerActionValues.PRESENTATION_HOST_ENGINE) // 3
    putInt(ExplorerActionCatalogKeys.TARGET_KIND, ExplorerActionValues.TARGET_MIXED) // files and project directories
    putInt(ExplorerActionCatalogKeys.CARDINALITY, ExplorerActionValues.CARDINALITY_SINGLE)
    putInt(ExplorerActionCatalogKeys.ACCESS_MODE, ExplorerActionValues.ACCESS_READ_ONLY)
    putInt(ExplorerActionCatalogKeys.PLACEMENT, ExplorerActionValues.PLACEMENT_OVERFLOW)
    putStringArrayList(ExplorerActionCatalogKeys.EXTENSIONS, arrayListOf("js", "auto"))
}

Bundle().apply {
    putInt(ExplorerActionCatalogKeys.PROTOCOL_VERSION, 28)
    putString(ExplorerActionCatalogKeys.MENU_GROUP_LABEL_FALLBACK, "AutoJs4")
    putParcelableArrayList(
        ExplorerActionCatalogKeys.ACTIONS,
        arrayListOf(
            action("autojs4-run", "explorer_action_run_with_autojs4", "Run with AutoJs4"),
            action("autojs4-compare", "explorer_action_compare_with_autojs4", "Run with AutoJs4 and compare"),
        ),
    )
}
```

The file menu of `main.js`, and the directory menu of a project, then read:

```
Details
...
AutoJs4             >   Run with AutoJs4
                        Run with AutoJs4 and compare
More                >   Version history
                        ...
```

## Limits

The limits of v27 apply unchanged.
