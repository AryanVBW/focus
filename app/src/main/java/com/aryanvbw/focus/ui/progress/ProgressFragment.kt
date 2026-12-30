package com.aryanvbw.focus.ui.progress

import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.aryanvbw.focus.R
import com.aryanvbw.focus.data.BlockStats
import com.aryanvbw.focus.databinding.FragmentProgressBinding
import com.aryanvbw.focus.databinding.ItemMeterBinding
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.session.FocusMath
import com.aryanvbw.focus.session.FocusState
import com.aryanvbw.focus.ui.common.Motion
import com.aryanvbw.focus.ui.common.countUp
import com.aryanvbw.focus.ui.common.tick
import com.aryanvbw.focus.ui.theme.themeColor
import com.google.android.material.transition.MaterialFadeThrough
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The last seven days: what Focus blocked, focus minutes, the streak, and where blocks came from. */
class ProgressFragment : Fragment() {

    private var _binding: FragmentProgressBinding? = null
    private val binding get() = _binding!!

    private data class Week(
        val labels: List<String>,
        val blocks: List<Int>,
        val focusMinutes: List<Int>,
        val kinds: List<Pair<String, Int>>,
        val apps: List<Pair<String, Int>>,
        val streak: Int,
    )

    private var week: Week? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enterTransition = MaterialFadeThrough()
        exitTransition = MaterialFadeThrough()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentProgressBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.logoStreak.showOrbit = false
        binding.logoStreak.hapticsOnImpact = false
        binding.toggle.addOnButtonCheckedListener { group, _, isChecked ->
            if (isChecked) {
                group.tick()
                renderChart(animate = true)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        val ctx = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val data = withContext(Dispatchers.IO) {
                val focus = FocusState(ctx)
                focus.finalizeIfEnded()
                val today = FocusState.date(System.currentTimeMillis())
                val days = FocusMath.lastDays(today)
                val stats = BlockStats(ctx)
                Week(
                    labels = days.map { if (it == today) "Today" else it.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) },
                    blocks = runCatching { stats.perDay(days) }.getOrDefault(days.map { 0 }),
                    focusMinutes = days.map { focus.minutesOn(it) },
                    kinds = runCatching { stats.byKind(days.first(), today) }.getOrDefault(emptyList())
                        .map { BlockStats.kindLabel(it.contentType) to it.count },
                    apps = runCatching { stats.byApp(days.first(), today) }.getOrDefault(emptyList())
                        .map { Protection.appLabel(ctx, it.appPackage) to it.count },
                    streak = focus.streak(),
                )
            }
            if (_binding == null) return@launch
            val first = week == null
            week = data
            renderChart(animate = first)
            renderStreak(data.streak)
            renderMeters(binding.listKinds, data.kinds, getString(R.string.progress_empty_kinds))
            renderMeters(binding.listApps, data.apps.take(6), getString(R.string.progress_empty_apps))
        }
    }

    private fun renderChart(animate: Boolean) {
        val w = week ?: return
        val focusTab = binding.toggle.checkedButtonId == R.id.btn_focus
        if (focusTab) {
            val total = w.focusMinutes.sum()
            binding.tvTotal.text = FocusMath.duration(total)
            binding.tvTotalCaption.setText(R.string.progress_focus_caption)
            binding.chart.setData(
                w.focusMinutes.map { it.toFloat() }, w.labels, w.focusMinutes.map { if (it > 0) FocusMath.duration(it) else "" }, animate,
            )
        } else {
            val total = w.blocks.sum()
            if (animate) binding.tvTotal.countUp(total) else binding.tvTotal.text = total.toString()
            binding.tvTotalCaption.setText(R.string.progress_blocks_caption)
            binding.chart.setData(w.blocks.map { it.toFloat() }, w.labels, w.blocks.map { if (it > 0) it.toString() else "" }, animate)
        }
    }

    private fun renderStreak(streak: Int) {
        binding.tvStreak.text = if (streak == 0) getString(R.string.progress_streak_none)
        else resources.getQuantityString(R.plurals.progress_streak, streak, streak)
        binding.tvStreakHint.setText(if (streak == 0) R.string.progress_streak_hint_start else R.string.progress_streak_hint)
        binding.logoStreak.setActive(streak > 0, animate = false)
    }

    private fun renderMeters(list: LinearLayout, rows: List<Pair<String, Int>>, empty: String) {
        list.removeAllViews()
        if (rows.isEmpty()) {
            val row = ItemMeterBinding.inflate(layoutInflater, list, true)
            row.tvName.text = empty
            row.tvName.setTextColor(requireContext().themeColor(R.attr.fxText2))
            row.tvCount.text = ""
            row.bar.visibility = View.GONE
            return
        }
        val max = rows.maxOf { it.second }.coerceAtLeast(1)
        rows.forEachIndexed { i, (name, count) ->
            val row = ItemMeterBinding.inflate(layoutInflater, list, true)
            row.tvName.text = name
            row.tvCount.text = count.toString()
            ObjectAnimator.ofInt(row.bar, "progress", 0, (1000L * count / max).toInt()).apply {
                startDelay = 80L * i
                duration = 640
                interpolator = Motion.enter
                start()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
