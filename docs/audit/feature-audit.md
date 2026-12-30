# Focus: feature and UX audit

Commit `793bcd7` on `feature/distraction-guard`. Scope: what each screen does, where its data comes from, whether its controls change blocking, crash and lifecycle risks, and UX flow. Styling and colours are out of scope because the UI is being redesigned in parallel.

**Method.** Static review of `AndroidManifest.xml`, `res/navigation/mobile_navigation.xml`, every class under `ui/`, the service, guard and blocking code, and every settings key (traced from writer to reader with grep). Nothing was run on a device and the unit tests were not run; items marked *likely* are inferred from code. All paths below are relative to `app/src/main/` unless they start with `app/`. Line numbers refer to commit `793bcd7`. While this audit was being written the redesign started changing `res/values/themes.xml`, `colors.xml`, `res/font/*` and `values-night/` in the working tree; no other file cited here had changed.

**Data legend:** ✅ real (Room, AppSettings, GuardSettings, UsageStatsManager, PackageManager) · ⚠️ mixed · ❌ hardcoded or mock · ⛔ unreachable
**Verdicts:** KEEP · FIX (with the fix) · MERGE (into where) · REMOVE (dead code)

## Status after the redesign

The redesign on `feature/distraction-guard`, the commit after `793bcd7`, applied the fixes in §8 as follows. Line numbers in the rest of this document refer to the old code.

Focus sessions (fix 8, the session length setting and the countdown notification) were removed later. The logo on Home is now the only Focus Mode switch.

| Fix (§8) | Status | What changed |
|---|---|---|
| 1. One honest Focus Mode | Done | `session/FocusState` is the only source: a manual switch on Home, or a running session. The permission screen no longer turns it on. `AppSettings.clearLegacyFocusMode()` removes `focus_mode`, `current_app_mode` and `service_enabled` once. The Block tab shows a banner while Focus Mode is on. |
| 2. Real numbers | Done | Home shows blocks today (`GuardSettings`), focus minutes and streak (`FocusState`) and the last block (Room `latest()`). Progress shows 7 days of blocks or focus time, by kind and by app, through `data/BlockStats`, which uses local-day bounds. The old Stats screen and the fake ViewModels are deleted. |
| 3. Truthful Settings | Done | Every row changes something the app reads: service, notifications, session length, apps to close and when, passes, scroll pause, block card, haptics. `preferences.xml`, schedules, quotes, break reminders and log out are gone. The adult filter is the `web.adult` rule on the Block tab, off by default. |
| 4. Whole-app blocking in the guard | Done | Apps to close are synthetic guard rules (kind `app`, `always` matcher, Home exit). They get the block card and the loop guard, and by default apply only in Focus Mode. `EnhancedBlockingManager`, `FocusDisruptActivity`, `BlockingActionHandler` and the device-admin receiver are deleted, together with the touch-eating overlay and the random swipes. The app list includes updated system apps such as YouTube and Chrome, and has search. |
| 5. Permission flow | Done | The button always opens Accessibility settings. A "Can't switch it on?" card explains restricted settings for sideloaded installs. The service is labelled "Focus". The screen checks every second while it is visible and switches to "Protection is on" as soon as the service is on. |
| 6. Notifications | Done | `POST_NOTIFICATIONS` is asked for on the permission step and before the first session. There is one channel, `focus_session`, at low importance, for the session countdown. The service no longer posts a notification when it connects. |
| 7. Background services | Done | `FocusMonitorService` and `UsageAnalyticsService` are deleted. The session notification uses the system chronometer and a timeout, so no service is needed. |
| 8. A real focus session | Done | The Focus tab starts a 15 to 90 minute session that turns Focus Mode on until a stored end time. The countdown runs in the shade. Minutes and session counts are saved per day for Progress and the streak. Ending early does not count. |
| 9. Dead code | Done | Everything in §9 is deleted, except the Room entities (dropping them needs a migration). Compose and dataBinding are removed. 83 unused drawables (old gradients and the coral and indigo icons), the Poppins font and the old pulse animations are removed too. |
| 10. Lifecycle and accessibility | Done | There are no ViewModels with `observeForever` left. Coroutines run on `viewLifecycleOwner.lifecycleScope`. Back is handled with `OnBackPressedDispatcher` and the splash can be skipped. Insets are handled for edge-to-edge. The Home mark has a state description for TalkBack. |

Also fixed: `QUERY_ALL_PACKAGES`, `SYSTEM_ALERT_WINDOW` and the unused `BIND_ACCESSIBILITY_SERVICE` uses-permission are removed from the manifest (package visibility now uses `<queries>`). The two lint errors (`MissingPermission`, `NewApi`) are fixed and the stale lint baseline is regenerated.

### Production, privacy and Android 17 (follow-up)

| Area | What changed |
|---|---|
| Android 17 | `compileSdk`/`targetSdk` 37, build tools 37. AGP 9.5 with built-in Kotlin, Kotlin 2.5, KSP for Room, Gradle 9.9 with a pinned checksum. Predictive back is on. Checked on an Android 17 (API 37) emulator. |
| Advanced Protection | On Android 17, Advanced Protection switches non-tool accessibility services off. Focus detects this (`AdvancedProtectionManager`) and says so on Home, Block, Settings and the permission screen. It doesn't pretend to be an accessibility tool. |
| Protection health | One status for the whole UI: on, off, not running (switched on but not connected) or blocked by Advanced Protection. A notification appears if protection stops during a focus session. |
| Service scope | `serviceInfo.packageNames` is limited to the supported apps, the browsers and the apps the user picked, so no other app's events reach Focus. |
| Privacy controls | Settings › Privacy & data: App lock (biometric or screen lock), Block screenshots, Keep history (7/30/90/365 days, default 30), Delete history, Erase all data, and the privacy policy. |
| Retention and clean-up | History older than the chosen window is deleted daily, except the current streak. A one-time purge removes the usage and notification history older versions stored. |
| Backups | Off: `allowBackup=false`, plus data extraction and backup rules that exclude everything. |
| Privacy policy | `PRIVACY.md`, shown in the app as well (a test keeps the two copies identical), and linked from the disclosure. Play Console answers are in `docs/play-compliance.md`. |
| Release build | R8 shrinking and obfuscation (`proguard-rules.pro` strips debug logs). Signing happens only when `keystore.properties` exists. The keystore and passwords are no longer tracked in git. CI uses JDK 21. |
| Accessibility of the UI | Tertiary text is at least 4.5:1 on every background it is used on. White text on filled buttons is 5.5:1. Settings switches expose their role and state, the Home mark has an on/off state description, and headings are marked. |

---

## 1. Top findings

1. **Granting accessibility silently turns on strict Focus Mode.** `ui/AccessibilityPermissionFragment.kt:88` writes `focus_mode=true`. The guard treats `focus_mode || current_app_mode=="focus"` as Focus Mode (`service/FocusAccessibilityService.kt:865-868`), and in Focus Mode `GuardPolicy.kt:25` blocks every surface: ones set to *Allowed*, *Chats only* or a daily limit, plus WhatsApp's whole Updates tab (default *off*). Passes are never offered (`guard/GuardController.kt:345`), the Block-tab pause switch is ignored (`GuardController.kt:157-158`) and the block card says "… blocked · Focus Mode". Home still shows "Tap to activate Focus Mode" because it reads only `current_app_mode`. Users must tap the Home button twice (on, then off) to get their Block-tab choices back.
2. **Only the Block tab, Settings → Apps and the guard overlays do what they show.** Home, Timer and Progress display constants (`ui/home/HomeFragment.kt:186-189`, `ui/timer/TimerViewModel.kt:14-24`, `ui/progress/ProgressViewModel.kt:10-35`). Most Settings rows save values nothing reads, or only show a toast.
3. **`res/xml/preferences.xml` is never inflated** (no `PreferenceFragmentCompat`, no reference to `R.xml.preferences`). `smart_blocking`, `blocking_intensity`, `blocking_action`, schedules, notification and adult-filter switches have no UI. The service still reads `blocking_action`, `show_block_notifications` and `block_adult_content`, so they are stuck at their defaults; the adult filter can never be switched on.
4. **Four activities are missing from the manifest and nothing starts them:** `AppLimitsActivity`, `UsageAnalyticsActivity`, `SmartInsightsActivity`, `ContentBlockingActivity` (only unused imports at `HomeFragment.kt:18-21`). `StatsFragment` is not in the nav graph and `BlockedPageActivity` is only started from dead code. That is 2,469 of 6,167 lines in `ui/` (40%), mostly mock data.
5. **Whole-app blocking (Settings → Apps) can flood the user.** The 300 ms throttle map is read but never written (`FocusAccessibilityService.kt:58, 264-265`), so each content-change event (up to ~10/s with `notificationTimeout=100`) can trigger BACK, a toast, a notification and a Room row. For Instagram, YouTube, TikTok, Snapchat and Facebook it also adds a 1%-alpha full-screen overlay that swallows every touch for 5 s and injects random swipes (`blocking/EnhancedBlockingManager.kt:95-139, 204-280`).
6. **Services and notifications misreport state.** No runtime `POST_NOTIFICATIONS` request exists (lint check disabled at `app/build.gradle:65`). `FocusMonitorService` is a 60-second log loop whose ongoing notification says "Focus is protecting you from distractions"; nothing ever stops it, so it outlives the accessibility service. `UsageAnalyticsService` never gets usage access, inserts one row per app per minute and never enforces limits (`service/UsageAnalyticsService.kt:146` reads `.value` of an unobserved LiveData).
7. **The permission screen dead-ends.** After three taps the button stops opening Settings (`AccessibilityPermissionFragment.kt:265-267`), troubleshooting goes into two-line toasts or logcat, and it tells users to find "Focus Blocker" while Android lists the service as "Focus".

