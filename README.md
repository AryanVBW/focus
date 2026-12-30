# Focus

<p align="center">
  <img src="focus.png" width="120" height="120" alt="Focus Logo"/>
</p>

<h3 align="center">Your time is only yours</h3>

<p align="center">Reclaim your attention by blocking digital distractions</p>

<p align="center">
  <a href="https://github.com/AryanVBW/focus/actions/workflows/auto-release.yml">
    <img src="https://github.com/AryanVBW/focus/actions/workflows/auto-release.yml/badge.svg" alt="Auto Release"/>
  </a>
  <a href="https://github.com/AryanVBW/focus/actions/workflows/play-store-deploy.yml">
    <img src="https://github.com/AryanVBW/focus/actions/workflows/play-store-deploy.yml/badge.svg" alt="Play Store Deploy"/>
  </a>
  <a href="https://github.com/AryanVBW/focus/releases">
    <img src="https://img.shields.io/github/v/release/AryanVBW/focus" alt="Latest Release"/>
  </a>
</p>

---

## 🎯 What is Focus?

Focus is a powerful Android application designed to help you regain control of your digital life. In an era of constant notifications and addictive content designed to capture your attention, Focus works as your digital gatekeeper, allowing you to be intentional with your time and attention.

## 🔍 The Problem

Modern social media apps are engineered to be addictive. Short-form video content like Instagram Reels, Snapchat Stories, and YouTube Shorts are particularly designed to keep you scrolling through an endless stream of dopamine-triggering content. Studies show this can lead to:

- Reduced productivity and focus
- Increased anxiety and FOMO (Fear of Missing Out)
- Sleep disruption and reduced quality of rest
- Decreased real-world social interactions

## 💡 Our Solution

Focus uses Android's Accessibility Service to notice the moment a distracting surface opens and back you out of it, while the rest of the app keeps working. Everything runs on your phone.

### ⚙️ Everyday blocking

Keep the useful parts of your apps and lose the feeds:

- Use Instagram, but get backed out of Reels and Stories (optionally: still watch the reel a friend sends you)
- Use YouTube, but Shorts are blocked, in the app and on youtube.com in your browser
- Use WhatsApp, but Status and Channels are blocked
- Use Snapchat, but Spotlight and Stories/Discover are blocked
- Use Facebook, but Reels and Stories are blocked (beta)
- Short-video websites in 13 browsers, and an optional adult-content filter
- On the **Block** tab each surface can be blocked, given a daily time limit, or allowed; Instagram Reels and Stories can also be allowed only when a friend sends them
- A few short passes a day, and a breathing pause after a long scrolling session

How it works: [docs/research](docs/research/README.md).

### 🚫 Focus Mode

When you need to concentrate, tap the Focus logo on Home. The mark locks on and beats with waves and lightning while Focus Mode is on; tap it again to turn it off.

- Every Reel, Short, Story and Status is blocked, whatever the Block tab says, and passes are off
- The apps you picked in Settings → Apps to close are closed as soon as they open
- The time it is on builds your focus stats and streak

## ✨ Key Features

- **Backs out, doesn't lock you out**: Focus taps a safe tab, presses Back or goes Home, and checks again after each step
- **Rules as data**: every supported surface is described in [`guard_rules.json`](app/src/main/assets/guard_rules.json), so a broken selector after an app update is a small JSON fix
- **Progress**: what was blocked and your focus time over the last 7 days, by kind and by app, plus your streak
- **Block card**: a short card says what was blocked, with a pass button when passes are allowed
- **Four themes**: Sage (default, muted green), K-pop (violet), Sand (warm tan) and Crimson (matte deep red), chosen in Settings › Appearance ([why these colours](docs/design/colour.md)). The app icon follows the theme. The Inter typeface, and an animated logo that is the Focus Mode switch and breathes with you during a scroll pause

## 📱 How It Works

Focus reads the screen of the apps it supports, and the address bar of browsers, through the Accessibility Service, without root:

1. **Recognise**: match the screen against the rules for that app (view ids, labels, window classes or URLs)
2. **Decide**: block, allow, or count toward a limit, depending on your choices, Focus Mode and passes
3. **Leave**: tap a safe tab, press Back or Home, and re-check; if the surface keeps coming back, leave the app instead of fighting it

