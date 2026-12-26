package org.steadyschool.present

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Workspace(page: Page, go: (Page) -> Unit, school: School, state: ScreenState, vm: SchoolViewModel, dark: Boolean) {
    val today = state.today
    var query by remember { mutableStateOf("") }
    var group by remember { mutableStateOf<String?>(null) }
    var flagged by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf("") }
    var selection by remember { mutableStateOf<String?>(null) }
    val selected = school.students.find { it.id == selection }
    val reviews = remember(school, today) {
        school.students.associate { it.id to it.review(school.byStudent[it.id].orEmpty(), today) }
    }
    val flaggedStudents = school.students.filter { reviews.getValue(it.id).flagged }
    val classes = school.students.map { it.group }.distinct().sorted()
    val roster = school.students.filter { group == null || it.group == group }
    val inspect: (Student) -> Unit = { selection = it.id; sheet = "detail" }
    val dismiss: () -> Unit = { sheet = ""; selection = null }
    val profile = school.teacher
    val demo = profile.role == "demo"
    val listState = rememberLazyListState()

    Surface(color = colors.background) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.widthIn(max = 820.dp).fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Brand()
                if (demo) {
                    Spacer(Modifier.width(10.dp))
                    BadgeLabel("Demo", colors.primary)
                }
                Spacer(Modifier.weight(1f))
                if (!demo) IconButton({ vm.refresh() }, Modifier.semantics { contentDescription = "Refresh records" }, enabled = !state.busy) {
                    Text("↻", fontSize = 26.sp, color = colors.primary)
                }
                Surface(onClick = { go(Page.Profile) }, modifier = Modifier.semantics { contentDescription = "Teacher profile" }, shape = CircleShape, color = colors.primaryContainer) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        Text(profile.name.take(1).uppercase(), fontWeight = FontWeight.Bold)
                    }
                }
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f).widthIn(max = 820.dp).fillMaxWidth(),
                contentPadding = PaddingValues(18.dp, 10.dp, 18.dp, 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Text(if (page == Page.Home) "Hello, " + profile.name.substringBefore(" ") else page.title,
                        fontSize = 29.sp, lineHeight = 35.sp, letterSpacing = (-.8).sp, fontWeight = FontWeight.Bold)
                    Hint(today.label("EEEE, d MMMM yyyy"))
                }
                when (page) {
                    Page.Home -> {
                        item { Summary(school, today) { go(Page.Roll) } }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Metric("Need review", flaggedStudents.size, amber, Modifier.weight(1f)) {
                                    flagged = true
                                    group = null
                                    query = ""
                                    go(Page.Students)
                                }
                                Metric("Due today or earlier", school.due(today).size, colors.error, Modifier.weight(1f)) {
                                    go(Page.Follow)
                                }
                            }
                        }
                        item { Trend(school, today) }
                        item { Heading("Students to review") }
                        if (flaggedStudents.isEmpty()) item {
                            Hint(if (school.students.isEmpty()) "Add your first student under Students." else "No current attendance flags.")
                        }
                        items(flaggedStudents, key = { it.id }) { s -> StudentRow(s, reviews.getValue(s.id), inspect) }
                    }
                    Page.Students, Page.Roll -> {
                        if (page == Page.Students) item {
                            Action("＋  Add student") { selection = null; sheet = "student" }
                            Spacer(Modifier.height(10.dp))
                            Field(query, "Search name or roll number") { query = it }
                            FilterChip(flagged, { flagged = !flagged }, { Text("Needs review · ${flaggedStudents.size}") })
                        }
                        if (classes.isNotEmpty()) item {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(group == null, { group = null }, { Text("All classes") })
                                classes.forEach { name -> FilterChip(group == name, { group = name }, { Text(name) }) }
                            }
                        }
                        if (page == Page.Roll) {
                            if (roster.isEmpty()) item { Hint("Add a student in Students to start taking roll.") }
                            else item { RollCall(roster, school, state, vm) }
                        } else {
                            val results = roster.filter { (it.name.contains(query.trim(), true) || it.roll.contains(query.trim(), true))
                                && (!flagged || reviews.getValue(it.id).flagged) }
                            if (results.isEmpty()) item { Hint("No matching students.") }
                            items(results, key = { it.id }) { s -> StudentRow(s, reviews.getValue(s.id), inspect) }
                        }
                    }
                    Page.Follow -> {
                        item { Action("＋  Record a follow-up", school.students.isNotEmpty()) { selection = null; sheet = "note" } }
                        if (school.students.isEmpty()) item { Hint("Add students before recording follow-ups.") }
                        val names = school.students.associateBy { it.id }
                        val groups = school.followUps.groupBy {
                            when {
                                it.closed != null -> "Completed"
                                it.due <= today -> "Due now"
                                else -> "Upcoming"
                            }
                        }
                        for (section in listOf("Due now", "Upcoming", "Completed")) {
                            val rows = groups[section].orEmpty().sortedBy { it.due }
                            item { Heading("$section · ${rows.size}") }
                            if (rows.isEmpty()) item { Hint("No follow-ups here.") }
                            items(rows, key = { it.id }) { f ->
                                names[f.student]?.let { student ->
                                    NoteCard(student, f, today, vm, state.busy) { inspect(student) }
                                }
                            }
                        }
                    }
                    Page.Profile -> {
                        item {
                            Panel {
                                Heading(profile.name)
                                Hint(profile.email)
                                BadgeLabel(profile.role.replaceFirstChar { it.uppercase() }, colors.primary)
                                if (demo) Hint("Fictional class. Your changes last until sign-out or app restart. Never enter real student information here.")
                                HorizontalDivider()
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Dark theme", Modifier.weight(1f))
                                    Switch(dark, vm::theme)
                                }
                                if (!demo) ReminderOption()
                            }
                        }
                        item {
                            Panel {
                                Heading("How review flags work")
                                Hint("Review the last 20 recorded days. Three consecutive absences trigger a flag. So does attendance below 75% after at least five counted days.")
                                Hint("Excused days break an absence streak and are excluded from the percentage. Unmarked days are ignored. You can also flag a student yourself.")
                                Hint("These signals prompt a conversation. They don’t establish why a student missed school.")
                            }
                        }
                        item { Action(if (demo) "Exit demo" else "Sign out", !state.busy, vm::logout) }
                    }
                }
            }
            NavigationBar(containerColor = colors.surface, windowInsets = WindowInsets(0)) {
                Page.entries.filter { it != Page.Profile }.forEach { tab ->
                    NavigationBarItem(page == tab, { go(tab) }, icon = {
                        Glyph(tab.path, if (tab == page) colors.primary else colors.onSurfaceVariant)
                    }, label = { Text(tab.title, fontSize = 11.sp, maxLines = 1) })
                }
            }
        }
    }
    if (sheet.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { if (!state.busy) dismiss() }, containerColor = colors.surface,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            key(sheet, selection) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(22.dp).imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    when (sheet) {
                        "student" -> StudentForm(selected, state.busy) { s ->
                            vm.student(s) { group = null; query = ""; flagged = false; dismiss() }
                        }
                        "note" -> FollowForm(school.students, selected, today, state.busy) { f -> vm.follow(f, dismiss) }
                        "detail" -> if (selected != null) {
                            StudentDetail(selected, school, reviews.getValue(selected.id), state, vm,
                                { sheet = "student" }, { sheet = "note" })
                        }
                    }
                    state.message?.let { Hint(it, colors.error) }
                    TextButton(dismiss, enabled = !state.busy) { Text("Close") }
                }
            }
        }
    }
}

