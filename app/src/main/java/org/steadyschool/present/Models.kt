package org.steadyschool.present

import java.time.LocalDate
import java.util.UUID

data class Teacher(val id: String, val name: String, val email: String, val role: String)
data class Student(
    val name: String, val group: String, val roll: String,
    val id: String = UUID.randomUUID().toString(), val flagged: Boolean = false
)
enum class Mark(val label: String) { PRESENT("Present"), ABSENT("Absent"), EXCUSED("Excused") }
data class Entry(val student: String, val day: LocalDate, val mark: Mark)
data class FollowUp(
    val student: String, val method: String, val note: String, val due: LocalDate,
    val logged: LocalDate = LocalDate.now(), val closed: LocalDate? = null,
    val id: String = UUID.randomUUID().toString()
)
data class Review(val percent: Int?, val reason: String?, val lessons: Int) {
    val flagged get() = reason != null
}

fun Student.review(entries: List<Entry>, today: LocalDate): Review {
    val recent = entries.filter { it.student == id && it.day <= today }
        .sortedByDescending { it.day }.take(20)
    val lessons = recent.filter { it.mark != Mark.EXCUSED }
    val attended = lessons.count { it.mark == Mark.PRESENT }
    val rate = if (lessons.isEmpty()) null else 100 * attended / lessons.size
    val reason = when {
        recent.takeWhile { it.mark == Mark.ABSENT }.size >= 3 -> "3+ consecutive absences"
        lessons.size >= 5 && attended * 4 < lessons.size * 3 -> "Attendance below 75%"
        flagged -> "Flagged by teacher"
        else -> null
    }
    return Review(rate, reason, lessons.size)
}

data class School(
    val teacher: Teacher,
    val students: List<Student> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val followUps: List<FollowUp> = emptyList()
) {
    val byStudent by lazy { entries.groupBy { it.student } }
    fun trend(today: LocalDate) = entries.filter { it.day <= today && it.mark != Mark.EXCUSED }
        .groupBy { it.day }.toSortedMap().entries.toList().takeLast(7).map { (day, list) ->
            day to (100 * list.count { it.mark == Mark.PRESENT } / list.size)
        }
    fun due(today: LocalDate) = followUps.filter { it.closed == null && it.due <= today }
    fun withMarks(changes: List<Entry>): School {
        val rows = (entries + changes).associateBy { it.student to it.day }
        return copy(entries = rows.values.toList())
    }
}

fun sampleSchool(today: LocalDate): School {
    val students = listOf("Anaya Rao", "Diya Shah", "Kabir Ali", "Meera Nair", "Nisha Das",
        "Rohan Jain", "Sana Roy", "Vivan Patil", "Yash Sen", "Zoya Khan").mapIndexed { i, name ->
        Student(name, if (i < 6) "8 A" else "8 B", (101 + i).toString())
    }
    val days = generateSequence(today.minusDays(1)) { it.minusDays(1) }
        .filter { it.dayOfWeek.value < 6 }.take(10).toList()
    val entries = students.flatMapIndexed { i, student ->
        days.mapIndexed { j, day ->
            val absent = (i == 2 && j < 3) || (i == 6 && j % 3 == 0) || (i + 3*j) % 13 == 1
            Entry(student.id, day, if (absent) Mark.ABSENT else Mark.PRESENT)
        } + if (i < 7) listOf(Entry(student.id, today, if (i == 2) Mark.ABSENT else Mark.PRESENT)) else emptyList()
    }
    return School(Teacher("demo", "Asha Rao", "demo@example.org", "demo"), students, entries, listOf(
        FollowUp(students[2].id, "Phone call", "Guardian requested a call after school.", today, days[1]),
        FollowUp(students[6].id, "Meeting", "Check whether transport arrangements have improved.", today.plusDays(2), days[0])
    ))
}
