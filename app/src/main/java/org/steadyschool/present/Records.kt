package org.steadyschool.present

import android.app.DatePickerDialog
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalDate
import java.time.ZoneId

@Composable
private fun DateField(label: String, day: LocalDate, latest: LocalDate? = null, changed: (LocalDate) -> Unit) {
    val context = LocalContext.current
    OutlinedButton({
        DatePickerDialog(context, { _, year, month, date ->
            changed(LocalDate.of(year, month + 1, date))
        }, day.year, day.monthValue - 1, day.dayOfMonth).apply {
            if (latest != null) datePicker.maxDate = latest.atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.show()
    }, Modifier.fillMaxWidth(), shape = compact) {
        Text("$label · ${day.label("EEE, d MMM yyyy")}")
    }
}

@Composable
fun RollCall(roster: List<Student>, school: School, state: ScreenState, vm: SchoolViewModel) {
    var date by rememberSaveable(state.today) { mutableLongStateOf(state.today.toEpochDay()) }
    val day = LocalDate.ofEpochDay(date)
    val marks = remember(school, day) { school.entries.filter { it.day == day }.associate { it.student to it.mark } }
    val unmarked = roster.filterNot { marks.containsKey(it.id) }
    var confirm by remember { mutableStateOf(false) }
    val busy = state.busy
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            DateField("Roll", day, state.today) { date = it.toEpochDay() }
            Heading("${roster.size - unmarked.size} of ${roster.size} marked")
            Hint("Tap a status to save it. Tap a different status to correct a record.")
            Action("Mark remaining present (${unmarked.size})", !busy && unmarked.isNotEmpty()) { confirm = true }
        }
        roster.forEach { s ->
            key(s.id) {
                Panel {
                    Text(s.name, fontWeight = FontWeight.SemiBold)
                    Hint("${s.group}  ·  #${s.roll}  ·  ${marks[s.id]?.label ?: "Unmarked"}")
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Mark.entries.forEach { mark ->
                            val color = when (mark) {
                                Mark.PRESENT -> good
                                Mark.ABSENT -> colors.error
                                Mark.EXCUSED -> amber
                            }
                            val chosen = marks[s.id] == mark
                            Surface(onClick = { if (!chosen) vm.mark(listOf(Entry(s.id, day, mark))) {} },
                                enabled = !busy, modifier = Modifier.weight(1f), shape = compact,
                                color = if (chosen) color.copy(.16f) else colors.background,
                                border = BorderStroke(1.dp, if (chosen) color else colors.outlineVariant)) {
                                Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                                    Text(mark.label, color = if (chosen) color else colors.onSurfaceVariant,
                                        fontSize = 13.sp, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Heading("Confirm attendance") },
        text = { Text("Mark ${unmarked.size} unmarked students present for ${day.label("d MMM yyyy")}? Existing marks will stay unchanged.") },
        confirmButton = { TextButton({
            confirm = false
            vm.mark(unmarked.map { Entry(it.id, day, Mark.PRESENT) }, fillOnly = true) {}
        }, enabled = !busy) { Text("Mark present") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}

@Composable
fun StudentForm(s: Student?, busy: Boolean, save: (Student) -> Unit) {
    var name by remember { mutableStateOf(s?.name.orEmpty()) }
    var group by remember { mutableStateOf(s?.group.orEmpty()) }
    var roll by remember { mutableStateOf(s?.roll.orEmpty()) }
    var flag by remember { mutableStateOf(s?.flagged == true) }
    Heading(if (s == null) "Add student" else "Edit student")
    Field(name, "Student name") { name = it }
    Field(group, "Class and section", 40) { group = it }
    Field(roll, "Roll number", 30) { roll = it }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(flag, { flag = it })
        Text("Flag for teacher review")
    }
    Hint("Attendance rules can also flag this student automatically.")
    Action("Save student", !busy && name.isNotBlank() && group.isNotBlank() && roll.isNotBlank()) {
        val student = s ?: Student(name.trim(), group.trim(), roll.trim())
        save(student.copy(name = name.trim(), group = group.trim(), roll = roll.trim(), flagged = flag))
    }
}

@Composable
fun StudentDetail(s: Student, school: School, review: Review, state: ScreenState, vm: SchoolViewModel,
                  edit: () -> Unit, follow: () -> Unit) {
    Heading(s.name)
    Hint("Class ${s.group}  ·  Roll ${s.roll}")
    BadgeLabel(review.reason ?: "No current flag", if (review.flagged) amber else good)
    Text("${review.percent?.let { "$it%" } ?: "—"} attendance · ${review.lessons} counted days")
    Hint("Based on the latest 20 recorded days. Excused marks are excluded.")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Teacher flag", Modifier.weight(1f))
        Switch(s.flagged, { vm.student(s.copy(flagged = it)) {} }, enabled = !state.busy)
    }
    TextButton(edit, enabled = !state.busy) { Text("Edit student details") }
    Action("Record a follow-up", !state.busy, follow)
    HorizontalDivider()
    Heading("Recent attendance")
    val marks = school.byStudent[s.id].orEmpty().sortedByDescending { it.day }.take(20)
    if (marks.isEmpty()) Hint("No attendance recorded.")
    marks.forEach { entry ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Hint(entry.day.label("EEE, d MMM yyyy"))
            Hint(entry.mark.label, when (entry.mark) {
                Mark.ABSENT -> colors.error
                Mark.PRESENT -> good
                Mark.EXCUSED -> amber
            })
        }
    }
    HorizontalDivider()
    Heading("Follow-up history")
    val notes = school.followUps.filter { it.student == s.id }.sortedByDescending { it.logged }
    if (notes.isEmpty()) Hint("No follow-ups recorded.")
    notes.forEach { f -> NoteCard(s, f, state.today, vm, state.busy) }
}

@Composable
fun FollowForm(roster: List<Student>, selected: Student?, today: LocalDate, busy: Boolean, save: (FollowUp) -> Unit) {
    var student by remember { mutableStateOf(selected) }
    var search by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(today) }
    var method by remember { mutableStateOf("Phone call") }
    Heading("Record a follow-up")
    val target = student
    if (target == null) {
        Field(search, "Find student by name or roll") { search = it }
        val results = roster.filter { it.name.contains(search, true) || it.roll.contains(search, true) }
        if (results.isEmpty()) Hint("No matching students.")
        results.take(12).forEach { s ->
            TextButton({ student = s }) { Text("${s.name}  ·  ${s.group}  #${s.roll}") }
        }
        if (results.size > 12) Hint("Keep typing to narrow the list.")
    } else {
        Text("${target.name}  ·  ${target.group}  #${target.roll}")
        if (selected == null) TextButton({ student = null }) { Text("Change student") }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Phone call", "Meeting", "Home visit", "Other").forEach {
                FilterChip(method == it, { method = it }, { Text(it) })
            }
        }
        Field(note, "Outcome and next step", 1500, multi = true) { note = it }
        Hint("Include only what the next teacher needs to know.")
        DateField("Next check-in", due) { due = it }
        if (due < today) Hint("Choose today or a future date.", colors.error)
        Action("Save follow-up", note.isNotBlank() && !busy && due >= today) {
            save(FollowUp(target.id, method, note.trim(), due, logged = today))
        }
    }
}

@Composable
fun NoteCard(s: Student, f: FollowUp, today: LocalDate, vm: SchoolViewModel, busy: Boolean, open: (() -> Unit)? = null) {
    Panel {
        if (open != null) TextButton(open, contentPadding = PaddingValues(0.dp)) { Text("${s.name} · ${s.group}  #${s.roll}") }
        Hint("${f.method}  ·  Logged ${f.logged.label("d MMM yyyy")}")
        Text(f.note)
        BadgeLabel(when {
            f.closed != null -> "Completed ${f.closed.label("d MMM yyyy")}"
            f.due == today -> "Due today"
            f.due < today -> "Overdue · ${f.due.label("d MMM yyyy")}"
            else -> "Next check-in · ${f.due.label("d MMM yyyy")}"
        }, when {
            f.closed != null -> good
            f.due < today -> colors.error
            f.due == today -> amber
            else -> colors.primary
        })
        OutlinedButton({ vm.follow(f.copy(closed = if (f.closed == null) today else null)) }, enabled = !busy) {
            Text(if (f.closed == null) "Mark complete" else "Reopen")
        }
    }
}
