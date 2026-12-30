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
 * settings: what is read, what is done on the user's behalf, that nothing leaves the phone, and
 * a link to the full privacy policy. Consent is the explicit "Agree and open settings" tap; it
 * never switches Focus Mode on by itself.
 *
 * The same screen explains the two cases where the service is on in settings but can't block:
 * Android stopped it, or (Android 17+) Advanced Protection allows only accessibility tools.
 */
class AccessibilityPermissionFragment : Fragment() {

    private var _binding: FragmentPermissionAccessibilityBinding? = null
    private val binding get() = _binding!!

    private val handler = Handler(Looper.getMainLooper())
    private val poll = object : Runnable {
        override fun run() {
            if (_binding == null) return
            render(Protection.status(requireContext()))
            if (shown != Protection.Status.ON) handler.postDelayed(this, 1000)
        }
    }
    private var shown: Protection.Status? = null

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
            when (shown) {
                Protection.Status.ON -> findNavController().navigateUp()
                Protection.Status.BLOCKED_BY_ADVANCED_PROTECTION -> open(Settings.ACTION_SECURITY_SETTINGS)
                else -> open(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
        }
        binding.buttonNotNow.setOnClickListener { findNavController().navigateUp() }
        binding.buttonPolicy.setOnClickListener { findNavController().navigate(R.id.navigation_privacy_policy) }
        binding.buttonAppInfo.setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${requireContext().packageName}")))
            }
        }
        if (savedInstanceState == null) staggerIn(binding.content)
    }

    private fun installedFromPlay(): Boolean = runCatching {
        val context = requireContext()
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }
        installer == "com.android.vending"
    }.getOrDefault(false)

    private fun open(action: String) {
        runCatching { startActivity(Intent(action)) }
            .onFailure { Toast.makeText(requireContext(), R.string.perm_open_failed, Toast.LENGTH_LONG).show() }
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

    private fun render(status: Protection.Status) {
        val b = _binding ?: return
        if (status == shown) return
        val wasShown = shown
        shown = status
        when (status) {
            Protection.Status.ON -> {
                b.logo.setActive(true, animate = wasShown != null)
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
            Protection.Status.OFF -> {
                b.logo.setActive(false, animate = wasShown != null)
                b.textTitle.setText(R.string.perm_title)
                b.textDescription.setText(R.string.perm_body)
                b.buttonGrantAccess.setText(R.string.action_agree_open_settings)
                b.textSteps.setText(R.string.perm_steps)
                b.textSteps.visibility = View.VISIBLE
                b.buttonNotNow.visibility = View.VISIBLE
                // Android only restricts the setting for apps installed outside a store.
                b.cardRestricted.visibility = if (installedFromPlay()) View.GONE else View.VISIBLE
            }
            Protection.Status.STALLED -> {
                b.logo.setActive(false, animate = wasShown != null)
                b.textTitle.setText(R.string.protection_stalled_title)
                b.textDescription.setText(R.string.protection_stalled_body)
                b.buttonGrantAccess.setText(R.string.lock_open_settings)
                b.textSteps.setText(R.string.perm_steps)
                b.textSteps.visibility = View.VISIBLE
                b.buttonNotNow.visibility = View.VISIBLE
                b.cardRestricted.visibility = View.GONE
            }
            Protection.Status.BLOCKED_BY_ADVANCED_PROTECTION -> {
                b.logo.setActive(false, animate = wasShown != null)
                b.textTitle.setText(R.string.protection_aapm_title)
                b.textDescription.setText(R.string.protection_aapm_body)
                b.buttonGrantAccess.setText(R.string.protection_aapm_open)
                b.textSteps.setText(R.string.protection_aapm_steps)
                b.textSteps.visibility = View.VISIBLE
                b.buttonNotNow.visibility = View.VISIBLE
                b.cardRestricted.visibility = View.GONE
            }
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacks(poll)
        super.onDestroyView()
        _binding = null
    }
}
