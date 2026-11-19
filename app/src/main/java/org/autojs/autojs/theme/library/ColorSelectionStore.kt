package org.autojs.autojs.theme.library

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.autojs.autojs.core.image.ColorItems
import org.autojs.autojs.core.pref.keys.MiscStateKeys
import org.autojs.autojs.theme.ThemeChangeNotifier
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.app.ColorEntities.ColorHistory
import org.autojs.autojs.theme.app.ColorEntities.ColorInfo
import org.autojs.autojs.theme.app.ColorEntities.HistorySource
import org.autojs.autojs.theme.app.ColorEntities.PaletteHistory
import org.autojs.autojs.theme.app.ColorHistoryDatabase
import org.autojs.autojs.theme.library.ColorLibraryIds.SELECT_NONE
import org.autojs.autojs.theme.library.PresetColorLibraries.COLOR_LIBRARY_ID_DEFAULT
import org.autojs.autojs.theme.library.PresetColorLibraries.COLOR_LIBRARY_ID_MATERIAL
import org.autojs.autojs.theme.library.PresetColorLibraries.COLOR_LIBRARY_ID_PALETTE
import org.autojs.autojs.theme.library.PresetColorLibraries.PresetColorItem
import org.autojs.autojs.theme.library.PresetColorLibraries.PresetColorLibrary
import org.autojs.autojs.theme.library.PresetColorLibraries.presetColorLibraries
import org.autojs.autojs.util.ColorUtils
import org.autojs.autojs6.R
import kotlin.properties.Delegates

/**
 * The stored theme color selection, its summary and its use history. Moved out of the companion of
 * `ColorSelectBaseActivity` so that `colors.theme` and script theme changes in packaged apps do not reference the
 * host color pages (docs/inrt-slim/ROADMAP.md P4.2).
 * zh-CN: 已保存的主题色选中状态, 其摘要与使用历史. 从 `ColorSelectBaseActivity` 的伴生对象移出, 使打包应用中的
 * `colors.theme` 与脚本主题变更不再引用宿主颜色页面 (docs/inrt-slim/ROADMAP.md P4.2).
 *
 * Created by Claude (Opus 5.5) on Nov 19, 2026.
 */
object ColorSelectionStore {

    // The selection is remembered in MiscStateKeys.COLOR_SELECT_* (docs/settings/ROADMAP.md P4.2, appendix C Q15);
    // the display names of a user or intelligent selection are cached so summaries need no database access.
    // zh-CN: 选择记忆在 MiscStateKeys.COLOR_SELECT_* 中 (ROADMAP P4.2, 附录 C Q15); 用户库或智能库选中项的显示名称会缓存,
    // 使摘要无需访问数据库.

    private const val LIBRARY_NAME_SUMMARY_LENGTH = 12

    val customColorPosition: Int
        get() = /* return mColors.size() - 1; */ 0

    val defaultColorPosition: Int
        get() = customColorPosition + 1

    var isLegacyLayout: Boolean
        get() = MiscStateKeys.COLOR_SELECT_ACTIVITY_LEGACY_LAYOUT.get()
        set(value) = MiscStateKeys.COLOR_SELECT_ACTIVITY_LEGACY_LAYOUT.set(value)

    val colorItemsLegacy by lazy {
        mutableListOf<Pair</* colorRes */ Int, /* nameRes */ Int>>().apply {
            add(customColorPosition, R.color.custom_color_default to R.string.color_library_identifier_custom)
            add(defaultColorPosition, R.color.theme_color_default to R.string.color_library_identifier_default_colors)
            addAll(ColorItems.MATERIAL_COLORS)
        }
    }

    /**
     * The stored theme color selection, normalized by [ColorSelectionCodec] (legacy index included).
     * zh-CN: 经 [ColorSelectionCodec] 归一化 (含 legacy 索引) 的已保存主题色选中状态.
     */
    @JvmStatic
    fun currentColorSelection(): ColorSelection = ColorSelectionCodec.decode(
        libraryId = MiscStateKeys.COLOR_SELECT_LIBRARY_ID.get(),
        itemId = MiscStateKeys.COLOR_SELECT_ITEM_ID.get(),
        legacyIndex = (MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.storedOrNull() ?: SELECT_NONE),
        materialColorCount = ColorItems.MATERIAL_COLORS.size,
    )

