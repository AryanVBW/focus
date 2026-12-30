package com.aryanvbw.focus.ui.home

import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.data.BlockStats
import com.aryanvbw.focus.databinding.FragmentHomeBinding
import com.aryanvbw.focus.guard.GuardRules
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.guard.rules.GuardMode
import com.aryanvbw.focus.privacy.PrivacyData
import com.aryanvbw.focus.session.FocusMath
import com.aryanvbw.focus.session.FocusNotifications
import com.aryanvbw.focus.session.FocusState
import com.aryanvbw.focus.ui.common.confirm
import com.aryanvbw.focus.ui.common.countUp
import com.aryanvbw.focus.ui.common.snack
import com.aryanvbw.focus.ui.common.staggerIn
import com.aryanvbw.focus.ui.common.tick
import com.aryanvbw.focus.ui.theme.themeColor
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.transition.MaterialFadeThrough
import java.text.DateFormat
import java.time.LocalTime
import java.util.Date
import kotlinx.coroutines.launch

/** Home: Focus Mode at a glance, today's numbers, and what is being blocked. */
class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private lateinit var focus: FocusState
    private lateinit var guard: GuardSettings
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            renderFocus(animate = true)
            if (focus.isSessionRunning()) ticker.postDelayed(this, 1000)
        }
    }
    private var firstShow = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterTransition = MaterialFadeThrough()
        exitTransition = MaterialFadeThrough()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        focus = FocusState(requireContext())
        guard = GuardSettings(requireContext())

        binding.statBlocked.tvLabel.setText(R.string.home_stat_blocked)
        binding.statFocus.tvLabel.setText(R.string.home_stat_focus)
        binding.statStreak.tvLabel.setText(R.string.home_stat_streak)

        binding.logo.setOnClickListener { toggleFocusMode() }
        binding.btnFocusToggle.setOnClickListener { toggleFocusMode() }
        binding.btnSession.setOnClickListener { openTab(R.id.navigation_timer) }
        binding.btnProtectionOn.setOnClickListener { findNavController().navigate(R.id.navigation_permission_accessibility) }
        binding.cardBlocking.setOnClickListener { openTab(R.id.navigation_block) }
        binding.cardLast.setOnClickListener { openTab(R.id.navigation_progress) }

        binding.logo.heartbeat = true // the bolt beats while Focus Mode is on
        binding.logo.setIdle(true)
        binding.logo.setActive(focus.isActive(), animate = false)
        if (savedInstanceState == null) staggerIn(binding.content)
    }

    override fun onResume() {
        super.onResume()
        focus.finalizeIfEnded()
        renderHeader()
        renderFocus(animate = false)
        renderStats()
        renderBlocking()
        ticker.removeCallbacks(tick)
        ticker.removeCallbacks(recheckHeader)
        if (focus.isSessionRunning()) ticker.post(tick)
        ticker.postDelayed(recheckHeader, 4_500)
        firstShow = false
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch { runCatching { PrivacyData.applyRetention(appContext) } }
    }

    private val recheckHeader = Runnable { if (_binding != null) renderHeader() }

    override fun onPause() {
        ticker.removeCallbacks(tick)
        ticker.removeCallbacks(recheckHeader)
        super.onPause()
    }

    private fun renderHeader() {
        val hour = LocalTime.now().hour
        binding.tvGreeting.setText(
            when {
                hour < 5 -> R.string.home_greeting_night
                hour < 12 -> R.string.home_greeting_morning
                hour < 17 -> R.string.home_greeting_afternoon
                else -> R.string.home_greeting_evening
            }
        )
        binding.tvDate.text = DateUtils.formatDateTime(
            requireContext(), System.currentTimeMillis(),
            DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR,
        )

        val status = Protection.status(requireContext())
        val serviceOn = status == Protection.Status.ON
        binding.cardProtectionOff.visibility = if (serviceOn) View.GONE else View.VISIBLE
        when (status) {
            Protection.Status.STALLED -> {
                binding.tvProtectionTitle.setText(R.string.protection_stalled_title)
                binding.tvProtectionBody.setText(R.string.protection_stalled_body)
                binding.btnProtectionOn.setText(R.string.protection_fix)
            }
            Protection.Status.BLOCKED_BY_ADVANCED_PROTECTION -> {
                binding.tvProtectionTitle.setText(R.string.protection_aapm_title)
                binding.tvProtectionBody.setText(R.string.protection_aapm_short)
                binding.btnProtectionOn.setText(R.string.protection_fix)
            }
            else -> {
                binding.tvProtectionTitle.setText(R.string.home_protection_off_title)
                binding.tvProtectionBody.setText(R.string.home_protection_off_body)
                binding.btnProtectionOn.setText(R.string.guard_turn_on)
            }
        }
        val (label, dot) = when {
            !serviceOn -> R.string.home_chip_off to R.drawable.ic_dot_muted
            !guard.guardEnabled && !focus.isActive() -> R.string.home_chip_paused to R.drawable.ic_dot_muted
            else -> R.string.home_chip_on to R.drawable.ic_dot_brand
        }
        binding.chipStatus.setText(label)
        binding.chipStatus.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, 0, 0, 0)
    }

    private fun renderFocus(animate: Boolean) {
        val b = _binding ?: return
        val now = System.currentTimeMillis()
        val completed = focus.finalizeIfEnded(now)
        if (completed > 0) {
            FocusNotifications.cancelSession(requireContext())
            ticker.removeCallbacks(tick)
        }
        val active = focus.isActive(now)
        val session = focus.isSessionRunning(now)
        if (completed > 0) {
            // The session ran out while Home was open: strike again, then release.
            b.logo.celebrate(rest = !active)
            b.root.confirm()
            snack(getString(R.string.timer_done, completed))
            renderStats()
        } else {
            b.logo.setActive(active, animate = animate)
        }
        b.logo.progress = if (session) 1f - focus.sessionProgress(now) else -1f
        b.tvFocusTitle.setText(if (active) R.string.home_focus_on_title else R.string.home_focus_off_title)
        ViewCompat.setStateDescription(b.logo, getString(if (active) R.string.state_on else R.string.state_off))
        b.tvFocusSubtitle.text = when {
            session -> getString(
                R.string.home_focus_session_left,
                FocusMath.clock(focus.remainingMs(now)),
                DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(focus.sessionEnd)),
            )
            active -> getString(R.string.home_focus_manual)
            else -> getString(R.string.home_focus_off_body)
        }
        b.btnFocusToggle.setText(
            when {
                session -> R.string.home_end_session
                active -> R.string.home_focus_off
                else -> R.string.home_focus_on
            }
        )
        b.btnSession.visibility = if (session) View.GONE else View.VISIBLE
    }

    private fun toggleFocusMode() {
        val ctx = requireContext()
        if (!Protection.isServiceEnabled(ctx)) {
            findNavController().navigate(R.id.navigation_permission_accessibility)
            return
        }
        when {
            focus.isSessionRunning() -> MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.timer_end_title)
                .setMessage(R.string.timer_end_body)
                .setPositiveButton(R.string.timer_end_confirm) { _, _ ->
                    focus.cancelSession()
                    FocusNotifications.cancelSession(ctx)
                    binding.root.tick()
                    renderFocus(animate = true)
                    renderHeader()
                }
                .setNegativeButton(R.string.timer_keep_going, null)
                .show()
            focus.manualOn -> {
                focus.manualOn = false
                binding.root.tick()
                renderFocus(animate = true)
                renderHeader()
            }
            else -> {
                focus.manualOn = true
                binding.root.confirm()
                renderFocus(animate = true)
                renderHeader()
            }
        }
    }

    private fun renderStats() {
        val ctx = requireContext()
        val now = System.currentTimeMillis()
        val today = FocusState.date(now)
        val blocked = guard.blockedToday(now)
        val focusMin = focus.minutesOn(today)
        val streak = focus.streak(now)
        if (firstShow) {
            binding.statBlocked.tvValue.countUp(blocked)
            binding.statFocus.tvValue.countUp(focusMin) { FocusMath.duration(it) }
            binding.statStreak.tvValue.countUp(streak) { resources.getQuantityString(R.plurals.days, it, it) }
        } else {
            binding.statBlocked.tvValue.text = blocked.toString()
            binding.statFocus.tvValue.text = FocusMath.duration(focusMin)
            binding.statStreak.tvValue.text = resources.getQuantityString(R.plurals.days, streak, streak)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val last = runCatching { BlockStats(ctx).latest() }.getOrNull()
            val b = _binding ?: return@launch
            if (last == null) {
                b.tvLastTitle.setText(R.string.home_last_none_title)
                b.tvLastDetail.setText(R.string.home_last_none_body)
            } else {
                b.tvLastTitle.text = getString(
                    R.string.home_last_title, BlockStats.kindLabel(last.contentType), Protection.appLabel(ctx, last.appPackage)
                )
                val ago = System.currentTimeMillis() - last.timestamp.time
                b.tvLastDetail.text = if (ago < DateUtils.MINUTE_IN_MILLIS) getString(R.string.home_last_just_now)
                else DateUtils.getRelativeTimeSpanString(last.timestamp.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
            }
        }
    }

    private fun renderBlocking() {
        val rules = GuardRules.get(requireContext())
        val pm = requireContext().packageManager
        val focusOn = focus.isActive()
        val active = rules.apps
            .filter { Protection.isInstalled(pm, it.packageName) }
            .flatMap { app -> app.surfaces.filter { focusOn || guard.mode(it) != GuardMode.OFF } }
        val group = binding.chipsBlocking
        group.removeAllViews()
        val shown = if (active.isEmpty()) emptyList() else active.take(6)
        shown.forEach { rule ->
            group.addView(Chip(requireContext()).apply {
                text = getString(R.string.home_chip_surface, rule.appName, rule.title)
                isClickable = false
                isCheckable = false
                chipBackgroundColor = ColorStateList.valueOf(requireContext().themeColor(R.attr.fxSurface3))
                setTextColor(requireContext().themeColor(R.attr.fxText1))
                chipStrokeWidth = 0f
                setEnsureMinTouchTargetSize(false)
            })
        }
        if (active.size > shown.size) {
            group.addView(Chip(requireContext()).apply {
                text = getString(R.string.home_more, active.size - shown.size)
                isClickable = false
                chipBackgroundColor = ColorStateList.valueOf(requireContext().themeColor(R.attr.fxBrandContainer))
                setTextColor(requireContext().themeColor(R.attr.fxAccent200))
                chipStrokeWidth = 0f
                setEnsureMinTouchTargetSize(false)
            })
        }
        if (active.isEmpty()) {
            group.addView(Chip(requireContext()).apply {
                setText(R.string.home_blocking_none)
                isClickable = false
                chipBackgroundColor = ColorStateList.valueOf(requireContext().themeColor(R.attr.fxSurface3))
                setTextColor(requireContext().themeColor(R.attr.fxText2))
                chipStrokeWidth = 0f
            })
        }
    }

    private fun openTab(id: Int) {
        requireActivity().findViewById<BottomNavigationView>(R.id.nav_view)?.selectedItemId = id
    }

    override fun onDestroyView() {
        ticker.removeCallbacks(tick)
        super.onDestroyView()
        _binding = null
    }
}
