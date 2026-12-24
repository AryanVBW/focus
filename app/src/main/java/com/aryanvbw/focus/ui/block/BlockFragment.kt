package com.aryanvbw.focus.ui.block

import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.FragmentBlockBinding
import com.aryanvbw.focus.databinding.ItemGuardAppHeaderBinding
import com.aryanvbw.focus.databinding.ItemGuardSurfaceBinding
import com.aryanvbw.focus.guard.GuardRules
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.guard.rules.GuardMode
import com.aryanvbw.focus.guard.rules.GuardRuleSet
import com.aryanvbw.focus.guard.rules.SurfaceRule
import com.aryanvbw.focus.service.FocusAccessibilityService
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * The "Block" tab: which distracting parts of which apps Focus backs you out of, and how.
 */
class BlockFragment : Fragment() {

    private var _binding: FragmentBlockBinding? = null
    private val binding get() = _binding!!

    private lateinit var settings: GuardSettings
    private lateinit var rules: GuardRuleSet

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBlockBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settings = GuardSettings(requireContext())
        rules = GuardRules.get(requireContext())

        binding.btnEnableService.setOnClickListener {
            runCatching { findNavController().navigate(R.id.navigation_permission_accessibility) }
        }
        binding.switchGuard.setOnCheckedChangeListener { button, checked ->
            if (button.isPressed) {
                settings.guardEnabled = checked
                renderStatus()
            }
        }
        binding.cardPasses.setOnClickListener { choosePassesPerDay() }
        binding.rowNudge.root.setOnClickListener { chooseNudgeMinutes() }
        binding.rowFeedback.root.setOnClickListener {
            settings.showFeedback = !settings.showFeedback
            renderHabits()
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        renderStatus()
        renderStats()
        renderRules()
        renderHabits()
        binding.tvRulesFooter.text =
            "Detection rules v${rules.version} · ${rules.allRules.size} surfaces in ${rules.apps.count { it.surfaces.isNotEmpty() }} apps and ${rules.browsers.size} browsers"
    }

    private fun renderStatus() {
        val serviceOn = isServiceEnabled(requireContext())
        binding.btnEnableService.visibility = if (serviceOn) View.GONE else View.VISIBLE
        binding.switchGuard.visibility = if (serviceOn) View.VISIBLE else View.GONE
        binding.switchGuard.isChecked = settings.guardEnabled
        val (title, detail) = when {
            !serviceOn -> R.string.guard_status_off to R.string.guard_status_off_detail
            settings.guardEnabled -> R.string.guard_status_on to R.string.guard_status_on_detail
            else -> R.string.guard_status_paused to R.string.guard_status_paused_detail
        }
        binding.tvStatusTitle.setText(title)
        binding.tvStatusDetail.setText(detail)
    }

    private fun renderStats() {
        val now = System.currentTimeMillis()
        binding.tvBlockedToday.text = settings.blockedToday(now).toString()
        binding.tvBlockedTotal.text = "blocked today · ${settings.blockedTotal()} all time"
        binding.tvPassesLeft.text = settings.passesLeftToday(now).toString()
        binding.tvPassesDetail.text = "passes left today · ${settings.passMinutes} min each"
    }

    private fun renderRules() {
        val inflater = layoutInflater
        val apps = binding.containerApps
        apps.removeAllViews()
        val pm = requireContext().packageManager
        rules.apps
            .filter { it.surfaces.isNotEmpty() }
            .map { it to isInstalled(pm, it.packageName) }
            .sortedByDescending { it.second }
            .forEach { (app, installed) ->
                val header = ItemGuardAppHeaderBinding.inflate(inflater, apps, true)
                header.tvAppName.text = app.name
                header.tvAppState.setText(if (installed) R.string.guard_installed else R.string.guard_not_installed)
                app.surfaces.forEach { addRuleRow(apps, it) }
            }

        val web = binding.containerWeb
        web.removeAllViews()
        rules.webRules.forEach { addRuleRow(web, it) }
    }

    private fun addRuleRow(parent: ViewGroup, rule: SurfaceRule) {
        val row = ItemGuardSurfaceBinding.inflate(layoutInflater, parent, true)
        row.tvSurfaceTitle.text = if (rule.beta) "${rule.title} · beta" else rule.title
        row.tvSurfaceDescription.text = rule.description
        row.tvSurfaceMode.text = modeLabel(rule)
        row.root.setOnClickListener { chooseMode(rule) }
    }

