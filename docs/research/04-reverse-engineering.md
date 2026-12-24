# Reverse-engineering notes: how in-app blockers work, and which selectors are current

Date: 24 Dec 2026. Companion to [01-competitors.md](01-competitors.md) (market and features),
[02-distraction-catalog.md](02-distraction-catalog.md) (what to block) and
[03-android-platform.md](03-android-platform.md) (platform and Play policy).

## Method

- **Downloads.** 16 competitor APKs and the current Instagram, YouTube, WhatsApp, Facebook and
  Snapchat builds (arm64 splits) were fetched from APKPure with `apkeep`. APKPure has shipped
  modified apps in the past, so the files were treated as untrusted. They were analysed
  statically on the Mac and never installed on a real phone.
- **Tools.** `jadx` 1.5.7 for code, `aapt2 dump` for manifests, accessibility configs and
  resource-id tables, `apksigner` for signatures, and `ripgrep` for the scans.
- **Signatures.** The target APKs carry the expected publisher certificates (Meta Platforms,
  Google, WhatsApp LLC, Snap). The YouTube APK uses Google's v3.1 key rotation, which is why it
  would not install over the different signature of the YouTube copy bundled in the emulator
  image. That mismatch is normal for emulator images and is not a sign of tampering.
- **Live check.** YouTube 20.10.41 was driven on an Android 16 (API 36) emulator, signed out, and
  its view hierarchy dumped with `uiautomator` on Home, on the Shorts tab, and after Back.
  Instagram, WhatsApp, Snapchat and Facebook need an account, so they were checked only through
  their resource tables.
- **Tools the request named.** The "REA from Open" toolkit could not be identified, so the
  standard open tools above were used instead.
- **What is stored.** Decompiled code stays outside the repository (`~/focus-re`). This file
  records only techniques and the names of view ids, which describe the target apps' UI.
  No competitor code was copied into Focus.

## How the competitors detect and block

Event and flag masks are as declared in each app's `accessibility-service` XML.

| App (package, version) | Service config | How it detects | How it exits | Where its rules live |
|---|---|---|---|---|
| NoScroll, Curizic (`com.newswarajya.noswipe.reelshortblocker` 2.1.4) | Clicks, long clicks, window state, content, scrolls, touch and gesture start/end; flags: report view ids, interactive windows, key-event filtering, enhanced web | Per-platform "detectors" of four kinds: by id, by content description, by resource name, by browser URL. Each detector has params (id, class, text, description, exact match, must be visible, focusable). Per-device "calibration" of overlay geometry for phone, tablet and landscape | Back or Home, plus an overlay mode | Downloaded from its own backend (platform and calibration configs); no target ids in the APK |
| NoScroll (`uz.ravshanbaxranov.noscroll` 1.8.0) | Window state and content; report view ids; fixed `packageNames` list | Hard-coded per app. Instagram: tab ids (`feed_tab`, `search_tab`, `direct_tab`), `reel_viewer_root` for stories, `action_bar_search_edit_text` for Explore. YouTube: `tabs_bar_text_tab_view`, `youtube_logo`, `reel_watch_fragment_root`. Facebook: the `StoryViewerActivity` window class for stories, and the selected `ActionBar$Tab` for Marketplace. Snapchat: a screen classifier from ids (`favorite`, `chrome_title`, `df_large_story`, `ff_item`, camera, profile, search, `map_chrome/*`) plus the `opera_content_index` description of Snap's player. Threads: `barcelona_tab_*` tags | Back, Home | In the APK |
| ScrollGuard (`com.luderapp.scrollguard` 1.3.4) | Clicks, window state, content, scrolls, context clicks; include not-important views, report view ids | No target ids in the APK. A `remoterules` package models them (`SimpleReelsRules(reelsIds)` per app, `SnapchatRules(spotlightIds)`, `HomeReelsRule`); per-app settings such as "allow reels in Messenger" are stored in Room | Back | Fetched remotely |
| StayFocused (`com.stayfocused` 13.2.2) | Interactive windows, report view ids, include not-important views; gestures | A feature table: YouTube Shorts `reel_player_page_container`; Instagram Reels `clips_video_container`, Stories `reel_viewer_root`; Snapchat Spotlight `spotlight_container`, Stories `df_large_story`; WhatsApp Status `playback_pager`, Channels `follow_channel_button` / `newsletter_quick_forwarding_pill_container_key`. Facebook Reels: the word "Reel" in 14 languages on a selected node, or on a non-clickable node at least 3/4 of the screen tall. Search keywords from YouTube `search_query` and Instagram `serp_journey_header_query_text`. more than 20 browser address bars | Back, Home, Recents, lock screen | In the APK |
| Block Scroll, ArkTech (`com.arktechplugins.blockscroll` 2.0.12) | Clicks, window state, content, scrolls; report view ids | Instagram `clips_video_container`; YouTube `reel_player_page_container`, `reel_recycler`; Snapchat Spotlight `favorite`, Discover `df_large_story`; LinkedIn `media_viewer_video_controller_widget_presenter_container`. Facebook Reels by descriptions: "Tap to show video controls" plus "Navigate to your Reels profile" or "Reels tab details". X by the `VideoTab` tag or "Dock video player". Web by URL (`facebook.com/reel/`, `youtube.com/shorts/`, `instagram.com/reel`) | Facebook: tap the "Home, tab" node, then Back if the reel is still there 800 ms later. X: tap Home in the bottom quarter, or open `twitter://timeline`. Others: Back | YouTube and TikTok ids can be overridden from Firebase Realtime Database (`DetectionConfig`) |
| ShortsReels Blocker (`com.tlt.shortsreelsblocker` 1.0.0) | Window state and content; report view ids; Instagram and YouTube only | A viewer id (`clips_viewer_view_pager`, `clips_viewer_container`, `root_clips_layout` / `reel_player_page_container`, `reel_recycler`, `reel_watch_player`, `reel_watch_fragment_root`) that is visible and at least 60% of the window tall. Otherwise the Reels tab (`clips_tab`) selected, or a "Shorts" label in the bottom 20% that is selected | Back, throttled to one per 700 ms, plus a 1.5 s full-screen message overlay | In the APK |
| un:short (`com.muuu.unshort` 1.14.1) | Two services: Shorts blocker and a beta feed blocker; gestures | Instagram `clips_viewer_view_pager`; YouTube `reel_player_page_container` with `pivot_bar`; TikTok `video_view_pager`. The feed blocker defines per-app feed containers, post-signature ids (Instagram `row_feed_*`), the home tab, and exclusions; for Threads it uses Compose tags (`MainFeedScreen`, `FeedPostRow`) | Home, Back, gestures | In the APK |
| Shortstop (`com.ladeon.shortstop` 10.7) | All event types, 10 ms notification timeout | Instagram `clips_viewer_view_pager`, `clips_video_container`, `clips_ufi_component`, tabs; YouTube `reel_recycler`, `reel_player_page_container`; Snapchat `favorite`, `df_large_story` | Back | In the APK; community stats from its backend |
| one sec (`wtf.riedel.onesec` 3.2.0) | Window state and content; declares `isAccessibilityTool=true` | Instagram `root_clips_layout`, `reel_viewer_root`; YouTube `reel_watch_fragment_root`; Snapchat `spotlight_container`; WhatsApp `updates_list`; X `mediacontroller_progress` | Friction screen | In the APK |
| ScreenZen (`com.screenzen` 2.9.7) and AppBlock (`cz.mobilesoft.appblock` 7.24.1) | Window state, content, windows changed | ScreenZen: Snapchat Spotlight ids, Instagram `clips_media_component`, YouTube `reel_player_underlay` (also for the ReVanced YouTube package). Both watch System UI and Settings ids (quick-settings task manager, user switcher, device-admin screen, uninstall dialog) to stop users from disabling them | Back, Home | In the APK; AppBlock also uses Firebase Remote Config |

