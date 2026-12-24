package com.aryanvbw.focus.guard

import android.content.Context
import android.util.Log
import com.aryanvbw.focus.guard.rules.GuardRuleSet
import com.aryanvbw.focus.guard.rules.RuleParser

/** Loads the bundled rule file once per process. */
object GuardRules {
    private const val TAG = "GuardRules"
    const val ASSET = "guard_rules.json"

    @Volatile
    private var cached: GuardRuleSet? = null

    fun get(context: Context): GuardRuleSet = cached ?: synchronized(this) {
        cached ?: load(context).also { cached = it }
    }

    private fun load(context: Context): GuardRuleSet = try {
        val json = context.applicationContext.assets.open(ASSET).bufferedReader().use { it.readText() }
        RuleParser.parse(json)
    } catch (e: Exception) {
        // A broken rule file must not crash the accessibility service; tests catch this earlier.
        Log.e(TAG, "Could not load $ASSET", e)
        GuardRuleSet.EMPTY
    }
}

/** Lets UI screens reach the running guard (same process). Null while the service is off. */
object GuardBus {
    @Volatile
    var controller: GuardController? = null
}
