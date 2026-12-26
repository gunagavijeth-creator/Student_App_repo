package org.steadyschool.present

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ReviewTest {
    private val day = LocalDate.of(2026, 11, 23)
    private val student = Student("Test", "8 A", "1")
    private fun rows(pattern: String) = pattern.mapIndexed { i, c ->
        Entry(student.id, day.minusDays(i.toLong()), when (c) {
            'P' -> Mark.PRESENT
            'A' -> Mark.ABSENT
            else -> Mark.EXCUSED
        })
    }
    private fun review(pattern: String) = student.review(rows(pattern), day)

    @Test fun unmarkedAndExcusedAreNeutral() {
        assertNull(review("").percent)
        assertNull(review("EEE").percent)
        assertFalse(review("AAEA").flagged)
        assertEquals(100, review("PEP").percent)
    }
    @Test fun distinctTriggers() {
        assertTrue(review("AAA").flagged)
        assertFalse(review("AAPP").flagged)
        assertTrue(review("AAPPP").flagged)
        assertFalse(review("AAPPPPPP").flagged)
        assertTrue(student.copy(flagged = true).review(emptyList(), day).flagged)
    }
    @Test fun onlyLatestTwentyRecordedDaysCount() {
        assertEquals(100, review("P".repeat(20) + "AAAA").percent)
        assertEquals(20, review("P".repeat(21)).lessons)
    }
    @Test fun futureAndUnrelatedMarksAreIgnored() {
        val other = rows("AAA").map { it.copy(student = "other") }
        assertNull(student.review(other + Entry(student.id, day.plusDays(1), Mark.ABSENT), day).percent)
    }
    @Test fun editingReplacesOneDateOnly() {
        val school = sampleSchool(day).copy(entries = rows("AAP")).withMarks(rows("P"))
        assertEquals(3, school.entries.size)
        assertEquals(66, student.review(school.entries, day).percent)
    }
    @Test fun trendOmitsExcusedDaysAndSortsOldestFirst() {
        val trend = sampleSchool(day).copy(entries = rows("PAEAPPPPPP")).trend(day)
        assertEquals(7, trend.size)
        assertEquals(day to 100, trend.last())
        assertTrue(trend.zipWithNext().all { it.first.first < it.second.first })
    }
    @Test fun dueExcludesCompletedAndUpcoming() {
        val school = sampleSchool(day)
        val overdue = school.followUps.first().copy(due = day.minusDays(2))
        val changed = school.copy(followUps = school.followUps + overdue + overdue.copy(closed = day))
        assertEquals(2, changed.due(day).size)
    }
}
