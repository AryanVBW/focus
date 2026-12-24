# How iPhone Shorts & Reels blockers work (research, Dec 2026)

This document explains what an iPhone app can and cannot do about YouTube Shorts and Instagram Reels, what other apps do, and which Apple constraints shaped the iOS port of Focus. It is for the app owner and future contributors. The research was compiled on 2 Dec 2026 (iOS 27.x, Xcode 27). How the Android version worked is in [ANDROID_APP_ANALYSIS.md](ANDROID_APP_ANALYSIS.md).

Confidence tags:

- **[V]** verified in a primary source: Apple documentation, a project's own code, README or App Store page, or a live fetch.
- **[V claim]** a vendor's claim about its own product, read at the source but not tested.
- **[S]** secondary source (blog, review, forum post). Plausible, not independently verified.
- **[U]** unverified or inferred. Treat it as a hypothesis to test on a device.

Claims about Apple APIs and other products without a tag are [V]. Statements about this repo describe the shipped code.

## 1. Summary

- **No App Store app can hide the Reels tab or the Shorts feed inside the native Instagram or YouTube apps.** Only jailbreak or sideload tweaks do that, by injecting code into a decrypted, re-signed copy of the app. App Review Guideline 2.5.2 bars apps from reading or writing outside their container and from running code that changes other apps' features; 2.5.1 requires public APIs ([guidelines](https://developer.apple.com/app-store/review/guidelines/)).
- **The Android approach has no iOS equivalent.** On Android, an AccessibilityService lets Focus read the view tree of every other app, find "Reels" or "Shorts" views, press Back and draw overlays. iOS gives third-party apps no access to other apps' UI: an app cannot read another app's views, inject taps, press Back or Home, draw over other apps or close them.
- **The supported tool is the Screen Time API** (FamilyControls, ManagedSettings, DeviceActivity, ManagedSettingsUI). It shields whole apps, app categories and web domains, on schedules or after usage thresholds, behind a customisable shield screen. It cannot see or change anything inside an app.
- **A Shortcuts "When app is opened" automation is the only way to step in at launch without a shield.** The automation runs an App Intent, and the user must create or confirm it. iOS 26 `supportedModes` removes the re-open loop; iOS 27 lets an app ship the automation inside an importable shortcut.
- **Detecting Reels inside the native app is possible only by watching the screen.** A user-started screen capture feeds an on-device Core ML classifier, and a hit shields the whole app for a short rest. Slowth does this on the App Store. It still cannot remove the tab, and it brings a red recording indicator, capture that must be restarted [S], misclassifications and a privacy burden.
- **Safari Web Extensions can hide Shorts and Reels on the websites** and turn `/shorts/ID` into `/watch?v=ID`. They work only in Safari: tapping the app icon opens the native app.
- **In-app WKWebView browsers** that show a "clean" Instagram or YouTube are a common App Store pattern, but logins, bot checks and markup changes make them costly to maintain.
- **Local "VPN" blockers stall all video, not just Reels,** and go against Apple's guidance that packet tunnels must not act as content filters. Neither example (InstaBlock, Baitrot) was live on the iOS App Store [V claim].
- **Screen Time web blocking works per domain,** with a limit of about 50 domains [S], so `instagram.com/reels` cannot be blocked on its own. Shielding the Instagram app also put Safari's "Restricted" page on instagram.com in a device test on iOS 27.2.
- **All Screen Time API additions found are in iOS 26.x:** shield submenus (26.4), `openParentalControlsApp` (26.5), `ManagedSettingsStore.stores` / `isActive` and token expiry (26.5). None were found in 27.x. iOS 27 brings ScreenCaptureKit to iOS and deprecates the ReplayKit broadcast APIs.
- **Every target that uses Screen Time needs the Family Controls distribution entitlement,** requested per bundle ID by the Account Holder. Approval has taken from about a day to several weeks [S].
- **What this repo ships:** Screen Time shields for Focus Mode, timer sessions, schedules and daily limits; a Mindful Pause intercept through Shortcuts; a Safari extension and an in-app Focus Browser for the web. It does not ship live in-app detection, a VPN or a URL filter (section 7).

## 2. Mechanisms compared

| Mechanism | Effect on the native YouTube and Instagram apps | Limits | App Store risk | Example apps |
|---|---|---|---|---|
| **Screen Time API** (FamilyControls, ManagedSettings, DeviceActivity, ManagedSettingsUI) | Shields or hides the whole app; schedules, usage thresholds, custom shield screen | Nothing inside an app; opaque app tokens; web blocking per domain; schedules of at least 15 minutes [S]; small extension memory budgets [S] | Low. Apple's intended API; needs the Family Controls distribution entitlement for every target | Opal, Jomo, Brick, Foqos, Clearspace, ScreenZen, one sec |
| **Shortcuts automation "App is opened" + App Intent** | Runs the app's intent at each launch: show a pause, then send the user back to the app | Fires on open and close only, not on in-app navigation; the user must create or confirm the automation; the target app can flash before the pause | Low. Used by several App Store apps | one sec, Jomo (alternative mode), ScreenZen, BootUp, WallHabit |
| **Screen capture + on-device ML, then a Screen Time shield** | Detects Reels, Shorts or Stories visually while the app is in use, then shields the whole app for a cooldown | Cannot remove the tab or feed; works only while the user-started capture runs; red recording indicator; misclassifications; 50 MB cap for a broadcast extension [S] | Medium. Slowth was approved. Guideline 2.5.14 requires consent and a clear indication of recording; how App Review treats the iOS 27 `screen-capture` background mode for a blocker is unknown [U] | Slowth, Scroll Less, WallHabit |
| **Local "VPN"** (`NEPacketTunnelProvider`) dropping video CDN traffic | Videos fail to load in Instagram and TikTok | Not Reels-specific: feed, Stories and DM videos break too; cached clips still play; cache or DNS can bypass it | High. TN3120 says packet tunnels must not implement content filters; neither example was live on iOS [V claim] | InstaBlock, Baitrot |
| **Safari Web Extension or content blocker** | None. Hides Shorts and Reels on the websites, in Safari | Safari only; tapping the app icon bypasses it; content scripts can read the page, and Safari warns the user about that | Low. Many live examples | #blockit, No Shorts, Shorts Blocker for YouTube, YT Shorts Blocker, ScrollGuard, Still, the Safari parts of Slowth and Nope |
| **In-app browser (WKWebView)** with injected CSS and JS | None. Shows a "clean" site inside the app, often paired with a shield on the native app that sends users there | No native features (posting with music, offline downloads); separate login; bot checks; markup drift; the Screen Time web filter also applies to the app's own WKWebView [S] | Low. Many live examples | minulo, FeedOff, Toggle, Apollo, Feedbye, Sociano, LoomWeb, SocialLite, Nope, ScreenZen "Minimal apps", the "Hide" modes of WallHabit and Scroll Less |

App Store risk is our reading of the evidence in each row, not an Apple statement. Sources for the examples are in section 3.

## 3. What well-known apps actually do

