# The Android app: how it works and what we learned

This is a summary of a static analysis of the Android version of Focus, written for the iOS port. The analysis read the source (233 files under `app/src/main`, about 23k lines of Kotlin and XML) but did not build or run it, so the behaviour of Instagram, YouTube and the other target apps was not observed. **[U]** marks claims that were inferred from the code or that depend on OS or third-party behaviour. What iOS allows instead is in [RESEARCH.md](RESEARCH.md).

Path abbreviations: `J/` = `app/src/main/java/com/aryanvbw/focus/`, `R/` = `app/src/main/res/`, `M` = `app/src/main/AndroidManifest.xml`. Line numbers refer to the analysed version.

## 1. What the Android app does

| | |
|---|---|
| App | "Focus", tagline "Your time is only yours", package `com.aryanvbw.focus` |
| Version analysed | 2.0.7 (versionCode 9); minSdk 26, targetSdk 35, compileSdk 36 |
| Stack | Kotlin 2.1.20, Room 2.8.4, ViewBinding, MPAndroidChart 3.1.0 |
| Network | No `INTERNET` permission, so nothing can leave the device |

Focus is meant to stop mindless scrolling. Its main targets are YouTube Shorts and Instagram Reels, plus Snapchat Stories, TikTok, Facebook Reels and Stories, Twitter/X "For You", and adult sites in browsers. It works through an Android `AccessibilityService` that reads the screens of other apps. One large animated button on Home (`J/ui/components/AnimatedFocusButton.kt`) switches between two modes.

**The two modes.** The mode is the SharedPreferences key `current_app_mode`, `"normal"` (default) or `"focus"` (`J/util/AppSettings.kt:114-125`). Only the Home button changes it; no schedule or timer ever does. A second copy in the Room table `app_modes` is written and never read.

The README and the code disagree in several places:

| README claim | What the code does |
|---|---|
| Normal Mode blocks Reels while Instagram stays usable | Normal Mode blocks no content: `shouldBlockContent()` returns `false` (`J/util/AppSettings.kt:338-349`) |
| Focus Mode completely blocks Instagram, TikTok and YouTube | Focus Mode blocks only screens that the detectors classify as reels, shorts, stories or explore, in the known apps. Whole-app blocking exists only for apps ticked in Blocked Apps, in either mode |
| A branded blocking page | `BlockedPageActivity` is never launched; the live interstitial is `FocusDisruptActivity` |
| A timer or schedule for automatic activation | No scheduler exists; the Timer tab is a count-up stopwatch with fake stats |
| Daily time limits and reminders | The limits screen is unreachable and the reminder path never fires (B-02) |
| Adult-site filter with domain and keyword filtering | Chrome only, and no UI can turn it on (B-08) |
| Notification control | Not implemented |

**Behaviour matrix** (`J/service/FocusAccessibilityService.kt:234-345`, `J/util/AppSettings.kt`):

| Aspect | Normal Mode (default) | Focus Mode |
|---|---|---|
| Entered by | Default; Home button off | Home button on |
| Detectors run on the known apps | Yes, and the results are discarded | Yes |
| Reels, Shorts, Stories, Explore | Not blocked | Blocked when detected (Spotlight is never detected) |
| Apps in Blocked Apps (`blocked_apps_set`) | Blocked | Blocked |
| Adult-site filter | Only if `block_adult_content` is set, and no UI sets it | Same |
| Usage tracking | `UsageAnalyticsService` polls `UsageStatsManager` every 60 s and writes `app_usage_events` | Keeps running if already started |
| App limits | Notification path only, which never fires | Same |
| Home status card | Same text in both modes | Same |
| Blocked-event log | Rows for blocked apps and adult sites | Plus reels, shorts, stories and explore events |

**The 6 hard-coded packages** (`J/util/AppSettings.kt:57-64`): `com.instagram.android`, `com.google.android.youtube`, `com.snapchat.android`, `com.zhiliaoapp.musically` (TikTok), `com.facebook.katana`, `com.twitter.android`.

After the user grants Accessibility, the permission screen sets only the legacy `focus_mode` flag and shows "Focus activated! Distracting content like reels and shorts will now be blocked" while the app stays in Normal Mode (B-16).

## 2. The accessibility pipeline

This is the only working core of the Android app. The README describes it as service (300 ms throttle) → `ContentDetectionCoordinator` → `EnhancedBlockingManager` → `ScrollBlockingHandler` → `BlockingActionHandler`. The steps below are what the code actually does.

