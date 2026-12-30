# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Focus is an Android app that backs the user out of distracting surfaces (Instagram Reels, YouTube Shorts, Stories, WhatsApp Status, Snapchat Spotlight, short-video websites) using Android's Accessibility Service, while the rest of each app keeps working. **Focus Mode** (switched on and off by tapping the mark on Home) blocks every surface, closes the apps the user picked and turns passes off.

Package: `com.aryanvbw.focus` | Min SDK 26 | Target and compile SDK 37 (Android 17) | Kotlin + Java 17 | Views + ViewBinding (no Compose)

Build: AGP 9.5 with built-in Kotlin (no `kotlin-android` plugin), Kotlin 2.5, KSP for Room (no kapt), Gradle 9.9 (checksum-pinned wrapper), JDK 21. Release builds are shrunk with R8 (`app/proguard-rules.pro`) and signed only when `keystore.properties` exists (CI creates it from secrets; it and `keystore/` are git-ignored).

## Build Commands

```bash
./gradlew assembleDebug          # Build debug APK
./gradlew assembleRelease        # Build release APK (requires keystore.properties)
./gradlew bundleRelease          # Build AAB for Play Store
./gradlew lintDebug              # Lint (baseline: app/lint-baseline.xml)
./gradlew testDebugUnitTest      # Unit tests (guard engine, focus time math, privacy, themes: app/src/test)
./gradlew connectedAndroidTest   # Instrumentation tests
```

