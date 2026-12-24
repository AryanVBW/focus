package com.aryanvbw.focus.guard.rules

import org.json.JSONArray
import org.json.JSONObject

/**
 * Parses guard_rules.json. Throws [IllegalArgumentException] with a path to the bad entry
 * so a broken rule file fails loudly in tests instead of silently disabling blocking.
 */
object RuleParser {

    fun parse(json: String): GuardRuleSet {
        val root = JSONObject(json)
        val version = root.optInt("version", 1)

        val apps = root.optJSONArray("apps").objects().mapIndexed { i, app ->
            val pkg = app.reqString("package", "apps[$i]")
            val name = app.reqString("name", "apps[$i]")
            val surfaces = app.optJSONArray("surfaces").objects().mapIndexed { j, s ->
                parseSurface(s, pkg, name, "apps[$i].surfaces[$j]")
            }
            AppProfile(
                packageName = pkg,
                name = name,
                chatContext = app.optJSONObject("chatContext")?.let { parseMatcher(it, pkg, "apps[$i].chatContext") },
                scrollNudge = app.optBoolean("scrollNudge", false),
                surfaces = surfaces,
            )
        }

        val browsers = root.optJSONArray("browsers").objects().mapIndexed { i, b ->
            val pkg = b.reqString("package", "browsers[$i]")
            BrowserProfile(
                packageName = pkg,
                name = b.optString("name", pkg),
                urlBar = b.optJSONArray("urlBar").objects().mapIndexed { j, m ->
                    parseMatcher(m, pkg, "browsers[$i].urlBar[$j]")
                },
            )
        }

        val webRules = root.optJSONArray("web").objects().mapIndexed { i, s ->
            parseSurface(s, SurfaceRule.WEB, "Browsers", "web[$i]")
        }

        val ids = (apps.flatMap { it.surfaces } + webRules).map { it.id }
        val duplicate = ids.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        require(duplicate.isEmpty()) { "Duplicate surface ids: $duplicate" }

        return GuardRuleSet(version, apps, browsers, webRules)
    }

    private fun parseSurface(s: JSONObject, pkg: String, appName: String, path: String): SurfaceRule {
        val id = s.reqString("id", path)
        val modeKey = s.optString("default", GuardMode.BLOCK.key)
        val mode = requireNotNull(GuardMode.fromKey(modeKey)) { "$path: unknown default mode '$modeKey'" }
        val detect = parseMatcher(
            requireNotNull(s.optJSONObject("detect")) { "$path: missing 'detect'" }, pkg, "$path.detect"
        )
        val exit = s.optJSONArray("exit").objects().mapIndexed { k, e -> parseExitStep(e, pkg, "$path.exit[$k]") }
        return SurfaceRule(
            id = id,
            packageName = pkg,
            appName = appName,
            title = s.reqString("title", path),
            kind = s.reqString("kind", path),
            description = s.optString("description", ""),
            defaultMode = mode,
            supportsChats = s.optBoolean("supportsChats", false),
            beta = s.optBoolean("beta", false),
            detect = detect,
            exit = exit.ifEmpty { listOf(ExitStep(ExitAction.BACK)) },
        )
    }

    private fun parseExitStep(e: JSONObject, pkg: String, path: String): ExitStep {
        val action = when (val a = e.reqString("action", path)) {
            "back" -> ExitAction.BACK
            "home" -> ExitAction.HOME
            "click" -> ExitAction.CLICK
            else -> throw IllegalArgumentException("$path: unknown action '$a'")
        }
        val target = e.optJSONObject("target")?.let { parseMatcher(it, pkg, "$path.target") }
        require(action != ExitAction.CLICK || target != null) { "$path: click needs a 'target'" }
        return ExitStep(
            action = action,
            target = target,
            condition = e.optJSONObject("when")?.let { parseMatcher(it, pkg, "$path.when") },
        )
    }

    fun parseMatcher(m: JSONObject, pkg: String, path: String): Matcher {
        val kinds = KINDS.filter { m.has(it) }
        require(kinds.size == 1) { "$path: expected exactly one of $KINDS, found $kinds" }
        return when (kinds.first()) {
            "viewId" -> Matcher.ViewId(
                ids = m.strings("viewId", path).map { qualify(it, pkg) },
                minArea = m.optDouble("minArea", 0.0).toFloat(),
                selected = m.optBool("selected"),
                region = m.region(path),
            )
            "tag" -> Matcher.Tag(
                names = m.strings("tag", path),
                minArea = m.optDouble("minArea", 0.0).toFloat(),
                selected = m.optBool("selected"),
            )
            "text" -> Matcher.Text(
                values = m.strings("text", path),
                exact = m.optBoolean("exact", false),
                selected = m.optBool("selected"),
                clickable = m.optBool("clickable"),
                region = m.region(path),
                minArea = m.optDouble("minArea", 0.0).toFloat(),
            )
            "window" -> Matcher.Window(m.strings("window", path))
            "url" -> Matcher.Url(m.strings("url", path).map { it.lowercase() })
            "allOf" -> Matcher.AllOf(m.children("allOf", pkg, path))
            "anyOf" -> Matcher.AnyOf(m.children("anyOf", pkg, path))
            "not" -> Matcher.Not(parseMatcher(m.getJSONObject("not"), pkg, "$path.not"))
            "always" -> Matcher.Always
            else -> error("unreachable")
        }
    }

    /** "clips_tab" -> "com.instagram.android:id/clips_tab"; already-qualified ids are kept. */
    private fun qualify(id: String, pkg: String): String =
        if (":id/" in id || pkg == SurfaceRule.WEB) id else "$pkg:id/$id"

    private val KINDS = listOf("viewId", "tag", "text", "window", "url", "allOf", "anyOf", "not", "always")

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    private fun JSONObject.reqString(key: String, path: String): String {
        val v = optString(key, "")
        require(v.isNotBlank()) { "$path: missing '$key'" }
        return v
    }

    private fun JSONObject.strings(key: String, path: String): List<String> {
        val list = when (val v = get(key)) {
            is JSONArray -> (0 until v.length()).map { v.getString(it) }
            is String -> listOf(v)
            else -> throw IllegalArgumentException("$path.$key: expected a string or a list of strings")
        }
        require(list.isNotEmpty() && list.all { it.isNotBlank() }) { "$path.$key: empty value" }
        return list
    }

    private fun JSONObject.optBool(key: String): Boolean? = if (has(key)) getBoolean(key) else null

    private fun JSONObject.region(path: String): Region = when (val r = optString("region", "any")) {
        "any" -> Region.ANY
        "top" -> Region.TOP
        "bottom" -> Region.BOTTOM
        else -> throw IllegalArgumentException("$path: unknown region '$r'")
    }

    private fun JSONObject.children(key: String, pkg: String, path: String): List<Matcher> {
        val list = getJSONArray(key).objects().mapIndexed { i, c -> parseMatcher(c, pkg, "$path.$key[$i]") }
        require(list.isNotEmpty()) { "$path.$key: empty list" }
        return list
    }
}
