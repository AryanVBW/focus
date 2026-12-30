# Privacy policy

Effective 30 December 2026. This policy covers the Focus app for Android (package `com.aryanvbw.focus`), developed by AryanVBW.

## In short

- **Focus works only on your phone.** It has no account, no ads, no analytics and no tracking, and it doesn't have permission to use the internet, so it can't send anything anywhere.
- **Focus collects no personal data.** Nothing you do in Focus, and nothing it sees on your screen, is sent to the developer or to anyone else.
- **You're in control.** You choose how long history is kept, you can delete it at any time, and you can erase everything Focus has stored with one button.

## What the accessibility service sees and does

Focus uses Android's Accessibility Service API. This is how it notices Reels, Shorts, Stories, Status and similar features and takes you back out of them. You turn the service on yourself in Android's settings, after Focus explains what it does, and you can turn it off at any time.

- **What it reads.** Android tells the service what is on screen in the apps Focus supports: Instagram, YouTube, WhatsApp, WhatsApp Business, Snapchat, Facebook, TikTok, X and LinkedIn. In Reddit, Threads and Pinterest it only measures how long you scroll, for the scroll pause. It also reads the address bar of supported web browsers (Chrome, Firefox, Edge, Samsung Internet, Brave, Opera, DuckDuckGo and others), and notices when an app you chose in Settings › Apps to close opens. Focus asks Android to send it events from these apps only, so it sees nothing from any other app.
- **What it looks for.** Focus checks the screen for the few labels, screen element names, window types and web addresses that identify a distracting feature, such as the Shorts tab or a Reels player. It doesn't analyse, save or record what is on your screen. Android never shows password text to accessibility services.
- **What it does.** When it finds a feature you've chosen to block, it presses Back or Home, or taps a safe tab such as Home, on your behalf. It also measures how long you have been scrolling in a feed app, so it can offer a pause.
- **What it doesn't do.** It doesn't read your messages, contacts, photos or passwords for any purpose. It doesn't type for you, it doesn't change settings in other apps, and it doesn't use what it sees for advertising or profiling.

## What Focus stores on your phone

All of this lives in Focus's private storage, which other apps can't read:

- **Your choices:** what to block, limits, passes, the apps to close, the colour theme and other settings.
- **Block history:** for each time Focus steps in, the app, the kind of feature (for example "Shorts") and the time. Focus doesn't store any screen content with it.
- **Daily counters:** how many times Focus stepped in today, minutes used against a daily limit, and passes used.
- **Focus Mode time:** how long Focus Mode was on each day, for Progress and your streak.

## How long it is kept, and how to delete it

- **History is kept for 30 days by default.** You can change this to 7 days, 90 days or 1 year in Settings › Privacy & data › Keep history. Older history is deleted automatically. Days that belong to your current streak are kept until the streak ends.
- **Delete history** (Settings › Privacy & data) removes block history, focus time and your streak right away. Your settings stay.
- **Erase all data** (Settings › Privacy & data) deletes everything Focus has stored, revokes its notification permission and closes it. Like a fresh install, you then set it up again, including turning protection back on.
- **Uninstalling Focus** deletes everything it has stored.
- **No backups.** Focus's data is excluded from Google cloud backups and isn't copied when you move to a new phone, so it never leaves this device.

## Sharing

Focus doesn't sell, share or transfer data to anyone, because it doesn't collect any. It contains no third-party advertising, analytics or crash-reporting code.

## Permissions

- **Accessibility service** (required for blocking): described above.
- **Notifications** (optional, Android 13 and later): an alert if protection stops while Focus Mode is on. You can say no and Focus still blocks.
- **Biometric and screen lock** (only if you turn on App lock): Android checks your fingerprint, face or screen lock and only tells Focus whether it matched. Focus never receives your biometric data or your PIN.
- **Vibration:** a light tick when something is blocked. You can turn it off in Settings.
- **Advanced Protection status** (Android 17): lets Focus see whether Android's Advanced Protection is on, so it can tell you why blocking stopped. It shows no prompt, and Focus learns only "on" or "off".
- **Which apps are installed:** Focus checks whether the supported apps are installed, and lists your apps so you can pick apps to close. It doesn't send this list anywhere.

## Security

Data stays in Focus's private app storage, protected by Android's app sandbox. You can also turn on:

- **App lock**, so Focus asks for your fingerprint, face or screen lock before it opens.
- **Block screenshots**, which hides Focus from screenshots, screen recordings and the recent-apps preview.

## Children

Focus is a general-purpose tool and isn't directed at children. It doesn't collect personal information from anyone, including children.

## Changes to this policy

If this policy changes, the new version is published in the app and in the Focus repository at https://github.com/AryanVBW/focus/blob/app-main/PRIVACY.md, with a new effective date. Focus will never start collecting data without asking you first.

## Contact

For questions about privacy, email vivek.aryanvbw@gmail.com or open an issue at https://github.com/AryanVBW/focus/issues.