---

## 2. Screen inventory

Checked against `AndroidManifest.xml:49-144`, `res/navigation/mobile_navigation.xml` and `res/menu/bottom_nav_menu.xml`. Rows marked **+** were not in the requested list.

| Screen / component | How the user reaches it | Data | Verdict |
|---|---|---|---|
| SplashActivity | Launcher icon | none | FIX |
| OnboardingActivity + OnboardingPagerAdapter | First launch (`first_time_user`) | static copy | KEEP, fix copy |
| MainActivity + bottom nav | After splash/onboarding, any notification tap, FocusDisrupt "Settings" button | none | FIX |
| AccessibilityPermissionFragment | Opened by MainActivity when the service is off (`ui/MainActivity.kt:59-62`); Block tab "Turn on" | ✅ AccessibilityManager + Settings.Secure | FIX (priority 1) |
| HomeFragment + HomeViewModel + status card + AnimatedFocusButton | Tab 1 (start destination) | ❌ stats, ⚠️ status card | FIX |
| HomeFragment_new.kt (0 bytes), fragment_home_old.xml, fragment_home_backup.xml, fragment_home_enhanced.xml | Not referenced anywhere | none | REMOVE |
| TimerFragment / TimerViewModel | Tab 2 | ❌ + in-memory stopwatch | FIX or REMOVE |
| BlockFragment (distraction guard) | Tab 3 | ✅ GuardSettings + `guard_rules.json` + PackageManager | KEEP, small fixes |
| Guard block card (`guard/GuardFeedback.kt`, `overlay_guard_feedback.xml`) | After each guard exit while "Block card" is on | ✅ | KEEP |
| ScrollNudgeActivity | Guard, after N minutes of continuous scrolling (default 15) | ✅ | KEEP |
| ProgressFragment / ProgressViewModel | Tab 4 | ❌ | FIX (merge StatsFragment data) |
| **+** StatsFragment / StatsViewModel | ⛔ not in the nav graph | ✅ Room | MERGE into Progress |
| SettingsFragment / SettingsViewModel | Tab 5 | ⚠️ writes keys nobody reads | FIX |
| preferences.xml | ⛔ never inflated | none | REMOVE (move live keys to Settings) |
| ScheduleConfigDialog | ⛔ never constructed | writes `schedule_*`, unread | REMOVE |
| BlockedAppsFragment | Settings → "Apps" card | ✅ PackageManager + `blocked_apps_set`, enforced | KEEP, MERGE into Block tab |
| FocusDisruptActivity | Opening a blocked app that is Instagram, YouTube, TikTok, Snapchat or Facebook (`EnhancedBlockingManager.kt:48-54, 326`) | random quotes; ✅ temporary unblock | MERGE into guard, then REMOVE |
| BlockedPageActivity | ⛔ only from `showSocialAppBlockPage()`, which has no callers (`FocusAccessibilityService.kt:479-506`) | none | REMOVE |
| AppLimitsActivity + AddLimit/EditLimit dialogs | ⛔ never started; **not in manifest** (starting it would throw ActivityNotFoundException) | ⚠️ Room + UsageStats; limits never enforced | REMOVE |
| UsageAnalyticsActivity | ⛔ same | ⚠️ UsageStats list, ❌ random charts | REMOVE |
| SmartInsightsActivity + SmartInsightsViewModel | ⛔ same | ❌ | REMOVE |
| **+** InsightsViewModel | ⛔ no screen uses it | ✅ Room LiveData | REMOVE |
| ContentBlockingActivity + AddBlockedContentDialogFragment | ⛔ same | ❌ sample list, no-op repository | REMOVE |
| widget_blocking_status.xml | An `<include>` card inside Home (`fragment_home.xml:148-150`). **No AppWidgetProvider**, no `appwidget-provider` XML, no receiver | ⚠️ | FIX or fold into Home status |
| AnimatedFocusButton | Home | none | FIX |
| ColorBendsBackgroundView | Onboarding background | none | KEEP |
| FocusAccessibilityService | System accessibility settings | n/a | FIX + trim |
| FocusMonitorService | Started on every service connect (`FocusAccessibilityService.kt:232-238`) | none | REMOVE |
| UsageAnalyticsService | Started by MainActivity/Home in "Normal" mode | ⚠️ | REMOVE (or rebuild) |
| **+** FocusDeviceAdminReceiver | Declared (`AndroidManifest.xml:133-144`); activation never requested (`BlockingActionHandler.requestDeviceAdminPermission` has no callers) | none | REMOVE with the lock-screen action |
| **+** `data/temp/*` (TempDatabase, TempEventDao…) | No references | none | REMOVE |

---

## 3. Per-screen findings

### 3.1 SplashActivity
- **Data:** none; routes on `isFirstTimeUser()` (`ui/SplashActivity.kt:79-92`).
- **Risks:** the delayed runnable is never cancelled (`:71-73`), so pressing Back during the splash exits and then the app reopens a second later. The `onBackPressed` comment says "Disable back button" but it calls `super` (`:94-97`). Deprecated `systemUiVisibility` (`:36-40`) and `overridePendingTransition` (API 34, `:89`).
- **UX:** on Android 12+ the system splash shows first, then this one for about 2.6 s on every cold start (1.4 s of animation + 1.2 s delay).
- **Verdict: FIX.** Use `androidx.core:core-splashscreen` and route immediately; remove the custom delay.

### 3.2 OnboardingActivity + OnboardingPagerAdapter
- **Data:** four hardcoded pages (`ui/onboarding/OnboardingActivity.kt:27-56`); the `onboarding_page*` strings in `strings.xml` are unused.
- **Buttons:** Next, Skip and Get Started call `completeOnboarding()` (`:176-194`), which sets the flags and opens MainActivity. No permission is requested here; the accessibility screen appears afterwards inside MainActivity with the bottom nav visible.
- **Risks:** the `onBackPressed` override (`:196-203`) stops being called once targetSdk is 36 (predictive back), which breaks "Back = previous page". Dead code: `animateButtonVisibility` (`:146-161`), `showExitConfirmation` (`:205-219`), `OnboardingPage.backgroundColor`.
- **Claims:** "Two Powerful Modes: Monitor & Focus" (`:35-41`) promises a monitoring mode that produces nothing visible (§5). "Privacy First" is accurate: the manifest has no INTERNET permission.
- **Verdict: KEEP.** Rewrite page 2; make the last page the accessibility disclosure plus the notification-permission request.