1. **Service** (`J/service/FocusAccessibilityService.kt`, 1290 lines, roughly 700 of them unreachable; config `R/xml/accessibility_service_config.xml`). It listens to `typeWindowStateChanged | typeWindowContentChanged` with `flagReportViewIds | flagIncludeNotImportantViews`, `canRetrieveWindowContent=true` and `notificationTimeout=100` ms. There is no `packageNames` filter, so it receives events from every app, and no `canPerformGestures`, so gesture injection cannot work (B-01). On connect it posts "Focus Active" and starts `FocusMonitorService`.
2. **Per event** (`onAccessibilityEvent`, `:234-345`, all on the main thread). It reads the package and fetches `rootInActiveWindow`, an IPC for every event of every app, before any filter. A package blocked less than 300 ms ago is skipped. Then three branches run in order:
   - **[A] Known app** (`isAppMonitored`): run the coordinator. Block only if the result says so and `shouldBlockContent` is true, which happens only in Focus Mode. A temporarily unblocked package returns here. Otherwise run `EnhancedBlockingManager`, then the coordinator's own action; if that reports success, record the time, insert a `blocked_content_events` row and post a notification.
   - **[B] Blocked app** (`blocked_apps_set`, any mode): unless temporarily unblocked, run `EnhancedBlockingManager`, then the blocking action, an event row, haptics, a toast and a notification. This branch never sets the 300 ms skip (B-14).
   - **[C] Adult filter:** browsers only, and only if `block_adult_content` is on.
3. **Coordinator** (`J/detection/ContentDetectionCoordinator.kt`) runs two detectors and merges the results. The video detector never sets a confidence (it stays 0.0, `J/detection/model/VideoDetectionResult.kt:16`), so the high-confidence branches are dead (B-06). In practice: both detectors fire → `COMBINED`, with strategy `SCROLL_BLOCKING` if the video result has scrolling, else `BACK_NAVIGATION`; only the legacy detector fires → `BACK_NAVIGATION`; only the video detector fires → no block. `BACK_NAVIGATION` is a placeholder that logs and returns `true` without pressing anything (`:259-268`, B-05).
4. **Detectors.** The legacy `J/util/ContentDetector.kt` is the effective one. `J/detection/VideoContentDetector.kt` adds a scroll analysis: a scrollable `RecyclerView`, `ListView` or `ScrollView` taller than 1.2 × its width and 500 px, containing a video view (at least 200 × 300 px) or text such as "video", "play" or "reel", which is very permissive. Text lookups use `findAccessibilityNodeInfosByText`, which matches case-insensitive substrings of the text and the content description; ids are full view ids searched with `findAccessibilityNodeInfosByViewId`. The first match wins.

The important identifiers in the legacy detector:

| App | Type | Main signals |
|---|---|---|
| Instagram | `reels` | Text or description containing "reel", or exact text "Reels"; ids `reels_tray`, `reel_viewer_container`, `clips_tab`, `clips_tab_button`; a WebView URL containing `instagram.com/reel`; a scrollable list with video indicators plus "reel" text or the trio `like_button`, `comment_button`, `share_button` |
| | `stories` | Text containing "story"; ids `stories_tray`, `story_viewer_container` |
| | `explore` | Ids `explore_grid`, `explore_container` |
| YouTube | `shorts` | Text containing "shorts" or exact "Shorts"; ids `shorts_container`, `shorts_shelf`, `shorts_tab`; a WebView URL containing `youtube.com/shorts` or `youtu.be/shorts`; a vertical scroll container with "shorts" text or more than one player; ids `like_button`, `dislike_button`, `comment_button`, `share_button` together with at least 3 clickable sibling buttons |
| | `explore` | Id `explore_entry_point`, exact text "Explore", or id `results` (the search results) |
| Snapchat | `stories`, `explore` | Text "story" or id `stories_container`; text "discover" or id `discover_container` |
| TikTok | `shorts` | Ids `feed_video` or `video_container` (the code assumes all TikTok content is distracting) |
| Facebook | `reels`, `stories` | Text "reel" or id `reels_container`; text "story" or id `stories_container` |
| Twitter/X | `explore` | Exact text "For You" or id `explore_container` |

5. **`EnhancedBlockingManager`** (`J/blocking/EnhancedBlockingManager.kt`) acts only for the five short-form packages, so Twitter/X and other blocked apps get nothing from it. Its strategies run in this order:
   1. Launch the `FocusDisruptActivity` interstitial, at most once every 3 s.
   2. Add a full-screen `TYPE_ACCESSIBILITY_OVERLAY` (alpha 0.01) that swallows every touch for 5 s (B-20).
   3. Walk the whole tree: counter-scroll every scrollable node and run `ACTION_COLLAPSE` on "video-related" nodes. The match list includes `RecyclerView`, so nearly every list matches.
   4. Pick one of three random gestures: Back, a random swipe, or an upward swipe. Only Back works without `canPerformGestures`, so about one trigger in three ends in a real back press.