## 🔐 Privacy & Permissions

- **On-device only**: Focus has no account, no ads, no analytics and no internet permission
- **No personal data**: it does not read messages or passwords; it stores only what was blocked (app, kind and time) and your focus minutes
- **Your controls** (Settings › Privacy & data):
  - **App lock**: your fingerprint, face or screen lock to open Focus
  - **Block screenshots**: hides Focus from screenshots, recordings and recent apps
  - **Keep history**: 7, 30, 90 days or 1 year; older history is deleted automatically
  - **Delete history** and **Erase all data**: delete history or everything at once
- **No backups**: Focus data is excluded from cloud backup and device transfer
- **Privacy policy**: [PRIVACY.md](PRIVACY.md), also in the app under Settings › Privacy & data

### Permissions

- **Accessibility Service** (required): to recognise distractions and press Back, Home or a tab for you. Focus asks Android only for events from the apps it acts on.
- **Notifications** (optional, Android 13+): an alert if protection stops while Focus Mode is on
- **Biometric / screen lock** (only with App lock): Android checks it and only tells Focus whether it matched
- **Vibrate**: for the light tick when something is blocked
- **Advanced Protection status** (Android 17): no prompt; lets Focus explain when Android's Advanced Protection switches non-accessibility-tool services off

## 💾 Installation & Setup

### For Users

1. **Download**: Get the APK from the [Releases](https://github.com/AryanVBW/focus/releases) page
2. **Install**: Open the APK and follow installation prompts
3. **Initial Setup**:
   - Turn on the Focus accessibility service (the app walks you through it)
   - Choose what to block on the **Block** tab
   - Optionally pick apps to close during Focus Mode in **Settings**
4. **Focus**: tap the logo on Home whenever you need deep work

### For Developers

Focus uses automated CI/CD workflows for building and deploying:

- **GitHub Releases**: Automatic APK builds on every push to `app-main` branch
- **Google Play Console**: Automated deployment to internal/alpha/beta/production tracks

See [Deployment Documentation](.github/DEPLOYMENT_QUICK_REFERENCE.md) for details.

## 💻 Technical Details

- **Targets Android 17** (API 37), runs on Android 8.0 and later
- **Kotlin**, Views with ViewBinding, Material 3 (dark theme), Navigation component; AGP 9 with built-in Kotlin, KSP for Room
- **Release builds** are shrunk and obfuscated with R8
- **Accessibility guard** (`guard/`): a rule engine over the accessibility tree, unit-tested with real UI dumps
- **State**: small SharedPreferences stores for blocking choices and Focus Mode, Room for the block history
- **Coroutines** for background work; no background services
- Architecture notes for contributors: [CLAUDE.md](CLAUDE.md); Play Console answers: [docs/play-compliance.md](docs/play-compliance.md)

## 👏 Acknowledgments

- The Focus mark is a target with scope ticks and a bullseye, drawn in the chosen theme's colour. In the app it is animated: it locks on when Focus Mode starts, and while it is on a lightning bolt beats in the middle with waves and lightning around it. Settings › Appearance › Moving logo stops the movement.
- The [Inter](https://github.com/rsms/inter) typeface by The Inter Project Authors, used under the SIL Open Font License 1.1 ([licence](app/src/main/assets/licenses/Inter-OFL.txt))
- Thanks to all the users who provided feedback and helped improve the app

## 📝 Future Roadmap

- **Health checks**: a "Test now" button per app
- **Remote rule updates**: signed rule files, so selectors can be fixed without an app update
- **Block schedules**: Focus Mode on a timetable
- **Custom websites**: your own list of domains to block in browsers
- **More surfaces**: Instagram Explore, ShareChat, Moj and more

## 🎁 Contributing

Focus is an ongoing project, and we welcome contributions! If you'd like to contribute:

1. Fork the repository
2. Create a feature branch
3. Submit a pull request with your changes

## 👋 Conclusion

Focus is more than just an app - it's a tool to help you reclaim your most valuable resource: your attention. In a world designed to distract, Focus helps you stay intentional about how you spend your time and mental energy.

By blocking the most addictive aspects of social media and providing awareness about your digital habits, Focus aims to create a healthier relationship with technology.

Download Focus today and take the first step toward a more intentional digital life!
