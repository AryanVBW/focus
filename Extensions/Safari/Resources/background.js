"use strict";
/*
 * Message hub between the content scripts / popup and the native extension
 * handler (SafariWebExtensionHandler.swift), which reads the settings the Focus
 * app stores in its App Group. Safari on iOS unloads this page when idle, so the
 * latest config is cached in storage.local.
 */

// Safari ignores the application identifier and always talks to the extension's
// own native handler; other browsers would need it.
const APP_ID = "com.aryanvbw.focus";
const CONFIG_KEY = "focusConfig";
const CONFIG_MAX_AGE_MS = 60 * 1000;
const NATIVE_TIMEOUT_MS = 4000;

const DEFAULT_CONFIG = Object.freeze({
  version: 1,
  sites: { youtube: true, instagram: true, facebook: true, tiktok: true, snapchat: true },
  redirectShorts: true,
  focusActive: false,
});

const KNOWN_SITES = new Set(["youtube", "instagram", "facebook", "tiktok", "snapchat"]);
const KNOWN_KINDS = new Set(["shorts", "reels", "spotlight", "feed"]);

function native(message) {
  return Promise.race([
    browser.runtime.sendNativeMessage(APP_ID, message),
    new Promise(function (resolve, reject) {
      setTimeout(function () {
        reject(new Error("Focus app did not answer"));
      }, NATIVE_TIMEOUT_MS);
    }),
  ]);
}

async function readCache() {
  try {
    const stored = await browser.storage.local.get(CONFIG_KEY);
    return stored ? stored[CONFIG_KEY] : null;
  } catch (error) {
    return null;
  }
}

async function getConfig() {
  const cached = await readCache();
  if (cached && cached.config && Date.now() - cached.savedAt < CONFIG_MAX_AGE_MS) return cached.config;
  try {
    const response = await native({ type: "getConfig" });
    if (response && response.ok && response.config) {
      await browser.storage.local.set({ [CONFIG_KEY]: { config: response.config, savedAt: Date.now() } });
      return response.config;
    }
  } catch (error) {
    // Fall through to the cached or default config: blocking stays on.
  }
  return cached && cached.config ? cached.config : DEFAULT_CONFIG;
}

async function reportBlocked(message) {
  const site = String(message.site || "");
  const kind = String(message.kind || "");
  if (!KNOWN_SITES.has(site) || !KNOWN_KINDS.has(kind)) return { ok: false };
  try {
    await native({ type: "blocked", site, kind });
    return { ok: true };
  } catch (error) {
    return { ok: false };
  }
}

async function getStats() {
  const config = await getConfig();
  try {
    const response = await native({ type: "getStats" });
    if (response && response.ok) return Object.assign({ config }, response);
  } catch (error) {}
  return { ok: false, config };
}

browser.runtime.onMessage.addListener(function (message) {
  if (!message || typeof message.type !== "string") return undefined;
  switch (message.type) {
    case "getConfig":
      return getConfig().then(function (config) {
        return { ok: true, config };
      });
    case "blocked":
      return reportBlocked(message);
    case "getStats":
      return getStats();
    default:
      return undefined;
  }
});
