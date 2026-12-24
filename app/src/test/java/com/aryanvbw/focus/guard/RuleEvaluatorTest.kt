package com.aryanvbw.focus.guard

import com.aryanvbw.focus.guard.engine.EvalScope
import com.aryanvbw.focus.guard.engine.RuleEvaluator
import com.aryanvbw.focus.guard.rules.ExitAction
import com.aryanvbw.focus.guard.rules.Matcher
import com.aryanvbw.focus.guard.tree.Bounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleEvaluatorTest {

    private val rules = RuleParserTest.bundledRules()

    /** Mirrors GuardController: first matching surface for the foreground app, ignoring user modes. */
    private fun detect(tree: FakeUiTree, windowClass: String? = null): String? {
        val pkg = tree.packageName!!
        val browser = rules.browsersByPackage[pkg]
        val url = browser?.let { RuleEvaluator.readUrl(it.urlBar, EvalScope(tree)) }
        val scope = EvalScope(tree, windowClass, url)
        val candidates = rules.appsByPackage[pkg]?.surfaces ?: if (browser != null) rules.webRules else emptyList()
        return candidates.firstOrNull { RuleEvaluator.matches(it.detect, scope) }?.id
    }

    // ---------------------------------------------------------------- YouTube (real dumps)

    @Test
    fun `youtube shorts tab from a real device dump is detected`() {
        assertEquals("youtube.shorts", detect(FakeUiTree.fixture("youtube_shorts_tab.xml")))
    }

    @Test
    fun `youtube home and the screen after back are left alone`() {
        assertNull(detect(FakeUiTree.fixture("youtube_home.xml")))
        assertNull(detect(FakeUiTree.fixture("youtube_after_back.xml")))
    }

    @Test
    fun `on the shorts tab focus taps home first`() {
        val tree = FakeUiTree.fixture("youtube_shorts_tab.xml")
        val rule = rules.rule("youtube.shorts")!!
        val scope = EvalScope(tree)
        val first = rule.exit.first()
        assertEquals(ExitAction.CLICK, first.action)
        assertTrue("Shorts tab should count as selected", RuleEvaluator.matches(first.condition!!, scope))
        assertTrue(RuleEvaluator.click(first.target!!, scope))
        val home = tree.nodes().first { it.contentDescription == "Home" && it.isClickable }
        assertEquals(1, home.clicks)
    }

    @Test
    fun `shorts opened from a link has no selected tab so focus presses back`() {
        val player = screen(
            "com.google.android.youtube",
            n(id = "com.google.android.youtube:id/reel_watch_fragment_root", bounds = Bounds(0, 128, 1080, 2400)),
        )
        val rule = rules.rule("youtube.shorts")!!
        val scope = EvalScope(player)
        assertTrue(RuleEvaluator.matches(rule.detect, scope))
        assertFalse(RuleEvaluator.matches(rule.exit.first().condition!!, scope))
        assertEquals(ExitAction.BACK, rule.exit[1].action)
    }

    // ---------------------------------------------------------------- Instagram

    private val ig = "com.instagram.android"
    private fun igTabs(selected: String) = n(
        id = "$ig:id/tab_bar", bounds = Bounds(0, 2250, 1080, 2400),
        children = listOf(
            tab("$ig:id/feed_tab", "Home", 0, selected == "feed"),
            tab("$ig:id/search_tab", "Search and explore", 1, selected == "search"),
            tab("$ig:id/clips_tab", "Reels", 2, selected == "clips"),
            tab("$ig:id/direct_tab", "Messages", 3, selected == "direct"),
            tab("$ig:id/profile_tab", "Profile", 4, selected == "profile"),
        ),
    )

    @Test
    fun `instagram reels tab is detected and exits through the home tab`() {
        val tree = screen(ig, n(id = "$ig:id/clips_viewer_view_pager", bounds = Bounds(0, 0, 1080, 2250)), igTabs("clips"))
        assertEquals("instagram.reels", detect(tree))
        val rule = rules.rule("instagram.reels")!!
        val scope = EvalScope(tree)
        assertTrue(RuleEvaluator.matches(rule.exit.first().condition!!, scope))
        assertTrue(RuleEvaluator.click(rule.exit.first().target!!, scope))
        assertEquals(1, tree.nodes().first { it.viewId == "$ig:id/feed_tab" }.clicks)
    }

    @Test
    fun `instagram home feed with the reels tab visible is not blocked`() {
        val tree = screen(
            ig,
            n(id = "$ig:id/refreshable_container", bounds = Bounds(0, 200, 1080, 2250)),
            n(id = "$ig:id/reels_tray_container", bounds = Bounds(0, 200, 1080, 420)),
            igTabs("feed"),
        )
        assertNull(detect(tree))
    }

    @Test
    fun `a small or hidden reels pager does not count`() {
        val small = screen(ig, n(id = "$ig:id/clips_viewer_view_pager", bounds = Bounds(0, 400, 1080, 1200)), igTabs("feed"))
        assertNull(detect(small))
        val hidden = screen(ig, n(id = "$ig:id/clips_viewer_view_pager", visible = false), igTabs("feed"))
        assertNull(detect(hidden))
    }

    @Test
    fun `instagram story viewer is stories, not reels`() {
        val tree = screen(ig, n(id = "$ig:id/reel_viewer_root"))
        assertEquals("instagram.stories", detect(tree))
    }

    @Test
    fun `instagram dm thread is recognised as a chat`() {
        val chat = rules.appsByPackage.getValue(ig).chatContext!!
        val thread = screen(ig, n(id = "$ig:id/direct_thread_header", bounds = Bounds(0, 0, 1080, 200)))
        assertTrue(RuleEvaluator.matches(chat, EvalScope(thread)))
        assertFalse(RuleEvaluator.matches(chat, EvalScope(screen(ig, igTabs("feed")))))
    }

    // ---------------------------------------------------------------- WhatsApp, Snapchat, Facebook

    @Test
    fun `whatsapp status and channels are detected, chats are not`() {
        val wa = "com.whatsapp"
        assertEquals("whatsapp.status", detect(screen(wa, n(id = "$wa:id/playback_pager"))))
        assertEquals(
            "whatsapp.channels",
            detect(screen(wa, n(id = "$wa:id/follow_channel_button", bounds = Bounds(800, 300, 1040, 380))))
        )
        assertNull(detect(screen(wa, n(id = "$wa:id/conversations_coordinator_layout"))))
    }

    @Test
    fun `channel suggestions on the updates tab do not block the tab`() {
        val wa = "com.whatsapp"
        val updatesTab = screen(
            wa,
            n(id = "$wa:id/updates_list", bounds = Bounds(0, 250, 1080, 2200)),
            n(id = "$wa:id/follow_channel_button", bounds = Bounds(800, 1500, 1040, 1580)),
        )
        val channels = rules.rule("whatsapp.channels")!!
        assertFalse(RuleEvaluator.matches(channels.detect, EvalScope(updatesTab)))
        // Only the opt-in "whole Updates tab" rule may claim this screen.
        assertEquals("whatsapp.updates", detect(updatesTab))
        val insideChannel = screen(wa, n(id = "$wa:id/newsletter_quick_forwarding_pill_container_key", bounds = Bounds(900, 900, 1040, 980)))
        assertEquals("whatsapp.channels", detect(insideChannel))
    }

    @Test
    fun `whatsapp updates tab is off by default but detectable`() {
        val wa = "com.whatsapp"
        val rule = rules.rule("whatsapp.updates")!!
        assertEquals("off", rule.defaultMode.key)
        assertTrue(RuleEvaluator.matches(rule.detect, EvalScope(screen(wa, n(id = "$wa:id/updates_list")))))
    }

    @Test
    fun `snapchat spotlight and discover are detected`() {
        val sc = "com.snapchat.android"
        assertEquals("snapchat.spotlight", detect(screen(sc, n(id = "$sc:id/spotlight_container"))))
        assertEquals(
            "snapchat.stories",
            detect(screen(sc, n(id = "$sc:id/df_large_story", bounds = Bounds(0, 600, 540, 1400))))
        )
        assertNull(detect(screen(sc, n(id = "$sc:id/ff_item", bounds = Bounds(0, 300, 1080, 450)))))
    }

    @Test
    fun `facebook reels uses its labels and stories use the activity`() {
        val fb = "com.facebook.katana"
        val reels = screen(
            fb,
            n(desc = "Tap to show video controls"),
            n(desc = "Reels tab details", bounds = Bounds(0, 0, 400, 120)),
        )
        assertEquals("facebook.reels", detect(reels))
        val feed = screen(fb, n(desc = "Home, tab 1 of 6", selected = true, bounds = Bounds(0, 120, 180, 220)))
        assertNull(detect(feed))
        assertEquals(
            "facebook.stories",
            detect(screen(fb, n()), windowClass = "com.facebook.stories.viewer.activity.StoryViewerActivity")
        )
    }

    // ---------------------------------------------------------------- Browsers, TikTok, X

    @Test
    fun `short video urls are blocked in browsers, normal videos are not`() {
        fun chrome(url: String) = screen(
            "com.android.chrome",
            n(id = "com.android.chrome:id/url_bar", text = url, bounds = Bounds(150, 100, 900, 200)),
        )
        assertEquals("web.youtube_shorts", detect(chrome("m.youtube.com/shorts/abc123")))
        assertEquals("web.instagram_reels", detect(chrome("instagram.com/reels/xyz/")))
        assertEquals("web.facebook_reels", detect(chrome("https://www.facebook.com/reel/123")))
        assertNull(detect(chrome("youtube.com/watch?v=abc")))
        assertNull(detect(chrome("en.wikipedia.org/wiki/Shorts")))
    }

    @Test
    fun `tiktok is closed as a whole app`() {
        val rule = rules.rule("tiktok.app")!!
        assertEquals("tiktok.app", detect(screen("com.zhiliaoapp.musically", n())))
        assertEquals(ExitAction.HOME, rule.exit.single().action)
    }

    @Test
    fun `compose test tags match through the tree walk`() {
        val x = "com.twitter.android"
        assertEquals("x.video", detect(screen(x, n(children = listOf(n(id = "VideoTab"))))))
        assertNull(detect(screen(x, n(id = "HomeTimeline"))))
    }

    @Test
    fun `text matcher respects exact, region and selection`() {
        val bottomShorts = n(desc = "Shorts", selected = true, bounds = Bounds(270, 2211, 540, 2337))
        val topShorts = n(desc = "Shorts", selected = true, bounds = Bounds(270, 150, 540, 250))
        val m = Matcher.Text(listOf("Shorts"), exact = true, selected = true, region = com.aryanvbw.focus.guard.rules.Region.BOTTOM)
        assertTrue(RuleEvaluator.matches(m, EvalScope(screen("p", bottomShorts))))
        assertFalse(RuleEvaluator.matches(m, EvalScope(screen("p", topShorts))))
        val notExact = n(desc = "Shorts shelf", selected = true, bounds = Bounds(270, 2211, 540, 2337))
        assertFalse(RuleEvaluator.matches(m, EvalScope(screen("p", notExact))))
    }

    @Test
    fun `selection on a parent counts for a child label`() {
        val label = n(text = "Shorts", bounds = Bounds(300, 2290, 450, 2320))
        val button = n(desc = null, selected = true, clickable = true, bounds = Bounds(270, 2211, 540, 2337), children = listOf(label))
        val m = Matcher.Text(listOf("Shorts"), exact = true, selected = true)
        assertTrue(RuleEvaluator.matches(m, EvalScope(screen("p", button))))
    }
}
