package org.steadyschool.present

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId

fun schoolDay(): LocalDate = LocalDate.now(ZoneId.of("Asia/Kolkata"))

class PresentApp : Application() {
    val preferences by lazy { SessionStore(this) }
    val api by lazy { Supabase(preferences) }
}

data class ScreenState(
    val school: School? = null,
    val today: LocalDate = schoolDay(),
    val busy: Boolean = false,
    val message: String? = null
)

class SchoolViewModel(application: Application) : AndroidViewModel(application) {
    private val app = getApplication<PresentApp>()
    private val api = app.api
    private val data = MutableStateFlow(ScreenState())
    val ui = data.asStateFlow()
    val dark = app.preferences.theme
    val configured get() = api.configured

    init {
        if (configured) perform {
            if (app.preferences.read() != null) showSchool(api.fetch())
        }
    }

    fun onResume() {
        val previous = data.value
        data.update { it.copy(today = schoolDay()) }
        if (previous.school != null && previous.school.teacher.role != "demo") refresh()
    }

    fun theme(enabled: Boolean) { viewModelScope.launch { app.preferences.setTheme(enabled) } }
    fun notice(text: String?) { data.update { it.copy(message = text) } }
    private fun showSchool(value: School?) { data.update { it.copy(school = value) } }

    private fun perform(action: suspend () -> Unit) {
        if (data.value.busy) return
        data.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            try { action() }
            catch (e: CancellationException) { throw e }
            catch (_: AccessLost) {
                showSchool(null)
                cancelReminders(app)
                notice("Sign in again. New accounts need school approval.")
            }
            catch (e: Notice) { notice(e.message) }
            catch (_: IOException) { notice("Connection interrupted. Refresh to verify any changes.") }
            catch (_: Exception) { notice("Could not complete this action. Check your school setup.") }
            finally { data.update { it.copy(busy = false) } }
        }
    }

    fun demo() = perform {
        if (configured && app.preferences.read() != null) {
            cancelReminders(app)
            api.signOut()
        }
        showSchool(sampleSchool(schoolDay()))
    }
    fun login(mail: String, password: String) = perform {
        cancelReminders(app)
        showSchool(api.signIn(mail, password))
    }
    fun register(name: String, mail: String, password: String, done: () -> Unit) = perform {
        api.register(name, mail, password)
        done()
        notice("Check your email, then ask your school to approve your account.")
    }
    fun recover(mail: String, done: () -> Unit) = perform {
        api.recover(mail)
        done()
        notice("If registered, you’ll receive a recovery code by email.")
    }
    fun reset(mail: String, code: String, password: String, done: () -> Unit) = perform {
        api.reset(mail, code, password)
        done()
        notice("Password updated. Sign in with your new password.")
    }
    fun logout() = perform {
        val demo = data.value.school?.teacher?.role == "demo"
        showSchool(null)
        cancelReminders(app)
        if (!demo) api.signOut()
    }
    fun refresh() = perform {
        if (data.value.school?.teacher?.role != "demo") showSchool(api.fetch())
        data.update { it.copy(today = schoolDay()) }
    }

    private fun change(message: String, done: () -> Unit, save: suspend (School, Boolean) -> School) = perform {
        val school = data.value.school ?: return@perform
        val next = save(school, school.teacher.role != "demo")
        showSchool(next)
        done()
        notice(message)
    }
    fun student(s: Student, done: () -> Unit) = change("Student saved", done) { school, live ->
        val edit = school.students.any { it.id == s.id }
        if (live) api.saveStudent(s, edit)
        else if (school.students.any { it.id != s.id && it.group == s.group && it.roll == s.roll })
            throw Notice("This roll number is already used in this class.")
        school.copy(students = (school.students.filterNot { it.id == s.id } + s).sortedBy { it.name })
    }
    fun mark(rows: List<Entry>, fillOnly: Boolean = false, done: () -> Unit) = change("Attendance saved", done) { school, live ->
        if (rows.isEmpty() || rows.any { it.day > schoolDay() }) throw Notice("Choose a valid date and mark.")
        if (live) {
            api.attendance(rows, fillOnly)
            if (fillOnly) return@change api.fetch()
        }
        school.withMarks(rows)
    }
    fun follow(f: FollowUp, done: () -> Unit = {}) = change("Follow-up saved", done) { school, live ->
        if (live) api.follow(f, school.followUps.any { it.id == f.id })
        school.copy(followUps = school.followUps.filterNot { it.id == f.id } + f)
    }
}
