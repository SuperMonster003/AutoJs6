package org.autojs.plugin.explorer.api

object ExplorerActionProtocol {
    const val VERSION = 28
    const val MIN_SUPPORTED_VERSION = 1
    const val MAX_SUPPORTED_VERSION = VERSION

    /** Optional capability revision, negotiated independently from the v1-v22 catalog protocol. */
    const val HOST_FILE_INFO_VERSION = 1
    const val MIN_HOST_FILE_INFO_VERSION = 1
    const val MAX_HOST_FILE_INFO_VERSION = HOST_FILE_INFO_VERSION

    const val MAX_ACTIONS_PER_PLUGIN = 32
    const val MAX_ACTION_ID_LENGTH = 128
    const val MAX_LABEL_LENGTH = 160
    const val MAX_ACTIVITY_CLASS_NAME_LENGTH = 512
    const val MAX_MATCHERS_PER_KIND = 128
    const val MAX_FILE_NAME_SUFFIX_LENGTH = 128
    const val MAX_TARGETS_PER_REQUEST = 128
    const val MAX_TARGET_ID_LENGTH = 128
    const val MAX_TARGET_DISPLAY_NAME_LENGTH = 4_096
    const val MAX_PARENT_DISPLAY_PATH_LENGTH = 16_384
    /** v23. Longest canonical directory path the host discloses under [ExplorerActionTargetKeys.FILESYSTEM_PATH]. */
    const val MAX_FILESYSTEM_PATH_LENGTH = 4_096
    const val MAX_SESSION_RELATIVE_PATH_LENGTH = 16_384
    const val MAX_SESSION_PAGE_SIZE = 128
    const val MAX_RELATED_FILE_SUFFIXES = 8
    const val MAX_RELATED_FILE_SUFFIX_LENGTH = 128
    const val MAX_RELATED_FILE_OPEN_REQUESTS = 32
    const val MAX_OUTPUT_DISPLAY_NAME_LENGTH = 255
    const val MAX_OUTPUT_MIME_TYPE_LENGTH = 255
    const val MAX_OUTPUT_NAME_SUFFIX_LENGTH = 128
    const val MAX_OUTPUT_TREE_ENTRIES = 100_000
    const val MAX_OUTPUT_TRANSACTION_RESULTS = 128
    const val MAX_OUTPUT_BATCH_ENTRIES = 128
    const val MAX_OUTPUT_BATCH_RESULTS = 128
    const val MAX_TARGET_TRASH_BATCH_ID_LENGTH = 128
    const val MAX_TARGET_TRASH_BATCH_RESULTS = 32
    const val MAX_TARGET_TRASH_ITEM_RESULTS = MAX_TARGETS_PER_REQUEST
    const val MAX_TARGET_REPLACEMENT_HISTORY_ID_LENGTH = 128
    /** v25. Entries of one `renameEntries` request (request targets and their listed descendants). */
    const val MAX_RENAME_ENTRIES_PER_REQUEST = 2_000
    /** v25. Opaque rename batch ID. */
    const val MAX_RENAME_BATCH_ID_LENGTH = 128
    /** v25. Rename batches `listRenameBatches` returns; the host keeps at most this many per plugin. */
    const val MAX_RENAME_BATCH_RESULTS = 20
    /** v25. UTF-8 bytes of one new name, a single path segment. */
    const val MAX_RENAME_NAME_BYTES = 255
    /** v26. Entries of one `readMetadata` request. */
    const val MAX_METADATA_ENTRIES_PER_REQUEST = 128
    /** v26. UTF-16 characters of one text value of [ExplorerPhotoMetadataKeys]; longer values are cut. */
    const val MAX_METADATA_TEXT_LENGTH = 256
    const val MAX_ARCHIVE_SESSION_ID_LENGTH = 128
    const val MAX_ARCHIVE_ENTRY_ID_LENGTH = 128
    const val MAX_ARCHIVE_DISPLAY_NAME_LENGTH = 4_096
    const val MAX_ARCHIVE_FORMAT_ID_LENGTH = 64
    const val MAX_ARCHIVE_FORMAT_DISPLAY_NAME_LENGTH = 64
    const val MAX_ARCHIVE_ITEMS = 100_000
    const val MAX_ARCHIVE_PAGE_SIZE = 128
    const val MAX_ARCHIVE_EXTRACTION_TARGETS = 128
    const val MAX_ARCHIVE_MUTATION_TARGETS = 128
    const val MAX_ARCHIVE_MUTATION_NAME_LENGTH = 4_096
    const val MAX_ARCHIVE_INPUT_ROOTS = 128
    const val MAX_ARCHIVE_INPUT_NODES = 100_000
    const val MAX_ARCHIVE_INPUT_DEPTH = 1_024
    const val MAX_ARCHIVE_INPUT_NODE_ID_LENGTH = 128
    const val MAX_ARCHIVE_INPUT_PAGE_SIZE = 128
    const val MAX_ARCHIVE_INPUT_NAME_BYTES = 16 * 1024 * 1024
    const val MAX_ARCHIVE_PASSWORD_LENGTH = 1_024
    const val MAX_ARCHIVE_OPERATION_MESSAGE_LENGTH = 1_024

    /**
     * Upper bound, in Unicode code points, of the optional `errorUserMessage` of archive failures. Hosts
     * also ignore a sentence that would take more than two lines of a toast and show their own text.
     */
    const val MAX_ARCHIVE_USER_MESSAGE_LENGTH = 120
    const val MAX_ARCHIVE_VOLUMES = 128
    const val MAX_ARCHIVE_VOLUME_ID_LENGTH = 128
    const val MAX_ARCHIVE_VOLUME_DISPLAY_NAME_LENGTH = 255
    const val MAX_ARCHIVE_VOLUME_OPEN_REQUESTS = 512
    const val MAX_ARCHIVE_FILENAME_CHARSET_NAMES = 32
    const val MAX_ARCHIVE_FILENAME_CHARSET_NAME_LENGTH = 128
    const val MAX_HOST_FILE_INFO_TITLE_LENGTH = 160
    const val MAX_HOST_FILE_INFO_SUMMARY_LENGTH = 16_384
    const val MAX_HOST_FILE_INFO_SUMMARY_LINES = 24
    const val MAX_HOST_FILE_INFO_SUMMARY_LINE_LENGTH = 1_024
    const val MAX_HOST_FILE_INFO_ERROR_MESSAGE_LENGTH = 240
    /** Protocol envelope. A host may advertise and enforce a smaller per-action runtime limit. */
    const val MAX_OUTPUT_BYTES = 4L * 1024L * 1024L * 1024L
}
