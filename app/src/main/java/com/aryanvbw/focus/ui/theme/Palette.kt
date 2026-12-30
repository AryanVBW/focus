package com.aryanvbw.focus.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Resources
import android.view.ContextThemeWrapper
import androidx.annotation.AttrRes
import androidx.annotation.ColorRes
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import com.aryanvbw.focus.R
import com.aryanvbw.focus.util.AppSettings
import com.google.android.material.color.MaterialColors

/**
 * The colour themes offered in Settings › Appearance.
 *
 * Sage is the default because the evidence on colour and arousal points to low saturation and
 * blue-to-green hues for a calm, steady screen (see docs/design/colour.md).
 */
enum class Palette(
    val key: String,
    /** Applied over Theme.Focus; 0 for Sage, whose colours are the base theme. */
    @StyleRes val overlay: Int,
    /** The Android 12+ system splash for this palette. */
    @StyleRes val splashTheme: Int,
    @StringRes val title: Int,
    @StringRes val summary: Int,
    /** Fixed colours for the swatch in the picker. */
    @ColorRes val swatchLight: Int,
    @ColorRes val swatchDeep: Int,
    /** The activity-alias in the manifest that shows this palette's app icon. */
    val launcherAlias: String,
) {
    SAGE("sage", 0, R.style.Theme_Focus_Splash, R.string.palette_sage, R.string.palette_sage_summary, R.color.sage_300, R.color.sage_600, "com.aryanvbw.focus.ui.SplashActivity"),
    KPOP("kpop", R.style.ThemeOverlay_Focus_KPop, R.style.Theme_Focus_Splash_KPop, R.string.palette_kpop, R.string.palette_kpop_summary, R.color.iris_300, R.color.iris_600, "com.aryanvbw.focus.ui.LauncherKpop"),
    SAND("sand", R.style.ThemeOverlay_Focus_Sand, R.style.Theme_Focus_Splash_Sand, R.string.palette_sand, R.string.palette_sand_summary, R.color.sand_300, R.color.sand_600, "com.aryanvbw.focus.ui.LauncherSand"),
    CRIMSON("crimson", R.style.ThemeOverlay_Focus_Crimson, R.style.Theme_Focus_Splash_Crimson, R.string.palette_crimson, R.string.palette_crimson_summary, R.color.crimson_400, R.color.crimson_700, "com.aryanvbw.focus.ui.LauncherCrimson");

    companion object {
        val DEFAULT = SAGE
        fun fromKey(key: String?): Palette = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

fun Resources.Theme.applyPalette(palette: Palette) {
    if (palette.overlay != 0) applyStyle(palette.overlay, true)
}

/** Call before super.onCreate, so the window and every view get the chosen colours. */
fun Activity.applyPalette() = theme.applyPalette(AppSettings(this).palette)

/** A themed context for UI outside an activity: the block card and the notification colour. */
fun Context.paletteContext(): Context {
    val palette = AppSettings(this).palette
    return ContextThemeWrapper(this, R.style.Theme_Focus).also { it.theme.applyPalette(palette) }
}

/** A colour of the current palette, for code that paints or tints directly. */
fun Context.themeColor(@AttrRes attr: Int): Int = MaterialColors.getColor(this, attr, "Focus")
