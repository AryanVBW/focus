package com.aryanvbw.focus.ui.guard

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.ActivityScrollNudgeBinding
import com.aryanvbw.focus.guard.GuardBus
import com.aryanvbw.focus.privacy.ScreenPrivacy
import com.aryanvbw.focus.ui.common.Motion
import com.aryanvbw.focus.ui.common.padForSystemBars
import com.aryanvbw.focus.ui.common.staggerIn
import com.aryanvbw.focus.ui.theme.applyPalette

/**
 * Full-screen pause after a long scrolling session, with a paced breathing guide.
 * "Close" goes to the home screen; "Keep scrolling" snoozes for five more minutes of scrolling.
 */
class ScrollNudgeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityScrollNudgeBinding
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        applyPalette()
        super.onCreate(savedInstanceState)
        ScreenPrivacy.apply(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityScrollNudgeBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars(top = true, bottom = true)

        val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: getString(R.string.nudge_this_app)
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)

        binding.tvNudgeTitle.text = getString(R.string.nudge_title, appName, minutes)
        binding.tvNudgeBody.text = getString(R.string.nudge_body, appName)
        binding.btnNudgeClose.text = getString(R.string.nudge_close, appName)
        binding.btnNudgeClose.setOnClickListener { answer(pkg, keepScrolling = false) }
        binding.btnNudgeContinue.setOnClickListener { answer(pkg, keepScrolling = true) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = answer(pkg, keepScrolling = true)
        })

        // Before the breathing starts: it would otherwise cancel the first "breathe in" label.
        if (savedInstanceState == null) staggerIn(binding.root, startDelay = 120, step = 70)
        binding.logo.hapticsOnImpact = false
        binding.logo.startBreathing { inhale ->
            val label = if (inhale) R.string.nudge_breathe_in else R.string.nudge_breathe_out
            binding.tvBreath.animate().alpha(0f).setDuration(180).withEndAction {
                binding.tvBreath.setText(label)
                binding.tvBreath.animate().alpha(1f).setDuration(320).setInterpolator(Motion.standard).start()
            }.start()
        }
    }

    private fun answer(pkg: String, keepScrolling: Boolean) {
        if (answered) return
        answered = true
        GuardBus.controller?.onNudgeAnswer(pkg, keepScrolling)
        if (!keepScrolling) {
            startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        finish()
    }

    override fun onDestroy() {
        binding.logo.stopBreathing()
        // Leaving any other way counts as "keep scrolling", so the nudge comes back later.
        if (!answered) GuardBus.controller?.onNudgeAnswer(intent.getStringExtra(EXTRA_PACKAGE).orEmpty(), true)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PACKAGE = "package"
        const val EXTRA_APP_NAME = "app_name"
        const val EXTRA_MINUTES = "minutes"
    }
}