6. **`ScrollBlockingHandler`** (`J/blocking/ScrollBlockingHandler.kt`) runs only for `COMBINED` results with scrolling. Reachable strategies: Instagram clicks `tab_home` or `navigation_home`, Snapchat clicks `camera_tab` or `tab_bar_camera_option`, both falling back to Back; YouTube and TikTok get a 600 ms overlay over the first scroll container; anything else (for example Facebook) gets a real Back. The confidence-based swipe strategies are dead (B-06).
7. **`BlockingActionHandler`** (`J/util/BlockingActionHandler.kt`). Reels, shorts, stories and spotlight always use `close_player`: one `GLOBAL_ACTION_BACK`, at most once per second. Explore, blocked apps and adult sites use `blocking_action`, which has no UI and stays `close_player`. The other actions are `close_app` (the Home intent plus `killBackgroundProcesses`) and `lock_screen` (`DevicePolicyManager.lockNow()`, but nothing ever asks for Device Admin, B-22). After an action the user gets a 50 ms vibration, a toast "Focus: <msg>" and a 3 s notification.

**Temporary unblock** ("Continue Anyway" on the interstitial): `temp_unblock_<package>` is set to now + 5 min (`temporary_unblock_duration`, default 300000 ms, no UI). Until then the service returns early for that package and skips every rule, not only the content rule (B-18). The button label hard-codes "5 min".

What really happens:

| Situation | Result |
|---|---|
| Focus Mode; reels, shorts, stories or explore detected in Instagram, YouTube, TikTok, Snapchat or Facebook | Interstitial (at most 1 per 3 s), 5 s touch-eating overlay, counter-scroll, random gesture (1 in 3 is Back), then the scroll-handler step or the placeholder; an event row and a notification |
| Focus Mode; explore detected in Twitter/X | Nothing is blocked, but an event is logged and a notification shown (B-05) |
| Any mode; app in Blocked Apps | Short-form apps: interstitial and strategies, then Back. Other apps: one Back (1 s cooldown) plus feedback, no interstitial. An event row every time |
| Any mode; adult keyword in Chrome's URL bar, flag on | One Back and an `adult_content` event |
| Normal Mode, anything else | Detectors run; results discarded |

Cooldowns and timers:

| Value | Where | Meaning |
|---|---|---|
| 100 ms | `accessibility_service_config.xml` | Minimum gap between events of the same type |
| 300 ms | `FocusAccessibilityService.kt:54` | Per-package skip after a counted block |
| 1000 ms | `BlockingActionHandler.kt:27` | Minimum gap between Back presses |
| 3000 ms | `EnhancedBlockingManager.kt:37` | Minimum gap between interstitials |
| 5000 ms | `EnhancedBlockingManager.kt:132` | Full-screen overlay lifetime |
| 600 ms | `ScrollBlockingHandler.kt:361` | Bounded overlay lifetime |
| 3000 ms | `NotificationHelper.kt:138` | Temporary notification timeout |
| 300000 ms | `AppSettings.kt:526` | Default temporary unblock (5 min) |
| 60 s | `UsageAnalyticsService`, `FocusMonitorService` | Polling and heartbeat |

