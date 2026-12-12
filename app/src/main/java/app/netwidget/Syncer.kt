package app.netwidget

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate

object Syncer {

    /** Загружает дневник за 3 недели и сохраняет снимок. Возвращает текст ошибки или null. */
    @Synchronized
    fun sync(ctx: Context): String? {
        val store = Store(ctx)
        val creds = store.credentials ?: return null
        store.syncing = true
        var error: String? = null
        try {
            val client = NetSchoolClient(creds.url)
            client.login(creds.user, creds.password, creds.schoolId)

            val today = LocalDate.now()
            val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
            val lessons = ArrayList<Lesson>()
            val marks = ArrayList<Mark>()
            val homework = ArrayList<Homework>()
            for (w in -1..1) {
                val diary = client.diary(monday.plusWeeks(w.toLong()))
                parseWeek(diary, client.assignmentTypes, today, lessons, marks, homework)
            }

            store.snapshot = Snapshot(
                System.currentTimeMillis(),
                lessons,
                marks.filter { it.date <= today.toString() }.sortedByDescending { it.date }.take(40),
                homework.distinct().sortedBy { it.date },
            )
        } catch (e: Exception) {
            error = describeError(e)
        } finally {
            store.lastError = error ?: ""
            store.syncing = false
        }
        return error
    }

    private fun parseWeek(
        diary: JSONObject,
        types: Map<Int, String>,
        today: LocalDate,
        lessons: MutableList<Lesson>,
        marks: MutableList<Mark>,
        homework: MutableList<Homework>,
    ) {
        val days = diary.optJSONArray("weekDays") ?: return
        val todayStr = today.toString()
        for (d in days.objects()) {
            val date = d.str("date").take(10)
            val dayLessons = d.optJSONArray("lessons") ?: continue
            for (l in dayLessons.objects()) {
                val subject = l.str("subjectName")
                lessons.add(
                    Lesson(date, l.optInt("number"), l.str("startTime"), l.str("endTime"), subject, l.str("room"))
                )
                val assignments = l.optJSONArray("assignments") ?: continue
                for (a in assignments.objects()) {
                    val typeName = types[a.optInt("typeId")] ?: ""
                    val name = a.str("assignmentName")
                    val markValue = when (val m = a.opt("mark")) {
                        is JSONObject -> if (m.isNull("mark")) 0 else m.optInt("mark")
                        is Number -> m.toInt()
                        else -> 0
                    }
                    if (markValue > 0) {
                        marks.add(Mark(date, subject, typeName, name, markValue))
                    }
                    if (typeName.contains("домаш", ignoreCase = true) && name.isNotBlank() && date >= todayStr) {
                        homework.add(Homework(date, subject, name))
                    }
                }
            }
        }
    }
}
