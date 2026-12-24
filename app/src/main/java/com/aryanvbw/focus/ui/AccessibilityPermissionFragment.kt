package com.aryanvbw.focus.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.FragmentPermissionAccessibilityBinding
import com.aryanvbw.focus.guard.Protection
import com.aryanvbw.focus.session.FocusNotifications
import com.aryanvbw.focus.ui.common.staggerIn

/**
 * The prominent disclosure Google Play requires before sending the user to Accessibility
 * settings. It says what is read, what is done on the user's behalf, and that nothing leaves
 * the phone; it never switches Focus Mode on by itself.
 */
class AccessibilityPermissionFragment : Fragment() {

    private var _binding: FragmentPermissionAccessibilityBinding? = null
    private val binding get() = _binding!!

    private val handler = Handler(Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            if (_binding == null) return
            if (Protection.isServiceEnabled(requireContext())) onEnabled() else handler.postDelayed(this, 1000)
        }
    }
    private var done = false

    // The answer is read again through FocusNotifications.canPost wherever it matters.
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPermissionAccessibilityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.lineReads.ivIcon.setImageResource(R.drawable.ic_eye)
        binding.lineReads.tvText.setText(R.string.perm_reads)
        binding.lineActs.ivIcon.setImageResource(R.drawable.ic_touch)
        binding.lineActs.tvText.setText(R.string.perm_acts)
        binding.linePrivate.ivIcon.setImageResource(R.drawable.ic_lock)
        binding.linePrivate.tvText.setText(R.string.perm_private)

        binding.logo.showOrbit = false
        binding.logo.setActive(false, animate = false)

        binding.buttonGrantAccess.setOnClickListener {
            if (done) {
                findNavController().navigateUp()
                return@setOnClickListener
            }
            runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                .onFailure { Toast.makeText(requireContext(), R.string.perm_open_failed, Toast.LENGTH_LONG).show() }
        }
        binding.buttonNotNow.setOnClickListener { findNavController().navigateUp() }
        binding.buttonAppInfo.setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${requireContext().packageName}")))
            }
        }
        if (savedInstanceState == null) staggerIn(binding.content)
    }

    // Checks again every second while visible, so the screen also reacts when the service is
    // switched on some other way (a shortcut, split screen) and not only on return from Settings.
    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(poll)
        poll.run()
    }

    override fun onPause() {
        handler.removeCallbacks(poll)
        super.onPause()
    }

    private fun onEnabled() {
        val b = _binding ?: return
        if (done) return
        done = true
        handler.removeCallbacks(poll)
        b.logo.setActive(true)
        b.textTitle.setText(R.string.perm_done_title)
        b.textDescription.setText(R.string.perm_done_body)
        b.buttonGrantAccess.setText(R.string.perm_continue)
        b.textSteps.visibility = View.GONE
        b.buttonNotNow.visibility = View.GONE
        b.cardRestricted.visibility = View.GONE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !FocusNotifications.canPost(requireContext())) {
            handler.postDelayed({ if (_binding != null) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) }, 900)
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacks(poll)
        super.onDestroyView()
        _binding = null
    }
}