**Reliability.** The rules match English strings and hard-coded view ids, so non-English UIs will not match [U]. Several signals exist on every screen of the target app (the Reels tab button `clips_tab`, YouTube's "Shorts" tab label, "story" text in the home tray), so the detector probably cannot tell "watching a Reel" from "the tab bar is visible" and over-blocks in Focus Mode [U]. YouTube search results count as `explore` [U]. Each event for a known app can cost ten or more node lookups on the main thread.

## 3. Screens

Entry flow: `SplashActivity` → `OnboardingActivity` (first launch only) → `MainActivity`, which opens Home if the accessibility service is on and the permission screen otherwise. Status: **Live** = reachable and working; **Mock data** = reachable, but the numbers are constants or the controls do nothing; **Unreachable** = no path leads there.

| Screen | Class | Status | What it showed |
|---|---|---|---|
| Splash | `J/ui/SplashActivity.kt` | Live | 135° gradient `#667EEA` → `#764BA2` → `#F093FB`, white logo, "Focus", tagline; staggered fades, then routing after about 2.6 s |
| Onboarding (4 pages) | `J/ui/onboarding/OnboardingActivity.kt` | Live, first launch only | Animated ColorBends background; "Welcome to Focus", "Two Powerful Modes", "Smart Content Blocking", "Privacy First"; Skip, Next, Get Started. Asks for no permission |
| Main shell | `J/ui/MainActivity.kt` | Live | Bottom navigation Home, Timer, Block, Progress, Settings; no screen has a title bar |
| Accessibility permission | `J/ui/AccessibilityPermissionFragment.kt` | Live | "Grant Permission" opens system settings and polls. It tells users to look for "Focus Blocker", but the service is listed as "Focus" |
| Home | `J/ui/home/HomeFragment.kt` | Live toggle, mock data | Greeting, the animated mode button, a "Blocking Protection" card, and four stat cards always showing "127", "2h 45m", "7" and "85%" (B-03) |
| Timer | `J/ui/timer/TimerFragment.kt` | Mock data | A count-up stopwatch; "Hours Focused" 3.5, "Sessions Completed" 5, "Distractions Blocked" 12 are hard-coded; nothing is saved |
| Block | `J/ui/block/BlockFragment.kt` | Mock data | Switches for Social Media, News, Entertainment and Shopping, a custom URL field, "Block Now", a schedule switch, "Blocked Attempts" 12. Nothing is enforced; the domain lists sit unused in the ViewModel |
| Progress | `J/ui/progress/ProgressFragment.kt` | Mock data | "25h 30m" weekly focus, a static bar chart, "5 Days" streak, insights "Wednesday", "2h 15m" and "12" |
| Settings | `J/ui/settings/SettingsFragment.kt` | Live, values unused | Timer and break lengths, Websites and Schedules (toast stubs), Apps → Blocked Apps, quote and break-reminder toggles, "Log Out" (there is no account; it closes the app) |
| Blocked Apps | `J/ui/settings/BlockedAppsFragment.kt` | Live, works | Installed non-system apps with switches; writes `blocked_apps_set`. No title, search or empty state |
| Focus Disrupt | `J/ui/blocker/FocusDisruptActivity.kt` | Live, launched by the service | Pulsing icon, a random title, an app-specific message ("Instagram Reels detected", ...) and a quote; "Stay Focused" (go Home), "Continue Anyway (5 min)", "Open Settings". Closes itself when the user leaves |
| Blocked Page | `J/ui/blocker/BlockedPageActivity.kt` | Unreachable (declared, never launched) | WebView block page with "Return to Home" and "Go to Google" |
| Stats | `J/ui/stats/StatsFragment.kt` | Unreachable (not in the nav graph) | Day stepper over real `blocked_content_events`: count, "Time Saved" (count × 2 min), per-app and per-type breakdown. The only correct stats screen |
| Usage Analytics | `J/ui/analytics/UsageAnalyticsActivity.kt` | Unreachable (not in the manifest) | Stat cards, weekly, category and hourly charts (weekly and hourly are random numbers), per-app list |
| Smart Insights | `J/ui/insights/SmartInsightsActivity.kt` | Unreachable | "AI Productivity Score" 82 computed from constants; insight and goal lists without adapters. There is no AI |
| App Limits, Add/Edit Limit dialogs | `J/ui/limits/AppLimitsActivity.kt`, `J/ui/dialogs/*` | Unreachable | Per-app daily limits with usage bars and status badges; no enforcement |
| Content Blocking, Add Blocked Content dialog | `J/ui/blocking/ContentBlockingActivity.kt` | Unreachable | Category switches and a hard-coded sample list; nothing persisted |
| Schedule Config dialog | `J/ui/settings/ScheduleConfigDialog.kt` | Unreachable (never instantiated) | Start and end time (9:00–17:00) and days (Mon–Fri); saves keys nobody reads |
| Status "widget" | `R/layout/widget_blocking_status.xml` | Live, in-app card | "Blocking Protection" card on Home, always "Player Only Mode (Active)". No home-screen widget exists |

The four unreachable activities are missing from the manifest, so starting one would throw `ActivityNotFoundException` (C-01).

## 4. Settings that mattered and dead settings

All settings live in the default SharedPreferences behind `J/util/AppSettings.kt` (671 lines, 85 public methods, 35 of them never called). Every component builds its own `AppSettings` and reads preferences directly. `R/xml/preferences.xml` defines 28 entries, including the adult filter, blocking action and notification style, but it is never inflated, so none of them has a UI.

| Group | Keys | Status |
|---|---|---|
| Drives behaviour | `current_app_mode` (the main switch), `blocked_apps_set` (whole apps, both modes), `temp_unblock_<package>` (bypass expiry), `first_time_user` (splash routing) | Live |
| Read at runtime, no UI (constants) | `blocking_action` = `close_player` (also picks the Home card text); `content_blocking_enabled`, `overlay_blocking_enabled`, `ui_traversal_enabled`, `gesture_injection_enabled`, `temporary_unblock_enabled`, `show_block_notifications`, `haptic_feedback_enabled`, `usage_analytics_enabled` = true; `temporary_unblock_duration` = 5 min; `disruption_cooldown_time` = 0 (never auto-dismiss); `block_adult_content` = false, with no way to turn it on | Fixed at defaults |
| Saved by the Settings tab, read by nothing else | `timer_length` (25 min; 15/25/30/45/60), `short_break_length` (5; 3/5/10/15), `long_break_length` (15; 15/20/30/45), `motivation_quotes_enabled`, `break_reminders_enabled`; also `service_enabled` | Write-only |
| Never used | `content_reels`, `content_shorts`, `content_explore`, `content_spotlight`, 11 `*_blocked` keys, `custom_blocked_apps`, `blocking_aggressiveness`, `video_detection_confidence_threshold`, `notification_control_enabled`, `smart_limits_enabled`, `usage_insights_enabled`, `content_filtering_enabled`, `disruption_activity_enabled`, the `schedule_*` keys (written only by the unreachable schedule dialog), the `user_*` keys (cleared by "Log Out", never written) | Dead |

The Settings subtitles ("25 minutes", "5 minutes", "15 minutes") are static layout text and never show the saved value. The lesson for the port was to copy the intent, not the key list: on Android the adult filter and the unlock length had no UI, the timer and break lengths had no effect, and schedules did not exist. On iOS each is tied to a real mechanism (section 6).

## 5. Bugs and risks found

The most important items, with the IDs used in the analysis (B = functional, C = crash or ANR, S = privacy and security).

| ID | Problem | Where | Effect |
|---|---|---|---|
| B-01 | The service config lacks `android:canPerformGestures`, which `dispatchGesture` requires [U] | `R/xml/accessibility_service_config.xml`; calls in `EnhancedBlockingManager.kt:246,274`, `ScrollBlockingHandler.kt:161,416,474,529` | Swipes and counter-scrolls are no-ops; only Back and node actions work |
| B-02 | Limit warnings read `getEnabledLimits().value` from a Room `LiveData` without an observer, which is `null` | `UsageAnalyticsService.kt:146` | App limits do nothing, even if the screen were reachable |
| B-03 | Home counters: `observeForever` called off the main thread throws and becomes zeros [U]; then the constants "127", "2h 45m", "7", "85%" overwrite them on every resume | `HomeViewModel.kt:73-98`, `HomeFragment.kt:186-189` | Users always see fake numbers |
| B-04 | `POST_NOTIFICATIONS` is neither declared nor requested, and every `notify` checks it | `NotificationHelper.kt:39-48`; manifest | No notifications on Android 13+ |
| B-05 | The coordinator's `BACK_NAVIGATION` returns `true` without acting | `ContentDetectionCoordinator.kt:259-268` | Non-actions are logged and notified; Twitter/X is counted as blocked but never blocked |
| B-06 | Video confidence stays 0, so the 0.8 and 0.6 branches and the strongest scroll strategies never run; a video-only hit never blocks | `VideoDetectionResult.kt:16`, `ContentDetectionCoordinator.kt:90-165`, `ScrollBlockingHandler.kt:67-100` | Behaviour depends on the legacy detector alone |
| B-07 | Substring matches on "reel", "shorts", "story", "discover" and ids such as `clips_tab` that appear on every screen; YouTube search and Twitter's "For You" count as `explore` [U] | `ContentDetector.kt:54, 110, 239, 290` | Whole apps may become unusable in Focus Mode |
| B-08 | Adult filter: no UI or setter; Chrome only; the scheme-less URL-bar text defeats `URL(...)`, so the domain list rarely applies; "sex" and "adult" match innocent URLs ("essex", "adulthood"); "hamster.com" was probably meant to be "xhamster.com" | `AppSettings.kt:288`, `FocusAccessibilityService.kt:349-445` | Unreachable, and full of false positives if enabled |
| B-10 | Usage data: one new row per app per minute, no dedupe or pruning; wrong "today" arithmetic; the service never calls `startForeground` and is likely stopped in the background [U]; Usage Access is never requested | `UsageAnalyticsService.kt:117-136, 199-206`, `MainActivity.kt:145-166` | Normal Mode analytics are empty or wrong |
| B-11 | "Today" uses SQLite `DATE('now')`, which is UTC | `BlockedContentEventDao.kt:56,59` and the other DAOs | Daily counters roll over at the wrong hour, for example 05:30 local time in India |
| B-12 | `AnimatedFocusButton` flips its own state, so the fragment's later `setActive()` sees no change and never starts the pulse and wave animators [U] | `AnimatedFocusButton.kt:91-92, 448-456` | The signature animation is mostly static |
| B-13 | `R/font/poppins_regular.ttf` is a saved HTML "404 Not Found" page, and every font alias points to it | `R/font/*` | Poppins and Inter never render; probably the system font instead [U] |
| B-14 | The blocked-app path never sets the 300 ms skip; each event inserts a row, vibrates and shows a toast | `FocusAccessibilityService.kt:310-325` | Toast and vibration spam; inflated counts |
| B-15 | Blocked Apps hides system apps, and stock YouTube and Chrome are normally system apps [U] | `BlockedAppsFragment.kt:66, 113-115` | The most obvious targets cannot be picked |
| B-16 | Granting Accessibility sets only `focus_mode`, yet the toast says blocking is active | `AccessibilityPermissionFragment.kt:88-93` | Misleading; Normal Mode stays on |
| B-18 | The temporary-unblock `return` sits inside the content branch | `FocusAccessibilityService.kt:273-277` | A bypass for one package lifts every rule for it |
| B-19 | Snapchat Spotlight is advertised but never detected | `ContentDetector.kt`, `VideoContentDetector.kt` | Feature missing |
| B-20 | The overlay eats every touch on the foreground app for 5 s and is recreated on each trigger | `EnhancedBlockingManager.kt:95-135` | Together with the 3 s interstitial, can feel like a freeze |
| B-22 | `lock_screen` needs Device Admin, which nothing ever requests | `BlockingActionHandler.kt:166-181` | The action is unusable |
| C-03 | Heavy accessibility-tree work on the main thread for every event | `FocusAccessibilityService.kt:234-345` | ANR risk |
| S-01 | No package filter: the service reads the window of every app, including banking, messaging and password managers. Logcat also gets the package and class of every event (S-02) | `accessibility_service_config.xml`, `FocusAccessibilityService.kt:235, 240` | Total access, although content is parsed only for the 6 known apps and Chrome's URL bar |
| S-04 | `allowBackup="true"` with no backup rules | `AndroidManifest.xml:23` | Blocked events and the blocked-app list are eligible for cloud backup |
| S-06 | The release keystore `keystore/focus-release-key.jks` and `keystore.properties` (with the store and key passwords) are committed to the `app-main` branch; both appear in `git ls-tree origin/app-main`. `.gitignore` has no `*.jks` rule (`.gitignore:82-84`) | Repo root | **Security issue:** the Play Store signing key and its passwords are in git history. Rotate the upload key through Play App Signing, remove the files from the branch, and add a `*.jks` rule |

The analysis also found misleading copy such as the static Settings subtitles and a "Log Out" without accounts (B-17), notification id collisions (B-09), the other crash and ANR risks (C-01, C-02, C-04 to C-09) and a bypass that is trivial by design (S-08).

## 6. How each Android feature maps to iOS

Status: **Ported** = the same feature rebuilt for iOS. **Replaced** = the same goal through a different iOS mechanism. **Made real** = fake, broken, unreachable or missing on Android, working on iOS. **Not possible** = iOS offers no equivalent. **New** = not in the Android app.

| Android feature | iOS implementation in this repo | Status |
|---|---|---|
| Accessibility-based Reels/Shorts detection inside apps | Not possible on iOS. Replaced by (a) the Focus Safari extension (`Extensions/Safari`) and the in-app Focus Browser (`App/Views/Browser`) removing YouTube Shorts, Instagram and Facebook Reels, Snapchat Spotlight and the TikTok feed on the web, with `/shorts/ID` opened as `/watch?v=ID`; (b) Screen Time shields on the native apps during Focus Mode, timer sessions and schedules; (c) Mindful Pause: a Shortcuts "When app is opened" automation runs the app's "Mindful Pause" App Intent, which shows a breathing pause and asks for an intention (iOS 26 `supportedModes` `[.background, .foreground(.dynamic)]` plus a time-limited launch pass to avoid the automation loop) | Not possible; replaced |
| Focus Mode button | Focus Mode toggle on Home (animated orb ported from `AnimatedFocusButton`), shields the "Distracting apps" selection chosen with `FamilyActivityPicker`, using ManagedSettings named stores (`focus.session`, `focus.schedule`, `focus.limits`, `focus.always`) | Ported |
| Blocked Apps list (always) | "Always blocked" selection | Ported |
| `FocusDisruptActivity` interstitial | Custom Screen Time shield (ShieldConfiguration + ShieldAction extensions) with "Unlock for N minutes" (Android's "Continue Anyway"; usage-based, capped at a 15-minute DeviceActivity window), a submenu on iOS 26.4+, and "Open Focus" on iOS 26.5+ | Replaced |
| Timer tab (fake stopwatch) | Real focus timer with presets, Pomodoro breaks, Live Activity / Dynamic Island, and session end enforced by DeviceActivity even when the app is closed (split at midnight, backdated to satisfy the 15-minute minimum) | Made real |
| Schedules (never implemented) | Recurring schedules enforced by DeviceActivity (one daily activity per schedule; weekdays checked in the monitor) | Made real |
| App limits (unreachable screen) | Daily limits via DeviceActivity usage thresholds (`includesPastActivity`), blocked until midnight | Made real |
| Block tab website categories + custom URL (never enforced) | Screen Time web content filter during focus (up to 50 domains, Android's category lists reused) + adult-content filter toggle (Apple's automatic filter) | Made real |
| Usage analytics (`UsageStatsManager`) | DeviceActivityReport extension (view-only Screen Time data in the Progress tab) | Replaced |
| Progress/Home stats (hard-coded numbers) | Real stats from a local event log and session history (streaks, weekly focus, blocked attempts, best weekday, longest session, Mindful Pause resist rate) | Made real |
| Notifications (broken on Android 13+) | Local notifications for session end, break end and daily limits | Made real |
| Device admin lock screen, overlays over other apps, gesture injection, back/home presses, notification blocking | Not possible on iOS | Not possible |
| Onboarding (4 pages, ColorBends background) | Same copy adapted for iOS on an animated MeshGradient background, plus Screen Time, notification and app-picking steps | Ported |
| Splash | iOS launch screen (logo on the background colour) | Ported |
| Home "widget" card | WidgetKit widgets (Home Screen + Lock Screen), Live Activity and a Control Center control | New (Android had only an in-app card) |
| Not in the Android app | Focus filter (an iOS Focus like Work can turn Focus Mode on), Siri/Shortcuts actions, strict mode (no early end, no unlocks, app deletion blocked during sessions) | New on iOS |

Two iOS limits matter for this table: the shield covers the whole app, and shielding an app also restricts its website in Safari ([RESEARCH.md, section 5.5](RESEARCH.md#55-web-filter-limits-and-the-app-to-website-coupling)).

## 7. Design tokens carried over

Values from `R/values/colors.xml`, `R/values-night/colors.xml`, `R/drawable*/` and `J/ui/components/*`.

### Colours

| Token | Light | Dark | Role |
|---|---|---|---|
| `primary` | `#6366F1` | `#818CF8` | Brand indigo: buttons, selection, inactive Focus button, Focus Time card |
| `primary_dark` | `#4F46E5` | `#6366F1` | Status bar in the light theme |
| `primary_light` | `#A5B4FC` | `#C7D2FE` | Icon circles, third wave of the Focus button |
| `secondary` | `#06B6D4` | `#22D3EE` | Cyan accent |
| `secondary_dark`, `secondary_light` | `#0891B2`, `#67E8F9` | `#06B6D4`, `#A5F3FC` | |
| `accent` | `#8B5CF6` | `#A78BFA` | Violet: gradient end, quotes |
| `focus_mode` | `#8B5CF6` | `#A78BFA` | Active Focus button |
| `normal_mode` | `#6366F1` | `#818CF8` | Inactive Focus button |
| `background` | `#F8FAFC` | `#0F172A` | Page background (Home, interstitial) |
| `background_light` | `#FFFFFF` | `#1E293B` | Theme window colour |
| `surface` | `#FCFCFC` | `#1E293B` | Cards on Home |
| `surface_variant` | `#F1F5F9` | `#334155` | |
| `card_background` | `#FFFFFF` | `#1E293B` | |
| `text_primary` | `#0F172A` | `#F8FAFC` | |
| `text_secondary` | `#64748B` | `#CBD5E1` | |
| `text_tertiary` | `#94A3B8` | `#94A3B8` | |
| `success` | `#10B981` | `#34D399` | |
| `warning` | `#F59E0B` | `#FBBF24` | |
| `error` | `#EF4444` | `#F87171` | |
| `divider` | `#E2E8F0` | `#334155` | |
| `dark_background`, `dark_surface`, `dark_surface_variant` | `#1A1B23`, `#2A2D3A`, `#3A3D4A` | same | The always-dark Timer, Block, Progress and Settings tabs |
| Brand red (hard-coded) | `#E94057` | same | Bullseye logo, launcher icon |
| Onboarding colours | `#667EEA`, `#764BA2`, `#F093FB`, `#4FACFE` | same | Splash gradient; `#4FACFE` is the selected page dot |

The neutral ramp is Tailwind's slate scale (`#F8FAFC` … `#0F172A`). Android mixed themes: Home, the interstitial and the permission screen follow the system setting, while Timer, Block, Progress and Settings were dark in both modes.

### Gradients

| Name | Angle | Stops | Used by |
|---|---|---|---|
| Splash | 135° | `#667EEA` → `#764BA2` → `#F093FB` | Splash screen |
| Primary button | 45° | `primary` → `accent`, corner radius 32 dp | "Stay Focused" on the interstitial |
| Header, stat card | 135° | `primary` → `accent` | Unreachable screens |
| Success, warning | 135° | `success` → `#059669`; `warning` → `#D97706` | Unreachable screens |
| Glass header | 135° | `#E0E7FF` → `#C7D2FE` → `#A5B4FC`, 1 dp white stroke | Unreachable screens. White text on it has about 2:1 contrast, so use dark text or a material instead |
| Night header | 135° | `#4338CA` → `#581C87` | Unused |

### ColorBends background (onboarding)

`J/ui/components/ColorBendsBackgroundView.kt` draws four stacked full-screen linear gradients on a transparent base. A phase `p` runs linearly from 0 to 1 over 15 s and loops; it pauses when the screen pauses. The iOS onboarding replaces it with an animated `MeshGradient`.

- Colour sets, 3 stops each: S0 `#667EEA #764BA2 #F093FB`; S1 `#4FACFE #00F2FE #43E97B`; S2 `#FA709A #FEE140 #FA8BFF`; S3 `#A8EDEA #FED6E3 #D299C2`.
- Layer *i* uses set *i* and blends each stop towards set *(i + 1) mod 4* by `f = (sin(2πp) + 1) / 2` (per-channel RGBA lerp).
- Layer alphas 0.7, 0.4, 0.3 and 0.2, drawn in order 0 to 3.
- Axis angle `θᵢ = 720·p + 90·i` degrees. Offset along the axis `dᵢ = diag · (0.2·sin(4πp) + 0.3·sin(4πp + i))`, with `diag = √(w² + h²)`. Each gradient runs from centre − (cos θ, sin θ)·d to centre + (cos θ, sin θ)·d, with clamped ends.

### AnimatedFocusButton (Home)

`J/ui/components/AnimatedFocusButton.kt`, drawn in a 200 × 200 dp frame with `R = min(w, h) / 4` (50 dp). The iOS Home orb is ported from it.

- **Shape:** a central disc of radius 0.6 R (30 dp) joined by thin bridges to four lobes at 0°, 90°, 180° and 270°, centred 39 dp (1.3 × 30) from the middle. Each lobe is a 12-point blob with base radius 12 dp, modulated by `1 + 0.3·sin(3a) + 0.2·cos(5a)`.
- **Layers, back to front:** three wave outlines (active only); a drop shadow (the shape shifted down 8 px, `#20000000`, blur radius 20); two pulse rings (active only); the filled shape; a white highlight copy at 0.7 scale and alpha 40/255.
- **Colours:** inactive `primary`, active `focus_mode`. The rings and the first two waves use the active colour, the third wave `primary_light`.
- **Pulse rings:** ring 1 has radius `1.8·R·s₁` and a 6 px stroke, with `s₁` 1 → 1.3 and alpha 0.6 → 0.1 over 1500 ms. Ring 2 has radius `2.2·R·s₂` and a 4 px stroke, with `s₂` 1 → 1.5 and alpha 0.4 → 0.05 over 2000 ms after a 750 ms delay. Both reverse, repeat forever and use accelerate-decelerate easing.
- **Waves:** base radii 1.6 R, 2.1 R and 2.6 R; 12, 8 and 6 lobes; amplitudes 0.2, 0.25 and 0.3; phase shifts 0, π/3 and π/6; strokes 3, 2 and 1.5 px; alpha 70, 50 and 30 of 255. Radius = `base · (1 + A·[sin(a·f + o + φ) + 0.4·sin(2.5·a·f + 1.3·o) + 0.6·cos(0.7·a·f + 0.8·o)])` over 72 sample points. The offsets `o` loop from 0 to 2π over 3000 ms, 4500 ms (500 ms delay) and 6000 ms (1000 ms delay).
- **Tap:** flips the state at once and scales to 0.95 and back, 100 ms each way. On Android the animations did not start on tap (B-12); the intended behaviour is to animate whenever the button is active.

### Type, shape and logo

- **Fonts:** Poppins for body text and headings, Inter for the splash, onboarding and interstitial. Neither rendered on Android (B-13).
- **Type scale (sp):** 48 timer digits, 36 splash name, 32 onboarding and interstitial titles, 28 greeting, 24 stat values, 22 section titles, 20 tab titles, 18 headings, 16 body and buttons, 14 secondary text, 12 captions.
- **Corner radii (dp):** 12 dark-tab cards, 16 Home secondary cards and status card, 20 Home stat cards, 24 cards and gradients, 28 pill buttons (56 dp tall), 32 primary gradient button.
- **Logo:** the launcher icon is a red bullseye with an arrow on white. The splash logo is white concentric discs with a `#667EEA` centre dot and four crosshair ticks.
