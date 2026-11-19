package org.autojs.autojs.theme.library

import org.autojs.autojs.core.image.ColorItems
import org.autojs.autojs6.R

/**
 * Preset color libraries and their ids, shared by the color pages and `colors.theme` of the scripting API.
 * Moved out of the companion of `ColorLibrariesActivity` so that code kept in packaged apps does not
 * reference the host pages (docs/inrt-slim/ROADMAP.md P4.2).
 * zh-CN: 预设颜色库及其 id, 由颜色页面与脚本 API 的 `colors.theme` 共用. 从 `ColorLibrariesActivity` 的伴生对象移出,
 * 使打包应用保留的代码不再引用宿主页面 (docs/inrt-slim/ROADMAP.md P4.2).
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
object PresetColorLibraries {

    const val COLOR_LIBRARY_ID_DEFAULT = 0x01
    const val COLOR_LIBRARY_ID_MATERIAL = 0x02
    const val COLOR_LIBRARY_ID_ANDROID = 0x03
    const val COLOR_LIBRARY_ID_CSS = 0x04
    const val COLOR_LIBRARY_ID_WEB = 0x05

    const val COLOR_LIBRARY_ID_PALETTE = 0x21
    const val COLOR_LIBRARY_ID_INTELLIGENT = 0x22


    val presetColorLibraries by lazy {
        listOf(
            PresetColorLibrary(
                id = COLOR_LIBRARY_ID_DEFAULT,
                nameRes = R.string.color_library_default_colors,
                titleRes = R.string.color_library_title_default_colors,
                identifierRes = R.string.color_library_identifier_default_colors,
                colors = listOf(
                    R.color.web_navajo_white to R.string.web_navajo_white,
                    R.color.md_teal_800 to R.string.md_teal_800,
                    R.color.md_blue_gray_800 to R.string.md_blue_gray_800,
                    R.color.window_background_light to R.string.color_name_window_background_light,
                    R.color.window_background_night to R.string.color_name_window_background_night,
                ).mapIndexed { index, (colorRes, nameRes) ->
                    PresetColorItem(index, COLOR_LIBRARY_ID_DEFAULT, colorRes, nameRes)
                },
            ),
            PresetColorLibrary(
                id = COLOR_LIBRARY_ID_INTELLIGENT,
                nameRes = R.string.color_library_intelligent_colors,
                titleRes = R.string.color_library_title_intelligent_colors,
                identifierRes = R.string.color_library_identifier_intelligent_colors,
                colors = emptyList<PresetColorItem>(),
            ),
            PresetColorLibrary(
                id = COLOR_LIBRARY_ID_MATERIAL,
                nameRes = R.string.color_library_material_design_colors,
                titleRes = R.string.color_library_title_material_design_colors,
                identifierRes = R.string.color_library_identifier_material_design_colors,
                colors = ColorItems.MATERIAL_COLORS.mapIndexed { index, (colorRes, nameRes) ->
                    PresetColorItem(index, COLOR_LIBRARY_ID_MATERIAL, colorRes, nameRes)
                },
            ),
            PresetColorLibrary(
                id = COLOR_LIBRARY_ID_ANDROID,
                nameRes = R.string.color_library_android_colors,
                titleRes = R.string.color_library_title_android_colors,
                identifierRes = R.string.color_library_identifier_android_colors,
                colors = ColorItems.ANDROID_COLORS.mapIndexed { index, (colorRes, nameRes) ->
                    PresetColorItem(index, COLOR_LIBRARY_ID_ANDROID, colorRes, nameRes)
                },
            ),
            PresetColorLibrary(
                id = COLOR_LIBRARY_ID_CSS,
                nameRes = R.string.color_library_css_colors,
                titleRes = R.string.color_library_title_css_colors,
                identifierRes = R.string.color_library_identifier_css_colors,
                colors = ColorItems.CSS_COLORS.mapIndexed { index, (colorRes, nameRes) ->
                    PresetColorItem(index, COLOR_LIBRARY_ID_CSS, colorRes, nameRes)
                },
            ),
            PresetColorLibrary(
                id = COLOR_LIBRARY_ID_WEB,
                nameRes = R.string.color_library_web_colors,
                titleRes = R.string.color_library_title_web_colors,
                identifierRes = R.string.color_library_identifier_web_colors,
                colors = ColorItems.WEB_COLORS.mapIndexed { index, (colorRes, nameRes) ->
                    PresetColorItem(index, COLOR_LIBRARY_ID_WEB, colorRes, nameRes)
                },
            ),
        )
    }

    val presetColorItems by lazy {
        presetColorLibraries.flatMap { it.colors }
    }

    /** Item ids of the two window backgrounds in the default library. zh-CN: 默认颜色库中两个窗口背景色的条目 id. */
    const val ITEM_ID_WINDOW_BACKGROUND_LIGHT = 3
    const val ITEM_ID_WINDOW_BACKGROUND_NIGHT = 4

    /**
     * The items shown on a library page. In the default library the two window backgrounds are merged into one
     * "background color" entry (roadmap P1.6), which keeps the light item id so stored selections still match.
     * zh-CN: 颜色库页面显示的条目. 默认颜色库中的两个窗口背景色合并为一个 "背景色" 条目 (Roadmap P1.6),
     * 该条目沿用亮色的条目 id, 使已保存的选中状态仍能对应.
     */
    fun displayColorsOf(library: PresetColorLibrary): List<PresetColorItem> = when {
        !library.isDefault -> library.colors
        else -> library.colors.mapNotNull { item ->
            when (item.itemId) {
                ITEM_ID_WINDOW_BACKGROUND_LIGHT -> item.copy(nameRes = R.string.text_background_color, mergedColorRes = R.color.window_background_night)
                ITEM_ID_WINDOW_BACKGROUND_NIGHT -> null
                else -> item
            }
        }
    }

    data class PresetColorItem(
        val itemId: Int,
        val libraryId: Int,
        val colorRes: Int,
        val nameRes: Int,
        /** A second color shown with [colorRes] for a merged entry. zh-CN: 合并条目中与 [colorRes] 一同显示的第二种颜色. */
        val mergedColorRes: Int? = null,
    ) {
        val isMerged: Boolean
            get() = mergedColorRes != null
    }

    data class PresetColorLibrary(
        val id: Int,
        val nameRes: Int,
        val titleRes: Int,
        val identifierRes: Int,
        val colors: List<PresetColorItem> = emptyList(),
    ) {
        val isIntelligent get() = id == COLOR_LIBRARY_ID_INTELLIGENT
        val isDefault get() = id == COLOR_LIBRARY_ID_DEFAULT
        val isMaterial get() = id == COLOR_LIBRARY_ID_MATERIAL
    }

}
