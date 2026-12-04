// [NO AC] Spec: specs/principle/SCREEN_SPEC.md

package com.example.mpa_android.model

import com.example.mpa_android.data.InMemoryPrincipleStorage
import com.example.mpa_android.data.PrincipleStore
import java.time.LocalDate
import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val PRINCIPLE_CREATED: Instant = Instant.parse("2026-10-27T12:40:00Z")
private val PRINCIPLE_TODAY: LocalDate = LocalDate.of(2026, 10, 30)

private fun principleJournal(day: LocalDate, keywords: List<String>) = Journal(
    day = day,
    createdAt = PRINCIPLE_CREATED,
    body = "",
    keywords = keywords.map { JournalKeyword(it, KeywordSource.AI, 0.8) },
)

private fun oct(day: Int): LocalDate = LocalDate.of(2026, 10, day)

private fun principleEntries(): List<Journal> = listOf(
    principleJournal(oct(10), listOf("A", "B", "C", "F")),
    principleJournal(oct(20), listOf("A", "E")),
    principleJournal(oct(25), listOf("C")),
    principleJournal(oct(30), listOf("A", "B", "D")),
)

class PrincipleTest {

    @Test
    fun principleListRanksByCountThenRecency() {
        val principles = principleEntries().principleList(today = PRINCIPLE_TODAY)

        assertEquals(listOf("A", "B", "C", "D", "E"), principles.map { it.name })
        assertEquals(3, principles[0].count)
        assertEquals(2, principles[1].count)
        assertEquals(2, principles[2].count)
    }

    @Test
    fun hiddenKeywordDropsOutAndHiddenPrincipleNamesReportsIt() {
        val preferences = PrinciplePreferences(hidden = listOf("B"))

        val principles = principleEntries().principleList(preferences, PRINCIPLE_TODAY)

        assertEquals(listOf("A", "C", "D", "E", "F"), principles.map { it.name })
        assertEquals(listOf("B"), principleEntries().hiddenPrincipleNames(preferences))
    }

    @Test
    fun pinnedKeywordStaysInListEvenWhenOutOfTopFive() {
        val preferences = PrinciplePreferences(pinned = listOf("F"))

        val principles = principleEntries().principleList(preferences, PRINCIPLE_TODAY)

        assertEquals(5, principles.size)
        val pinned = principles.first { it.name == "F" }
        assertTrue(pinned.isPinned)
    }

    @Test
    fun renamedKeywordKeepsNameButShowsNewDisplayName() {
        val preferences = PrinciplePreferences(renamed = mapOf("A" to "새 이름"))

        val principle = principleEntries().principleList(preferences, PRINCIPLE_TODAY).first { it.name == "A" }

        assertEquals("A", principle.name)
        assertEquals("새 이름", principle.displayName)
    }

    @Test
    fun storeTogglePinHideAndUndoHide() {
        val store = PrincipleStore(InMemoryPrincipleStorage())

        assertTrue(store.togglePin("A"))
        assertTrue(store.togglePin("B"))
        assertFalse(store.togglePin("C"))
        assertEquals(listOf("A", "B"), store.preferences.value.pinned)

        store.hide("A")
        assertEquals(listOf("B"), store.preferences.value.pinned)
        assertEquals(listOf("A"), store.preferences.value.hidden)
        assertEquals("A", store.pendingHide.value)

        store.undoHide()
        assertEquals(emptyList<String>(), store.preferences.value.hidden)
        assertNull(store.pendingHide.value)
    }
}
