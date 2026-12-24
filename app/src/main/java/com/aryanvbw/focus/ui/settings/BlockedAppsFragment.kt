package com.aryanvbw.focus.ui.settings

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.FragmentBlockedAppsBinding
import com.aryanvbw.focus.databinding.ItemBlockedAppBinding
import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.ui.common.greyscale
import com.aryanvbw.focus.ui.common.tick
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pick the apps Focus closes as a whole (during Focus Mode, or always). */
class BlockedAppsFragment : Fragment() {

    private var _binding: FragmentBlockedAppsBinding? = null
    private val binding get() = _binding!!

    private lateinit var guard: GuardSettings
    private var all: List<AppRow> = emptyList()
    private val adapter = AppsAdapter { row -> toggle(row) }

    data class AppRow(val pkg: String, val name: String, val icon: Drawable, val blocked: Boolean)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentBlockedAppsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        guard = GuardSettings(requireContext())
        binding.tvSubtitle.setText(if (guard.blockAppsOnlyInFocus) R.string.apps_subtitle_focus else R.string.apps_subtitle_always)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.list.layoutManager = LinearLayoutManager(requireContext())
        binding.list.adapter = adapter
        binding.etSearch.doAfterTextChanged { filter() }
        load()
    }

    private fun load() {
        val ctx = requireContext().applicationContext
        val own = ctx.packageName
        viewLifecycleOwner.lifecycleScope.launch {
            val rows = withContext(Dispatchers.IO) {
                val pm = ctx.packageManager
                val blocked = guard.blockedApps
                pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                    .map { it.activityInfo.applicationInfo }
                    .distinctBy { it.packageName }
                    .filter { it.packageName != own }
                    .map { info ->
                        AppRow(info.packageName, pm.getApplicationLabel(info).toString(), pm.getApplicationIcon(info).greyscale(), info.packageName in blocked)
                    }
                    .sortedWith(compareByDescending<AppRow> { it.blocked }.thenBy { it.name.lowercase() })
            }
            if (_binding == null) return@launch
            all = rows
            binding.loading.visibility = View.GONE
            filter()
        }
    }

    private fun filter() {
        val q = binding.etSearch.text?.toString()?.trim().orEmpty()
        val shown = if (q.isEmpty()) all else all.filter { it.name.contains(q, ignoreCase = true) }
        adapter.submitList(shown)
        binding.tvEmpty.visibility = if (shown.isEmpty() && binding.loading.visibility != View.VISIBLE) View.VISIBLE else View.GONE
    }

    private fun toggle(row: AppRow) {
        val next = !row.blocked
        guard.setAppBlocked(row.pkg, next)
        all = all.map { if (it.pkg == row.pkg) it.copy(blocked = next) else it }
        filter()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private class AppsAdapter(private val onToggle: (AppRow) -> Unit) :
        ListAdapter<AppRow, AppsAdapter.Holder>(object : DiffUtil.ItemCallback<AppRow>() {
            override fun areItemsTheSame(a: AppRow, b: AppRow) = a.pkg == b.pkg
            override fun areContentsTheSame(a: AppRow, b: AppRow) = a.blocked == b.blocked && a.name == b.name
        }) {

        class Holder(val b: ItemBlockedAppBinding) : RecyclerView.ViewHolder(b.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemBlockedAppBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val row = getItem(position)
            holder.b.tvName.text = row.name
            holder.b.ivIcon.setImageDrawable(row.icon)
            holder.b.sw.isChecked = row.blocked
            holder.b.root.setOnClickListener {
                it.tick()
                onToggle(row)
            }
        }
    }
}
