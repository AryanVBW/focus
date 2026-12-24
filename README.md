# Focus for iPhone

Focus helps you stop mindless scrolling, mainly YouTube Shorts and Instagram
Reels. This branch (`ios-main`) is the native iOS app, written in Swift 6 and
SwiftUI for iOS 26 and later (built with Xcode 27.2 and the iOS 27.2 SDK). The
Android app lives on `app-main` and the website on `main`.

## What it does on iPhone

The Android app reads other apps' screens with an AccessibilityService and
backs out of Reels and Shorts. iOS doesn't allow any app to do that, so Focus
combines the tools iOS does offer:

| Where | What Focus does |
|---|---|
| Safari | The Focus Safari extension removes Shorts, Reels, Snapchat Spotlight and the TikTok feed. A `/shorts/` link opens as a normal video, which you can't swipe past. |
| Focus Browser | The same cleanup inside the app, for YouTube, Instagram, Facebook and Reddit, with autoplay off. Works without the Safari extension. |
| The YouTube and Instagram apps | Screen Time blocks them during Focus Mode, timer sessions and schedules, or after a daily limit. iOS shows Focus's own block screen. |
| Before an app opens | Mindful Pause: a Shortcuts automation shows a breathing pause and asks why you're opening the app. |

[docs/RESEARCH.md](docs/RESEARCH.md) explains why this is the most iOS allows. It
covers how other blockers (one sec, Opal, Foqos, Slowth, ScreenZen and others)
work and the Apple limits involved.

## Features

- **Focus Mode**: one tap on Home blocks your distracting apps until you turn it off.
- **Focus timer**: presets from 15 to 240 minutes, an intention, Pomodoro breaks, and a Live Activity on the Lock Screen and Dynamic Island. The session ends on time even when Focus is closed.
- **Schedules**: recurring blocks such as weekdays 9–12 or a 22:30–07:00 bedtime.
- **Daily limits**: a time budget for a group of apps, blocked until midnight once used up.
- **Websites**: block categories (social, news, entertainment, shopping) or your own domains during focus, plus Apple's adult-content filter.
- **Custom shield**: shows why an app is blocked and how long is left. Offers "Unlock for 5 min" (a menu on iOS 26.4+) and "Open Focus" (iOS 26.5+).
- **Progress**: real streaks, weekly focus time, blocked attempts, best day, longest session, the Mindful Pause skip rate, and Screen Time usage.
- **Strict mode**: no early end, no unlocks, and apps can't be deleted during a session.
- **iOS integration**: widgets, a Control Center control, Siri and Shortcuts actions, and a Focus filter (an iOS Focus such as Work can turn Focus Mode on).

## Getting started

Requirements:
- Xcode 26.5 or newer.
- An iPhone on iOS 26 or newer. Screen Time authorization doesn't work in the Simulator.
- A paid Apple Developer account, which the Family Controls capability needs.

1. Open `Focus.xcodeproj`.
2. Create `Config/Local.xcconfig` with your team ID. It's ignored by git.
   ```
   FOCUS_DEVELOPMENT_TEAM = ABCDE12345
   ```
   To use your own bundle ID, also set `FOCUS_BUNDLE_ID`. The App Group follows it as `group.<bundle ID>`.
3. Pick the **Focus** scheme and your iPhone, then Run. Xcode registers the App Group and the Family Controls (Development) capability for every target.
4. In the app, finish onboarding: allow Screen Time, allow notifications and choose your distracting apps (YouTube, Instagram, TikTok…).
5. Turn on the Safari extension: Settings → Apps → Safari → Extensions → **Focus Shorts & Reels Blocker**. Allow it on youtube.com, instagram.com, facebook.com, tiktok.com and snapchat.com.
6. Optional: set up Mindful Pause in Shortcuts. The in-app guide is at Block → Mindful Pause.

### Before the App Store

Apple must approve the **Family Controls (Distribution)** entitlement before
the app can ship. The Account Holder requests it at
<https://developer.apple.com/contact/request/family-controls-distribution>,
once for each of these bundle IDs:

| Target | Bundle ID |
|---|---|
| App | `com.aryanvbw.focus` |
| Screen Time monitor | `com.aryanvbw.focus.monitor` |
| Shield screen | `com.aryanvbw.focus.shield-configuration` |
| Shield buttons | `com.aryanvbw.focus.shield-action` |
| Usage report | `com.aryanvbw.focus.report` |

The Safari extension (`.safari`) and the widgets (`.widgets`) only need the App
Group. Also check that the name "Focus" is available on the App Store.

## Project layout

