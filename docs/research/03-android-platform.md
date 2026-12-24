# 03 — Android platform and Google Play constraints for Focus

*Research notes for Focus (`com.aryanvbw.focus`, minSdk 26, targetSdk 35, compileSdk 36). Compiled 2026-12-24. Scope: Android 13 (API 33) through Android 17 (API 37, including QPR2 = API 37.2), and Google Play policy as of the 29 Oct 2026 policy update. Android 18 is in beta ([Android 18 beta 1, 4 Dec 2026](https://developer.android.com/blog/posts/the-first-beta-of-android-18)) and is out of scope.*

**Evidence legend**

- **[V]** verified in a primary source: AOSP source at a release tag, developer.android.com, source.android.com, the Google Play or Android Help Center, or an official Google blog.
- **[S]** secondary source only: press, community wikis, third-party docs, Play Store listings.
- **[U]** not verified, or my inference from code. Test before relying on it. The most consequential [U] items are collected in [Appendix A](#appendix-a--unverified-items-to-confirm).

**Method notes.** The `main` branch on android.googlesource.com stopped receiving commits in March 2025 ([gitiles log](https://android.googlesource.com/platform/frameworks/base/+log/refs/heads/main?format=JSON&n=1)), so AOSP claims cite release tags (`android-13.0.0_r1`, `android-16.0.0_r1`, `android-16.0.0_r4`, `android-17.0.0_r1`). Source text is paraphrased throughout (content was rephrased for compliance with licensing restrictions). "Repo observation" marks facts about the Focus code at commit `b1f7152`; they are not research findings.

---

## Key findings

1. **Advanced Protection on Android 17 switches Focus off, and there is no legitimate way around it.** With Advanced Protection Mode (AAPM) on, Android 17 applies a global restriction that lets only system packages and declared accessibility tools run accessibility services. Focus's service is shut down and cannot be re-enabled while AAPM is on. Android 16's AAPM did not do this. Declaring `isAccessibilityTool="true"` would break Play policy and trigger a Play Protect warning. Focus should detect AAPM and fall back to app-level features ([§2.2](#22-advanced-protection-mode-aapm--exact-behaviour)).
2. **A sideloaded APK (GitHub releases) hits "restricted settings" for almost every permission Focus uses.** On Android 13–14 the accessibility toggle is blocked until the user allows restricted settings. From Android 15 the CDD extends this to device admin, display over other apps and usage access. Separately, Play Protect blocks internet-sideloaded installs that declare an accessibility service in select markets, and developer verification (live in 4 countries since 30 Sep 2026, global rollout from January 2027) requires registering the package even for non-Play builds ([§2.1](#21-restricted-settings-and-install-source-android-13-and-later), [§2.8](#28-play-protect-safety-center-reminders-and-developer-verification)).
3. **Force-stop is what turns the service off.** AOSP removes a force-stopped package's services from `enabled_accessibility_services` and writes that to settings, so the service stays off until the user re-enables it. A crash or low-memory kill only marks it crashed, and it reconnects. OEM cleaners and battery managers that force-stop apps are the main cause of "Focus stopped working" ([§4.1](#41-what-actually-stops-or-disables-an-accessibility-service-aosp)).
4. **The accessibility binding already gives Focus foreground-service-level priority while the screen is on, plus the right to start activities from the background.** The two always-on `specialUse` foreground services are not needed to keep the accessibility process alive on AOSP. They add Play review exposure and give users a one-tap "Stop" in the Android 13+ Active apps list ([§2.5](#25-foreground-service-rules)).
5. **`findAccessibilityNodeInfosByViewId` only finds real Views whose id string resolves in the target app's resources.** Compose test tags (even with `testTagsAsResourceId`), React Native `testID`s and virtual nodes need tree traversal. Views marked `accessibilityDataSensitive`, and from Android 16 any view using `filterTouchesWhenObscured`, are invisible to Focus ([§1.5](#15-cost-findaccessibilitynodeinfosbyviewid-vs-full-traversal), [§1.12](#112-how-ui-toolkits-expose-or-hide-view-ids-selector-stability)).
6. **Play allows a non-tool accessibility service** if Focus shows a separate prominent in-app disclosure with affirmative consent, completes the Play Console declaration with a video, and describes the use in the store listing. Play prohibits using accessibility to stop users disabling or uninstalling apps unless a parent/guardian (parental control) or enterprise admin authorized it. Strict mode is Focus's highest policy risk, although AppBlock ships a comparable strict mode on Play ([§3](#3-google-play-policy-for-non-disability-accessibility-apps), [§5](#5-strict-mode--anti-tamper-options-and-their-limits)).
7. **`QUERY_ALL_PACKAGES` is unlikely to be approved** for an app blocker: the permitted uses are device search, antivirus, file managers and browsers. A `<queries>` launcher-intent filter covers an app picker ([§3.4](#34-other-sensitive-permissions-and-apis-focus-uses-or-might-use)).
8. **Repo gaps found while checking APIs:** `dispatchGesture` is used without `canPerformGestures`; there is no `flagRetrieveInteractiveWindows` or `typeWindowsChanged` for split screen and PiP; nodes are recycled; `KILL_BACKGROUND_PROCESSES` has had no effect on other apps since Android 14; `SYSTEM_ALERT_WINDOW` appears unused; `POST_NOTIFICATIONS` is not declared ([§7](#7-checklist-of-concrete-recommendations-for-focus)).

---

## 1. AccessibilityService toolkit for in-app blocking

### 1.1 Event types that matter

| Event | What it gives Focus | Behaviour to know | Use it for |
|---|---|---|---|
| `TYPE_WINDOW_STATE_CHANGED` | A window, dialog, popup or pane opened; `className` is often the Activity or Dialog class | The window that most recently fired it (and has input focus) becomes the **active** window, which is what `getRootInActiveWindow()` returns ([AccessibilityWindowInfo.isActive](https://developer.android.com/reference/android/view/accessibility/AccessibilityWindowInfo#isActive())) [V] | Main, cheap trigger to re-evaluate the screen |
| `TYPE_WINDOW_CONTENT_CHANGED` | Some subtree changed; `getSource()` points at it | Highest-volume event. AOSP never coalesces it, even when `notificationTimeout` > 0 ([§1.4](#14-notificationtimeout--what-it-actually-does-aosp-17)) [V] | Detecting the Reels/Shorts UI inside single-activity apps; Focus must debounce it |
| `TYPE_VIEW_SCROLLED` | A scrollable container scrolled | Pagers and lists usually emit it per scroll step [U per target app] | Behavioural signal (user swiping a vertical video pager); timing a counter-action |
| `TYPE_WINDOWS_CHANGED` | Window added, removed, moved, focus or PiP change | Delivered only when `flagRetrieveInteractiveWindows` is set ([FLAG_RETRIEVE_INTERACTIVE_WINDOWS](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_RETRIEVE_INTERACTIVE_WINDOWS)) [V] | Split screen, PiP, bubbles, keyboard; keeping a map of windows |
| `TYPE_VIEW_CLICKED` | The user tapped a clickable view | Low volume; custom-drawn UIs may not emit it for every element [U] | Early intercept when the user taps a Reels/Shorts/Spotlight tab, before the feed renders |

Repo observation: the current config subscribes only to `typeWindowStateChanged|typeWindowContentChanged` ([accessibility_service_config.xml](../../app/src/main/res/xml/accessibility_service_config.xml)).

### 1.2 Flags

| Flag | Effect | Cost / risk | Recommendation |
|---|---|---|---|
| `flagReportViewIds` | Nodes carry `viewIdResourceName` in `package:id/name` form; off by default ([FLAG_REPORT_VIEW_IDS](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_REPORT_VIEW_IDS)) [V] | Negligible | Keep |
| `flagIncludeNotImportantViews` | Includes views marked not important for accessibility (usually layout containers) in queries and events ([FLAG_INCLUDE_NOT_IMPORTANT_VIEWS](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_INCLUDE_NOT_IMPORTANT_VIEWS)) [V]. Without it, AOSP drops events from not-important views ([AbstractAccessibilityServiceConnection](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AbstractAccessibilityServiceConnection.java)) [V] | Larger trees, more IPC, more work on the target app's UI thread | Keep (Litho and React Native containers are often "not important"), but bound traversals |
| `flagRetrieveInteractiveWindows` | Enables `getWindows()`, `TYPE_WINDOWS_CHANGED` and `AccessibilityNodeInfo.getWindow()`; needs `canRetrieveWindowContent` ([ref](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_RETRIEVE_INTERACTIVE_WINDOWS)) [V] | Small | **Add** (needed for split screen and PiP) |
| `flagRequestFilterKeyEvents` | The service sees key events before apps; needs `canRequestFilterKeyEvents` ([ref](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_REQUEST_FILTER_KEY_EVENTS)) [V] | Looks like a keylogging capability to reviewers and users; Focus has no use for it | Do not use |

Also: for apps targeting API 30+, `FLAG_REQUEST_ACCESSIBILITY_BUTTON` only works when declared in the XML, not set at runtime ([flags field](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#flags)) [V].

### 1.3 `packageNames` filtering and changing `serviceInfo` at runtime

- `eventTypes`, `flags`, `notificationTimeout` and `packageNames` can all be changed at runtime with `setServiceInfo()`. The new values apply once the system has bound the service ([setServiceInfo](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#setServiceInfo(android.accessibilityservice.AccessibilityServiceInfo)), [AccessibilityServiceInfo fields](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#packageNames)) [V]. `canRetrieveWindowContent` cannot be changed at runtime ([attribute docs](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo)) [V].
- A `null` `packageNames` means all packages [V]. When the list is non-empty, AOSP drops any event whose package is not in it, and it also drops events whose package name is `null` ([clientWantsEventLocked in AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AbstractAccessibilityServiceConnection.java)) [V]. Whether `TYPE_WINDOWS_CHANGED` events carry a package name is [U]; test window events with a filter set.
- The same AOSP filter drops events flagged `accessibilityDataSensitive` for services that are not accessibility tools [V] (see §1.12).
- **Recommendation:** leave `android:packageNames` out of the XML and set it in `onServiceConnected()` from the enabled features: the selected social apps always; browsers only when web blocking is on; Settings and the package installer only when strict mode is on. Re-apply when a feature is toggled. This cuts IPC and battery cost in every other app, and narrows what Focus can see, which supports the privacy statements in the Play declaration.

### 1.4 `notificationTimeout` — what it actually does (AOSP 17)

From `notifyAccessibilityEvent()` in [AbstractAccessibilityServiceConnection](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AbstractAccessibilityServiceConnection.java) [V]:

- With `notificationTimeout` > 0, for every event type **except** `TYPE_WINDOW_CONTENT_CHANGED`, the system keeps one pending event per type. A newer event replaces it and restarts the delay, so each type gets a trailing debounce.
- Every `TYPE_WINDOW_CONTENT_CHANGED` event is still delivered, each one delayed by the timeout.
- So the current 100 ms does not reduce content-change storms. It adds about 100 ms of latency to them and debounces scroll and state events. The official docs present the timeout as a way to avoid frequent, expensive IPC and do not mention the content-change exception ([notificationTimeout](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#notificationTimeout)) [V].
- **Recommendation:** keep 50–100 ms, and coalesce content changes in Focus itself: at most one evaluation per package every 150–300 ms, always against the latest state, never blocking `onAccessibilityEvent`. The existing 300 ms per-package throttle (per [CLAUDE.md](../../CLAUDE.md)) should evaluate the *last* event of a burst, not the first.

### 1.5 Cost: `findAccessibilityNodeInfosByViewId` vs full traversal

How the by-id search works in [AccessibilityInteractionController (AOSP 17)](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/view/AccessibilityInteractionController.java) [V]:

1. The request runs inside the target app's process, on its UI thread.
2. The target app resolves the id string with `Resources.getIdentifier()`. If the string does not resolve to a resource id, the search returns nothing.
3. It walks real Views with `findViewByPredicate`, matching `view.getId()`, `isShown()` and visibility to the requesting service.
4. All matches come back in a single reply.

What that means:

- One round trip, and cheap when the id exists. This is the best tool for View-based screens with stable resource ids.
- It finds nothing for Compose test tags, React Native `testID`s, virtual nodes exposed through an `AccessibilityNodeProvider`, or views inside a hierarchy embedded with `SurfaceView.setChildSurfacePackage` ([findAccessibilityNodeInfosByViewId](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#findAccessibilityNodeInfosByViewId(java.lang.String))) [V].
- A full traversal (`getChild()` recursion) can need many IPC round trips. API 33 added prefetching strategies (`FLAG_PREFETCH_DESCENDANTS_HYBRID`, `_BREADTH_FIRST`, `_DEPTH_FIRST`, `FLAG_PREFETCH_UNINTERRUPTIBLE`) for `getRootInActiveWindow(int)`, `getChild(int, int)`, `AccessibilityWindowInfo.getRoot(int)` and `AccessibilityEvent.getSource(int)` ([prefetch flags](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#FLAG_PREFETCH_DESCENDANTS_HYBRID)) [V], and cache control with `setCacheEnabled()`, `clearCache()` and `clearCachedSubtree()` ([AccessibilityService methods](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)) [V].
- Both approaches spend time on the target app's UI thread, so polling too often can cause jank in Instagram or YouTube [U, measure it].

**Recommended pattern:** (a) start from `event.source` where possible; (b) run cheap by-id probes on View-based screens; (c) otherwise do a bounded breadth-first walk (for example at most 300–500 nodes and depth 25) with hybrid prefetch; (d) keep a "screen signature" per window id and skip re-evaluation when it has not changed.

### 1.6 Node lifecycle ("recycling") on modern APIs

- Since API 33, object pooling is discontinued: `recycle()` does nothing and the `obtain()` factories are deprecated in favour of constructors ([AccessibilityNodeInfo.recycle](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#recycle())) [V].
- On API 26–32, `recycle()` still returns the object to a pool, so using a node after recycling it, or recycling a node still referenced elsewhere, produces wrong data [U, classic bug pattern]. Not calling `recycle()` is safe; the objects are garbage-collected [U].
- Repo observation: Focus calls `recycle()` on child and root nodes (`EnhancedBlockingManager.kt`, `FocusAccessibilityService.kt`). **Recommendation:** delete the calls, never keep nodes beyond one evaluation, and copy out the strings and bounds you need.
- Android 17 adds RAM-based app memory limits that kill outlier processes; check `ApplicationExitInfo` for `REASON_MEMORY_LIMITER` on 37.2+ ([Android 17 behavior changes](https://developer.android.com/about/versions/17/behavior-changes-all)) [V]. Holding node trees in a long-lived accessibility process is the kind of leak that trips this.

### 1.7 Acting on the screen

**Global actions** ([AccessibilityService constants](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)) [V]:

| Action | API | Notes for Focus |
|---|---|---|
| `GLOBAL_ACTION_BACK` | 16 | Main action today. If the Reels viewer is the root of the task, Back may leave the app; prefer clicking a safe tab when one exists |
| `GLOBAL_ACTION_HOME` | 16 | Strongest "leave the app" action |
| `GLOBAL_ACTION_RECENTS`, `GLOBAL_ACTION_NOTIFICATIONS` | 16 | Rarely useful |
| `GLOBAL_ACTION_QUICK_SETTINGS` | 17 | — |
| `GLOBAL_ACTION_POWER_DIALOG` | 21 | — |
| `GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN` | 24 | Works only if it appears in `getSystemActions()` [V] |
| `GLOBAL_ACTION_LOCK_SCREEN` | 28 | Can replace device-admin `lockNow()` for a "lock the phone" strategy on API 28+ (repo uses `DevicePolicyManager.lockNow()`); keyguard behaviour parity [U] |
| `GLOBAL_ACTION_TAKE_SCREENSHOT` | 28 | — |
| `GLOBAL_ACTION_KEYCODE_HEADSETHOOK`, accessibility button/chooser/shortcut, `GLOBAL_ACTION_ACCESSIBILITY_ALL_APPS`, `GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE` | 31 (checked for HEADSETHOOK, SHORTCUT and DISMISS; the others assumed) | Dismiss shade is the supported replacement for `ACTION_CLOSE_SYSTEM_DIALOGS` ([Android 12 changes](https://developer.android.com/about/versions/12/behavior-changes-all)) [V] |
| `GLOBAL_ACTION_DPAD_*` | 33 | — |
| `GLOBAL_ACTION_MENU`, `GLOBAL_ACTION_MEDIA_PLAY_PAUSE` | 36 | Play/pause *toggles*, so it could start music as easily as pause a video [U] |

**`ACTION_CLICK` on a tab.** `performAction(ACTION_CLICK)` only works on nodes that expose the action. The clickable node is often a parent of the node that carries the label or icon description, so walk up to the first ancestor with `isClickable()` or an `ACTION_CLICK` entry in `getActionList()`. Google's own docs note that many apps handle `ACTION_CLICK` poorly and suggest a tap gesture at the element as a fallback for services that are not screen readers ([dispatchGesture](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#dispatchGesture(android.accessibilityservice.GestureDescription,%20android.accessibilityservice.AccessibilityService.GestureResultCallback,%20android.os.Handler))) [V].

**`dispatchGesture` (API 24).** It requires `android:canPerformGestures="true"` in the service XML. A dispatched gesture cancels any gesture in progress, including the user's own swipe, which makes it a direct way to interrupt a fling ([dispatchGesture](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#dispatchGesture(android.accessibilityservice.GestureDescription,%20android.accessibilityservice.AccessibilityService.GestureResultCallback,%20android.os.Handler)), [GestureDescription](https://developer.android.com/reference/android/accessibilityservice/GestureDescription)) [V]. Repo observation: `EnhancedBlockingManager` and `ScrollBlockingHandler` call `dispatchGesture`, but the config does not declare `canPerformGestures`, so those code paths cannot work as intended [U for the exact failure mode].

`disableSelf()` (API 24) lets Focus turn its own service off, for example for an explicit "pause protection" flow ([disableSelf](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#disableSelf())) [V].

### 1.8 `TYPE_ACCESSIBILITY_OVERLAY` windows

- Only a connected accessibility service can create them, and no `SYSTEM_ALERT_WINDOW` grant is needed (Focus already draws them without checking the overlay permission). Windows beneath a touchable accessibility overlay stay introspectable ([WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY](https://developer.android.com/reference/android/view/WindowManager.LayoutParams#TYPE_ACCESSIBILITY_OVERLAY), [AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY](https://developer.android.com/reference/android/view/accessibility/AccessibilityWindowInfo#TYPE_ACCESSIBILITY_OVERLAY)) [V].
- **Trusted for touches.** Android 12 blocks touches that pass through untrusted overlays, but accessibility windows are listed as trusted, while `TYPE_APPLICATION_OVERLAY` windows are not ([Android 12 untrusted touch events](https://developer.android.com/about/versions/12/behavior-changes-all#untrusted-touch-events)) [V].
- **Not an "alert window" type.** AOSP's `isSystemAlertWindowType()` covers `TYPE_PHONE`, `TYPE_PRIORITY_PHONE`, `TYPE_SYSTEM_ALERT`, `TYPE_SYSTEM_ERROR`, `TYPE_SYSTEM_OVERLAY` and `TYPE_APPLICATION_OVERLAY`, not accessibility overlays ([WindowManager.java, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/view/WindowManager.java)) [V]. Sensitive system screens that hide non-system overlays therefore should not hide Focus's overlay [U per screen and OEM].
- **API 34** adds `attachAccessibilityOverlayToWindow()` and `attachAccessibilityOverlayToDisplay()` using a `SurfaceControl`. A window-attached overlay follows the window as it moves and resizes, which suits split screen and freeform ([AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#attachAccessibilityOverlayToWindow(int,%20android.view.SurfaceControl))) [V].
- A full-screen touch-blocking overlay must always offer a visible exit, or it collides with Play's rules on deceptive or abusive UI ([§3.1](#31-current-policy-text-2025-2026)).

### 1.9 `getWindows()` with multi-window, split screen, bubbles, PiP and multiple displays

- `getWindows()` returns the windows of the default display only; `getWindowsOnAllDisplays()` (API 30) covers external and virtual displays ([AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#getWindowsOnAllDisplays())) [V]. `getWindows()` returns an empty list without `flagRetrieveInteractiveWindows` [V]; the all-displays variant presumably behaves the same [U].
- Window types: `TYPE_APPLICATION`, `TYPE_INPUT_METHOD`, `TYPE_SYSTEM`, `TYPE_ACCESSIBILITY_OVERLAY` (22), `TYPE_SPLIT_SCREEN_DIVIDER` (24), `TYPE_MAGNIFICATION_OVERLAY` (33) and `TYPE_WINDOW_CONTROL` (36, desktop-style window controls); `isInPictureInPictureMode()` exists since API 26 ([AccessibilityWindowInfo](https://developer.android.com/reference/android/view/accessibility/AccessibilityWindowInfo)) [V].
- Because `getRootInActiveWindow()` returns only the active window ([isActive](https://developer.android.com/reference/android/view/accessibility/AccessibilityWindowInfo#isActive())) [V], a Reel playing in the *other* split-screen pane, in PiP or in a bubble is missed. **Recommendation:** on `TYPE_WINDOWS_CHANGED` and state changes, iterate `TYPE_APPLICATION` windows, check each root's package, and act on the window that holds the target content. Use `getDisplayId()` when several displays are present.
- Android 17 QPR2 adds a phone bubble "Move to fullscreen" shortcut and a foldable app handle for split screen and bubbles ([Android 17 QPR2](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp)) [V]. How bubbled app windows appear in `getWindows()` is [U]; put it in the test matrix.
- `GLOBAL_ACTION_BACK` acts on the focused window. In split screen it may hit the wrong app [U]; clicking a node in the target window (or HOME) is more predictable.

### 1.10 Screenshot APIs

- `takeScreenshot(displayId, …)` (API 30) and `takeScreenshotOfWindow(windowId, …)` (API 34) need `android:canTakeScreenshot`. The window variant captures content even under an accessibility overlay. Windows with `FLAG_SECURE` return `ERROR_TAKE_SCREENSHOT_SECURE_WINDOW` ([AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#takeScreenshotOfWindow(int,%20java.util.concurrent.Executor,%20android.accessibilityservice.AccessibilityService.TakeScreenshotCallback))) [V].
- AOSP enforces a minimum interval of 333 ms between screenshot requests (hidden `ACCESSIBILITY_TAKE_SCREENSHOT_REQUEST_INTERVAL_TIMES_MS`) ([AccessibilityService.java, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/accessibilityservice/AccessibilityService.java)) [V].
- Implication: on-device visual classification is a possible fallback when the node tree is useless, but it is slow, costs battery, and Play's User Data policy names apps that record the user's screen as handling personal and sensitive data that needs disclosure ([User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311)) [V]. Do not declare `canTakeScreenshot` unless Focus ships such a feature.

### 1.11 API 33–37 additions that matter

| API (Android) | Addition | Why it matters to Focus |
|---|---|---|
| 33 (13) | Node pooling removed; prefetch strategies; cache control; `getRootInActiveWindow(int)`; `FLAG_INPUT_METHOD_EDITOR`; `GLOBAL_ACTION_DPAD_*`; `TYPE_MAGNIFICATION_OVERLAY`; `android:intro` attribute ([R.attr.intro](https://developer.android.com/reference/android/R.attr#intro)) [V] | Faster, cheaper traversal |
| 34 (14) | Window- and display-attached accessibility overlays; `takeScreenshotOfWindow` [V]; `View.setAccessibilityDataSensitive` and `AccessibilityNodeInfo.setAccessibilityDataSensitive` [V for existence ([node ref](https://developer.android.com/reference/android/view/accessibility/AccessibilityNodeInfo#setAccessibilityDataSensitive(boolean))); API level from memory, U] | Better overlays; some target-app views can disappear from Focus's view |
| 36 (16) | `GLOBAL_ACTION_MENU`, `GLOBAL_ACTION_MEDIA_PLAY_PAUSE`, `TYPE_WINDOW_CONTROL` [V]; tri-state `getChecked()`, expanded state, multiple labels ([Android 16 features](https://developer.android.com/about/versions/16/features)) [V]; views using `filterTouchesWhenObscured` are treated as accessibility-data-sensitive ([Android Developers Blog, Dec 2025](https://android-developers.googleblog.com/2025/12/enhancing-android-security-stop-malware.html)) [V] | Tab-state checks should use `getChecked()`/`isSelected()`; more hidden nodes |
| 37 (17) | Text-change types for CJKV input on `TYPE_VIEW_TEXT_CHANGED` ([Android 17 target changes](https://developer.android.com/about/versions/17/behavior-changes-17)) [V]; AAPM restriction ([§2.2](#22-advanced-protection-mode-aapm--exact-behaviour)); app memory limits [V] | AAPM is the big one |

### 1.12 How UI toolkits expose or hide view IDs (selector stability)

**Classic Views.** With `flagReportViewIds`, nodes report `package:id/name`. These ids are internal and change whenever the target app is refactored. Whether Meta or Google obfuscate resource entry names in release builds is [U].

**Jetpack Compose.** By default, composables are reachable only through visible text and content descriptions. `Modifier.testTag` becomes a resource id only when the `testTagsAsResourceId` semantics property is set on an ancestor, and the exposed name is the raw tag rather than `package:id/name` ([Compose testing interoperability](https://developer.android.com/develop/ui/compose/testing/interoperability)) [V]. Production apps rarely enable it [U]. Because the by-id search resolves ids through the app's `Resources` and matches real Views only ([§1.5](#15-cost-findaccessibilitynodeinfosbyviewid-vs-full-traversal)) [V], even exposed tags need traversal and a comparison on `viewIdResourceName`.

**Litho (Meta's Android UI framework; ComponentKit is Meta's iOS counterpart).** Litho flattens view hierarchies and reduces the number of ViewGroups ([Litho README](https://github.com/meta/litho)) [V]. Accessibility comes from `Style` properties such as content description, role, heading, pane title and importance ([Litho accessibility docs](https://fblitho.com/docs/accessibility/)) [V]; that page documents no resource-id property [V]. Expect few or no resource ids in Litho-rendered surfaces, and rely on content descriptions, roles, pane titles and tree shape [U for each Meta screen].

**React Native.** `testID` maps to the Android `resource-id` through the node's `viewIdResourceName` ([react-native commit 381fb39](https://github.com/react/react-native/commit/381fb395ad9d2d48717a5d082aaedbecdd804554)) [V]; community reports date this to RN 0.64 [S]. The new renderer flattens layout-only views ([RN view flattening](https://github.com/react/react-native-website/blob/main/website/architecture/view-flattening.md)) [V], so nodes can disappear between releases. Whether Meta's RN surfaces ship `testID`s is [U].

**Hidden by design.** A view marked `accessibilityDataSensitive`, or (from Android 16) using `filterTouchesWhenObscured`, is denied to any service that has not declared `isAccessibilityTool="true"` ([Android Developers Blog, Dec 2025](https://android-developers.googleblog.com/2025/12/enhancing-android-security-stop-malware.html)) [V]. AOSP also withholds events marked data-sensitive from such services ([AbstractAccessibilityServiceConnection](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AbstractAccessibilityServiceConnection.java)) [V]. If Instagram or YouTube apply these to video surfaces, Focus loses those nodes [U].

**Practical consequences for Focus**

- Score several weak signals instead of relying on one id: resource ids where present, content descriptions and text (localized, so keep per-locale tables), class names of pagers and lists, pane or window titles, tree shape (a full-screen vertical pager plus like/comment/share controls), and scroll behaviour.
- Keep selectors as **data**, versioned per target-app version, so they can be updated without shipping code. Play's Device and Network Abuse policy bans downloading executable code from outside Play, not configuration data ([Device and Network Abuse](https://support.google.com/googleplay/android-developer/answer/16273414)) [V].
- Run a canary: UI Automator hierarchy dumps of each target app's current Play version on reference devices, diffed every week.

---

## 2. Restrictions by Android version (13 → 17)

### 2.1 Restricted settings and install source (Android 13 and later)

**Android 13–14.** At install time, if the session's package source is `PACKAGE_SOURCE_LOCAL_FILE` or `PACKAGE_SOURCE_DOWNLOADED_FILE`, the system sets the app op `ACCESS_RESTRICTED_SETTINGS` to "errored" for the app ([InstallPackageHelper, AOSP 13](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-13.0.0_r1/services/core/java/com/android/server/pm/InstallPackageHelper.java)) [V]. The package-source field was added in API 33 ([SessionParams.setPackageSource](https://developer.android.com/reference/android/content/pm/PackageInstaller.SessionParams#setPackageSource(int))) [V]. The restriction covers the accessibility toggle ([Google Help](https://support.google.com/android/answer/12623953)) [V]. Reports differ on whether notification-listener access was also restricted before Android 15: [9to5Google](https://9to5google.com/2024/09/12/android-15-sideloaded-apps-restrictions/) lists it among the Android 15 additions, while other community sources describe it as restricted since Android 13 [S/U]. Session-based app stores that do not mark installs with those sources are not affected [V by the code path].

**Android 15+.** The Android 15 CDD makes restricted settings mandatory for apps installed as `DOWNLOADED_FILE` or `LOCAL_FILE`, covering accessibility, notification listener, device admin, display over other apps, usage access, the dialer and SMS roles, and SMS permissions. Devices must enable it by default, should not offer a global off switch, and may only clear it from the app's App info page through `EnhancedConfirmationManager` ([Android 15 CDD §9.8](https://source.android.com/docs/compatibility/15/android-15-cdd)) [V]. For Focus that means accessibility, overlay, usage access and device admin, which is every special permission it asks for.

**Enhanced confirmation mode (ECM) logic in AOSP 17** ([EnhancedConfirmationService](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/tags/android-17.0.0_r1/service/java/com/android/ecm/EnhancedConfirmationService.java)) [V]:

- Allow-listed packages, allow-listed installers and preinstalled packages are always trusted.
- `LOCAL_FILE` and `DOWNLOADED_FILE` installs are always guarded.
- Other installs are guarded unless the installer is preinstalled or allow-listed. However, if the device's `enhanced-confirmation.xml` lists **no** trusted installers, all installers are treated as trusted. Which shipping devices define such a list is [U], so whether F-Droid or Obtainium installs are guarded depends on the device.
- The guarded list in AOSP 17: SMS permissions, `BIND_DEVICE_ADMIN`, accessibility, notification access, system alert window, usage stats, loader usage stats, dialer and SMS roles.
- The expanded list is applied through Settings only when two aconfig flags are on (`enhancedConfirmationModeApisEnabled` and `extendEcmToAllSettings`); otherwise Settings falls back to the legacy accessibility-only check ([RestrictedLockUtilsInternal, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/packages/SettingsLib/src/com/android/settingslib/RestrictedLockUtilsInternal.java)) [V]. Which retail builds ship with both flags on is [U]; AdGuard reports usage access being restricted on Android 15 ([AdGuard KB](https://adguard.com/kb/adguard-for-android/solving-problems/extending-restricted-settings/)) [S].

**How users unlock it** [V]:

1. The user tries to enable the setting and sees the "restricted setting" dialog. That moves the app to "guarded and acknowledged".
2. Only then does App info → ⋮ → **Allow restricted settings** appear ([AppInfoDashboardFragment, AOSP 17](https://android.googlesource.com/platform/packages/apps/Settings/+/refs/tags/android-17.0.0_r1/src/com/android/settings/applications/appinfo/AppInfoDashboardFragment.java), [ECM `clearRestriction`](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/tags/android-17.0.0_r1/service/java/com/android/ecm/EnhancedConfirmationService.java)).
3. The user confirms with the device credential and returns to the toggle ([Google Help: restricted settings](https://support.google.com/android/answer/12623953)).

**Play vs. sideload.** The Play Store is a preinstalled installer, so ECM treats its installs as trusted [V by code]. Play-installed Focus never sees these dialogs.

**In-call block (Android 16+).** ECM keeps a second list of settings that are restricted while a call with an untrusted (unknown) number is active: "install unknown apps" and accessibility ([EnhancedConfirmationService](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/tags/android-17.0.0_r1/service/java/com/android/ecm/EnhancedConfirmationService.java)) [V]; press reports place it in Android 16 ([Android Authority](https://www.androidauthority.com/android-16-phone-call-protections-3526068/)) [S]. Android 17 QPR2 also blocks enabling Developer options during such calls ([Android 17 QPR2](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp)) [V].

**What Focus should do:** read `PackageManager.getInstallSourceInfo(packageName).packageSource` (API 33+). If it is `LOCAL_FILE` or `DOWNLOADED_FILE`, show a short "Allow restricted settings" guide *before* sending the user to the accessibility page, and tell them the menu entry appears only after their first attempt.

### 2.2 Advanced Protection Mode (AAPM) — exact behaviour

**Android 16 (launch).** AAPM shipped in Android 16 as a single switch for at-risk users ([AAPM developer page](https://developer.android.com/privacy-and-security/advanced-protection-mode)) [V]. In the AOSP release tags I checked (`android-16.0.0_r1` and `android-16.0.0_r4`), `AccessibilityManagerService` contains no Advanced Protection code ([r1](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-16.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityManagerService.java), [r4](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-16.0.0_r4/services/accessibility/java/com/android/server/accessibility/AccessibilityManagerService.java)) [V]. **On Android 16, AAPM does not restrict non-tool accessibility services.** Its other effects (blocking sideloading, forced Play Protect, and so on) still apply. Whether a later Android 16 QPR enabled the restriction is [U].

**Android 17.** Google's 1 Oct 2026 announcement says that in Android 17, turning on Advanced Protection limits AccessibilityService access to verified apps categorized as accessibility tools ([Google blog](https://blog.google/security/android-advanced-protection-updates/)) [V]. The Android Help page lists "Accessibility tools: restricts accessibility services to verified accessibility tools" among AAPM protections ([Android Help](https://support.google.com/android/answer/16339980)) [V]. It first appeared in Android 17 Beta 2 ([The Hacker News, Mar 2026](https://thehackernews.com/2026/03/android-17-blocks-non-accessibility.html)) [S].

The mechanism, from [AccessibilityManagerService at `android-17.0.0_r1`](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityManagerService.java) [V]:

1. Behind the aconfig flag `android.security.Flags.extendAapmToA11yServices()`, the service registers for AAPM feature `FEATURE_ID_RESTRICT_NON_TOOL_A11Y_SERVICES` at boot.
2. When AAPM turns on, it calls `DevicePolicyManager.addUserRestrictionGlobally(ADVANCED_PROTECTION_SYSTEM_ENTITY, UserManager.DISALLOW_NON_TOOL_ACCESSIBILITY_SERVICE)`. When AAPM turns off, it clears the restriction. Either way it recomputes the permitted services.
3. With the restriction active, the permitted set contains packages that are a **system app or an accessibility tool**, **and** that contain **no** non-tool service. One non-tool service blocks its whole package.
4. An enterprise admin's own allowlist (`setPermittedAccessibilityServices`) takes precedence over the AAPM rule.
5. A code comment states that services enabled at the time AAPM turns on are shut down once AAPM is active.
6. "Accessibility tool" is purely the manifest attribute: `AccessibilityServiceInfo.isAccessibilityTool()` returns the `android:isAccessibilityTool` value, default `false` ([AccessibilityServiceInfo.java, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/accessibilityservice/AccessibilityServiceInfo.java)) [V]. The "verified" part is enforced outside the device check: Play rejects non-disability apps that set the flag, and Play Protect blocks or warns about them ([Android Developers Blog, Dec 2025](https://android-developers.googleblog.com/2025/12/enhancing-android-security-stop-malware.html), [Play Protect guidance](https://developers.google.com/android/play-protect/warning-dev-guidance)) [V].

**User-facing effects:** non-tool apps lose access when AAPM turns on, and users cannot grant access while it stays on ([The Hacker News](https://thehackernews.com/2026/03/android-17-blocks-non-accessibility.html)) [S, consistent with the code]. AAPM can be paused for 3 hours from its settings page ([Android Help](https://support.google.com/android/answer/16339980)) [V]. Whether Focus's service rebinds by itself after AAPM is turned off or paused is [U]; plan for the user to re-enable it.

**What Focus should do**

- Declare `android.permission.QUERY_ADVANCED_PROTECTION_MODE` and use `AdvancedProtectionManager.isAdvancedProtectionEnabled()` plus a registered callback on API 36+ ([AAPM developer page](https://developer.android.com/privacy-and-security/advanced-protection-mode)) [V].
- When AAPM is on: explain why in-app blocking is unavailable, and switch to the non-accessibility mode (usage-stats app limits, overlay or block screen, notification suppression; [§6](#6-alternatives-and-complements-to-accessibility)).
- Never set `isAccessibilityTool="true"`.

### 2.3 Android 17 changes relevant to accessibility, overlays and background starts

- **AAPM accessibility restriction** ([§2.2](#22-advanced-protection-mode-aapm--exact-behaviour)) [V].
- **Background activity launch hardening** for apps targeting 37: BAL protections now cover `IntentSender`; `MODE_BACKGROUND_ACTIVITY_START_ALLOWED` should be replaced with granular modes such as `MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE` ([Android 17 target changes](https://developer.android.com/about/versions/17/behavior-changes-17)) [V]; `IntentSender.sendIntent()` needs a sender opt-in ([BAL guide](https://developer.android.com/guide/components/activities/background-starts)) [V].
- **In-task hijacking protection (opt-in, target 37):** `android:allowCrossUidActivitySwitchFromBelow="false"` restricts cross-UID launches into a task ([BAL guide](https://developer.android.com/guide/components/activities/background-starts)) [V]. If a target app opts in, how Focus's block screen interacts with its task is [U]. Always start Focus screens in Focus's own task (`FLAG_ACTIVITY_NEW_TASK`).
- **App memory limits** for all apps, with `am memory-limiter` adb commands for testing ([Android 17 all-apps changes](https://developer.android.com/about/versions/17/behavior-changes-all)) [V].
- **Encrypted Client Hello** for apps targeting 37 hides the TLS server name when the network library supports it ([Android 17 target changes](https://developer.android.com/about/versions/17/behavior-changes-17)) [V]. This matters for any network-level blocking ([§6.2](#62-vpn--dns-blocking)).
- **Overlays:** I found no `SYSTEM_ALERT_WINDOW` or accessibility-overlay change in the Android 17 behaviour pages ([all apps](https://developer.android.com/about/versions/17/behavior-changes-all), [targeting 17](https://developer.android.com/about/versions/17/behavior-changes-17)) [V for absence on those pages].
- **Pause Point**, a Digital Wellbeing feature in Android 17 that adds a pause before opening apps the user marked as distracting, launched on Pixel 11 first and is expanding ([Pixel Help](https://support.google.com/pixelphone/answer/9137850), [Android Authority](https://www.androidauthority.com/android-17-pause-point-digital-wellbeing-pixel-11-exclusive-3700872/)) [V/S]. It works at app level, so it complements Focus rather than replacing it.

### 2.4 Background activity launch (BAL) rules and the accessibility exemption

- BAL has been restricted since Android 10. The exemptions include a visible window, a `PendingIntent` sent by the system (such as a notification tap), a user-granted `SYSTEM_ALERT_WINDOW`, and being bound by a service that has been granted background-start rights ([BAL guide](https://developer.android.com/guide/components/activities/background-starts)) [V].
- **Accessibility services get that binding.** AOSP binds them with `BIND_AUTO_CREATE | BIND_FOREGROUND_SERVICE_WHILE_AWAKE | BIND_ALLOW_BACKGROUND_ACTIVITY_STARTS | BIND_INCLUDE_CAPABILITIES` and calls `setAllowAppSwitches()` for the service's UID ([AccessibilityServiceConnection.bindLocked, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityServiceConnection.java)) [V]. Focus can therefore start `BlockedPageActivity` or `FocusDisruptActivity` directly from the service.
- **PendingIntents:** senders targeting 34+ and creators targeting 35+ must opt in explicitly ([BAL guide](https://developer.android.com/guide/components/activities/background-starts)) [V]. Notification taps are sent by the system and stay allowed.
- From Android 16, `StrictMode` `detectBlockedBackgroundActivityLaunch()` reports blocked launches [V]. Enable it in debug builds.

### 2.5 Foreground service rules

- **Android 14:** every foreground service must declare a type and the matching permission. `specialUse` needs `FOREGROUND_SERVICE_SPECIAL_USE` and a `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` explanation that Play reviewers read ([FGS types](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use)) [V]. Play requires a Console declaration per type with a description, the impact if the system defers or interrupts the task, and a video ([Play FGS requirements](https://support.google.com/googleplay/android-developer/answer/13392821)) [V].
- **Play FGS policy:** a foreground service must be beneficial and core, user-initiated or user-perceptible, stoppable by the user, not deferrable without harm, and run only as long as the task needs ([Permissions for Foreground Services](https://support.google.com/googleplay/android-developer/answer/16273414)) [V]. An always-on "monitoring" service is a poor fit; a user-started, timed Focus session with a visible countdown is a better one.
- **Android 15:** for apps targeting 35, the `SYSTEM_ALERT_WINDOW` exemption from background-start limits requires a *visible* overlay window; `BOOT_COMPLETED` receivers cannot start `dataSync`, `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection` or `microphone` services (`specialUse` is not on that list); `dataSync` gets a 6-hour daily limit ([Android 15 target changes](https://developer.android.com/about/versions/15/behavior-changes-15)) [V].
- **Android 16:** jobs running alongside a foreground service now count against job runtime quotas ([Android 16 all-apps changes](https://developer.android.com/about/versions/16/behavior-changes-all)) [V].
- **Android 13+ Task Manager:** any app with a running foreground service appears under "Active apps" with a **Stop** button that removes the whole app from memory and gives it no callback ([Handle user-initiated stopping](https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping)) [V]. What that does to the accessibility binding is [U]; test it.
- **Starting a foreground service from the background:** being able to start an activity from the background is itself an exemption ([FGS background-start restrictions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)) [V], so the accessibility-bound process can start one [U in practice; test].
- **Keeping alive:** the system binds accessibility services with `BIND_FOREGROUND_SERVICE_WHILE_AWAKE` ([§2.4](#24-background-activity-launch-bal-rules-and-the-accessibility-exemption)), which AOSP defines as `BIND_FOREGROUND_SERVICE` limited to when the device is awake; that flag raises the bound process to the bound-foreground-service state, outside normal power-reduction modes ([Context.java, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/content/Context.java)) [V]. A foreground service does not protect against force-stop, which is the real threat ([§4.1](#41-what-actually-stops-or-disables-an-accessibility-service-aosp)).

Repo observation: two always-running `specialUse` services (`FocusMonitorService`, `UsageAnalyticsService`) with generic "constant monitoring" subtypes. **Recommendation:** remove them, or merge them into one user-started session service with an accurate subtype; compute schedules and limits inside the accessibility service and with `UsageStatsManager` on demand.

### 2.6 `SYSTEM_ALERT_WINDOW` changes

- **Android 11:** `ACTION_MANAGE_OVERLAY_PERMISSION` always opens the top-level list and ignores the `package:` URI ([Android 11 permissions](https://developer.android.com/about/versions/11/privacy/permissions)) [V].
- **Android 12:** touches through `TYPE_APPLICATION_OVERLAY` windows are blocked unless the combined opacity is at most 0.8 (and a few other exceptions); accessibility overlays are exempt ([Android 12](https://developer.android.com/about/versions/12/behavior-changes-all#untrusted-touch-events)) [V].
- **Android 15:** the narrower foreground-service exemption ([§2.5](#25-foreground-service-rules)) [V], and overlay access becomes a restricted setting for sideloaded apps ([CDD](https://source.android.com/docs/compatibility/15/android-15-cdd)) [V].
- **Android 16–17:** no change found [V for the behaviour pages checked].
- Repo observation: Focus draws its overlays with `TYPE_ACCESSIBILITY_OVERLAY` and never calls `Settings.canDrawOverlays`, so `SYSTEM_ALERT_WINDOW` looks unused. Removing it saves a restricted-setting step for sideload users. Keep it only for an AAPM fallback mode that draws a `TYPE_APPLICATION_OVERLAY` without accessibility.

### 2.7 Private Space (Android 15+)

- Private space is a separate profile (`android.os.usertype.profile.PRIVATE`). Apps in it are separate installs; when the space is locked the profile is stopped and its apps are hidden from other apps ([AOSP private space](https://source.android.com/docs/security/features/private-space), [Android 15 features](https://developer.android.com/about/versions/15/features)) [V].
- AOSP comments say only the profile parent installs accessibility services and that profiles share the parent's accessibility state ([AccessibilityServiceConnection](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityServiceConnection.java), [AccessibilityManagerService](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityManagerService.java)) [V for the comments]. So Focus in the main space probably receives events from an Instagram copy inside an unlocked private space [U]. Usage stats and package queries are per profile, so main-space Focus probably cannot see private-space app usage [U].
- A private-space Instagram copy is an easy bypass. Put it in the test matrix and mention it in strict-mode docs.

### 2.8 Play Protect, Safety Center reminders and developer verification

- **Enhanced fraud protection.** In select markets, Play Protect automatically blocks installs from internet-sideloading sources (browsers, messaging apps, file managers) of apps that declare SMS, notification-listener or accessibility capabilities. An appeal form exists ([Play Protect developer guidance](https://developers.google.com/android/play-protect/warning-dev-guidance)) [V]. A GitHub APK of Focus falls straight into this.
- **Deceptive accessibility tool warning.** Play Protect warns when an app declares `isAccessibilityTool="true"` without assisting users with disabilities [V, same page].
- **Live threat detection.** On-device models analyse behaviour around sensitive permissions and interactions with other apps; if suspicious, Play Protect can send the app for review and warn or disable it ([Google Security Blog, I/O 2024](https://security.googleblog.com/2024/05/io-2024-whats-new-in-android-security.html), [Android Authority](https://www.androidauthority.com/google-play-protect-live-threat-detection-3443252/)) [V/S]. The heuristics are not public [U]. Practical hygiene: no hidden launcher icon, no deceptive overlays, no credential-like text capture, clear disclosure.
- **System reminders for non-tool services.** If `isAccessibilityTool` is false, the system notifies the user some time after the service is enabled ([R.attr.isAccessibilityTool](https://developer.android.com/reference/android/R.attr#isAccessibilityTool)) [V]. AOSP posts it 24 hours after enabling when Safety Center is off ([PolicyWarningUIController](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/PolicyWarningUIController.java)) [V]; otherwise Safety Center raises an issue for each enabled non-tool service ([AccessibilitySourceService](https://android.googlesource.com/platform/packages/modules/Permission/+/refs/tags/android-17.0.0_r1/PermissionController/src/com/android/permissioncontroller/privacysources/AccessibilitySourceService.kt)) [V]. Onboarding should warn users that this reminder is expected.
- **Developer verification.** Since 30 Sep 2026, apps from participating stores on certified devices in Brazil, Indonesia, Singapore and Thailand must come from verified developers. A global rollout starts in January 2027 and is planned to expand over several months to all install sources on certified devices. Limited-distribution accounts cover up to 50 devices ([Expanding developer verification, 19 Nov 2026](https://developer.android.com/blog/posts/android-developer-verification-2027), [Android Help](https://support.google.com/android/answer/17065026)) [V]. Focus must register `com.aryanvbw.focus` (including GitHub builds) with the same signing key.
- **Target SDK warning.** Play Protect warns at install when `targetSdkVersion` is more than two versions below the device's API level ([Play Protect guidance](https://developers.google.com/android/play-protect/warning-dev-guidance)) [V]. Focus's target 35 is fine through Android 17.

### 2.9 Summary by version

| Android | Changes that affect Focus |
|---|---|
| 13 (33) | Restricted settings for `LOCAL_FILE`/`DOWNLOADED_FILE` installs (accessibility; notification listener per some reports); `POST_NOTIFICATIONS` runtime permission; foreground-service Task Manager; node pooling removed; prefetch and cache APIs; Safety Center reminders for non-tool services |
| 14 (34) | Foreground-service types plus Play declaration; `killBackgroundProcesses()` only affects your own app ([Android 14](https://developer.android.com/about/versions/14/behavior-changes-all)) [V]; exact alarms denied by default for newly installed apps ([same page](https://developer.android.com/about/versions/14/behavior-changes-all)) [V]; PendingIntent sender BAL opt-in; window overlays and window screenshots for accessibility; accessibility-data-sensitive views |
| 15 (35) | CDD restricted settings extended to device admin, overlay and usage access (plus SMS, roles); ECM service; private space; PendingIntent creator BAL opt-in; narrower SAW foreground-service exemption; `BOOT_COMPLETED` foreground-service limits; live threat detection rollout |
| 16 (36) | AAPM introduced (no accessibility restriction); in-call block on enabling accessibility; `filterTouchesWhenObscured` implies data-sensitive; new global actions and window type; job quota changes |
| 17 (37) | AAPM blocks non-tool accessibility services; BAL hardening for `IntentSender`; optional in-task hijack protection; memory limits; ECH; Pause Point (Pixel first); QPR2: Developer options blocked during unknown calls |

---

## 3. Google Play policy for non-disability accessibility apps

### 3.1 Current policy text (2025-2026)

The "Permissions and APIs that Access Sensitive Information" policy, Accessibility API section ([policy page](https://support.google.com/googleplay/android-developer/answer/9888170)) [V], says, in summary:

- The Accessibility API must not be used to change user settings without permission, or to stop users disabling or uninstalling any app or service, **unless** a parent or guardian authorized it through a parental-control app, or an administrator through enterprise management software.
- It must not be used to work around Android's built-in security controls, privacy controls or notifications, or to change or exploit the UI in a deceptive way.
- It cannot be requested for remote call-audio recording, or for apps that autonomously initiate, plan and execute actions or decisions. The latter was clarified in the [30 Oct 2025 announcement](https://support.google.com/googleplay/android-developer/answer/16550159); deterministic "if X then Y" rule-based automation remains allowed ([AccessibilityService API help](https://support.google.com/googleplay/android-developer/answer/10964491)) [V].
- Accessibility use must be documented in the Google Play listing.
- Apps should use narrower APIs where they can.

The [29 Oct 2026 announcement](https://support.google.com/googleplay/android-developer/answer/18100766) only clarified the summary text on `isAccessibilityTool` and disclosure; enforcement standards did not change [V].

**Who may declare `isAccessibilityTool`.** Only services whose primary purpose is supporting people with disabilities: screen readers, switch-based input, voice-based input, Braille access, and tools for cognitive or multiple disabilities. Antivirus, automation tools, assistants, monitoring apps, cleaners, password managers and launchers are explicitly excluded ([AccessibilityService API help](https://support.google.com/googleplay/android-developer/answer/10964491)) [V]. Focus is not eligible.

**Prominent disclosure for non-tools** ([same help page](https://support.google.com/googleplay/android-developer/answer/10964491); [User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311)) [V]. The disclosure must:

- be inside the app, not only in the listing or on a website;
- appear in the normal flow, not behind menus or settings;
- describe the data accessed through the API;
- explain how it is used or shared;
- require an affirmative action (tap to accept, tick a box), and never treat back, home or tapping away as consent, nor use auto-dismissing messages;
- not live only in the privacy policy or terms;
- be a **separate** disclosure, not bundled with other data disclosures;
- immediately precede the request to enable the permission.

The `android:description` attribute does not substitute for it.

**Play Console declaration for non-tools** ([AccessibilityService API help](https://support.google.com/googleplay/android-developer/answer/10964491)) [V]:

- why the API is needed (for Focus: "App functionality");
- whether personal or sensitive data is collected or shared through it, and which types;
- a video link that shows opening the app, the path to the disclosure and consent screen (scrolling slowly through all text), the consent path including enabling the service, the decline path and how the disclosure is re-triggered, and a core feature that uses the API, with captions or voice-over if the use is not obvious.

Re-submit whenever the use changes; undeclared or deceptive use can lead to suspension or account termination [V].

### 3.2 Typical rejection reasons

These are derived from the requirements above, except where marked:

1. No in-app disclosure, or the disclosure appears only after the user is sent to Settings, or only in the listing or privacy policy. This "missing prominent disclosure" rejection is common in developer forums ([XDA thread](https://forum.xda-developers.com/t/how-to-address-issue-found-missing-prominent-disclosure-when-publish-app-to-playstore.4554619/post-88159771)) [S].
2. The disclosure is bundled with other permissions (usage access, notifications) on one screen.
3. No real decline option, or declining traps the user or exits the app.
4. The video omits the decline path, does not show the full disclosure text, or does not show the feature in use.
5. The store listing does not mention the Accessibility API.
6. The declared data categories contradict the Data safety form or the app's behaviour.
7. Prohibited uses: blocking uninstall or disabling, changing settings, interfering with system UI without user authorization (strict mode, [§5](#5-strict-mode--anti-tamper-options-and-their-limits)).
8. Setting `isAccessibilityTool="true"`.

### 3.3 Approved digital-wellbeing apps that block in-app content

These listings were live on Play when checked [S: presence on Play does not prove a policy-safe design]:

- [Block Buzz (`com.block.buzz`)](https://play.google.com/store/apps/details?id=com.block.buzz): blocks Instagram Reels, YouTube Shorts and Snapchat Spotlight; the listing explains the accessibility use, states the app is not a disability tool, and mentions an in-app disclosure.
- [MindfulScroll (`com.focus.mindfulscroll`)](https://play.google.com/store/apps/details?id=com.focus.mindfulscroll): tracks and limits Reels/Shorts/TikTok sessions; the listing has separate "Accessibility Service" and "Foreground Service" disclosures.
- [AppBlock (`cz.mobilesoft.appblock`)](https://play.google.com/store/apps/details?id=cz.mobilesoft.appblock): large app and site blocker with in-app Reels/Shorts blocking ([AppBlock site](https://appblock.app/phone-addiction-app/)) and a Strict Mode that can stop uninstalling AppBlock, block device Settings, block Recents and block split screen, with unlock methods such as PIN, timer, cooldown or approval by another person ([AppBlock strict mode help](https://appblock.app/how-to-use-strict-mode-2/)).
- Others: [ScrollBlock](https://play.google.com/store/apps/details?id=com.video.blocker.scrollblock), [Cool Snail](https://play.google.com/store/apps/details?id=com.coolsnail.blockshortvideos), [Blockify](https://play.google.com/store/apps/details?id=com.itechnotion.blockify).

### 3.4 Other sensitive permissions and APIs Focus uses or might use

| Item | Policy position | Focus recommendation |
|---|---|---|
| `QUERY_ALL_PACKAGES` | Allowed only when the core purpose needs broad visibility; permitted uses are device search, antivirus, file managers and browsers; a declaration form is required; rejected when narrower visibility works ([Play policy](https://support.google.com/googleplay/android-developer/answer/10158779)) [V] | **Remove.** Declare `<queries>` with a `MAIN/LAUNCHER` intent filter for the app picker, plus `<package>` entries for target apps and OEM power-manager packages ([package visibility](https://developer.android.com/training/package-visibility)) |
| `PACKAGE_USAGE_STATS` | No dedicated Play declaration found [U]. Installed-app inventory and app activity count as personal and sensitive data under the User Data policy ([User Data](https://support.google.com/googleplay/android-developer/answer/10144311)) [V] | Separate disclosure; declare in Data safety only if data leaves the device ("collected" means transmitted off device, with exceptions such as ephemeral processing ([Data safety help](https://support.google.com/googleplay/answer/11416267))) [V] |
| Device admin | No dedicated Play device-admin policy found [U]. Platform: password, camera and keyguard policies throw for apps targeting 29+; force-lock and wipe-data remain ([deprecation notice](https://developers.google.com/android/work/device-admin-deprecation)) [V] | Drop unless strict mode needs it; use `GLOBAL_ACTION_LOCK_SCREEN` for locking |
| `VpnService` | Only for apps whose core function is VPN, or listed exceptions (parental control, enterprise management, app usage tracking, device security including firewalls, network tools, browsers, carrier apps); declaration plus video; listing must document it; traffic to the tunnel endpoint must be encrypted ([VpnService policy](https://support.google.com/googleplay/android-developer/answer/12564964)) [V] | Avoid unless Focus ships web blocking; a local-only DNS filter's fit with "app usage tracking" or "firewall" is [U] |
| `specialUse` foreground service | Console declaration with description, defer/interrupt impact and video ([FGS requirements](https://support.google.com/googleplay/android-developer/answer/13392821)) [V]; FGS policy criteria ([§2.5](#25-foreground-service-rules)) | At most one, user-started, time-boxed |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Play prohibits requesting a direct exemption unless the core function is adversely affected; Google's acceptable-use table has no digital-wellbeing row ([Doze docs](https://developer.android.com/training/monitoring-device-state/doze-standby#exemption-cases)) [V] | Use `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (opens the list) only on OEMs that need it |
| `isMonitoringTool` | Required for apps that monitor *another* person (child or employee monitoring) ([Play help](https://support.google.com/googleplay/android-developer/answer/12955211)) [V] | Not applicable to self-control; do not declare |

### 3.5 Concrete Play requirements for Focus

1. Keep `isAccessibilityTool` false (explicitly `android:isAccessibilityTool="false"`).
2. Add a dedicated accessibility disclosure screen in onboarding, shown before opening Accessibility settings, with "Agree" and "No thanks" ([§7.5](#75-disclosure-screen-requirements)).
3. Complete the Accessibility API declaration ("App functionality"; collected or shared data: none, if detection stays on device) and record the video: consent path, decline path, re-trigger, and a Reel being closed.
4. Describe the accessibility use in the full listing description, in a section like the examples in §3.3.
5. Remove `QUERY_ALL_PACKAGES`, or file a declaration knowing it will probably be rejected.
6. Declare each foreground-service type in the Console, or remove the services.
7. Data safety: "no data collected" holds only if usage, URLs and detection results never leave the device (including crash SDKs).
8. Strict mode: user-initiated, time-boxed, with a documented escape hatch, and nothing that blocks uninstall without the user's prior explicit opt-in ([§5.5](#55-what-play-allows)).
9. Privacy policy link in the listing and inside the app ([User Data policy](https://support.google.com/googleplay/android-developer/answer/10144311)) [V].

---

## 4. Keeping the service alive

### 4.1 What actually stops or disables an accessibility service (AOSP)

| Event | Effect | Recovery | Source |
|---|---|---|---|
| **Force-stop** (Settings "Force stop", OEM cleaners and battery managers, `am force-stop`) | Package's services removed from the enabled set, and `ENABLED_ACCESSIBILITY_SERVICES` rewritten; shortcut targets removed | Stays **off** until the user re-enables it | [`onPackagesForceStoppedLocked`](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityManagerService.java) [V] |
| Crash, ANR kill, low-memory kill | Marked crashed; binding kept (`BIND_AUTO_CREATE`); crashed flag cleared on reconnect | Automatic | [`binderDied` / `initializeService`](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityServiceConnection.java) [V] |
| App update | Rebinds after update | Automatic | [`onPackageUpdateFinished`](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/services/accessibility/java/com/android/server/accessibility/AccessibilityManagerService.java) [V] |
| Reboot | Enabled services rebind after the user unlocks | Automatic | [U: standard behaviour; direct-boot timing not checked] |
| AAPM on (Android 17) | Shut down and blocked | Only after AAPM off | [§2.2](#22-advanced-protection-mode-aapm--exact-behaviour) [V] |
| Admin allowlist (MDM) | Non-permitted services blocked | Admin | [V, same file] |
| Task Manager "Stop" (if a foreground service is running) | Whole app removed from memory | [U for the accessibility binding] | [docs](https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping) [V] |
| App hibernation | A service bound by the OS counts as app usage, so an enabled service should prevent hibernation | — | [App hibernation](https://developer.android.com/topic/performance/app-hibernation) [V] |
| User reacts to the non-tool reminder | User turns it off | — | [§2.8](#28-play-protect-safety-center-reminders-and-developer-verification) [V] |

### 4.2 OEM battery managers

All rows are [S], from [dontkillmyapp.com](https://dontkillmyapp.com) (community-maintained, partly dated) and the [AutoStarter library](https://github.com/judemanutd/AutoStarter/blob/master/autostarter/src/main/java/com/judemanutd/autostarter/AutoStartPermissionHelper.kt). Component names change between ROM versions and may not be exported. Always resolve them with `queryIntentActivities`, catch `SecurityException`, and fall back to App info.

| OEM | Reported behaviour | User settings to change | Deep-link candidates |
|---|---|---|---|
| **Xiaomi / Redmi / POCO (MIUI, HyperOS)** | Among the most aggressive; no public APIs ([dontkillmyapp/xiaomi](https://dontkillmyapp.com/xiaomi)) | Autostart (MIUI 14: App info → App permissions → Background autostart); battery saver → "No restrictions"; lock the app in Recents; consider disabling "MIUI optimizations". HyperOS paths assumed similar [U] | `com.miui.securitycenter/com.miui.permcenter.autostart.AutoStartManagementActivity`; state check via [MIUI-autostart](https://github.com/XomaDev/MIUI-autostart) |
| **Samsung (One UI)** | "Put unused apps to sleep", sleeping and deep-sleeping lists, adaptive battery; settings may be reverted after updates. Samsung stated that from One UI 6.0, foreground services of apps targeting Android 14 work as intended if they follow Android's FGS policy ([dontkillmyapp/samsung](https://dontkillmyapp.com/samsung)) | Battery → Unrestricted; add to "Never sleeping apps"; turn off "Put unused apps to sleep" | `com.samsung.android.lool/com.samsung.android.sm.ui.battery.BatteryActivity` (+2 variants) |
| **Huawei / Honor (EMUI)** | PowerGenie (EMUI 9+) kills apps outside its allowlist; older builds force-stopped apps holding long wake locks ([dontkillmyapp/huawei](https://dontkillmyapp.com/huawei)) | App launch → "Manage manually", all toggles on; ignore battery optimisation; Startup manager | `com.huawei.systemmanager/.startupmgr.ui.StartupNormalAppListActivity`, fallback `.optimize.process.ProtectActivity` (Honor: `ProtectActivity`) |
| **OnePlus (OxygenOS)** | Battery optimisation randomly reverts; "Advanced/Deep optimization"; swiping from Recents may kill ([dontkillmyapp/oneplus](https://dontkillmyapp.com/oneplus)) | Don't optimize; lock in Recents; disable deep optimisation; App auto-launch | `com.oneplus.security/.chainlaunch.view.ChainLaunchAppListActivity` or action `com.android.settings.action.BACKGROUND_OPTIMIZE` |
| **Oppo (ColorOS)** | On one documented model, background services including accessibility services were killed at every screen-off and needed re-enabling ([dontkillmyapp/oppo](https://dontkillmyapp.com/oppo)) | App info → Allow auto start-up; power saver per app; lock in Recents | `com.coloros.safecenter/.permission.startup.StartupAppListActivity`, `com.coloros.safecenter/.startupapp.StartupAppListActivity`, `com.oppo.safe/.permission.startup.StartupAppListActivity` |
| **Realme (realme UI)** | Battery → App battery management: allow auto-launch, foreground and background activity; "App quick freeze" ([dontkillmyapp/realme](https://dontkillmyapp.com/realme)) | Those toggles | Same as Oppo [U] |
| **Vivo / iQOO (Funtouch, OriginOS)** | Needs Autostart; "High background power consumption" list ([dontkillmyapp/vivo](https://dontkillmyapp.com/vivo)) | Autostart on; allow high background consumption; lock in Recents | `com.iqoo.secure/.ui.phoneoptimize.AddWhiteListActivity`, `com.vivo.permissionmanager/.activity.BgStartUpManagerActivity`, `com.iqoo.secure/.ui.phoneoptimize.BgStartUpManager` |

### 4.3 Practices that work, including what competing blockers do

1. **Detect "off" quickly and say so.** Check `AccessibilityManager.getEnabledAccessibilityServiceList()` or the secure setting whenever the app opens. Run a periodic WorkManager check that posts a "Focus protection is off — tap to turn on" notification. Log `ApplicationExitInfo` reasons to diagnose OEM kills ([Task Manager docs](https://developer.android.com/develop/background-work/services/fgs/handle-user-stopping)) [V].
2. **Show OEM-specific guidance only where needed**, keyed on `Build.MANUFACTURER` and the ROM, with the deep links above and screenshots. dontkillmyapp offers per-OEM pages and an embeddable badge that apps can link to [S]; whether specific competitors use them is [U].
3. **Battery optimisation:** offer `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` (opens the list) rather than the direct-request intent ([§3.4](#34-other-sensitive-permissions-and-apis-focus-uses-or-might-use)) [V].
4. **Stay light.** OEM "abnormal power" detectors and Android 17 memory limits target outliers. Keep CPU per event low, avoid wake locks, and avoid always-on foreground services.
5. **Hibernation:** an enabled service counts as usage, but consider `IntentCompat.createManageUnusedAppRestrictionsIntent` for devices where the service was off for a long time ([App hibernation](https://developer.android.com/topic/performance/app-hibernation)) [V].
6. **Power-user re-enable (sideload builds only):** with `WRITE_SECURE_SETTINGS` granted over adb ([§6.4](#64-grayscale-and-other-secure-settings-via-adb-write_secure_settings)), Focus could re-add itself to `enabled_accessibility_services` after a force-stop. This bypasses the system consent UI. Treat it as a Play policy risk ("work around platform security controls") and do not ship it on Play [V policy text; U enforcement].

---

## 5. Strict mode / anti-tamper options and their limits

### 5.1 Device admin

- **What still works for a plain device admin:** force-lock and wipe-data. Camera, keyguard-feature and password policies throw `SecurityException` for apps targeting API 29+, and reset-password stopped working in Android 11. The ability to prevent removal of the admin was taken away in Android 7.0 ([Device admin deprecation](https://developers.google.com/android/work/device-admin-deprecation)) [V].
- **Uninstall friction:** an active admin must be deactivated before the app can be uninstalled, and `DeviceAdminReceiver.onDisableRequested()` can show a warning text during deactivation [S, community; exact current Settings flow U].
- **Costs:** for sideloaded installs on Android 15+, device admin is a restricted setting ([CDD](https://source.android.com/docs/compatibility/15/android-15-cdd)) [V]; one more scary system dialog; little benefit now that `GLOBAL_ACTION_LOCK_SCREEN` exists (API 28+).
- **Verdict:** keep device admin only as an opt-in strict-mode component (uninstall friction), not for locking. Repo observation: `device_admin.xml` declares only `force-lock`, used by `lockNow()`.

### 5.2 Blocking the Accessibility settings page or the uninstall dialog through accessibility

- **Technique:** while strict mode is active, add the Settings package, the package installer and the Play Store to `packageNames` ([§1.3](#13-packagenames-filtering-and-changing-serviceinfo-at-runtime)). Recognise Focus's accessibility detail page, its App info page, the device-admin page and the uninstall dialog by window title, text and content description. Respond with BACK or HOME, or with a `TYPE_ACCESSIBILITY_OVERLAY` that explains the lock and offers the escape hatch. Package and activity names vary by OEM and Android version, and all text is localized [U].
- **Limits a determined user can always use:**
  - Safe mode turns off downloaded apps, so the user can uninstall from there ([Android Help: safe mode](https://support.google.com/android/answer/7665064)) [V].
  - adb (`pm uninstall`, `am force-stop`).
  - Any force-stop path permanently disables the service ([§4.1](#41-what-actually-stops-or-disables-an-accessibility-service-aosp)).
  - AAPM on Android 17.
  - The Android 13+ Active apps "Stop" if Focus runs a foreground service.
  - A second Instagram copy in a private space or work profile [U].
- **Policy:** prohibited unless a parent or guardian authorized it through a parental-control app ([§3.1](#31-current-policy-text-2025-2026)) [V].

### 5.3 Device Owner

- **Powers:** suspend packages (blocked apps cannot start activities, and their notifications are hidden), block uninstall, user restrictions, accessibility-service allowlists, lock task ([`setPackagesSuspended`](https://developer.android.com/reference/android/app/admin/DevicePolicyManager#setPackagesSuspended(android.content.ComponentName,%20java.lang.String[],%20boolean))) [V]. Device owners are also exempt from hibernation ([App hibernation](https://developer.android.com/topic/performance/app-hibernation)) [V].
- **Practicality:** provisioning with `adb shell dpm set-device-owner …` requires a device with no accounts, which in practice means right after a factory reset ([AOSP test setup](https://source.android.com/docs/devices/admin/testing-setup)) [V]. Android Enterprise provisioning methods only accept approved DPCs ([Play Protect guidance](https://developers.google.com/android/play-protect/warning-dev-guidance)) [V].
- **Verdict:** not a consumer feature. At most, a documented "kiosk-grade" path for power users on a spare device.

### 5.4 Digital Wellbeing, Family Link and Pause Point

- **Digital Wellbeing** offers app timers, focus mode and bedtime ([Android Help](https://support.google.com/android/answer/9346420)) [V], plus Pause Point on Android 17 ([§2.3](#23-android-17-changes-relevant-to-accessibility-overlays-and-background-starts)). I found no public API for third-party apps [U]. The platform's app-usage-limit primitive, `UsageStatsManager.registerAppUsageObserver`, is a `@SystemApi` that requires `OBSERVE_APP_USAGE` or profile-owner status ([UsageStatsManager.java, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/app/usage/UsageStatsManager.java)) [V].
- **Family Link** lets a parent block apps and set per-app daily time limits on supervised devices ([block apps](https://support.google.com/families/answer/9010408), [app time limits](https://support.google.com/families/answer/15957417)) [V]. Users over 13 can stop supervision, with parental approval needed under 18 ([Families Help](https://support.google.com/families/answer/9055704)) [V]. For minors it is the policy-blessed "strict mode". Focus could point families to it instead of building anti-uninstall features.

### 5.5 What Play allows

- **Allowed:** in-app friction (wait timers, typing challenges), commitment features inside Focus (locking Focus's own rules for a set time), and blocking target content the user selected.
- **Prohibited by the text:** using accessibility to stop users disabling or uninstalling apps or services, or to change settings, unless authorized by a parent or guardian or by an enterprise admin ([policy](https://support.google.com/googleplay/android-developer/answer/9888170)) [V].
- **Observed practice:** AppBlock on Play offers user-enabled Strict Mode options to disable uninstalling and block device Settings, with unlock methods ([AppBlock help](https://appblock.app/how-to-use-strict-mode-2/)) [S]. This suggests reviewers accept a self-imposed, user-configured lock with an unlock path, but the policy text does not say so, and enforcement can change [U].

### 5.6 Recommended strict-mode design for Focus

1. Off by default, behind its own explanation and consent screen, separate from the accessibility disclosure.
2. Time-boxed (for example at most 24 hours per activation) or cooldown-based unlock ("request unlock, wait 15 minutes"), plus an emergency path.
3. Lock Focus's own rules first. Make blocking the Settings page and the uninstall dialog separate opt-ins with clear warnings.
4. Never interfere with emergency calls, other apps' accessibility services, safe mode or system update screens.
5. Offer a Play build without Settings or uninstall blocking, and a GitHub build with them, if review pushes back [U on whether separate builds are needed].

---

## 6. Alternatives and complements to accessibility

### 6.1 `UsageStatsManager` / `UsageEvents`

- `ACTIVITY_RESUMED`, `ACTIVITY_PAUSED` and `ACTIVITY_STOPPED` (API 29) carry package and class names; screen and keyguard events also exist ([UsageEvents.Event](https://developer.android.com/reference/android/app/usage/UsageEvents.Event)) [V].
- Needs the user-granted usage-access special permission, which is a restricted setting for sideloaded installs on Android 15+ ([CDD](https://source.android.com/docs/compatibility/15/android-15-cdd)) [V].
- **Good for:** app-level time limits, schedules, statistics, and the AAPM fallback.
- **Not good for:** telling Reels apart from the rest of Instagram. Most target apps are single-activity, so the class name rarely changes inside the app [U]. Events are queried after the fact, so near-real-time use means polling [U].
- **AAPM fallback design:** poll usage events while the screen is on (cheap), and when a blocked app is in front show a `TYPE_APPLICATION_OVERLAY` or launch the block activity. Background activity starts are allowed for apps holding `SYSTEM_ALERT_WINDOW` ([BAL guide](https://developer.android.com/guide/components/activities/background-starts)) [V]. This is the standard approach for blockers that avoid accessibility ([dev.to write-up](https://dev.to/rexa/how-to-block-apps-on-android-without-an-accessibilityservice-5gog)) [S].

### 6.2 VPN / DNS blocking

- A local `VpnService` or DNS filter can block domains for a whole app or for web browsing. It cannot separate Reels from the rest of Instagram: feed, Reels and messages use the same app and CDN hosts over TLS, so only hostnames, not screens, are visible to a filter [U, no packet capture done].
- From Android 17, apps targeting 37 use Encrypted Client Hello when their network library supports it, which hides even the hostname in the TLS handshake ([Android 17 target changes](https://developer.android.com/about/versions/17/behavior-changes-17)) [V].
- Only one VPN can be active, so Focus would conflict with the user's own VPN [U]. Play requires the VpnService declaration and limits eligible categories ([§3.4](#34-other-sensitive-permissions-and-apis-focus-uses-or-might-use)) [V].
- **Verdict:** only for an optional website-blocking module, never for Reels.

### 6.3 `NotificationListenerService`

- Useful complement: suppress or snooze Instagram and YouTube notifications during Focus sessions, which reduces triggers to open the apps. Google's Play Protect guidance lists "apps that aggregate notifications to help users focus" as an allowed example ([Play Protect guidance](https://developers.google.com/android/play-protect/warning-dev-guidance)) [V].
- Limits: cannot see in-app screens; it is a restricted setting for sideloaded installs ([CDD](https://source.android.com/docs/compatibility/15/android-15-cdd)) [V]; and it is one of the high-risk capabilities behind Play Protect's sideload install block [V].

### 6.4 Grayscale and other secure settings via adb (`WRITE_SECURE_SETTINGS`)

- `WRITE_SECURE_SETTINGS` has protection level `signature|privileged|development|role|installer` ([core AndroidManifest.xml, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/res/AndroidManifest.xml)) [V]. The `development` flag means a user can grant it with `adb shell pm grant com.aryanvbw.focus android.permission.WRITE_SECURE_SETTINGS` [U: standard behaviour of development permissions].
- Grayscale: `settings put secure accessibility_display_daltonizer_enabled 1` and `accessibility_display_daltonizer 0` (monochromacy) ([adb gist](https://gist.github.com/mrk-han/67a98616e43f86f8482c5ee6dd3faabe)) [S]. Focus could switch the screen to grayscale while a target app is in front, a well-known friction technique.
- The same permission can write `enabled_accessibility_services` ([§4.3](#43-practices-that-work-including-what-competing-blockers-do)); keep that off Play.
- From Android 17 QPR2, Developer options cannot be enabled during calls with unknown numbers ([QPR2](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp)) [V], which only matters for social-engineering scenarios.

### 6.5 Shizuku-based approaches

- Shizuku runs a helper process started with adb (wireless debugging) or root. Apps call system APIs through it over binder with shell or root privileges ([Shizuku introduction](https://shizuku.rikka.app/introduction/)) [V].
- With shell privileges, apps use `pm suspend` (whole-app suspension; that Digital Wellbeing's "app paused" state uses the same mechanism is [U]), `am force-stop`, `cmd appops` and `settings put` ([sharemove](https://github.com/thejaustin/sharemove), [ForceStop](https://github.com/abhishek-0203/ForceStop)) [S].
- Limits: non-root setups usually need re-pairing after reboot [U]; it is app-level only, so it does not detect Reels; Play acceptance for Shizuku-dependent features is [U].
- **Verdict:** a "power mode" for GitHub builds; suspending a whole app during a schedule is a strong complement to accessibility blocking.

### 6.6 Public Digital Wellbeing APIs

None found [U]. The usage-limit observers are `@SystemApi` ([§5.4](#54-digital-wellbeing-family-link-and-pause-point)) [V], and package suspension through `DevicePolicyManager` needs device or profile owner ([§5.3](#53-device-owner)) [V].

### 6.7 Comparison

| Approach | Separates Reels from feed? | Works with AAPM on (17)? | Restricted for sideloads? | Play friction |
|---|---|---|---|---|
| Accessibility (current) | Yes | **No** | Yes (13+) | Disclosure, declaration, video |
| UsageStats + overlay/activity | No (app-level) | Yes [U, not in the AAPM list] | Yes (15+) | Low |
| Notification listener | No | Yes [U] | Yes | Low–medium |
| VPN/DNS | No | Yes [U] | — | High (declaration) |
| Grayscale via adb | No | Yes [U] | — | Low, but adb step |
| Shizuku | No (app-level) | Yes [U] | — | Uncertain |
| Device owner | No (app-level) | Yes [U] | — | Not for consumers |

---

## 7. Checklist of concrete recommendations for Focus

### 7.1 `accessibility_service_config.xml`

```xml
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:description="@string/accessibility_service_description"
    android:summary="@string/accessibility_service_summary"
    android:accessibilityEventTypes="typeWindowStateChanged|typeWindowContentChanged|typeViewScrolled|typeViewClicked|typeWindowsChanged"
    android:accessibilityFlags="flagReportViewIds|flagIncludeNotImportantViews|flagRetrieveInteractiveWindows"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:notificationTimeout="100"
    android:canRetrieveWindowContent="true"
    android:canPerformGestures="true"
    android:isAccessibilityTool="false"
    android:settingsActivity="com.aryanvbw.focus.ui.SplashActivity" />
```

- No `android:packageNames` in XML; set it at runtime per enabled feature ([§1.3](#13-packagenames-filtering-and-changing-serviceinfo-at-runtime)).
- `canPerformGestures` only if counter-scroll and tap fallbacks stay; otherwise delete the gesture code.
- No `canRequestFilterKeyEvents`, `canTakeScreenshot`, `flagRequestFilterKeyEvents` or `flagRequestAccessibilityButton`.
- `settingsActivity` should point to an exported activity (SplashActivity is the exported launcher) so the gear icon in Accessibility settings opens Focus [U whether a non-exported target fails on OEM Settings].
- Keep `description` short and factual; it does not replace the in-app disclosure ([§3.1](#31-current-policy-text-2025-2026)).

### 7.2 Manifest changes

- **Remove** `<uses-permission android:name="android.permission.BIND_ACCESSIBILITY_SERVICE"/>`. It is a signature permission that only the system holds; the service's `android:permission` attribute is what protects it ([core manifest](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/res/AndroidManifest.xml)) [V].
- **Remove** `KILL_BACKGROUND_PROCESSES` (no effect on other apps since Android 14) [V], and delete the `killBackgroundProcesses()` strategy in `BlockingActionHandler`.
- **Remove** `QUERY_ALL_PACKAGES`. Add:

  ```xml
  <queries>
      <intent>
          <action android:name="android.intent.action.MAIN" />
          <category android:name="android.intent.category.LAUNCHER" />
      </intent>
      <package android:name="com.instagram.android" />
      <package android:name="com.google.android.youtube" />
      <package android:name="com.facebook.katana" />
      <package android:name="com.snapchat.android" />
      <package android:name="com.whatsapp" />
      <!-- OEM power-manager apps used for deep links (§4.2) -->
      <package android:name="com.miui.securitycenter" />
      <package android:name="com.samsung.android.lool" />
      <package android:name="com.huawei.systemmanager" />
      <package android:name="com.coloros.safecenter" />
      <package android:name="com.oppo.safe" />
      <package android:name="com.iqoo.secure" />
      <package android:name="com.vivo.permissionmanager" />
      <package android:name="com.oneplus.security" />
  </queries>
  ```

  Switch `getInstalledApplications()` in `BlockedAppsFragment`, `AppLimitsActivity` and `AddLimitDialogFragment` to `queryIntentActivities(MAIN/LAUNCHER)`.
- **Remove** `SYSTEM_ALERT_WINDOW` unless the AAPM fallback ([§6.1](#61-usagestatsmanager--usageevents)) is built.
- **Add** `android.permission.POST_NOTIFICATIONS`. `NotificationHelper` already checks it, but without the manifest entry Focus cannot request it on Android 13+, so notifications stay off on new installs ([notification permission](https://developer.android.com/develop/ui/views/notifications/notification-permission)) [V]. Re-enable the disabled `NotificationPermission` lint check.
- **Add** `android.permission.QUERY_ADVANCED_PROTECTION_MODE` ([§2.2](#22-advanced-protection-mode-aapm--exact-behaviour)).
- **Foreground services:** delete both `specialUse` services, or keep one session service with a precise `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` (for example "User-started Focus session timer; shows remaining time; user can stop it from the notification") ([§2.5](#25-foreground-service-rules)).
- **Device admin receiver:** keep only if strict-mode uninstall friction ships; replace `lockNow()` with `GLOBAL_ACTION_LOCK_SCREEN` on API 28+.
- No `RECEIVE_BOOT_COMPLETED` is needed for the accessibility service itself; add it only if alarms must be re-armed.
- Do not add `WRITE_SECURE_SETTINGS` to the Play build.

### 7.3 Service and runtime code

- Call `setServiceInfo()` in `onServiceConnected()` with the runtime `packageNames`, and re-apply it when features change.
- Coalesce `TYPE_WINDOW_CONTENT_CHANGED` per package and evaluate the latest event ([§1.4](#14-notificationtimeout--what-it-actually-does-aosp-17)).
- Use by-id probes for View screens and bounded traversal with `FLAG_PREFETCH_DESCENDANTS_HYBRID` otherwise ([§1.5](#15-cost-findaccessibilitynodeinfosbyviewid-vs-full-traversal)). Remove `recycle()` calls ([§1.6](#16-node-lifecycle-recycling-on-modern-apis)).
- Evaluate all `TYPE_APPLICATION` windows, not only the active one ([§1.9](#19-getwindows-with-multi-window-split-screen-bubbles-pip-and-multiple-displays)).
- Choose actions in this order: click a safe tab → BACK → HOME; tap gesture as a click fallback; LOCK_SCREEN only for hard limits.
- Load selectors from versioned JSON rules, and keep a selector-health metric (detections per app version) on device.
- Detect AAPM, install source, accessibility-enabled state and OEM; drive onboarding and the "protection off" notification from these signals.
- Start Focus activities with `FLAG_ACTIVITY_NEW_TASK` from the service. For PendingIntents, add explicit BAL opt-ins before moving `targetSdk` to 36 or 37 ([§2.4](#24-background-activity-launch-bal-rules-and-the-accessibility-exemption)).

### 7.4 Permission and onboarding flow

1. **Welcome** screen with the value proposition; no permission request.
2. **Accessibility disclosure** ([§7.5](#75-disclosure-screen-requirements)), with "Agree & continue" and "Not now".
3. **Pre-flight checks:**
   - AAPM on (API 36+) → explain and offer fallback mode.
   - Install source `LOCAL_FILE`/`DOWNLOADED_FILE` → show the "Allow restricted settings" mini-guide (tap the toggle once, then App info → ⋮).
   - Phone call active (Android 16+) → ask the user to retry after the call.
4. **Open Accessibility settings** with `Settings.ACTION_ACCESSIBILITY_SETTINGS`. The direct detail action `android.settings.ACCESSIBILITY_DETAILS_SETTINGS` is a hidden `@SystemApi`, so use it only behind a resolve check with fallback ([Settings.java, AOSP 17](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-17.0.0_r1/core/java/android/provider/Settings.java)) [V]. Poll for enablement on return (already implemented).
5. **Usage access** (only if limits or statistics are enabled), with its own short disclosure.
6. **Notifications** (`POST_NOTIFICATIONS`), explained as "tell you when protection is off".
7. **OEM step**, only on affected OEMs ([§4.2](#42-oem-battery-managers)), with a "done" self-check where possible (for example the MIUI autostart state).
8. **Expectation setting:** "Android will remind you in about a day that Focus can see your screen; that's normal" ([§2.8](#28-play-protect-safety-center-reminders-and-developer-verification)).
9. **Strict mode**: never in first-run onboarding; separate opt-in later.

### 7.5 Disclosure screen requirements

Checklist, from [§3.1](#31-current-policy-text-2025-2026):

- [ ] Own screen, shown in the normal onboarding flow and again from the "enable protection" entry point; not hidden in Settings.
- [ ] Shown **before** the app opens Accessibility settings.
- [ ] Names the API ("Accessibility Service") and what is read: the on-screen content and structure of the apps the user chose (for example Instagram, YouTube, Facebook, Snapchat, WhatsApp), which app is in front, and web addresses in browsers if web blocking is on.
- [ ] Says how it is used: detecting short-video screens and closing them (back, tab switch, block screen), on the device.
- [ ] Says what is not done: no keystrokes, messages or passwords collected, nothing sent off the device (only if true, including crash SDKs).
- [ ] Says what Focus does on the user's behalf (Back, Home, taps), since these are actions in other apps.
- [ ] Two clear buttons; declining keeps the app usable in a reduced mode and can be revisited; no countdown or auto-advance.
- [ ] Not combined with the usage-access or notification explanations.
- [ ] Matches the Play declaration, the Data safety form and the listing text.

Sample copy (own wording; adapt): *"Focus uses Android's Accessibility Service to see what's on screen in the apps you pick, such as Instagram and YouTube, so it can recognise Reels and Shorts and take you back out of them. It also uses it to press Back or switch tabs for you. Everything is processed on your phone. Focus doesn't read your messages or passwords, and nothing you see is sent anywhere."* — [Agree & continue] [Not now]

### 7.6 Play Console and listing

- Accessibility declaration and video ([§3.1](#31-current-policy-text-2025-2026)); foreground-service declaration if any service remains; `QUERY_ALL_PACKAGES` removed; Data safety consistent; privacy policy.
- Listing: an "Accessibility Service use" paragraph and a "not affiliated with Meta/Google" line, as competitors do ([§3.3](#33-approved-digital-wellbeing-apps-that-block-in-app-content)).
- Register the package and signing key for developer verification, covering GitHub builds too ([§2.8](#28-play-protect-safety-center-reminders-and-developer-verification)).
- Consider a Play Protect appeal pre-emptively for the GitHub APK if users in fraud-protection markets report blocked installs ([appeal form](https://support.google.com/googleplay/android-developer/contact/protectappeals)).

### 7.7 Test matrix (Android 13–17)

Devices: Pixel (AOSP-like reference) on 13, 14, 15, 16, 17 and 17 QPR2, plus at least Samsung One UI (15/16), Xiaomi HyperOS, OnePlus/Oppo ColorOS and Vivo. Emulator images for 13–17.

| # | Scenario | Versions | Expected / verify |
|---|---|---|---|
| 1 | Play install (internal track), first run | 13–17 | Disclosure before Settings; enable works without a restricted dialog; record the declaration video here |
| 2 | Sideload APK via browser or Files | 13–14 | Accessibility toggle restricted; "Allow restricted settings" appears only after the first attempt; Focus's guide matches |
| 3 | Sideload APK via browser or Files | 15–17 | Accessibility, usage access, device admin and overlay all restricted (if declared); guide covers each |
| 4 | Install through F-Droid / Obtainium | 15–17 (Pixel, Samsung) | Is the installer trusted by ECM on that device? ([§2.1](#21-restricted-settings-and-install-source-android-13-and-later)) |
| 5 | Enable during a call with an unknown number | 16–17 | Blocked; Focus detects it and advises retrying |
| 6 | AAPM on before install; turned on after enabling; paused for 3 h | 16 (expect working), 17 (expect blocked) | AdvancedProtectionManager detection; messaging; fallback mode; state after AAPM off |
| 7 | Force-stop from Settings and from the OEM cleaner | All | Service off; Focus notices on next open or periodic check; re-enable guide |
| 8 | Active apps "Stop" (only if a foreground service exists) | 13–17 | Does the accessibility binding survive? |
| 9 | Reboot; app update from Play and from APK | All | Service rebinds; rules and schedules restored |
| 10 | Split screen (target app in either pane), PiP, bubble, freeform/desktop on tablets, external display | 13–17 | Detection in non-active windows; action hits the right window |
| 11 | Instagram in private space; Instagram in work profile | 15–17 / all | Are events received? Do usage stats see it? |
| 12 | Current Play versions of Instagram, YouTube, Facebook, Snapchat, WhatsApp, re-run on every target-app update | All | Selector health; UI Automator dump diff; false positives on feed, DMs, Stories |
| 13 | Locales (en, hi, es, ar for RTL), large font, dark mode | All | Text and content-description selectors still match |
| 14 | Performance: 30 min of scrolling Reels | All | Event-to-action latency, Focus CPU, target-app jank (frame metrics) |
| 15 | Memory limiter (`am memory-limiter manual <pid> <MB>`) | 17 | Clean recovery; `ApplicationExitInfo` reason logged ([Android 17](https://developer.android.com/about/versions/17/behavior-changes-all)) |
| 16 | Doze (`adb shell dumpsys deviceidle force-idle`), standby buckets, battery saver | All | Schedules and limits still enforced after wake ([Doze testing](https://developer.android.com/training/monitoring-device-state/doze-standby)) |
| 17 | 24-hour OEM soak with screen on/off cycles | Samsung, Xiaomi, Oppo/OnePlus, Vivo | Service still enabled; how many force-stops |
| 18 | Strict mode escape hatches: safe mode, adb uninstall, timer expiry | All | User can always recover |
| 19 | Non-tool reminder after ~24 h (with and without Safety Center) | 13–17 | Onboarding copy matches what users see |
| 20 | `targetSdk` bump build (36, then 37) | 16–17 | BAL and IntentSender opt-ins, in-task hijack protection interaction, predictive back with `GLOBAL_ACTION_BACK` |

---

## Appendix A — Unverified items to confirm

1. Whether `TYPE_WINDOWS_CHANGED` events carry a package name (so they survive a `packageNames` filter).
2. Exact behaviour of `dispatchGesture` when `canPerformGestures` is missing (current repo config).
3. Whether Instagram, YouTube, Facebook, Snapchat or WhatsApp mark video surfaces `accessibilityDataSensitive` or use `filterTouchesWhenObscured`, and whether they obfuscate resource names or ship RN `testID`s or Compose test tags.
4. Which retail builds enable the ECM flags `enhancedConfirmationModeApisEnabled` and `extendEcmToAllSettings`, and which devices define trusted installers in `enhanced-confirmation.xml` (affects F-Droid and Obtainium installs).
5. Exactly which settings Android 13–14 restrict on each OEM (accessibility only, or also notification listener).
6. Whether any Android 16 QPR shipped the AAPM accessibility restriction; whether Focus rebinds automatically when AAPM is turned off or paused.
7. Effect of the Android 13+ Active apps "Stop" button on an enabled accessibility service.
8. Accessibility events from apps in private space or a work profile reaching the main-space service; usage-stats visibility across profiles.
9. How bubbles, freeform/desktop windows and connected displays appear in `getWindows()` on Android 16–17.
10. Whether the accessibility `settingsActivity` must be exported on OEM Settings apps.
11. Whether writing `enabled_accessibility_services` with `WRITE_SECURE_SETTINGS` rebinds the service immediately on 15–17, and how Play would treat it.
12. Play's treatment of `PACKAGE_USAGE_STATS` (no dedicated declaration found), device admin (no dedicated policy found) and local-only DNS VPNs.
13. Whether Play review accepts a self-imposed strict mode that blocks Settings or uninstall (AppBlock precedent only).
14. OEM deep-link component names on current ROMs (HyperOS, One UI 7/8, ColorOS 15/16, OriginOS); dontkillmyapp entries are partly dated.
15. Live threat detection heuristics (not public).
16. That Instagram feed and Reels share hosts (no packet capture done) and how ECH adoption in those apps affects hostname visibility.
17. API levels for `setAccessibilityDataSensitive` (stated as 34 from memory).
18. Whether Instagram, YouTube and the other target apps are single-activity (limits the `UsageEvents` class-name signal), and which window `GLOBAL_ACTION_BACK` acts on in split screen.
19. Keyguard behaviour of `GLOBAL_ACTION_LOCK_SCREEN` compared with `DevicePolicyManager.lockNow()`.
20. Whether AAPM on Android 17 also affects usage access, overlays, notification listeners or adb (the fallback paths in §6).
