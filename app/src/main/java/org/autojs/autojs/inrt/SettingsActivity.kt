package org.autojs.autojs.inrt

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EdgeEffect
import androidx.appcompat.app.AppCompatActivity
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.Preference
import androidx.recyclerview.widget.RecyclerView
import org.autojs.autojs.runtime.api.Permissions
import org.autojs.autojs.project.ProjectConfig
import org.autojs.autojs.project.RuntimeRequiredPermissions
import org.autojs.autojs.service.ForegroundServiceManifest
import org.autojs.autojs.theme.preference.Syncable
import org.autojs.autojs.util.ViewUtils.excludePaddingClippableViewFromBottomNavigationBar
import org.autojs.autojs6.R
import org.autojs.autojs6.databinding.ActivitySettingsInrtBinding

/**
 * Created by Stardust on Dec 8, 2017.
 * Modified by SuperMonster003 as of Jan 28, 2026.
 */
class SettingsActivity : AppCompatActivity() {

    private val preferenceFragment by lazy { PreferenceFragment() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val binding = ActivitySettingsInrtBinding.inflate(layoutInflater).also {
            setContentView(it.root)
        }

        supportFragmentManager
            .beginTransaction()
            .replace(R.id.fragment_setting, preferenceFragment)
            .commit()

        binding.toolbar.apply {
            setTitle(R.string.text_settings)
            setSupportActionBar(this)
            setNavigationOnClickListener { finish() }
        }

        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        Permissions.registerRequestMultiplePermissionsLauncher(this)
    }

    override fun onResume() {
        super.onResume()
        listOf(
            R.string.key_foreground_service,
            R.string.key_post_notifications_permission,
            R.string.key_local_network_permission,
            R.string.key_display_over_other_apps,
            R.string.key_all_files_access,
        ).forEach { findPreference(it)?.sync() }
        ProjectConfig.fromAssets(this, ProjectConfig.configFileOfDir("project"))?.launchConfig?.let {
            Pref.updateLauncherVisibility(it)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        findPreference(R.string.key_all_files_access)?.sync()
    }

    private fun findPreference(keyRes: Int): Syncable? {
        return preferenceFragment.findPreference(getString(keyRes))
    }

    class PreferenceFragment : PreferenceFragmentCompat() {

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            addPreferencesFromResource(R.xml.fragment_preferences_inrt)
            // Without RECEIVE_BOOT_COMPLETED the app never receives the boot broadcast, so the switch could not work (Q8, D12).
            // zh-CN: 缺少 RECEIVE_BOOT_COMPLETED 时应用收不到开机广播, 开关不会生效 (Q8, D12).
            findPreference<Preference>(getString(R.string.key_run_on_boot_inrt))?.let { preference ->
                val requested = ForegroundServiceManifest.requestedPermissions(requireContext())
                if (requested != null && RuntimeRequiredPermissions.RECEIVE_BOOT_COMPLETED !in requested) {
                    preference.isEnabled = false
                    preference.setSummary(R.string.summary_run_on_boot_missing_permission)
                }
            }
            findPreference<Preference>("inrt_run_script")?.setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), LogActivity::class.java).putExtra(LogActivity.EXTRA_LAUNCH_SCRIPT, true))
                true
            }
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)

            setDivider(null)
            setDividerHeight(0)

            listView.edgeEffectFactory = object : RecyclerView.EdgeEffectFactory() {
                override fun createEdgeEffect(recyclerView: RecyclerView, direction: Int): EdgeEffect {
                    return EdgeEffect(recyclerView.context).apply {
                        color = recyclerView.context.getColor(R.color.md_blue_gray_500)
                    }
                }
            }

            listView.isHorizontalScrollBarEnabled = false
            listView.isVerticalScrollBarEnabled = false
            listView.excludePaddingClippableViewFromBottomNavigationBar()
        }
    }
}
