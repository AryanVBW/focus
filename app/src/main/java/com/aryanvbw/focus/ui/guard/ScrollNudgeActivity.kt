package com.aryanvbw.focus.ui.guard

import android.content.Intent
import android.os.Bundle
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.aryanvbw.focus.databinding.ActivityScrollNudgeBinding
import com.aryanvbw.focus.guard.GuardBus

/**
 * Full-screen pause shown after a long scrolling session. "Close" sends the user to the home
 * screen; "Keep scrolling" snoozes the nudge for five more minutes of scrolling.
 */
class ScrollNudgeActivity : AppCompatActivity() {

    private lateinit var binding: ActivityScrollNudgeBinding
    private var answered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityScrollNudgeBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val appName = intent.getStringExtra(EXTRA_APP_NAME) ?: "this app"
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 0)

        binding.tvNudgeTitle.text = "You've been scrolling $appName for $minutes min"
        binding.tvNudgeBody.text =
            "Take one slow breath. Did you open $appName for something specific? If you found it, this is a good place to stop."
        binding.btnNudgeClose.text = "Close $appName"

        binding.btnNudgeClose.setOnClickListener { answer(pkg, keepScrolling = false) }
        binding.btnNudgeContinue.setOnClickListener { answer(pkg, keepScrolling = true) }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = answer(pkg, keepScrolling = true)
        })
    }

    private fun answer(pkg: String, keepScrolling: Boolean) {
        if (answered) return
        answered = true
        GuardBus.controller?.onNudgeAnswer(pkg, keepScrolling)
        if (!keepScrolling) {
            startActivity(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        finish()
    }

    override fun onDestroy() {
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
