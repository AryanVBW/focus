package com.aryanvbw.focus.ui.common

import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextPaint
import android.text.method.LinkMovementMethod
import android.text.style.BulletSpan
import android.text.style.ForegroundColorSpan
import android.text.style.MetricAffectingSpan
import android.text.style.URLSpan
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.ViewCompat
import com.aryanvbw.focus.R
import com.aryanvbw.focus.ui.theme.themeColor

/**
 * Renders the small Markdown subset used by PRIVACY.md into native text views: `#`/`##`
 * headings, paragraphs, `- ` bullets, `**bold**`, `` `code` `` and bare https links. Keeping the
 * policy as Markdown means the app and the repository show exactly the same text.
 */
object MarkdownLite {
    private const val LINE_SPACING = 1.25f

    sealed class Block {
        data class Heading(val level: Int, val text: String) : Block()
        data class Paragraph(val text: String) : Block()
        data class Bullet(val text: String) : Block()
    }

    /** Pure parsing, unit-tested. */
    fun parse(markdown: String): List<Block> {
        val blocks = mutableListOf<Block>()
        val paragraph = StringBuilder()
        fun flush() {
            if (paragraph.isNotBlank()) blocks += Block.Paragraph(paragraph.toString().trim())
            paragraph.clear()
        }
        for (raw in markdown.lines()) {
            val line = raw.trimEnd()
            when {
                line.isBlank() -> flush()
                line.startsWith("#") -> {
                    flush()
                    val level = line.takeWhile { it == '#' }.length
                    blocks += Block.Heading(level, line.drop(level).trim())
                }
                line.startsWith("- ") -> {
                    flush()
                    blocks += Block.Bullet(line.drop(2).trim())
                }
                line.startsWith("  ") && blocks.lastOrNull() is Block.Bullet && paragraph.isEmpty() -> {
                    val last = blocks.removeAt(blocks.lastIndex) as Block.Bullet
                    blocks += Block.Bullet(last.text + " " + line.trim())
                }
                else -> paragraph.append(if (paragraph.isEmpty()) "" else " ").append(line.trim())
            }
        }
        flush()
        return blocks
    }

    /** Inline styling: bold, code and links. */
    fun inline(context: Context, text: String): CharSequence {
        val out = SpannableStringBuilder()
        val bold = ResourcesCompat.getFont(context, R.font.inter_semibold)
        val strong = context.themeColor(R.attr.fxText1)
        val link = context.themeColor(R.attr.fxBrandText)
        var i = 0
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end < 0) { out.append(text.substring(i)); break }
                    val start = out.length
                    out.append(text, i + 2, end)
                    bold?.let { out.setSpan(TypefaceSpanCompat(it), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
                    out.setSpan(ForegroundColorSpan(strong), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 2
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end < 0) { out.append(text.substring(i)); break }
                    val start = out.length
                    out.append(text, i + 1, end)
                    out.setSpan(ForegroundColorSpan(strong), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 1
                }
                text.startsWith("https://", i) -> {
                    var end = i
                    while (end < text.length && !text[end].isWhitespace()) end++
                    while (end > i && text[end - 1] in ".,;:)") end--
                    val url = text.substring(i, end)
                    val start = out.length
                    out.append(url)
                    out.setSpan(URLSpan(url), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(ForegroundColorSpan(link), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end
                }
                else -> { out.append(text[i]); i++ }
            }
        }
        return out
    }

    /** Adds one view per block to [into], styled with the Focus type scale. */
    fun render(context: Context, markdown: String, into: LinearLayout, skipTitle: Boolean = true) {
        val dp = context.resources.displayMetrics.density
        parse(markdown).forEachIndexed { index, block ->
            if (skipTitle && index == 0 && block is Block.Heading && block.level == 1) return@forEachIndexed
            val view = TextView(context).apply {
                movementMethod = LinkMovementMethod.getInstance()
                setLinkTextColor(context.themeColor(R.attr.fxBrandText))
            }
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            when (block) {
                is Block.Heading -> {
                    view.setTextAppearance(R.style.TextAppearance_Focus_Subtitle)
                    view.text = inline(context, block.text)
                    ViewCompat.setAccessibilityHeading(view, true)
                    lp.topMargin = (26 * dp).toInt()
                    lp.bottomMargin = (6 * dp).toInt()
                }
                is Block.Paragraph -> {
                    view.setTextAppearance(R.style.TextAppearance_Focus_Body)
                    view.setLineSpacing(0f, LINE_SPACING) // not part of a text appearance
                    view.text = inline(context, block.text)
                    lp.topMargin = (6 * dp).toInt()
                }
                is Block.Bullet -> {
                    view.setTextAppearance(R.style.TextAppearance_Focus_Body)
                    view.setLineSpacing(0f, LINE_SPACING)
                    // BulletSpan indents every line, so wrapped lines hang under the text.
                    val text = SpannableStringBuilder(inline(context, block.text))
                    val gap = (12 * dp).toInt()
                    val color = context.themeColor(R.attr.fxBrandText)
                    val bullet = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) BulletSpan(gap, color, (2.5f * dp).toInt())
                    else BulletSpan(gap, color)
                    text.setSpan(bullet, 0, text.length, Spanned.SPAN_INCLUSIVE_EXCLUSIVE)
                    view.text = text
                    view.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                    lp.topMargin = (8 * dp).toInt()
                    lp.marginStart = (4 * dp).toInt()
                }
            }
            into.addView(view, lp)
        }
    }

    /** Sets a typeface on a span on every API level (TypefaceSpan(Typeface) needs API 28). */
    private class TypefaceSpanCompat(private val typeface: Typeface) : MetricAffectingSpan() {
        override fun updateDrawState(tp: TextPaint) { tp.typeface = typeface }
        override fun updateMeasureState(tp: TextPaint) { tp.typeface = typeface }
    }
}