Smaller apps follow the same pattern. Anti Scroll still uses ids that no longer exist (see the
next section), which is how blockers silently stop working. No Shorts and Zero Scroll keep no
ids in the APK, so they must load them remotely. The Flutter app `com.Abbas.ReelandShortsBlock`
keeps its logic in Dart and only exposes browser address-bar ids in Java.

### What this means for Focus

1. **One technique wins.** Every app uses AccessibilityService. They find a full-screen viewer
   by resource id, confirm with its size or a selected tab, and press Back.
2. **Selectors rot, so the leaders ship them as data.** NoScroll (Curizic) and ScrollGuard load
   their detection rules remotely, Block Scroll can override its YouTube and TikTok ids
   remotely, and No Shorts keeps no ids in the APK at all. Apps with ids
   hard-coded in the APK go stale. Anti Scroll is an example.
3. **Facebook has no view ids.** The Facebook APK declares 27 id resources, almost all for
   background jobs, because the UI is built with Litho. Everyone detects Facebook by English or localized
   labels and by the story activity's class name. Expect it to break across languages.
4. **Compose and React Native apps expose tags, not ids.** Threads, X and Snapchat report bare
   names such as `VideoTab`, `FeedPostRow` and `search-textfield`. The platform's lookup by id
   cannot find these, so Focus walks the tree, bounded to 1,500 nodes, only for those rules.
5. **The best exits switch tabs before pressing Back.** On a tab, Back may leave the app
   entirely, for example when Instagram opens straight into Reels. Tapping the Home tab keeps
   the user in the app. Block Scroll and the best apps check again afterwards and fall back to Back.

## Running the competitors on the emulator

All runs used a throwaway Android 16 (API 36, arm64) test emulator with YouTube 20.10.41 signed
out. Only one blocker was enabled at a time.