### 3.3 MainActivity (bottom nav: Home, Timer, Block, Progress, Settings)
- Tabs map 1:1 to nav destinations; the custom listener saves and restores tab state (`ui/MainActivity.kt:90-142`).
- **Risks:**
  - `onCreate` navigates on every creation, including rotation and process restore (`:54-62`). With the service on it pushes a second Home on top of the start destination, so Back needs two presses to leave the app; with it off it re-pushes the permission screen.
  - Starts `UsageAnalyticsService` with `startService` in Normal mode (`:65-80`); nothing stops it.
  - Dead code: `checkPermissions`, `showPermissionSnackbar`, `isUsageStatsPermissionGranted`, `openAccessibilitySettings`, `openUsageStatsSettings` (`:145-219`). This was the only usage-access prompt, so usage access is never requested anywhere in the app.
- **Verdict: FIX.** Navigate only when `savedInstanceState == null` and with `popUpTo`; delete the dead helpers; start and stop services from one place.

### 3.4 AccessibilityPermissionFragment
| Control | What it does | Problem |
|---|---|---|
| "Agree and open Accessibility settings" | Opens `ACTION_ACCESSIBILITY_SETTINGS` and polls every 1.5 s (`:262-295`, `:35-49`) | From the 3rd tap on it only shows a toast and never opens Settings again (`:265-267`) |
| Auto-check in `onResume` | `activateAndRedirectHome()` (`:76-122`) | Writes `focus_mode=true` (`:88`), which turns on strict Focus Mode (finding 1). Toast: "Focus activated! …" (`:91-93`) |
| Navigation after grant | `navigate(R.id.navigation_home)` without `popUpTo` (`:100`) | Back from Home returns here, and because `isNavigating` stays true on the back-stack instance the screen no longer redirects. Users who started from the Block tab land on Home |

