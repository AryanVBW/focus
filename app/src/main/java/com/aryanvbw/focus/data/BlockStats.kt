package com.aryanvbw.focus.data

import android.content.Context
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/** Read-side queries over recorded blocks, in local days. */
class BlockStats(context: Context) {

    private val dao = AppDatabase.getInstance(context).blockedContentEventDao()
    private val zone = ZoneId.systemDefault()

    private fun start(day: LocalDate) = Date.from(day.atStartOfDay(zone).toInstant())
    private fun end(day: LocalDate) = Date(start(day.plusDays(1)).time - 1)

    suspend fun latest(): BlockedContentEvent? = dao.latest()

    suspend fun count(day: LocalDate): Int = dao.getBlockCountForPeriod(start(day), end(day))

    suspend fun perDay(days: List<LocalDate>): List<Int> = days.map { count(it) }

    suspend fun byKind(from: LocalDate, to: LocalDate): List<ContentTypeStatCount> =
        dao.getContentTypeStatsForPeriod(start(from), end(to))

    suspend fun byApp(from: LocalDate, to: LocalDate): List<AppStatCount> =
        dao.getAppStatsForPeriod(start(from), end(to))

    companion object {
        /** Human label for a rule kind stored with each block. */
        fun kindLabel(kind: String): String = when (kind) {
            "reels" -> "Reels"
            "shorts" -> "Shorts"
            "stories" -> "Stories"
            "status" -> "Status"
            "channels" -> "Channels"
            "spotlight" -> "Spotlight"
            "video" -> "Video feeds"
            "web" -> "Websites"
            "app" -> "Whole apps"
            else -> kind.replaceFirstChar { it.uppercase() }
        }
    }
}
