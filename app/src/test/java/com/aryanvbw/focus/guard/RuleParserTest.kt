package com.aryanvbw.focus.guard

import com.aryanvbw.focus.guard.rules.ExitAction
import com.aryanvbw.focus.guard.rules.GuardRuleSet
import com.aryanvbw.focus.guard.rules.Matcher
import com.aryanvbw.focus.guard.rules.RuleParser
import com.aryanvbw.focus.guard.rules.SurfaceRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleParserTest {

    private val rules: GuardRuleSet = bundledRules()

    @Test
    fun `bundled rules cover the core apps`() {
        listOf(
            "instagram.reels", "instagram.stories", "youtube.shorts", "whatsapp.status",
            "whatsapp.channels", "snapchat.spotlight", "snapchat.stories", "facebook.reels",
            "facebook.stories", "tiktok.app", "web.youtube_shorts", "web.instagram_reels",
        ).forEach { assertNotNull("missing rule $it", rules.rule(it)) }
        assertTrue(rules.watches("com.instagram.android"))
        assertTrue(rules.watches("com.android.chrome"))
        assertTrue(!rules.watches("com.example.bank"))
    }

    @Test
    fun `every rule has a usable exit and qualified view ids`() {
        for (rule in rules.allRules) {
            assertTrue("${rule.id} has no exit", rule.exit.isNotEmpty())
            rule.exit.filter { it.action == ExitAction.CLICK }.forEach {
                assertNotNull("${rule.id}: click without target", it.target)
            }
            if (rule.packageName != SurfaceRule.WEB) {
                viewIds(rule.detect).forEach { id ->
                    assertTrue("${rule.id}: $id not in ${rule.packageName}", id.startsWith("${rule.packageName}:id/"))
                }
            } else {
                assertTrue("${rule.id} must match on the URL", rule.detect is Matcher.Url)
            }
        }
    }

    @Test
    fun `browser address bars are qualified with the browser package`() {
        val chrome = rules.browsersByPackage.getValue("com.android.chrome")
        assertEquals(Matcher.ViewId(listOf("com.android.chrome:id/url_bar")), chrome.urlBar.first())
    }

    @Test
    fun `parser rejects broken rules with a path`() {
        val noTarget = """{"apps":[{"package":"p","name":"P","surfaces":[{"id":"a","title":"A","kind":"reels",
            "detect":{"viewId":"x"},"exit":[{"action":"click"}]}]}]}"""
        val e = assertThrows(IllegalArgumentException::class.java) { RuleParser.parse(noTarget) }
        assertTrue(e.message!!.contains("apps[0].surfaces[0].exit[0]"))

        val twoKinds = """{"apps":[{"package":"p","name":"P","surfaces":[{"id":"a","title":"A","kind":"reels",
            "detect":{"viewId":"x","text":"y"}}]}]}"""
        assertThrows(IllegalArgumentException::class.java) { RuleParser.parse(twoKinds) }

        val duplicate = """{"apps":[{"package":"p","name":"P","surfaces":[
            {"id":"a","title":"A","kind":"reels","detect":{"always":true}},
            {"id":"a","title":"B","kind":"reels","detect":{"always":true}}]}]}"""
        assertThrows(IllegalArgumentException::class.java) { RuleParser.parse(duplicate) }

        val badMode = """{"apps":[{"package":"p","name":"P","surfaces":[
            {"id":"a","title":"A","kind":"reels","default":"sometimes","detect":{"always":true}}]}]}"""
        assertThrows(IllegalArgumentException::class.java) { RuleParser.parse(badMode) }
    }

    @Test
    fun `missing exit defaults to back`() {
        val json = """{"apps":[{"package":"p","name":"P","surfaces":[
            {"id":"a","title":"A","kind":"reels","detect":{"viewId":["x"]}}]}]}"""
        val rule = RuleParser.parse(json).rule("a")!!
        assertEquals(ExitAction.BACK, rule.exit.single().action)
        assertEquals(Matcher.ViewId(listOf("p:id/x")), rule.detect)
    }

    private fun viewIds(m: Matcher): List<String> = when (m) {
        is Matcher.ViewId -> m.ids
        is Matcher.AllOf -> m.items.flatMap(::viewIds)
        is Matcher.AnyOf -> m.items.flatMap(::viewIds)
        is Matcher.Not -> viewIds(m.item)
        else -> emptyList()
    }

    companion object {
        /** Unit tests run with the module directory as the working directory. */
        fun bundledRules(): GuardRuleSet = RuleParser.parse(File("src/main/assets/guard_rules.json").readText())
    }
}
