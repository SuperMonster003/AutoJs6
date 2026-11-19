package org.autojs.autojs.ui.edit.editor.ace

// Formerly in AceEditorFontUiPreferences.kt; on its own so that the keys of EditorKeyboardKeys keep their defaults
// when the font dialog moves to the app flavor (docs/inrt-slim/ROADMAP.md P4.2).
// zh-CN: 原先在 AceEditorFontUiPreferences.kt 中; 单独成文件, 字体对话框移到 app 变体后 EditorKeyboardKeys 的键仍能取得默认值
// (docs/inrt-slim/ROADMAP.md P4.2).
//
// Created by Claude (Opus 5.5) on Nov 19, 2026.

enum class AceEditorFontSortField(
    val typeLockedByDefault: Boolean,
) {
    NAME(typeLockedByDefault = true),
    SIZE(typeLockedByDefault = false),
}
