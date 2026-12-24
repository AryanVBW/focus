"use strict";
/*
 * Focus web blocker core. Runs in two places:
 *   - "extension": a Safari Web Extension content script (config from background.js)
 *   - "app": the Focus Browser WKWebView inside the iOS app (config injected as
 *     window.__FOCUS_CONFIG__ before this file runs; reports go to the "focus"
 *     message handler)
 *
 * Site modules call FocusBlocker.register({ id, hostMatches, route, sweep }).
 * Hiding is done by the site CSS files, whose rules only apply while
 * <html data-focus-<site>> is set. Toggling that attribute turns a site on or off
 * instantly, and Safari injects extension CSS as a user stylesheet that page
 * Content-Security-Policy cannot block.
 */
(function () {
  if (globalThis.FocusBlocker) return;

  const DEFAULT_CONFIG = Object.freeze({
    version: 1,
    sites: Object.freeze({ youtube: true, instagram: true, facebook: true, tiktok: true, snapchat: true }),
    redirectShorts: true,
    focusActive: false,
  });

  const POLL_MS = 400;
  const SWEEP_DELAY_MS = 150;
  const REPORT_THROTTLE_MS = 3000;
  const NAV_EVENTS = ["popstate", "hashchange", "pageshow", "yt-navigate-start", "yt-navigate-finish", "state-navigatestart", "state-navigateend"];

  const env = detectEnvironment();
  let config = normalize(env === "app" ? globalThis.__FOCUS_CONFIG__ : DEFAULT_CONFIG);
  let site = null;
  let lastUrl = "";
  let lastAllowedUrl = null;
  let overlay = null;
  let sweepTimer = 0;
  const lastReports = new Map();

  function detectEnvironment() {
    try {
      if (window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.focus) return "app";
    } catch (error) {}
    try {
      if (typeof browser !== "undefined" && browser.runtime && browser.runtime.id) return "extension";
    } catch (error) {}
    return "none";
  }

  function normalize(value) {
    const input = value && typeof value === "object" ? value : {};
    const sites = Object.assign({}, DEFAULT_CONFIG.sites);
    if (input.sites && typeof input.sites === "object") {
      for (const key of Object.keys(sites)) {
        if (typeof input.sites[key] === "boolean") sites[key] = input.sites[key];
      }
    }
    return {
      version: 1,
      sites,
      redirectShorts: input.redirectShorts !== false,
      focusActive: input.focusActive === true,
    };
  }

  function siteEnabled() {
    return Boolean(site && config.sites[site.id]);
  }

  // --- Lifecycle --------------------------------------------------------------

  function register(module) {
    try {
      if (site || !module || typeof module.hostMatches !== "function") return;
      if (!module.hostMatches(location.hostname)) return;
      site = module;
      start();
    } catch (error) {}
  }

  function start() {
    applyAttribute();
    check(true);
    for (const name of NAV_EVENTS) {
      window.addEventListener(name, onNavigation, true);
      document.addEventListener(name, onNavigation, true);
    }
    // SPA navigations use pushState, which content scripts cannot observe from
    // their isolated world, so poll the URL. Paused while the page is hidden.
    setInterval(function () {
      if (!document.hidden && location.href !== lastUrl) check(false);
    }, POLL_MS);
    observeDom();
    document.addEventListener("visibilitychange", function () {
      if (document.hidden) return;
      if (env === "extension") requestConfig();
      check(true);
    });
    if (env === "extension") requestConfig();
  }

  function onNavigation() {
    check(false);
  }

  function applyAttribute() {
    const root = document.documentElement;
    if (!root || !site) return;
    root.toggleAttribute("data-focus-" + site.id, siteEnabled());
  }

  function setConfig(next) {
    config = normalize(next);
    applyAttribute();
    check(true);
    scheduleSweep();
  }

  function requestConfig() {
    try {
      browser.runtime.sendMessage({ type: "getConfig" }).then(function (response) {
        if (response && response.ok && response.config) setConfig(response.config);
      }, function () {});
    } catch (error) {}
  }

  // --- Routing ----------------------------------------------------------------

  function check(force) {
    if (!site) return;
    const href = location.href;
    if (!force && href === lastUrl) return;
    lastUrl = href;
    if (!siteEnabled() || typeof site.route !== "function") {
      hideOverlay();
      return;
    }
    let decision = null;
    try {
      decision = site.route(href, config);
    } catch (error) {}
    if (!decision) {
      lastAllowedUrl = href;
      hideOverlay();
      return;
    }
    if (decision.action === "redirect" && decision.to && decision.to !== href) {
      report(site.id, decision.kind);
      location.replace(decision.to);
      return;
    }
    if (decision.action === "block") {
      report(site.id, decision.kind);
      showOverlay(decision.kind);
    }
  }

  // --- DOM sweeping (only for what CSS cannot express) ----------------------

  const sweepApi = Object.freeze({
    hide: function (element) {
      if (element && element.setAttribute && site) element.setAttribute("data-focus-hidden", site.id);
    },
    // Hides the slot that holds `element` in a bar or list: climbs single-child
    // wrappers so the remaining items close the gap instead of leaving a hole.
    hideSlot: function (element) {
      let node = element;
      while (node && node.parentElement && node.parentElement !== document.body && node.parentElement.children.length === 1) {
        node = node.parentElement;
      }
      sweepApi.hide(node);
    },
    text: function (element) {
      return element && element.textContent ? element.textContent.replace(/\s+/g, " ").trim() : "";
    },
  });

  function scheduleSweep() {
    if (sweepTimer || !site || typeof site.sweep !== "function") return;
    sweepTimer = setTimeout(function () {
      sweepTimer = 0;
      if (!siteEnabled()) return;
      try {
        site.sweep(document, sweepApi);
      } catch (error) {}
    }, SWEEP_DELAY_MS);
  }

  function observeDom() {
    const observer = new MutationObserver(function () {
      applyAttribute(); // sites occasionally rewrite <html> attributes
      scheduleSweep();
      if (overlay) {
        // Some apps rebuild the whole document; put the overlay back if it was removed.
        if (!overlay.host.isConnected) (document.body || document.documentElement).appendChild(overlay.host);
        pauseMedia();
      }
    });
    observer.observe(document.documentElement, { childList: true, subtree: true });
    scheduleSweep();
  }

  // --- Reporting --------------------------------------------------------------

  function report(siteId, kind) {
    const key = siteId + ":" + kind;
    const now = Date.now();
    if (now - (lastReports.get(key) || 0) < REPORT_THROTTLE_MS) return;
    lastReports.set(key, now);
    // Only the site and the kind are sent: never URLs or page content.
    const message = { type: "blocked", site: siteId, kind: String(kind || "") };
    try {
      if (env === "app") {
        window.webkit.messageHandlers.focus.postMessage(message);
      } else if (env === "extension") {
        browser.runtime.sendMessage(message).catch(function () {});
      }
    } catch (error) {}
  }

  // --- Block overlay -----------------------------------------------------------

  const COPY = {
    shorts: ["Shorts are blocked", "Focus removed the endless Shorts feed. Regular videos still work."],
    reels: ["Reels are blocked", "Focus keeps the Reels feed away. Posts, Stories and messages still work."],
    spotlight: ["Spotlight is blocked", "Chat still works at snapchat.com/web."],
    feed: ["This feed is blocked", "It is built to keep you scrolling. Focus turned it off for you."],
  };

  const OVERLAY_CSS = [
    ":host { all: initial; }",
    ".wrap { position: fixed; inset: 0; display: flex; align-items: center; justify-content: center; padding: 24px;",
    "  background: rgba(248, 250, 252, 0.97); color: #0F172A; font: 16px/1.45 -apple-system, system-ui, sans-serif;",
    "  -webkit-backdrop-filter: blur(18px); backdrop-filter: blur(18px); }",
    ".card { max-width: 360px; text-align: center; }",
    ".logo { width: 64px; height: 64px; margin: 0 auto 20px; }",
    "h1 { font-size: 26px; line-height: 1.2; margin: 0 0 10px; font-weight: 700; }",
    "p { margin: 0 0 28px; color: #475569; }",
    ".buttons { display: flex; gap: 12px; justify-content: center; flex-wrap: wrap; }",
    "button { font: inherit; font-weight: 600; border: 0; border-radius: 999px; padding: 13px 22px; cursor: pointer; }",
    ".primary { background: #6366F1; color: #fff; }",
    ".secondary { background: rgba(99, 102, 241, 0.12); color: #4F46E5; }",
    ".brand { margin-top: 26px; font-size: 13px; color: #94A3B8; }",
    "@media (prefers-color-scheme: dark) {",
    "  .wrap { background: rgba(15, 23, 42, 0.97); color: #F8FAFC; }",
    "  p { color: #CBD5E1; } .secondary { background: rgba(129, 140, 248, 0.18); color: #C7D2FE; }",
    "}",
  ].join("\n");

  const LOGO_SVG =
    '<svg class="logo" viewBox="0 0 64 64" aria-hidden="true">' +
    '<circle cx="32" cy="32" r="26" fill="none" stroke="#E94057" stroke-width="8"/>' +
    '<circle cx="32" cy="32" r="12" fill="none" stroke="#E94057" stroke-width="6"/>' +
    '<circle cx="32" cy="32" r="4" fill="#E94057"/></svg>';

  let mediaTimer = 0;
  let savedOverflow = null;

  function showOverlay(kind) {
    const copy = COPY[kind] || COPY.feed;
    if (overlay) {
      overlay.title.textContent = copy[0];
      overlay.text.textContent = copy[1];
      return;
    }
    const host = document.createElement("focus-block-overlay");
    host.style.cssText = "all: initial; position: fixed; inset: 0; z-index: 2147483647; display: block;";
    const shadow = host.attachShadow({ mode: "closed" });
    const style = document.createElement("style");
    style.textContent = OVERLAY_CSS;
    const wrap = document.createElement("div");
    wrap.className = "wrap";
    wrap.setAttribute("role", "dialog");
    wrap.setAttribute("aria-modal", "true");
    wrap.setAttribute("aria-labelledby", "focus-title");
    const card = document.createElement("div");
    card.className = "card";
    card.innerHTML = LOGO_SVG; // static markup, no page data
    const title = document.createElement("h1");
    title.id = "focus-title";
    title.textContent = copy[0];
    const text = document.createElement("p");
    text.textContent = copy[1];
    const buttons = document.createElement("div");
    buttons.className = "buttons";
    const back = button("Go back", "primary", goBack);
    const home = button("Home", "secondary", goHome);
    buttons.append(back, home);
    const brand = document.createElement("div");
    brand.className = "brand";
    brand.textContent = "Blocked by Focus";
    card.append(title, text, buttons, brand);
    wrap.append(card);
    shadow.append(style, wrap);
    (document.body || document.documentElement).appendChild(host);
    overlay = { host, title, text };

    savedOverflow = document.documentElement.style.overflow;
    document.documentElement.style.overflow = "hidden";
    pauseMedia();
    mediaTimer = setInterval(pauseMedia, 500); // feeds keep starting the next video
    try {
      back.focus({ preventScroll: true });
    } catch (error) {}
  }

  function hideOverlay() {
    if (!overlay) return;
    overlay.host.remove();
    overlay = null;
    clearInterval(mediaTimer);
    mediaTimer = 0;
    document.documentElement.style.overflow = savedOverflow || "";
  }

  function button(label, className, onClick) {
    const element = document.createElement("button");
    element.type = "button";
    element.className = className;
    element.textContent = label;
    element.addEventListener("click", onClick);
    return element;
  }

  function goBack() {
    // Opened straight on a blocked page: there is nothing safe to go back to.
    if (!lastAllowedUrl) {
      goHome();
      return;
    }
    history.back();
    // Single-page apps can step back onto another blocked URL; leave for the home page then.
    setTimeout(function () {
      if (overlay) goHome();
    }, 700);
  }

  function goHome() {
    location.replace(location.origin + "/");
  }

  function pauseMedia() {
    for (const media of document.querySelectorAll("video, audio")) {
      try {
        media.muted = true;
        if (!media.paused) media.pause();
      } catch (error) {}
    }
  }

  globalThis.FocusBlocker = Object.freeze({
    register,
    environment: env,
    get config() {
      return config;
    },
    setConfig, // used by the app to push new settings into an open page
  });
})();