| App | Result |
|---|---|
| NoScroll, Curizic (`com.newswarajya.noswipe.reelshortblocker` 2.1.4) | Could not run. APKPure only has its 32-bit (`armeabi-v7a`) native split, and Android 16 emulator images are 64-bit only. The base APK refuses to install without that split. Making it run would mean re-signing someone else's app, which was not done. Its behaviour above comes from static analysis only. |
| NoScroll (`uz.ravshanbaxranov.noscroll` 1.8.0) | Installs, then exits: Google Play's licence check (PairIP) fails without the Play Store and kills the process, so the accessibility service never binds. |
| 12 of the 16 apps | Contain the same PairIP licence check, so they only run when installed from Google Play. |
| No Shorts (`com.app.noshorts` 1.3) | Ran. Its service asks for every event type and every feedback type. Blocking is off until the user flips a per-app switch. With Shorts switched on, YouTube was back on Home within 0.9 s in 3 of 3 runs, and no message was shown. |
| Focus (this build) | Detects the Shorts tab 200–300 ms after the tap (the guard's own log), taps Home, and shows the block card. 3 of 3 runs, plus daily limit, pass, browser and scroll-nudge runs. |

One platform detail showed up during these runs: force-stopping an app unbinds its
accessibility service, and the system did not bind it again until the setting was toggled.
A crash, by contrast, is restarted automatically. Focus should tell users not to force-stop it.

## Selectors checked against the current target versions

✓ = present in the app's resource table today. ✗ = used by a competitor or by old Focus code,
but missing from the current build.

**Instagram 460.0.0.45.74.** Internally, Instagram calls stories "reel" and Reels "clips".
- ✓ Reels: `clips_viewer_view_pager`, `clips_viewer_container`, `root_clips_layout`, `clips_video_container`, `clips_tab`
- ✓ Stories: `reel_viewer_root`, `reel_viewer_media_container`, `reels_tray_container` (the tray in the feed)
- ✓ Tabs: `feed_tab`, `search_tab`, `direct_tab`, `profile_tab`, `creation_tab`
- ✓ DM thread: `direct_thread_header`, `row_thread_composer_bottom_container`, `message_list`
- ✓ Search and Explore: `action_bar_search_edit_text`, `serp_journey_header_query_text`
- ✗ `reel_viewer_container`, `clips_viewer_clippy_view`, `clips_viewer_clippy_layout`, `reels_viewer`, `reels_tray`, `tab_home`, `navigation_home`

**YouTube 21.51.370, and 20.10.41 checked live.**
- ✓ Shorts: `reel_watch_fragment_root`, `reel_player_page_container`, `reel_recycler`, `reel_watch_player`, `reel_time_bar`, `reel_player_underlay`
- ✓ Other: `pivot_bar` (bottom tabs; labels exposed as text and description), `results`, `watch_player`, `youtube_logo`, `search_query`
- ✗ `shorts_container`, `shorts_player_page_container`, `shorts_player`, `shorts_feed`, `player_fragment`, `reel_watch_fragment_container_parent`, `tab_home`, `bottom_tab_home`, and `reel_progress_bar`, which 20.10 still had

**WhatsApp 2.26.49.97.**
- ✓ `playback_pager` (status viewer), `updates_list` (Updates tab), `follow_channel_button`, `newsletter_quick_forwarding_pill_container_key`, `bottom_nav`, `conversations_coordinator_layout`

**Snapchat 14.37.0.56.**
- ✓ `spotlight_container`, `df_large_story` (Stories and Discover page), `favorite`, `ff_item` (chat list rows), `ngs_chat_icon_container`, `ngs_camera_icon_container`, `ngs_spotlight_icon_container`, `ngs_map_icon_container`
- ✗ `chrome_header`, `spotlight_view_count`, `spotlight_attribution_title`

**Facebook 591.1.0.61.56.** No usable ids. Detect by descriptions, labels and activity class names.

**Live behaviour on YouTube 20.10.41.**
- The Shorts tab shows `reel_watch_fragment_root` over 87% of the screen.
- The tab button reports `selected=true` with the description "Shorts". So does its label.
- Back from the Shorts tab returns to the Home tab. No `reel_*` node stays visible after that.

## Problems found in the old Focus detection

- **Wrong ids.** It treated `reel_viewer_*` ids as Reels, but they belong to the Stories viewer.
  Most of the ids it looked for (`reel_viewer_container`, `clips_viewer`, `shorts_container`,
  `shorts_player`, `tab_home`, ...) no longer exist.
- **False positives everywhere.** Text matches such as "contains *reel*" or "*Short*" also match
  the Reels and Shorts tab labels, which are on screen in almost every view of both apps.
- **Normal Mode never blocked.** `AppSettings.shouldBlockContent` returns false outside Focus
  Mode, although the README says Normal Mode blocks Reels and Shorts.
- **Battery drain.** It fetched the window tree for every event from every app, and logged each
  event, before checking whether the app mattered.
- **Gestures that never ran.** The counter-scroll gestures need `canPerformGestures`, which is
  not declared, so they were silently skipped.

The new guard, described in the [research index](README.md), replaces this path.
The old classes still serve whole-app blocking and the adult-content filter.
