package org.autojs.autojs.ui.settings

import android.animation.ValueAnimator
import android.content.SharedPreferences
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.EdgeEffect
import androidx.core.animation.doOnEnd
import androidx.core.view.doOnNextLayout
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.SwitchPreference
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.autojs.autojs.core.pref.keys.EditorKeys
import org.autojs.autojs.theme.ThemeColorManager
import org.autojs.autojs.theme.preference.MaterialListPreference
import org.autojs.autojs.ui.edit.editor.engine.EditorEnginePreferences
import org.autojs.autojs.ui.wizard.SetupWizards
import org.autojs.autojs.util.ViewUtils.excludePaddingClippableViewFromBottomNavigationBar
import org.autojs.autojs6.R

class PreferencesFragment : PreferenceFragmentCompat(), SharedPreferences.OnSharedPreferenceChangeListener {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        EditorEnginePreferences.initialize(requireContext())
        setPreferencesFromResource(R.xml.fragment_preferences, rootKey)
        findPreference<Preference>(getString(R.string.key_screen_capture_scope))?.isVisible =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        findPreference<Preference>(getString(R.string.key_setup_wizards))?.setOnPreferenceClickListener {
            SetupWizards.showChooser(requireActivity())
            true
        }
    }

    override fun onResume() {
        super.onResume()
        EditorEnginePreferences.reconcile(requireContext())
        preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)
        refreshSharedCodeEditorPreferences()
    }

    override fun onPause() {
        preferenceManager.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
        super.onPause()
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (key in sharedCodeEditorPreferenceKeys) {
            refreshSharedCodeEditorPreferences()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        listView.edgeEffectFactory = object : RecyclerView.EdgeEffectFactory() {
            override fun createEdgeEffect(recyclerView: RecyclerView, direction: Int): EdgeEffect {
                return EdgeEffect(recyclerView.context).apply {
                    color = ThemeColorManager.colorPrimary
                }
            }
        }
        listView.isHorizontalScrollBarEnabled = false
        listView.isVerticalScrollBarEnabled = false
        listView.excludePaddingClippableViewFromBottomNavigationBar()
        if (savedInstanceState == null) {
            activity?.intent?.getStringExtra(PreferencesActivity.EXTRA_FOCUS_CATEGORY)
                ?.let { name -> PreferencesActivity.Category.entries.firstOrNull { it.name == name } }
                ?.let(::focusCategory)
        }
    }

    // Scrolls the category to the top and flashes its rows once (docs/explorer/ROADMAP.md appendix B Q1 (a)).
    // zh-CN: 把分类滚动到顶部, 并让其各行闪烁一次 (ROADMAP 附录 B Q1 (a)).
    private fun focusCategory(category: PreferencesActivity.Category) {
        val group = findPreference<Preference>(getString(category.anchorKey))?.parent ?: return
        val positions = listView.adapter as? PreferenceGroup.PreferencePositionCallback ?: return
        val start = positions.getPreferenceAdapterPosition(group).takeIf { it != RecyclerView.NO_POSITION } ?: return
        val rows = 1 + (0 until group.preferenceCount).count { group.getPreference(it).isVisible }
        (listView.layoutManager as? LinearLayoutManager)?.scrollToPositionWithOffset(start, 0)
        listView.doOnNextLayout {
            val color = ThemeColorManager.colorPrimary
            (start until start + rows).mapNotNull { listView.findViewHolderForAdapterPosition(it)?.itemView }.forEach { row ->
                val overlay = ColorDrawable(color).apply { alpha = 0 }
                row.foreground = overlay
                ValueAnimator.ofInt(0, HIGHLIGHT_ALPHA, HIGHLIGHT_ALPHA, 0).apply {
                    duration = HIGHLIGHT_MILLIS
                    startDelay = 150
                    addUpdateListener { overlay.alpha = it.animatedValue as Int }
                    doOnEnd { if (row.foreground === overlay) row.foreground = null }
                    start()
                }
            }
        }
    }

    private fun refreshSharedCodeEditorPreferences() {
        findPreference<MaterialListPreference>(getString(R.string.key_editor_engine))?.useEntrySummaryProvider()
        findPreference<MaterialListPreference>(getString(R.string.key_editor_log_button_behavior))?.useEntrySummaryProvider()
        findPreference<SwitchPreference>(getString(R.string.key_editor_auto_show_log_bottom_sheet_on_run))?.isChecked =
            EditorKeys.EDITOR_AUTO_SHOW_LOG_BOTTOM_SHEET_ON_RUN.get()
        listView.adapter?.notifyDataSetChanged()
    }

    private companion object {
        const val HIGHLIGHT_ALPHA = 56
        const val HIGHLIGHT_MILLIS = 1600L
    }

    private val sharedCodeEditorPreferenceKeys: Set<String>
        get() = setOf(
            getString(R.string.key_editor_engine),
            getString(R.string.key_editor_auto_show_log_bottom_sheet_on_run),
            getString(R.string.key_editor_log_button_behavior),
        )
}
