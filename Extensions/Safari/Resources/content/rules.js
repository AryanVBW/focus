"use strict";
/*
 * URL rules for the Focus web blockers. Pure functions with no DOM access, so the
 * Node tests in Extensions/Safari/Tests can load this file directly.
 *
 * Each rule takes (urlString, config) and returns:
 *   null                                   – leave the page alone
 *   { action: "redirect", to, kind }       – replace the URL (same origin)
 *   { action: "block", kind }              – cover the page with the block overlay
 * `kind` is "shorts", "reels", "spotlight" or "feed" and is what gets counted.
 */
(function (root) {
  if (root.FocusRules) return;

  function parse(urlString) {
    try {
      return new URL(urlString);
    } catch (error) {
      return null;
    }
  }

  function siteOn(config, site) {
    return Boolean(config && config.sites && config.sites[site]);
  }

  function hostIs(url, domain) {
    return url.hostname === domain || url.hostname.endsWith("." + domain);
  }

  // --- YouTube (www.youtube.com, m.youtube.com) -----------------------------

  const SHORT_VIDEO = /^\/shorts\/([A-Za-z0-9_-]{5,})(?:\/.*)?$/;
  const SHORTS_FEED = /^\/(?:feed\/)?shorts\/?$/;
  const CHANNEL_SHORTS_TAB = /^\/(@[^/]+|channel\/[^/]+|c\/[^/]+|user\/[^/]+)\/shorts\/?$/;

  function youtube(urlString, config) {
    if (!siteOn(config, "youtube")) return null;
    const url = parse(urlString);
    if (!url || !hostIs(url, "youtube.com")) return null;
    const path = url.pathname;

    const short = path.match(SHORT_VIDEO);
    if (short) {
      if (config.redirectShorts === false) return { action: "block", kind: "shorts" };
      // Keep the origin so m.youtube.com stays mobile. Keep the start time only.
      const params = new URLSearchParams();
      params.set("v", short[1]);
      const start = url.searchParams.get("t");
      if (start) params.set("t", start);
      return { action: "redirect", to: url.origin + "/watch?" + params.toString(), kind: "shorts" };
    }
    if (SHORTS_FEED.test(path)) return { action: "block", kind: "shorts" };

    const tab = path.match(CHANNEL_SHORTS_TAB);
    if (tab) return { action: "redirect", to: url.origin + "/" + tab[1] + "/videos", kind: "shorts" };
    return null;
  }

  // --- Instagram --------------------------------------------------------------

  // First path segments that are Instagram sections, not usernames.
  const INSTAGRAM_SECTIONS = new Set(["explore", "direct", "accounts", "stories", "p", "tv", "reel", "reels"]);

  function instagram(urlString, config) {
    if (!siteOn(config, "instagram")) return null;
    const url = parse(urlString);
    if (!url || !hostIs(url, "instagram.com")) return null;
    const path = url.pathname;

    // /reels, /reels/<code>/ (the Reels feed) and /reel/<code>/ (a single reel,
    // which opens into the same endless feed).
    if (/^\/reels?(?:\/|$)/.test(path)) return { action: "block", kind: "reels" };

    // A profile's Reels tab: send the user to the profile instead.
    const profileTab = path.match(/^\/([^/]+)\/reels\/?$/);
    if (profileTab && !INSTAGRAM_SECTIONS.has(profileTab[1])) {
      return { action: "redirect", to: url.origin + "/" + profileTab[1] + "/", kind: "reels" };
    }
    // /<user>/reel/<code>/ and section paths such as /explore/reels/.
    if (/^\/[^/]+\/reels?(?:\/|$)/.test(path)) return { action: "block", kind: "reels" };

    // Endless "chained" video feeds opened from posts and Explore.
    if (url.searchParams.get("chaining") === "true") return { action: "block", kind: "reels" };
    return null;
  }

  // --- Facebook ---------------------------------------------------------------

  function facebook(urlString, config) {
    if (!siteOn(config, "facebook")) return null;
    const url = parse(urlString);
    if (!url || !hostIs(url, "facebook.com")) return null;
    const path = url.pathname;

    if (/^\/reels?(?:\/|$)/.test(path)) return { action: "block", kind: "reels" };
    // Facebook Watch is an endless short-video feed as well.
    if (/^\/watch(?:\/|$)/.test(path)) return { action: "block", kind: "reels" };

    const profileTab = path.match(/^\/([^/]+)\/(?:reels(?:_tab)?|owner_reels)\/?$/);
    if (profileTab) return { action: "redirect", to: url.origin + "/" + profileTab[1], kind: "reels" };

    const sk = url.searchParams.get("sk");
    if (sk === "reels" || sk === "reels_tab") {
      const clean = new URL(url.href);
      clean.searchParams.delete("sk");
      return { action: "redirect", to: clean.href, kind: "reels" };
    }
    return null;
  }

  // --- TikTok -----------------------------------------------------------------

  // TikTok's web app is the feed. Only account, legal and message pages stay open.
  const TIKTOK_ALLOWED = /^\/(?:login|signup|logout|legal|privacy|terms|messages|setting|settings|support|feedback|about)(?:\/|$)/;

  function tiktok(urlString, config) {
    if (!siteOn(config, "tiktok")) return null;
    const url = parse(urlString);
    if (!url || !hostIs(url, "tiktok.com")) return null;
    if (TIKTOK_ALLOWED.test(url.pathname)) return null;
    return { action: "block", kind: "feed" };
  }

  // --- Snapchat ---------------------------------------------------------------

  function snapchat(urlString, config) {
    if (!siteOn(config, "snapchat")) return null;
    const url = parse(urlString);
    if (!url || !hostIs(url, "snapchat.com")) return null;
    const path = url.pathname;
    // Spotlight (also a profile's Spotlight) and Discover. Chat at /web stays open.
    if (/^\/(?:@[^/]+\/)?spotlight(?:\/|$)/.test(path) || /^\/(?:discover|explore)(?:\/|$)/.test(path)) {
      return { action: "block", kind: "spotlight" };
    }
    return null;
  }

  // --- Dispatch ---------------------------------------------------------------

  const SITES = [
    ["youtube", "youtube.com", youtube],
    ["instagram", "instagram.com", instagram],
    ["facebook", "facebook.com", facebook],
    ["tiktok", "tiktok.com", tiktok],
    ["snapchat", "snapchat.com", snapchat],
  ];

  function siteForHost(hostname) {
    const host = String(hostname || "").toLowerCase();
    for (const [id, domain] of SITES) {
      if (host === domain || host.endsWith("." + domain)) return id;
    }
    return null;
  }

  function route(urlString, config) {
    const url = parse(urlString);
    if (!url) return null;
    const id = siteForHost(url.hostname);
    if (!id) return null;
    const rule = SITES.find((entry) => entry[0] === id)[2];
    return rule(urlString, config);
  }

  root.FocusRules = Object.freeze({ youtube, instagram, facebook, tiktok, snapchat, route, siteForHost });
})(globalThis);
