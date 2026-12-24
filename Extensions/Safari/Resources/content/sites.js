"use strict";
/*
 * Site modules. Each module self-gates on its host, so the app can inject this
 * single file on every page of the Focus Browser.
 *
 * What is hidden lives in the matching .css file (youtube.css, instagram.css...).
 * The sweep functions here only handle what CSS cannot express, such as matching
 * localized text or hiding a whole navigation slot without leaving a gap.
 */
(function () {
  const blocker = globalThis.FocusBlocker;
  const rules = globalThis.FocusRules;
  if (!blocker || !rules) return;

  function hostIs(hostname, domain) {
    return hostname === domain || hostname.endsWith("." + domain);
  }

  // YouTube: www.youtube.com (iPad, desktop mode) and m.youtube.com (iPhone).
  blocker.register({
    id: "youtube",
    hostMatches: function (host) {
      return hostIs(host, "youtube.com") && !hostIs(host, "music.youtube.com");
    },
    route: rules.youtube,
    sweep: function (root, api) {
      // Filter chips and channel tabs labelled "Shorts" have no stable attribute.
      const labelled = root.querySelectorAll(
        "yt-chip-cloud-chip-renderer, ytm-chip-cloud-chip-renderer, chip-shape, yt-tab-shape, ytm-pivot-bar-item-renderer, tp-yt-paper-tab"
      );
      for (const element of labelled) {
        if (api.text(element) === "Shorts") api.hide(element);
      }
    },
  });

  // Instagram: the same host serves the phone and desktop layouts.
  blocker.register({
    id: "instagram",
    hostMatches: function (host) {
      return hostIs(host, "instagram.com");
    },
    route: rules.instagram,
    sweep: function (root, api) {
      // The Reels button in the bottom bar (phone) or sidebar (desktop). Hiding
      // the whole slot lets the other buttons spread out instead of leaving a hole.
      for (const link of root.querySelectorAll('a[href="/reels/"], a[href^="/reels/"]')) {
        if (link.closest('[role="tablist"]')) continue; // profile tabs are handled in CSS
        api.hideSlot(link);
      }
    },
  });

  blocker.register({
    id: "facebook",
    hostMatches: function (host) {
      return hostIs(host, "facebook.com");
    },
    route: rules.facebook,
    sweep: function (root, api) {
      for (const link of root.querySelectorAll('[role="navigation"] a[href*="/reels"], [role="navigation"] a[href*="/watch"]')) {
        api.hideSlot(link);
      }
    },
  });

  // TikTok's web app is the feed, so the rules block it as a whole.
  blocker.register({
    id: "tiktok",
    hostMatches: function (host) {
      return hostIs(host, "tiktok.com");
    },
    route: rules.tiktok,
  });

  blocker.register({
    id: "snapchat",
    hostMatches: function (host) {
      return hostIs(host, "snapchat.com");
    },
    route: rules.snapchat,
  });
})();
