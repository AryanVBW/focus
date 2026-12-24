package com.aryanvbw.focus.privacy

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The privacy policy shown in the app (assets/privacy_policy.md) must be the same text as the
 * public one in the repository (PRIVACY.md), which the Play listing links to.
 */
class PrivacyPolicySyncTest {

    private fun file(vararg candidates: String): File =
        candidates.map(::File).firstOrNull { it.exists() } ?: error("Not found: ${candidates.toList()}")

    @Test
    fun `in-app policy matches PRIVACY md`() {
        val public = file("../PRIVACY.md", "PRIVACY.md").readText()
        val inApp = file("src/main/assets/privacy_policy.md", "app/src/main/assets/privacy_policy.md").readText()
        assertEquals("Copy PRIVACY.md to app/src/main/assets/privacy_policy.md", public, inApp)
    }

    @Test
    fun `policy has the sections Play asks for`() {
        val text = file("../PRIVACY.md", "PRIVACY.md").readText()
        for (heading in listOf("## What the accessibility service sees and does", "## What Focus stores on your phone",
            "## How long it is kept, and how to delete it", "## Sharing", "## Permissions", "## Security", "## Contact")) {
            assertTrue("Missing: $heading", heading in text)
        }
        assertTrue("Needs an effective date", Regex("Effective \\d{1,2} \\w+ \\d{4}").containsMatchIn(text))
    }
}
