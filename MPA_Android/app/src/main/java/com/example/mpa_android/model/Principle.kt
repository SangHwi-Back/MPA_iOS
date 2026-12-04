// [NO AC] Spec: specs/principle/SCREEN_SPEC.md
package com.example.mpa_android.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.uuid.Uuid

/** User choices about principles (spec 5). Keyed by keyword name, so a rename does not lose them. */
data class PrinciplePreferences(
    /** Pinned keyword names, oldest pin first. At most [Principle.MAX_PINNED]. */
    val pinned: List<String> = emptyList(),
    /** Hidden keyword names, oldest first. */
    val hidden: List<String> = emptyList(),
    /** Keyword name -> name the user chose. */
    val renamed: Map<String, String> = emptyMap(),
) {
    fun displayName(name: String): String = renamed[name] ?: name
}

/** One principle: a keyword gathered from every entry that has it (spec 2, 5). */
data class Principle(
    /** The keyword name. Stays the same after a rename. */
    val name: String,
    /** What the screen shows: the user's name for it, or the keyword. */
    val displayName: String,
    /** 1-based place in "지금의 원칙". */
    val rank: Int,
    /** Number of entries the keyword appears in. */
    val count: Int,
    val firstSeen: LocalDate,
    val lastSeen: LocalDate,
    /** Recency color stage, 0 = most recent … 4 = oldest. Same rule as the home bubbles. */
    val stage: Int,
    val isPinned: Boolean,
    /** Entries per week for the last 8 weeks, oldest first; the last one is this week. */
    val weeklyCounts: List<Int>,
    /** Entries with the keyword, newest first. */
    val relatedEntryIds: List<Uuid>,
) {
    /** "7편 · 마지막 10월 27일", or "5편 · 고정됨" for a pinned one (3.2). */
    val rowSubtitle: String
        get() = if (isPinned) "${count}편 · 고정됨" else "${count}편 · 마지막 ${dayText(lastSeen)}"

    /** "최근" … "가장 오래전": recency in words, so color is not the only cue (4.2). */
    val recencyText: String
        get() = RECENCY_TEXTS[stage.coerceIn(0, STAGE_COUNT - 1)]

    /** "지금의 원칙 1위 · 최근" (4.2). */
    val detailSubtitle: String
        get() = "지금의 원칙 ${rank}위 · $recencyText"

    companion object {
        const val LIST_COUNT = 5
        const val MAX_PINNED = 2
        /** Below this many entries the tab shows the progress state (spec 2 "최소 데이터"). */
        const val MINIMUM_ENTRIES = 3
        const val WEEK_COUNT = 8
        const val STAGE_COUNT = 5

        private val RECENCY_TEXTS = listOf("최근", "얼마 전", "한동안 뜸함", "오래전", "가장 오래전")

        /** "경청을", "휴식을", "꾸준함을" / "감사를": 을 after a final consonant, 를 otherwise, 을(를) for non-Hangul. */
        fun withObjectParticle(word: String): String {
            val last = word.lastOrNull() ?: return word
            if (last !in '가'..'힣') return "${word}을(를)"
            return if ((last - '가') % 28 != 0) "${word}을" else "${word}를"
        }

        /** "10월 27일". */
        fun dayText(date: LocalDate): String = "${date.monthValue}월 ${date.dayOfMonth}일"

        /** First day (Monday) of each of the last 8 weeks, oldest first. */
        fun weekStarts(today: LocalDate): List<LocalDate> {
            val thisMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            return (0 until WEEK_COUNT).map { index ->
                thisMonday.minusWeeks((WEEK_COUNT - 1 - index).toLong())
            }
        }
    }
}

/**
 * "지금의 원칙": the 5 most frequent keywords that are not hidden (ties: most recent, then name).
 * A pinned keyword stays in the list even when it falls out of the top 5 (spec 2 "고정").
 */
fun List<Journal>.principleList(
    preferences: PrinciplePreferences = PrinciplePreferences(),
    today: LocalDate = LocalDate.now(),
): List<Principle> {
    val stats = keywordStats()
    val hidden = preferences.hidden.toSet()
    val ranking = compareByDescending<String> { stats.getValue(it).entries.size }
        .thenByDescending { stats.getValue(it).lastSeen }
        .thenBy { it }
    val ordered = stats.keys.filter { it !in hidden }.sortedWith(ranking)

    val chosen = ordered.take(Principle.LIST_COUNT).toMutableList()
    val pinned = preferences.pinned.filter { it in stats && it !in hidden }
    for (name in pinned) {
        if (name in chosen) continue
        // Drop the lowest one that is not pinned to make room.
        if (chosen.size >= Principle.LIST_COUNT) {
            val index = chosen.indexOfLast { it !in pinned }
            if (index >= 0) chosen.removeAt(index)
        }
        chosen.add(name)
    }
    chosen.sortWith(ranking)

    val byRecency = chosen.sortedWith(compareByDescending<String> { stats.getValue(it).lastSeen }.thenBy { it })
    val weekStarts = Principle.weekStarts(today)
    return chosen.mapIndexed { index, name ->
        val stat = stats.getValue(name)
        Principle(
            name = name,
            displayName = preferences.displayName(name),
            rank = index + 1,
            count = stat.entries.size,
            firstSeen = stat.firstSeen,
            lastSeen = stat.lastSeen,
            stage = byRecency.indexOf(name) * Principle.STAGE_COUNT / maxOf(chosen.size, Principle.STAGE_COUNT),
            isPinned = name in pinned,
            weeklyCounts = weeklyCounts(stat.entries.map { it.day }, weekStarts),
            relatedEntryIds = stat.entries.sortedByDescending { it.day }.map { it.id },
        )
    }
}

/** Hidden keywords that still appear in an entry, for "숨긴 원칙 보기(N)" (spec 2 "숨김"). */
fun List<Journal>.hiddenPrincipleNames(preferences: PrinciplePreferences): List<String> {
    val names = flatMap { entry -> entry.visibleKeywords.map { it.name } }.toSet()
    return preferences.hidden.filter { it in names }
}

private class KeywordStat {
    val entries = mutableListOf<Journal>()
    var firstSeen: LocalDate = LocalDate.MAX
    var lastSeen: LocalDate = LocalDate.MIN
}

private fun List<Journal>.keywordStats(): Map<String, KeywordStat> {
    val stats = mutableMapOf<String, KeywordStat>()
    for (entry in this) {
        for (name in entry.visibleKeywords.map { it.name }.toSet()) {
            val stat = stats.getOrPut(name) { KeywordStat() }
            stat.entries.add(entry)
            if (entry.day.isBefore(stat.firstSeen)) stat.firstSeen = entry.day
            if (entry.day.isAfter(stat.lastSeen)) stat.lastSeen = entry.day
        }
    }
    return stats
}

private fun weeklyCounts(days: List<LocalDate>, weekStarts: List<LocalDate>): List<Int> =
    weekStarts.map { start ->
        val end = start.plusWeeks(1)
        days.count { !it.isBefore(start) && it.isBefore(end) }
    }
