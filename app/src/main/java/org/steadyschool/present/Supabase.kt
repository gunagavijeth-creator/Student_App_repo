package org.steadyschool.present

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.time.LocalDate
import javax.net.ssl.HttpsURLConnection

class Notice(message: String) : Exception(message)
class AccessLost : Exception()
private class HttpFailure(val status: Int) : Exception()
private fun json(vararg pairs: Pair<String, Any?>) = JSONObject().apply {
    pairs.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) }
}

// One client shared with the reminder worker. Refresh tokens rotate, so serialize session operations.
class Supabase(private val store: SessionStore) {
    val configured = BuildConfig.URL.isNotEmpty() && BuildConfig.KEY.isNotEmpty()
    private val lock = Mutex()
    private var access = ""
    private var expires = 0L
    private var email = ""
    private var userId = ""

    private fun request(path: String, method: String = "GET", body: Any? = null,
                        bearer: String = "", prefer: String? = null): String {
        val conn = URL(BuildConfig.URL + path).openConnection() as HttpsURLConnection
        return try {
            conn.instanceFollowRedirects = false
            conn.requestMethod = method
            conn.connectTimeout = 12000
            conn.readTimeout = 18000
            conn.setRequestProperty("apikey", BuildConfig.KEY)
            if (bearer.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $bearer")
            if (prefer != null) conn.setRequestProperty("Prefer", prefer)
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val status = conn.responseCode
            if (status !in 200..299) throw HttpFailure(status)
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }

    private suspend fun <T> execute(block: suspend () -> T) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (!configured) throw Notice("School access needs Supabase configuration. Try the demo below.")
            try { block() }
            catch (e: HttpFailure) {
                throw Notice(when (e.status) {
                    409 -> "A record with this ID or class and roll number already exists."
                    429 -> "Too many attempts. Please wait a few minutes."
                    403 -> "Your account cannot make this change. Contact your school."
                    in 500..599 -> "The school service is unavailable. Try again later."
                    else -> "Request declined. Check your details and try again."
                })
            }
        }
    }
    private suspend fun remember(response: JSONObject) {
        val user = response.getJSONObject("user")
        store.save(response.getString("refresh_token"))
        access = response.getString("access_token")
        expires = System.currentTimeMillis() + response.getLong("expires_in") * 1000
        email = user.getString("email")
        userId = user.getString("id")
    }
    private suspend fun forget() {
        access = ""
        expires = 0L
        email = ""
        userId = ""
        store.clear()
    }
    private suspend fun session() {
        if (access.isNotEmpty() && System.currentTimeMillis() < expires - 60000) return
        val refresh = store.read() ?: throw AccessLost()
        try {
            remember(JSONObject(request("/auth/v1/token?grant_type=refresh_token", "POST",
                json("refresh_token" to refresh))))
        } catch (e: HttpFailure) {
            if (e.status !in listOf(400, 401, 403)) throw e
            forget()
            throw AccessLost()
        }
    }
    suspend fun signIn(mail: String, password: String) = execute {
        val response = try {
            request("/auth/v1/token?grant_type=password", "POST", json("email" to mail, "password" to password))
        } catch (e: HttpFailure) {
            if (e.status in listOf(400, 401, 422)) throw Notice("Check your email, password and email confirmation.")
            throw e
        }
        remember(JSONObject(response))
        load()
    }
    suspend fun register(name: String, mail: String, password: String) = execute {
        val result = JSONObject(request("/auth/v1/signup", "POST",
            json("email" to mail, "password" to password, "data" to json("display_name" to name))))
        if (result.has("access_token")) revoke(result.getString("access_token"))
    }
    suspend fun recover(mail: String) = execute {
        request("/auth/v1/recover", "POST", json("email" to mail))
    }
    suspend fun reset(mail: String, code: String, password: String) = execute {
        val response = JSONObject(request("/auth/v1/verify", "POST",
            json("type" to "recovery", "email" to mail, "token" to code)))
        val temp = response.getString("access_token")
        try { request("/auth/v1/user", "PUT", json("password" to password), temp) }
        finally { revoke(temp) }
    }
    private fun revoke(token: String) {
        if (token.isNotEmpty()) runCatching { request("/auth/v1/logout?scope=local", "POST", bearer = token) }
    }
    suspend fun signOut() = withContext(Dispatchers.IO) {
        lock.withLock {
            val old = access
            forget()
            revoke(old)
        }
    }
    private fun rows(query: String): List<JSONObject> = buildList {
        while (true) {
            val result = JSONArray(request("/rest/v1/$query&limit=500&offset=$size", bearer = access))
            for (i in 0 until result.length()) add(result.getJSONObject(i))
            if (result.length() < 500) break
        }
    }
    private suspend fun profile(): Teacher {
        val row = rows("staff?select=id,display_name,role&id=eq.$userId").firstOrNull()
        if (row == null) {
            val old = access
            forget()
            revoke(old)
            throw AccessLost()
        }
        return Teacher(userId, row.getString("display_name"), email, row.getString("role"))
    }
    private suspend fun load(): School {
        val staff = profile()
        val students = rows("students?select=*&order=name,id").map {
            Student(it.getString("name"), it.getString("class_name"), it.getString("roll"),
                it.getString("id"), it.getBoolean("flagged"))
        }
        val entries = rows("attendance?select=*&order=day.desc,student_id").map {
            Entry(it.getString("student_id"), LocalDate.parse(it.getString("day")), Mark.valueOf(it.getString("mark")))
        }
        val notes = rows("follow_ups?select=*&order=due,id").map {
            FollowUp(it.getString("student_id"), it.getString("method"), it.getString("note"),
                LocalDate.parse(it.getString("due")), LocalDate.parse(it.getString("logged")),
                if (it.isNull("closed")) null else LocalDate.parse(it.getString("closed")), it.getString("id"))
        }
        return School(staff, students, entries, notes)
    }
    private suspend fun <T> authorized(block: suspend () -> T) = execute {
        session()
        try { block() } catch (e: HttpFailure) {
            if (e.status != 401) throw e
            forget()
            throw AccessLost()
        }
    }
    suspend fun fetch() = authorized { load() }
    suspend fun hasDeadlines(day: LocalDate) = authorized {
        rows("follow_ups?select=id&closed=is.null&due=lte.$day&order=id").isNotEmpty()
    }
    private fun patch(table: String, id: String, data: JSONObject) {
        val result = request("/rest/v1/$table?id=eq.$id", "PATCH", data, access, "return=representation")
        if (JSONArray(result).length() != 1) throw AccessLost()
    }
    suspend fun saveStudent(s: Student, edit: Boolean) = authorized {
        val data = json("name" to s.name, "class_name" to s.group, "roll" to s.roll, "flagged" to s.flagged)
        if (edit) patch("students", s.id, data)
        else request("/rest/v1/students", "POST", data.put("id", s.id), access)
        Unit
    }
    suspend fun attendance(entries: List<Entry>, fillOnly: Boolean) = authorized {
        val data = JSONArray()
        entries.forEach { data.put(json("student_id" to it.student, "day" to it.day.toString(), "mark" to it.mark.name)) }
        request("/rest/v1/attendance?on_conflict=student_id,day", "POST", data, access, if (fillOnly) "resolution=ignore-duplicates" else "resolution=merge-duplicates")
        Unit
    }
    suspend fun follow(f: FollowUp, edit: Boolean) = authorized {
        if (edit) patch("follow_ups", f.id, json("closed" to f.closed?.toString()))
        else request("/rest/v1/follow_ups", "POST", json("id" to f.id, "student_id" to f.student,
            "method" to f.method, "note" to f.note, "due" to f.due.toString()), access)
        Unit
    }
}
