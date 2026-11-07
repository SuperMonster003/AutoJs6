package org.autojs.plugin.explorer.api

object ExplorerActionCatalogKeys {
    const val PROTOCOL_VERSION = "protocolVersion"
    const val ACTIONS = "actions"

    /**
     * v27, catalog level. The name of the plugin's first-level menu in the host's file and directory
     * menus; the plugin's file menu actions (overflow actions, and primary actions the host lists in the
     * menu as well) go into its submenu. Same form as [LABEL_RESOURCE_NAME] / [LABEL_FALLBACK]: a string
     * resource of the plugin and the text used when it cannot be read. Required for a v27 catalog that
     * registers file menu actions, not needed otherwise. A v27 host reads the keys from catalogs of every
     * protocol version and names the menu after the plugin when they are missing; older hosts ignore them.
     */
    const val MENU_GROUP_LABEL_RESOURCE_NAME = "menuGroupLabelResourceName"

    /** v27, catalog level. See [MENU_GROUP_LABEL_RESOURCE_NAME]. */
    const val MENU_GROUP_LABEL_FALLBACK = "menuGroupLabelFallback"

    const val ID = "id"
    const val LABEL_RESOURCE_NAME = "labelResourceName"
    const val LABEL_FALLBACK = "labelFallback"
    /** Required except for v28 [ExplorerActionValues.PRESENTATION_HOST_ENGINE] actions, which ignore it. */
    const val ACTIVITY_CLASS_NAME = "activityClassName"
    /** v5. Omitted descriptors are launched as activities. */
    const val PRESENTATION = "presentation"
    const val PRIORITY = "priority"
    const val TARGET_KIND = "targetKind"
    /** v4. Omitted descriptors retain the v1-v3 single-target behavior. */
    const val CARDINALITY = "cardinality"
    const val ACCESS_MODE = "accessMode"
    const val PLACEMENT = "placement"
    const val MIME_TYPES = "mimeTypes"
    const val EXTENSIONS = "extensions"
    /** v14 optional. Matches bounded compound suffixes such as `zip.001`. */
    const val FILE_NAME_SUFFIXES = "fileNameSuffixes"
    /** v17 optional. An overflow-only host archive action used when this primary action does not match. */
    const val PROBE_FOR_ACTION_ID = "probeForActionId"
    const val OUTPUT_MODE = "outputMode"
    const val OUTPUT_MIME_TYPES = "outputMimeTypes"
    const val OUTPUT_NAME_SUFFIX = "outputNameSuffix"
    const val MAX_OUTPUT_BYTES = "maxOutputBytes"

    /** v12 optional. Grants direct-parent enumeration and direct-sibling read access for one file. */
    const val READ_SIBLINGS = "readSiblings"

    /** v12 optional. Grants access to the host's opt-in playback progress channel. */
    const val PLAYBACK_PROGRESS = "playbackProgress"

    /**
     * v22 optional. The host may open only exact sibling names formed by appending one declared
     * suffix to the selected file name. No sibling paths or directory listings are disclosed.
     */
    const val RELATED_FILE_SUFFIXES = "relatedFileSuffixes"

    /**
     * v23 optional. Valid only for a single-directory, read-only Activity action without output,
     * matchers or session capabilities. The host then adds the canonical filesystem path of the
     * directory the user selected under [ExplorerActionTargetKeys.FILESYSTEM_PATH]. Disclosing the
     * path grants nothing: the plugin can use it only under its own storage permissions, and the
     * host neither creates a host file session nor discloses any other path for such an action.
     */
    const val FILESYSTEM_PATH = "filesystemPath"

    /**
     * v24 optional. Valid only for a read-only file Activity action without output. The host
     * session then lets the plugin move any of the request targets into the host Trash, one
     * user deletion at a time and without output proof, and restore them through the v21 batch
     * history. Directories, siblings and other files below the parent stay out of reach.
     */
    const val TARGET_TRASH = "targetTrash"

    /**
     * v25 optional. Valid only for a read-only Activity action without output, unmatched-file
     * probe, `filesystemPath` or `targetTrash`; files, directories and mixed selections are all
     * allowed. The host session then renames request targets, and descendants the plugin listed
     * through `listChildren`, within their own directories when the plugin asks through
     * `renameEntries`, records every call as an undoable batch and never moves an entry to another
     * directory. Required for [ExplorerActionValues.PLACEMENT_RENAME_DIALOG].
     */
    const val TARGET_RENAME = "targetRename"
}
