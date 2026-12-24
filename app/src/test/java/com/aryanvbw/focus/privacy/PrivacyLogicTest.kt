package com.aryanvbw.focus.privacy

import com.aryanvbw.focus.guard.GuardSettings
import com.aryanvbw.focus.session.FocusMath
import com.aryanvbw.focus.ui.common.MarkdownLite
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyLogicTest {

    private val today = LocalDate.of(2026, 12, 24)

    @Test
    fun `retention window ends today and has the chosen length`() {
        assertEquals(today.minusDays(29), PrivacyData.firstKeptDay(today, 30))
        assertEquals(today.minusDays(6), PrivacyData.firstKeptDay(today, 7))
        assertEquals(today, PrivacyData.firstKeptDay(today, 1))
    }

    @Test
    fun `a running streak is never cut by retention`() {
        val firstKept = today.minusDays(6)
        // 40-day streak ending today: keep from the streak's first day.
        val streakDays = (0L until 40L).map { today.minusDays(it) }.toSet()
        val start = FocusMath.retentionStart(firstKept, today, 40) { if (it in streakDays) 25 else 0 }
        assertEquals(today.minusDays(39), start)
        // Streak alive from yesterday (nothing yet today).
        val fromYesterday = (1L..10L).map { today.minusDays(it) }.toSet()
        assertEquals(today.minusDays(10), FocusMath.retentionStart(firstKept, today, 10) { if (it in fromYesterday) 25 else 0 })
        // Short or no streak: the window decides.
        assertEquals(firstKept, FocusMath.retentionStart(firstKept, today, 2) { if (it == today || it == today.minusDays(1)) 25 else 0 })
        assertEquals(firstKept, FocusMath.retentionStart(firstKept, today, 0) { 0 })
    }

    @Test
    fun `delete history never touches the apps-to-close list`() {
        val key = GuardSettings.BLOCK_COUNT_KEY
        assertTrue(key.matches("blocked_total"))
        assertTrue(key.matches("blocked_2026-12-24"))
        assertFalse(key.matches("blocked_apps"))
        assertFalse(key.matches("passes_2026-12-24"))
        assertFalse(key.matches("used_2026-12-24_youtube.shorts"))
    }

    @Test
    fun `markdown subset parses the policy blocks`() {
        val blocks = MarkdownLite.parse("# Title\n\nIntro line one\nline two.\n\n## Section\n\n- **Bold** item\n- Second https://example.org/x.\n")
        assertEquals(MarkdownLite.Block.Heading(1, "Title"), blocks[0])
        assertEquals(MarkdownLite.Block.Paragraph("Intro line one line two."), blocks[1])
        assertEquals(MarkdownLite.Block.Heading(2, "Section"), blocks[2])
        assertEquals(MarkdownLite.Block.Bullet("**Bold** item"), blocks[3])
        assertEquals(MarkdownLite.Block.Bullet("Second https://example.org/x."), blocks[4])
        assertEquals(5, blocks.size)
    }

    @Test
    fun `the real policy parses into headings, paragraphs and bullets`() {
        val text = listOf(File("../PRIVACY.md"), File("PRIVACY.md")).first { it.exists() }.readText()
        val blocks = MarkdownLite.parse(text)
        assertTrue(blocks.count { it is MarkdownLite.Block.Heading } >= 9)
        assertTrue(blocks.count { it is MarkdownLite.Block.Bullet } >= 15)
        assertTrue(blocks.none { it is MarkdownLite.Block.Paragraph && it.text.startsWith("- ") })
    }
}
