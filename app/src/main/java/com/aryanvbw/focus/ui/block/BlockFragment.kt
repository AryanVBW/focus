package com.aryanvbw.focus.ui.block

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.FragmentBlockBinding
import com.aryanvbw.focus.databinding.ItemGuardAppHeaderBinding
import com.aryanvbw.focus.databinding.ItemGuardSurfaceBinding
import com.aryanvbw.focus.guard.GuardRules
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.guard.rules.GuardMode
import com.aryanvbw.focus.guard.rules.GuardRuleSet
import com.aryanvbw.focus.guard.rules.SurfaceRule
import com.aryanvbw.focus.session.FocusState
import com.aryanvbw.focus.ui.common.dp
import com.aryanvbw.focus.ui.common.greyscale
import com.aryanvbw.focus.ui.common.staggerIn
import com.aryanvbw.focus.ui.common.tick
import com.aryanvbw.focus.ui.theme.themeColor
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.transition.MaterialFadeThrough

/** The Block tab: which distracting parts of which apps Focus backs you out of, and how. */
class BlockFragment : Fragment() {

    private var _binding: FragmentBlockBinding? = null
    private val binding get() = _binding!!

    private lateinit var settings: GuardSettings
    private lateinit var focus: FocusState
    private lateinit var rules: GuardRuleSet

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterTransition = MaterialFadeThrough()
        exitTransition = MaterialFadeThrough()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBlockBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        settings = GuardSettings(requireContext())
        focus = FocusState(requireContext())
        rules = GuardRules.get(requireContext())

