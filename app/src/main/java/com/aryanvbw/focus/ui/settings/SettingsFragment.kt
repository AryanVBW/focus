package com.aryanvbw.focus.ui.settings

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.aryanvbw.focus.BuildConfig
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.FragmentSettingsBinding
import com.aryanvbw.focus.databinding.ItemSettingRowBinding
import com.aryanvbw.focus.guard.GuardRules
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.session.FocusMath
import com.aryanvbw.focus.session.FocusNotifications
import com.aryanvbw.focus.ui.common.dp
import com.aryanvbw.focus.ui.common.tick
import com.aryanvbw.focus.util.AppSettings
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.transition.MaterialFadeThrough

/** Every row here changes something the app actually reads. */
class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private lateinit var guard: GuardSettings
    private lateinit var app: AppSettings

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { render() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterTransition = MaterialFadeThrough()
        exitTransition = MaterialFadeThrough()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        guard = GuardSettings(requireContext())
        app = AppSettings(requireContext())
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        val b = _binding ?: return
        val ctx = requireContext()
        b.sections.removeAllViews()

        section(R.string.settings_section_protection) {
            row(R.drawable.ic_shield, R.string.settings_service, if (Protection.isServiceEnabled(ctx)) getString(R.string.state_on) else getString(R.string.settings_service_off), chevron = true) {
                findNavController().navigate(R.id.navigation_permission_accessibility)
            }
            row(R.drawable.ic_bell, R.string.settings_notifications, getString(if (FocusNotifications.canPost(ctx)) R.string.settings_notifications_on else R.string.settings_notifications_off), chevron = true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !FocusNotifications.canPost(ctx)) {
                    askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
            }
        }

        section(R.string.settings_section_focus) {
            row(R.drawable.ic_hourglass, R.string.settings_session_length, getString(R.string.settings_minutes, app.getTimerLength()), value = true) { chooseSessionLength() }
            val apps = guard.blockedApps.size
            row(R.drawable.ic_apps, R.string.settings_apps, resources.getQuantityString(R.plurals.settings_apps_count, apps, apps), chevron = true) {
                findNavController().navigate(R.id.navigation_blocked_apps)
            }
            row(R.drawable.ic_lock, R.string.settings_apps_when, getString(if (guard.blockAppsOnlyInFocus) R.string.settings_apps_when_focus else R.string.settings_apps_when_always), value = true) { chooseAppsWhen() }
        }

        section(R.string.settings_section_habits) {
            row(R.drawable.ic_ticket, R.string.settings_passes, passesSummary(), value = true) { choosePasses() }
            row(R.drawable.ic_air, R.string.settings_nudge, nudgeSummary(), value = true) { chooseNudge() }
            toggle(R.drawable.ic_info, R.string.settings_card, R.string.settings_card_summary, guard.showFeedback) { guard.showFeedback = it }
            toggle(R.drawable.ic_vibrate, R.string.settings_haptics, R.string.settings_haptics_summary, guard.haptics) { guard.haptics = it }
        }

        section(R.string.settings_section_about) {
            row(R.drawable.ic_lock, R.string.settings_privacy, getString(R.string.settings_privacy_summary), chevron = true) { showPrivacy() }
            row(R.drawable.ic_code, R.string.settings_source, getString(R.string.settings_source_summary), chevron = true) {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) }
            }
        }

        val rules = GuardRules.get(ctx)
        b.tvFooter.text = getString(R.string.settings_footer, BuildConfig.VERSION_NAME, rules.version, rules.allRules.size)
    }

    // ------------------------------------------------------------------ dialogs

    private fun chooseSessionLength() = pick(
        R.string.settings_session_length, FocusMath.SESSION_LENGTHS, app.getTimerLength(),
        { getString(R.string.settings_minutes, it) },
    ) { app.setTimerLength(it) }

    private fun chooseAppsWhen() {
        val labels = arrayOf(getString(R.string.settings_apps_when_focus), getString(R.string.settings_apps_when_always))
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_apps_when)
            .setSingleChoiceItems(labels, if (guard.blockAppsOnlyInFocus) 0 else 1) { d, which ->
                d.dismiss()
                guard.blockAppsOnlyInFocus = which == 0
                render()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun choosePasses() = pick(
        R.string.settings_passes, intArrayOf(0, 1, 2, 3, 5), guard.passesPerDay,
        { if (it == 0) getString(R.string.settings_passes_none) else resources.getQuantityString(R.plurals.settings_passes_option, it, it, guard.passMinutes) },
    ) { guard.passesPerDay = it }

    private fun chooseNudge() = pick(
        R.string.settings_nudge, intArrayOf(0, 5, 10, 15, 20, 30), guard.nudgeMinutes,
        { if (it == 0) getString(R.string.state_off) else getString(R.string.settings_nudge_option, it) },
    ) { guard.nudgeMinutes = it }

    private fun pick(title: Int, options: IntArray, current: Int, label: (Int) -> String, apply: (Int) -> Unit) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setSingleChoiceItems(options.map(label).toTypedArray(), options.indexOf(current).coerceAtLeast(0)) { d, which ->
                d.dismiss()
                apply(options[which])
                render()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showPrivacy() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.settings_privacy)
            .setMessage(R.string.settings_privacy_body)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun passesSummary(): String = if (guard.passesPerDay == 0) getString(R.string.settings_passes_none)
    else resources.getQuantityString(R.plurals.settings_passes_option, guard.passesPerDay, guard.passesPerDay, guard.passMinutes)

    private fun nudgeSummary(): String = if (guard.nudgeMinutes == 0) getString(R.string.state_off)
    else getString(R.string.settings_nudge_option, guard.nudgeMinutes)

    // ------------------------------------------------------------------ builders

    private inner class Section(val list: LinearLayout) {
        fun row(icon: Int, title: Int, summary: String, value: Boolean = false, chevron: Boolean = false, onClick: () -> Unit) {
            val r = ItemSettingRowBinding.inflate(layoutInflater, list, true)
            r.ivIcon.setImageResource(icon)
            r.tvTitle.setText(title)
            if (value) {
                r.tvSummary.visibility = View.GONE
                r.tvValue.visibility = View.VISIBLE
                r.tvValue.text = summary
            } else {
                r.tvSummary.text = summary
            }
            r.ivChevron.visibility = if (chevron) View.VISIBLE else View.GONE
            r.root.setOnClickListener { it.tick(); onClick() }
        }

        fun toggle(icon: Int, title: Int, summary: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
            val r = ItemSettingRowBinding.inflate(layoutInflater, list, true)
            r.ivIcon.setImageResource(icon)
            r.tvTitle.setText(title)
            r.tvSummary.setText(summary)
            r.sw.visibility = View.VISIBLE
            r.sw.isChecked = checked
            r.root.setOnClickListener {
                it.tick()
                r.sw.isChecked = !r.sw.isChecked
                onChange(r.sw.isChecked)
            }
        }
    }

    private fun section(title: Int, build: Section.() -> Unit) {
        val ctx = requireContext()
        binding.sections.addView(TextView(ctx).apply {
            setText(title)
            setTextAppearance(R.style.TextAppearance_Focus_Label)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = ctx.dp(26)
                bottomMargin = ctx.dp(10)
            }
        })
        val card = MaterialCardView(ctx, null, com.google.android.material.R.attr.materialCardViewStyle)
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        card.addView(list)
        binding.sections.addView(card)
        Section(list).build()
        // hairline dividers between rows
        for (i in list.childCount - 1 downTo 1) {
            list.addView(View(ctx).apply {
                setBackgroundColor(ctx.getColor(R.color.stroke))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { marginStart = ctx.dp(66) }
            }, i)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val SOURCE_URL = "https://github.com/AryanVBW/focus"
    }
}
