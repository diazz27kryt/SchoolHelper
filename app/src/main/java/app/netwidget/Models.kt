package app.netwidget

import org.json.JSONArray
import org.json.JSONObject

data class Lesson(
    val date: String,
    val num: Int,
    val start: String,
    val end: String,
    val subject: String,
    val room: String,
)

data class Mark(
    val date: String,
    val subject: String,
    val type: String,
    val name: String,
    val mark: Int,
)

data class Homework(
    val date: String,
    val subject: String,
    val text: String,
)

data class School(val id: Int, val title: String)

fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key, "")

fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }

/** Всё, что показывает виджет. Хранится в памяти телефона, чтобы виджет работал без сети. */
data class Snapshot(
    val updated: Long,
    val lessons: List<Lesson>,
    val marks: List<Mark>,
    val homework: List<Homework>,
) {
    fun toJson(): String {
        val o = JSONObject()
        o.put("updated", updated)
        o.put("lessons", JSONArray().also { a ->
            lessons.forEach {
                a.put(
                    JSONObject().put("date", it.date).put("num", it.num).put("start", it.start)
                        .put("end", it.end).put("subject", it.subject).put("room", it.room)
                )
            }
        })
        o.put("marks", JSONArray().also { a ->
            marks.forEach {
                a.put(
                    JSONObject().put("date", it.date).put("subject", it.subject).put("type", it.type)
                        .put("name", it.name).put("mark", it.mark)
                )
            }
        })
        o.put("homework", JSONArray().also { a ->
            homework.forEach {
                a.put(JSONObject().put("date", it.date).put("subject", it.subject).put("text", it.text))
            }
        })
        return o.toString()
    }

    companion object {
        fun fromJson(s: String): Snapshot? = try {
            val o = JSONObject(s)
            Snapshot(
                o.getLong("updated"),
                o.getJSONArray("lessons").objects().map {
                    Lesson(
                        it.str("date"), it.optInt("num"), it.str("start"),
                        it.str("end"), it.str("subject"), it.str("room")
                    )
                },
                o.getJSONArray("marks").objects().map {
                    Mark(it.str("date"), it.str("subject"), it.str("type"), it.str("name"), it.optInt("mark"))
                },
                o.getJSONArray("homework").objects().map {
                    Homework(it.str("date"), it.str("subject"), it.str("text"))
                },
            )
        } catch (e: Exception) {
            null
        }
    }
}