```
App/                      the SwiftUI app: model, screens, App Intents
Shared/                   files compiled into several targets (Live Activity, intents, report contexts)
Packages/FocusKit/        Swift package shared by every target
  FocusCore/              pure logic: models, App Group storage, schedules, stats, policies
  FocusScreenTime/        the only code that touches ManagedSettings / DeviceActivity
  FocusDesign/            colours and SwiftUI components
  Tests/FocusCoreTests/   unit tests, run on the Mac with `swift test`
Extensions/
  Monitor/                DeviceActivity monitor: starts and ends sessions, schedules, limits
  ShieldConfiguration/    the block screen iOS shows over apps and websites
  ShieldAction/           what the block screen's buttons do
  Report/                 Screen Time usage, drawn inside a private sandbox
  Safari/                 Safari Web Extension (JavaScript, CSS, native handler, Node tests)
  Widgets/                widgets, Live Activity, Control Center control
Config/Shared.xcconfig    team, bundle ID and App Group
project.yml               XcodeGen spec that generates Focus.xcodeproj
scripts/generate-icons.swift  draws every icon from vector geometry
docs/                     research and the analysis of the Android app
```

## How blocking works

- **One writer.** `ShieldEngine` (FocusScreenTime) is the only code that sets Screen Time restrictions. It recomputes all of them from the shared state every time. The app, the monitor and the shield buttons all call it, so they always agree.
- **Named stores.** Each reason has its own `ManagedSettingsStore`: `focus.session`, `focus.schedule`, `focus.limits` and `focus.always`. iOS combines them, so ending a session never lifts a daily limit.
- **DeviceActivity** runs the clock while Focus is closed:
  - Session ends use backdated windows that are at least 15 minutes long, split at midnight.
  - Each schedule is one daily window; the monitor checks the weekdays.
  - Limits are usage thresholds that include earlier use today.
  - Unlocks are usage thresholds capped by a 15-minute window.
  - The monitor ignores the callbacks iOS sends when an activity is restarted.
- **App Group storage.** Small state lives in shared `UserDefaults`. History is written to append-only JSON Lines files, so the monitor, which has about 6 MB of memory, never loads it.
- **Web blockers.** One set of scripts serves both Safari and the Focus Browser. Rules, CSS, the config contract and how to update selectors are in [Extensions/Safari/Tests/README.md](Extensions/Safari/Tests/README.md).

## Tests

```sh
swift test --package-path Packages/FocusKit   # 54 unit tests on the Mac: schedules, windows, streaks, shield buttons, storage
node --test Extensions/Safari/Tests/          # 15 tests: URL rules, manifest, CSS gating
scripts/test-simulator.sh                     # everything in the iOS Simulator (below)
```

`scripts/test-simulator.sh` runs 71 tests on an iPhone 18 Pro simulator: the
unit tests, 16 UI tests that drive the app, and an end-to-end Safari test.

- The UI tests cover onboarding, Focus Mode on and off, a timer session, strict mode, the Block screens (Shorts & Reels, websites, schedules, limits), Mindful Pause (skip and continue), Progress, every tab, the Live Activity on the Lock Screen, and the Focus Browser on live YouTube (the Shorts feed is blocked, and a Short opens as a normal video).
- The Safari test turns the extension on in the Settings app, then checks in Safari that the Shorts feed is blocked and a Short opens as a normal video.

Screenshots of each step are saved in the result bundle under `build/`; open it in Xcode.

The Focus Browser and Safari tests load YouTube, so they need network access.
Screen Time can't be authorized in the Simulator, so blocking apps, schedules
and limits still have to be checked on an iPhone.

GitHub Actions runs the Mac tests and a build (`.github/workflows/ios.yml`).

Debug builds accept launch arguments for trying the UI in the Simulator:
`-FocusResetData`, `-FocusSkipOnboarding`, `-FocusDemoData` (sample history),
`-FocusTab progress`, `-FocusBrowse youtube`, `-FocusBrowseURL <url>`,
`-FocusPause instagram` and `-FocusStartTimer 25`.

After changing `project.yml`, regenerate the project with
[XcodeGen](https://github.com/yonaskolb/XcodeGen): `xcodegen generate`.

## Privacy

Everything stays on the iPhone. There are no accounts, servers or analytics.
Screen Time gives Focus anonymous tokens instead of app names. The usage report
runs in a sandbox that can't send data anywhere. The Safari extension only runs
on the five sites above and reports counts, never URLs or page content.

## Known limits

- No App Store app can remove the Reels tab or Shorts inside the native apps. Focus blocks the whole app instead, or cleans up the web version.
- Shielding the Instagram app also makes iOS restrict instagram.com in Safari. To use Reels-free Instagram on the web, leave the app out of your distracting apps and delete it, or use the Focus Browser.
- Google may block YouTube sign-in inside the Focus Browser. Signed-out YouTube works.
- Mindful Pause needs one Shortcuts automation per app, and iOS may show the app for a moment before the pause appears.
- Selectors for YouTube, Instagram and Facebook break when those sites change their markup; see the update guide linked above.
- Screen Time behaviour (shields, schedules, limits) can only be tested on a real device. In this repository it has been compiled and unit-tested, not yet run on a device. The rest of the app, the Focus Browser and the Safari extension have been tested in the Simulator.

## More

- [docs/RESEARCH.md](docs/RESEARCH.md): how iPhone Shorts and Reels blockers work, with open-source projects, Apple's limits and sources.
- [docs/ANDROID_APP_ANALYSIS.md](docs/ANDROID_APP_ANALYSIS.md): how the Android app works, the bugs found, and how each feature maps to iOS.