        binding.logoStatus.showOrbit = false
        binding.logoStatus.hapticsOnImpact = false
        binding.btnEnableService.setOnClickListener {
            findNavController().navigate(R.id.navigation_permission_accessibility)
        }
        binding.switchGuard.setOnCheckedChangeListener { button, checked ->
            if (checked != settings.guardEnabled) {
                button.tick()
                settings.guardEnabled = checked
                renderStatus(animate = true)
            }
        }
        binding.statPasses.root.setOnClickListener { choosePassesPerDay() }
        binding.statBlocked.tvLabel.setText(R.string.guard_stat_blocked)
        binding.statPasses.tvLabel.setText(R.string.guard_stat_passes)
        if (savedInstanceState == null) staggerIn(binding.content)
    }

    override fun onResume() {
        super.onResume()
        renderStatus(animate = false)
        renderStats()
        renderRules()
        binding.tvRulesFooter.text = getString(
            R.string.guard_footer, rules.version, rules.allRules.size, rules.apps.count { it.surfaces.isNotEmpty() }, rules.browsers.size,
        )
    }

    private fun renderStatus(animate: Boolean) {
        val status = Protection.status(requireContext())
        val serviceOn = status == Protection.Status.ON
        val focusOn = focus.isActive()
        binding.btnEnableService.visibility = if (serviceOn) View.GONE else View.VISIBLE
        binding.btnEnableService.setText(if (status == Protection.Status.OFF) R.string.guard_turn_on else R.string.protection_fix)
        binding.switchGuard.visibility = if (serviceOn) View.VISIBLE else View.GONE
        binding.switchGuard.isChecked = settings.guardEnabled
        binding.tvFocusBanner.visibility = if (serviceOn && focusOn) View.VISIBLE else View.GONE
        val (title, detail) = when {
            status == Protection.Status.STALLED -> R.string.protection_stalled_title to R.string.protection_stalled_body
            status == Protection.Status.BLOCKED_BY_ADVANCED_PROTECTION -> R.string.protection_aapm_title to R.string.protection_aapm_short
            !serviceOn -> R.string.guard_status_off to R.string.guard_status_off_detail
            focusOn -> R.string.guard_status_focus to R.string.guard_status_focus_detail
            settings.guardEnabled -> R.string.guard_status_on to R.string.guard_status_on_detail
            else -> R.string.guard_status_paused to R.string.guard_status_paused_detail
        }
        binding.tvStatusTitle.setText(title)
        binding.tvStatusDetail.setText(detail)
        binding.logoStatus.setActive(serviceOn && (settings.guardEnabled || focusOn), animate = animate)
    }

    private fun renderStats() {
        val now = System.currentTimeMillis()
        binding.statBlocked.tvValue.text = settings.blockedToday(now).toString()
        binding.statPasses.tvValue.text = getString(R.string.guard_passes_value, settings.passesLeftToday(now), settings.passesPerDay)
    }

    private fun renderRules() {
        val ctx = requireContext()
        val pm = ctx.packageManager
        val apps = binding.containerApps
        apps.removeAllViews()
        rules.apps
            .filter { it.surfaces.isNotEmpty() }
            .map { it to Protection.isInstalled(pm, it.packageName) }
            .sortedByDescending { it.second }
            .forEach { (app, installed) ->
                val header = ItemGuardAppHeaderBinding.inflate(layoutInflater, apps, true)
                header.tvAppName.text = app.name
                header.tvAppState.setText(if (installed) R.string.guard_installed else R.string.guard_not_installed)
                val icon = if (installed) runCatching { pm.getApplicationIcon(app.packageName).greyscale() }.getOrNull() else null
                if (icon != null) header.ivAppIcon.setImageDrawable(icon) else header.ivAppIcon.visibility = View.GONE
                val card = cardIn(apps)
                app.surfaces.forEachIndexed { i, rule -> addRuleRow(card, rule, divider = i > 0) }
            }

        val web = binding.containerWeb
        web.removeAllViews()
        rules.webRules.forEachIndexed { i, rule -> addRuleRow(web, rule, divider = i > 0) }
    }

    private fun cardIn(parent: ViewGroup): LinearLayout {
        val ctx = requireContext()
        val card = MaterialCardView(ctx, null, com.google.android.material.R.attr.materialCardViewStyle)
        val list = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        card.addView(list)
        parent.addView(card)
        return list
    }

    private fun addRuleRow(parent: ViewGroup, rule: SurfaceRule, divider: Boolean) {
        val ctx = requireContext()
        if (divider) {
            parent.addView(View(ctx).apply {
                setBackgroundColor(ctx.themeColor(R.attr.fxStroke))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).apply { marginStart = ctx.dp(16) }
            })
        }
        val row = ItemGuardSurfaceBinding.inflate(layoutInflater, parent, true)
        row.tvSurfaceTitle.text = if (rule.beta) getString(R.string.guard_beta, rule.title) else rule.title
        row.tvSurfaceDescription.text = rule.description
        bindMode(row, rule)
        row.root.setOnClickListener { it.tick(); chooseMode(rule) { bindMode(row, rule) } }
    }

    private fun bindMode(row: ItemGuardSurfaceBinding, rule: SurfaceRule) {
        val mode = settings.mode(rule)
        row.tvSurfaceMode.text = modeLabel(rule, mode)
        val blocking = mode != GuardMode.OFF
        row.tvSurfaceMode.setBackgroundResource(if (blocking) R.drawable.bg_mode_pill_brand else R.drawable.bg_mode_pill)
        row.tvSurfaceMode.setTextColor(requireContext().themeColor(if (blocking) R.attr.fxAccent100 else R.attr.fxText2))
    }

    private fun modeLabel(rule: SurfaceRule, mode: GuardMode): String = when (mode) {
        GuardMode.BLOCK -> getString(R.string.guard_mode_block)
        GuardMode.ALLOW_FROM_CHATS -> getString(R.string.guard_mode_chats)
        GuardMode.OFF -> getString(R.string.guard_mode_off)
        GuardMode.LIMIT -> {
            val limit = settings.limitMinutes(rule.id)
            val used = settings.usedTodayMs(rule.id, System.currentTimeMillis()) / 60_000
            getString(R.string.guard_mode_limit, (limit - used).coerceAtLeast(0), limit)
        }
    }

    private fun chooseMode(rule: SurfaceRule, onChanged: () -> Unit) {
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
            .setTitle(getString(R.string.guard_mode_dialog_title, rule.appName, rule.title))
            .setSingleChoiceItems(labels, modes.indexOf(settings.mode(rule))) { dialog, which ->
                dialog.dismiss()
                val mode = modes[which]
                if (mode == GuardMode.LIMIT) chooseLimit(rule, onChanged) else {
                    settings.setMode(rule.id, mode)
                    onChanged()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun chooseLimit(rule: SurfaceRule, onChanged: () -> Unit) {
        val options = intArrayOf(5, 10, 15, 20, 30, 45, 60)
        val current = options.indexOf(settings.limitMinutes(rule.id)).coerceAtLeast(0)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.guard_limit_title, rule.title))
            .setSingleChoiceItems(options.map { getString(R.string.guard_limit_option, it) }.toTypedArray(), current) { dialog, which ->
                dialog.dismiss()
                settings.setLimitMinutes(rule.id, options[which])
                settings.setMode(rule.id, GuardMode.LIMIT)
                onChanged()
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
                options.map {
                    if (it == 0) getString(R.string.settings_passes_none)
                    else resources.getQuantityString(R.plurals.settings_passes_option, it, it, settings.passMinutes)
                }.toTypedArray(),
                current,
            ) { dialog, which ->
                dialog.dismiss()
                settings.passesPerDay = options[which]
                renderStats()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
