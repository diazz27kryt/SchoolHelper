package app.netwidget

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.time.LocalDate

class AuthException(message: String) : Exception(message)
class ApiException(message: String) : Exception(message)

fun describeError(e: Exception): String = when (e) {
    is AuthException -> e.message ?: "Ошибка входа"
    is UnknownHostException -> "Не удалось найти сервер. Проверь адрес сайта."
    is IOException -> "Нет связи с сервером"
    is JSONException -> "Неожиданный ответ сервера. Проверь адрес и школу."
    else -> e.message ?: "Ошибка"
}

/**
 * Клиент неофициального веб-API «Сетевого Города» (/webapi).
 * Логика входа повторяет библиотеку netschoolapi.
 */
class NetSchoolClient(baseUrl: String) {
    private val root = baseUrl.trim().trimEnd('/')
    private val api = "$root/webapi"
    private val jar = LinkedHashMap<String, String>()
    private var token: String? = null
    private var studentId = -1
    private var yearId = -1

    var assignmentTypes: Map<Int, String> = emptyMap()
        private set

    private class Resp(val code: Int, val body: String)

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun call(
        method: String,
        path: String,
        query: Map<String, String> = emptyMap(),
        form: Map<String, String>? = null,
    ): Resp {
        val q = if (query.isEmpty()) "" else "?" + query.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }
        val conn = URL("$api/$path$q").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.instanceFollowRedirects = false
            conn.setRequestProperty("User-Agent", "NetSchoolAPI/5.0.3")
            conn.setRequestProperty("Referer", root)
            conn.setRequestProperty("Accept", "application/json")
            token?.let { conn.setRequestProperty("at", it) }
            if (jar.isNotEmpty()) {
                conn.setRequestProperty("Cookie", jar.entries.joinToString("; ") { it.key + "=" + it.value })
            }
            if (form != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                val data = form.entries.joinToString("&") { enc(it.key) + "=" + enc(it.value) }
                conn.outputStream.use { it.write(data.toByteArray(Charsets.UTF_8)) }
            } else if (method == "POST") {
                conn.doOutput = true
                conn.outputStream.close()
            }
            val code = conn.responseCode
            for ((k, v) in conn.headerFields) {
                if (k != null && k.equals("Set-Cookie", ignoreCase = true)) {
                    for (line in v) {
                        val kv = line.substringBefore(';')
                        val name = kv.substringBefore('=').trim()
                        if (name.isNotEmpty()) jar[name] = kv.substringAfter('=', "").trim()
                    }
                }
            }
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return Resp(code, body)
        } finally {
            conn.disconnect()
        }
    }

    private fun getJson(path: String, query: Map<String, String> = emptyMap()): String {
        val r = call("GET", path, query)
        if (r.code == 401) throw AuthException("Сессия недействительна, войди заново")
        if (r.code !in 200..299) throw ApiException("Сервер вернул ошибку ${r.code}")
        return r.body
    }

    private fun md5(b: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(b).joinToString("") { "%02x".format(it) }

    fun login(user: String, password: String, schoolId: Int) {
        jar.clear()
        token = null
        call("GET", "logindata")
        val metaResp = call("POST", "auth/getdata")
        if (metaResp.code !in 200..299) {
            throw ApiException("Сервер не похож на Сетевой Город (код ${metaResp.code}). Проверь адрес.")
        }
        val meta = JSONObject(metaResp.body)
        val salt = meta.getString("salt")

        val pwHash = md5(password.toByteArray(charset("windows-1251")))
        val pw2 = md5((salt + pwHash).toByteArray(Charsets.UTF_8))
        val pw = pw2.take(password.length)

        val form = LinkedHashMap<String, String>()
        form["loginType"] = "1"
        form["scid"] = schoolId.toString()
        form["un"] = user
        form["pw"] = pw
        form["pw2"] = pw2
        val keys = meta.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k != "salt") form[k] = meta.get(k).toString()
        }

        val r = call("POST", "login", form = form)
        if (r.code == 409 || r.code == 401) {
            val msg = try {
                JSONObject(r.body).str("message")
            } catch (e: Exception) {
                ""
            }
            throw AuthException(msg.ifEmpty { "Неверный логин или пароль" })
        }
        if (r.code !in 200..299) throw ApiException("Сервер вернул ошибку ${r.code}")
        val auth = JSONObject(r.body)
        if (!auth.has("at")) {
            throw AuthException(auth.str("message").ifEmpty { "Неверный логин или пароль" })
        }
        token = auth.getString("at")

        val init = JSONObject(getJson("student/diary/init"))
        val students = init.getJSONArray("students")
        studentId = students.getJSONObject(init.getInt("currentStudentId")).getInt("studentId")

        yearId = JSONObject(getJson("years/current")).getInt("id")

        val types = JSONArray(getJson("grade/assignment/types", mapOf("all" to "false")))
        assignmentTypes = types.objects().associate { it.getInt("id") to it.str("name") }
    }

    fun diary(weekStart: LocalDate): JSONObject {
        val body = getJson(
            "student/diary",
            mapOf(
                "studentId" to studentId.toString(),
                "yearId" to yearId.toString(),
                "weekStart" to weekStart.toString(),
                "weekEnd" to weekStart.plusDays(6).toString(),
            )
        )
        return JSONObject(body)
    }

    companion object {
        fun fetchSchools(baseUrl: String): List<School> {
            val c = NetSchoolClient(baseUrl)
            c.call("GET", "logindata")
            val arr = JSONArray(c.getJson("schools/search"))
            return arr.objects().map {
                School(it.getInt("id"), it.str("name").ifEmpty { it.str("shortName") })
            }.sortedBy { it.title }
        }
    }
}