@Composable
fun BadgeLabel(label: String, tint: Color) {
    Surface(color = tint.copy(alpha = .11f), shape = compact) {
        Text(label, Modifier.padding(horizontal = 10.dp, vertical = 5.dp), color = tint, fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold, lineHeight = 16.sp)
    }
}

@Composable
private fun Summary(school: School, today: LocalDate, roll: () -> Unit) {
    val rows = school.entries.filter { it.day == today }
    val total = school.students.size
    val marked = rows.size
    val present = rows.count { it.mark == Mark.PRESENT }
    val absent = rows.count { it.mark == Mark.ABSENT }
    val excused = marked - present - absent
    val progress by animateFloatAsState(if (total == 0) 0f else marked.toFloat() / total, label = "Roll progress")
    Box(Modifier.fillMaxWidth().clip(round).background(Brush.linearGradient(listOf(Navy, Color(0xFF20488C))))) {
        Canvas(Modifier.matchParentSize()) {
            for (r in 1..4) drawCircle(Color.White.copy(.055f), (r * 26 + 32).dp.toPx(),
                androidx.compose.ui.geometry.Offset(size.width * .89f, size.height * .3f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("TODAY’S ATTENDANCE", color = Color(0xFFCEDFFF), fontSize = 12.sp, letterSpacing = 1.5.sp)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("$present", fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 50.sp, color = Color.White)
                Text("present today\n$total students", color = Color.White, fontSize = 15.sp, lineHeight = 21.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Hint("$absent absent", Color(0xFFFFBFC3))
                Hint("$excused excused", Color(0xFFFFD68F))
                Hint("${total - marked} unmarked", Color.White)
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                color = Color(0xFF75E2BE), trackColor = Color.White.copy(.17f), gapSize = 0.dp, drawStopIndicator = {})
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Hint("$marked / $total marked", Color(0xFFDFE9FF))
                Spacer(Modifier.weight(1f))
                Button(roll, colors = ButtonDefaults.buttonColors(Color.White, Navy), shape = compact) {
                    Text(if (marked == total && total > 0) "Edit roll" else "Take roll  →")
                }
            }
        }
    }
}

@Composable
private fun Metric(label: String, count: Int, tone: Color, modifier: Modifier, click: () -> Unit) {
    Surface(onClick = click, modifier = modifier, shape = round, shadowElevation = 1.dp) {
        Column(Modifier.padding(16.dp).heightIn(min = 75.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(count.toString(), Modifier.weight(1f), color = tone, fontWeight = FontWeight.Bold, fontSize = 27.sp)
                Text("↗", color = colors.onSurfaceVariant)
            }
            Hint(label)
        }
    }
}

@Composable
private fun Trend(school: School, today: LocalDate) {
    val trend = remember(school, today) { school.trend(today) }
    Panel {
        Heading("Attendance trend")
        if (trend.isEmpty()) Hint("Mark attendance to see your class trend.")
        else {
            Hint("Last ${trend.size} recorded days · present ÷ (present + absent)")
            Plot(trend.map { it.second })
            Row(Modifier.fillMaxWidth()) {
                trend.forEach { (day, value) ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$value%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(day.label("d/M"), fontSize = 10.sp, color = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
fun StudentRow(s: Student, review: Review, open: (Student) -> Unit) {
    Surface({ open(s) }, Modifier.fillMaxWidth(), shape = compact) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                Text(s.name.split(" ").filter { it.isNotEmpty() }.take(2).joinToString("") { it.take(1) }.uppercase(),
                    color = colors.onPrimaryContainer, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f)) {
                Text(s.name, fontWeight = FontWeight.SemiBold)
                Hint("${s.group}  ·  #${s.roll}")
                review.reason?.let { Hint(it, amber) }
            }
            BadgeLabel(review.percent?.let { "$it%" } ?: "—", if (review.flagged) amber else colors.primary)
        }
    }
}
