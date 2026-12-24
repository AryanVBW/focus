# Focus: competitive landscape (December 2026)

Research for Focus (`com.aryanvbw.focus`), an open-source Android app that removes short-video and infinite-feed distractions inside the official apps by detecting the surface with an AccessibilityService and backing the user out, and that should grow into a broader focus app.

**Checked:** 24 December 2026.

## How this was researched

- **Store data.** Rating, rating count, install bucket, first-release date, last-update date, the "Contains ads" and "In-app purchases" badges, and the in-app price range come from each app's public Google Play listing (US, English), read on 24 Dec 2026. "Installs" is Play's public bucket (for example `100,000+`).
- **Complaints.** For 21 apps I pulled up to 160 one- and two-star reviews (Play's "most relevant" order) plus the 100 newest reviews from Google Play's public review feed, read them, and tallied themes by keyword (table in [section G](#g-cross-cutting-complaint-themes)). The percentages are indicative, not a survey.
- **Reddit could not be checked.** reddit.com returned a block page to this environment and web search returned no Reddit threads, so Reddit sentiment is not covered first-hand. Complaint findings rest on Play reviews, GitHub issues and vendor troubleshooting pages.
- **Vendor bias.** Several comparison articles used here are written by competitors: [applass.com](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026) markets MindfulGuard, the [dev.to comparisons](https://dev.to/ayumu_kitabayashi_8e0de96/reels-and-shorts-blockers-on-android-in-2026-what-actually-works-503n) are by minulo's maker, and the [engineering breakdown](https://dev.to/bellum_studio/how-android-instagram-reels-youtube-shorts-blockers-work-under-the-hood-2026-engineering--1lb9) is by BlockR's maker. I used them only for facts that can be checked against listings, and say so where a claim is self-reported.
- Content from sources was paraphrased for compliance with licensing restrictions.

## Key takeaways

1. **The Android category has converged on one technique.** Every serious in-app Reels/Shorts blocker uses an AccessibilityService, and none of the feed-level blockers uses a VPN ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)). They differ on coverage, reliability, how they handle reels sent in DMs, and monetization.
2. **Scale.** The largest dedicated in-app blocker is NoScroll by Curizic (1M+ installs, 34K ratings). Friction and whole-app tools are bigger: ScreenZen, one sec and Opal have 1M+ installs each, Regain 5M+, AppBlock and StayFree 10M+, Forest 50M+.
3. **2026 was crowded.** At least 20 of the apps below launched in 2025-2026. Most have fewer than 10K installs. The breakout is SocialLite (500K+ installs since March 2026), which grew on Instagram ads and draws one-star reviews for a paywall that appears only after onboarding.
4. **Silent failure is the top complaint everywhere.** The service gets killed by the OEM battery manager, or the target app's UI changes and detection stops while the app still says it is running. After that come paywalls, ads and broken "lifetime" deals, then phone lag or battery drain, then poor handling of reels sent by friends.
5. **The platforms now ship their own limits, all weak for adults.** YouTube has a Shorts feed limit that can be set to zero, but adults can dismiss it ([YouTube Help](https://support.google.com/youtube/answer/16671528?hl=en)). Instagram gives adults dismissible reminders only. Its new hard limits apply to US teens from February 2027 ([Captain Compliance](https://captaincompliance.com/education/meta-teen-accounts-protections-state-ag-agreement/)).
6. **Structural risk.** On Android 17, turning on Advanced Protection limits AccessibilityService to verified accessibility tools, so every blocker in this document stops working for those users ([The Hacker News](https://thehackernews.com/2026/10/android-17-advanced-protection-locks.html?hl=en_US)).
7. **The open-source field is thin.** Mindful (901 stars), DetoxDroid (591 stars), Scrolless (103 stars) and Curbox exist. None combines broad in-app coverage, DM-aware handling, detection rules that can be updated without an app release, and self-checks.
8. **The opening for Focus:** a free, open-source, ad-free and account-free blocker that is reliable, catches DM context, and covers India-heavy surfaces (WhatsApp Status, Instagram's Reels-first launch test in India, ShareChat, Moj, JioHotstar's Tadka tab), then grows into limits, schedules and sessions.

### Which "NoScroll" is noscroll.app?

The download button on [noscroll.app](https://noscroll.app/) links to `com.newswarajya.noswipe.reelshortblocker` (Curizic Apps). I confirmed this from the site's HTML on 24 Dec 2026. The name is crowded:

- Other Play apps called NoScroll: `uz.ravshanbaxranov.noscroll`, `com.Abbas.ReelandShortsBlock`, and `com.tlt.shortsreelsblocker` ("ShortsReels Blocker : NoScroll").
- `com.noscroll.nativebridge` is listed as Hootly, but its description calls the app NoScroll.
- `com.noscroll.antiscroll` is StopScroll.
- The GitHub project [Blueturboguy07/noscroll](https://github.com/Blueturboguy07/noscroll) is unrelated. Its README names `rules.noscroll.app` as the host for its rule files. I did not verify who owns that subdomain.

---

## A. In-app short-video blockers (Accessibility, official apps)

### A1. NoScroll (Curizic), the noscroll.app app

| | |
|---|---|
| Package / Play | `com.newswarajya.noswipe.reelshortblocker` · [Play](https://play.google.com/store/apps/details?id=com.newswarajya.noswipe.reelshortblocker) · [noscroll.app](https://noscroll.app/) · [Chrome extension](https://chromewebstore.google.com/detail/noscroll/bcbkphnlfpakampcbhbpijlmngmdelka) |
| Developer | Curizic Apps ([Curizic Technologies](https://curizic.com/)) |
| Rating / installs | 4.8 from 34,303 ratings · 1M+ · on Play since 16 Nov 2023 · updated 2 Dec 2026 |
| Pricing | Free with ads. In-app purchases $0.99-$49.00. The [site](https://noscroll.app/) lists Free as blocking Reels, Shorts and TikTok-style feeds plus Curious Mode. Premium adds One Reel Mode, advanced limits, schedules, analytics and priority support. |
| Platforms | Android, plus a Chrome extension |
| Covers | The site claims 20+ platforms; [applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026) counts 15+. Instagram, YouTube, Facebook and TikTok are confirmed. The Play listing adds a blocker for YouTube Shorts embedded inside other apps, plus app and website blocking. Reviews also mention Snapchat Discover, Instagram Stories and X toggles, with mixed results. |
| Mechanism | Accessibility. The site says detection runs only while a supported app is on screen. On detection the user picks the action: close the player, exit the app, or lock the screen ([Play](https://play.google.com/store/apps/details?id=com.newswarajya.noswipe.reelshortblocker)). Runs a foreground service. The site claims testing on MIUI 12-14. |
| Signature features | **Block All / Curious / One Reel plans.** Curious Mode lets you through once, then re-engages by itself. One Reel Mode (paid) lets one video play like a normal video without a feed. **Pause & Lockout:** a pause stays a short break. **Dynamic PIN:** changes every minute, or uses a date, time or OTP as the PIN so a partner or parent holds the key. **Strategy Dashboard:** scroll time, Shorts blocked, average session length. **Browser protection:** block a whole site or one section of it. Also a 6-week challenge and AI-generated quotes. |
| Common complaints | Taken from [Play reviews](https://play.google.com/store/apps/details?id=com.newswarajya.noswipe.reelshortblocker); 28% of the sampled low-star reviews say it stopped working, and 24% mention accessibility resets. **Reliability:** stops until accessibility is toggled, and updates broke it on specific phones (Note 10+ in July 2026, S23 Ultra in May 2026). **Performance:** phone lag, YouTube stuttering at one frame per second, battery drain. **Monetization:** full-screen ads, ads before a break or a mode switch, and a December 2026 tier change that left lifetime and premium buyers without features. **Feature behaviour:** One Reel Mode blocks pause, like, comment and the description. Reels sent by friends don't always play. **Coverage gaps:** Facebook Reels leak through the Video tab, Snapchat Discover is not blocked, Instagram Lite is not covered. **Collateral damage:** breaks Google Calendar drag-and-drop, keyboard word underlining and Pinterest saving, and a banking app (bKash) refused to run while it was reading the screen. |
| Copy | The ladder of modes (block, single pass, one-video), a pause that can't become a habit, a partner-held or time-based PIN, letting the user choose the action per detection, blocked-count and session stats, and explicit coverage of Shorts embedded in other apps. |
| Avoid | Ads in a focus app, ads as the price of a break, changing plans on paying users, a one-video mode so strict that normal interactions trigger it, and broad accessibility scope that collides with banking apps and keyboards. |

### A2. The other apps named NoScroll, and Hootly

| App | Package / Play | Developer | Installs (first release) | Model | Coverage and mechanism | Notes |
|---|---|---|---|---|---|---|
| NoScroll: Shorts Reels Blocker | `uz.ravshanbaxranov.noscroll` · [Play](https://play.google.com/store/apps/details?id=uz.ravshanbaxranov.noscroll) | Ravshan Baxranov | 1,000+ (29 Apr 2026) | No ads badge on Play, but the description says it shows ads and uses analytics | Instagram Reels, YouTube Shorts, TikTok, Facebook Reels, Snapchat Spotlight. Backs the user out of the feed. Also a full-app blocker, website blocking, custom apps, schedules, daily limit, a "take a breath" step before pausing, streaks, a widget, an optional minimal launcher, 9 languages. | One review (Sep 2026): blocking stops after a while and comes back only after a reboot. |
| NoScroll: Block Reels & Shorts | `com.Abbas.ReelandShortsBlock` · [Play](https://play.google.com/store/apps/details?id=com.Abbas.ReelandShortsBlock) | Fardeen Khan Abbas | 500+ | Ads | Instagram Reels and YouTube Shorts only, one switch | Minimal. |
| ShortsReels Blocker : NoScroll | `com.tlt.shortsreelsblocker` · [Play](https://play.google.com/store/apps/details?id=com.tlt.shortsreelsblocker) | LAKXMI BANDU RATHOD | 10+ (4 Oct 2026) | First day free, then a subscription ($0.99-$4.99) | Instagram and YouTube only. Presses Back when a Reel or Short opens, whether it came from the tab, the feed, a DM or a link, then shows a reminder. The service is scoped to Instagram and YouTube. | Clean statement of the baseline behaviour Focus needs. |
| Hootly: Block Reels & Shorts | `com.noscroll.nativebridge` · [Play](https://play.google.com/store/apps/details?id=com.noscroll.nativebridge) | DreamTap | 10+ (14 Jun 2026) | In-app purchases $4.99-$34.99 | Porn (250+ sites across 14 browsers, plus adult searches), YouTube Shorts, Instagram and Facebook Reels, any app, custom sites and keywords | The strictest self-control design found. **To disable:** type an 85-word personalised commitment sentence. **Anti-tamper:** blocks the Accessibility settings, Force stop and App info pages. **Lockdown:** Device Admin uninstall lock and a 24-hour mode that can't be undone. **Escape hatches:** 5, 15 or 30-minute passes, once a day. **Accountability:** a partner's name is shown whenever you try to disable it. |

**Copy / avoid.** Pick a distinct name, because "NoScroll" is saturated. Treat "back out whether opened from the tab, the feed, a DM or a link" as the minimum bar. Hootly-style anti-tamper is effective, but blocking system settings pages hurts trust and invites Play policy problems. If Focus offers it at all, it should be opt-in, time-boxed and come with an emergency exit.

### A3. StopScroll (Artilio)

| | |
|---|---|
| Package / Play | `com.noscroll.antiscroll` · [Play](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll) |
| Developer | Artilio |
| Rating / installs | 4.7 from 9,190 · 100K+ · released 22 Jan 2024 · **last updated 6 Jan 2026**, almost a year before this check |
| Pricing | Ads. One-time purchases $2.99-$16.99. A November 2026 review mentions a $10 monthly charge. |
| Platforms | Android 11 or later, the strictest minimum in its category ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)) |
| Covers | Instagram, YouTube, Facebook, TikTok, Snapchat |
| Mechanism | Accessibility. The description says no data is saved. |
| Signature features | Block-all mode, a daily-limit tab, a break mode, a soft mode that warns instead of blocking ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)), and stats on time spent in Shorts, Reels and TikTok ([Play](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll)). |
| Common complaints | 33% of sampled low-star reviews say it works for a day, then stops, and users reinstall to recover. Other complaints: fails on Xiaomi and Poco; misses Facebook's Reels section; leaks through Brave and Chrome; stops the Facebook feed from refreshing; interferes with a banking app; too many ads. |
| Copy | A soft "warn, don't block" mode, and one simple daily-limit view. |
| Avoid | Letting maintenance lapse, and recovery paths that depend on reinstalling. |

### A4. Shortstop (shortstop.app)

| | |
|---|---|
| Package / Play | `com.ladeon.shortstop` · [Play](https://play.google.com/store/apps/details?id=com.ladeon.shortstop) · [shortstop.app](https://shortstop.app/) (the site links to this package) |
| Developer | Missyl |
| Rating / installs | 4.0 from 813 · 50K+ · released 14 Jan 2026 · updated 21 Dec 2026 |
| Pricing | Free download with ads and a cap: it stops blocking after a set number of blocks ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)). Premium is a subscription or lifetime ($3.79-$94.99). Reviews describe a one-day trial and a $30 up-front charge with a three-day refund window. |
| Platforms | Android. The [site](https://shortstop.app/) says Android 7+, applass says Android 9+. Under 5 MB. |
| Covers | YouTube Shorts; Instagram Reels, the Explore tab, and the "For you" feed (put behind a curtain); Snapchat Spotlight; Facebook Reels; TikTok (whole app); any other app (whole app) |
| Mechanism | Accessibility only. No VPN, no account. |
| Signature features | One daily limit shared across all short-video apps. Schedules. **Strict Mode:** to turn it off you wait a few minutes, then type a sentence. 10-minute breaks, with a daily number of breaks you choose. Reels from friends can stay visible. Daily "time reclaimed" compared with your usage before Shortstop. |
| Common complaints | Half of sampled low-star reviews are about price: the core feature is behind a paywall the listing doesn't mention, and a questionnaire leads into the paywall. Others: an ad on every app open, crashes, setup stuck on a Galaxy Z Flip 5 ([Play reviews](https://play.google.com/store/apps/details?id=com.ladeon.shortstop)). |
| Copy | A shared short-video budget, "wait then type a sentence" as the strict-mode exit, a daily quota of breaks, and the Instagram "For you" curtain. |
| Avoid | A free download that is really a paywall. |

### A5. ScrollGuard

| | |
|---|---|
| Package / Play | `com.luderapp.scrollguard` · [Play](https://play.google.com/store/apps/details?id=com.luderapp.scrollguard) · [scrollguard.app](https://scrollguard.app/) |
| Developer | Breakthescroll (Luder) |
| Rating / installs | 4.7 from 4,736 · 100K+ · released 5 Jan 2024 · updated 21 Dec 2026. Reached #1 on Hacker News ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)). |
| Pricing | No ads. In-app purchases $2.99-$69.99. The core is free; per-app controls and custom scroll detection are paid ([site FAQ](https://scrollguard.app/)). Reviews say reels sent by friends, choosing which apps to block, and hiding Instagram's main feed are paid, and one cites about $85 for lifetime. |
| Platforms | Android and iPhone, built differently on each (on iPhone it works through Safari, per [dev.to](https://dev.to/ayumu_kitabayashi_8e0de96/reels-and-shorts-blockers-on-android-in-2026-what-actually-works-503n)) |
| Covers (Android) | Instagram, YouTube, TikTok, Facebook, Snapchat, Reddit, LinkedIn, plus the Explore and For You pages ([site](https://scrollguard.app/)) |
| Mechanism | Accessibility detects the feed and swipe gestures. Blocking puts a black full-screen overlay over the feed. Device Admin is used for optional uninstall prevention ([Play](https://play.google.com/store/apps/details?id=com.luderapp.scrollguard)). |
| Signature features | **Anti-Scroll Mode:** a pop-up after too much scrolling, with per-app sensitivity. Other features: a "Chill" mode, Strict Mode with a password to hand to an accountability partner, custom break messages, pauses with limits, scheduled allowance windows that lock back on by themselves, usage stats. |
| Common complaints | **Overlay quality:** shows up late, so the first part of a reel is visible; covers only part of the reel while the audio keeps playing; feels "vibe-coded". **Battery:** one Galaxy S24 Ultra review reports screen-on time falling from 8-12 hours to about 4.5. **False positives:** one soft-locked phone, and black "ad blocked" overlays the user never asked for. **Paywalls:** basics are paid, including reels sent by friends. **Reliability and coverage:** permissions get re-requested, Facebook Reels leak, the web versions aren't covered ([Play reviews](https://play.google.com/store/apps/details?id=com.luderapp.scrollguard)). |
| Copy | Doomscroll detection with adjustable sensitivity, a strict mode whose password a partner holds, and scheduled allowance windows. |
| Avoid | An overlay that doesn't mute audio or navigate away, and charging for reels sent by friends. |

### A6. DeepLock

| | |
|---|---|
| Package / Play | `com.deeplock.app` · [Play](https://play.google.com/store/apps/details?id=com.deeplock.app) |
| Developer | Sangamesh Studio |
| Rating / installs | Not shown · 1,000+ · released 2 May 2026 · updated 17 Nov 2026 |
| Pricing | **Free:** unlimited focus sessions, app limits on 2 apps, Feed Lock on 1 feed, Sleep Guard on 1 app. **Pro:** $1.99/month or $15.99/year in the US, ₹200/month or ₹1,500/year in India ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)). |
| Platforms | Android |
| Covers | Instagram Reels and YouTube Shorts only |
| Mechanism | Feed Lock is optional. It uses Accessibility scoped to Instagram and YouTube, and presses Back or Home. App limits use Usage Access plus an overlay ([Play](https://play.google.com/store/apps/details?id=com.deeplock.app)). |
| Signature features | **Auto Guard:** an urge-surfing exercise before the app closes or locks. **Sleep Guard:** bedtime blocking. Focus sessions of 25, 60 or 90 minutes. A Clean Days calendar, streaks, widgets. |
| Common complaints | Too new for a review signal. Applass notes that its Data safety entry declares collection and that analytics receive some app-usage events. |
| Copy | An urge-surfing interstitial, and a calendar of clean days. |
| Avoid | Two-app coverage, and analytics on usage. |

### A7. MindfulGuard

| | |
|---|---|
| Package / Play | `com.anonymous.mindfulguard` · [Play](https://play.google.com/store/apps/details?id=com.anonymous.mindfulguard) · marketed on [applass.com](https://applass.com/) |
| Developer | Listed as ABU HASAN AL MOBARAK |
| Rating / installs | Not shown on Play (applass quotes 4.67) · 1,000+ · released 25 Oct 2025 · updated 2 Dec 2026 |
| Pricing | Free plan with three focus sessions a day. Premium from $3.99/month ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)); in-app purchases $2.99-$49.99. Claims no ads and no analytics. |
| Platforms | Android |
| Covers | Instagram Reels, TikTok, YouTube Shorts, Facebook Reels, Snapchat Spotlight. Per applass it also blocks the same feeds in Chrome. |
| Mechanism | Accessibility for Reel Guard. App blocking is described as using the UsageStats API ([AlternativeTo](https://alternativeto.net/software/mindful-guard/about/)). |
| Signature features | A daily limit and a per-session limit for each platform. A quick focus timer (5-60 minutes), weekly schedules, block lists. |
| Common complaints | Too new for a review signal. The only review the sample returned is a 3-star "it works" ([Play](https://play.google.com/store/apps/details?id=com.anonymous.mindfulguard)). |
| Copy | Per-session limits alongside daily ones (a daily cap alone can be spent in one sitting), and covering the same feed in the browser. |
| Avoid | Capping the free tier by sessions per day. |

### A8. Cool Snail (coolsnail.app)

| | |
|---|---|
| Package / Play | `com.coolsnail.blockshortvideos` · [Play](https://play.google.com/store/apps/details?id=com.coolsnail.blockshortvideos) · [coolsnail.app](https://coolsnail.app/) · [Devpost](https://devpost.com/software/cool-snail-block-apps-reels) |
| Developer | Miriam Bárcenas Rincón |
| Rating / installs | Not shown · 50+ · released 6 Sep 2026 |
| Pricing | The four core tools are free. PRO ($3.39-$79.99) adds deeper statistics and an optional 30-day commitment lock. |
| Platforms | Android |
| Covers | Short-video blocking on Instagram Reels, YouTube Shorts, TikTok and X's video feed. Infinite-scroll pagination on Reddit and X. Time controls on Instagram, YouTube, TikTok, Reddit, X, Facebook and LinkedIn. |
| Mechanism | Accessibility |
| Signature features | **Pagination:** Reddit and X are split into pages of 20 posts, with a 3-second pause before you can continue. **Reel reminder:** a nudge after every three Reels in the Instagram feed. **Snail bubble:** a floating counter of time in the current app, total social time, and posts seen. Videos sent by friends get a pass. Allowed hours, and an automatic exit at the limit ([Play](https://play.google.com/store/apps/details?id=com.coolsnail.blockshortvideos)). |
| Copy | Pagination plus a post counter: the best model found for infinite text feeds where there's no single surface to block. |
| Common complaints | None yet (50+ installs). |
| Avoid | Nothing notable yet; too new to judge. |

### A9. BlockR (Bellum Studio)

| | |
|---|---|
| Package / Play | `reel.blockr` · [Play](https://play.google.com/store/apps/details?id=reel.blockr) · [blockr.download](https://blockr.download/) · [benchmark repo](https://github.com/bellumstudio/android-reels-blocker-benchmarks) |
| Developer | BellumStudio |
| Rating / installs | Not shown · 10+ · released 19 Dec 2026 |
| Pricing | Free in all six apps, no ads. Pro ($2.99-$19.99) adds themes, a custom block screen and a lock code. |
| Platforms | Android 8.0+ ([benchmark repo](https://github.com/bellumstudio/android-reels-blocker-benchmarks)) |
| Covers | **Short video:** Instagram Reels wherever they open, YouTube Shorts, TikTok (videos covered; inbox and profile usable), Facebook Reels, Reddit's full-screen video feed, Snapchat Spotlight. **Instagram extras:** hide the Reels tab, block Stories, hide the Explore grid while keeping search, stop the home feed after the first posts ([Play](https://play.google.com/store/apps/details?id=reel.blockr)). |
| Mechanism (self-reported) | **Scope:** Accessibility limited by `packageNames` to the six apps. **Block sequence:** covers the player with an overlay on the first frame and mutes audio before sending `GLOBAL_ACTION_BACK`. **Throttling:** about 100 ms between looks, text queries capped at 1 Hz. **DM context:** tracks whether the Reels viewer was entered from a chat, lets that first reel play, and closes the viewer when the pager moves to the next video. **Health:** notifies the user if Android kills the service. **Footprint:** 2.65 MB; no ad, analytics or crash SDKs; internet used only for billing ([dev.to](https://dev.to/bellum_studio/how-android-instagram-reels-youtube-shorts-blockers-work-under-the-hood-2026-engineering--1lb9), [repo](https://github.com/bellumstudio/android-reels-blocker-benchmarks)). |
| Signature features | **Limits and sessions:** per-app daily limits for any app, with a "Done for today" screen; focus sessions from 15 minutes to 8 hours. **Commitments:** the same hours blocked every day, for up to 30 days. **Strict lock:** 24 hours, 3 days or 7 days; ending early takes a 30-second wait and typing BREAK. **Other:** reels from friends play once; widgets; a weekly summary image. It also publishes an ADB harness for measuring scroll jank and RAM. |
| Common complaints | None yet. Every claim above is self-reported. |
| Copy | Nearly all of its engineering practices: package scoping, throttling, cover plus mute before Back, DM-context tracking, and service-death notifications. |
| Avoid | Nothing observed yet. Verify the claims on real devices. |

### A10. un:short

| | |
|---|---|
| Package / Play | `com.muuu.unshort` · [Play](https://play.google.com/store/apps/details?id=com.muuu.unshort) |
| Developer | muuu |
| Rating / installs | Not shown · 1,000+ · released 16 Nov 2025 · updated 15 Dec 2026 |
| Pricing | Free with ads and a daily cap on "instant viewing". Premium removes the cap ($1.99-$14.99). |
| Platforms | Android |
| Covers | YouTube Shorts, Instagram Reels, Facebook Reels, Naver short videos, TikTok. A beta pauses the home feeds of Instagram, YouTube, Threads and Facebook. |
| Mechanism | Accessibility plus an overlay. It adds a wait before watching rather than blocking. |
| Signature features | **Flip to pause:** the wait timer runs only while the phone lies face-down (30 seconds by default). **Tasks first, Shorts later:** finish your to-dos to unlock. Also a sleep mode, an option to hide the instant-view button, and hourly stats. |
| Common complaints | Little signal yet. One 3-star review says it stops working partway through ([Play](https://play.google.com/store/apps/details?id=com.muuu.unshort)). The listing itself warns that detection may vary with Android and target-app versions. |
| Copy | Face-down waiting is physical friction that needs no hardware. A task gate. |
| Avoid | Selling the way past the friction. |

### A11. Unhook (DDJ A1)

| | |
|---|---|
| Package / Play | `com.ddj.angie1.unhook` · [Play](https://play.google.com/store/apps/details?id=com.ddj.angie1.unhook) |
| Rating / installs | 3.4 from 91 · 1,000+ · released 27 Aug 2026 · updated 22 Dec 2026 |
| Pricing | Free. A banner ad appears only after blocking starts. No in-app purchases. |
| Platforms | Android |
| Covers | Instagram Reels, YouTube Shorts, TikTok, Facebook Reels, X videos, Snapchat Spotlight, Reddit Watch |
| Signature features | **Video-count presets.** Light: 10 videos, then a 5-minute block. Normal: 3 videos, then 15 minutes. Strict: blocked the moment the feed opens. **On the limit:** choose between Back and Home; Shorts are paused so they don't keep playing in a small window. **Turning it off:** a 30-second wait before switching to Off. **Status:** a "Detection active" indicator, a **Test now** button, and an alert if accessibility gets turned off. Battery guidance for Samsung and Xiaomi. |
| Common complaints | Blocking is weak; Facebook doesn't work; one user suspects data sharing ([Play reviews](https://play.google.com/store/apps/details?id=com.ddj.angie1.unhook)). |
| Copy | Count-based budgets, a "Test now" self-check, and pausing playback before leaving. |
| Avoid | A banner ad, even a small one, undercuts trust in an app that reads the screen. |

### A12. WallHabit

| | |
|---|---|
| Package / Play | `com.wallhabit.app` · [Play](https://play.google.com/store/apps/details?id=com.wallhabit.app) · [wallhabit.com](https://wallhabit.com/blog/instagram-without-reels/) |
| Developer | Stomper |
| Rating / installs | 4.4 from 2,014 · 100K+ · released 31 Mar 2024 · updated 25 Oct 2026 |
| Pricing | Subscription, $5.99/month or $39.99/year on the US App Store ([dev.to](https://dev.to/ayumu_kitabayashi_8e0de96/reels-and-shorts-blockers-on-android-in-2026-what-actually-works-503n)). In-app purchases $3.99-$59.99. A review says the free tier stops at three apps and has no custom schedule. |
| Platforms | Android, iOS, Chrome extension |
| Covers | Shorts and Reels, or whole apps |
| Mechanism | A commitment device: hold a button for a few seconds to get in. Uses Accessibility. |
| Common complaints | Samsung phones slowed down, hard-crashed and rebooted (2024-2025 reviews); YouTube became laggy with broken volume and pause; blocking stopped on a Galaxy S23 Ultra (later fixed); subscription fatigue ([Play reviews](https://play.google.com/store/apps/details?id=com.wallhabit.app)). |
| Copy | Hold-to-unlock as a cheap friction primitive. |
| Avoid | Heavy accessibility work that hurts Samsung devices. |

### A13. No Shorts

`com.app.noshorts` · [Play](https://play.google.com/store/apps/details?id=com.app.noshorts) · developer "Sarkari Exam app, Sarkari Result" · 4.4 from 3,949 · 100K+ · ads, no in-app purchases.

- **Complaints:** the service switches itself off and the permission has to be granted again, and it fails on newer YouTube versions.
- **One serious allegation (unverified):** a November 2026 review says that after an update the app used screen control to open Messenger and send adverts to contacts.
- **Lesson:** an ad-funded app holding the accessibility permission is a trust risk. Focus's open-source, no-ads position is a real differentiator.

### A14. Other 2025-2026 entrants (small)

| App | Package | Installs · first release | One-line note |
|---|---|---|---|
| MindGuard | `com.nitsofts.focusapp` · [Play](https://play.google.com/store/apps/details?id=com.nitsofts.focusapp) | 100+ · Jun 2026 | Blocks apps and Reels; ads |
| MS - Block Shorts & Reels | `com.focus.mindfulscroll` · [Play](https://play.google.com/store/apps/details?id=com.focus.mindfulscroll) | 100+ · Jun 2025 | Tracks and limits TikTok, Reels and Shorts time |
| ScrollBrake | `com.phonegate.shortblocker` · [Play](https://play.google.com/store/apps/details?id=com.phonegate.shortblocker) | 10+ · Aug 2026 | Block only the short-video section or the whole app, on a schedule |
| ReelShield | `com.viral.reelshield` · [Play](https://play.google.com/store/apps/details?id=com.viral.reelshield) | 10+ · Sep 2026 | Built with no internet permission (Instagram, YouTube, Facebook) |
| Scroll Block | `com.antiscroll.blockreelsshorts` · [Play](https://play.google.com/store/apps/details?id=com.antiscroll.blockreelsshorts) | 50+ · Jul 2026 | Blocking plus time limits |
| Unscroll | `com.stopscroll.app` · [Play](https://play.google.com/store/apps/details?id=com.stopscroll.app) | 1,000+ · Feb 2026 | Ads; in-app purchases $0.99-$5.49 |
| ScrollStop | `com.najibdigital.scrollstop` · [Play](https://play.google.com/store/apps/details?id=com.najibdigital.scrollstop) | 100+ · May 2026 | Focus plus Reels blocking |
| PausePal | `com.Pausepal.in` · [Play](https://play.google.com/store/apps/details?id=com.Pausepal.in) | 100+ · Aug 2026 | Indian developer; blocks feeds, keeps chats ([site](https://pausepal.readigital.in/)) |
| Reelmute | `pp.reelmute` · [Play](https://play.google.com/store/apps/details?id=pp.reelmute) | 500+ · Sep 2026 | Wrapper that opens the networks inside its own app |
| MindfulAccess | `com.mindfulaccess` · [Play](https://play.google.com/store/apps/details?id=com.mindfulaccess) | 100+ · Dec 2025 | Reel counter, opens-per-day limits, a pause before opening ([site](https://mindfulaccess.app/)) |
| SocialGuard | `com.dqee.socialguard` · [Play](https://play.google.com/store/apps/details?id=com.dqee.socialguard) | 10+ · Oct 2026 | Opens the networks' websites with the feeds filtered out |
| Habit Doom | `com.unmanagedboy.habitdoom` · [Play](https://play.google.com/store/apps/details?id=com.unmanagedboy.habitdoom) | 1,000+ · Aug 2026 | Locks apps at midnight until you finish your habits ([Fazier](https://fazier.com/launches/habit-doom)) |
| Blok | `co.getblok.blok` · [Play](https://play.google.com/store/apps/details?id=co.getblok.blok) | 1,000+ · Jan 2026 | NFC card or keychain unlock ([blok.so](https://www.blok.so/resources/what-is-blok-app-nfc-phone-blocker)) |
| Offtag | `com.lpfr3d.nfcofftag` · [Play](https://play.google.com/store/apps/details?id=com.lpfr3d.nfcofftag) | 10+ · Nov 2026 | NFC app blocker |

---

## B. Wrapper approach: open the network inside the blocker's own app

### B1. minulo

| | |
|---|---|
| Package / Play | `app.feedminus` · [Play](https://play.google.com/store/apps/details?id=app.feedminus) · [iOS](https://apps.apple.com/app/id6809352229) |
| Developer | minulo |
| Rating / installs | Not shown · 100+ · released 18 Nov 2026 · in-app purchases $9.99-$39.99 |
| Platforms | Android and iPhone |
| Mechanism | Blocks the official apps. Opening one shows minulo's screen with an "Open in minulo" button, and the service then loads inside minulo with the feeds hidden. Notifications from the blocked apps still arrive ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). |
| What it hides | **Instagram:** Reels, Explore, suggested posts. **YouTube:** Shorts and Home recommendations. **TikTok:** For You. **X and Threads:** open on Following. **Facebook:** Reels, Watch, suggested posts. **Reddit:** r/popular, r/all, recommendations. **Snapchat:** Spotlight and Discover. **Pinterest:** Today, Videos, Ideas. **LinkedIn:** the video feed and suggested posts. On Instagram, a reel sent in a DM plays, and only that one. |
| Hard Mode | To unlock: pick a reason, do mental arithmetic, tap 1-25 in order, hold the mascot for 60 seconds, then wait 15 minutes. Breaks drop to three a day, five minutes each. |
| Common complaints | None yet. It has been on Play for about five weeks. |
| Copy | The multi-step unlock ladder, and the per-network list of what to hide, which matches Focus's distraction catalog. |
| Avoid | A web wrapper loses posting, DM media and calls, and asking users to log in inside a third-party app raises trust questions. |

### B2. Fluid Friction

`com.mjengwa.fluidfriction` · [Play](https://play.google.com/store/apps/details?id=com.mjengwa.fluidfriction) · [site](https://fluidfriction.app/) · developer Mjengwa · Android and iOS

- **Store data:** 4.6 from 84 · 5K+ · June 2026 · in-app purchases $4.99-$38.99; the US App Store subscription is $4.99/month or $39.99/year.
- **Mechanism:** a hybrid. Its blog says that on Android it blocks Reels inside Instagram, and on iPhone it hides Reels, Explore and suggestions in its own browser ([blog](https://fluidfriction.app/fr/blog/arreter-de-scroller-sur-instagram)). The [dev.to review](https://dev.to/ayumu_kitabayashi_8e0de96/reels-and-shorts-blockers-on-android-in-2026-what-actually-works-503n) describes eight networks opened inside the app.
- **Features:** claims every feed blocker is free; offers a limited number of opens per day and a calm block screen.
- **Complaints:** little signal. One 2-star review says you can't long-press to react inside its view ([Play](https://play.google.com/store/apps/details?id=com.mjengwa.fluidfriction)), which is a typical cost of wrappers.
- **Copy / avoid:** copy the daily open count. Avoid rebuilding the social app's UI, because every missing interaction becomes a complaint.

### B3. SocialLite, the 2026 breakout

| | |
|---|---|
| Package / Play | `com.sociallite.android` · [Play](https://play.google.com/store/apps/details?id=com.sociallite.android) · [sociallite.app](https://sociallite.app/) |
| Developer | Sociallite |
| Rating / installs | 4.3 from 24,556 · **500K+** · released 21 Mar 2026 · in-app purchases $3.99-$119.99 · Android and iOS |
| Mechanism | A focused browsing experience for the networks, plus Accessibility to detect the foreground app and enforce limits. Optional adult-content blocking through a VPN ([Play](https://play.google.com/store/apps/details?id=com.sociallite.android)). |
| Removes | Short-video feeds, recommendations, Explore, live and shopping tabs, ads. A video a friend sends plays, but you can't swipe to the next one. |
| Common complaints | The most upvoted reviews (Nov-Dec 2026, 100+ thumbs) say the subscription appears only after a long survey and an account sign-up, and that a card is needed to start a trial. Other complaints: DM videos blocked; posting impossible; the Facebook feed disappears; follower counts show as zero; glitches ([Play reviews](https://play.google.com/store/apps/details?id=com.sociallite.android)). |
| Lesson | Instagram-ad acquisition grows fast. Surprise paywalls and mandatory accounts produce floods of one-star reviews. |

### B4. Scroll Less

iPhone only ([App Store](https://apps.apple.com/us/app/scroll-less-block-reels-shorts/id6741134096), [scroll-less.com](https://scroll-less.com/)). The Google Play apps with that name come from other developers ([dev.to](https://dev.to/ayumu_kitabayashi_8e0de96/reels-and-shorts-blockers-on-android-in-2026-what-actually-works-503n)). On iOS it lets users choose what to cut, item by item: Reels, Shorts, endless feeds, Explore, Stories. It says it works in both the native apps and the websites. **Copy:** the item-by-item list of what to cut, which maps directly onto Focus's per-surface switches.

---

## C. Friction and whole-app focus apps

### C1. ScreenZen

| | |
|---|---|
| Package / Play | `com.screenzen` · [Play](https://play.google.com/store/apps/details?id=com.screenzen) · [privacy policy](https://screenzen.co/policies/privacy-policy) |
| Rating / installs | 4.8 from 38,651 · 1M+ · released 7 Apr 2023 · updated 19 Nov 2026 |
| Pricing | Free; no ads. Tips and optional subscriptions ($4.99-$39.99). Optional "halo" companion hardware and social accountability features, which use Firebase. |
| Platforms | iOS, Android, macOS, Windows |
| Mechanism | On Android, Accessibility blocks apps, websites, Shorts and Reels, and protects the settings. It reads specific parts of the Instagram, YouTube, Snapchat and Facebook screens to detect Reels, Shorts, Spotlight and Stories. On iOS, "Minimal" versions of eight networks open inside ScreenZen's own browser ([privacy policy](https://screenzen.co/policies/privacy-policy)). |
| Signature features | **Delay:** a wait before an app opens that can grow with each use. **Prompts:** "Is this important?"-style messages. **Limits:** opens per day, short sessions that interrupt scrolling, per-day and per-hour rules, daily goals ([Play](https://play.google.com/store/apps/details?id=com.screenzen)). **Protection:** uninstall protection and a date and time lock. Streaks. |
| Common complaints | **Reliability:** settings and schedules reset after updates; in late 2026, notifications every 30 seconds ask users to re-enable an accessibility service that is already on; blocks outside schedules. **Bypass:** too easy, even as Device Admin; a 2026 redesign made deleting it easier. **Privacy:** concerns about trackers and data use. **Dark patterns:** a tiny Close button next to a big Continue button. **Battery:** one December 2026 review blames drain ([Play reviews](https://play.google.com/store/apps/details?id=com.screenzen)). |
| Copy | An escalating delay, opens per day, protecting settings and the date and time from tampering, and optional social accountability. |
| Avoid | Lopsided buttons, and nagging about permissions the user already granted. |

### C2. one sec

| | |
|---|---|
| Package / Play | `wtf.riedel.onesec` · [Play](https://play.google.com/store/apps/details?id=wtf.riedel.onesec) |
| Developer | riedel.wtf |
| Rating / installs | 4.75 from 46,840 · 1M+ · on Android since 9 Jan 2023 · updated 15 Dec 2026 |
| Pricing | Free for one app. Pro unlocks unlimited apps and customisation ($3.99-$99.99). |
| Platforms | iOS, Android, desktop browser extension |
| Mechanism | Accessibility detects and interrupts the apps you choose. Interventions include a breathing exercise, following a dot with your finger, and a few seconds of black screen ([El Comercio](https://www.elcomercio.com/tecnologia/tres-aplicaciones-para-reducir-el-uso-impulsivo-antes-de-abrir-instagram/)). |
| Signature features | **The breathing pause.** **Evidence:** 57% fewer app openings in a PNAS study with the Max Planck Institute and Heidelberg University; a 36% drop in teen social media use in a Danish field experiment; a University of Cambridge report rates friction tools as having the strongest evidence. **Other features:** a Shorts and Reels blocker that keeps the rest of the app, focus times, a porn blocker, stats. **Patent:** US Patent 12,468,828 B2 ([Play](https://play.google.com/store/apps/details?id=wtf.riedel.onesec)). |
| Common complaints | **Price:** 40% of sampled low-star reviews mention the paywall or lifetime price. **Reliability:** the app opens before the pause appears; audio keeps playing underneath; "service malfunctioning" on Xiaomi; it stops appearing over other apps. **Interventions in the wrong place:** they fire inside Instagram when switching profiles or opening comments ([Play reviews](https://play.google.com/store/apps/details?id=wtf.riedel.onesec)). |
| Copy | Evidence-backed friction, a re-intervention after some minutes inside an app, and showing users the effect. |
| Avoid | Firing interventions on in-app navigation. Check one sec's patent before building a lookalike breathing gate. |

### C3. Opal

| | |
|---|---|
| Package / Play | `com.withopal.opal` · [Play](https://play.google.com/store/apps/details?id=com.withopal.opal) · [opalapp.com](https://opalapp.com/) |
| Developer | Opal: The Focus Company |
| Rating / installs | 4.6 from 13,786 · 1M+ · **on Android since 22 Jul 2025** · updated 23 Dec 2026 |
| Pricing | In-app purchases $2.99-$119.99. Opal Pro is $99.99 a year on the US App Store ([makeanapplike](https://makeanapplike.com/article/development/how-to-build-screen-time-app-like-opal)). |
| Platforms | iPhone, iPad, Mac, Android |
| Mechanism | Blocks whole apps. On Android 14 and later it uses the AccessibilityService API ([Play](https://play.google.com/store/apps/details?id=com.withopal.opal)). Opal is not a feed-level blocker. |
| Signature features | **Deep Focus:** sessions that can't be cancelled ([lifestack](https://lifestack.ai/blog/opal-focus-app)). **Allow Only:** blocks everything except chosen apps ([help](https://help.opalapp.com/)). Smart schedules, app limits, Pomodoro, weekly reports, streaks, parental control, uninstall protection and a PIN. |
| Common complaints | **Android parity:** support told one user the Android app is still catching up with iOS. **Monetization:** ads in the app; limits and multiple time blocks moved behind the paywall in v4.0 (June 2026). **Bugs:** a break flow that offers you another break instead of ending, and battery drain ([Play reviews](https://play.google.com/store/apps/details?id=com.withopal.opal)). |
| Copy | An uncancellable session as an explicit opt-in, and an allow-list mode. |
| Avoid | Treating Android as second-class, and ads in a paid product. |

### C4. Regain

| | |
|---|---|
| Package / Play | `ai.regainapp` · [Play](https://play.google.com/store/apps/details?id=ai.regainapp) · [regainapp.ai](https://regainapp.ai/) |
| Developer | EpowerX Labs |
| Rating / installs | 4.6 from 281,370 · **5M+** · released 27 Nov 2023 · updated 23 Dec 2026 |
| Pricing | In-app purchases $2.09-$200.08. One review cites ₹99/month. No ads. |
| Platforms | Android (an iOS version was not verified) |
| Covers | Instagram Reels, YouTube Shorts, Snapchat Spotlight, Facebook Reels, plus apps and websites |
| Signature features | **YouTube Study Mode:** only channels you whitelisted play during focus, and Shorts stay blocked. **Browser Study Mode.** **Strict Mode** on limits. **Multiplayer:** focus rooms and leaderboards. A Pomodoro timer and stopwatch. **Bypass protection:** uninstall prevention, and blocking of floating windows and split screen ([Play](https://play.google.com/store/apps/details?id=ai.regainapp)). |
| Common complaints | **Price:** 46% of sampled low-star reviews mention it. **Blocking failures:** paid users report that blocking doesn't work. **Loopholes:** revoking "Display over other apps" defeats Strict Mode; floating windows bypass it. **Other:** a timer panel that froze the screen, many outbound connections seen by a firewall, a long and discouraging intro ([Play reviews](https://play.google.com/store/apps/details?id=ai.regainapp)). |
| Copy | An allow-list for YouTube (study channels only): a strong fit for students in India. Covering split screen and floating windows. |
| Avoid | Building strict mode on a permission the user can revoke in two taps. |

### C5. AppBlock

| | |
|---|---|
| Package / Play | `cz.mobilesoft.appblock` · [Play](https://play.google.com/store/apps/details?id=cz.mobilesoft.appblock) · [guide](https://appblock.app/how-to-block-instagram-reels-youtube-shorts-or-snapchat-stories-on-android/) |
| Developer | MobileSoft s.r.o. |
| Rating / installs | 4.7 from 258,591 · **10M+** · released 5 Nov 2015 · in-app purchases $0.99-$159.99 · no ads badge |
| Platforms | Android, iOS, browsers |
| Covers | Whole apps and websites. **Since v7.5.0, in-app content:** Instagram Reels and Stories; YouTube Shorts; Snapchat Stories and Spotlight; **WhatsApp Channels and Status updates** ([AppBlock](https://appblock.app/how-to-block-instagram-reels-youtube-shorts-or-snapchat-stories-on-android/)). It is the only mainstream app found that blocks WhatsApp Status. |
| Signature features | Schedules triggered by time, location, Wi-Fi, a usage limit or a launch count. Quick Block. Strict Mode. Content blocking can be combined with a usage limit, for example 15 minutes of Instagram with Reels always blocked. |
| Common complaints | **Monetization:** the free tier keeps shrinking; Reels and Shorts blocking moved to Premium (May 2026 review); old "lifetime" unlocks were not honoured (Sep 2026); the pause button is paid. **Bypass:** easy to get around even in Strict Mode. **Bugs:** loops on the "app is blocked" screen. **Trust:** the accessibility disclosure, which says it can read on-screen text, scares users ([Play reviews](https://play.google.com/store/apps/details?id=cz.mobilesoft.appblock)). |
| Copy | WhatsApp Status and Channels toggles, conditions based on Wi-Fi, location and launch count, and combining limits with content blocks. |
| Avoid | Putting features behind a paywall after users relied on them. |

### C6. Stay Focused

`com.stayfocused` · [Play](https://play.google.com/store/apps/details?id=com.stayfocused) · INNOXAPPS LLP · 4.5 from 179,096 · 5M+ · since 2017 · ads, in-app purchases $0.49-$99.99 · Android and iPhone.

- **Features:** app, website and keyword blocking; Shorts and Reels blocking (YouTube, Instagram, Facebook); Strict Mode; location-based blocking; Pomodoro study timer; a strict alarm; notification blocking.
- **Mechanism:** Device Admin stops uninstalls; Accessibility is optional and used for websites ([Play](https://play.google.com/store/apps/details?id=com.stayfocused)).
- **Complaints:** lifetime purchases were turned into "legacy" premium (Nov 2026); users accidentally locked themselves out for days while pause didn't work; the block page loads late enough to slip past; Settings stays reachable in Strict Mode; floating windows bypass blocks.
- **Copy:** keyword and location rules.
- **Avoid:** lockouts with no exit, and breaking lifetime deals.

### C7. BlockerX

`io.funswitch.blocker` · [Play](https://play.google.com/store/apps/details?id=io.funswitch.blocker) · Atmana Tech · 4.4 from 325,210 · 5M+ · ads, in-app purchases $0.49-$449.99 · Android (other platforms not verified).

- **Mechanism:** Accessibility and an overlay window for adult websites, plus an optional VPN that filters across browsers ([Play](https://play.google.com/store/apps/details?id=io.funswitch.blocker)).
- **Features:** a porn blocker first. Safe search and YouTube restricted mode, an accountability partner who is told when you uninstall, a community, courses, and blocking of gambling, games and social apps.
- **Complaints:** a countdown "sale" (61% of sampled low-star reviews mention price); a refund window of only three days; a bug that blocked everything including the camera; a Messenger "super scroll" bug.
- **Copy:** tell the partner when the app is uninstalled.
- **Avoid:** high-pressure pricing.

### C8. StayFree

`com.burockgames.timeclocker` · [Play](https://play.google.com/store/apps/details?id=com.burockgames.timeclocker) · ST Pulse (Sensor Tower) · 4.5 from 285,544 · 10M+ · no ads, no in-app purchases · Android, iOS, Windows, macOS, Linux, browser extensions, Wear OS.

- **Features:** tracking first, with usage limits, focus and sleep modes, password protection and CSV export ([Play](https://play.google.com/store/apps/details?id=com.burockgames.timeclocker)). Accessibility detects websites. Reviews say it blocked Shorts, Reels and Stories in-app; its extension listings describe hiding Shorts, Reels, Stories and recommendations ([Tooltivity](https://tooltivity.com/extensions/compare/stayfree-vs-uninternet)).
- **Complaints:** inaccurate tracking (the most upvoted complaints); battery use; limits that stopped working in August 2026; a 2026 request for Gmail inbox access for "insights"; closing apps that weren't on the list; data concerns because Sensor Tower owns it.
- **Copy:** the cross-device view.
- **Avoid:** collecting data the product doesn't need.

### C9. Lock Me Out

`com.teqtic.lockmeout` · [Play](https://play.google.com/store/apps/details?id=com.teqtic.lockmeout) · TEQTIC Apps LLC · 4.4 from 11,129 · 1M+ · since 2014 · updated Apr 2026 · in-app purchases $0.99-$99.99 · Android (other platforms not verified). Uses Accessibility to detect which apps and websites are open.

- **Blocking modes:** block chosen apps, allow chosen apps only, or allow only the lock screen; website block or allow lists.
- **Triggers:** lockouts based on time in apps, number of opens, or number of device unlocks; location-only locks.
- **During a lockout:** notifications from blocked apps hidden, Do Not Disturb or silent ringer, coverage of split screen, picture-in-picture and Samsung pop-up view; optional "pay to end early".
- **Escapes and protection:** emergency access; a password for entry, uninstall and tampering. It sends users to dontkillmyapp.com during setup ([Play](https://play.google.com/store/apps/details?id=com.teqtic.lockmeout)).
- **Complaints:** hiding notifications needs the roughly $100 full version; overlapping schedules locked one phone for 24 hours; password-recovery support was slow; reminders every 30 seconds.
- **Copy:** unlock-count triggers, split-screen and picture-in-picture coverage, and dontkillmyapp-style onboarding.
- **Avoid:** letting two schedules overlap silently, and putting basic notification hiding behind the full price.

### C10. Freedom

`to.freedom.android2` · [Play](https://play.google.com/store/apps/details?id=to.freedom.android2) · Eighty Percent Solutions · 4.5 from 8,451 · 1M+ · in-app purchases $12.99-$199.99 · Android, iOS, Mac, Windows, Chromebook.

- **Mechanism:** sessions that block apps, websites or the whole internet, synced across devices; websites are blocked through a VPN ([applass](https://applass.com/es/blog/best-free-reels-shorts-blockers-android-2026)).
- **Free plan:** unlimited sessions of up to two hours. **Premium:** schedules, Locked Mode, longer sessions.
- **Evidence:** a randomised trial published in PNAS Nexus (2025) found that blocking mobile internet cut screen time by about 2.5 hours a day ([Play](https://play.google.com/store/apps/details?id=to.freedom.android2)).
- **Complaints:** you can't block anything without starting a session; a daylight-saving bug; a battery hog in August 2026; flaky after an Android update.
- **Copy:** one session across all devices, and a "block the whole internet" switch.
- **Avoid:** making every block depend on starting a session, which is the most upvoted complaint.

### C11. Forest

`cc.forestapp` · [Play](https://play.google.com/store/apps/details?id=cc.forestapp) · Seekrtech · 4.3 from 814,789 · 50M+ · ads, in-app purchases $0.99-$59.99 · Android (other platforms not verified here).

- **Features:** a gamified Pomodoro timer. A tree grows while you stay off your phone, and a personalised allowlist locks distracting apps during sessions.
- **Mechanism:** its "Time Guard" uses Accessibility to detect the active app and block the ones on your distraction list ([Play](https://play.google.com/store/apps/details?id=cc.forestapp)).
- **Complaints:** 44% of sampled low-star reviews mention updates, with lag, upsells and "enshittification"; crashes lose session time ([Play reviews](https://play.google.com/store/apps/details?id=cc.forestapp)).
- **Copy:** delight in focus sessions.
- **Avoid:** bloating a simple timer.

### C12. Clearspace

`com.clearspace.app` · [Play](https://play.google.com/store/apps/details?id=com.clearspace.app) · clearspace technologies · 4.5 from 1,011 · 100K+ · in-app purchases $3.99-$44.99 · iOS, Android, Chrome extension.

- **Features:** before an app opens you breathe, or do push-ups or squats that a machine-learning model checks ([Show HN](https://www.getclearspace.com/showHN)). Also challenges, streaks and budgets.
- **Complaints:** push-ups missing on Android, annual-only pricing, an onboarding that collects data, a bug with two apps.
- **Copy:** exercise as the unlock (optional, later).
- **Avoid:** advertising features on Android that only work on iOS.

### C13. Jomo

Not on Android. Made by a France-based company ([Sensor Tower](https://app.sensortower.com/overview/1609960918)), it runs on iPhone, iPad and Mac only ([lifestack](https://lifestack.ai/blog/opal-vs-jomo), [The High Tech Society](https://thehightechsociety.com/best-apps-to-limit-social-media/)). Pricing has a free plan with one session, one limit and one budget, or $29.99 a year ([The Geeks Club](https://www.thegeeksclub.com/platforms/jomo/)). Worth borrowing from: screen-time budgets, unlock challenges, and unlocking with NFC tags (NTAG215 only, per [Jomo help](https://help.jomo.so/en/article/how-to-unblock-block-apps-with-a-nfc-tag-ng6zur/)).

### C14. Brick, and NFC hardware generally

`com.brickllc.brick` · [Play](https://play.google.com/store/apps/details?id=com.brickllc.brick) · Brick LLC · 4.9 from 5,395 · 100K+ · the app has no in-app purchases; the NFC device is sold separately · iOS and Android ([review](https://whatifididnt.com/blog/brick-phone-app/)).

- **How it works:** tap the phone on the Brick to block, and tap again to unblock. Up to 10 modes. On Android it can block any app except Phone and the launcher ([FAQ](https://getbrick.app/pages/faq)). Schedules, Strict Mode, and Brick Night. Uses Accessibility.
- **Complaints:** on Android it only soft-blocks, so a blocked app can still be opened; you have to open the app to tap; no end time for schedules; it stops working; a buggy FAQ screen ([Play reviews](https://play.google.com/store/apps/details?id=com.brickllc.brick)).
- **Similar:** Blok, Offtag and Switchly sell NFC cards and tags.
- **Copy:** Focus could support "unlock with any NFC tag you own", the way Jomo does, without selling hardware.

---

## D. Built-in platform tools

### D1. Google Digital Wellbeing

`com.google.android.apps.wellbeing` · [Play](https://play.google.com/store/apps/details?id=com.google.android.apps.wellbeing) · Google · free and preinstalled on most Android phones · 3.6 from 1.5M ratings. Features, per [Google Help](https://support.google.com/android/answer/9346420?hl=en):

- **App timers:** a whole-app daily limit. The app closes and its icon dims, and timers reset at midnight. Deleting the timer is the way back in.
- **Focus mode:** pauses chosen apps and their notifications, on a schedule or on demand, with a **Take a break** option.
- **Bedtime mode:** grayscale, dimmed wallpaper, dark theme, Do Not Disturb.
- **App limits PIN:** a 4-digit PIN that protects the limits.
- **Chrome:** website timers.
- **Gaps:** nothing below the app level. DMs stop together with Reels ([dev.to](https://dev.to/ayumu_kitabayashi_8e0de96/reels-and-shorts-blockers-on-android-in-2026-what-actually-works-503n)). Reviews complain that it can't be removed, turns itself back on, and turns screens grey on timer notifications.
- **For Focus:** use the same vocabulary (timer, focus mode, bedtime, break) so users feel at home, and position Focus as "Digital Wellbeing, but for parts of apps".

### D2. YouTube's own Shorts controls

- **Shorts feed limit:** You → Settings → Time management → Shorts feed limit. Rolled out on 22 Oct 2025 with limits from 15 minutes to 2 hours ([YouTube Community](https://support.google.com/youtube/thread/382356516?hl=en&msgid=474524215), [logeshwaran.org](https://www.logeshwaran.org/2025/10/a-new-way-to-manage-your-time-on-youtube-shorts.html)). A zero-minute option reached all users in April 2026 ([The Verge](https://www.theverge.com/streaming/912898/youtube-shorts-feed-limit-zero-minutes)).
- **Behaviour at the limit:** a message appears that adults can dismiss or ignore ([YouTube Help](https://support.google.com/youtube/answer/16671528?hl=en)). Limits a parent sets on a supervised account stop scrolling for the day ([LeadMeNot](https://www.leadmenot.org/blog/youtube-shorts-time-limit)).
- **Reported, unverified:** a zero limit also removes Shorts from the Home feed ([Delivered Social](https://deliveredsocial.com/disable-youtube-shorts/)).
- **Other tools:** YouTube also has "Take a break" and bedtime reminders ([YouTube Help](https://support.google.com/youtube/answer/16671528?hl=en)).
- **For Focus:** suggest setting the limit to 0 during onboarding as a free extra layer. It doesn't replace Focus: it can be dismissed, and it is not documented to cover Shorts opened from links or shelves.

### D3. Instagram's own time tools

- **Adults:** a Time spent dashboard, a daily reminder (a prompt you can dismiss), Take a Break for long sessions, and Quiet mode for notifications and auto-replies. There is no Reels off switch ([guide](https://rottenwifi.com/how-to-view-and-limit-your-time-on-instagram/)).
- **US teens, from Meta's settlement with state attorneys general:** from 16 Dec 2026, a reminder after every 15 minutes of continuous use. From February 2027, a combined two-hour daily cap across Instagram and Facebook that only a parent can lift, and a Night Mode that blocks feeds, Stories and Reels from midnight to 6 a.m. ([iClarified](https://www.iclarified.com/104508/instagram-and-facebook-begin-rolling-out-new-teen-protections), [9to5Mac](https://9to5mac.com/2026/12/16/us-teens-will-soon-be-limited-to-two-hours-a-day-on-instagram/), [Captain Compliance](https://captaincompliance.com/education/meta-teen-accounts-protections-state-ag-agreement/) for the February timing).
- **India test that matters to Focus:** a Reels-first layout where the app opens straight into Reels, plus a new Following tab with All, Friends and Latest views. Globally, DMs move to the centre of the navigation bar, Reels moves to the second tab, and users can swipe between tabs ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)). When Reels is the launch screen, a Back press exits Instagram instead of leaving Reels, so Focus has to switch tabs there rather than press Back.

### D4. TikTok's own tools (for completeness)

- **Daily screen-time limit:** when it's reached, a passcode is needed to continue.
- **Other settings:** sleep reminders and weekly updates ([guide](https://www.cloudspress.com/how-to-limit-screen-time-on-tiktok-and-set-a-daily-time-limit/)).
- **Under-18 accounts:** a 60-minute daily limit by default ([TikTok](https://www.tiktok.com/safety/en-gb/well-being-guide)).
- **Wind-down:** a meditation feature and a "Time and Well-being" hub ([TikTok Newsroom](https://newsroom.tiktok.com/tiktok-launches-digital-well-being-hub-to-support-healthier-digital-habits)).

---

## E. Modded and alternative clients

| Option | What it does for distraction | Caveats |
|---|---|---|
| **ReVanced and Morphe** (patched YouTube and Reddit APKs) | Morphe's YouTube patches include: **Hide Shorts components**, **Navigation bar** (hide the Shorts button), **Open Shorts in regular player**, **Disable Shorts resuming on startup**, **Change start page**, **Daily video limit**. Its Reddit patches include: **Hide home tabs** (For You, Following, Popular), **Hide 'Videos for you' shelf**, and a content-type filter ([Morphe README](https://github.com/MorpheApp/morphe-patches)). The repo has 5.8K stars and was active on 24 Dec 2026. | **ReVanced vs Morphe split:** GitHub's API reports ReVanced's `revanced-patches` repository blocked for DMCA since 24 Mar 2026, after a notice from the Morphe team, a hard fork by former ReVanced developers ([DMCA notice](https://github.com/github/dmca/blob/master/2026/03/2026-03-12-morpheapp.md)). **Effort and fragility:** requires patching the app and installing a GmsCore/MicroG helper; breaks when the apps update; violates platform terms; out of reach for most users. |
| **Instagram patching** | [kino1994/noreel](https://github.com/kino1994/noreel) patches your own Instagram APK: no Reels or Explore tabs, no reels in the feed, a STOP screen elsewhere. The LSPosed module [ReelsBlock](https://modules.lsposed.org/module/io.github.sfsakhawat999.reelsblock/) (root) stops vertical swiping in YouTube Shorts, YouTube Music Samples, and Instagram and Facebook Reels, while the video you opened still plays. | Needs root or a re-signed APK. Account risk. |
| **NewPipe** ([41.6K stars](https://github.com/TeamNewPipe/NewPipe)) | Shorts can be left out of the subscriptions feed with Content → Feed → Fetch channel tabs ([discussion](https://github.com/TeamNewPipe/NewPipe/discussions/10681)). Shorts play as ordinary videos, with no swipe feed. | No login, so no comments, DMs or history sync. Breaks when YouTube changes. |
| **LibreTube** ([13.2K stars](https://github.com/libre-tube/LibreTube)) | Filters Shorts in the subscriptions feed only ([issue](https://github.com/libre-tube/LibreTube/issues/3836)). | Same as NewPipe. |
| **PipePipe** (7.5K stars), **Tubular** (3.1K stars, a NewPipe fork with SponsorBlock) | Content filtering and plugins ([PipePipe](https://github.com/InfinityLoop1308/PipePipe)) | Same as NewPipe. |
| **Grayjay** (FUTO) | Follows creators across platforms. The Home tab can be turned off under Manage Tabs ([issue](https://github.com/futo-org/grayjay-android/issues/893)), but some feeds don't separate Shorts from other videos ([issue](https://github.com/futo-org/grayjay-android/issues/1315)). | Source-available, not FOSS. |

**For Focus.** Power users can remove Shorts at the source. Focus should be the no-patching route for everyone else. Later it could also watch patched and alternative clients, whose package names vary and are not verified here.

---

## F. Open-source projects

| Project | Stars · last push · licence | Approach | Notes |
|---|---|---|---|
| [akaMrNagar/Mindful](https://github.com/akaMrNagar/Mindful) | 901 · 27 Aug 2025 · GPL-2.0 | App limits, launch limits, app groups, limits on short-form content, website and per-app internet blocking, bedtime with Do Not Disturb, notification batching, biometric parental lock, and an "Invincible Mode" that allows changes only in a 10-minute window you choose ([Play](https://play.google.com/store/apps/details?id=com.mindful.android): 4.2, 100K+) | Reviews say it stops working after a while, and there have been no updates for months. Its last push was in August 2025. |
| [flxapps/DetoxDroid](https://github.com/flxapps/DetoxDroid) · [site](https://detoxdroid.com/) | 591 · Dec 2026 · GPL-3.0 | **Make apps boring:** grayscale or blur for listed apps. **Doomscroll detection:** measures scroll distance and speed, then locks the feed for a while, and counts Reels, Shorts and TikTok videos. **Delays and budgets:** a 5-second wait before opening; daily or hourly budgets; Do Not Disturb by default. **Pause:** from Quick Settings, the assistant or a hardware button, with a minimum gap between pauses. **Locks:** a commitment password, an "emergency brake". Real grayscale needs `WRITE_SECURE_SETTINGS`, granted through Shizuku, root or adb. | The best design reference found. Its "what doesn't work" list is honest: OEM process killing, and in-app browsers slip through. Play: `com.flx_apps.digitaldetox`, 1,000+ installs. |
| [duartebarbosadev/Scrolless](https://github.com/duartebarbosadev/Scrolless) | 103 · Dec 2026 · GPL-3.0 | Block All, a daily limit, a live "brain rot" timer overlay, a 5-minute pause, an interval timer, usage tracking. Keeps videos sent in DMs. Detailed OEM battery guidance ([Play](https://play.google.com/store/apps/details?id=com.scrolless.app): 4.7, 10K+). | The closest open-source peer to Focus. Reviews mention flickering and no X support. |
| [Curbox](https://curbox.app/) (formerly Digipaws) · [F-Droid](https://f-droid.org/packages/neth.iecal.curbox/) | n/a | App, website, keyword and Reels/Shorts blocking, a UI hider, a reel counter, grayscale groups, automatic Do Not Disturb. An option allows Instagram Reels opened from the DM inbox ([release 6](https://github.com/curbox-app/curbox-android/releases/tag/6)). A local AIDL API lets other apps control it ([API doc](https://github.com/curbox-app/curbox-android/blob/kt-rewrite/CURBOX_API.md)). | Play `neth.iecal.curbox`: 4.9 from 69, 5K+. |
| [Blueturboguy07/noscroll](https://github.com/Blueturboguy07/noscroll) | 77 · Dec 2026 · AGPL-3.0 | **Two layers:** a WebView wrapper that hides surfaces on the mobile sites, and an OS-level "shield" (Android Accessibility, iOS FamilyControls) on the real apps. **Rules as data:** ed25519-signed JSON rule bundles loaded with a remote → cached → bundled fallback. **Self-checks:** each rule declares an `expectMin` match count so a broken selector raises an alert; Playwright probes against the live sites run every 6 hours. **Safety:** an engine guard that never touches login pages. | Pre-release and in no store. On Android, rule-signature checks are not implemented yet. The best reference for updatable rules. |
| [astraedus/nudge](https://github.com/astraedus/nudge) | 72 · Dec 2026 · GPL-3.0 | ADHD-focused: a delay before opening, reel and click counters, per-app time budgets | |
| [aload0/Reef](https://github.com/aload0/Reef) and the fork [Antaraal](https://github.com/spewedprojects/Antaraal) | n/a | App blocking, routines, a "mindful launch" pause | |
| Small repos | 0-26 stars | [SuzalShrestha/reelblock](https://github.com/SuzalShrestha/reelblock) (about 120 lines of Java, no internet permission), [atick-faisal/Shorts-Blocker](https://github.com/atick-faisal/Shorts-Blocker), [hanyuliu/WuZhu](https://github.com/hanyuliu/WuZhu) (detects video render surfaces, covers them with an overlay, includes RedNote), [yadavnikhil03/AntiScroll](https://github.com/yadavnikhil03/AntiScroll), [jose99segura/ReelBlocker](https://github.com/jose99segura/ReelBlocker) (on Play as "Basta!"), [Kresoart/reelguard](https://github.com/Kresoart/reelguard), [Vortezler/ReelGaurd](https://github.com/Vortezler/ReelGaurd) (floating stopwatch and reel counter with per-session caps), [theashishten/FoucsReels](https://github.com/theashishten/FoucsReels) (counts Netflix Clips and Shorts in browsers), [akkucius/ScrollGuard](https://github.com/akkucius/ScrollGuard) (parent PIN), [padthink201/instagram-dms-only](https://github.com/padthink201/instagram-dms-only) | Useful for detection ideas, not as products. |
| [bellumstudio/android-reels-blocker-benchmarks](https://github.com/bellumstudio/android-reels-blocker-benchmarks) | 0 · MIT | Data-safety table, plus an ADB harness that measures Instagram frame jank (`dumpsys gfxinfo`) and blocker RAM | Focus could run this harness in CI-like device tests. |

---

## G. Cross-cutting complaint themes

The table shows the share of sampled one- and two-star Play reviews that mention each theme, matched by keyword. A review can count toward several themes. Read it as a ranking of pain points within each app, not as precise rates.

| App | n | Stops working | Mentions update | Battery | Lag/jank | Ads | Price/paywall | Bypass/loophole | Permission/accessibility resets | OEM named |
|---|---|---|---|---|---|---|---|---|---|---|
| NoScroll (Curizic) | 160 | 28% | 15% | 3% | 11% | 12% | 19% | 1% | 24% | 2% |
| StopScroll | 97 | 33% | 1% | 0% | 3% | 5% | 10% | 1% | 2% | 2% |
| Shortstop | 44 | 14% | 0% | 0% | 0% | 14% | 50% | 2% | 0% | 0% |
| ScrollGuard | 70 | 14% | 1% | 3% | 3% | 6% | 34% | 1% | 17% | 0% |
| WallHabit | 66 | 21% | 3% | 2% | 9% | 2% | 20% | 0% | 9% | 6% |
| No Shorts | 99 | 31% | 1% | 0% | 1% | 5% | 0% | 0% | 8% | 0% |
| Mindful | 42 | 36% | 10% | 0% | 2% | 2% | 2% | 0% | 10% | 2% |
| ScreenZen | 160 | 17% | 15% | 4% | 11% | 1% | 5% | 3% | 22% | 3% |
| one sec | 160 | 24% | 8% | 1% | 8% | 3% | 40% | 5% | 13% | 9% |
| Opal | 160 | 12% | 17% | 2% | 11% | 11% | 17% | 1% | 9% | 3% |
| Regain | 160 | 10% | 6% | 3% | 10% | 3% | 46% | 11% | 11% | 3% |
| AppBlock | 160 | 10% | 11% | 3% | 8% | 5% | 37% | 11% | 6% | 4% |
| Stay Focused | 160 | 11% | 9% | 1% | 10% | 6% | 51% | 9% | 9% | 3% |
| BlockerX | 160 | 12% | 9% | 0% | 5% | 12% | 61% | 1% | 7% | 2% |
| StayFree | 160 | 18% | 8% | 11% | 14% | 4% | 5% | 3% | 12% | 2% |
| Lock Me Out | 160 | 11% | 4% | 2% | 11% | 1% | 29% | 5% | 9% | 5% |
| Freedom | 160 | 15% | 8% | 3% | 6% | 3% | 40% | 5% | 12% | 5% |
| Forest | 160 | 5% | 44% | 0% | 18% | 4% | 31% | 0% | 2% | 5% |
| Clearspace | 51 | 6% | 2% | 0% | 0% | 12% | 39% | 0% | 2% | 0% |
| Brick | 157 | 26% | 4% | 1% | 5% | 4% | 13% | 8% | 10% | 4% |
| Digital Wellbeing | 160 | 9% | 21% | 6% | 11% | 0% | 1% | 1% | 7% | 7% |

What the reviews show, by theme:

- **Silent failure.** This dominates the in-app blockers: NoScroll, StopScroll, No Shorts and Mindful. It has three causes: OEM battery managers kill the service, Android 13+ "restricted settings" block the toggle for sideloaded installs, and target apps change their layouts ([BlockR troubleshooting](https://blockr.download/why-reels-blockers-stop-working-android/)). Users rarely know which one happened, because the app usually still says it is running.
- **Breaks after updates.** Two kinds: the target app updates and detection breaks (NoScroll, No Shorts), or the blocker's own update resets settings (ScreenZen, Forest, Opal).
- **Monetization anger.** Paywalls that appear only after install (Shortstop, SocialLite), ads in focus apps (NoScroll, StopScroll, Stay Focused), lifetime deals downgraded later (NoScroll, Stay Focused, AppBlock, ScreenZen donors), and paid access to reels sent by friends (ScrollGuard).
- **Performance.** System-wide lag, YouTube stutter, keyboard and drag-and-drop side effects, and battery drain (NoScroll, WallHabit, ScrollGuard, StayFree, Freedom).
- **Bypass.** Revoking the overlay permission, floating windows, split screen, the mobile web versions, Instagram Lite, a late-loading block page (Regain, Stay Focused, AppBlock, ScreenZen, StopScroll).
- **Too strict.** Accidental multi-day lockouts, or a screen soft-locked by the overlay (Stay Focused, Lock Me Out, ScrollGuard).
- **Collateral damage.** Banking apps refuse to run while a screen-reading service is active (NoScroll, StopScroll), and interventions fire on in-app navigation (one sec).

## H. Platform risks that shape Focus's design

- **Android 17 Advanced Protection.** With it on, AccessibilityService access is limited to apps verified as accessibility tools (`isAccessibilityTool="true"`), and other apps are blocked ([The Hacker News](https://thehackernews.com/2026/10/android-17-advanced-protection-locks.html?hl=en_US), [Android Authority](https://www.androidauthority.com/android-17-beta-2-advanced-protection-mode-accessibility-apps-3648860)). Focus should detect this state, explain it, and fall back to whole-app limits based on UsageStats and an overlay.
- **Google Play policy.** Accessibility use needs a prominent in-app disclosure and consent, plus the Permission declaration form ([Play policy](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en-GB)). Rejections for a missing or non-compliant disclosure are common ([Play Console help thread](https://support.google.com/googleplay/android-developer/thread/434082776/accessibility-api-policy-missing-prominent-disclosure)).
- **Sensitive views.** Apps can mark views with `accessibilityDataSensitive` to hide them from non-accessibility tools ([Android Developers blog](https://developer.android.com/blog/posts/enhancing-android-security-stop-malware-from-snooping-on-your-app-data)). Detection must not rely on content that banking-style apps may hide, and it shouldn't need to read those apps at all.
- **Two blockers fight.** Two accessibility blockers acting on the same screen interfere with each other ([BlockR](https://blockr.download/why-reels-blockers-stop-working-android/)). Focus should warn when another known blocker is enabled.
- **OEM process killing.** Xiaomi/HyperOS, Samsung, Oppo/Realme/OnePlus, Vivo and Huawei each need their own steps ([Scrolless README](https://github.com/duartebarbosadev/Scrolless), [dontkillmyapp.com](https://dontkillmyapp.com)).

---

## Feature matrix (top apps)

Legend:

- ✓ offered (documented in the listing, site or code)
- P paid tier only
- ~ partial or soft version
- ✗ not offered per the listing or site
- ? not verified

| Feature | NoScroll (Curizic) | ScrollGuard | StopScroll | Shortstop | BlockR | Cool Snail | Scrolless | DetoxDroid | ScreenZen | one sec | AppBlock | Regain |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Installs (Play) | 1M+ | 100K+ | 100K+ | 50K+ | 10+ | 50+ | 10K+ | 1K+ | 1M+ | 1M+ | 10M+ | 5M+ |
| Instagram Reels + YouTube Shorts in-app | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ~ (interrupts) | ✓ | ✓ | P | ✓ |
| Facebook Reels | ✓ (leaks per reviews) | ✓ | ✓ | ✓ | ✓ | ? | ✓ | ? | ✓ | ? | ✗ | ✓ |
| Snapchat Spotlight | ~ (reviews) | ✓ | ✓ | ✓ | ✓ | ✗ | ? | ? | ✓ | ? | P | ✓ |
| TikTok | ✓ | ✓ | ✓ | ✓ (whole app) | ✓ | ✓ | ✓ | ~ | whole app | whole app | whole app | whole app |
| Stories or Status (IG Stories, WhatsApp Status) | ~ (IG, reviews) | ? | ? | ✗ | ✓ (IG) | ✗ | ? | ✗ | ✓ (Stories) | ? | P (incl. WhatsApp) | ? |
| Reddit, X, LinkedIn feeds | ? | ✓ (Reddit, LinkedIn) | ✗ | ✗ | ✓ (Reddit video) | ✓ (Reddit, X paging) | ✗ | ~ (doomscroll) | ✗ | ✗ | ✗ | ✗ |
| Friend-sent reel plays once | ~ (buggy) | P | ? | ✓ | ✓ | ✓ | ✓ | ✗ | ? | ? | ? | ? |
| Limited viewing mode (one reel / N videos / single pass) | ✓ Curious, P One Reel | ~ Chill | ~ soft block | ✗ | ✗ | ~ (reminder every 3) | ✗ | ✓ (counts) | ~ (short bursts) | ✗ | ✗ | ✗ |
| Doomscroll detection (time or distance) | ✗ | ✓ Anti-Scroll | ✗ | ✗ | ~ (feed cap) | ✓ (pages of 20) | ✗ | ✓ | ~ | ✗ | ✗ | ✗ |
| Daily limit for short video | ✓ | ? | ✓ | ✓ (shared) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Per-session cap | ~ | ~ | ? | ✗ | ✗ | ✗ | ~ (interval timer) | ~ (hourly budget) | ✓ | ~ | ✗ | ✗ |
| Schedules | P | ✓ | ? | ✓ | ✓ (commitments) | ✓ (allowed hours) | ✗ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Whole-app blocking | ✓ | ? | ? | ✓ | ✓ (limits) | ~ (auto-exit) | ✗ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Website or browser blocking | ✓ (P per reviews) | ✗ | ✗ | ✗ | ✗ | ✗ | ✗ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Friction before opening (delay or breathing) | ✗ | ✗ | ✗ | ✗ | ~ (30 s to break) | ~ (3 s per page) | ✗ | ✓ | ✓ | ✓ | ✗ | ✗ |
| Pause with limits or cooldown | ✓ | ✓ | ✓ | ✓ (break quota) | ✓ | ? | ~ (5 min) | ✓ (minimum gap) | ✓ | ✓ | P | ? |
| Strict mode or commitment lock | ✓ (dynamic PIN) | ✓ (password) | ? | ✓ (wait + sentence) | ✓ (24 h / 3 d / 7 d) | P (30 days) | ✗ | ✓ (password, brake) | ✓ | ? | ✓ | ✓ |
| Accountability partner or external key | ✓ (OTP/PIN) | ✓ | ✗ | ✗ | P (lock code) | ✗ | ✗ | ✓ (give away password) | ✓ (social) | ✗ | ? | ~ (rooms) |
| Uninstall or tamper protection | ? | ✓ (Device Admin) | ? | ? | ? | ? | ✗ | ~ (settings password) | ✓ | ? | ✓ | ✓ |
| Focus sessions / timer | ✗ | ✗ | ✗ | ✗ | ✓ | ✗ | ✗ | ~ (emergency brake) | ~ | ✓ (focus times) | ✓ | ✓ |
| Stats and time saved | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| Warns when the service is killed + OEM guide | ✗ (per reviews) | ? | ✗ | ? | ✓ | ? | ✓ | ✓ | ~ (nags) | ? | ~ (help page) | ? |
| No ads | ✗ | ✓ | ✗ | ✗ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| No account needed | ✓ | ✓ | ✓ | ✓ | ✓ | ? | ✓ | ✓ | ✓ (optional) | ✓ (optional) | ✓ (optional) | ? |
| Open source | ✗ | ✗ | ✗ | ✗ | ✗ | ✗ | ✓ | ✓ | ✗ | ✗ | ✗ | ✗ |
| Core blocking free with no cap | ✓ (with ads) | ~ | ✓ (with ads) | ✗ | ✓ | ✓ | ✓ | ✓ | ✓ | ~ (1 app) | ~ | ~ |

Sources for the matrix are the per-app sections above. "?" means the listing, site and code I checked didn't say. It does not mean the feature is absent.

## Gaps no competitor fills well

1. **Detection that survives app updates.** None of the Android blockers reviewed documents a way to update detection without shipping a new app version, so a layout change in Instagram or YouTube leaks until the next release. Only the pre-release Blueturboguy07/noscroll ships signed, updatable rules with match-count health checks, and only for its web wrapper.
2. **Honest health status.** Several apps say "running" while detecting nothing. A few (BlockR, Unhook, Scrolless, DetoxDroid) notify when the service dies. None of the reviewed apps documents a check that detection still works on the installed app version, for example a canary probe, or flagging a supported app that hasn't been detected for N opens.
3. **DM context done right.** The ideal: the friend's reel plays with pause, like, comment and share all working, and only the swipe to the next video is blocked. NoScroll's One Reel mode breaks interactions, ScrollGuard charges for it, and most apps don't do it at all.
4. **Stories and Status, beyond Instagram.** WhatsApp Status and Channels (huge in India) are covered only by AppBlock, behind a paywall. Telegram and Messenger stories, and Snapchat's Discover part of the Stories tab, are barely covered.
5. **The streaming and AI vertical feeds of 2025-2026.** None of the Play apps reviewed lists Netflix Clips, Disney+ Verts, JioHotstar Tadka, Meta AI's Vibes, or micro-drama apps (Moj, ReelShort, DramaBox). The only mention found is a small GitHub project, FoucsReels, which counts Netflix Clips. See the [distraction catalog](02-distraction-catalog.md).
6. **Variants and loopholes.** Instagram Lite and Facebook Lite, the mobile websites in Chrome, Brave and Samsung Internet, in-app browsers, split screen, floating windows and picture-in-picture are handled patchily. Reviews show users find these holes within days.
7. **Performance budget.** Lag and battery complaints are common. Only BlockR publishes a measurement method. No app publishes figures for frame-time impact or wake-ups.
8. **Trust you can check.** Open source, Play-distributed, no ads, no account, no analytics, a service scoped to chosen apps, and no internet permission (or internet used only for rule updates). Scrolless and DetoxDroid come closest, but cover less.
9. **Humane strictness.** Strict modes are either easy to beat (revoke the overlay permission, toggle accessibility) or punishing (multi-day lockouts with no exit). Few apps offer calibrated friction: an escalating delay, a typed reason, a partner key, and a time-boxed emergency exit.
10. **India-first defaults.** None of the apps reviewed says it handles Instagram's Reels-first launch test in India, ShareChat, Moj (now micro-dramas), JioHotstar Tadka, or Glance lock-screen feeds. WhatsApp Status is covered only by AppBlock's paid tier, and a YouTube study whitelist only by Regain's paid tier.
11. **Graceful degradation.** None of the apps reviewed explains what happens under Android 17 Advanced Protection, or documents a fallback for when Accessibility is unavailable.

## Recommended feature set for Focus

Ordered by priority within each phase. "Copy" points back to the competitor that does it best.

### MVP (ship first)

1. **Reliable in-app back-out for the P0 surfaces** in [02-distraction-catalog.md](02-distraction-catalog.md): Instagram Reels (tab, feed, DM, link, and Reels as launch screen), YouTube Shorts (tab, shelf to player, links, resume-on-launch), Facebook Reels, Snapchat Spotlight, TikTok (feed-level or whole-app budget), and WhatsApp Status/Updates.
   - **Block sequence:** cover the player on the first frame and mute, then press `GLOBAL_ACTION_BACK` (copy BlockR).
   - **When Back won't work:** if the surface is the app's launch screen, for example Instagram's Reels-first test, tap the Home, Following or Chats tab instead.
   - **Verify:** check the result, retry with a bounded number of attempts, and never loop.
2. **DM- and link-aware allowance.** If a Reel or Short was opened from a chat or a link, let that one play with all interactions, then back out when the pager moves to the next video (copy BlockR, Curbox, tlt). Make it a per-app switch that is on by default.
3. **Performance and privacy foundations.**
   - **Scope:** set `android:packageNames` to the apps the user enabled, act on window-state events, throttle content-change processing, and never walk the whole node tree on every scroll frame (copy BlockR).
   - **Drop gesture injection:** Focus's current counter-scroll injection (`ScrollBlockingHandler`, `EnhancedBlockingManager.dispatchGesture`) is the kind of behaviour behind competitors' jank and interference complaints. Remove it from the MVP.
   - **Privacy:** no ads, no account, no analytics; prominent disclosure that meets Play policy.
4. **Health and recovery.**
   - Detect a killed or disabled service and notify the user.
   - Guide per OEM, using dontkillmyapp.
   - Offer a "Test now" check per app (copy Unhook).
   - Flag "supported app opened N times with no detection on this version".
   - Explain Android 13+ restricted settings and Android 17 Advanced Protection.
   - Warn when another accessibility blocker is active.
5. **Detection rules as data.** Keep detectors in a versioned rules file with per-app-version selectors, plus a bundled fallback. Remote signed updates come later, but the format should allow them from day one (copy Blueturboguy07/noscroll).
6. **Simple controls.** Per-surface switches. Three modes per surface: Block, Budget (a daily budget shared across short-video apps, copy Shortstop), and Schedule.
7. **A humane pause.** A short friction step (typed reason or a 10-second breath), a cap on break length, a daily break quota, and a minimum gap between pauses (copy DetoxDroid and Shortstop).
8. **Local stats.** Blocks per surface, time saved, streak.

### Next (P1)

1. **Whole-app limits, schedules and focus sessions.** Include a UsageStats fallback for when Accessibility is unavailable. Add optional Deep Focus sessions that can't be cancelled (Opal) and an allow-list mode.
2. **Strict mode and accountability.**
   - **Exit friction:** wait plus a typed sentence (Shortstop), or a multi-step unlock (minulo).
   - **External key:** a partner-held PIN, or a time-based one-time code a partner can generate (NoScroll's dynamic PIN).
   - **Escapes and locks:** an emergency exit with a cooldown; tamper protection for the settings, uninstall and the date and time (ScreenZen).
   - **Avoid** blocking system Settings pages.
3. **Infinite-feed friction.** For Instagram Home and Explore, YouTube Home, X For You, Threads and Reddit: measure scroll time and distance and show an interstitial (ScrollGuard, DetoxDroid), offer pages of N posts (Cool Snail), and redirect to Following or Subscriptions where the app has such a tab.
4. **Single-pass and count-based viewing.** A "let me through once" mode (NoScroll's Curious) and an N-videos-then-cooldown mode (Unhook).
5. **Stories controls.** Instagram, Facebook and Snapchat (including Discover), and the WhatsApp Channels directory.
6. **Loophole coverage.** Instagram Lite and Facebook Lite, Reels and Shorts on the mobile web in major browsers, split screen and floating windows, and pausing picture-in-picture or mini-player playback.
7. **India pack.** ShareChat, Moj and Moj Lite, JioHotstar Tadka, Netflix Clips, micro-drama apps as whole-app budgets, and a guide to switching off Glance lock-screen content.
8. **Onboarding complements.** Suggest YouTube's Shorts feed limit at 0, Instagram's daily reminder, and turning off Google Discover. All are free and stack with Focus.

### Later (P2)

1. **Signed remote rules.** Updates delivered from a GitHub-hosted feed, community rule pull requests, and device or emulator probes that replay recorded accessibility trees in CI.
2. **Grayscale and calming tools.** Grayscale through `WRITE_SECURE_SETTINGS` via Shizuku or adb (DetoxDroid), automatic Do Not Disturb, a minimal launcher, and widgets with a Quick Settings tile.
3. **Physical friction without selling hardware.** Unlock with an NFC tag (Jomo, Brick), and the face-down wait timer (un:short).
4. **Study mode.** A YouTube channel whitelist (Regain) and a website allow-list.
5. **Later surfaces.** Disney+ Verts, Spotify's vertical video, YouTube Music Samples, Meta AI's Vibes, and alternative or patched YouTube clients.

### Notes on Focus's current code (read-only observations)

These were read on 24 Dec 2026. The working tree had uncommitted changes from other work at the time, so re-check before acting.

- `app/src/main/res/xml/accessibility_service_config.xml` declares no `android:packageNames`, in both the committed version and the working copy. It subscribes to `typeWindowStateChanged|typeWindowContentChanged`, with `typeViewScrolled` added in the working copy, plus `flagIncludeNotImportantViews`. So Focus receives events from every app, including banking apps and keyboards. Scope it to the enabled targets plus the browsers, if browser filtering stays.
- `app/src/main/java/com/aryanvbw/focus/ui/blocking/ContentBlockingViewModel.kt:45` uses `com.tiktok.android`. The rest of the code, and the Play listing, use `com.zhiliaoapp.musically`.
- `ScrollBlockingHandler.kt` and `EnhancedBlockingManager.kt` inject gestures (`dispatchGesture`) to counter-scroll or disrupt the feed. Competitors' reviews link this class of behaviour to lag and interference with other apps. Back-out plus tab redirect is the simpler and more reliable primitive.
