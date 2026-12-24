// Checks that the extension bundle is consistent. Run with: node --test Extensions/Safari/Tests/
import { test } from "node:test";
import assert from "node:assert/strict";
import { existsSync, readFileSync, readdirSync } from "node:fs";
import { fileURLToPath } from "node:url";
import path from "node:path";

const resources = fileURLToPath(new URL("../Resources/", import.meta.url));
const manifest = JSON.parse(readFileSync(path.join(resources, "manifest.json"), "utf8"));

function referencedFiles() {
  const files = new Set(["popup/popup.html", "popup/popup.js", "popup/popup.css", "_locales/en/messages.json"]);
  for (const script of manifest.background.scripts) files.add(script);
  for (const entry of manifest.content_scripts) {
    for (const file of [...(entry.js || []), ...(entry.css || [])]) files.add(file);
  }
  for (const file of Object.values(manifest.icons)) files.add(file);
  for (const file of Object.values(manifest.action.default_icon)) files.add(file);
  files.add(manifest.action.default_popup);
  return [...files];
}

test("every file referenced by the manifest exists", () => {
  for (const file of referencedFiles()) {
    assert.ok(existsSync(path.join(resources, file)), `missing ${file}`);
  }
});

test("Safari on iOS needs a non-persistent background page", () => {
  assert.equal(manifest.manifest_version, 3);
  assert.equal(manifest.background.persistent, false);
  assert.ok(manifest.permissions.includes("nativeMessaging"));
});

test("content scripts load rules and core before the site modules", () => {
  for (const entry of manifest.content_scripts) {
    assert.deepEqual(entry.js, ["content/rules.js", "content/focus-core.js", "content/sites.js"]);
    assert.equal(entry.run_at, "document_start");
  }
});

test("localized strings exist for every __MSG_ key", () => {
  const messages = JSON.parse(readFileSync(path.join(resources, "_locales/en/messages.json"), "utf8"));
  for (const value of [manifest.name, manifest.description]) {
    const key = value.match(/^__MSG_(\w+)__$/)[1];
    assert.ok(messages[key] && messages[key].message, `missing message ${key}`);
  }
});

test("every CSS rule is gated by a site attribute so it can be switched off", () => {
  const contentDir = path.join(resources, "content");
  for (const file of readdirSync(contentDir).filter((name) => name.endsWith(".css"))) {
    const css = readFileSync(path.join(contentDir, file), "utf8").replace(/\/\*[\s\S]*?\*\//g, "");
    const selectors = css.split("}").map((block) => block.split("{")[0].trim()).filter(Boolean);
    assert.ok(selectors.length > 0, `${file} has no rules`);
    for (const selector of selectors) {
      assert.match(selector, /^html\[data-focus-(youtube|instagram|facebook|tiktok|snapchat)\] /, `${file}: ${selector}`);
      assert.ok(!selector.includes(","), `${file}: one selector per rule (${selector})`);
    }
  }
});
