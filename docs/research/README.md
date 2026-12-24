# Focus research and the distraction guard

Research done on 24 Dec 2026 for the Android app, plus how the new distraction guard is built.

| File | What it covers |
|---|---|
| [01-competitors.md](01-competitors.md) | About 45 apps (NoScroll, ScrollGuard, Shortstop, one sec, ScreenZen, Opal, Regain, AppBlock, ...): features, pricing, complaints, feature matrix, gaps, recommended roadmap |
| [02-distraction-catalog.md](02-distraction-catalog.md) | Every scroll surface worth blocking (short video, stories and status, infinite feeds, news), with packages, entry points and priority |
| [03-android-platform.md](03-android-platform.md) | AccessibilityService toolkit, Android 13–17 restrictions, Google Play accessibility policy, keeping the service alive on OEM phones, test matrix |
| [04-reverse-engineering.md](04-reverse-engineering.md) | How 16 competitor APKs detect and exit surfaces, and which view ids exist in today's Instagram, YouTube, WhatsApp, Snapchat and Facebook builds |

## The distraction guard

Code: `app/src/main/java/com/aryanvbw/focus/guard/`. Rules: `app/src/main/assets/guard_rules.json`.

```
FocusAccessibilityService ──events──▶ GuardController (worker thread)
                                        │ 1. which app is in front, which rules apply
                                        │ 2. RuleEvaluator: does a surface match? (EvalScope caches lookups)
                                        │ 3. GuardPolicy: allow or exit (mode, Focus Mode, pass, limit, chat)
                                        │ 4. exit steps: tap a safe tab → Back → Home, re-checking after each
                                        ▼
                                      GuardFeedback: block card with pass button, toasts, scroll nudge
```

- **Rules are data.** Each surface lists matchers and exit steps. The matcher kinds are
  `viewId`, `tag`, `text`, `window`, `url`, `allOf`, `anyOf`, `not` and `always`. Fixing a
  selector after an Instagram update is a JSON change with a unit test, not a code change.
  The format is ready for remote updates, which are not built yet.
- **Exits are verified.** After every step the guard waits 450 ms and checks again. If a
  surface comes back four times in eight seconds, the guard leaves the app instead of
  fighting it.
- **Modes per surface.**
  - Block.
  - Allow what friends send in chats: the reel from a DM plays, and swiping to the next one exits.
  - A daily time limit.
  - Allow.
  - Focus Mode overrides all of them, and passes too.
- **Passes.** The default is 3 a day, 5 minutes each. A pass is offered on the block card
  and switched off during Focus Mode.
- **Scroll nudge.** After 15 minutes (configurable) of continuous scrolling in a feed app, a
  full-screen pause asks whether to close the app or keep going for 5 more minutes.
- **Websites.** Short-video URLs (YouTube Shorts, Instagram and Facebook Reels, TikTok) are
  blocked in 13 browsers by reading the address bar.
- **Performance.** Events are coalesced per app. Right after a tap or scroll, checks run
  every 150 ms. During passive playback they slow to every 700 ms. Events from apps the guard
  does not handle are dropped before the window tree is fetched.
- **Whole apps.** The apps picked in Settings → Apps to close become synthetic rules (an
  `always` matcher with a Home exit), by default only during Focus Mode. The older blocking
  pipeline (overlays, gesture injection, `FocusDisruptActivity`) has been removed.

Covered in this version:

| App | Surfaces | Confidence |
|---|---|---|
| YouTube | Shorts tab and player | Verified live on 20.10.41 and by resource table on 21.51.370 |
| Instagram | Reels (tab and player), Stories | Resource table of 460.0.0.45.74 |
| WhatsApp, WhatsApp Business | Status, Channels, whole Updates tab (off by default) | Resource table of 2.26.49.97 |
| Snapchat | Spotlight, Stories and Discover | Resource table of 14.37.0.56 |
| Facebook | Reels, Stories | Beta: English labels and the story activity class |
| TikTok | Whole app | Package |
| X, LinkedIn | Full-screen video viewer | Beta: selectors taken from competitors, not verified |
| Browsers | Short-video URLs | Verified live in Chrome |

## Next steps, in priority order

1. **Check every surface on a phone with real accounts.** Instagram, WhatsApp, Snapchat and
   Facebook need a logged-in device. Save the `uiautomator dump` files as test fixtures, as the
   YouTube ones in `app/src/test/resources/fixtures/` are.
2. **Health checks.** Add a "Test now" button per app. Flag a supported app that is opened
   repeatedly with no detection on its installed version. (Done: the app now shows when the
   service is switched on but not running, or blocked by Android 17 Advanced Protection, and
   notifies when protection stops during a focus session.)
3. **Remote rule updates.** Serve `guard_rules.json` from this repository, verify a signature,
   and fall back to the bundled copy. This needs the INTERNET permission, which the app does
   not have today.
4. **Inspect other windows.** Picture-in-picture and split-screen windows: today only the
   active window is checked, so a Short that keeps playing in YouTube's mini player after a pass
   is not caught. (Done: `packageNames` is set at runtime to the supported apps, browsers and
   the apps the user picked.)
5. **More surfaces.** Instagram Explore and the feed's Shorts shelf (both need an overlay),
   Instagram Lite and Facebook Lite, ShareChat, Moj, JioHotstar Tadka and Netflix Clips.
6. **Google Play readiness.** Record the declaration video described in
   [../play-compliance.md](../play-compliance.md). The Play Console answers, the privacy policy,
   the Advanced Protection notice and the target API (37) are done.

Done since the first version: the legacy detectors (`ContentDetector`, `VideoContentDetector`,
`ScrollBlockingHandler`, gesture injection) are deleted, and whole-app blocking runs through
the guard. See [the audit](../audit/feature-audit.md) for the rest of the cleanup.