    private fun modeLabel(rule: SurfaceRule): String = when (settings.mode(rule)) {
        GuardMode.BLOCK -> getString(R.string.guard_mode_block)
        GuardMode.ALLOW_FROM_CHATS -> getString(R.string.guard_mode_chats)
        GuardMode.OFF -> getString(R.string.guard_mode_off)
        GuardMode.LIMIT -> {
            val limit = settings.limitMinutes(rule.id)
            val usedMin = settings.usedTodayMs(rule.id, System.currentTimeMillis()) / 60_000
            "$limit min/day · ${(limit - usedMin).coerceAtLeast(0)} left"
        }
    }

    private fun chooseMode(rule: SurfaceRule) {
        val modes = buildList {
            add(GuardMode.BLOCK)
            if (rule.supportsChats) add(GuardMode.ALLOW_FROM_CHATS)
            add(GuardMode.LIMIT)
            add(GuardMode.OFF)
        }
        val labels = modes.map {
            getString(
                when (it) {
                    GuardMode.BLOCK -> R.string.guard_choice_block
                    GuardMode.ALLOW_FROM_CHATS -> R.string.guard_choice_chats
                    GuardMode.LIMIT -> R.string.guard_choice_limit
                    GuardMode.OFF -> R.string.guard_choice_off
                }
            )
        }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("${rule.appName} · ${rule.title}")
            .setSingleChoiceItems(labels, modes.indexOf(settings.mode(rule))) { dialog, which ->
                dialog.dismiss()
                val mode = modes[which]
                if (mode == GuardMode.LIMIT) chooseLimit(rule) else {
                    settings.setMode(rule.id, mode)
                    renderRules()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseLimit(rule: SurfaceRule) {
        val options = intArrayOf(5, 10, 15, 20, 30, 45, 60)
        val current = options.indexOf(settings.limitMinutes(rule.id)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Daily limit for ${rule.title}")
            .setSingleChoiceItems(options.map { "$it minutes a day" }.toTypedArray(), current) { dialog, which ->
                dialog.dismiss()
                settings.setLimitMinutes(rule.id, options[which])
                settings.setMode(rule.id, GuardMode.LIMIT)
                renderRules()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun choosePassesPerDay() {
        val options = intArrayOf(0, 1, 2, 3, 5)
        val current = options.indexOf(settings.passesPerDay).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.guard_passes_title)
            .setSingleChoiceItems(
                options.map { if (it == 0) "No passes" else "$it a day, ${settings.passMinutes} min each" }.toTypedArray(),
                current,
            ) { dialog, which ->
                dialog.dismiss()
                settings.passesPerDay = options[which]
                renderStats()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseNudgeMinutes() {
        val options = intArrayOf(0, 5, 10, 15, 20, 30)
        val current = options.indexOf(settings.nudgeMinutes).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.guard_nudge_title)
            .setSingleChoiceItems(
                options.map { if (it == 0) "Off" else "After $it minutes of scrolling" }.toTypedArray(),
                current,
            ) { dialog, which ->
                dialog.dismiss()
                settings.nudgeMinutes = options[which]
                renderHabits()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun renderHabits() {
        val minutes = settings.nudgeMinutes
        binding.rowNudge.tvSurfaceTitle.setText(R.string.guard_nudge_title)
        binding.rowNudge.tvSurfaceDescription.text = if (minutes == 0) getString(R.string.guard_nudge_off) else
            "A pause screen after $minutes min of continuous scrolling in Instagram, YouTube, Facebook, X, Reddit and other feeds."
        binding.rowNudge.tvSurfaceMode.text = if (minutes == 0) "Off" else "$minutes min"

        binding.rowFeedback.tvSurfaceTitle.setText(R.string.guard_feedback_title)
        binding.rowFeedback.tvSurfaceDescription.setText(R.string.guard_feedback_desc)
        binding.rowFeedback.tvSurfaceMode.text = if (settings.showFeedback) "On" else "Off"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private fun isInstalled(pm: PackageManager, pkg: String): Boolean =
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess

        /** Reads the secure setting, which is accurate even before the service binds. */
        fun isServiceEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            val component = "${context.packageName}/${FocusAccessibilityService::class.java.name}"
            val short = "${context.packageName}/.service.FocusAccessibilityService"
            return enabled.split(':').any { it.equals(component, true) || it.equals(short, true) }
        }
    }
}
