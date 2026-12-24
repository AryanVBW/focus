# Distraction catalog: Android surfaces that drive mindless scrolling (December 2026)

This catalog lists the screens inside Android apps where mindless scrolling happens, and what Focus should do on each. It is the companion to [01-competitors.md](01-competitors.md).

**Checked:** 24 December 2026.

## How to read the tables

| Column | Meaning |
|---|---|
| **Surface** | The screen or element that drives scrolling |
| **App · package** | Package names were checked against the public Google Play listing (US) on 24 Dec 2026, unless marked ⚠ |
| **How the user reaches it** | The usual entry points, with the source that documents them |
| **Kind** | See the list below |
| **From a DM or link?** | Whether the surface can be opened from a chat or a shared link, and what Back then does |
| **Sensible block** | See the list below |
| **Priority** | **P0** ships in the MVP. **P1** comes next, because its reach is smaller or it needs another mechanism. **P2** is later or niche. |

**Kinds of surface:**

- **Bottom tab:** a destination in the app's navigation bar.
- **Top tab:** a tab inside one screen.
- **Full-screen viewer:** a vertical pager, where each swipe brings the next item.
- **Shelf:** a row or card inside another feed.
- **Inline:** an item that autoplays inside a feed.
- **Whole app:** the app itself is the feed.

**Kinds of block:**

- **Back out:** `GLOBAL_ACTION_BACK`.
- **Redirect:** tap a safe tab, such as Home, Following, Chats or Subscriptions.
- **Cover:** overlay one element and keep the rest of the screen usable.
- **Limit:** a time or count budget, or friction before continuing.
- **Allow once:** let the item that was opened from a chat or link play, then block the swipe to the next item.
- **Guide:** send the user to the app's own setting.

**Verification markers:**

- ✔ The behaviour is documented by an official or reputable source, linked inline.
- ⚠ Not verified in this research. Confirm before writing detection code.

**Nothing here was tested on a device.** Even ✔ rows describe behaviour as written up by others. Capture view IDs, content descriptions and Back behaviour on real devices, per app version, before coding a detector.

---

## 1. Short-video feeds

### 1.1 Instagram (`com.instagram.android`) and Instagram Lite (`com.instagram.lite`)

