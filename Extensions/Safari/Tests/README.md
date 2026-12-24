# Focus web blockers

The same scripts run in two places:

- **Safari** – the `FocusSafari` web extension (Manifest V3). Safari injects the
  scripts and CSS listed in `Resources/manifest.json` on youtube.com,
  instagram.com, facebook.com, tiktok.com and snapchat.com.
- **Focus Browser** – the app's own WKWebView (`App/Views/Browser`). The app
  injects the same files into an isolated content world, so pages cannot see
  or change them.

## Files

| File | Role |
|---|---|
| `Resources/content/rules.js` | Pure URL rules per site (`FocusRules`). No DOM access, tested in Node. |
| `Resources/content/focus-core.js` | Core (`FocusBlocker`): config, SPA navigation tracking, block overlay, reporting. |
| `Resources/content/sites.js` | Site modules: host matching plus small DOM sweeps for what CSS can't express. |
| `Resources/content/youtube.css`, `social.css` | What gets hidden. Every rule is gated by `html[data-focus-<site>]`. |
| `Resources/background.js` | Message hub between content scripts, the popup and the native handler. |
| `Resources/popup/` | The extension's popup: Focus Mode state and today's counts. |
| `../SafariWebExtensionHandler.swift` | Native side: reads settings from the App Group, records blocks. |

## How a page is handled

1. At `document_start` the core sets `data-focus-<site>` on `<html>` (fail-closed:
   on in Safari until the real config arrives), so the CSS hides Shorts and Reels
   before they paint.
2. The URL is checked on load, on `popstate`, on the sites' own navigation events
   (`yt-navigate-*` on www.youtube.com, `state-navigate*` on m.youtube.com) and
   by a 400 ms poll, because single-page apps change the URL with `pushState`,
   which isolated scripts cannot observe. The poll pauses while the page is hidden.
3. A rule either redirects (YouTube `/shorts/ID` → `/watch?v=ID` on the same
   host, profile Reels tabs → the profile) or blocks with a full-page overlay
   ("Go back" / "Home") that also pauses any playing video.
4. Blocks are reported as `{type: "blocked", site, kind}`, throttled to once per
   3 seconds per site and kind. URLs and page content are never sent.

## Contracts with the app

Config (`WebBlockingConfig` in `Packages/FocusKit/Sources/FocusCore/Logic/WebBlocking.swift`):

```json
{"version":1,"sites":{"youtube":true,"instagram":true,"facebook":true,"tiktok":true,"snapchat":true},"redirectShorts":true,"focusActive":false}
```

The app resolves "only during Focus Mode" itself, so the scripts only read
`sites.<id>`. In the Focus Browser the app sets `window.__FOCUS_CONFIG__` before
the scripts run.

Native messages (Safari only, via `browser.runtime.sendNativeMessage`):

| Request | Response |
|---|---|
| `{type: "getConfig"}` | `{ok: true, config}` |
| `{type: "blocked", site, kind}` | `{ok: true}`; `kind` is `shorts`, `reels`, `spotlight` or `feed` |
| `{type: "getStats"}` | `{ok: true, blockedToday, webBlockedToday, focusActive, sessionEndsAt}` (`sessionEndsAt` in ms or null) |

In the Focus Browser, reports go to the `focus` WKScriptMessageHandler instead.

## Updating selectors

YouTube, Instagram and Facebook change their markup often. When something slips
through:

1. Find a stable hook in the element: a tag name (`ytm-reel-shelf-renderer`), an
   `href` (`/shorts/`, `/reels/`), a role or an ARIA label. Avoid generated class
   names.
2. Add one rule per selector in `youtube.css` or `social.css`, prefixed with the
   site attribute. One selector per rule keeps an unsupported selector from
   disabling its neighbours; `bundle.test.mjs` enforces this.
3. If CSS can't express it (localized text, a nav slot that leaves a gap), add a
   few lines to the site's `sweep` in `sites.js`.
4. New URL patterns go in `rules.js`, with a test in `rules.test.mjs`.

## Running the tests

```sh
node --test Extensions/Safari/Tests/
```

Node 18 or newer, no dependencies. `rules.test.mjs` covers every URL rule;
`bundle.test.mjs` checks the manifest references, the locale keys and the CSS
gating.

What the tests cannot cover: whether today's selectors still match the live
sites. Check that by hand in Safari on an iPhone (m.youtube.com) and an iPad
(www.youtube.com) after site redesigns.

## Where the selectors came from

Selectors and URL patterns were cross-checked against maintained lists (late
2025 to Nov 2026) and a live check of YouTube's mobile and desktop bundles on
2 Dec 2026. No code was copied from them; only the facts (element names, URL
shapes) were used.

- gijsdev, Hide YouTube Shorts uBlock list (MIT): https://github.com/gijsdev/ublock-hide-yt-shorts
- yazanzaid00, Hide YouTube Shorts for AdGuard (MIT): https://github.com/yazanzaid00/adguard-hide-yt-shorts
- ShortStop extension (MIT): https://github.com/YameenMunir/ShortStop
- Slowth Safari extension rules (GPL-3.0, used only as a cross-check of selector facts): https://github.com/skar404/slowth
- Notes on Instagram's mobile bottom bar and web blocking limits: https://minulo.hashnode.dev/three-ways-to-build-a-reels-blocker-on-ios-content-blocker-safari-extension-or-wkwebview
