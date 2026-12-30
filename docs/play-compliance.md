# Google Play compliance

What to enter in Play Console for Focus, and why. Checked against the Play policies in effect in December 2026. Keep this file in line with [PRIVACY.md](../PRIVACY.md) and the code.

## Target API level

| | Value | Play requirement |
|---|---|---|
| `targetSdk` | 37 (Android 17) | New apps and updates must target 36 or higher since 31 August 2026. 37 becomes required in August 2027. |
| `compileSdk` | 37 | |
| `minSdk` | 26 (Android 8.0) | |
| 16 KB page size | Compliant | The app has no native (`.so`) libraries. |

## Privacy policy

- **Public URL** for the Store listing and the App content › Privacy policy field: `https://github.com/AryanVBW/focus/blob/app-main/PRIVACY.md`
- **Inside the app:** Settings › Privacy & data › Privacy policy, and a "Read the privacy policy" link on the accessibility disclosure. The text works offline (the app has no internet access) and comes from `app/src/main/assets/privacy_policy.md`. `PrivacyPolicySyncTest` fails the build if it differs from `PRIVACY.md`.

## Data safety form

Focus processes data only on the device and never transmits it. Google's guidance is that on-device processing that is never sent off the device is not "collected", and nothing is "shared".

| Question | Answer |
|---|---|
| Does your app collect or share any of the required user data types? | **No** |
| Is all of the user data collected by your app encrypted in transit? | Not applicable (no data leaves the device) |
| Do you provide a way for users to request that their data is deleted? | **Yes**: Settings › Privacy & data › Delete history / Erase all data, and uninstalling |

Supporting facts:
- The merged manifest requests only `POST_NOTIFICATIONS`, `VIBRATE`, `USE_BIOMETRIC` (and `USE_FINGERPRINT`, added by androidx.biometric for older Android versions) and `QUERY_ADVANCED_PROTECTION_MODE`. There is no `INTERNET` permission.
- No third-party SDKs for analytics, ads or crash reporting are included.
- `android:allowBackup="false"` and `data_extraction_rules.xml` exclude everything from cloud backup and device transfer.

## Accessibility Service declaration

### The prominent disclosure

The disclosure is the accessibility permission screen (`AccessibilityPermissionFragment`). It:
- is shown in normal use: at the end of onboarding, and from Home, Block and Settings whenever protection is off;
- comes before the system setting and is separate from other disclosures;
- states what is read, what is done on the user's behalf, and that nothing leaves the phone;
- needs an affirmative tap, "Agree and open settings", with "Not now" as an alternative, and links to the full privacy policy;
- is shown again every time the user returns while the service is off.

`android:isAccessibilityTool` is `false`: Focus is not an accessibility tool, and Play rejects apps that claim otherwise.

### Permission Declaration Form

- **Core functionality:** blocks Reels, Shorts, Stories, Status and similar short-video surfaces, and apps the user picks, by pressing Back, Home or a safe tab when they open. It also measures continuous scrolling to offer a pause.
- **Why the Accessibility API is needed:** it is the only Android API that can tell which screen of another app is showing (for example the Shorts tab rather than the YouTube home feed) and act on it. Usage-stats APIs only report which app is open, and can't recognise or leave a single surface.
- **Purpose:** App functionality.
- **Do you collect or share personal or sensitive data using the accessibility capabilities?** No. The screen is checked on the device against fixed rules (`app/src/main/assets/guard_rules.json`). Only the app, the kind of surface and the time of each block are stored, on the device.
- **Behaviour is deterministic and rule based** ("if the Shorts player is showing, press Back"). It is not autonomous or AI-driven, which the October 2025 policy update prohibits.
- **Narrow scope:** the service asks Android only for events from the supported apps, browsers and apps the user picked (`serviceInfo.packageNames`, updated when the list changes), and only for window changes, content changes, clicks and scrolls.

### Video for the declaration (YouTube unlisted, or an MP4 on Google Drive)

Record with a release-equivalent build (the current recording is from an Android 17 emulator):
1. Open Focus for the first time and go through onboarding to the disclosure. Scroll slowly so the whole text is readable.
2. Tap "Not now" (the decline path), then show the disclosure again from the Home "Turn on" button.
3. Tap "Agree and open settings", switch Focus on in Android's Accessibility settings, and return to "Protection is on".
4. Open YouTube and tap Shorts: Focus backs out to Home and shows the block card. On a phone signed in to Instagram, add an Instagram Reel.
5. Show Settings › Privacy & data and the privacy policy.

## Store listing

Text and images are in [store/en-GB](store/en-GB). The full description documents the accessibility use, which Play requires. Keep its claims to what has been tested: today that is YouTube Shorts and short-video pages in browsers.

## Play Console answers

These forms exist only in the Play Console website. The API can't fill them.

| Page (Policy and programs › App content, unless noted) | Answer |
|---|---|
| Privacy policy | `https://github.com/AryanVBW/focus/blob/app-main/PRIVACY.md` |
| Ads | No, the app has no ads |
| App access | All functionality is available without special access (no login) |
| Content rating | Category: utility or productivity. Answer **No** to every content question |
| Target audience | 13–15, 16–17 and 18+. Don't select anyone under 13 |
| News app | No |
| Data safety | No data collected or shared (see above) |
| Government app | No |
| Financial features | None |
| Health | No health features |
| Accessibility API | Not an accessibility tool. Use the declaration text above and the video |
| Grow › Store presence › Store settings | App category: Productivity |

## Signing and uploading

- Play accepts uploads signed with its **upload key** only. That is the key from April 2025 (SHA-1 `3A:74:D3:28…`), held in the `PLAY_UPLOAD_*` repository secrets. GitHub releases are signed with a different key (`KEYSTORE_*`), so a phone can't update from one to the other without uninstalling.
- The upload key was once committed to this public repository. Ask Play for an upload key reset (**Test and release › App integrity**), then update the `PLAY_UPLOAD_*` secrets.
- Upload with `gh workflow run play-store-deploy.yml --ref app-main -f track=internal`.

## Android 17 Advanced Protection

When a user turns on Advanced Protection on Android 17, Android allows only verified accessibility tools to use the Accessibility Service. It switches Focus's service off, and it can't be switched back on while the mode is on. Focus detects this with `AdvancedProtectionManager` (the normal permission `QUERY_ADVANCED_PROTECTION_MODE`, no prompt) and shows "Blocked by Advanced Protection" on Home, Block, Settings and the permission screen. That message explains the situation, links to the security settings, and says that settings and progress keep working. Focus doesn't claim to be an accessibility tool to get around this.

## Data deletion

- **Delete history** removes block history, focus time and the streak, and keeps settings.
- **Erase all data** calls `ActivityManager.clearApplicationUserData()`, the same as Android's "Clear storage". It deletes all files, databases and preferences, revokes runtime permissions, and stops the app, which also switches the accessibility service off.
- **Automatic retention:** 30 days by default, with 7, 90 or 365 as options. Days in the current streak are kept until the streak ends.
- **One-time clean-up** after upgrading from 2.0: removes the app-usage and notification history (including notification titles and text) and the old settings that earlier versions stored and this version doesn't use.