| Surface | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|
| **Reels tab** | ✔ In Meta's global navigation, DMs sit in the centre of the bar, Reels is the second tab, and users can swipe sideways between tabs ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)). ⚠ A March 2026 variant is reported with Reels in the centre (Home, Reels, DMs, Search, Profile) ([Storrito](https://storrito.com/resources/what-instagrams-navigation-redesign-actually-changed/)). **✔ India test:** the app opens straight into Reels, with Stories at the top and a new Following tab offering All, Friends and Latest ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/), [TechCrunch](https://techcrunch.com/2025/09/29/instagram-is-testing-a-reels-first-ui-in-india-and-south-korea/)). | Bottom tab opening a full-screen viewer | Not applicable (it's a tab) | **Redirect**, not Back: tap Home, Following or DMs. When Reels is the launch screen, Back exits Instagram. Because users can swipe sideways into Reels, run detection on tab changes, not only on taps. | **P0** |
| **Reels viewer opened from the Home feed or a profile** | Tap an inline reel in the feed or a reel in a profile grid | Inline item opening a full-screen viewer | Back returns to the feed or profile | **Back out.** Optionally allow reels opened from a profile the user chose to visit. | **P0** |
| **Reels viewer opened from a DM** | Tap a reel shared in a chat | Full-screen viewer. ✔ The pager keeps going into recommended reels; blockers close it when the pager moves on ([BlockR](https://dev.to/bellum_studio/how-android-instagram-reels-youtube-shorts-blockers-work-under-the-hood-2026-engineering--1lb9)). | ✔ Yes. Back returns to the chat ([ShortsReels Blocker](https://play.google.com/store/apps/details?id=com.tlt.shortsreelsblocker), [BlockR](https://play.google.com/store/apps/details?id=reel.blockr)). | **Allow once**, with like, comment, pause and share all working. Back out when the pager advances. | **P0** |
| **Reels opened from an external link** (`instagram.com/reel/…` shared in WhatsApp, Telegram or a browser) | Tap the link | Full-screen viewer | ✔ Yes ([ShortsReels Blocker](https://play.google.com/store/apps/details?id=com.tlt.shortsreelsblocker)). ⚠ Whether Back returns to the sending app depends on the task stack. | **Allow once**, as for DMs. Treat "the previous foreground app was another package" as link origin. | **P0** |
| **Explore grid** | Search tab: a grid of recommended posts and reels | Bottom tab with a grid. Tapping an item opens a feed of recommendations. | Not applicable | **Cover** the grid and keep the search box and results. ✔ BlockR does exactly this ([Play](https://play.google.com/store/apps/details?id=reel.blockr)). Or back out of the feed the grid opens. | P1 |
| **Instagram Lite Reels** | ✔ Instagram Lite has 1B+ installs ([Play](https://play.google.com/store/apps/details?id=com.instagram.lite)). ✔ A NoScroll review complains that Lite reels aren't blocked ([Play](https://play.google.com/store/apps/details?id=com.newswarajya.noswipe.reelshortblocker)). ⚠ The Lite UI was not checked. | ⚠ | ⚠ | Same rules as the main app | P1 |

### 1.2 YouTube (`com.google.android.youtube`)

| Surface | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|
| **Shorts tab** | ✔ The Shorts button in the bottom navigation. Patches exist to hide it ([Morphe "Navigation bar"](https://github.com/MorpheApp/morphe-patches)). | Bottom tab opening a full-screen viewer | Not applicable | **Redirect** to Home or Subscriptions, or Back | **P0** |
| **Shorts player opened from shelves** | ⚠ Shorts shelves in Home, Subscriptions, Search results and channel pages. Not re-verified here, but patches exist to hide "Shorts components" ([Morphe](https://github.com/MorpheApp/morphe-patches)). | Shelf opening a full-screen viewer | Back returns to the page that held the shelf | **Back out** of the player. Covering the shelves themselves is optional (P2). | **P0** (player) |
| **Shorts opened from links** (`youtube.com/shorts/…` in WhatsApp, Telegram or Instagram DMs) | Tap the link | Full-screen viewer | ✔ Yes ([ShortsReels Blocker](https://play.google.com/store/apps/details?id=com.tlt.shortsreelsblocker)). ⚠ Whether Back returns to the sending app. | **Allow once**, then block the next swipe | **P0** |
| **YouTube reopens into Shorts** | ✔ YouTube can resume Shorts on launch if they were the last thing watched. A patch exists to stop it ([Morphe "Disable Shorts resuming on startup"](https://github.com/MorpheApp/morphe-patches)). | Full-screen viewer at launch | Not applicable | **Redirect** to Home, because Back would exit the app | **P0** |
| **YouTube's own Shorts feed limit** | ✔ You → Settings → Time management → Shorts feed limit. Can be set to zero; adults can dismiss it ([YouTube Help](https://support.google.com/youtube/answer/16671528?hl=en)). | Setting | Not applicable | **Guide:** suggest 0 minutes during onboarding as a free extra layer | Onboarding |
| **Vertical live feed** | ✔ A vertical live-stream feed exists in the YouTube app ([YouTube Help](https://support.google.com/youtube/answer/13822251?hl=en-IN)) | ⚠ Full-screen viewer | ⚠ | Back out | P2 |

### 1.3 Facebook (`com.facebook.katana`) and Facebook Lite (`com.facebook.lite`)

| Surface | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|
| **Reels tab** (formerly Watch, then Video) | ✔ The Video tab was renamed Reels in June 2025, and all newly posted videos are shared as reels ([Engadget](https://www.engadget.com/social-media/facebook-videos-are-all-just-going-to-be-reels-now-185807805.html), [Meta](https://about.fb.com/news/2025/06/making-it-easier-create-videos-facebook/)) | Navigation tab opening a full-screen viewer. ⚠ Whether the tab bar sits at the top or bottom on Android. | Not applicable | **Redirect** to Home, or Back | **P0** |
| **Reels in the News Feed** | Reels shelves and inline reels; tap to open | Shelf or inline item opening a full-screen viewer | Back returns to the feed | **Back out** of the viewer. Since long videos are now reels too, don't block a video the user opened on purpose. ✔ A StopScroll review complains it blocked longer videos ([Play](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll)). | **P0** |
| **Reels opened from links or chats** (`facebook.com/reel/…`, fb.watch, shared in Messenger or WhatsApp) | Tap the link | Full-screen viewer | ⚠ Yes, by analogy with Instagram | **Allow once** | **P0** |
| **Facebook Lite Reels** | ✔ Facebook Lite has 1B+ installs ([Play](https://play.google.com/store/apps/details?id=com.facebook.lite)). ⚠ The UI was not checked. | ⚠ | ⚠ | Same rules | P1 |

### 1.4 Snapchat (`com.snapchat.android`)

| Surface | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|
| **Spotlight tab** | ✔ Five tabs: Map, Chat, Camera, Stories, Spotlight ([Snap evidence to the UK Parliament](https://committees.parliament.uk/writtenevidence/130169/pdf)). ✔ Snap dropped its three-tab "Simple Snapchat" redesign in April 2025 and kept five tabs ([TechCrunch](https://techcrunch.com/2025/04/29/snapchat-abandons-plans-for-a-simplified-version-of-its-app/)). ✔ The "Spotlight is now Reals" rename on 1 April 2026 was an April Fools' joke ([Snap](https://newsroom.snap.com/still-spotlight-but-still-real)), so don't match on the tab label alone. | Bottom tab opening a full-screen viewer | Not applicable | **Redirect** to Chat or Camera | **P0** |
| **Spotlight snap shared in a chat** | Tap the snap in the conversation | ⚠ Full-screen viewer; whether swiping continues into the feed is unverified | ⚠ Yes | **Allow once** | **P0** |
| **Snap Map public snaps** | Map tab | ⚠ | Not applicable | Back out of the public-snap viewer | P2 |

### 1.5 TikTok (`com.zhiliaoapp.musically`)

| Surface | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|
| **For You and Following feeds** | The app opens into the feed | Whole app; the Home tab is a full-screen viewer | ⚠ Videos from links and DMs open in the same player | **Limit:** a whole-app time budget or a block. Optionally redirect to Inbox. **Allow once** for links and DMs (BlockR, for example, covers videos but keeps inbox and profile usable ([Play](https://play.google.com/store/apps/details?id=reel.blockr))). | **P0** outside India. ✔ TikTok has been banned in India since 2020 ([Moneycontrol](https://www.moneycontrol.com/news/technology-startup/newsletters/MCTech3/why-amazon-backed-out-of-ipl-sharechat-parent-lands-big-money/)). |
| **Regional variants** | ⚠ `com.ss.android.ugc.trill` (the Asian build) and TikTok Lite `com.zhiliaoapp.musically.go` were not visible in the US Play store | Whole app | ⚠ | Same as the main app | P2 |

TikTok's own settings: a daily screen-time limit that needs a passcode to continue, and a 60-minute default for under-18 accounts ([TikTok](https://www.tiktok.com/safety/en-gb/well-being-guide)).

### 1.6 X, LinkedIn, Reddit, Pinterest, Threads

| Surface | App · package | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|---|
| **Video tab** | X · `com.twitter.android` | ✔ The play-button icon in the bottom navigation opens a feed of recommended videos ([X](https://blog.x.com/en/business/video-tab-launch)). Launched in the US in January 2025 ([TechCrunch](https://techcrunch.com/2025/01/20/x-is-rolling-out-a-dedicated-vertical-video-feed-for-us-users/)). ⚠ The global expansion is reported only by secondary sources ([UMA Technology](https://umatechnology.org/x-expands-its-vertical-video-feed-to-global-users/)). | Bottom tab opening a full-screen viewer | Not applicable | **Redirect** to Home | P1 |
| **Immersive player opened from the timeline** | X | ✔ Tapping a video in the timeline opens a full-screen player, and swiping up brings more videos ([TechCrunch](https://techcrunch.com/2025/01/20/x-is-rolling-out-a-dedicated-vertical-video-feed-for-us-users/)) | Inline item opening a full-screen viewer | ⚠ Also opens from DMs and links | **Allow once**, then block the next swipe | P1 |
| **Video tab, vertical video feed** | LinkedIn · `com.linkedin.android` | ⚠ A Video tab reportedly joined the bottom navigation in early 2026 ([Storrito](https://storrito.com/resources/linkedin-dedicated-vertical-video-tab-architecture-bet/)). ✔ The rollout was limited as of August 2026 ([Cloudspress](https://www.cloudspress.com/linkedin-has-a-tiktok-style-video-feed-heres-what-it-means/)). ✔ The tab was removed in several countries, including Germany, in March 2025 ([via-digital](https://www.via-digital.at/blog/linkedin-video-feed)). | Bottom tab, where present, opening a full-screen viewer | ⚠ | **Redirect** to Home | P1 |
| **Full-screen video feed and the "Videos for you" shelf** | Reddit · `com.reddit.frontpage` | ✔ Reddit has had a swipeable full-screen video feed since 2021, and a separate Watch feed since 2023 ([9to5Mac](https://9to5mac.com/2021/08/13/reddit-rolling-out-new-video-feed-on-ios-that-is-very-tiktok-like/), [ZDNet](https://zdnet.com/article/reddit-is-getting-a-tiktok-like-vertical-video-feed-heres-how-you-can-watch)). ✔ The Watch feed exists on Android ([PiunikaWeb](https://piunikaweb.com/2025/10/22/reddit-android-bug-stretching-and-distorting-videos/)). ✔ A "Videos for you" shelf appears in the Home feed ([Morphe patch](https://github.com/MorpheApp/morphe-patches)). | Full-screen viewer, plus a shelf | ⚠ Links open the post | **Allow once** for the tapped video, then **back out** when the pager advances. **Cover** the shelf. | P1 |
| **Watch feed, Today, Videos and Ideas** | Pinterest · `com.pinterest` | ✔ A full-screen Watch feed launched in 2021 ([Pinterest](https://newsroom.pinterest.com/en-gb/news/pinterest-introduces-takes-and-new-ways-to-watch-discover-and-shop/)). ⚠ The 2026 layout is unverified. minulo lists Today, Videos and Ideas as the surfaces it hides ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). | ⚠ | ⚠ | Back out of the video pager, or limit | P2 |
| **Video in the feed** | Threads · `com.instagram.barcelona` | ⚠ None of the sources checked describes a dedicated vertical video tab in Threads. Videos play inline in the For You feed. un:short's home-feed beta pauses the Threads feed ([Play](https://play.google.com/store/apps/details?id=com.muuu.unshort)). | Inline in an infinite feed | ⚠ Post links open the single post | Treat it as an infinite feed (§3) | P2 |

### 1.7 Vertical feeds inside streaming, music and shopping apps

| Surface | App · package | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|---|
| **Clips** | Netflix · `com.netflix.mediaclient` | ✔ The redesigned mobile app adds a Clips section to the bottom navigation ([PCMag](https://au.pcmag.com/video-streaming-services/117409/cant-decide-what-to-watch-netflixs-new-vertical-feed-might-have-the-answer)). Rollout began on 30 Apr 2026, and Netflix says the design has been global since 25 Aug 2026 ([Netflix](https://about.netflix.com/news/introducing-exciting-new-ways-to-find-and-enjoy-your-next-favorite-on-mobile)). | Bottom tab opening a full-screen viewer | Not applicable | **Redirect** to Home. Playing a title from Clips is fine. | P1 |
| **Verts** | Disney+ · `com.disney.disneyplus` | ✔ A Verts icon in the navigation bar opens a vertical feed of scenes; US only, from 12 Mar 2026 ([Disney](https://thewaltdisneycompany.com/news/verts-disney-plus/)) | Bottom tab opening a full-screen viewer | Not applicable | **Redirect** to Home | P2 |
| **Tadka (micro shows)** | JioHotstar · `in.startv.hotstar` | ✔ The listing describes Tadka as a new tab of micro shows ([Play](https://play.google.com/store/apps/details?id=in.startv.hotstar)) | Tab, ⚠ probably vertical micro-episodes | Not applicable | **Redirect** to Home, or a **limit** | P1 (India) |
| **Vertical video in Home; "Discover" feed test** | Spotify · `com.spotify.music` | ✔ The 2023 redesign added a scrollable video discovery feed ([Spotify](https://newsroom.spotify.com/2023-03-08/new-home-page-scroll-clips-previews/)). ⚠ A video feed in a fourth "Discover" tab was spotted in testing ([WERSM](https://wersm.com/spotify-is-testing-discover-a-new-tiktok-like-video-feed/)). ✔ Spotify's video settings include an "Other videos" switch that covers vertically scrolling videos and creator videos ([Spotify](https://support.spotify.com/ly-en/article/video-settings/)). | Shelf, ⚠ opening a full-screen viewer | ⚠ | **Guide** the user to Spotify's own switch first, then back out | P2 |
| **Samples** | YouTube Music · `com.google.android.apps.youtube.music` | ✔ The Samples tab left the bottom bar in November 2026. The feed is still reachable from a "Sample this" card on artist pages and a Samples icon on album and playlist pages ([Android Authority](https://www.androidauthority.com/youtube-music-removes-samples-tab-3736439/), [Android Headlines](https://www.androidheadlines.com/2026/11/youtube-music-samples-feed-loses-dedicated-tab-android-ios.html)). | Full-screen viewer | ⚠ | Back out | P2 |
| **Inspire, miniTV** | Amazon · `com.amazon.mShop.android.shopping`, Amazon India · `in.amazon.mShop.android.shopping` | ✔ Amazon shut down Inspire, its TikTok-style feed, in February 2025 ([TechCrunch](https://techcrunch.com/2025/02/18/amazon-kills-inspire-its-tiktok-style-feed-for-discovering-products/)). ✔ The Indian app includes free miniTV videos ([Play](https://play.google.com/store/apps/details?id=in.amazon.mShop.android.shopping)). ⚠ Whether miniTV has a vertical feed. | ⚠ | ⚠ | Limit | P2 |
| **Video commerce and livestreams** | Flipkart · `com.flipkart.android` | ✔ Flipkart runs video commerce and livestream events ([Flipkart](https://stories.flipkart.com/announcement/indians-spent-over-2-million-hours-on-flipkart-s-video-commerce-offerings-in-the-past-one-year)). ⚠ A dedicated vertical-feed tab was not verified. | ⚠ | ⚠ | ⚠ | P2 ⚠ |
| **Creator videos** | Myntra · `com.myntra.android` | ✔ Creator-led and social commerce make up about 10% of Myntra's revenue ([Mint](https://www.livemint.com/companies/news/myntra-social-commerce-creators-fashion-shopping-11791395936063.html)). ⚠ Which in-app surface shows these videos. | ⚠ | ⚠ | ⚠ | P2 ⚠ |
| **Vibes (AI-generated short videos)** | Meta AI · `com.facebook.stella` | ✔ A Vibes feed of short AI videos launched in the Meta AI app on 25 Sep 2025 and lifted downloads ([TechCrunch](https://techcrunch.com/2025/10/20/meta-ais-app-downloads-and-daily-users-spiked-after-launch-of-vibes-ai-video-feed/), [Fello AI](https://felloai.com/meta-ai-video-generator/)) | ⚠ A feed inside the app | ⚠ | Back out, or a whole-app limit | P2 |
| *(OpenAI Sora app)* | No longer on Play | ✔ The Sora app shut down on 26 Apr 2026 ([IntuitionLabs](https://intuitionlabs.ai/articles/openai-sora-2-video-app)) | n/a | n/a | n/a | Not needed |

### 1.8 Indian short-video, micro-drama and similar apps

These apps are short-video feeds end to end. There is no "good part" to keep, so the block is a whole-app limit or schedule. Instagram and YouTube keep their Reels and Shorts rules above.

| App · package | What it is now (✔ from its Play listing unless noted) | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|
| Moj · `in.mohalla.video` | ✔ Repositioned as "Moj: Free Short Drama Shows", with drama episodes of 2-5 minutes ([Play](https://play.google.com/store/apps/details?id=in.mohalla.video)). ✔ Its parent ShareChat is betting on micro-dramas ([Entrepreneur](https://india.entrepreneur.com/technology/inside-sharechats-financial-turnaround-the-next-big-bet-on-microdrama)). | Whole app (vertical episodes) | ⚠ Shared links | Whole-app budget or schedule | P1 (India) |
| Moj Lite · `com.next.innovation.takatak` (the former MX TakaTak package) | ✔ Short videos, live streaming and video calls ([Play](https://play.google.com/store/apps/details?id=com.next.innovation.takatak)). ✔ MX TakaTak merged into Moj in 2022 ([Times of India](https://timesofindia.indiatimes.com/sharechat-and-mx-media-announce-a-strategic-merger-of-moj-and-mx-takatak-to-create-indias-largest-short-video-platform/articleshow/89503501.cms)). | Whole app | ⚠ | Whole-app budget | P1 (India) |
| ShareChat · `in.mohalla.sharechat` | ✔ A feed of WhatsApp statuses, trending videos and reels, memes and quotes in 15+ Indian languages ([Play](https://play.google.com/store/apps/details?id=in.mohalla.sharechat)) | Whole-app feed, ⚠ plus a video viewer | ✔ Its content is made for sharing to WhatsApp | Whole-app budget. ⚠ Backing out of only the video viewer needs on-device research. | P1 (India) |
| Josh · `com.eterno.shortvideos` | ✔ Now built around live one-to-one calls and chat, with short videos and audio stories ([Play](https://play.google.com/store/apps/details?id=com.eterno.shortvideos)). Last updated 27 Apr 2026. | Whole app | ⚠ | Whole-app budget | P2 |
| Chingari · `io.chingari.app` | ✔ Now live streams, creator battles and audio rooms ([Play](https://play.google.com/store/apps/details?id=io.chingari.app)) | Whole app | ⚠ | Whole-app budget | P2 |
| Roposo | ⚠ `com.roposo.android` was not found in the US Play store | n/a | n/a | n/a | P2 ⚠ |
| ReelShort · `com.newleaf.app.android.victor`, DramaBox · `com.storymatrix.drama` | ✔ Micro-drama streaming, 100M+ installs each ([ReelShort](https://play.google.com/store/apps/details?id=com.newleaf.app.android.victor), [DramaBox](https://play.google.com/store/apps/details?id=com.storymatrix.drama)) | Whole app (episodic vertical video) | ⚠ | Whole-app budget or schedule | P1 |
| Kwai · `com.kwai.video` | ✔ Short video and drama, 500M+ installs ([Play](https://play.google.com/store/apps/details?id=com.kwai.video)) | Whole app | ⚠ | Whole-app budget | P2 |
| Lemon8 · `com.bd.nproject` | ✔ TikTok's lifestyle community app ([Play](https://play.google.com/store/apps/details?id=com.bd.nproject)) | Whole-app feed | ⚠ | Whole-app budget | P2 |

---

## 2. Stories and status

| Surface | App · package | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|---|
| **WhatsApp Status** (Updates tab) | WhatsApp · `com.whatsapp`, WhatsApp Business · `com.whatsapp.w4b` | ✔ The Updates tab holds Status and Channels. Meta added ads in Status, promoted channels and channel subscriptions there in June 2025 ([Meta](https://about.fb.com/news/2025/06/helping-you-find-more-channels-businesses-on-whatsapp/)), with a global rollout reported from 27 Feb 2026 ([TechNerdiness](https://www.technerdiness.com/whatsapp/hide-whatsapp-status-ads/)). ✔ AppBlock blocks WhatsApp Status and Channels separately from chats, which shows this is technically feasible ([AppBlock](https://appblock.app/how-to-block-instagram-reels-youtube-shorts-or-snapchat-stories-on-android/)). | Bottom tab opening a full-screen status viewer that ⚠ auto-advances through contacts | ⚠ Yes: a contact's status can be opened from the chat or contact screen, and Back returns there | **Redirect** from Updates to Chats. Optionally allow a status opened from a chat. Never touch chats or calls. | **P0** (very large in India) |
| **WhatsApp Channels** | Same apps | ✔ The channel list and directory inside Updates ([Meta](https://about.fb.com/news/2025/06/helping-you-find-more-channels-businesses-on-whatsapp/)) | A list, then the channel's feed | ⚠ Forwarded channel posts appear in chats | **Cover** the directory and channel feeds. Allow forwarded posts. | P1 |
| **Instagram Stories** | Instagram · `com.instagram.android` | ✔ The tray stays at the top of Home, even in the Reels-first layout ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)). Also profile rings, and stories shared in DMs. | Full-screen viewer, ⚠ which auto-advances to the next account | ⚠ Yes: shared stories and mentions open from DMs, and Back returns to the chat | Optional. **Cover** the tray or stop the auto-advance. Allow stories opened from a DM or a profile. ✔ BlockR offers a "block Stories" switch ([Play](https://play.google.com/store/apps/details?id=reel.blockr)). | P1 |
| **Facebook Stories** | Facebook · `com.facebook.katana` | ✔ Stories appear at the top of both Facebook and Messenger ([guide](https://www.rickyspears.com/facebook/facebook-messenger-story-not-showing/)) | Full-screen viewer | ⚠ | Optional block | P1 |
| **Snapchat Stories tab** (friends, plus Discover and public content) | Snapchat · `com.snapchat.android` | ✔ The Stories tab is one of five ([UK Parliament](https://committees.parliament.uk/writtenevidence/130169/pdf)). ✔ Public and publisher content shows up through public Stories, Discover, Spotlight and Snap Map ([guide](https://rottenwifi.com/snapchat-how-to-use-my-story-live-stories-and-discover/)). ⚠ The exact 2026 layout. | Bottom tab opening a viewer | ⚠ Stories shared in chat | **Cover** the Discover and public section, keep friends' stories. ✔ minulo hides Spotlight and Discover and keeps chats and stories ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). | P1 |
| **Telegram Stories** | Telegram · `org.telegram.messenger` | ✔ A story bar sits above the chat list. There is no global switch to turn it off; you hide one contact at a time by archiving ([Telegram](https://telegram.org/tour/stories), [Androidsis](https://en.androidsis.com/hide-telegram-stories/)). | Full-screen viewer | ⚠ From chats and channels | Optional: back out of the viewer | P2 |
| **Messenger Stories** | Messenger · `com.facebook.orca` | ✔ Shared with Facebook Stories. Meta's Android instructions point to a Stories entry at the bottom right of the app ([Cloudspress](https://www.cloudspress.com/stories-not-showing-on-facebook-messenger-causes-and-fixes/)). ⚠ The exact placement. | Full-screen viewer | ⚠ | Optional block | P2 |

---

## 3. Infinite feeds

There is no single screen to remove here: the useful content and the endless part share one feed. The right tools are friction and redirects, not Back.

| Surface | App · package | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|---|
| **Home feed: suggested posts and reels after followed content** | Instagram · `com.instagram.android` | The Home tab, scrolling past posts from followed accounts. ✔ The India test adds a Following tab with a chronological Latest view ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)). | Bottom tab, infinite feed | Not applicable (a tab). ⚠ A post shared in a DM opens as a single post, and Back returns to the chat. | **Limit:** stop after N posts or at "You're all caught up". ✔ BlockR offers "stop the home feed after the first posts" ([Play](https://play.google.com/store/apps/details?id=reel.blockr)). Or **redirect** to Following, then Latest. | P1 |
| **Explore** | Instagram | See §1.1 | Bottom tab with a grid | Not applicable | **Cover** the grid, keep search | P1 |
| **Home recommendations** | YouTube · `com.google.android.youtube` | ✔ The Home tab. minulo hides Home recommendations and keeps Subscriptions ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). Patches exist that change the start page ([Morphe](https://github.com/MorpheApp/morphe-patches)). | Bottom tab, infinite feed | ⚠ A video link opens the watch page, which has its own recommendations underneath | **Redirect** to Subscriptions when the app opens, plus scroll-time friction | P1 |
| **News Feed** (suggested posts and reels) | Facebook · `com.facebook.katana` | The Home tab. ✔ minulo hides suggested posts ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). | Feed | ⚠ Shared posts open as single posts | **Limit:** scroll friction or pagination. Don't break the feed refresh. ✔ A StopScroll review complains that it did ([Play](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll)). | P1 |
| **For You** | X · `com.twitter.android` | ⚠ The For You and Following tabs at the top of Home. ✔ minulo opens X on Following ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). | Top tab, infinite feed | ⚠ Post links open the single post with replies | **Redirect** to Following. Pages of N posts with a pause, which ✔ Cool Snail does on X and Reddit ([Play](https://play.google.com/store/apps/details?id=com.coolsnail.blockshortvideos)). | P1 |
| **For You** | Threads · `com.instagram.barcelona` | ✔ Users can choose their default feed, such as Following or a custom feed ([Lifehacker](https://lifehacker.com/tech/you-can-finally-change-your-default-feed-on-threads)). ⚠ No dedicated vertical video tab was found; videos play inline in the feed. | Top tab, infinite feed | ⚠ Post links open the single post | **Guide** the user to set Following as the default, then redirect | P1 |
| **Home, Popular and the "Videos for you" shelf** | Reddit · `com.reddit.frontpage` | ✔ The Home feed has For You, Following and Popular tabs in Reddit 2026.40 and later, plus a "Videos for you" shelf ([Morphe patch notes](https://github.com/MorpheApp/morphe-patches)) | Top tabs, infinite feed | ⚠ Post links open the post and its comments | **Redirect** to Following; pagination (Cool Snail); **cover** the shelf | P1 |
| **Feed** (suggested posts) | LinkedIn · `com.linkedin.android` | ✔ minulo hides suggested posts ([Play](https://play.google.com/store/apps/details?id=app.feedminus)) | Feed | ⚠ Post links open the single post | Scroll friction | P2 |
| **Home feed** | Quora · `com.quora.android` ([Play](https://play.google.com/store/apps/details?id=com.quora.android)) | ⚠ An infinite answers feed | Feed | ⚠ Answer links open the answer, with more answers below | Time budget | P2 |
| **Home grid** | Pinterest · `com.pinterest` | ⚠ An infinite grid | Feed | ⚠ Pin links open the pin, with more pins below | Time budget | P2 |

---|---|---|---|---|---|
| **Home feed: suggested posts and reels after followed content** | Instagram · `com.instagram.android` | The Home tab, scrolling past posts from followed accounts. ✔ The India test adds a Following tab with a chronological Latest view ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)). | Bottom tab, infinite feed | **Limit:** stop after N posts or at "You're all caught up". ✔ BlockR offers "stop the home feed after the first posts" ([Play](https://play.google.com/store/apps/details?id=reel.blockr)). Or **redirect** to Following, then Latest. | P1 |
| **Explore** | Instagram | See §1.1 | Bottom tab with a grid | **Cover** the grid, keep search | P1 |
| **Home recommendations** | YouTube · `com.google.android.youtube` | ✔ The Home tab. minulo hides Home recommendations and keeps Subscriptions ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). Patches exist that change the start page ([Morphe](https://github.com/MorpheApp/morphe-patches)). | Bottom tab, infinite feed | **Redirect** to Subscriptions when the app opens, plus scroll-time friction | P1 |
| **News Feed** (suggested posts and reels) | Facebook · `com.facebook.katana` | The Home tab. ✔ minulo hides suggested posts ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). | Feed | **Limit:** scroll friction or pagination. Don't break the feed refresh. ✔ A StopScroll review complains that it did ([Play](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll)). | P1 |
| **For You** | X · `com.twitter.android` | ⚠ The For You and Following tabs at the top of Home. ✔ minulo opens X on Following ([Play](https://play.google.com/store/apps/details?id=app.feedminus)). | Top tab, infinite feed | **Redirect** to Following. Pages of N posts with a pause, which ✔ Cool Snail does on X and Reddit ([Play](https://play.google.com/store/apps/details?id=com.coolsnail.blockshortvideos)). | P1 |
| **For You** | Threads · `com.instagram.barcelona` | ✔ Users can choose their default feed, such as Following or a custom feed ([Lifehacker](https://lifehacker.com/tech/you-can-finally-change-your-default-feed-on-threads)) | Top tab, infinite feed | **Guide** the user to set Following as the default, then redirect | P1 |
| **Home, Popular and the "Videos for you" shelf** | Reddit · `com.reddit.frontpage` | ✔ The Home feed has For You, Following and Popular tabs in Reddit 2026.40 and later, plus a "Videos for you" shelf ([Morphe patch notes](https://github.com/MorpheApp/morphe-patches)) | Top tabs, infinite feed | **Redirect** to Following; pagination (Cool Snail); **cover** the shelf | P1 |
| **Feed** (suggested posts) | LinkedIn · `com.linkedin.android` | ✔ minulo hides suggested posts ([Play](https://play.google.com/store/apps/details?id=app.feedminus)) | Feed | Scroll friction | P2 |
| **Home feed** | Quora · `com.quora.android` ([Play](https://play.google.com/store/apps/details?id=com.quora.android)) | ⚠ An infinite answers feed | Feed | Time budget | P2 |
| **Home grid** | Pinterest · `com.pinterest` | ⚠ An infinite grid | Feed | Time budget | P2 |

---

## 4. News and newsletters

| Surface | App · package | How the user reaches it | Kind | From a DM or link? | Sensible block | Priority |
|---|---|---|---|---|---|---|
| **Google Discover** (in the Google app, and on the home-screen panel of some launchers) | Google app · `com.google.android.googlequicksearchbox` | ✔ Since September 2025, Discover mixes posts from X and Instagram and YouTube Shorts in with articles, and adds Follow buttons ([Google](https://blog.google/products/search/discover-updates-september-2025)). ⚠ Which launchers show Discover on their leftmost panel (Pixel Launcher and others) was not verified. | Feed | Articles open in a browser tab, ⚠ and Back returns to the feed | **Guide** first: the only sure way is to turn Discover off in the Google app's settings ([Google Search Help thread](https://support.google.com/websearch/thread/402436004)). Otherwise back out of the feed to search. | P1 |
| **Chrome New Tab feed** ("Discover" articles under the search box) | Chrome · `com.android.chrome` | ⚠ The feed label and the place to switch it off were not verified for the 2026 Chrome UI | Feed inside the New Tab page | Not applicable | **Guide** the user to hide the feed, or detect and **cover** it | P1 |
| **For you and Headlines** | Google News · `com.google.android.apps.magazines` ([Play](https://play.google.com/store/apps/details?id=com.google.android.apps.magazines)) | ⚠ Tab names not checked | Tabs, infinite feed | Article links | Time budget | P2 |
| **Personalised feed and Xpresso visual news and videos** | Dailyhunt · `com.eterno` | ✔ A personalised feed, plus "Xpresso" news and videos in a visual format ([Play](https://play.google.com/store/apps/details?id=com.eterno)) | Feed, plus a video viewer | ⚠ WhatsApp shares | Time budget. ⚠ Covering only the video section. | P2 (India: consider P1) |
| **60-word swipe cards** (My Feed) | Inshorts · `com.nis.app` | ✔ Personalised 60-word summaries, plus stories and videos ([Play](https://play.google.com/store/apps/details?id=com.nis.app)) | Full-screen card pager | ⚠ Shared links | **Limit** on cards or time per day | P2 |
| **Samsung News / Samsung Free** (leftmost home-screen panel on One UI) | ⚠ `com.samsung.android.app.spage`: not on Google Play, package unverified | ⚠ | Feed panel | Not applicable | **Guide** the user to switch the panel off | P2 ⚠ |
| **Notes, and the vertical video feed** | Substack · `com.substack.app` | ✔ The Media tab became a vertical, scrollable video feed on 31 Mar 2025 ([TechCrunch](https://techcrunch.com/2025/03/31/substack-is-rolling-out-a-tiktok-like-video-feed-in-its-app/)). ⚠ The Notes feed layout. | Tab opening a full-screen viewer, plus a Notes feed | ⚠ Post links open the post | Allow posts. **Block** the Media tab. **Limit** Notes scrolling. | P2 |
| **For you feed** | Medium · `com.medium.reader` ([Play](https://play.google.com/store/apps/details?id=com.medium.reader)) | ⚠ | Feed | ⚠ Article links open the article | Allow articles, limit the feed | P2 |
| **Glance lock-screen content** (Xiaomi, realme and others) | OEM component, ⚠ the package varies | ✔ Rotating news, videos and ads on the lock screen. Xiaomi calls it Wallpaper Carousel or Glance for Mi; realme calls it Glance for realme or Lock Screen Magazine ([Cloudspress](https://www.cloudspress.com/how-to-remove-glance-from-lock-screen-in-realme-and-xiaomi-phones/), [TechYorker](https://techyorker.com/what-glances-android-lockscreen-does-and-how-to-turn-it-off/)) | Lock-screen overlay | Not applicable | **Guide** the user to the right setting for their phone | P1 (India) |

---

## 5. Other surfaces and loopholes that matter

| Surface | Where | Evidence | Kind | From a DM or link? | Sensible handling | Priority |
|---|---|---|---|---|---|---|
| **Mobile web versions** (`m.youtube.com/shorts/…`, `instagram.com/reels/…`, `facebook.com/reel/…`, `tiktok.com`) | Chrome `com.android.chrome`, Samsung Browser `com.sec.android.app.sbrowser`, Brave `com.brave.browser`, Firefox `org.mozilla.firefox` (all ✔ on Play) | ✔ Reviews of StopScroll, ScrollGuard and NoScroll show users moving to the browser once the app is blocked ([StopScroll](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll), [ScrollGuard](https://play.google.com/store/apps/details?id=com.luderapp.scrollguard), [NoScroll](https://play.google.com/store/apps/details?id=com.newswarajya.noswipe.reelshortblocker)) | Web page, often a vertical pager | Yes: links from chats often open in the browser | Match the URL in the address bar (Focus already reads browser URLs for its adult filter), then go back or close the tab. Apply the same allow-once rule when the link came from a chat. | P1 |
| **In-app browsers and WebViews** | Links opened inside Instagram, WhatsApp, Telegram and others | ✔ DetoxDroid says links opened in another app's built-in browser escape its website rules ([DetoxDroid](https://detoxdroid.com/)) | Web page inside the host app | Yes: this is how most chat links open | Best effort only. Document the limitation. | P2 |
| **Split screen, floating windows, picture-in-picture, mini-players** | Any app | ✔ Regain and Stay Focused reviews report bypassing blocks through floating windows ([Regain](https://play.google.com/store/apps/details?id=ai.regainapp), [Stay Focused](https://play.google.com/store/apps/details?id=com.stayfocused)). ✔ Lock Me Out advertises coverage of split screen, picture-in-picture and Samsung's pop-up view ([Play](https://play.google.com/store/apps/details?id=com.teqtic.lockmeout)). ✔ Unhook pauses Shorts so they don't keep playing in a small window ([Play](https://play.google.com/store/apps/details?id=com.ddj.angie1.unhook)). | Secondary window | Not applicable | Handle every window, not just the active one. Pause media before backing out. | P1 |
| **Lite apps** | Instagram Lite `com.instagram.lite`, Facebook Lite `com.facebook.lite` (1B+ installs each) | See §1.1 and §1.3 | As in the main apps (⚠) | ⚠ As in the main apps | Same rules as the main apps | P1 |
| **Notifications that pull users back** (suggested reels, "trending" pushes) | Any app | ✔ Lock Me Out hides notifications from blocked apps, as a paid feature ([Play](https://play.google.com/store/apps/details?id=com.teqtic.lockmeout)). ⚠ The specific notification types per app. | Notification that deep-links into a feed | Deep link, like a shared link | Optionally hold back notifications from blocked surfaces during focus time. A tap from a notification should not count as "opened from a DM". | P2 |
| **Patched and alternative clients** (ReVanced or Morphe YouTube, NewPipe, LibreTube, Grayjay) | ⚠ Package names vary | See [01-competitors.md §E](01-competitors.md#e-modded-and-alternative-clients) | Whole app | ⚠ | Optional whole-app limits | P2 |

---|---|---|---|---|
| **Mobile web versions** (`m.youtube.com/shorts/…`, `instagram.com/reels/…`, `facebook.com/reel/…`, `tiktok.com`) | Chrome `com.android.chrome`, Samsung Browser `com.sec.android.app.sbrowser`, Brave `com.brave.browser`, Firefox `org.mozilla.firefox` (all ✔ on Play) | ✔ Reviews of StopScroll, ScrollGuard and NoScroll show users moving to the browser once the app is blocked ([StopScroll](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll), [ScrollGuard](https://play.google.com/store/apps/details?id=com.luderapp.scrollguard), [NoScroll](https://play.google.com/store/apps/details?id=com.newswarajya.noswipe.reelshortblocker)) | Match the URL in the address bar (Focus already reads browser URLs for its adult filter), then go back or close the tab. Apply the same allow-once rule when the link came from a chat. | P1 |
| **In-app browsers and WebViews** | Links opened inside Instagram, WhatsApp, Telegram and others | ✔ DetoxDroid says links opened in another app's built-in browser escape its website rules ([DetoxDroid](https://detoxdroid.com/)) | Best effort only. Document the limitation. | P2 |
| **Split screen, floating windows, picture-in-picture, mini-players** | Any app | ✔ Regain and Stay Focused reviews report bypassing blocks through floating windows ([Regain](https://play.google.com/store/apps/details?id=ai.regainapp), [Stay Focused](https://play.google.com/store/apps/details?id=com.stayfocused)). ✔ Lock Me Out advertises coverage of split screen, picture-in-picture and Samsung's pop-up view ([Play](https://play.google.com/store/apps/details?id=com.teqtic.lockmeout)). ✔ Unhook pauses Shorts so they don't keep playing in a small window ([Play](https://play.google.com/store/apps/details?id=com.ddj.angie1.unhook)). | Handle every window, not just the active one. Pause media before backing out. | P1 |
| **Lite apps** | Instagram Lite `com.instagram.lite`, Facebook Lite `com.facebook.lite` (1B+ installs each) | See §1.1 and §1.3 | Same rules as the main apps | P1 |
| **Notifications that pull users back** (suggested reels, "trending" pushes) | Any app | ✔ Lock Me Out hides notifications from blocked apps, as a paid feature ([Play](https://play.google.com/store/apps/details?id=com.teqtic.lockmeout)). ⚠ The specific notification types per app. | Optionally hold back notifications from blocked surfaces during focus time | P2 |
| **Patched and alternative clients** (ReVanced or Morphe YouTube, NewPipe, LibreTube, Grayjay) | ⚠ Package names vary | See [01-competitors.md §E](01-competitors.md#e-modded-and-alternative-clients) | Optional whole-app limits | P2 |

---

## 6. Implementation notes for Focus's back-out engine

1. **Back or redirect.** Back works when the short-video surface was pushed on top of another screen, as with a viewer opened from a feed, a DM or a link. Back fails when the surface is the root or the launch screen, because it exits the app. That happens with Instagram's Reels-first test in India ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)), YouTube reopening into Shorts ([Morphe](https://github.com/MorpheApp/morphe-patches)), and tab surfaces such as Spotlight, Clips and Verts. In those cases, find the safe tab node (Home, Chats, Following or Subscriptions) and click it, then check that the surface is gone.
2. **Tab changes without taps.** Instagram lets users swipe between tabs ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)), so trigger detection on window and content changes, not on click events.
3. **DM and link context.** Remember the screen and package that came before a viewer opened. If it was a chat thread, or another app such as WhatsApp, allow the first item and block when the pager advances. BlockR describes this pattern ([dev.to](https://dev.to/bellum_studio/how-android-instagram-reels-youtube-shorts-blockers-work-under-the-hood-2026-engineering--1lb9)).
4. **No first-frame hook.** Cover the player and mute before backing out. ✔ ScrollGuard reviews complain that audio keeps playing behind its overlay ([Play](https://play.google.com/store/apps/details?id=com.luderapp.scrollguard)), and one sec reviews report TikTok audio continuing behind its pause screen ([Play](https://play.google.com/store/apps/details?id=wtf.riedel.onesec)).
5. **Don't rely on labels.** Tab names change. Snapchat's "Reals" joke is one example ([Snap](https://newsroom.snap.com/still-spotlight-but-still-real)); Facebook renaming Video to Reels is another ([Engadget](https://www.engadget.com/social-media/facebook-videos-are-all-just-going-to-be-reels-now-185807805.html)). Prefer resource IDs and the structure of the pager, keep labels as a fallback, and keep all of it in a versioned rules file.
6. **Scope events.** Listen only to the packages the user enabled, plus browsers if the web rules are on. This avoids conflicts with banking apps and keyboards that competitors' reviews describe ([NoScroll](https://play.google.com/store/apps/details?id=com.newswarajya.noswipe.reelshortblocker), [StopScroll](https://play.google.com/store/apps/details?id=com.noscroll.antiscroll)).

## 7. Unverified items to check on a device

- The exact position of Instagram's Reels tab. Meta describes it as the second tab ([Meta](https://about.fb.com/news/2025/09/in-india-instagram-debuts-a-reels-first-experience-for-its-mobile-app/)); Storrito describes it in the centre ([Storrito](https://storrito.com/resources/what-instagrams-navigation-redesign-actually-changed/)). Also whether a given Indian account is in the Reels-first launch test.
- What Back does after a Reel or Short is opened from another app's link: back to the sending app, or into the target app's Home.
- Whether a Snapchat Spotlight snap shared in a chat lets the user swipe on into the feed.
- Whether Facebook's tab bar sits at the top or bottom on Android, and the Facebook Lite and Instagram Lite layouts.
- How WhatsApp's status viewer auto-advances, and every entry point into Status from a chat.
- The current Pinterest video surfaces, LinkedIn's Video tab availability in India, and X's Video tab outside the US.
- Whether Spotify's "Discover" video tab exists outside the test, and whether Flipkart, Myntra and Amazon India's miniTV have vertical feeds.
- The JioHotstar Tadka format, ShareChat's video viewer, and the Samsung News and Glance package names on One UI, MIUI/HyperOS and realme UI.
- YouTube Shorts shelves in Home, Subscriptions and Search on the current app version. Also whether a Shorts feed limit of zero removes those shelves, which is reported only by a secondary source ([Delivered Social](https://deliveredsocial.com/disable-youtube-shorts/)).
- Regional TikTok packages: `com.ss.android.ugc.trill` and `com.zhiliaoapp.musically.go`.