Release signing requires `keystore.properties` in project root with `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

## Architecture

Single-module Gradle project (`app/`). Screens are Fragments with ViewBinding and no ViewModels; state lives in three small SharedPreferences wrappers and one Room table.

### Distraction guard

All blocking goes through the rule-driven guard in `guard/`. `service/FocusAccessibilityService` only wires it to the system and records each block in Room.

- **`guard_rules.json`** (`app/src/main/assets/`): every supported surface as data. Matchers are `viewId`, `tag`, `text`, `window`, `url`, `allOf`/`anyOf`/`not` and `always`. Exit steps are `click` a safe tab, `back` and `home`, with optional `when` conditions. Fix a broken selector here, then add or update a test.
- **`GuardController`**: coalesces events per app on a worker thread, evaluates rules, applies `GuardPolicy`, and runs exit steps with a re-check after each and a loop guard. The apps the user picked in Settings → Apps to close become synthetic rules (kind `app`, `always` matcher, Home exit).
- **`RuleEvaluator` / `EvalScope`**: pure matching over the `UiTree` abstraction (`guard/tree/`), unit-tested with fake trees and real `uiautomator` dumps (`app/src/test/resources/fixtures/`).
- **`GuardPolicy`**: pure decision table. It covers the per-surface mode (block, allow from chats, daily limit, off), the Focus Mode override and passes. `ScrollSessionTracker` drives the scroll pause (`ui/guard/ScrollNudgeActivity`).
- **`GuardSettings`** (prefs file `focus_guard`): modes, limits, passes, scroll pause, apps to close, daily counters. **`GuardFeedback`**: the block card overlay, haptics and toasts. **`Protection`**: is the service on, and app labels.

Research behind the selectors and the roadmap: `docs/research/`. Feature audit and what the redesign fixed: `docs/audit/feature-audit.md`.

### Focus Mode

- **`session/FocusState`** (prefs `focus_state`) is the single source of truth: one switch (`setOn`), toggled by tapping the mark on Home. There are no timed sessions. The time it is on is added per local day (`ms_<date>`, split at midnight by `FocusMath.splitByDay`) for Progress and the streak; `min_<date>` holds sessions recorded by earlier versions, which `migrateFromSessions` closes on first start.
- **`session/FocusNotifications`**: one alert when protection stops while Focus Mode is on.
- **`util/AppSettings`** (default prefs): first run, onboarding and the theme only.

### Privacy (`privacy/`)

- **`PrivacySettings`** (prefs `focus_privacy`): App lock, Block screenshots, history retention (7/30/90/365 days).
- **`PrivacyData`**: retention (daily, keeps the days of the current streak), Delete history, Erase all data (`clearApplicationUserData`), and a one-time purge of data older versions stored (usage and notification tables, unused settings).
- **`AppLock`**: androidx.biometric with `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`; in-memory unlock state, 30 s grace after leaving. `MainActivity` covers everything with `view_app_lock` while locked. **`ScreenPrivacy`**: `FLAG_SECURE` and the recents preview.
- The policy is `PRIVACY.md`, copied to `assets/privacy_policy.md` and shown by `PrivacyPolicyFragment` through `MarkdownLite`. `PrivacyPolicySyncTest` fails if the two differ: edit `PRIVACY.md`, then copy it. Keep both in line with the code (`docs/play-compliance.md` lists what Play Console needs).
- Backups are off (`allowBackup=false`, `data_extraction_rules.xml`, `backup_rules.xml`).

### Protection health

`guard/Protection.status()` is the one place the UI asks about blocking: `ON`, `OFF`, `STALLED` (switched on but not connected for 4 s) or `BLOCKED_BY_ADVANCED_PROTECTION` (Android 17 Advanced Protection allows only accessibility tools; Focus must keep `isAccessibilityTool="false"`). The service sets `serviceInfo.packageNames` to the apps the guard acts on, and posts a "protection stopped" notification if it is destroyed during Focus Mode.

### Data

- Room database `focus_database` (version 2, schema exported to `app/schemas/`). Only `blocked_content_events` is in use, read through `data/BlockStats` with local-day bounds. The other tables (`app_usage_events`, `app_limits`, `notification_events`, `app_modes`) are emptied once by `PrivacyData.purgeLegacyOnce` and otherwise unused; dropping them needs a migration.

### UI and navigation

Entry: `LaunchActivity` (logo intro, tap to skip; launched through one `activity-alias` per theme) → `OnboardingActivity` (first run, 3 pages) → `MainActivity`. Bottom navigation has 4 tabs (`res/navigation/mobile_navigation.xml`): Home, Block, Progress, Settings. Detail screens without the bar: the accessibility disclosure (`AccessibilityPermissionFragment`) and Apps to close (`ui/settings/BlockedAppsFragment`).

### Design system

- **Four palettes, one hue each.** `ui/theme/Palette.kt`: Sage (default), K-pop (the Iris violet), Sand and Crimson (matte deep red). Raw ramps are in `res/values/colors.xml`; `themes_palettes.xml` sets the ramp attributes (`fxAccent50..950`, `fxNeutral100..950`, plus `fxBrand`, `fxButton`, `fxGlow`…); `Theme.Focus` builds the semantic tokens (`fxBg`, `fxSurface1..3`, `fxText1..3`, `fxBrandText`, `fxBrandContainer`…) from them. **Screens use `?attr/fx…` only, never `@color/…`**; code uses `context.themeColor(R.attr.fx…)`. Activities call `applyPalette()` before `super.onCreate`; UI outside an activity (block card, notification colour) uses `paletteContext()`. The Android 12+ system splash follows the choice (`setSplashScreenTheme`), and so does the app icon: `LauncherIcon` enables one `activity-alias` per palette when the user leaves `MainActivity`. The Sage alias keeps the name `.ui.SplashActivity` so old home screen icons still work, and `LaunchActivity` has `relinquishTaskIdentity`, without which Android closes the app when an alias is disabled. `PaletteContrastTest` checks WCAG contrast for every palette, and every overlay must set every attribute. `error` is only for real failures. Icons of other apps are drawn greyscale.
- **Dark only.** `Theme.Focus` (Material 3 Dark); there is no `values-night`. Colour reasoning: `docs/design/colour.md`.
- **Type.** Inter 400/500/600/700 (`res/font/inter_*`) through `TextAppearance.Focus.*` (Display, Headline, Title, Subtitle, Body, BodySmall, Label, Button). Don't set a theme-level `fontFamily`, because it overrides the text appearances.
- **Motion.** `ui/common/Ui.kt` provides `Motion` curves, `staggerIn`, `countUp`, `tick()` / `confirm()` haptics, `snack()` (anchored above the bottom bar) and `padForSystemBars` for edge-to-edge. Tabs use `MaterialFadeThrough`; buttons and cards use `animator/press_scale`.
- **The mark.** `ui/components/FocusLogoView` draws the logo (rings, scope ticks, bullseye; no arrow) and runs all its animations: `playIntro`, `setActive` (lock on or release), `setIdle` (breathing glow and orbit), `electric` (Home's Focus Mode switch: a beating lightning bolt, waves and lightning arcs, drawn into the view padding) and `startBreathing` (scroll pause guide). Loops stop when the view isn't visible. The idle loops also stop when the phone's animations are off; the `electric` mark runs on its own frame clock and stops only when the user turns Moving logo off (`moves`). The launcher and notification icons (`drawable/ic_launcher_*`, `ic_splash_*`, `ic_stat_focus`) use the same geometry.
- Charts are drawn by `ui/components/BarChartView` (no chart library).

## CI/CD

- **`auto-release.yml`**: triggers on push to `app-main`. Auto-bumps the patch version, builds the APK and creates a GitHub Release.
- **`play-store-deploy.yml`**: deploys the AAB to Google Play Console. Triggers on `release/*` branches or version tags. Supports internal/alpha/beta/production tracks.

## Branch Strategy

- `app-main`: primary development branch (a push triggers auto-release)
- `main`: base branch for PRs
- `release/internal`, `release/alpha`, `release/beta`: trigger Play Store deployments