    @JvmStatic
    fun getCurrentColorSummary(context: Context, withIdentifierPrefix: Boolean = true, withHexSuffix: Boolean = true): String = when {
        // The legacy layout cannot show intelligent libraries; name the active one instead (D13).
        // zh-CN: 旧布局无法显示智能库; 改为显示激活中的智能库名称 (D13).
        isLegacyLayout && currentColorSelection() is ColorSelection.Intelligent -> {
            val name = MiscStateKeys.COLOR_SELECT_LIBRARY_NAME.storedOrNull() ?: context.getString(R.string.color_library_title_intelligent_colors)
            val summary = "${context.getString(R.string.color_library_identifier_intelligent_colors)}: $name"
            if (withHexSuffix) "$summary [${ColorUtils.toString(ThemeColorManager.colorPrimary)}]" else summary
        }
        isLegacyLayout -> when (val index = (MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.storedOrNull() ?: defaultColorPosition)) {
            SELECT_NONE -> {
                val colorInt = ThemeColorManager.colorPrimary
                ColorUtils.toString(colorInt)
            }
            else -> {
                val colorItem = colorItemsLegacy[index]
                val (colorRes, nameRes) = colorItem
                val name = context.getString(nameRes)
                when {
                    !withHexSuffix -> name
                    else -> {
                        val colorInt = when (index) {
                            customColorPosition -> (MiscStateKeys.COLOR_SELECT_CUSTOM_COLOR.storedOrNull() ?: context.getColor(R.color.custom_color_default))
                            else -> context.getColor(colorRes)
                        }
                        "$name [${ColorUtils.toString(colorInt)}]"
                    }
                }
            }
        }
        else -> {
            var identifier: String? = null
            var colorName: String? = null
            val colorInt = ThemeColorManager.colorPrimary
            when (val selection = currentColorSelection()) {
                ColorSelection.Palette -> {
                    identifier = context.getString(R.string.color_library_identifier_palette)
                }
                is ColorSelection.UserColor -> {
                    identifier = selectionLibraryNameForSummary() ?: context.getString(R.string.color_library_identifier_created)
                    colorName = MiscStateKeys.COLOR_SELECT_ITEM_NAME.storedOrNull()
                }
                is ColorSelection.Favorite -> {
                    identifier = context.getString(R.string.color_library_identifier_favorites)
                }
                is ColorSelection.Intelligent -> {
                    identifier = selectionLibraryNameForSummary() ?: context.getString(R.string.color_library_identifier_intelligent_colors)
                    colorName = MiscStateKeys.COLOR_SELECT_ITEM_NAME.storedOrNull()
                }
                is ColorSelection.Unknown -> Unit
                is ColorSelection.Preset -> presetColorLibraries.find { it.id == selection.libraryId }?.let { lib: PresetColorLibrary ->
                    // identifier = when {
                    //     lib.isCreated -> {
                    //         lib.identifierString?.let { idStr ->
                    //             when {
                    //                 idStr.estimateVisualWidth <= 10 -> idStr
                    //                 else -> {
                    //                     var newStr = idStr
                    //                     while (newStr.estimateVisualWidth > 8) {
                    //                         newStr = newStr.dropLast(1)
                    //                     }
                    //                     "$newStr..."
                    //                 }
                    //             }
                    //         } ?: lib.titleString?.let { titleStr ->
                    //             when {
                    //                 titleStr.estimateVisualWidth <= 10 -> titleStr
                    //                 else -> {
                    //                     var newStr = titleStr
                    //                     while (newStr.estimateVisualWidth > 8) {
                    //                         newStr = newStr.dropLast(1)
                    //                     }
                    //                     "$newStr..."
                    //                 }
                    //             }
                    //         } ?: context.getString(R.string.color_library_identifier_created)
                    //         context.getString(R.string.color_library_identifier_created)
                    //     }
                    //     else -> context.getString(lib.identifierRes)
                    // }
                    identifier = context.getString(lib.identifierRes)
                    selection.itemId?.let { itemId ->
                        lib.colors.find { it.itemId == itemId }?.let { item ->
                            // colorName = item.nameString
                            //     ?: item.nameRes.takeUnless {
                            //         it == R.string.text_unknown
                            //     }?.let { context.getString(it) }
                            colorName = context.getString(item.nameRes)
                        }
                    }
                }
            }
            val colorString = ColorUtils.toString(colorInt)
            when {
                identifier != null && colorName != null -> when {
                    withIdentifierPrefix -> when {
                        withHexSuffix -> "$identifier | $colorName [$colorString]"
                        else -> "$identifier | $colorName"
                    }
                    else -> when {
                        withHexSuffix -> "$colorName [$colorString]"
                        else -> colorName
                    }
                }
                identifier != null -> when {
                    withIdentifierPrefix -> "$identifier | $colorString"
                    else -> colorString
                }
                colorName != null -> when {
                    withHexSuffix -> "$colorName [$colorString]"
                    else -> colorName
                }
                else -> colorString
            }
        }
    }

    /**
     * Records one use of a palette color; [source] is [HistorySource.USER] or [HistorySource.SCRIPT] (roadmap P5.2).
     * zh-CN: 记录调色板颜色的一次使用; [source] 为 [HistorySource.USER] 或 [HistorySource.SCRIPT] (Roadmap P5.2).
     */
    @JvmStatic
    fun saveDatabaseForPaletteHistory(dispatcherScope: CoroutineScope? = null, applicationContext: Context, color: Int, source: String = HistorySource.USER, sourceDetail: String? = null) {
        saveHistory(dispatcherScope) {
            var itemId by Delegates.notNull<Int>()
            savePaletteHistory(applicationContext, color, source, sourceDetail).also { itemId = it }
            saveColorHistory(applicationContext, COLOR_LIBRARY_ID_PALETTE, itemId, source, sourceDetail)
        }
    }

