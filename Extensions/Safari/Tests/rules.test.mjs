// Run with: node --test Extensions/Safari/Tests/
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import vm from "node:vm";

const source = readFileSync(fileURLToPath(new URL("../Resources/content/rules.js", import.meta.url)), "utf8");
const context = { URL, URLSearchParams };
context.globalThis = context;
vm.runInNewContext(source, context);
const R = context.FocusRules;

const ALL_ON = { version: 1, sites: { youtube: true, instagram: true, facebook: true, tiktok: true, snapchat: true }, redirectShorts: true, focusActive: false };
const config = (overrides = {}) => ({ ...ALL_ON, ...overrides, sites: { ...ALL_ON.sites, ...(overrides.sites || {}) } });
const plain = (value) => (value === null ? null : JSON.parse(JSON.stringify(value)));

test("YouTube Shorts redirect to the normal player on the same host", () => {
  assert.deepEqual(plain(R.youtube("https://m.youtube.com/shorts/abc123DEF_-", config())), {
    action: "redirect", to: "https://m.youtube.com/watch?v=abc123DEF_-", kind: "shorts",
  });
  assert.deepEqual(plain(R.youtube("https://www.youtube.com/shorts/abc123DEF_-?feature=share&t=12#x", config())), {
    action: "redirect", to: "https://www.youtube.com/watch?v=abc123DEF_-&t=12", kind: "shorts",
  });
  assert.equal(R.youtube("https://youtube.com/shorts/abc123DEF_-/", config()).to, "https://youtube.com/watch?v=abc123DEF_-");
});

test("YouTube Shorts are blocked instead when redirecting is off", () => {
  assert.deepEqual(plain(R.youtube("https://m.youtube.com/shorts/abc123DEF_-", config({ redirectShorts: false }))), { action: "block", kind: "shorts" });
});

test("YouTube Shorts feed and channel Shorts tab", () => {
  assert.deepEqual(plain(R.youtube("https://m.youtube.com/shorts", config())), { action: "block", kind: "shorts" });
  assert.deepEqual(plain(R.youtube("https://m.youtube.com/shorts/", config())), { action: "block", kind: "shorts" });
  assert.deepEqual(plain(R.youtube("https://www.youtube.com/feed/shorts", config())), { action: "block", kind: "shorts" });
  assert.deepEqual(plain(R.youtube("https://www.youtube.com/@creator/shorts", config())), {
    action: "redirect", to: "https://www.youtube.com/@creator/videos", kind: "shorts",
  });
});

test("Normal YouTube pages are left alone", () => {
  for (const url of [
    "https://m.youtube.com/",
    "https://m.youtube.com/watch?v=abc123DEF_-",
    "https://www.youtube.com/results?search_query=shorts",
    "https://www.youtube.com/@creator/videos",
    "https://www.youtube.com/shortsfan",
  ]) {
    assert.equal(R.youtube(url, config()), null, url);
  }
});

test("Disabled sites are never touched", () => {
  const off = config({ sites: { youtube: false, instagram: false, facebook: false, tiktok: false, snapchat: false } });
  assert.equal(R.youtube("https://m.youtube.com/shorts/abc123DEF_-", off), null);
  assert.equal(R.instagram("https://www.instagram.com/reels/", off), null);
  assert.equal(R.facebook("https://www.facebook.com/reel/123", off), null);
  assert.equal(R.tiktok("https://www.tiktok.com/", off), null);
  assert.equal(R.snapchat("https://www.snapchat.com/spotlight", off), null);
  assert.equal(R.route("https://m.youtube.com/shorts/abc123DEF_-", { sites: {} }), null);
});

test("Instagram Reels", () => {
  for (const url of [
    "https://www.instagram.com/reels/",
    "https://www.instagram.com/reels/C0deAbc/",
    "https://www.instagram.com/reel/C0deAbc/?igsh=1",
    "https://instagram.com/reel/C0deAbc",
    "https://www.instagram.com/someone/reel/C0deAbc/",
    "https://www.instagram.com/explore/reels/",
    "https://www.instagram.com/p/C0deAbc/?chaining=true",
  ]) {
    assert.deepEqual(plain(R.instagram(url, config())), { action: "block", kind: "reels" }, url);
  }
  assert.deepEqual(plain(R.instagram("https://www.instagram.com/someone/reels/", config())), {
    action: "redirect", to: "https://www.instagram.com/someone/", kind: "reels",
  });
  for (const url of [
    "https://www.instagram.com/",
    "https://www.instagram.com/direct/inbox/",
    "https://www.instagram.com/p/C0deAbc/",
    "https://www.instagram.com/stories/someone/123/",
    "https://www.instagram.com/reelsfan/",
  ]) {
    assert.equal(R.instagram(url, config()), null, url);
  }
});

test("Facebook Reels and Watch", () => {
  for (const url of [
    "https://www.facebook.com/reel/123456",
    "https://m.facebook.com/reels/",
    "https://www.facebook.com/watch/?v=1",
    "https://www.facebook.com/watch",
  ]) {
    assert.deepEqual(plain(R.facebook(url, config())), { action: "block", kind: "reels" }, url);
  }
  assert.deepEqual(plain(R.facebook("https://www.facebook.com/someone/reels/", config())), {
    action: "redirect", to: "https://www.facebook.com/someone", kind: "reels",
  });
  assert.deepEqual(plain(R.facebook("https://www.facebook.com/profile.php?id=4&sk=reels_tab", config())), {
    action: "redirect", to: "https://www.facebook.com/profile.php?id=4", kind: "reels",
  });
  assert.equal(R.facebook("https://www.facebook.com/", config()), null);
  assert.equal(R.facebook("https://www.facebook.com/messages/t/1", config()), null);
  assert.equal(R.facebook("https://www.facebook.com/watchlist", config()), null);
});

test("TikTok blocks the feed but keeps account and message pages", () => {
  for (const url of ["https://www.tiktok.com/", "https://www.tiktok.com/foryou", "https://www.tiktok.com/@user/video/1", "https://www.tiktok.com/explore"]) {
    assert.deepEqual(plain(R.tiktok(url, config())), { action: "block", kind: "feed" }, url);
  }
  for (const url of ["https://www.tiktok.com/login", "https://www.tiktok.com/messages?lang=en", "https://www.tiktok.com/legal/page/privacy"]) {
    assert.equal(R.tiktok(url, config()), null, url);
  }
});

test("Snapchat Spotlight and Discover", () => {
  for (const url of ["https://www.snapchat.com/spotlight", "https://www.snapchat.com/spotlight/abc", "https://www.snapchat.com/@user/spotlight/abc", "https://www.snapchat.com/discover"]) {
    assert.deepEqual(plain(R.snapchat(url, config())), { action: "block", kind: "spotlight" }, url);
  }
  assert.equal(R.snapchat("https://www.snapchat.com/web", config()), null);
  assert.equal(R.snapchat("https://www.snapchat.com/", config()), null);
});

test("route dispatches by host and ignores other sites", () => {
  assert.equal(R.route("https://m.youtube.com/shorts/abc123DEF_-", config()).kind, "shorts");
  assert.equal(R.route("https://www.instagram.com/reels/", config()).kind, "reels");
  assert.equal(R.route("https://example.com/shorts/abc123DEF_-", config()), null);
  assert.equal(R.route("https://notyoutube.com/shorts/abc123DEF_-", config()), null);
  assert.equal(R.route("not a url", config()), null);
  assert.equal(R.siteForHost("m.youtube.com"), "youtube");
  assert.equal(R.siteForHost("youtube.com.evil.example"), null);
});
