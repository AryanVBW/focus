package com.aryanvbw.focus.ui.theme

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Reads the real theme XML and checks WCAG contrast for every palette, so a colour tweak can't
 * silently make text unreadable.
 */
class PaletteContrastTest {

    private fun res(path: String): File =
        listOf(File("src/main/res/$path"), File("app/src/main/res/$path")).first { it.exists() }

    private fun elements(file: File, tag: String): List<Element> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private val colors: Map<String, String> =
        elements(res("values/colors.xml"), "color").associate { it.getAttribute("name") to it.textContent.trim() }

    private fun style(file: String, name: String): Map<String, String> {
        val style = elements(res(file), "style").first { it.getAttribute("name") == name }
        val items = style.getElementsByTagName("item")
        return (0 until items.length).associate {
            val item = items.item(it) as Element
            item.getAttribute("name") to item.textContent.trim()
        }
    }

    private val base = style("values/themes_palettes.xml", "Theme.Focus.Base")
    private val semantic = style("values/themes.xml", "Theme.Focus")
    private val overlays = mapOf(
        Palette.SAGE to emptyMap(),
        Palette.KPOP to style("values/themes_palettes.xml", "ThemeOverlay.Focus.KPop"),
        Palette.SAND to style("values/themes_palettes.xml", "ThemeOverlay.Focus.Sand"),
        Palette.CRIMSON to style("values/themes_palettes.xml", "ThemeOverlay.Focus.Crimson"),
    )

    private fun resolve(theme: Map<String, String>, value: String): String = when {
        value.startsWith("?attr/") -> resolve(theme, theme.getValue(value.removePrefix("?attr/")))
        value.startsWith("@color/") -> resolve(theme, colors.getValue(value.removePrefix("@color/")))
        else -> value
    }

    private fun luminance(hex: String): Double {
        val rgb = hex.removePrefix("#").takeLast(6)
        val (r, g, b) = (0..2).map { i ->
            val c = rgb.substring(i * 2, i * 2 + 2).toInt(16) / 255.0
            if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: String, b: String): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun `every palette overrides every colour the default sets`() {
        assertEquals(Palette.entries.toSet(), overlays.keys)
        for (palette in Palette.entries - Palette.DEFAULT) {
            assertEquals("$palette is missing colours", base.keys, overlays.getValue(palette).keys)
        }
    }

    @Test
    fun `text and controls are readable in every palette`() {
        // foreground, background, minimum ratio
        val pairs = listOf(
            Triple("fxText1", "fxSurface3", 7.0),
            Triple("fxText2", "fxSurface3", 4.5),
            Triple("fxText3", "fxBg", 4.5),
            Triple("fxText3", "fxSurface1", 4.5),
            Triple("fxText3", "fxSurface2", 4.5),
            Triple("fxBrandText", "fxSurface2", 4.5),
            Triple("fxBrandText", "fxBrandContainer", 4.5),
            Triple("fxAccent100", "fxBrandContainer", 4.5),
            Triple("fxAccent200", "fxBrandContainerStrong", 4.5),
            Triple("fxAccent200", "fxHeroStart", 4.5),
            Triple("fxText1", "fxHeroStart", 7.0),
            Triple("fxOnButton", "fxButton", 4.5),
            Triple("fxOnButton", "fxBrand", 3.0), // switch thumb on its track
            Triple("fxBrand", "fxSurface1", 3.0),
        )
        val failures = mutableListOf<String>()
        for ((palette, overlay) in overlays) {
            val theme = base + semantic + overlay
            for ((fg, bg, min) in pairs) {
                val ratio = contrast(resolve(theme, "?attr/$fg"), resolve(theme, "?attr/$bg"))
                if (ratio < min) failures += "$palette: $fg on $bg is %.2f, needs %.1f".format(ratio, min)
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test
    fun `each theme has its own app icon and only the default one starts enabled`() {
        val aliases = elements(
            listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.exists() },
            "activity-alias",
        ).associateBy { "com.aryanvbw.focus" + it.getAttribute("android:name") }
        assertEquals(Palette.entries.map { it.launcherAlias }.toSet(), aliases.keys)
        for (palette in Palette.entries) {
            val enabled = aliases.getValue(palette.launcherAlias).getAttribute("android:enabled")
            assertEquals("$palette", (palette == Palette.DEFAULT).toString(), enabled)
        }
        assertEquals(aliases.size, aliases.values.map { it.getAttribute("android:icon") }.toSet().size)
    }

    @Test
    fun `an unknown or missing stored theme falls back to the default`() {
        assertEquals(Palette.SAGE, Palette.fromKey(null))
        assertEquals(Palette.SAGE, Palette.fromKey("removed-theme"))
        assertEquals(Palette.KPOP, Palette.fromKey("kpop"))
    }
}
