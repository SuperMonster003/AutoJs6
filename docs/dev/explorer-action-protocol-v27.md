# Explorer Action protocol v27

## Purpose

Protocol v27 gives every plugin one first-level menu of its own in the host's file and directory menus
(docs/explorer/ROADMAP.md D21 / T24). The host no longer lists plugin actions loose among its own items: each plugin's
file menu actions go into a submenu, and the plugin names that submenu through the new catalog field `menuGroupLabel`.
Users can then move, hide or regroup these entries on the "Customize menu items" page (D20 / T23); the layout is
stored per entry (host item = menu id resource name, plugin item = `plugin:<package>/<action id>`).

## Status

Complete on the host (explorer P7.5). `ExplorerActionProtocol.VERSION` is 27. The official plugins adopt the field in
explorer P8.

## Catalog fields

Two catalog-level keys, next to `protocolVersion` and `actions` (not inside an action Bundle):

| Key | Type | Meaning |
| --- | --- | --- |
| `menuGroupLabelResourceName` | String | a string resource of the plugin, `[a-z][a-z0-9_]*`, resolved like `labelResourceName` |
| `menuGroupLabelFallback` | String | the text used when the resource cannot be read, at most 160 characters after sanitizing |

They have the same form as an action label (`labelResourceName` / `labelFallback`). One of the two is enough; an
invalid resource name or a blank fallback counts as missing.

- Required for a v27 catalog that registers file menu actions, not needed otherwise. File menu actions are the
  overflow actions and the primary actions the host lists in the menu as well (`presentation = hostExplorer`, for
  example a read-only archive browsed in the host's own view).
- A v27 catalog with file menu actions that omits the field still loads: the host names the menu after the plugin and
  logs a warning.

## Binary compatibility

No Binder transaction changes. The host reads the two keys from catalogs of every protocol version, so a plugin may
declare them without raising its catalog version: a catalog must equal the version the plugin advertises, and hosts
before v27 reject a v27 catalog, while they ignore unknown catalog keys. Catalogs without the keys (every catalog
before v27) get a first-level menu named after the plugin's display name, else its package name.

## Menu layout on the host

- Default order: the host's first-level items, then one submenu per plugin (in the order the registry lists them),
  then "More" (version history, send, open with other apps, customize menu items). Submenus nest up to three levels.
- A row shows only the actions that match it; an empty submenu is left out.
- The user's layout (`ExplorerKeys.EXPLORER_MENU_CUSTOMIZATION`) is laid over this default: a new plugin appears as
  its own submenu before "More", a new action of a known plugin joins that plugin's submenu wherever the user put it.
  Entries of an uninstalled plugin keep their place in the stored layout but do not show; they come back when the
  plugin is installed again.

## The AutoJs4 shim

"Run with AutoJs4" and "Run and compare with AutoJs4" are host items that only work with the AutoJs4 Runtime plugin.
The host puts them under a first-level menu "AutoJs4" that behaves like the plugin's own group (id
`group:plugin:<AutoJs4 Runtime package>`): it shows only while the plugin is installed and the row is an AutoJs4
script (file menu) or a project (directory menu). With the plugin absent, no AutoJs4 entry shows; the former
"Install AutoJs4 Runtime" item is gone, installation stays in the Plugin Center.

From [protocol v28](explorer-action-protocol-v28.md) on, AutoJs4 Runtime 1.1.0 declares the two items in its own catalog
(`presentation = hostEngine`) and the host's items remain only for AutoJs4 Runtime 1.0.1 and for views without plugin
actions.

## Example: 3-Stack Archive

A catalog that names its menu "Compress" and lists two actions in it:

```kotlin
Bundle().apply {
    putInt(ExplorerActionCatalogKeys.PROTOCOL_VERSION, 27)
    putString(ExplorerActionCatalogKeys.MENU_GROUP_LABEL_RESOURCE_NAME, "menu_group_archive") // "Compress" / "压缩"
    putString(ExplorerActionCatalogKeys.MENU_GROUP_LABEL_FALLBACK, "Compress")
    putParcelableArrayList(
        ExplorerActionCatalogKeys.ACTIONS,
        arrayListOf(
            action(id = "compress", labelResourceName = "action_compress", labelFallback = "Add to archive"),
            action(id = "extract-to", labelResourceName = "action_extract_to", labelFallback = "Extract to..."),
        ),
    )
}
```

The file menu of an archive then reads:

```
Details
...
Compress            >   Add to archive
                        Extract to...
More                >   Version history
                        ...
```

Until the plugin declares the field (its current catalog), the same submenu is titled "3-Stack Archive".

## Limits

| Limit | Value |
| --- | --- |
| Characters of the menu name | 160 (`ExplorerActionProtocol.MAX_LABEL_LENGTH`) |
| Menu levels | 3 |
| Nodes of a stored layout | 512 |
| Characters of a user group name | 64 |
