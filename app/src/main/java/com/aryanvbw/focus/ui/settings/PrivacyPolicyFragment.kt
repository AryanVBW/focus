package com.aryanvbw.focus.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.FragmentPrivacyPolicyBinding
import com.aryanvbw.focus.ui.common.MarkdownLite

/**
 * The full privacy policy, read from assets/privacy_policy.md (the same text as PRIVACY.md in
 * the repository, enforced by a unit test). Works offline, as Focus has no internet access.
 */
class PrivacyPolicyFragment : Fragment() {

    private var _binding: FragmentPrivacyPolicyBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPrivacyPolicyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        ViewCompat.setAccessibilityHeading(binding.tvTitle, true)
        val ctx = requireContext()
        val markdown = runCatching { ctx.assets.open(ASSET).bufferedReader().use { it.readText() } }.getOrNull()
        if (markdown == null) {
            binding.policy.addView(TextView(ctx).apply {
                setTextAppearance(R.style.TextAppearance_Focus_Body)
                setText(R.string.policy_load_failed)
            })
        } else {
            MarkdownLite.render(ctx, markdown, binding.policy)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ASSET = "privacy_policy.md"
    }
}