- **Help text:** instructions say "Focus Blocker" (`:195-227`, toast `:276`), but the manifest `<service>` has no `android:label` (`AndroidManifest.xml:74-84`), so Settings lists it as "Focus"; `accessibility_service_label` is unused. Multi-line troubleshooting goes into Toasts (`:256`, `:333`), which Android 12+ cuts to two lines, and the long version says "Check the app logs" (`:345-347`).
- **Good:** prominent-disclosure text (`res/values/strings.xml:7`) and the restricted-settings hint for sideloaded installs.
- **Verdict: FIX** (fixes #1 and #5 in §8).

### 3.5 HomeFragment (+ HomeViewModel, status card, AnimatedFocusButton)
| Element | Source | Real? |
|---|---|---|
| Greeting | clock (`HomeFragment.kt:195-206`) | ✅ |
| Focus button and status text | `current_app_mode` only (`:57-59`, `:167-183`) | ⚠️ ignores `focus_mode`, so it shows "off" while strict mode runs |
| Blocked Today, Focus Time, Day Streak, Productive | `updateModeUI()` sets `"127"`, `"2h 45m"`, `"7"`, `"85%"` (`:186-189`) in `onViewCreated` and every `onResume` (`:230`) | ❌ |
| Status card "Player Only Mode (Active)" | `blocking_action` (`:79-92`) | ⚠️ the setting has no UI; it describes only the legacy path, not the guard |
| "Monitoring: …" | legacy `isAppMonitored()` defaults (`:101-113`, `util/AppSettings.kt:190-212`) | ⚠️ always the same 5 apps, installed or not; unrelated to the guard's 13 apps and 13 browsers |
| "Last Blocked: Instagram Reels • 2 min ago" | static XML (`res/layout/widget_blocking_status.xml:178-181`) | ❌ |
| Gear icon on the card | Toast "Opening blocking settings..." + TODO (`:116-120`) | dead end |
| Profile avatar card (`fragment_home.xml:58-77`) | no listener; the app has no accounts | decorative |

- **Mode toggle** (`:148-165`): Focus writes `current_app_mode=focus`, `focus_mode=true` (guard strict mode) and `service_enabled=true` (read by nothing). Normal starts `UsageAnalyticsService` and toasts "Monitor your digital habits and get insights", but no insights screen is reachable and blocking continues as before.
- **HomeViewModel leaks and never delivers:** it is built with `by lazy { HomeViewModel(app) }` (`:32-34`), so `onCleared()` never runs, and it calls `observeForever` without removal (`ui/home/HomeViewModel.kt:84, 88, 107`). `loadTodayStats` runs `observeForever` on `Dispatchers.IO` (`:73-91`), which throws `IllegalStateException`; the catch posts 0, so real counts never arrive (and would be overwritten by the constants anyway). It also keeps a third copy of the mode in Room `app_modes` that nothing else reads.
- **AnimatedFocusButton:** a tap flips `isActive` but does not start or stop the pulse animators (`ui/components/AnimatedFocusButton.kt:91-95`); the following `setActive()` is a no-op because the state already matches (`:448-461`), so the animation shows the previous state until the view is recreated. No content description or state description for TalkBack. Software layer plus infinite animators (`:88`) use CPU while Home is visible.
- **Verdict: FIX.** Real numbers (GuardSettings for today, Room for history), drop Streak/Productive until defined, gear → Block tab, one Focus flag, `by viewModels()`.

### 3.6 TimerFragment / TimerViewModel
| Control | Does | Affects blocking? |
|---|---|---|
| Start / Stop Focus Session | count-up stopwatch in `viewModelScope` (`TimerViewModel.kt:51-97`); adds to an in-memory "Hours Focused" | No. No Focus Mode, no notification, lost on process death |
| Block Distractions | `distractionsBlocked += 1` (`:99-105`) | No. It only inflates its own "blocked" number |
| View Progress | empty TODO (`:107-109`) | none |
| Settings icon | empty TODO (`:111-113`) | none |

- **Fake stats:** 3.5 h, 5 sessions, 12 blocked (`TimerViewModel.kt:14, 19, 24`; XML defaults `fragment_timer.xml:79, 120, 161`). The Timer Length setting is never read.
- **Verdict: FIX** as a real focus session (§8 #8) or **REMOVE** the tab.

### 3.7 BlockFragment (distraction guard)
| Control | Writes (`focus_guard` prefs) | Read by |
|---|---|---|
| "Turn on" (service off) | navigates to the permission screen (`ui/block/BlockFragment.kt:45-47`) | that screen also turns on strict Focus Mode |
| Protection switch | `guard_enabled` (`:48-53`) | `GuardController.kt:158, 315` |
| Surface row → Block / Chats only / Daily limit 5-60 min / Allow | `mode_<id>`, `limit_<id>` (`:138-182`) | `GuardController.kt:183, 204-213` |
| Passes card → 0/1/2/3/5 per day | `passes_per_day` (`:184-199`) | block-card button (`GuardController.kt:344-354`) |
| Scroll nudge → Off / 5-30 min | `nudge_minutes` (`:201-216`) | `GuardController.kt:316` |
| Block card On/Off | `show_feedback` (`:56-59`) | `GuardController.kt:343` |

- **Data:** real (blocked today and total, passes left, per-surface usage, install state).
- **Issues:**
  - Focus Mode is invisible here. While it is on, "Allowed", "Chats only" and limits are ignored, and "Protection is paused · Nothing is blocked until you switch it back on" (`res/values/guard.xml:26, 29`) is false. The pause also never covers Settings → Apps or the adult filter (`FocusAccessibilityService.kt:257-276`).
  - Passes can only be spent from the block card. With the card off, the tab still shows "3 passes left today". Pass length (`pass_minutes`) has no UI.
  - The switch ignores changes when `isPressed` is false (`:49`), so a TalkBack or keyboard toggle flips the switch without saving.
  - Whole-app blocking lives in another tab (Settings → Apps).
- **Verdict: KEEP.** Show Focus Mode state, make the pause text true, hide or explain passes when the card is off, drop the `isPressed` check, MERGE the blocked-apps list here.

### 3.8 Guard block card (overlay) and ScrollNudgeActivity
- **Block card** (`GuardFeedback.kt:29-65`): `TYPE_ACCESSIBILITY_OVERLAY`, not focusable, touches outside it pass through, hides after 2.2 s or 4 s. The pass button appears only when passes remain and Focus Mode is off (`GuardController.kt:345`); on failure it falls back to a toast. The only problem is finding 1: users who never chose Focus Mode see "· Focus Mode" (`GuardController.kt:349`). **KEEP.**
- **ScrollNudgeActivity** (`ui/guard/ScrollNudgeActivity.kt`): launched from the accessibility service, which is exempt from background-activity-start limits; own task affinity; Back means "keep scrolling" via `OnBackPressedDispatcher`. A rotation also counts as "keep scrolling" because `onDestroy` answers (`:52-56`); minor. **KEEP.**

### 3.9 ProgressFragment / ProgressViewModel
- Every value is a constant: "25h 30m", 5-day streak, "Wednesday", "2h 15m", 12 blocked, chart values (`ProgressViewModel.kt:10, 15, 20, 25, 30, 35`). The chart is static XML and `updateWeeklyChart()` is empty (`ui/progress/ProgressFragment.kt:83-87`).
- The menu icon and the three cards set a `navigationEvent` LiveData nobody observes (`ProgressFragment.kt:36-54`, `ProgressViewModel.kt:39-59`): dead taps.
- **Verdict: FIX** by merging StatsFragment's Room queries (§3.10), GuardSettings day counters and guard usage minutes. Drop "Longest Session" and "Weekly Focus Time" until the Timer records sessions.

### 3.10 StatsFragment / StatsViewModel (unreachable)
- Real per-day data from Room: total, per app, per content type, previous/next day (`ui/stats/StatsViewModel.kt:68-105`). "Time saved" assumes 2 min per block (`:79-80`).
- Room `blocked_content_events` receives guard blocks (`FocusAccessibilityService.kt:869-871`) but also one row per event for blocked apps (finding 5), so counts need de-duplication first.
- **Verdict: MERGE** into Progress, then delete.

### 3.11 SettingsFragment (+ SettingsViewModel, preferences.xml, ScheduleConfigDialog)
| Row | Action | Key written | Read by blocking? |
|---|---|---|---|
| Back arrow | `requireActivity().onBackPressed()` (`ui/settings/SettingsFragment.kt:46-48`) | none | top-level tab; it just pops to Home |
| Timer Length / Short Break / Long Break | single-choice dialogs (`:105-154`) | `timer_length`, `short_break_length`, `long_break_length` | No. Only these dialogs read them. Card labels stay "25 / 5 / 15 minutes" (`fragment_settings.xml:91, 145, 199`) |
| Websites | toast "Website blocking settings" (`:156-158`) | none | dead end |
| Apps | → BlockedAppsFragment (`:68-70`) | `blocked_apps_set` | **Yes** |
| Schedules | toast "Schedule settings" (`:192-194`) | none | dead end. `ScheduleConfigDialog` exists but is never shown, and nothing reads `schedule_*` |
| Motivation Quotes / Break Reminders | Enable/Disable dialogs (`:160-190`) | `motivation_quotes_enabled`, `break_reminders_enabled` | No |
| Log Out | confirm → clears 4 keys that are never written, toast "Logged out successfully", `finish()` (`:196-215`) | none | No; the app has no account |

- **One-shot events via LiveData:** `SettingsViewModel.kt:9-38` stores the last event, so when the view is recreated (returning to the tab, rotation) the last dialog opens again by itself (`SettingsFragment.kt:92-102`).
- **preferences.xml:** never referenced. Several keys do not even match AppSettings (`usage_analytics` vs `usage_analytics_enabled` at `:218`, `break_reminders` vs `break_reminders_enabled` at `:164`), and its `focus_mode` switch (`:17-22`) would be yet another Focus toggle.
- **Missing:** the settings the service actually reads (block notifications, adult filter, haptics) have no UI anywhere.
- **Verdict: FIX** (§8 #3). Delete preferences.xml and ScheduleConfigDialog.

### 3.12 BlockedAppsFragment
- **Real:** lists launchable non-system apps; the switch writes `blocked_apps_set` (`ui/settings/BlockedAppsFragment.kt:42-46`), enforced on every event by `FocusAccessibilityService.kt:257-276`, regardless of Focus Mode or the guard pause.
- **Risks:** unscoped `CoroutineScope(Dispatchers.IO)` (`:52`) outlives the view; `requireContext()` inside it (`:57`) throws if the user leaves early (caught). Loads every icon up front with no loading or empty state (`:96, 106` TODOs). `getInstalledApplications(int)` is deprecated in API 33 (`:58`).
- **UX:** the `FLAG_SYSTEM` filter (`:66, 113-115`) hides preinstalled apps even after updates, so YouTube and Chrome cannot be blocked on most phones. No search, no title, no explanation that a blocked app is blocked at all times.
- **Verdict: KEEP and MERGE** into the Block tab as "Whole apps". Include `FLAG_UPDATED_SYSTEM_APP`, add search and a loading state.

### 3.13 FocusDisruptActivity (legacy block screen)
- **Reach:** whole-app blocking of the five packages above. The same event also runs BACK, a toast and a notification (`FocusAccessibilityService.kt:268-275`).
- **Buttons:** "Continue anyway" sets `temp_unblock_<pkg>` for 5 min, as often as the user likes (`ui/blocker/FocusDisruptActivity.kt:206-215, 283-300`). "Stay focused" opens the launcher and calls `finishAndRemoveTask()` (`:218-247`). "Settings" opens MainActivity, not settings (`:250-266`). `onPause` finishes the activity (`:441-445`).
- **Risks:**
  - Started with `FLAG_ACTIVITY_NEW_TASK` and the default task affinity, so it *likely* stacks on Focus's own task: "Continue anyway" then reveals Focus's Home instead of the app, and "Stay focused" removes Focus's task from Recents.
  - The 1%-alpha full-screen overlay added by the same call swallows taps for 5 s (`EnhancedBlockingManager.kt:95-139`), so the buttons may not respond at first.
  - Messages say "Instagram Reels detected" when the whole app was blocked (`:66-92`).
  - Deprecated `setFlags(FLAG_FULLSCREEN or FLAG_SHOW_WHEN_LOCKED)` (`:102-109`), `VIBRATOR_SERVICE` and `vibrate(50)` (`:113, 224`).
- **Verdict: MERGE** whole-app blocking into the guard (a rule with an `always` matcher, HOME exit, block card and passes), then **REMOVE** this activity and EnhancedBlockingManager.

### 3.14 BlockedPageActivity
- Only started by `showSocialAppBlockPage()` (`FocusAccessibilityService.kt:479-506`), which has no callers. WebView with JavaScript and a JS bridge, HTML built by string interpolation (`ui/blocker/BlockedPageActivity.kt:39-174`).
- **Verdict: REMOVE.**

### 3.15 AppLimitsActivity (+ AddLimitDialogFragment, EditLimitDialogFragment)
- Unreachable and not in the manifest. Data: Room `app_limits` plus `UsageStatsManager` daily buckets (`util/AppUsageManager.kt:18-34`; `associateBy` keeps an arbitrary bucket per app).
- Limits are never enforced: `UsageAnalyticsService.kt:146` reads `getEnabledLimits().value`, which is always null.
- Dead buttons: Bulk edit and Filter (`ui/limits/AppLimitsActivity.kt:115-123`); errors ignored (`:146-151`). "Remove" only disables the limit (`ui/dialogs/EditLimitDialogFragment.kt:75-82`). Both dialogs take lambdas in their constructors (`AddLimitDialogFragment.kt:20-22`, `EditLimitDialogFragment.kt:19-22`), which throws `Fragment.InstantiationException` on rotation or process restore. `observeForever` leak at `AppLimitsViewModel.kt:48`.
- **Verdict: REMOVE.** The guard's per-surface daily limits cover the use case; add a whole-app limit to the guard if needed.

### 3.16 UsageAnalyticsActivity
- Unreachable and not in the manifest. The per-app list is real `queryUsageStats` output, but usage access is never requested. "Opens" counts daily buckets, not launches (`ui/analytics/UsageAnalyticsViewModel.kt:120, 129`). The weekly chart uses `random()` (`:162`), and so does the hourly chart (`:185-192`). Categories come from package-name substrings (`:199-230`; anything containing "play", such as the Play Store, is "Games"). The app-detail tap is a TODO (`UsageAnalyticsActivity.kt:257-262`).
- **Verdict: REMOVE.** Re-add a real per-app usage list to Progress later if wanted.

### 3.17 SmartInsightsActivity (+ SmartInsightsViewModel, InsightsViewModel)
- Entirely made up: weekly stats (`ui/insights/SmartInsightsViewModel.kt:33-40`), fixed component scores (`:70-73`), "You're in the top 20% of Focus users!" (`:90`), goal and habit lists (`:48-63`), "+5 from yesterday" (`SmartInsightsActivity.kt:40`), "2-4 PM" peak hour (`:47`). Layout headings say "AI Productivity Score" and "AI Insights & Recommendations" (`activity_smart_insights.xml:72, 348`). InsightsViewModel exposes real Room LiveData but no screen uses it.
- **Verdict: REMOVE.**

### 3.18 ContentBlockingActivity (+ AddBlockedContentDialogFragment)
- Sample list (`ui/blocking/ContentBlockingViewModel.kt:27-63`, including a wrong TikTok package `com.tiktok.android`), fake stats (`:69-74`), fixed toggle states (`:144-150`). Every repository method is empty (`data/repository/BlockingRepository.kt:24-57`). The dialog has the constructor-lambda crash (`AddBlockedContentDialogFragment.kt:12-14`).
- **Verdict: REMOVE**, together with `BlockingRepository.kt` and `data/model/*`.

### 3.19 widget_blocking_status.xml
- Not a home-screen widget: there is no `AppWidgetProvider`, no `appwidget-provider` XML and no receiver. It is a card included in Home; see §3.5 for its static "Last Blocked" line and dead gear.
- **Verdict: FIX** (last block from Room or GuardSettings, gear → Block tab) or fold it into the Home status block. A real home-screen widget would be new work.

### 3.20 Components
- **AnimatedFocusButton:** see §3.5. **FIX** (or replace in the redesign): call `setActive()` from the click path, add `contentDescription` and `stateDescription`.
- **ColorBendsBackgroundView:** animator paused and resumed with the activity and cancelled on detach (`ui/components/ColorBendsBackgroundView.kt:176-199`). Visual only. **KEEP** (the redesign decides).

### 3.21 Services and notifications
| Item | Finding | Verdict |
|---|---|---|
| FocusAccessibilityService | Live paths: the guard (`:247`), whole-app blocking and the Chrome-only adult filter (`:257-284`, `:310-382`). Built but never called: ContentDetector, VideoContentDetector, ContentDetectionCoordinator, ScrollBlockingHandler (`:124-137`). Dead methods: `initializeComponents` (`:150-205`), `isInstagramReelsView` / `isSnapchatStoriesView` (`:387-456`), `showSocialAppBlockPage` (`:479-506`), `processNode` / `isInstagramReels` / `isYouTubeShorts` / `isVerticalScrollingContent` (`:508-624`), `redirectToSafeAppSection` and the short-video branch of `blockContentWithAction` (`:664-689`, `:700-721`; live callers only pass `"blocked_app"`), the `redirect*` helpers (`:974-1201`), `logBlockedEvent` and `blockYouTubeShorts` (`:827-847`, `:896-972`), `findNodesByClassName` (`:1203-1216`). Posts a "Focus Active" notification on every connect (`:216-223`). | FIX + trim |
| FocusMonitorService | `startForeground(specialUse)`, then logs every 60 s (`service/FocusMonitorService.kt:32-64`). The codebase never calls `stopService`, so its "protecting you" notification outlives the accessibility service. The manifest justification, "constant monitoring of running applications" (`AndroidManifest.xml:92-94`), describes work it does not do. An accessibility service does not need a foreground service to stay alive. | REMOVE |
| UsageAnalyticsService | Declared as a `specialUse` foreground service but never calls `startForeground` (`:58-61`). Usage access is never requested, so on a fresh install every query is empty. With access, it inserts one `AppUsageEvent` per app per minute containing that day's cumulative time (`:124-134`), so `SUM(usageDurationMs)` in `data/AppUsageEventDao.kt:22-26` multiplies usage and the table grows by up to (apps used today × 1,440) rows a day. Limit checks read an unobserved LiveData (`:146`). Never stopped when switching to Focus Mode. | REMOVE (or rebuild with WorkManager and suspend DAO calls) |
| Notifications (`util/NotificationHelper.kt`) | One channel, `focus_service_channel` at IMPORTANCE_DEFAULT, for the ongoing service, block alerts and limit alerts (`:53-65`), so alerts cannot be muted without hiding the service notification. No runtime `POST_NOTIFICATIONS` request anywhere, so on Android 13+ every notification is dropped until the user enables them in system settings. ID clash: 1001 and 1002 are used both by the service/blocked notifications and by limit alerts (`NotificationHelper.kt:27-28`, `UsageAnalyticsService.kt:31-32`). | FIX |
| Adult-content filter | Reads the URL only in Chrome (`FocusAccessibilityService.kt:315-341`), its keyword match hits innocent URLs ("sex" in "sussex", "adult" in "adult-education"), and `block_adult_content` has no UI (default false), so it never runs. | FIX (move domains into guard web rules for all 13 browsers, toggle under Block → Websites) or REMOVE |

---

## 4. Settings-key trace

Default SharedPreferences unless noted. "Read by blocking" means FocusAccessibilityService, the guard or a blocking helper reads it.

| Key | Written by (reachable UI) | Read by | Effect on blocking |
|---|---|---|---|
| `focus_mode` | Home button via `setCurrentAppMode` (`AppSettings.kt:121-125`); **permission screen, silently** (`AccessibilityPermissionFragment.kt:88`); preferences.xml:17 (unreachable) | `FocusAccessibilityService.kt:866` | **Yes**: strict Focus Mode for the guard |
| `current_app_mode` | Home button (`HomeFragment.kt:149`) | `FocusAccessibilityService.kt:867`, Home, `MainActivity.kt:66` | **Yes** (strict mode); also starts UsageAnalyticsService |
| Room `app_modes` | `HomeViewModel.setAppMode` | HomeViewModel only | No |
| `service_enabled` | MainActivity `:56, :77`, Home `:161`, permission screen `:85` | nobody (`AppSettings.isServiceEnabled()` has no callers) | No |
| `guard_enabled` (`focus_guard`) | Block tab switch | `GuardController.kt:158, 315` | Yes, but overridden by Focus Mode; does not cover blocked apps or the adult filter |
| `mode_<rule>`, `limit_<rule>` (`focus_guard`) | Block tab rows | `GuardController.kt:183, 204-213` | Yes (ignored in Focus Mode) |
| `passes_per_day` (`focus_guard`) | Block tab passes card | `GuardController.kt:344-354` | Yes, only through the block card |
| `pass_minutes` (`focus_guard`) | no UI (fixed at 5) | `GuardSettings.grantPass` | Yes |
| `nudge_minutes`, `show_feedback` (`focus_guard`) | Block tab | `GuardController.kt:316, 343` | Yes |
| `blocked_apps_set` | Settings → Apps | `FocusAccessibilityService.kt:257` | **Yes**, always on; ignores pause and Focus Mode |
| `blocking_action` | none (preferences.xml:45-53 unreachable); a startup migration forces `close_player` (`AppSettings.kt:632-645`) | `FocusAccessibilityService.kt:754` (blocked apps, adult filter); Home label | Read, but stuck at the default |
| `smart_blocking` | preferences.xml only | nobody | No |
| `blocking_intensity` | preferences.xml only | nobody (AppSettings has a separate, also unread, `blocking_aggressiveness`) | No |
| `schedule_start_*`, `schedule_end_*`, `schedule_days` | ScheduleConfigDialog (unreachable) | nobody | No |
| `schedule_focus_mode`, `focus_schedule` | preferences.xml only | nobody | No |
| `timer_length`, `short_break_length`, `long_break_length` | Settings dialogs | the same dialogs only | No; Timer ignores them |
| `motivation_quotes_enabled`, `break_reminders_enabled` | Settings dialogs | the same dialogs only | No |
| `break_reminders`, `break_interval`, `notification_style`, `whitelist_*`, `gaming_apps_blocking`, `block_news_feeds`, `block_shopping_apps`, `auto_detect_social_apps` | preferences.xml only | nobody | No |
| `show_block_notifications` | none (preferences.xml:185-190 unreachable) | `FocusAccessibilityService.kt:811` | Read, stuck at `true` |
| `block_adult_content` | none (preferences.xml:121-126 unreachable; the ContentBlocking switch is a no-op) | `FocusAccessibilityService.kt:258` | Read, stuck at `false`, so the filter never runs |
| `usage_analytics_enabled` | none (preferences.xml uses a different key, `usage_analytics`) | `MainActivity.kt:70`, `HomeFragment.kt:209` | Starts UsageAnalyticsService (default true) |
| `temporary_unblock_enabled`, `temporary_unblock_duration` | none | `FocusDisruptActivity.kt:270-287` | Defaults: on, 5 min |
| `temp_unblock_<pkg>` | FocusDisrupt "Continue anyway" | `FocusAccessibilityService.kt:269` | Yes, unlimited |
| `haptic_feedback_enabled` | none | `FocusAccessibilityService.kt:787` | Default true |
| `overlay_blocking_enabled`, `ui_traversal_enabled`, `gesture_injection_enabled` | none | `EnhancedBlockingManager.kt:329-339` | All default true |
| `content_reels`, `content_shorts`, `content_explore`, `app_*` | preferences.xml only | `AppSettings.shouldBlockContentType` (no callers), `isAppMonitored` (Home label only) | No |

---

## 5. False or misleading claims

### 5a. Visible in the current build
| Claim | Where | Reality |
|---|---|---|
| "127 Blocked Today", "2h 45m Focus Time", "7 Day Streak", "85% Productive" | Home (`HomeFragment.kt:186-189`; XML `fragment_home.xml:201, 245, 298, 342`) | Constants, re-applied on every resume |
| "Last Blocked: Instagram Reels • 2 min ago" | Home card (`widget_blocking_status.xml:181`) | Static text |
| "Monitoring: Instagram, YouTube, Snapchat, TikTok, Facebook" | Home card (`HomeFragment.kt:101-113`) | Legacy defaults; not what the guard watches; shown even if not installed |
| "Player Only Mode (Active)" | Home card (`HomeFragment.kt:81`) | Describes only the legacy path; the setting cannot be changed |
| Gear: "Opening blocking settings..." | Home card (`HomeFragment.kt:116-120`) | Opens nothing |
| "Normal Mode activated! Monitor your digital habits and get insights" | Home toast (`HomeFragment.kt:157`) | No insights screen is reachable, usage access is never requested, and the guard keeps blocking |
| "3.5 Hours Focused", "5 Sessions Completed", "12 Distractions Blocked" | Timer (`TimerViewModel.kt:14, 19, 24`) | Constants |
| "Block Distractions" button | Timer (`TimerViewModel.kt:99-105`) | Adds 1 to the displayed counter, blocks nothing |
| "View Progress", settings icon | Timer (`TimerViewModel.kt:107-113`) | Do nothing |
| Weekly focus time, streak, best day, longest session, distractions blocked, 7-day chart | Progress (`ProgressViewModel.kt:10-35`, `ProgressFragment.kt:83-87`) | Constants |
| "Timer Length 25 minutes" etc. + "Timer length updated" | Settings (`SettingsFragment.kt:105-154`, `fragment_settings.xml:91, 145, 199`) | Saved, never used; labels never change |
| "Websites: Block distracting websites" | Settings (`SettingsFragment.kt:156-158`) | Toast only (the real website rules are on the Block tab) |
| "Schedules: Schedule focus times" | Settings (`:192-194`) | Toast only |
| "Motivation Quotes", "Break Reminders" + "…enabled" toasts | Settings (`:160-190`) | Saved, never used |
| "Log Out … Your data will be saved", "Logged out successfully" | Settings (`:196-215`) | There is no account; the app just closes |
| "Focus activated! Distracting content like reels and shorts will now be blocked" | Permission screen (`AccessibilityPermissionFragment.kt:91-93`) | Also switches on strict Focus Mode without saying so |
| "Look for 'Focus Blocker'" | Permission screen (`:195-227`, `:276`) | Android lists the service as "Focus" |
| "Check the app logs for detailed troubleshooting information" | Permission screen (`:345-347`) | Users cannot read logcat |
| "Protection is paused · Nothing is blocked until you switch it back on" | Block tab (`guard.xml:26, 29`) | Focus Mode still blocks every surface (`GuardController.kt:157-158`); blocked apps still block (`FocusAccessibilityService.kt:257-276`) |
| Surface label "Allowed" / "Chats only" / "N min/day" | Block tab (`BlockFragment.kt:127-136`) | Ignored while Focus Mode is on |
| "<Surface> blocked · Focus Mode" | Block card (`GuardController.kt:349`) | Shown to users who never turned Focus Mode on (finding 1) |
| "Focus is protecting you from distractions" (ongoing) | Notification (`strings.xml:81`, `FocusMonitorService.kt:36-47`) | Stays after the guard is paused or the accessibility service is turned off |
| "Two Powerful Modes: Monitor & Focus" | Onboarding (`OnboardingActivity.kt:35-41`) | Monitor mode has no visible output |
| "Instagram Reels detected", "YouTube Shorts detected", … | FocusDisrupt (`FocusDisruptActivity.kt:66-92`) | Shown when the whole app is blocked, not for Reels/Shorts |

### 5b. In unreachable code (they become false claims if someone wires the screens up)
- `preferences.xml:28` "Use AI-powered content detection for better blocking accuracy": no AI, and no code reads `smart_blocking`. Same file: "Blocking Intensity" (`:31-37`), "Test Blocking Action" (`:62-66`), auto-detect and gaming apps (`:80-92`), news and shopping (`:128-140`), schedules and break interval (`:148-177`), notification style (`:192-200`), whitelist (`:202-214`), export and reset (`:223-233`) have no implementation.
- SmartInsights: "AI Productivity Score" (`activity_smart_insights.xml:72`), "AI Insights & Recommendations" (`:348`), "You're in the top 20% of Focus users!" (`SmartInsightsViewModel.kt:90`), "↗ +5 from yesterday" (`SmartInsightsActivity.kt:40`), habit progress such as "18/21 days" (`activity_smart_insights.xml:427`).
- UsageAnalytics: random weekly and hourly charts (`UsageAnalyticsViewModel.kt:162, 185-192`); "opens" are daily buckets (`:120, 129`).
- ContentBlocking: sample blocklist and stats (`ContentBlockingViewModel.kt:27-74`).
- AppLimits: "Time saved" is actually "limit minus usage" (`AppLimitsActivity.kt:157-161`); "Remove" only disables (`EditLimitDialogFragment.kt:75-82`).
- Unused strings: `onboarding_page3_description` "Block … adult content, and time-wasting apps automatically", `feature_*` strings (`strings.xml:23-36, 94-108`).
- Manifest foreground-service justifications seen by Play reviewers: "constant monitoring of running applications" (`AndroidManifest.xml:94`) and "enforce limits in Normal Mode" (`:105`); neither happens.
- Accessibility disclosure (`strings.xml:7`) names 8 apps; the service also reads Reddit, Threads and Pinterest (scroll counting) and any app on the blocked list. Worth adding for an accurate disclosure.

---

## 6. Duplicated and contradicting features

| Feature | Copies today | Keep |
|---|---|---|
| Master on/off | Block tab switch (`guard_enabled`) · Home Focus button · hidden switch-on in the permission screen · `service_enabled` (no reader) · ContentBlocking master switch (no-op) · preferences `service_enabled` / `focus_mode` | Block switch = "protection on/paused"; Home button = "Focus Mode (strict)", shown on both tabs |
| Focus Mode storage | `focus_mode` · `current_app_mode` · Room `app_modes` | One key |
| "Focus" sessions | Timer stopwatch · Settings timer lengths · Settings "Schedules" toast · ScheduleConfigDialog · preferences `schedule_focus_mode` | Timer as a real timed Focus Mode (§8 #8) |
| Block counts | GuardSettings `blocked_*` (Block tab) · Room `blocked_content_events` (StatsFragment, HomeViewModel) · constants in Home, Timer, Progress, SmartInsights, ContentBlocking | GuardSettings for today, Room for history |
| Daily time limits | Guard per-surface limits (enforced) · AppLimitsActivity (not enforced) · UsageAnalyticsService limit alerts (never fire) | Guard |
| Whole-app blocking | Settings → Apps list (enforced) · guard rules `tiktok.app` / `tiktok_trill.app` "Whole app" · ContentBlocking list (fake) · preferences gaming/shopping switches | One list on the Block tab, enforced by the guard |
| Temporary allowance | Guard passes (3/day × 5 min) · FocusDisrupt "Continue anyway" (unlimited × 5 min) | Passes |
| Block feedback | Guard block card · FocusDisruptActivity · BlockedPageActivity · invisible 5-second overlay · toasts · "Content Blocked" notifications | Block card + scroll nudge |
| Website blocking | Guard web rules (Block tab, 13 browsers) · adult filter (Chrome only, no UI) · Settings "Websites" toast · ContentBlocking websites (fake) | Guard; fold adult domains into guard web rules |
| Statistics | Progress (fake) · StatsFragment (real, unreachable) · UsageAnalytics · SmartInsights · Home grid | Progress, with real data |
| Settings | SettingsFragment cards · preferences.xml | SettingsFragment |
| "Monitored apps" | Home card (legacy keys) · Block tab app list (guard rules) | Block tab |

**Screens that contradict each other**
- Home "Tap to activate Focus Mode" while the block card says "· Focus Mode" (finding 1).
- Block tab "Protection is paused · Nothing is blocked" while blocked apps and Focus Mode keep blocking.
- Blocked today: Home 127, Timer 12, Progress 12, Block tab real count. Streak: Home 7, Progress 5.
- Settings "Timer Length 25 minutes" while the Timer counts up from 00:00:00.
- Ongoing notification "protecting you" while the Block tab says protection is off or paused.

---

## 7. Cross-cutting crash, lifecycle and platform risks

| Risk | Where | Impact |
|---|---|---|
| DialogFragments with constructor lambdas | `AddLimitDialogFragment.kt:20-22`, `EditLimitDialogFragment.kt:19-22`, `AddBlockedContentDialogFragment.kt:12-14` | `Fragment.InstantiationException` on rotation or restore (today unreachable) |
| `observeForever` never removed; VM not lifecycle-owned | `HomeViewModel.kt:84, 88, 107` (+ `HomeFragment.kt:32-34`), `AppLimitsViewModel.kt:48` | Leak per Home view; `observeForever` on IO throws (caught) |
| `.value` on unobserved Room LiveData | `UsageAnalyticsService.kt:146`, `FocusRepository.kt:191-194` | Always null/empty |
| UTC day boundaries | `BlockedContentEventDao.kt:56-60`, `AppUsageEventDao.kt:19-26` (`DATE(timestamp/1000,'unixepoch') = DATE('now')`) | "Today" is the UTC day (in India, 00:00-05:30 counts as yesterday); disagrees with GuardSettings' local days |
| Unscoped coroutine | `BlockedAppsFragment.kt:52` | Work continues after the user leaves |
| One-shot events in LiveData | `SettingsViewModel.kt:9-38` | Dialogs reopen on their own |
| Navigation in `onCreate` on every creation | `MainActivity.kt:54-62` | Duplicate back-stack entries after rotation or restore |
| Throttle never updated | `FocusAccessibilityService.kt:58, 264-265` | Per-event toasts, notifications, Room rows |
| Touch-eating overlay + random gestures | `EnhancedBlockingManager.kt:95-139, 204-280` | Taps swallowed for 5 s; random swipes on screen |
| Services never stopped | no `stopService` call anywhere | Orphan FGS notification; analytics keeps polling |
| Missing permission flows | `POST_NOTIFICATIONS` (no runtime request), `PACKAGE_USAGE_STATS` (never requested), device admin (never requested) | Notifications silently dropped on 13+; usage features empty; lock-screen action falls back to BACK |
| Unneeded or policy-sensitive declarations | `BIND_ACCESSIBILITY_SERVICE` uses-permission (`AndroidManifest.xml:7-8`, cannot be granted), `SYSTEM_ALERT_WINDOW` (`:9`, overlays use `TYPE_ACCESSIBILITY_OVERLAY`), `QUERY_ALL_PACKAGES` (`:17`, needs a Play declaration; makes `<queries>` redundant) | Review friction |
| Background activity starts | All launches come from the accessibility service (exempt) or from foreground activities | No issue found; see §3.13 for FocusDisrupt's task affinity |
| Edge-to-edge (targetSdk 35) | No inset handling anywhere (0 uses of insets listeners, `fitsSystemWindows`, `enableEdgeToEdge`); the `android:statusBarColor` / `navigationBarColor` theme items (`values/themes.xml`, `guard.xml:18-19`) are ignored on Android 15 | Content under the status and navigation bars. Hand to the redesign |
| Predictive back at targetSdk 36 | `OnboardingActivity.kt:196-203`, `SplashActivity.kt:94-97`, `BlockedPageActivity.kt:179-182` | `onBackPressed` overrides stop being called |
| Deprecated APIs (still working on 34-36) | `overridePendingTransition` (`SplashActivity.kt:89`, `OnboardingActivity.kt:190`), `systemUiVisibility`, `FLAG_FULLSCREEN`/`FLAG_SHOW_WHEN_LOCKED`, `VIBRATOR_SERVICE`, `getInstalledApplications(int)`, multi-line Toasts (cut to 2 lines on 31+) | Replace when touched |
| `killBackgroundProcesses` | `BlockingActionHandler.kt:81-116` | Cannot kill the foreground app; "close app" mostly just goes Home |
| Dead layouts still compile | `fragment_home_old/backup/enhanced.xml` and layouts of unreachable screens generate ViewBinding classes | Drawable or id renames in the redesign must keep them building until deleted |
| Unused dependencies | Compose BOM, ui, material3, activity-compose (`app/build.gradle:84-89`, 0 usages); `dataBinding true` with no `<layout>` files (`:59`) | APK size, build time |

Unit tests exist only for the guard engine (`app/src/test/.../guard/*`); nothing covers the UI or the legacy blocking path.

---

## 8. The 10 highest-impact fixes (priority order)

1. **One honest Focus Mode.**
   Stop the hidden activation, store Focus Mode in one key and show it wherever blocking is configured.
   - `ui/AccessibilityPermissionFragment.kt:85-93`: delete the `focus_mode` write; reword the toast.
   - `util/AppSettings.kt:107-125`: single `isFocusModeActive()`; stop writing `focus_mode` in `setCurrentAppMode`.
   - `service/FocusAccessibilityService.kt:865-868`: read only that.
   - `FocusApplication.kt`: one-time migration, remove `focus_mode` when `current_app_mode != "focus"`.
   - `ui/block/BlockFragment.kt:76-88` + `res/values/guard.xml:25-30`: banner "Focus Mode is on: everything below is blocked, passes off"; pause text that is true (or make pause also cover blocked apps).
   - `ui/home/HomeFragment.kt`: read the same flag; drop "Normal Mode" wording.
2. **Replace fake numbers with real ones on Home and Progress.**
   - `HomeFragment.kt:185-189`: delete. Bind "Blocked today" to `GuardSettings.blockedToday()` (same number as the Block tab); remove Streak and Productive until defined.
   - `HomeViewModel.kt:72-115`: create with `by viewModels()`, observe on the main thread, no `observeForever`.
   - `widget_blocking_status.xml:146-189`: last block from Room's newest `blocked_content_events` row; gear navigates to `R.id.navigation_block`.
   - `ui/progress/ProgressViewModel.kt`, `ProgressFragment.kt:83-87`: port `StatsViewModel` queries (`getBlockCountForPeriod`, `getAppStatsForPeriod`, `getContentTypeStatsForPeriod`) into a 7-day view; delete `ui/stats/*`.
   - `data/BlockedContentEventDao.kt:56-60`: query with local-day `Date` bounds instead of `DATE('now')`.
3. **Make Settings truthful and useful.**
   - `ui/settings/SettingsFragment.kt`, `res/layout/fragment_settings.xml`: remove Websites (or link to the Block tab's Websites section), Schedules, Motivation Quotes, Break Reminders and Log Out. Keep timer lengths only if fix 8 uses them, and bind their labels (`:91, 145, 199`) to stored values.
   - Add the switches the service reads today: block notifications (`show_block_notifications`), haptics, adult filter (or drop it, §3.21).
   - `ui/settings/SettingsViewModel.kt`: replace LiveData events with direct calls.
   - Delete `res/xml/preferences.xml` and `ui/settings/ScheduleConfigDialog.kt`.
4. **Fix whole-app blocking, then move it into the guard.**
   - `FocusAccessibilityService.kt:257-276`: record `lastBlockTime`; run one strategy; one toast, notification and Room row per incident, not per event.
   - `blocking/EnhancedBlockingManager.kt:95-139, 204-280, 322-341`: remove the full-screen touch blocker and random gesture injection (defaults in `AppSettings.kt:483-505`).
   - Target design: blocked apps become guard rules (`always` matcher, HOME exit, block card, passes, respects pause); then delete `FocusDisruptActivity`, `EnhancedBlockingManager`, `BlockingActionHandler` and `FocusDeviceAdminReceiver`.
   - `ui/settings/BlockedAppsFragment.kt:66`: allow `FLAG_UPDATED_SYSTEM_APP` so YouTube and Chrome can be selected; add a loading state and search; move the list to the Block tab.
5. **Repair the permission flow.**
   - `AccessibilityPermissionFragment.kt:262-295`: always open Settings (remove the 3-tap lock); show troubleshooting in a dialog (`:238-257`, `:300-351`).
   - `AndroidManifest.xml:74-84`: add `android:label="@string/accessibility_service_label"`, or change every "Focus Blocker" text to "Focus".
   - `AccessibilityPermissionFragment.kt:100`: `popBackStack()` or `popUpTo(navigation_permission_accessibility, inclusive)`, returning to the screen that opened it.
   - `ui/MainActivity.kt:54-62`: only when `savedInstanceState == null`.
6. **Request and organise notifications.**
   - Ask for `POST_NOTIFICATIONS` on Android 13+ during onboarding or the permission step (`OnboardingActivity.kt`, `AccessibilityPermissionFragment.kt`).
   - `util/NotificationHelper.kt:26-65`: separate channels (service at LOW, block alerts at LOW and opt-in); unique IDs (clash with `UsageAnalyticsService.kt:31-32`).
   - `FocusAccessibilityService.kt:216-223`: drop or silence the "Focus Active" notification on every connect.
7. **Retire the two background services.**
   - Delete `service/FocusMonitorService.kt` and its start (`FocusAccessibilityService.kt:230-238`) and manifest entry (`AndroidManifest.xml:86-95`). If a persistent notification is wanted, post it from the accessibility service and cancel it in `onDestroy` (`:879-894`).
   - Delete `service/UsageAnalyticsService.kt`, its starts (`MainActivity.kt:65-80`, `HomeFragment.kt:208-213`) and manifest entry (`:97-106`). Re-introduce usage analytics later with a usage-access prompt, WorkManager and de-duplicated rows.
8. **Make the Timer a real focus session, or remove the tab.**
   - `ui/timer/TimerViewModel.kt`, `TimerFragment.kt`: countdown from `timer_length`; Start turns Focus Mode on until a persisted end time; ongoing notification with time left; auto-off at the end; store sessions in Room for Progress.
   - Remove "Block Distractions" (`TimerViewModel.kt:99-105`); wire "View Progress" and the settings icon to navigation (`TimerFragment.kt:42-55`).
   - `FocusAccessibilityService.kt:865-868`: Focus Mode = manual flag OR session active.
9. **Delete unreachable screens and dead code** (full list in §9). This removes most false claims at their source, cuts the code the redesign has to keep compiling, and shrinks the APK (Compose, dataBinding).
10. **Lifecycle and accessibility cleanup.**
    - `HomeFragment.kt:32-34`: `by viewModels()`.
    - `BlockedAppsFragment.kt:52`: `viewLifecycleOwner.lifecycleScope`.
    - `SplashActivity.kt:71-73`: cancel the runnable in `onDestroy` (or fix 3.1).
    - `AnimatedFocusButton.kt:91-95, 448-461`: sync animation with state; add content and state descriptions.
    - `BlockFragment.kt:48-53`: drop the `isPressed` check.
    - Replace `onBackPressed` overrides with `OnBackPressedDispatcher` before raising targetSdk to 36.

---

## 9. Delete list (dead code)

All paths under `app/src/main/`.

**Screens and their helpers**
- `java/.../ui/limits/` (AppLimitsActivity, AppLimitsViewModel, AppLimitsAdapter), `ui/dialogs/AddLimitDialogFragment.kt`, `ui/dialogs/EditLimitDialogFragment.kt`, `res/layout/activity_app_limits.xml`, `dialog_add_limit.xml`, `dialog_edit_limit.xml`, `item_app_limit.xml`, `util/AppUsageManager.kt`
- `ui/analytics/` (UsageAnalyticsActivity, UsageAnalyticsViewModel, AppUsageAdapter), `res/layout/activity_usage_analytics.xml`, `item_app_usage.xml`
- `ui/insights/` (SmartInsightsActivity, SmartInsightsViewModel, InsightsViewModel), `res/layout/activity_smart_insights.xml`, `data/model/Goal.kt`, `data/model/WeeklyStats.kt`
- `ui/blocking/` (ContentBlockingActivity, ContentBlockingViewModel, BlockedContentAdapter), `ui/dialogs/AddBlockedContentDialogFragment.kt`, `data/repository/BlockingRepository.kt`, `data/model/BlockedContent.kt`, `BlockingStats.kt`, `CategorySettings.kt`, `res/layout/activity_content_blocking.xml`, `dialog_add_blocked_content.xml`, `item_blocked_content.xml`
- `ui/blocker/BlockedPageActivity.kt`, `res/layout/activity_blocked_page.xml`, manifest `:108-113`
- `ui/stats/` (after merging into Progress), `res/layout/fragment_stats.xml`
- `ui/settings/ScheduleConfigDialog.kt`, `res/layout/dialog_schedule_config.xml`, `res/xml/preferences.xml`
- `ui/home/HomeFragment_new.kt`, `res/layout/fragment_home_old.xml`, `fragment_home_backup.xml`, `fragment_home_enhanced.xml`

**Legacy detection and blocking (never invoked)**
- `detection/` (ContentDetectionCoordinator, VideoContentDetector, `model/*`), `blocking/OverlayBlockingManager.kt`, `blocking/ScrollBlockingHandler.kt`, `util/ContentDetector.kt` (these plus `data/temp/*`, `data/model/*` and `BlockingRepository.kt` total about 2,300 lines)
- In `service/FocusAccessibilityService.kt`: `:75-114` (constants used only by dead code), `:124-137` (detectors that are built but never called), `:150-205`, `:384-659`, `:664-689`, the short-video branch `:700-721`, `:827-847`, `:896-1216`. Keep `:722-733` (the branch blocked apps use) until fix 4 lands.
- After fix 4: `blocking/EnhancedBlockingManager.kt`, `ui/blocker/FocusDisruptActivity.kt`, `util/BlockingActionHandler.kt`, `receiver/FocusDeviceAdminReceiver.kt`, `res/xml/device_admin.xml`

**Data and settings**
- `data/temp/*` (TempDatabase, TempEventDao, TempEvent, TempConverters), `data/BlockedAppCount.kt`, `BlockedContentTypeCount.kt`, `CountResult.kt`
- Room `app_modes` table usage in `HomeViewModel` / `FocusRepository` (needs a migration if the table is dropped)
- AppSettings members whose only readers are dead code or that nothing reads: `service_enabled` (`:93-102`) and its writers; `video_detection_*`, `counter_scrolling_enabled`, `app_redirect_enabled`, `shouldBlockContent`, per-app `*_blocked` flags (`:313-416`); `clearUserSession` (`:467-475`); custom blocklist (`:565-583`); `blocking_aggressiveness` (`:588-594`); motivation-quote and break-reminder keys (`:448-462`).
- After fix 2: `isAppMonitored`, `shouldBlockContentType`, `isKnownPackage`, content/explore/`app_*` keys and the smart-limits/insights/filtering/notification-control flags (`:134-246`, `:255-265`). After fix 7: `isUsageAnalyticsEnabled` (`:130-132`). After fix 4: enhanced-strategy flags (`:483-513`), temporary unblock and disruption cooldown (`:518-560`), `blocking_action` (`:302-311`, `:632-670`). After fix 8 decides: timer and break lengths (`:421-443`). Keep `showBlockNotifications` (`:251-253`) and `haptic_feedback_enabled` (`:596-602`), which the service reads.
- `MainActivity.kt:145-219`, `OnboardingActivity.kt:146-161, 205-219`, unused imports `HomeFragment.kt:18-21`

**Build**
- `app/build.gradle:84-89` (Compose), `:59` (`dataBinding true`)