    @JvmStatic
    fun saveDatabaseForColorHistory(dispatcherScope: CoroutineScope? = null, applicationContext: Context, libraryId: Int, itemId: Int, source: String = HistorySource.USER) {
        saveHistory(dispatcherScope) {
            saveColorHistory(applicationContext, libraryId, itemId, source)
        }
    }

    private fun saveHistory(
        dispatcherScope: CoroutineScope? = null,
        saveJob: suspend CoroutineScope.() -> Unit,
    ) {
        when (dispatcherScope) {
            null -> CoroutineScope(Dispatchers.IO).launch(block = saveJob)
            else -> dispatcherScope.launch(context = Dispatchers.IO, block = saveJob)
        }
    }

    private suspend fun savePaletteHistory(applicationContext: Context, color: Int, source: String, sourceDetail: String? = null): Int {
        val dao = ColorHistoryDatabase.getInstance(applicationContext).paletteHistoryDao()
        val colorInfo = ColorInfo(ColorUtils.toHex(color, 6))
        return dao.upsert(PaletteHistory(colorInfo = colorInfo, source = source, sourceDetail = sourceDetail).apply { setLastUsedTimeCurrent() }).toInt()
    }

    private suspend fun saveColorHistory(applicationContext: Context, libraryId: Int, itemId: Int, source: String, sourceDetail: String? = null) {
        val dao = ColorHistoryDatabase.getInstance(applicationContext).colorHistoryDao()
        dao.upsert(ColorHistory(libraryId = libraryId, itemId = itemId, source = source, sourceDetail = sourceDetail).apply { setLastUsedTimeCurrent() })
    }

    @JvmStatic
    fun savePrefsForLegacyPalette(color: Int) {
        MiscStateKeys.COLOR_SELECT_CUSTOM_COLOR.set(color or -0x1000000)
        MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.set(customColorPosition)
    }

    fun savePrefsForLegacy(context: Context, colorItem: PresetColorItem) {
        when (colorItem.libraryId) {
            COLOR_LIBRARY_ID_DEFAULT -> {
                if (context.getColor(colorItem.colorRes) == context.getColor(R.color.theme_color_default)) {
                    MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.set(defaultColorPosition)
                } else {
                    MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.set(SELECT_NONE)
                }
            }
            COLOR_LIBRARY_ID_MATERIAL -> {
                val index = colorItem.itemId
                if (index !in ColorItems.MATERIAL_COLORS.indices) {
                    MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.set(SELECT_NONE)
                } else {
                    val fixedIndex = maxOf(
                        defaultColorPosition,
                        customColorPosition,
                    ) + 1 + index
                    MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.set(fixedIndex)
                }
            }
            else -> {
                MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.set(SELECT_NONE)
            }
        }
    }

    fun savePrefsForLibraries(colorItem: PresetColorItem) {
        savePrefsForLibraries(colorItem.libraryId, colorItem.itemId)
    }

    fun savePrefsForLibraries(libraryId: Int, itemId: Int) {
        MiscStateKeys.COLOR_SELECT_LIBRARY_ID.set(libraryId)
        MiscStateKeys.COLOR_SELECT_ITEM_ID.set(itemId)
    }

    /**
     * The selected library or color is gone: keep the theme color, but record it as a palette selection.
     * zh-CN: 选中的颜色库或颜色已不存在: 保留主题色, 但改记为调色盘选择.
     */
    @JvmStatic
    fun fallBackToPaletteSelection(context: Context) {
        val color = ThemeColorManager.colorPrimary
        savePrefsForLibraries(COLOR_LIBRARY_ID_PALETTE, 0)
        savePrefsForLegacyPalette(color)
        saveDatabaseForPaletteHistory(applicationContext = context.applicationContext, color = color)
        ThemeChangeNotifier.notifyThemeChanged()
    }

    /**
     * Records an active intelligent library as the selection; the item id holds the starting group (D9).
     * zh-CN: 将激活的智能库记为选中状态; 条目 id 保存起始组 (D9).
     */
    @JvmStatic
    fun savePrefsForIntelligent(libraryId: Int, startGroupId: Long?) {
        ColorSelectionCodec.encode(ColorSelection.Intelligent(libraryId, startGroupId)).let { (library, item) ->
            savePrefsForLibraries(library, item)
        }
        MiscStateKeys.COLOR_SELECT_LEGACY_SELECTED_INDEX.set(SELECT_NONE)
    }

    fun savePrefsForSelectionNames(libraryName: String?, itemName: String?) {
        MiscStateKeys.COLOR_SELECT_LIBRARY_NAME.set(libraryName)
        MiscStateKeys.COLOR_SELECT_ITEM_NAME.set(itemName)
    }

    private fun selectionLibraryNameForSummary(): String? = MiscStateKeys.COLOR_SELECT_LIBRARY_NAME.storedOrNull()?.let {
        if (it.length <= LIBRARY_NAME_SUMMARY_LENGTH) it else it.take(LIBRARY_NAME_SUMMARY_LENGTH - 2).trimEnd() + "..."
    }

}