| App | What it does on iOS | Inside the native apps | Sources |
|---|---|---|---|
| one sec | Shortcuts automations ("App is opened" / "App is closed") call its App Intent; Screen Time shields handle re-interventions, delayed interventions and blocks. On iOS 27 the user only confirms an imported automation (one sec 6.0, 14 Sep 2026) | Whole-app intervention at launch. In-app Reels/Shorts removal exists only in its Android app; a user request for it on iOS is open | [Why Screen Time](https://tutorials.one-sec.app/en/articles/10336706), [iOS 27 setup](https://tutorials.one-sec.app/en/articles/10309122), [one sec 6.0](https://one-sec.app/blog/one-sec-60/), [Android-only removal](https://feedback.one-sec.app/en/help/articles/0145042-remove-in-app-distractions-reels-shorts-android), [feature request](https://feedback.one-sec.app/p/allow-controlled-access-to-scrollable-videos-with-intervention) |
| Opal | Screen Time API; Opal says there is no other way on iPhone. In 2021 it used a VPN-based system | Whole app or website | [Opal help](https://www.opal.so/help/why-do-you-need-to-grant-screen-time-api-access), [TechCrunch 2021](https://techcrunch.com/2021/01/26/opal-raises-4-3-million-for-its-digital-wellbeing-assistant-for-iphone/) |
| ScreenZen | Screen Time and Shortcuts permissions [S]. "Minimal apps" open the YouTube, Instagram, X, TikTok, Facebook, LinkedIn, Reddit and Snapchat websites in a built-in browser and inject styles and scripts to hide Shorts and feeds. On Android it uses an AccessibilityService | Whole-app pause and limits; Shorts/Reels hidden only in its own browser | [privacy policy, 5 Nov 2026](https://screenzen.co/policies/privacy-policy), [S] [nibble-app blog](https://nibble-app.com/blog/screenzen) |
| Jomo | Screen Time shields by default. Alternative: a Shortcuts automation that redirects to Jomo while a rule is blocking (keeps notifications, leaves the website reachable). Jomo notes that shielding YouTube or Instagram also blocks their websites | Whole app | [Jomo help](https://help.jomo.so/en/article/how-to-block-apps-without-apples-screen-time-lv0ux6/) |
| Brick | NFC hardware plus app. Blocks any app except Phone, and Safari sites "from Apple's approved list", which matches the Screen Time picker [U] | Whole app | [Brick FAQ](https://getbrick.com/pages/faq), [S] [Quora](https://www.quora.com/How-do-screen-time-gadgets-like-The-Brick-work) |
| Foqos | Open source (MIT). Screen Time sessions started and stopped by NFC tag, QR or barcode, timer or Shortcuts | Whole app or website | [README](https://github.com/awaseem/foqos/blob/main/README.md) |
| Clearspace | Screen Time tokens and shields; 15-second breathing "app intercepts"; "intentional sessions" that pull the user out after the chosen time. The founders report that after about 3M intercepts users chose not to continue 54% of the time [V claim] | Whole app | [YC W25 launch post](https://bestofshowhn.com/yc-w25/clearspace), [Show HN page](https://www.getclearspace.com/showHN) |
| Slowth | Open source (GPL-3.0). A Safari extension hides Shorts/Reels and redirects `/shorts/ID`, with rules from a public Gist. "Real-time blocking": a user-started ReplayKit broadcast feeds an on-device Core ML classifier; on a Shorts, Reels or Stories hit, Screen Time shields the whole app (60 s rest, 5 s navigation grace). Without recording, the picked apps stay shielded | Detects inside the app, enforces with a whole-app shield, does not remove the Reels tab | [App Store](https://apps.apple.com/us/app/slowth-short-video-blocker/id6764140763), [repo](https://github.com/skar404/slowth), [slowth.app](https://slowth.app/), [blocking README](https://github.com/skar404/slowth/blob/main/iOS/Blocking/README.md), [App Review notes](https://github.com/skar404/slowth/blob/main/APP_REVIEW_NOTES.md) |
| Scroll Less | "Block" mode: the user starts a screen broadcast, and "a block screen appears" when Reels or Shorts are detected; the tabs stay visible. "Hide" mode: in-app browser for Instagram, YouTube and Reddit. v3.8.0: "Resume Blocker" opens the app directly on iOS 26.5+, consistent with `openParentalControlsApp` [U] | Detect, then block screen (whole-app shield [U]) | [FAQ](https://scroll-less.com/), [App Store](https://apps.apple.com/us/app/scroll-less-block-reels-shorts/id6741134096) |
| WallHabit | Since v1.1.4 (Jul 2026) claims "native" Reels/Shorts/Spotlight blocking that detects the feed and "backs you out" [V claim]. User reviews say it records the screen continuously and stops when the phone locks [S]. Also uses Shortcuts, plus a web "distraction-free" mode | Detect and eject (mechanism per reviews [S]) | [blog: Reels](https://wallhabit.com/blog/disable-instagram-reels-on-ios/), [blog: Shorts](https://wallhabit.com/blog/disable-youtube-shorts-on-ios/), [S] [App Store reviews](https://apps.apple.com/us/app/wallhabit-block-shorts-reels/id6751423279?platform=iphone&see-all=reviews) |
| InstaBlock, Baitrot | A local on-device network filter that iOS shows as a VPN; it filters connections to Instagram/TikTok video servers so videos stall while photos and DMs load [V claim]. iOS builds "in App Review" / "submitted for App Store review" per their sites | All videos stall, not only Reels; cached clips can still play | [instablock.app](https://instablock.app/), [baitrot.vercel.app](https://baitrot.vercel.app/) |
| Safari-only blockers: #blockit, Shorts Blocker for YouTube, No Shorts, YT Shorts Blocker, Disable Shorts for YouTube, Detoxify, BlockYT, No Reel For Instagram, ScrollGuard, Still | #blockit is a pure content blocker that cannot read pages; the others are Safari web extensions. Several say plainly that they do not work in the YouTube app | Nothing | [#blockit](https://apps.apple.com/us/app/blockit-block-shorts-reels/id1492879257), [Shorts Blocker](https://apps.apple.com/us/app/shorts-blocker-for-youtube/id6451330524?platform=mac), [YT Shorts Blocker](https://apps.apple.com/us/app/yt-shorts-blocker/id6742193472?platform=mac), [ScrollGuard](https://apps.apple.com/us/app/scrollguard-block-reels/id6754183872), [No Reel](https://apps.apple.com/ro/app/no-reel-for-instagram/id6752605548) |
| WKWebView wrappers: minulo, FeedOff, Toggle, Apollo, Feedbye, Sociano, LoomWeb, SocialLite, Nope | Their own "clean" versions of the websites. Most pair them with a Screen Time shield on the native app whose button sends users into the wrapper (Toggle: "Open in Toggle"; Apollo and Feedbye: the locked app sends you to them). minulo shields the whole Instagram app and instagram.com and hides Reels only in its own view | Nothing; web only, inside their app | [minulo post](https://dev.to/ayumu_kitabayashi_8e0de96/can-screen-time-block-only-part-of-a-website-like-instagramcomreels-on-iphone-2026-3cpm), [minulo architecture](https://minulo.hashnode.dev/three-ways-to-build-a-reels-blocker-on-ios-content-blocker-safari-extension-or-wkwebview), [minulo](https://apps.apple.com/us/app/minulo-block-reels-shorts/id6809352229), [Toggle](https://apps.apple.com/us/app/toggle-block-reels/id6816760218), [Apollo](https://apps.apple.com/us/app/apollo-block-reels-shorts/id6743323223), [Feedbye](https://apps.apple.com/us/app/feedbye-reels-blocker/id6822666630), [FeedOff](https://apps.apple.com/us/app/feedoff-block-reels-shorts/id6815511380), [SocialLite](https://apps.apple.com/us/app/sociallite-block-reels-shorts/id6757661674), [Nope](https://apps.apple.com/us/app/nope-reels-shorts-blocker/id6768192042), [Sociano](https://apps.apple.com/us/app/sociano-block-reels-shorts/id6760568406), [LoomWeb](https://apps.apple.com/us/app/loomweb-block-shorts-reels/id6754727620) |

Worth telling users: YouTube's own Shorts feed limit (Settings → Time management) can be set as low as zero. Adults get a dismissible prompt, and parents can set the limit for supervised teens in Family Center ([YouTube Help](https://support.google.com/youtube/answer/16671528), [Family Center](https://support.google.com/youtube/answer/15190245?co=GENIE.Platform%3DAndroid&hl=en), [Android Authority](https://www.androidauthority.com/youtube-shorts-new-timer-feature-3658096/)).

## 4. Open-source projects worth studying

Metadata from the GitHub API on 2 Dec 2026.

| Project | License: what it allows | Targets | Shared state | Worth studying |
|---|---|---|---|---|
| [Foqos](https://github.com/awaseem/foqos) (963 stars, pushed 2026-11-30) | MIT: code may be reused with attribution (keep the copyright and license notice) | `Foqos` app, `FoqosDeviceMonitor` (DeviceActivityMonitor), `FoqosShieldConfig`, `FoqosShieldAction`, `FoqosWidget` (widgets, Live Activity, Control Center controls), `FoqosFilter` + `FoqosMac` (macOS network filter) | SwiftData in the app; JSON snapshots of profiles and sessions (`SharedData`) in App Group `UserDefaults` for the extensions; iCloud key-value store | The cleanest reference. Named store `foqosAppRestrictions`; activity names `"<type>:<profileId>"`; `stopMonitoring` before `startMonitoring`; repeating schedules for daily blocks, one-off ones for timers; `warningTime` for "ends soon" notifications; soft unblock = a time-boxed grant in the App Group plus a DeviceActivity timer that restores the shield; `denyAppRemoval` for strict mode |
| [Slowth](https://github.com/skar404/slowth) (pushed 2026-11-28) | GPL-3.0 for code and model: read only. Copying code would oblige this app to be GPL | `UnscrollIOS` app, `UnscrollBroadcastIOS` (ReplayKit + Core ML), `UnscrollDeviceActivityIOS`, `UnscrollShieldConfigIOS`, `UnscrollShieldActionIOS`, `UnscrollPauseActivityIOS` (Live Activity), `UnscrollExtensionIOS` (Safari); XcodeGen [`project.yml`](https://github.com/skar404/slowth/blob/main/project.yml) | App Group `UserDefaults` plus a single-row SQLite table written with `BEGIN IMMEDIATE`, which coordinates all extension processes; named stores `RealtimeShield.<target>`, `RealtimeShield.group`, `RealtimeShield.youtube` | The only open-source in-app Reels/Shorts detector found. 11-class "Flat 15" classifier with a 3-of-5 vote; on its test set about 94.5% balanced accuracy and zero false blocks; simulated p95 detection delay 0.5–2.5 s ([FLAT_MODEL.md](https://github.com/skar404/slowth/blob/main/docs/FLAT_MODEL.md)). Weights come from a private dataset. One shield writer; pure rules in `BlockingRules.swift`; `.openParentalControlsApp` on 26.5+, a local notification and `.defer` before ([ShieldActionExtension.swift](https://github.com/skar404/slowth/blob/main/ShieldActionIOS/ShieldActionExtension.swift)) |
| [ScreenBreak](https://github.com/christianp-622/ScreenBreak) (123 stars, 2025-04-29) | No license (all rights reserved): read, don't copy | App, `DeviceActivityMonitor`, `MonitorExtension`, `ReportExtension` (DeviceActivityReport), `shield` (ShieldConfiguration), widgets | Core Data; App Group for the widget; Firebase | DeviceActivityReport examples: several contexts and scenes, walking results → segments → categories → applications for `totalActivityDuration`, pickups, `firstPickup`, `longestActivity` ([TotalActivityReport.swift](https://github.com/christianp-622/ScreenBreak/blob/main/ScreenBreak/ReportExtension/TotalActivityReport.swift)); the monitor clears shields in `intervalDidEnd` ([monitor](https://github.com/christianp-622/ScreenBreak/blob/main/ScreenBreak/DeviceActivityMonitor/DeviceActivityMonitorExtension.swift)) |
| [BootUp](https://github.com/eliguzz/BootUp) (6 stars, 2026-07-18) | GPL-3.0: read only | App with App Intent `LaunchWithBootUpIntent`, `DeviceActivityMonitorExtension`, `ShieldActionExtension`, `ShieldConfigurationExtension` | App Group `UserDefaults` (a "launch pass" and a token → bundle-ID map); a small file database | one-sec-style intercept on iOS 26 intent modes: a valid pass means return silently, otherwise `continueInForeground(alwaysConfirm: false)` and show the pause ([intent](https://github.com/eliguzz/BootUp/blob/main/BootUp/LaunchWithBootUpIntent.swift), [write-up](https://dev.to/eliguzz/building-an-open-source-one-sec-alternative-breaking-the-shortcuts-infinite-loop-thanks-to-ios-26-ka4)). After the pause it unshields the token, starts a DeviceActivity event with threshold = grace minutes, grants the pass and opens the app's URL scheme; `intervalDidEnd` re-shields ([ShieldOrchestrator.swift](https://github.com/eliguzz/BootUp/blob/main/BootUp/ShieldOrchestrator.swift)). Users label each picked app to map tokens to bundle IDs |
| [react-native-device-activity](https://github.com/kingstinct/react-native-device-activity) (183 stars, 2026-03-09) | MIT: reuse with attribution | React Native library that ships monitor and shield targets | Actions stored in the App Group under keys per activity, callback and event | Changing monitor behaviour without restarting monitoring [S] ([dev.to](https://dev.to/twillywill/the-ios-screen-time-api-in-2026-what-apples-docs-dont-tell-you-151e)) |
| [DoomScrollGuard](https://github.com/apali007/DoomScrollGuard) `ios/` (0 stars, 2026-11-18) | No license: read, don't copy | Planned: `Core` Swift package (pure rules, `swift test`), `Monitor`, `ShieldConfiguration`, `ShieldAction`, `Report` | App Group | Same situation as ours (an Android app ported to iOS); layout plan and extension rules in [CLAUDE.md](https://github.com/apali007/DoomScrollGuard/blob/main/ios/CLAUDE.md) |

Patterns and pitfalls seen across these projects:

- **Keep the rules in a pure package.** DoomScrollGuard's `Core` and Slowth's `BlockingRules` keep timing and policy logic testable off-device; the extensions stay thin.
- **One named `ManagedSettingsStore` per feature** (Foqos, Slowth, minulo's separate `minulo.adult` store), so clearing one feature never clears another. Restrictions from all stores add up ([WWDC22 "What's new in Screen Time API"](https://developer.apple.com/videos/play/wwdc2022/110336/)).
- **Encode type and ID in the `DeviceActivityName`** and stop an activity before restarting it (Foqos).
- **One implementation of "should this be blocked now?"** shared by the app and the extensions. minulo describes a bug where the two copies disagreed ([minulo](https://dev.to/ayumu_kitabayashi_8e0de96/can-screen-time-block-only-part-of-a-website-like-instagramcomreels-on-iphone-2026-3cpm)).
- **Identity is privacy-sensitive.** Slowth's shield-configuration extension records each token with the `localizedDisplayName` it sees into the App Group, only to navigate back to known URL schemes. App Review accepted the app, but whether that pattern is safe in general is [U].

**Licenses and reuse.** GPL-3.0 code (Slowth, BootUp) must not be copied into a non-GPL app such as this one. MIT code (Foqos, react-native-device-activity) may be reused with attribution. No license (ScreenBreak, DoomScrollGuard) means no reuse rights. This app's code was written from scratch and copies no GPL code. Selectors and URL patterns are facts (element names, URL shapes); they were cross-checked against several lists (section 6) instead of being copied from one.

## 5. Apple platform constraints that shaped the design

### 5.1 Family Controls entitlement and authorization

- **Development:** adding the Family Controls capability in Xcode sets `com.apple.developer.family-controls`.
- **Distribution:** the Account Holder requests the entitlement through the family-controls-distribution form, **once per bundle ID, including every Screen Time extension** (Device Activity Monitor, Device Activity Report, Shield Action, Shield Configuration). Apple adds it as a managed capability; check that "Provisioning Support" lists the distribution methods you need ([Requesting the Family Controls entitlement](https://developer.apple.com/documentation/familycontrols/requesting-the-family-controls-entitlement), [entitlement key](https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.family-controls)).
- **In this repo** that means the app and the Monitor, Report, ShieldConfiguration and ShieldAction extensions, plus any other target that writes ManagedSettings. Slowth's broadcast extension carries the entitlement for that reason ([entitlements](https://github.com/skar404/slowth/blob/main/RealtimeShield/UnscrollBroadcast.entitlements)).
- Reported turnaround ranges from about a day to several weeks; extensions sometimes lag the main app; bundle-ID case mismatches caused failures; only the Account Holder can submit [S] (forums [809190](https://developer.apple.com/forums/thread/809190), [787402](https://developer.apple.com/forums/thread/787402), [828085](https://developer.apple.com/forums/thread/828085), [821964](https://developer.apple.com/forums/thread/821964), [819573](https://developer.apple.com/forums/thread/819573)). File every request on day one.
- Foqos's ShieldConfig extension has only the App Group, no Family Controls key, which suggests that extension type may not strictly need it [U] ([Foqos entitlements](https://github.com/awaseem/foqos/tree/main/FoqosShieldConfig)). Apple's instructions still list it.
- Self-control apps call `AuthorizationCenter.shared.requestAuthorization(for: .individual)` (Face ID or Touch ID), and the user can still delete the app ([requestAuthorization](https://developer.apple.com/documentation/familycontrols/authorizationcenter/requestauthorization(for:))). `denyAppRemoval` blocks deletion, but the user can revoke access at once in Settings → Screen Time → "Apps with Screen Time Access" [S] ([password-locker](https://password-locker.com/blog/post/opal-workarounds-a-solution-to-disabling-screen-time-access/)). Strict mode cannot be stronger than that.
- EU only (iOS 26.4): `com.apple.developer.family-controls.app-and-website-usage` unlocks `approvedWithDataAccess` with real bundle IDs and domains; only one app per device can hold it, and adding it reportedly forces an all-or-nothing approval prompt [S] ([entitlement](https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.family-controls.app-and-website-usage), [forum 820283](https://developer.apple.com/forums/thread/820283)).

### 5.2 Extension memory limits

| Extension | Budget | Source |
|---|---|---|
| DeviceActivityMonitor | About 6 MB; jetsam kills it above that, and it cannot be raised | [S] forums [827783](https://developer.apple.com/forums/thread/827783), [735454](https://developer.apple.com/forums/thread/735454), [762540](https://developer.apple.com/forums/thread/762540), [761702](https://developer.apple.com/forums/thread/761702) (loading a saved object exceeded it), [823431](https://developer.apple.com/forums/thread/823431) |
| DeviceActivityReport | About 100 MB, low priority (killed under memory pressure) | [S] [726666](https://developer.apple.com/forums/thread/726666), [737355](https://developer.apple.com/forums/thread/737355) |
| ShieldConfiguration, ShieldAction | Not documented. Core Data or SwiftData fetches made the shield fall back to the default look; stale configuration when the app is already open | [S] [762431](https://developer.apple.com/forums/thread/762431), [717269](https://developer.apple.com/forums/thread/717269), [766643](https://developer.apple.com/forums/thread/766643), [Stack Overflow](https://stackoverflow.com/questions/79645062/shieldconfigurationextension-swiftdata) |
| Broadcast Upload Extension (ReplayKit) | 50 MB hard cap; larger iPad frames push past it | [S] [131210](https://developer.apple.com/forums/thread/131210), [651367](https://developer.apple.com/forums/thread/651367), [108854](https://developer.apple.com/forums/thread/108854) |

Practice: extensions read a small Codable blob or one SQLite row from the App Group, and avoid heavy SwiftUI work or large assets in the monitor and shield-action extensions ([DoomScrollGuard rules](https://github.com/apali007/DoomScrollGuard/blob/main/ios/CLAUDE.md), Slowth's SQLite).

### 5.3 DeviceActivity timing and the report sandbox

- Schedules need at least 15 minutes [S]; Apple exposes `MonitoringError.intervalTooShort`, `.intervalTooLong` and `.excessiveActivities` ([MonitoringError](https://developer.apple.com/documentation/deviceactivity/deviceactivitycenter/monitoringerror)). A schedule that starts "now" can silently book tomorrow, so backdate `intervalStart` and prefer hour, minute and second components [S] ([dev.to](https://dev.to/twillywill/the-ios-screen-time-api-in-2026-what-apples-docs-dont-tell-you-151e)). The timer in this repo follows that: its DeviceActivity window is backdated to meet the 15-minute minimum and split at midnight.
- `intervalDidEnd` also fires on `stopMonitoring` or when an activity with the same name restarts; store the real end time and ignore early calls [S] (same source).
- On iOS 26, phantom `eventDidReachThreshold` calls have been reported after scheduling or after the phone sat locked; guard with wall-clock and burst checks [S] (same source).
- Usage thresholds count usage time, not wall-clock time [S]. `includesPastActivity` (iOS 17.4) decides whether usage from before monitoring started counts ([includesPastActivity](https://developer.apple.com/documentation/deviceactivity/deviceactivityevent/includespastactivity)); the daily limits in this repo use it.
- The report extension (`com.apple.deviceactivityui.report-extension`) runs in a sandbox that blocks network requests and moving sensitive data out of the extension, and the system feeds it data only if the app is authorized ([DeviceActivityReport](https://developer.apple.com/documentation/deviceactivity/deviceactivityreport)). Charts must be drawn inside the extension; the app cannot read the numbers. The only exception is the EU-only `activityData(filteredBy:using:)` (iOS 26.4). That is why the Progress tab shows Screen Time data view-only.

### 5.4 Tokens are opaque and can expire

- The picker returns opaque `ApplicationToken`, `ActivityCategoryToken` and `WebDomainToken` values. `Application.bundleIdentifier` and `localizedDisplayName` are filled in only inside the shield-configuration extension and are nil elsewhere ([bundleIdentifier](https://developer.apple.com/documentation/managedsettings/application/bundleidentifier), [localizedDisplayName](https://developer.apple.com/documentation/managedsettings/application/localizeddisplayname)). Tokens are Codable, so they can be stored (Foqos and BootUp do).
- Tokens are not guaranteed stable; shields have received tokens that match nothing stored [S] ([825251](https://developer.apple.com/forums/thread/825251), [732845](https://developer.apple.com/forums/thread/732845), [756440](https://developer.apple.com/forums/thread/756440)).
- iOS 26.5 adds `ManagedSettingsStore.TokenExpiryMessage`, posted when tokens expire, and `refresh(_:)` for token arrays ([TokenExpiryMessage](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/tokenexpirymessage), [refresh](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/refresh(_:)-4v4xe), example adoption in [dh-blocker #138](https://github.com/digitalhabits/dh-blocker/pull/138)). One report says expiry fired right after approval [S] ([844148](https://developer.apple.com/forums/thread/844148)).
- Consequence: an app cannot tell which token is Instagram unless the user picks it on an "Instagram" screen (Slowth asks for exactly one app icon per service) or labels it (BootUp). A Shortcuts automation, by contrast, passes the trigger app's bundle identifier to the intent [S] ([forum 850613](https://developer.apple.com/forums/thread/850613), [Keepi example](https://developer.apple.com/forums/tags/family-controls)).

### 5.5 Web filter limits and the app-to-website coupling

- `webContent.blockedByFilter` takes `WebDomain` values: domains only, no paths, so `instagram.com/reels` cannot be blocked on its own. minulo caps its list at 50 domains, and its code comments call that Apple's limit [S] ([minulo](https://dev.to/ayumu_kitabayashi_8e0de96/can-screen-time-block-only-part-of-a-website-like-instagramcomreels-on-iphone-2026-3cpm)). `FilterPolicy` cases are `.all(except:)`, `.auto(_:except:)`, `.specific(_:)` and `.none` ([FilterPolicy](https://developer.apple.com/documentation/managedsettings/webcontentsettings/filterpolicy)); `.auto` is the adult-content filter this repo's toggle uses.
- The web filter also applies to the app's own WKWebView [S] (minulo).
- **Shielding an app also restricts its website.** Shielding only the Instagram app token, with no web settings at all, made Safari show the system "Restricted" page for instagram.com; releasing the shield restored the site (Slowth's test on iOS 27.2, iPhone 17 Pro Max, Instagram 455.0.0, [WebsiteShieldDiagnostics.md](https://github.com/skar404/slowth/blob/main/iOS/Blocking/WebsiteShieldDiagnostics.md)). Jomo documents the same coupling ([Jomo help](https://help.jomo.so/en/article/how-to-block-apps-without-apples-screen-time-lv0ux6/)). So while the native Instagram app is shielded, a "Reels-free instagram.com" in Safari is not available. Whether the shield also blocks the site inside our own WKWebView is untested [U].

### 5.6 Shield screen and buttons

- The shield is a system screen: labels, an icon and colours, with no custom SwiftUI or animation [S] ([ShieldConfiguration](https://developer.apple.com/documentation/managedsettingsui/shieldconfiguration)).
- Before iOS 26.5 there was no supported way for a shield button to open the app. The workaround was a local notification posted from the shield extensions, debounced because the configuration can be requested several times per display [S] ([dev.to](https://dev.to/twillywill/the-ios-screen-time-api-in-2026-what-apples-docs-dont-tell-you-151e), [forum 793060](https://developer.apple.com/forums/thread/793060)).
- iOS 26.4: `ShieldConfiguration.secondaryButtonSubmenuItems` takes up to 3 strings (the system adds Cancel) and reports taps through `ShieldAction.firstSecondarySubmenuItemPressed`, `second…` and `third…`. Nil or empty keeps the old `secondaryButtonPressed` ([secondaryButtonSubmenuItems](https://developer.apple.com/documentation/managedsettingsui/shieldconfiguration/secondarybuttonsubmenuitems), [firstSecondarySubmenuItemPressed](https://developer.apple.com/documentation/managedsettings/shieldaction/firstsecondarysubmenuitempressed)).
- iOS 26.5: `ShieldActionResponse.openParentalControlsApp` opens the app responsible for the shield ([openParentalControlsApp](https://developer.apple.com/documentation/managedsettings/shieldactionresponse/openparentalcontrolsapp)).
- This repo's shield offers "Unlock for N minutes", a submenu on iOS 26.4+ and "Open Focus" on iOS 26.5+.

### 5.7 NetworkExtension on an ordinary iPhone

| Provider | Available on an unsupervised adult iPhone? | Source |
|---|---|---|
| Content filter (`NEFilterDataProvider`, `NEFilterControlProvider`) | No. Supervised devices only, or Screen Time apps on child devices approved by a parent | [TN3134](https://developer.apple.com/documentation/technotes/tn3134-network-extension-provider-deployment), [NEFilterManager](https://developer.apple.com/documentation/networkextension/nefiltermanager) |
| DNS proxy (`NEDNSProxyProvider`) | No. Supervised only | TN3134 |
| Packet tunnel (`NEPacketTunnelProvider`) | Yes, as a VPN, but Apple says not to use it as a content filter or to intercept all DNS | [TN3120](https://developer.apple.com/documentation/technotes/tn3120-expected-use-cases-for-network-extension-packet-tunnel-providers) |
| URL filter (`NEURLFilterManager`, iOS 26) | Yes, with full-URL matching including paths. It needs a Bloom filter, your own PIR server and Apple OHTTP relay onboarding, registration on the developer identity page, and it covers only requests made through WebKit and URLSession. June 2026 added parsing configuration, regex and reporting (reporting is supervised-only) | [URL filters](https://developer.apple.com/documentation/networkextension/url-filters), [NEURLFilterManager](https://developer.apple.com/documentation/networkextension/neurlfiltermanager), [NE updates](https://developer.apple.com/documentation/updates/networkextension), [WWDC25 session 234](https://developer.apple.com/videos/play/wwdc2025/234/); [S] [820741](https://developer.apple.com/forums/thread/820741), [815702](https://developer.apple.com/forums/thread/815702) |

### 5.8 Safari Web Extension permissions

- Host access is granted per site. Safari badges the extension, and the user grants access from the extension's entry in the page menu. Per-site Ask/Allow/Deny lives in Settings → Apps → Safari → Extensions, and grants apply across profiles and private browsing (Safari 17+). Prefer `activeTab` or optional host permissions ([Managing Safari web extension permissions](https://developer.apple.com/documentation/safariservices/managing-safari-web-extension-permissions)). WWDC26 "Create web extensions for Safari" shows `declarativeNetRequestWithHostAccess` with optional host permissions requested at runtime ([session 216](https://developer.apple.com/videos/play/wwdc2026/216/)).
- iOS 26.2: `SFSafariExtensionManager.getStateOfExtension(withIdentifier:)` tells the containing app whether its extension is enabled, which helps onboarding ([getStateOfExtension](https://developer.apple.com/documentation/safariservices/sfsafariextensionmanager/getstateofextension(withidentifier:completionhandler:))).
- Extensions run only in Safari, so the web path helps only users who browse in Safari or have deleted the apps ([minulo](https://minulo.hashnode.dev/three-ways-to-build-a-reels-blocker-on-ios-content-blocker-safari-extension-or-wkwebview)).
- Content scripts can read the page, including DMs on that site, and Safari warns users about it. A pure content blocker cannot read pages; #blockit uses that as its privacy pitch.

### 5.9 Shortcuts automations and the re-open loop

- **Setup on iOS 17–26:** Shortcuts → Automation → + → App → choose one app → "Is Opened" → "Run Immediately" → add the app's intent → re-select the app inside the action ([one sec setup guide](https://feedback.one-sec.app/en/help/articles/3470183-initial-one-sec-setup-on-ios-ios-17)). Turning off "Notify When Run" helps [S]. An "Is Closed" automation supports intentional app switching ([one sec](https://onesec.featurebase.app/en/help/articles/1259797-intentional-app-switching-ios)).
- **iOS 27:** automations live inside the shortcut editor, and an app can share a shortcut whose automation the user enables during import ([one sec iOS 27+](https://tutorials.one-sec.app/en/articles/10309122), [WWDC26 "What's new in Shortcuts"](https://developer.apple.com/videos/play/wwdc2026/310/)). Known bug FB24252363: "Add Shortcut" can fail; the workaround is "Skip Setup" [V claim]. New iOS 27 triggers: screenshot, keyboard, notification from an app.
- **Loop avoidance:** the intercept itself re-opens the target app, so an extra "Open App" action loops ([one sec loop article](https://feedback.one-sec.app/en/help/articles/3547019-stuck-in-an-endless-loop-ios)). On iOS 26+, declare `static var supportedModes: IntentModes = [.background, .foreground(.dynamic)]`. In `perform()`, return silently if an App Group pass for that bundle ID is still valid; otherwise check `systemContext.currentMode.canContinueInForeground` and call `continueInForeground(alwaysConfirm: false)` ([supportedModes](https://developer.apple.com/documentation/appintents/appintent/supportedmodes), [continueInForeground](https://developer.apple.com/documentation/appintents/appintent/continueinforeground(_:alwaysconfirm:)), BootUp write-up). `openAppWhenRun` is deprecated in iOS 26 ([openAppWhenRun](https://developer.apple.com/documentation/appintents/appintent/openappwhenrun)). This repo's Mindful Pause intent uses these modes plus a time-limited launch pass.
- **"Glimpse":** the target app's content can flash before the pause; it is better on iOS 18.3+, and a Home Screen shortcut that replaces the app icon avoids it ([one sec glimpse](https://feedback.one-sec.app/help/articles/6900496-prevent-target-app-preview-avoid-the-glimpse-ios)).
- Apps without a URL scheme can be reopened through `shortcuts://run-shortcut?name=…` ([one sec workaround](https://feedback.one-sec.app/en/help/articles/3844666-app-doesnt-have-a-url-scheme-use-this-workaround-ios)).

### 5.10 What changed in iOS 26.x and 27

| OS | Change | Source |
|---|---|---|
| 26.0 | App Intents `supportedModes` / `IntentModes` (`.background`, `.foreground(.dynamic)`, `.foreground(.immediate)` and others), `continueInForeground`; `openAppWhenRun` deprecated | [IntentModes](https://developer.apple.com/documentation/appintents/intentmodes) |
| 26.0 | NetworkExtension URL filter (`NEURLFilterManager`) | TN3134 |
| 26.2 | `familyActivityPicker(title:headerText:footerText:isPresented:selection:)`; `SFSafariExtensionManager.getStateOfExtension` on iOS | Doc crawl; getStateOfExtension |
| 26.4 | Shield secondary-button submenus | Section 5.6 |
| 26.4 | EU-only data access: `AuthorizationStatus.approvedWithDataAccess`, `FamilyActivityData` with real bundle IDs and domains, `DeviceActivityData.activityData(filteredBy:using:)`; one app per device; EU devices with an EU Apple Account only | [approvedWithDataAccess](https://developer.apple.com/documentation/familycontrols/authorizationstatus/approvedwithdataaccess), [FamilyActivityData](https://developer.apple.com/documentation/familycontrols/familyactivitydata), [activityData](https://developer.apple.com/documentation/deviceactivity/deviceactivitydata/activitydata(filteredby:using:)) |
| 26.5 | `ShieldActionResponse.openParentalControlsApp`; `ManagedSettingsStore.stores`, `isActive` (inactive stores are left out of the effective settings), `deleteStore()`, `deleteStores(_:)`; `TokenExpiryMessage` and `refresh(_:)` | [stores](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/stores), [isActive](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/isactive) |
| 26.x | Phantom or dropped DeviceActivity thresholds reported [S] | Section 5.3 |
| 27.0 | ScreenCaptureKit on iOS (`SCStream`, `SCContentSharingPicker`, `UIBackgroundModes` `screen-capture` so a full-display stream survives backgrounding, no broadcast extension needed). ReplayKit's `RPBroadcastSampleHandler` and `RPSystemBroadcastPickerView` deprecated | [ScreenCaptureKit](https://developer.apple.com/documentation/screencapturekit), [iOS sample](https://developer.apple.com/documentation/screencapturekit/capturing-screen-content-on-ios), [RPBroadcastSampleHandler](https://developer.apple.com/documentation/replaykit/rpbroadcastsamplehandler), [RPSystemBroadcastPickerView](https://developer.apple.com/documentation/replaykit/rpsystembroadcastpickerview) |
| 27.0 | Shortcuts: automations inside the editor, shareable with the shortcut; new triggers | Section 5.9 |
| 27.0 | App Intents: `LongRunningIntent`, `CancellableIntent`, `allowedExecutionTargets`, `RunSystemShortcutIntent` (open another app from interactive widgets) | [App Intents updates](https://developer.apple.com/documentation/updates/appintents), [WWDC26 session 345](https://developer.apple.com/videos/play/wwdc2026/345/) |
| 27.0 | Screen Time parental-controls redesign (Ask to Browse, Time Allowances) for consumers [S]. No new developer Screen Time API found in 27.x (crawl of 377 FamilyControls, ManagedSettings, ManagedSettingsUI and DeviceActivity doc pages) | [Apple child-safety guide](https://support.apple.com/guide/child-safety/whats-new-with-parental-controls-k6zl0kw9zbgr/web), [Newsroom, Sep 2026](https://www.apple.com/newsroom/2026/09/apples-new-child-safety-features-now-available/) |

This repo keeps one named store per feature: `focus.session`, `focus.schedule`, `focus.limits` and `focus.always`. On 26.5+ `isActive` can suspend a store without clearing it, and `stores` helps diagnostics.

### 5.11 Testing

In the Simulator the picker and the authorization prompt appear, but authorization does not complete and the monitor never runs, so test on a physical device, overnight and across lock and reboot [S] ([dev.to](https://dev.to/twillywill/the-ios-screen-time-api-in-2026-what-apples-docs-dont-tell-you-151e)). Slowth's device checklist covers force-quit, lock, recording interruption and reboot ([blocking README](https://github.com/skar404/slowth/blob/main/iOS/Blocking/README.md)).

## 6. Selectors and URL patterns for Shorts and Reels on the web

The maintained lists live in `Extensions/Safari/Resources/content/`: `youtube.css` and `social.css` (what gets hidden) and `rules.js` (URL rules). They are documented in `Extensions/Safari/Tests/README.md`. The table below is a snapshot of the research on 2 Dec 2026; the code is the source of truth.

Where each fact was cross-checked:

- **[SL]** Slowth bundled and remote rules, `version: 16`, Nov 2026 (GPL-3.0, used only to cross-check facts): [config.js](https://github.com/skar404/slowth/blob/main/WebExt/config.js), [Gist](https://gist.githubusercontent.com/skar404/485fdd43d2d94b068a6869fa0670fce9/raw/unscroll_v0.json), [youtube.js](https://github.com/skar404/slowth/blob/main/WebExt/content/youtube.js), [instagram.js](https://github.com/skar404/slowth/blob/main/WebExt/content/instagram.js).
- **[GJ]** gijsdev "Hide YouTube Shorts" uBlock list v2026.4.29 (MIT): [list.txt](https://raw.githubusercontent.com/gijsdev/ublock-hide-yt-shorts/master/list.txt). It uses uBlock procedural syntax (`:upward()`, `:has-text()`, `:matches-path()`) that Safari CSS lacks, so its rules need translating to `:has()` or JS.
- **[AG]** yazanzaid00 "Hide YouTube Shorts (AdGuard)" v1.11.6, 28 Jul 2026 (MIT): [list](https://raw.githubusercontent.com/yazanzaid00/adguard-hide-yt-shorts/master/adguard-youtube-shorts-hide.txt), [README](https://github.com/yazanzaid00/adguard-hide-yt-shorts/blob/master/README.md).
- **[SS]** ShortStop extension, Sept 2026 (MIT): [repo](https://github.com/YameenMunir/ShortStop), [instagram.js](https://github.com/YameenMunir/ShortStop/blob/main/extension/content/instagram.js).
- **[LIVE]** a fetch of YouTube's public JS and CSS bundles for m.youtube.com and www.youtube.com on 2 Dec 2026. A name in the bundle proves it exists in current code, not that it renders on every page.

| Site | URL rules | Main selectors | Notes |
|---|---|---|---|
| m.youtube.com (what iPhone Safari gets) | `^/shorts/([A-Za-z0-9_-]+)` → `/watch?v=$1` on the same host [SL][SS]; bare `/shorts` → `/` [SS] | Bottom tab `ytm-pivot-bar-item-renderer:has(.pivot-shorts)` [SL][GJ][SS]; shelves `ytm-reel-shelf-renderer` [SL][GJ][SS]; tiles `ytm-shorts-lockup-view-model`, `ytm-shorts-lockup-view-model-v2`, `.shortsLockupViewModelHost` [SL][SS]; rows `ytm-video-with-context-renderer:has(a[href*="/shorts/"])`, `ytm-rich-item-renderer:has(a[href*="/shorts/"])` [SL][SS]; search grids `grid-shelf-view-model:has(ytm-shorts-lockup-view-model, …)`; channel tab `yt-tab-shape[tab-title="Shorts"]` [GJ][SS][AG] | SPA events `state-navigatestart` / `state-navigateend`; the mobile bundle has no `yt-navigate-finish` [LIVE]. Also poll (Slowth: every 400 ms). The Shorts pivot is `pivotIdentifier: "FEshorts"` [LIVE]; `body.page-shorts` marks the Shorts player [U]. The "Shorts" chip needs a text match, and labels are localized. `ytm-shorts-lockup-view-model-v2` and `yt-tab-shape` were not in the mobile base bundle (perhaps lazy-loaded), so they are fallbacks |
| www.youtube.com (iPad Safari requests desktop sites by default [S] [Macworld](https://www.macworld.com/article/232922/safari-on-ipados-13-the-best-new-features.html)) | Same as m.youtube.com | `ytd-reel-shelf-renderer`, `ytd-rich-shelf-renderer[is-shorts]` [SL][GJ][SS]; `ytd-rich-item-renderer`, `ytd-video-renderer`, `ytd-compact-video-renderer`, `yt-lockup-view-model` with `:has(a[href^="/shorts/"])` [SS] (most also [SL]); `ytd-thumbnail-overlay-time-status-renderer[overlay-style="SHORTS"]` [SS][GJ]; sidebar `ytd-guide-entry-renderer:has(a[title="Shorts"])` [SS][SL][GJ], `ytd-mini-guide-entry-renderer[aria-label="Shorts"]` [SS] | Events `yt-navigate-start` / `yt-navigate-finish` [LIVE]. The literal `is-shorts` was not in the base bundle; Polymer reflects `isShorts` to that attribute, so its absence is not conclusive [U] |
| instagram.com | Reels feed `/reels/`; single reel `/reel/<code>/` and `/<user>/reel/<code>/`, regex `^/(reels?\|[^/]+/reel)(/\|$)` [SS]; profile Reels tab `/<user>/reels/` → `/<user>/` [SS]; chained feeds carry `?chaining=true` [SL] | `a[href^="/reels/"]`, `[role="link"][href^="/reels/"]`, `div[role="menuitem"]:has(a[href^="/reels/"])` [SL]; profile tab `a[role="tab"][href$="/reels/"]`, feed posts `main article:has(a[href*="/reel/"])`, grids `main a[href*="/reel/"]` [SS] | Class names are generated, so key off hrefs, roles and ARIA labels. Hiding the mobile bottom-bar Reels slot with `display:none` leaves a gap; Slowth re-flexes the fixed row that holds the `/explore` and `/direct/inbox` links. Slowth sends reel pages to `/`, which also kills reels shared on purpose; ShortStop covers them with a panel and blurs reels in DMs |
| facebook.com, m.facebook.com | `^/reels?(/\|[?#]\|$)`, `^/[^/?]+/(reels(_tab)?\|owner_reels)(/\|[?#]\|$)`, `sk=reels` / `sk=reels_tab` queries, `^/watch(/\|$)`, `^/video(/\|$)` [SL]; profile Reels → profile [SS] | `a[href^="/reel/"]`, `a[href^="/reels/"]`, `a[aria-label="Reels"]`, `div[aria-label="Reels and short videos"]`, `div[data-pagelet*="Reels"]`, `div[data-pagelet="VideoChainingFeedUnit"]`, `div[role="article"]:has(a[href^="/reel/"])`; mobile tab `[role="tab"]:is([aria-label="reels" i], [aria-label^="reels," i])`; profile tab `a[role="tab"][href*="sk=reels_tab"]` [SL][SS] | |
| tiktok.com | Feed routes `/`, `/foryou`, `/following`, `/friends` [SL]; also live, explore/discover, short drama; single video `^/@[^/]+/(?:video\|photo)/` [SS] | `[data-e2e="nav-foryou"]`, `[data-e2e="nav-following"]`, `[data-e2e="nav-friends"]`, `[data-e2e="nav-explore"]`, `[data-e2e="nav-live"]`, `[data-e2e="nav-short-drama"]`, with href fallbacks such as `a[href^="/foryou"]` [SS] | The whole product is short video; both reference extensions block the site or cover the feed routes. Slowth keeps search, profiles and direct video links. Whether the mobile site uses the same `data-e2e` names is [U] |
| snapchat.com | Spotlight `^/(?:@[^/]+/)?spotlight(?:/\|$)`, `^/(?:discover\|explore)(?:/\|$)`; keep `/web` (chat) [SS] | `a[href^="/spotlight"]`, `a[href*="/spotlight/"]`, `a[href^="/discover"]`, `a[href^="/explore"]`, `a[href*="snapchat.com/spotlight"]` [SS] | |

Notes for whoever updates the lists:

- **Keep the host when redirecting.** Slowth replaces only the path and calls `location.replace(location.origin + next)`, so m.youtube.com stays mobile ([common.js](https://github.com/skar404/slowth/blob/main/WebExt/content/common.js)). Some userscripts hard-code `https://www.youtube.com/watch?v=`, which forces the desktop site on iPhone ([GreasyFork 529891](https://greasyfork.org/en/scripts/529891-youtube-shorts-redirect/code)), or string-replace `/shorts/`, which leaves a second `?` when a query is present ([GreasyFork 497770](https://greasyfork.org/en/scripts/497770-youtube-shorts-redirect/code)). The AdGuard list's suggested regex has the same problem: its `$3` re-appends the query. Video IDs are normally 11 characters of `[A-Za-z0-9_-]` [U].
- **Check the URL often.** In-app navigation uses `pushState`, not page loads, so check at `document_start`, on the sites' navigation events, on `popstate` and from a short poll.
- **Do redirects in the content script.** `declarativeNetRequest` redirects catch only real page loads, and Safari's `regexSubstitution` support has been reported missing or buggy in some versions [S] ([forum 721258](https://developer.apple.com/forums/thread/721258), [forum 768163](https://developer.apple.com/forums/thread/768163)).
- **Content blockers are stricter.** They support `css-display-none` with a selector and a restricted `url-filter` regex without `|` alternation, and an unexpected key can make Safari reject the whole list [S] ([minulo](https://minulo.hashnode.dev/three-ways-to-build-a-reels-blocker-on-ios-content-blocker-safari-extension-or-wkwebview)).
- **`:has()` is usable.** Safari supports `:has()` since Safari 15.4 [U], so the `:has()` rules work in content-script CSS.

## 7. Options not shipped in v1

| Option | What it would add | Why it is not in v1 |
|---|---|---|
| Live in-app detection (screen capture + Core ML) | Notice Reels or Shorts while the native app is in use, then shield that app for a short rest | It needs our own training data: Slowth's dataset is private and its GPL model cannot ship in a closed app. The user must start capture, sees a red recording indicator, and capture reportedly stops on lock [S]. Classifiers misfire (Slowth's model "can miss content or block an ordinary screen", [slowth.app](https://slowth.app/)). On iOS 26 the broadcast extension has a 50 MB cap [S]; on iOS 27 the ReplayKit APIs are deprecated while ScreenCaptureKit's consent frequency, behaviour on lock, background budget and App Review treatment are unknown [U]. Enforcement would still be a whole-app shield |
| Video stalling through a local VPN | Videos stop loading inside Instagram and TikTok | TN3120 says packet tunnels must not implement content filters. It breaks every video, not only Reels, and cache or DNS can bypass it. Neither app that tries it was live on the iOS App Store [V claim] |
| NetworkExtension URL filter with a PIR server | Path-level blocking such as `m.youtube.com/shorts/*` | It needs a Bloom filter, a PIR server we would have to run and Apple OHTTP relay onboarding. It sees only WebKit and URLSession requests, so it probably does not reach the native YouTube and Instagram apps, which likely use their own network stacks [U]. In Safari, the extension already handles paths |

What adding live detection later would take:

1. **Capture.** On iOS 27+, a ScreenCaptureKit full-display stream started from the app with `SCContentSharingPicker.shared.present()`, an `SCStream` whose `SCStreamConfiguration` sets a low frame rate (`minimumFrameInterval`; the research suggests 2–4 fps) and small frames, `NSScreenCaptureUsageDescription`, and `UIBackgroundModes` `screen-capture` ([SCContentSharingPicker](https://developer.apple.com/documentation/screencapturekit/sccontentsharingpicker), [SCStreamConfiguration](https://developer.apple.com/documentation/screencapturekit/scstreamconfiguration)). On iOS 26, a Broadcast Upload Extension that stays under 50 MB, started by the user from `RPSystemBroadcastPickerView` or Control Center; there is no documented way to start it from code [S] ([forum 839450](https://developer.apple.com/forums/thread/839450)). LiveKit's docs also call ReplayKit screen sharing deprecated as of the iOS 27 SDK [S] ([LiveKit](https://github.com/livekit/client-sdk-swift/blob/main/Docs/ios-screen-sharing.md)).
2. **Model.** A Core ML image classifier trained on our own data, with classes such as Instagram Reels viewer, Instagram feed or DMs, YouTube Shorts player, other YouTube, TikTok feed, Facebook Reels, Snapchat Spotlight and other, plus a temporal vote (Slowth: 3 of 5 frames).
3. **Identity.** Per-service app selections ("select only Instagram") stored under keys such as `instagram` and `youtube`, because tokens are opaque and one "Distracting apps" selection cannot say which token is which (section 5.4).
4. **Enforcement.** On a hit, shield that service's token in its own named store (the research suggested `focus.live.<service>`) for a short rest (Slowth: 60 s rest, 5 s navigation grace), and release it from the capture process. Because that process is alive while monitoring, the 15-minute DeviceActivity minimum should not apply [U]. Keep a single shield writer and never touch the session, schedule, limits or always stores.
5. **Entitlement.** If an extension writes shields, request the Family Controls distribution entitlement for it too.
6. **Review and privacy.** Guideline 2.5.14 requires explicit consent and a clear indication of recording. Slowth's App Review notes disclose ReplayKit plus local Core ML and state that no frames are saved ([APP_REVIEW_NOTES.md](https://github.com/skar404/slowth/blob/main/APP_REVIEW_NOTES.md)). Update the privacy label and onboarding copy to match.
7. **Device testing.** Consent prompts, survival across lock and app switches, CPU, memory and battery, and the false-positive rate on real feeds.

## 8. Sources

Every URL used above, once each.

**Apple documentation, technotes and guidelines**

- [App Review Guidelines](https://developer.apple.com/app-store/review/guidelines/)
- [Requesting the Family Controls entitlement](https://developer.apple.com/documentation/familycontrols/requesting-the-family-controls-entitlement)
- [Family Controls entitlement key](https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.family-controls)
- [Family Controls app-and-website-usage entitlement (EU)](https://developer.apple.com/documentation/bundleresources/entitlements/com.apple.developer.family-controls.app-and-website-usage)
- [AuthorizationCenter.requestAuthorization(for:)](https://developer.apple.com/documentation/familycontrols/authorizationcenter/requestauthorization(for:))
- [AuthorizationStatus.approvedWithDataAccess](https://developer.apple.com/documentation/familycontrols/authorizationstatus/approvedwithdataaccess)
- [FamilyActivityData](https://developer.apple.com/documentation/familycontrols/familyactivitydata)
- [DeviceActivityCenter.MonitoringError](https://developer.apple.com/documentation/deviceactivity/deviceactivitycenter/monitoringerror)
- [DeviceActivityEvent.includesPastActivity](https://developer.apple.com/documentation/deviceactivity/deviceactivityevent/includespastactivity)
- [DeviceActivityReport](https://developer.apple.com/documentation/deviceactivity/deviceactivityreport)
- [DeviceActivityData.activityData(filteredBy:using:)](https://developer.apple.com/documentation/deviceactivity/deviceactivitydata/activitydata(filteredby:using:))
- [Application.bundleIdentifier](https://developer.apple.com/documentation/managedsettings/application/bundleidentifier)
- [Application.localizedDisplayName](https://developer.apple.com/documentation/managedsettings/application/localizeddisplayname)
- [ManagedSettingsStore.TokenExpiryMessage](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/tokenexpirymessage)
- [ManagedSettingsStore.refresh(_:)](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/refresh(_:)-4v4xe)
- [ManagedSettingsStore.stores](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/stores)
- [ManagedSettingsStore.isActive](https://developer.apple.com/documentation/managedsettings/managedsettingsstore/isactive)
- [WebContentSettings.FilterPolicy](https://developer.apple.com/documentation/managedsettings/webcontentsettings/filterpolicy)
- [ShieldConfiguration](https://developer.apple.com/documentation/managedsettingsui/shieldconfiguration)
- [ShieldConfiguration.secondaryButtonSubmenuItems](https://developer.apple.com/documentation/managedsettingsui/shieldconfiguration/secondarybuttonsubmenuitems)
- [ShieldAction.firstSecondarySubmenuItemPressed](https://developer.apple.com/documentation/managedsettings/shieldaction/firstsecondarysubmenuitempressed)
- [ShieldActionResponse.openParentalControlsApp](https://developer.apple.com/documentation/managedsettings/shieldactionresponse/openparentalcontrolsapp)
- [TN3134: Network Extension provider deployment](https://developer.apple.com/documentation/technotes/tn3134-network-extension-provider-deployment)
- [TN3120: Expected use cases for packet tunnel providers](https://developer.apple.com/documentation/technotes/tn3120-expected-use-cases-for-network-extension-packet-tunnel-providers)
- [NEFilterManager](https://developer.apple.com/documentation/networkextension/nefiltermanager)
- [URL filters](https://developer.apple.com/documentation/networkextension/url-filters)
- [NEURLFilterManager](https://developer.apple.com/documentation/networkextension/neurlfiltermanager)
- [NetworkExtension updates](https://developer.apple.com/documentation/updates/networkextension)
- [Managing Safari web extension permissions](https://developer.apple.com/documentation/safariservices/managing-safari-web-extension-permissions)
- [SFSafariExtensionManager.getStateOfExtension(withIdentifier:completionHandler:)](https://developer.apple.com/documentation/safariservices/sfsafariextensionmanager/getstateofextension(withidentifier:completionhandler:))
- [AppIntent.supportedModes](https://developer.apple.com/documentation/appintents/appintent/supportedmodes)
- [AppIntent.continueInForeground(_:alwaysConfirm:)](https://developer.apple.com/documentation/appintents/appintent/continueinforeground(_:alwaysconfirm:))
- [AppIntent.openAppWhenRun](https://developer.apple.com/documentation/appintents/appintent/openappwhenrun)
- [IntentModes](https://developer.apple.com/documentation/appintents/intentmodes)
- [App Intents updates](https://developer.apple.com/documentation/updates/appintents)
- [ScreenCaptureKit](https://developer.apple.com/documentation/screencapturekit)
- [Capturing screen content on iOS (sample)](https://developer.apple.com/documentation/screencapturekit/capturing-screen-content-on-ios)
- [SCContentSharingPicker](https://developer.apple.com/documentation/screencapturekit/sccontentsharingpicker)
- [SCStreamConfiguration](https://developer.apple.com/documentation/screencapturekit/scstreamconfiguration)
- [RPBroadcastSampleHandler](https://developer.apple.com/documentation/replaykit/rpbroadcastsamplehandler)
- [RPSystemBroadcastPickerView](https://developer.apple.com/documentation/replaykit/rpsystembroadcastpickerview)

**Apple videos, support and newsroom**

- [WWDC22: What's new in Screen Time API](https://developer.apple.com/videos/play/wwdc2022/110336/)
- [WWDC25: Filter and tunnel network traffic with NetworkExtension](https://developer.apple.com/videos/play/wwdc2025/234/)
- [WWDC26: Create web extensions for Safari](https://developer.apple.com/videos/play/wwdc2026/216/)
- [WWDC26: What's new in Shortcuts](https://developer.apple.com/videos/play/wwdc2026/310/)
- [WWDC26: Discover new capabilities in the App Intents framework](https://developer.apple.com/videos/play/wwdc2026/345/)
- [Apple: What's new with parental controls](https://support.apple.com/guide/child-safety/whats-new-with-parental-controls-k6zl0kw9zbgr/web)
- [Apple Newsroom: new child-safety features (Sep 2026)](https://www.apple.com/newsroom/2026/09/apples-new-child-safety-features-now-available/)

**Apple Developer Forums**

- [Thread 809190 (entitlement request)](https://developer.apple.com/forums/thread/809190)
- [Thread 787402 (entitlement request)](https://developer.apple.com/forums/thread/787402)
- [Thread 828085 (entitlement request)](https://developer.apple.com/forums/thread/828085)
- [Thread 821964 (entitlement request)](https://developer.apple.com/forums/thread/821964)
- [Thread 819573 (entitlement request)](https://developer.apple.com/forums/thread/819573)
- [Thread 820283 (EU data-access prompt)](https://developer.apple.com/forums/thread/820283)
- [Thread 827783 (monitor memory)](https://developer.apple.com/forums/thread/827783)
- [Thread 735454 (monitor memory)](https://developer.apple.com/forums/thread/735454)
- [Thread 762540 (monitor memory)](https://developer.apple.com/forums/thread/762540)
- [Thread 761702 (monitor memory)](https://developer.apple.com/forums/thread/761702)
- [Thread 823431 (monitor memory)](https://developer.apple.com/forums/thread/823431)
- [Thread 726666 (report memory)](https://developer.apple.com/forums/thread/726666)
- [Thread 737355 (report memory)](https://developer.apple.com/forums/thread/737355)
- [Thread 762431 (shield extensions)](https://developer.apple.com/forums/thread/762431)
- [Thread 717269 (shield extensions)](https://developer.apple.com/forums/thread/717269)
- [Thread 766643 (shield extensions)](https://developer.apple.com/forums/thread/766643)
- [Thread 131210 (broadcast memory)](https://developer.apple.com/forums/thread/131210)
- [Thread 651367 (broadcast memory)](https://developer.apple.com/forums/thread/651367)
- [Thread 108854 (broadcast memory)](https://developer.apple.com/forums/thread/108854)
- [Thread 825251 (token stability)](https://developer.apple.com/forums/thread/825251)
- [Thread 732845 (token stability)](https://developer.apple.com/forums/thread/732845)
- [Thread 756440 (token stability)](https://developer.apple.com/forums/thread/756440)
- [Thread 844148 (token expiry)](https://developer.apple.com/forums/thread/844148)
- [Thread 850613 (bundle ID in intents)](https://developer.apple.com/forums/thread/850613)
- [Thread 793060 (opening the app from a shield)](https://developer.apple.com/forums/thread/793060)
- [Thread 820741 (URL filter)](https://developer.apple.com/forums/thread/820741)
- [Thread 815702 (URL filter)](https://developer.apple.com/forums/thread/815702)
- [Thread 721258 (declarativeNetRequest in Safari)](https://developer.apple.com/forums/thread/721258)
- [Thread 768163 (declarativeNetRequest in Safari)](https://developer.apple.com/forums/thread/768163)
- [Thread 839450 (starting a broadcast from code)](https://developer.apple.com/forums/thread/839450)
- [family-controls tag (Keepi example)](https://developer.apple.com/forums/tags/family-controls)

**App Store pages**

- [Slowth](https://apps.apple.com/us/app/slowth-short-video-blocker/id6764140763)
- [Scroll Less](https://apps.apple.com/us/app/scroll-less-block-reels-shorts/id6741134096)
- [WallHabit (reviews)](https://apps.apple.com/us/app/wallhabit-block-shorts-reels/id6751423279?platform=iphone&see-all=reviews)
- [#blockit](https://apps.apple.com/us/app/blockit-block-shorts-reels/id1492879257)
- [Shorts Blocker for YouTube](https://apps.apple.com/us/app/shorts-blocker-for-youtube/id6451330524?platform=mac)
- [YT Shorts Blocker](https://apps.apple.com/us/app/yt-shorts-blocker/id6742193472?platform=mac)
- [ScrollGuard](https://apps.apple.com/us/app/scrollguard-block-reels/id6754183872)
- [No Reel For Instagram](https://apps.apple.com/ro/app/no-reel-for-instagram/id6752605548)
- [minulo](https://apps.apple.com/us/app/minulo-block-reels-shorts/id6809352229)
- [Toggle](https://apps.apple.com/us/app/toggle-block-reels/id6816760218)
- [Apollo](https://apps.apple.com/us/app/apollo-block-reels-shorts/id6743323223)
- [Feedbye](https://apps.apple.com/us/app/feedbye-reels-blocker/id6822666630)
- [FeedOff](https://apps.apple.com/us/app/feedoff-block-reels-shorts/id6815511380)
- [SocialLite](https://apps.apple.com/us/app/sociallite-block-reels-shorts/id6757661674)
- [Nope](https://apps.apple.com/us/app/nope-reels-shorts-blocker/id6768192042)
- [Sociano](https://apps.apple.com/us/app/sociano-block-reels-shorts/id6760568406)
- [LoomWeb](https://apps.apple.com/us/app/loomweb-block-shorts-reels/id6754727620)

**Product sites and help pages**

- [one sec: why connect to Screen Time](https://tutorials.one-sec.app/en/articles/10336706)
- [one sec: setup on iOS 27+](https://tutorials.one-sec.app/en/articles/10309122)
- [one sec 6.0 announcement](https://one-sec.app/blog/one-sec-60/)
- [one sec: in-app Reels/Shorts removal (Android)](https://feedback.one-sec.app/en/help/articles/0145042-remove-in-app-distractions-reels-shorts-android)
- [one sec: feature request for scrollable videos](https://feedback.one-sec.app/p/allow-controlled-access-to-scrollable-videos-with-intervention)
- [one sec: setup on iOS 17+](https://feedback.one-sec.app/en/help/articles/3470183-initial-one-sec-setup-on-ios-ios-17)
- [one sec: intentional app switching](https://onesec.featurebase.app/en/help/articles/1259797-intentional-app-switching-ios)
- [one sec: stuck in an endless loop](https://feedback.one-sec.app/en/help/articles/3547019-stuck-in-an-endless-loop-ios)
- [one sec: avoid the glimpse](https://feedback.one-sec.app/help/articles/6900496-prevent-target-app-preview-avoid-the-glimpse-ios)
- [one sec: app without a URL scheme](https://feedback.one-sec.app/en/help/articles/3844666-app-doesnt-have-a-url-scheme-use-this-workaround-ios)
- [Opal help: Screen Time API access](https://www.opal.so/help/why-do-you-need-to-grant-screen-time-api-access)
- [ScreenZen privacy policy](https://screenzen.co/policies/privacy-policy)
- [Jomo help: blocking without Screen Time](https://help.jomo.so/en/article/how-to-block-apps-without-apples-screen-time-lv0ux6/)
- [Brick FAQ](https://getbrick.com/pages/faq)
- [Clearspace Show HN page](https://www.getclearspace.com/showHN)
- [slowth.app](https://slowth.app/)
- [scroll-less.com](https://scroll-less.com/)
- [WallHabit blog: Instagram Reels on iOS](https://wallhabit.com/blog/disable-instagram-reels-on-ios/)
- [WallHabit blog: YouTube Shorts on iOS](https://wallhabit.com/blog/disable-youtube-shorts-on-ios/)
- [instablock.app](https://instablock.app/)
- [baitrot.vercel.app](https://baitrot.vercel.app/)
- [YouTube Help: Shorts feed limit](https://support.google.com/youtube/answer/16671528)
- [YouTube Help: Family Center](https://support.google.com/youtube/answer/15190245?co=GENIE.Platform%3DAndroid&hl=en)

**Open-source code and filter lists**

- [Foqos](https://github.com/awaseem/foqos)
- [Foqos README](https://github.com/awaseem/foqos/blob/main/README.md)
- [Foqos ShieldConfig entitlements](https://github.com/awaseem/foqos/tree/main/FoqosShieldConfig)
- [Slowth](https://github.com/skar404/slowth)
- [Slowth project.yml](https://github.com/skar404/slowth/blob/main/project.yml)
- [Slowth APP_REVIEW_NOTES.md](https://github.com/skar404/slowth/blob/main/APP_REVIEW_NOTES.md)
- [Slowth iOS/Blocking/README.md](https://github.com/skar404/slowth/blob/main/iOS/Blocking/README.md)
- [Slowth WebsiteShieldDiagnostics.md](https://github.com/skar404/slowth/blob/main/iOS/Blocking/WebsiteShieldDiagnostics.md)
- [Slowth docs/FLAT_MODEL.md](https://github.com/skar404/slowth/blob/main/docs/FLAT_MODEL.md)
- [Slowth ShieldActionExtension.swift](https://github.com/skar404/slowth/blob/main/ShieldActionIOS/ShieldActionExtension.swift)
- [Slowth UnscrollBroadcast.entitlements](https://github.com/skar404/slowth/blob/main/RealtimeShield/UnscrollBroadcast.entitlements)
- [Slowth WebExt/config.js](https://github.com/skar404/slowth/blob/main/WebExt/config.js)
- [Slowth WebExt/content/youtube.js](https://github.com/skar404/slowth/blob/main/WebExt/content/youtube.js)
- [Slowth WebExt/content/instagram.js](https://github.com/skar404/slowth/blob/main/WebExt/content/instagram.js)
- [Slowth WebExt/content/common.js](https://github.com/skar404/slowth/blob/main/WebExt/content/common.js)
- [Slowth remote rules (Gist)](https://gist.githubusercontent.com/skar404/485fdd43d2d94b068a6869fa0670fce9/raw/unscroll_v0.json)
- [ScreenBreak](https://github.com/christianp-622/ScreenBreak)
- [ScreenBreak TotalActivityReport.swift](https://github.com/christianp-622/ScreenBreak/blob/main/ScreenBreak/ReportExtension/TotalActivityReport.swift)
- [ScreenBreak DeviceActivityMonitorExtension.swift](https://github.com/christianp-622/ScreenBreak/blob/main/ScreenBreak/DeviceActivityMonitor/DeviceActivityMonitorExtension.swift)
- [BootUp](https://github.com/eliguzz/BootUp)
- [BootUp LaunchWithBootUpIntent.swift](https://github.com/eliguzz/BootUp/blob/main/BootUp/LaunchWithBootUpIntent.swift)
- [BootUp ShieldOrchestrator.swift](https://github.com/eliguzz/BootUp/blob/main/BootUp/ShieldOrchestrator.swift)
- [react-native-device-activity](https://github.com/kingstinct/react-native-device-activity)
- [DoomScrollGuard](https://github.com/apali007/DoomScrollGuard)
- [DoomScrollGuard ios/CLAUDE.md](https://github.com/apali007/DoomScrollGuard/blob/main/ios/CLAUDE.md)
- [dh-blocker PR #138 (token refresh)](https://github.com/digitalhabits/dh-blocker/pull/138)
- [gijsdev Hide YouTube Shorts list](https://raw.githubusercontent.com/gijsdev/ublock-hide-yt-shorts/master/list.txt)
- [yazanzaid00 AdGuard Shorts list](https://raw.githubusercontent.com/yazanzaid00/adguard-hide-yt-shorts/master/adguard-youtube-shorts-hide.txt)
- [yazanzaid00 AdGuard list README](https://github.com/yazanzaid00/adguard-hide-yt-shorts/blob/master/README.md)
- [ShortStop](https://github.com/YameenMunir/ShortStop)
- [ShortStop instagram.js](https://github.com/YameenMunir/ShortStop/blob/main/extension/content/instagram.js)
- [LiveKit iOS screen sharing docs](https://github.com/livekit/client-sdk-swift/blob/main/Docs/ios-screen-sharing.md)
- [GreasyFork script 529891](https://greasyfork.org/en/scripts/529891-youtube-shorts-redirect/code)
- [GreasyFork script 497770](https://greasyfork.org/en/scripts/497770-youtube-shorts-redirect/code)

**Articles and posts**

- [dev.to: The iOS Screen Time API in 2026](https://dev.to/twillywill/the-ios-screen-time-api-in-2026-what-apples-docs-dont-tell-you-151e)
- [dev.to (minulo): Can Screen Time block only part of a website?](https://dev.to/ayumu_kitabayashi_8e0de96/can-screen-time-block-only-part-of-a-website-like-instagramcomreels-on-iphone-2026-3cpm)
- [minulo: Three ways to build a Reels blocker on iOS](https://minulo.hashnode.dev/three-ways-to-build-a-reels-blocker-on-ios-content-blocker-safari-extension-or-wkwebview)
- [dev.to (BootUp): breaking the Shortcuts infinite loop on iOS 26](https://dev.to/eliguzz/building-an-open-source-one-sec-alternative-breaking-the-shortcuts-infinite-loop-thanks-to-ios-26-ka4)
- [Best of Show HN: Clearspace (YC W25)](https://bestofshowhn.com/yc-w25/clearspace)
- [TechCrunch (2021): Opal raises $4.3M](https://techcrunch.com/2021/01/26/opal-raises-4-3-million-for-its-digital-wellbeing-assistant-for-iphone/)
- [nibble-app blog: ScreenZen](https://nibble-app.com/blog/screenzen)
- [Quora: how Brick-style gadgets work](https://www.quora.com/How-do-screen-time-gadgets-like-The-Brick-work)
- [password-locker: Opal workarounds](https://password-locker.com/blog/post/opal-workarounds-a-solution-to-disabling-screen-time-access/)
- [Stack Overflow: ShieldConfigurationExtension and SwiftData](https://stackoverflow.com/questions/79645062/shieldconfigurationextension-swiftdata)
- [Macworld: Safari on iPadOS 13](https://www.macworld.com/article/232922/safari-on-ipados-13-the-best-new-features.html)
- [Android Authority: YouTube Shorts timer](https://www.androidauthority.com/youtube-shorts-new-timer-feature-3658096/)
