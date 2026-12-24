package com.aryanvbw.focus.ui.timer

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.FragmentTimerBinding
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.session.FocusMath
import com.aryanvbw.focus.session.FocusNotifications
import com.aryanvbw.focus.session.FocusState
import com.aryanvbw.focus.ui.common.confirm
import com.aryanvbw.focus.ui.common.snack
import com.aryanvbw.focus.ui.common.tick
import com.aryanvbw.focus.util.AppSettings
import com.google.android.material.chip.Chip
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.transition.MaterialFadeThrough
import java.text.DateFormat
import java.util.Date

/**
 * A focus session: Focus Mode on until the timer ends. The mark's ring shows the time left,
 * the arrow strikes when it starts, and the system notification counts down in the shade.
 */
class TimerFragment : Fragment() {

    private var _binding: FragmentTimerBinding? = null
    private val binding get() = _binding!!

    private lateinit var focus: FocusState
    private lateinit var app: AppSettings
    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            render(animate = true)
            if (_binding != null && focus.isSessionRunning()) handler.postDelayed(this, 250)
        }
    }
    private var wasRunning = false
    private var pendingStart = 0

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (pendingStart > 0) begin(pendingStart)
        pendingStart = 0
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterTransition = MaterialFadeThrough()
        exitTransition = MaterialFadeThrough()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTimerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        focus = FocusState(requireContext())
        app = AppSettings(requireContext())

        binding.ruleSurfaces.ivIcon.setImageResource(R.drawable.ic_block)
        binding.ruleSurfaces.tvText.setText(R.string.timer_rule_surfaces)
        binding.ruleApps.ivIcon.setImageResource(R.drawable.ic_apps)
        binding.ruleApps.root.setOnClickListener { findNavController().navigate(R.id.navigation_blocked_apps) }
        binding.rulePasses.ivIcon.setImageResource(R.drawable.ic_ticket)
        binding.rulePasses.tvText.setText(R.string.timer_rule_passes)

        buildLengthChips()
        binding.btnStart.setOnClickListener { onPrimary() }

        binding.logo.showOrbit = false
        wasRunning = focus.isSessionRunning()
        binding.logo.setActive(wasRunning, animate = false)
        binding.logo.setIdle(wasRunning)
    }

    override fun onResume() {
        super.onResume()
        val apps = GuardSettings(requireContext()).blockedApps.size
        binding.ruleApps.tvText.text = if (apps == 0) getString(R.string.timer_rule_apps_none)
        else resources.getQuantityString(R.plurals.timer_rule_apps, apps, apps)
        render(animate = false)
        handler.removeCallbacks(ticker)
        if (focus.isSessionRunning()) handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun buildLengthChips() {
        val selected = app.getTimerLength()
        LENGTHS.forEach { minutes ->
            val chip = layoutInflater.inflate(R.layout.item_length_chip, binding.chipsLength, false) as Chip
            chip.id = View.generateViewId()
            chip.text = getString(R.string.minutes_short, minutes)
            chip.tag = minutes
            chip.isChecked = minutes == selected
            chip.setOnCheckedChangeListener { v, checked ->
                if (checked) {
                    v.tick()
                    app.setTimerLength(minutes)
                    render(animate = false)
                }
            }
            binding.chipsLength.addView(chip)
        }
        if (LENGTHS.none { it == selected }) (binding.chipsLength.getChildAt(1) as Chip).isChecked = true
    }

    private fun selectedMinutes(): Int =
        (binding.chipsLength.findViewById<Chip>(binding.chipsLength.checkedChipId)?.tag as? Int) ?: app.getTimerLength()

    private fun onPrimary() {
        val ctx = requireContext()
        if (focus.isSessionRunning()) {
            MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.timer_end_title)
                .setMessage(R.string.timer_end_body)
                .setPositiveButton(R.string.timer_end_confirm) { _, _ ->
                    focus.cancelSession()
                    FocusNotifications.cancelSession(ctx)
                    binding.root.tick()
                    render(animate = true)
                }
                .setNegativeButton(R.string.timer_keep_going, null)
                .show()
            return
        }
        if (!Protection.isServiceEnabled(ctx)) {
            findNavController().navigate(R.id.navigation_permission_accessibility)
            return
        }
        val minutes = selectedMinutes()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !FocusNotifications.canPost(ctx)) {
            pendingStart = minutes
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        begin(minutes)
    }

    private fun begin(minutes: Int) {
        val ctx = context ?: return
        focus.startSession(minutes)
        FocusNotifications.showSession(ctx, focus.sessionEnd, minutes)
        binding.root.confirm()
        render(animate = true)
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    private fun render(animate: Boolean) {
        val b = _binding ?: return
        val now = System.currentTimeMillis()
        val completed = focus.finalizeIfEnded(now)
        val running = focus.isSessionRunning(now)

        if (completed > 0) {
            celebrate(completed)
        } else if (running != wasRunning) {
            b.logo.setActive(running, animate = animate)
            b.logo.setIdle(running)
        }
        wasRunning = running

        if (running) {
            b.tvTitle.setText(R.string.timer_title_running)
            b.tvTime.text = FocusMath.clock(focus.remainingMs(now))
            b.tvCaption.text = getString(
                R.string.timer_caption_running, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(focus.sessionEnd))
            )
            b.logo.progress = 1f - focus.sessionProgress(now)
            b.btnStart.setText(R.string.timer_end_early)
            b.btnStart.setIconResource(R.drawable.ic_stop)
            b.btnStart.backgroundTintList = android.content.res.ColorStateList.valueOf(requireContext().getColor(R.color.surface_3))
            b.btnStart.setTextColor(requireContext().getColor(R.color.text_1))
            b.btnStart.iconTint = android.content.res.ColorStateList.valueOf(requireContext().getColor(R.color.text_1))
            b.chipsLength.visibility = View.GONE
        } else {
            val minutes = selectedMinutes()
            b.tvTitle.setText(R.string.timer_title_idle)
            b.tvTime.text = FocusMath.clock(minutes * 60_000L)
            b.tvCaption.setText(R.string.timer_caption_idle)
            b.logo.progress = -1f
            b.btnStart.setText(R.string.timer_start)
            b.btnStart.setIconResource(R.drawable.ic_play)
            b.btnStart.backgroundTintList = requireContext().getColorStateList(R.color.selector_button_brand)
            b.btnStart.setTextColor(requireContext().getColor(R.color.on_brand))
            b.btnStart.iconTint = android.content.res.ColorStateList.valueOf(requireContext().getColor(R.color.on_brand))
            b.chipsLength.visibility = View.VISIBLE
        }
        val today = FocusState.date(now)
        val sessions = focus.sessionsOn(today)
        b.tvToday.text = if (sessions == 0) getString(R.string.timer_today_none)
        else resources.getQuantityString(R.plurals.timer_today, sessions, sessions, FocusMath.duration(focus.minutesOn(today)))
    }

    /** The session ran to its end: strike again, then release, and say how long it was. */
    private fun celebrate(minutes: Int) {
        val b = _binding ?: return
        FocusNotifications.cancelSession(requireContext())
        b.logo.celebrate(rest = true)
        b.root.confirm()
        snack(getString(R.string.timer_done, minutes))
    }

    override fun onDestroyView() {
        handler.removeCallbacks(ticker)
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private val LENGTHS = intArrayOf(15, 25, 45, 60, 90)
    }
}
