package com.aryanvbw.focus.ui.onboarding

import android.animation.ValueAnimator
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.aryanvbw.focus.R
import com.aryanvbw.focus.databinding.ActivityOnboardingBinding
import com.aryanvbw.focus.databinding.ItemOnboardingPageBinding
import com.aryanvbw.focus.privacy.ScreenPrivacy
import com.aryanvbw.focus.ui.MainActivity
import com.aryanvbw.focus.ui.common.Motion
import com.aryanvbw.focus.ui.common.dp
import com.aryanvbw.focus.ui.common.padForSystemBars
import com.aryanvbw.focus.ui.common.tick
import com.aryanvbw.focus.ui.components.FocusLogoView
import com.aryanvbw.focus.ui.theme.applyPalette
import com.aryanvbw.focus.util.AppSettings

/** Three short pages, each with its own moving illustration, then the protection set-up. */
class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding
    private val pages = listOf(Page.WELCOME, Page.FEEDS, Page.FOCUS_MODE)
    private val dots = mutableListOf<View>()

    private enum class Page(val eyebrow: Int, val title: Int, val body: Int) {
        WELCOME(R.string.onb1_eyebrow, R.string.onb1_title, R.string.onb1_body),
        FEEDS(R.string.onb2_eyebrow, R.string.onb2_title, R.string.onb2_body),
        FOCUS_MODE(R.string.onb3_eyebrow, R.string.onb3_title, R.string.onb3_body),
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        applyPalette()
        super.onCreate(savedInstanceState)
        ScreenPrivacy.apply(this)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.padForSystemBars(top = true, bottom = true)

        binding.viewPager.adapter = PagesAdapter()
        binding.viewPager.offscreenPageLimit = 1
        // Depth transition: the page leaving slides away; the page arriving rises out of the
        // background (slower, fading and scaling in), so neighbours never peek at rest.
        binding.viewPager.setPageTransformer { page, position ->
            when {
                position <= -1f || position >= 1f -> page.alpha = 0f
                position <= 0f -> {
                    page.alpha = 1f
                    page.translationX = 0f
                    page.scaleX = 1f
                    page.scaleY = 1f
                }
                else -> {
                    page.alpha = 1f - position
                    page.translationX = page.width * -position
                    val s = 0.88f + 0.12f * (1f - position)
                    page.scaleX = s
                    page.scaleY = s
                }
            }
        }
        buildDots()
        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = onPage(position)
        })

        binding.btnNext.setOnClickListener {
            it.tick()
            val p = binding.viewPager.currentItem
            if (p < pages.lastIndex) binding.viewPager.currentItem = p + 1 else finishOnboarding()
        }
        binding.btnSkip.setOnClickListener { finishOnboarding() }
        onPage(0)
    }

    private fun buildDots() {
        repeat(pages.size) {
            val dot = View(this).apply {
                background = ContextCompat.getDrawable(this@OnboardingActivity, R.drawable.bg_mode_pill)
                layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginStart = dp(4); marginEnd = dp(4) }
            }
            dots += dot
            binding.indicator.addView(dot)
        }
    }

    private fun onPage(position: Int) {
        dots.forEachIndexed { i, dot ->
            val active = i == position
            val target = dp(if (active) 26 else 8)
            val start = dot.layoutParams.width
            ValueAnimator.ofInt(start, target).apply {
                duration = 280
                interpolator = Motion.standard
                addUpdateListener { a ->
                    dot.layoutParams = dot.layoutParams.apply { width = a.animatedValue as Int }
                }
                start()
            }
            dot.background = ContextCompat.getDrawable(this, if (active) R.drawable.bg_dot_active else R.drawable.bg_mode_pill)
        }
        val last = position == pages.lastIndex
        binding.btnNext.setText(if (last) R.string.onboarding_set_up else R.string.onboarding_next)
        binding.btnSkip.animate().alpha(if (last) 0f else 1f).setDuration(200).start()
        binding.btnSkip.isEnabled = !last
    }

    private fun finishOnboarding() {
        AppSettings(this).apply {
            setOnboardingCompleted(true)
            setFirstTimeUser(false)
        }
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_SETUP, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        @Suppress("DEPRECATION")
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
        finish()
    }

    // ------------------------------------------------------------------ pages

    private inner class PagesAdapter : RecyclerView.Adapter<PageHolder>() {
        override fun getItemCount() = pages.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            PageHolder(ItemOnboardingPageBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        override fun onBindViewHolder(holder: PageHolder, position: Int) = holder.bind(pages[position])
        override fun onViewAttachedToWindow(holder: PageHolder) = holder.play()
    }

    private inner class PageHolder(val b: ItemOnboardingPageBinding) : RecyclerView.ViewHolder(b.root) {
        private var page: Page? = null
        private var logo: FocusLogoView? = null
        private val chips = mutableListOf<TextView>()

        fun bind(p: Page) {
            page = p
            b.tvEyebrow.setText(p.eyebrow)
            b.tvTitle.setText(p.title)
            b.tvBody.setText(p.body)
            b.art.removeAllViews()
            chips.clear()
            when (p) {
                Page.WELCOME, Page.FOCUS_MODE -> {
                    // The Focus Mode page shows the switched-on mark, with room for its waves.
                    val electricPage = p == Page.FOCUS_MODE
                    logo = FocusLogoView(this@OnboardingActivity).apply {
                        hapticsOnImpact = false
                        electric = electricPage
                        val size = if (electricPage) dp(300) else dp(200)
                        layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
                        if (electricPage) setPadding(dp(50), dp(50), dp(50), dp(50))
                    }
                    b.art.addView(logo)
                }
                Page.FEEDS -> b.art.addView(feedChips())
            }
        }

        private fun feedChips(): View {
            val column = LinearLayout(this@OnboardingActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
            }
            resources.getStringArray(R.array.onb2_surfaces).forEach { label ->
                val chip = LayoutInflater.from(this@OnboardingActivity).inflate(R.layout.item_onboarding_chip, column, false) as TextView
                chip.text = label
                chips += chip
                column.addView(chip)
            }
            return column
        }

        fun play() {
            when (page) {
                Page.WELCOME -> logo?.apply { setIdle(true); playIntro() }
                Page.FOCUS_MODE -> logo?.apply {
                    setActive(true, animate = false)
                    setIdle(true)
                }
                Page.FEEDS -> chips.forEachIndexed { i, chip ->
                    chip.alpha = 0f
                    chip.translationX = dp(40).toFloat()
                    chip.isSelected = false
                    chip.animate().alpha(1f).translationX(0f).setStartDelay(80L + i * 90).setDuration(420)
                        .setInterpolator(Motion.enter)
                        .withEndAction { chip.postDelayed({ chip.isSelected = true }, 260L + i * 70) }
                        .start()
                }
                null -> Unit
            }
        }
    }
}
