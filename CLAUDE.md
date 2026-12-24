# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

Focus is an Android app that backs the user out of distracting surfaces (Instagram Reels, YouTube Shorts, Stories, WhatsApp Status, Snapchat Spotlight, short-video websites) using Android's Accessibility Service, while the rest of each app keeps working. **Focus Mode** (switched on by hand or by a timed focus session) blocks every surface, closes the apps the user picked and turns passes off.

Package: `com.aryanvbw.focus` | Min SDK 26 | Target SDK 35 | Kotlin + Java 17 | Views + ViewBinding (no Compose)

## Build Commands

```bash
./gradlew assembleDebug          # Build debug APK
./gradlew assembleRelease        # Build release APK (requires keystore.properties)
./gradlew bundleRelease          # Build AAB for Play Store
./gradlew lintDebug              # Lint (baseline: app/lint-baseline.xml)
./gradlew testDebugUnitTest      # Unit tests (guard engine and session math: app/src/test)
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

### Focus Mode and sessions

- **`session/FocusState`** (prefs `focus_state`) is the single source of truth: Focus Mode is on while `manual_on` is set or a session's end time is in the future. Sessions are finalized lazily (`finalizeIfEnded`) by the UI and the guard, so no alarm or service is needed. Completed minutes and counts are stored per local day (`min_<date>`, `count_<date>`) for Progress and the streak (`FocusMath`).
- **`session/FocusNotifications`**: one low-importance notification per session, with a system chronometer countdown and a timeout at the end.
- **`util/AppSettings`** (default prefs): first run, onboarding and the default session length only.

### Data

- Room database `focus_database` (version 2). Only `blocked_content_events` is in use, read through `data/BlockStats` with local-day bounds. The other entities (`AppUsageEvent`, `AppLimit`, `NotificationEvent`, `AppMode`) are unused but kept, because dropping them needs a migration.

### UI and navigation

Entry: `SplashActivity` (logo intro, tap to skip) → `OnboardingActivity` (first run, 3 pages) → `MainActivity`. Bottom navigation has 5 tabs (`res/navigation/mobile_navigation.xml`): Home, Focus (`ui/timer`), Block, Progress, Settings. Detail screens without the bar: the accessibility disclosure (`AccessibilityPermissionFragment`) and Apps to close (`ui/settings/BlockedAppsFragment`).

### Design system

- **One hue.** `res/values/colors.xml` defines Iris (`iris_50`…`iris_950`, about 248°) and Ink neutrals (`ink_100`…`ink_950`), and semantic tokens (`bg`, `surface_1..3`, `stroke`, `text_1..3`, `brand`, `brand_text`, `brand_container`). Use the tokens and add no other hue. `error` is only for real failures, never for "blocked". Icons of other apps are drawn greyscale (`Drawable.greyscale()`).
- **Dark only.** `Theme.Focus` (Material 3 Dark) maps every Material role to Iris or Ink. There is no `values-night`.
- **Type.** Inter 400/500/600/700 (`res/font/inter_*`) through `TextAppearance.Focus.*` (Display, Headline, Title, Subtitle, Body, BodySmall, Label, Button). Don't set a theme-level `fontFamily`, because it overrides the text appearances.
- **Motion.** `ui/common/Ui.kt` provides `Motion` curves, `staggerIn`, `countUp`, `tick()` / `confirm()` haptics, `snack()` (anchored above the bottom bar) and `padForSystemBars` for edge-to-edge. Tabs use `MaterialFadeThrough`; buttons and cards use `animator/press_scale`.
- **The mark.** `ui/components/FocusLogoView` draws the logo and runs all its animations: `playIntro` (rings draw in, arrow strikes, shockwave), `setActive` (lock on or release), `setIdle` (breathing glow and orbit), `progress` (session ring), `startBreathing` (scroll pause guide) and `celebrate` (finished session). The launcher icon (`drawable/ic_launcher_*`) uses the same geometry.
- Charts are drawn by `ui/components/BarChartView` (no chart library).

## CI/CD

- **`auto-release.yml`**: triggers on push to `app-main`. Auto-bumps the patch version, builds the APK and creates a GitHub Release.
- **`play-store-deploy.yml`**: deploys the AAB to Google Play Console. Triggers on `release/*` branches or version tags. Supports internal/alpha/beta/production tracks.

## Branch Strategy

- `app-main`: primary development branch (a push triggers auto-release)
- `main`: base branch for PRs
- `release/internal`, `release/alpha`, `release/beta`: trigger Play Store deployments
