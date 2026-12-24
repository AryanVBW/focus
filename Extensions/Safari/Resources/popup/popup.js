"use strict";

const SITE_LABELS = [
  ["youtube", "YouTube Shorts"],
  ["instagram", "Instagram Reels"],
  ["facebook", "Facebook Reels"],
  ["snapchat", "Snapchat Spotlight"],
  ["tiktok", "TikTok feed"],
];

function text(id, value) {
  const element = document.getElementById(id);
  if (element) element.textContent = value;
}

function count(value) {
  return Number.isFinite(value) ? String(value) : "–";
}

function renderSites(config) {
  const list = document.getElementById("sites");
  list.textContent = "";
  const sites = (config && config.sites) || {};
  for (const [id, label] of SITE_LABELS) {
    const item = document.createElement("li");
    const name = document.createElement("span");
    name.textContent = label;
    const state = document.createElement("span");
    const on = sites[id] !== false;
    state.className = "state " + (on ? "on" : "off");
    state.textContent = on ? "On" : "Off";
    item.append(name, state);
    list.append(item);
  }
}

function renderMode(stats) {
  const mode = document.getElementById("mode");
  if (!stats.ok) {
    mode.textContent = "Not connected";
    text("status", "Open the Focus app once to finish setup.");
    return;
  }
  if (stats.focusActive) {
    mode.classList.add("active");
    if (stats.sessionEndsAt) {
      const end = new Date(stats.sessionEndsAt);
      mode.textContent = "Focus Mode on until " + end.toLocaleTimeString([], { hour: "numeric", minute: "2-digit" });
    } else {
      mode.textContent = "Focus Mode is on";
    }
  } else {
    mode.textContent = "Focus Mode is off";
  }
}

async function load() {
  let stats = { ok: false };
  try {
    stats = (await browser.runtime.sendMessage({ type: "getStats" })) || stats;
  } catch (error) {}
  renderMode(stats);
  text("web-blocked", count(stats.webBlockedToday));
  text("all-blocked", count(stats.blockedToday));
  renderSites(stats.config);
}

document.addEventListener("DOMContentLoaded", load);
