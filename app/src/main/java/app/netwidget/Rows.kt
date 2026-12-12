package app.netwidget

import android.graphics.Color
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Row(val title: String, val subtitle: String, val right: String, val rightColor: Int)

object Pages {
    val NAMES = listOf("Сегодня", "Завтра", "Оценки", "Домашка")

    private val GRAY = Color.rgb(180, 188, 214)
    private val dayFmt = DateTimeFormatter.ofPattern("EE, d MMM", Locale("ru"))

    fun dateLabel(iso: String): String = try {
        LocalDate.parse(iso.take(10)).format(dayFmt)
    } catch (e: Exception) {
        iso
    }

    fun markColor(m: Int): Int = when {
        m >= 5 -> Color.rgb(76, 175, 80)
        m == 4 -> Color.rgb(156, 204, 101)
        m == 3 -> Color.rgb(255, 183, 0)
        else -> Color.rgb(244, 67, 54)
    }

    fun build(store: Store): List<Row> {
        val snap = store.snapshot ?: return emptyList()
        val today = LocalDate.now()
        return when (store.page) {
            0 -> schedule(snap, today)
            1 -> schedule(snap, today.plusDays(1))
            2 -> marks(snap)
            else -> homework(snap)
        }
    }

    private fun schedule(snap: Snapshot, day: LocalDate): List<Row> =
        snap.lessons
            .filter { it.date == day.toString() }
            .sortedWith(compareBy({ it.num }, { it.start }))
            .map {
                val title = if (it.num > 0) "${it.num}. ${it.subject}" else it.subject
                val time = if (it.start.isNotEmpty()) "${it.start}–${it.end}" else ""
                Row(title, time, it.room, GRAY)
            }

    private fun marks(snap: Snapshot): List<Row> {
        if (snap.marks.isEmpty()) return emptyList()
        val rows = ArrayList<Row>()
        val avg = snap.marks.map { it.mark }.average()
        rows.add(
            Row(
                "Средний балл",
                "по последним ${snap.marks.size} оценкам",
                String.format(Locale("ru"), "%.2f", avg),
                markColor(Math.round(avg).toInt()),
            )
        )
        for (m in snap.marks) {
            val what = m.type.ifEmpty { m.name }
            rows.add(Row(m.subject, dateLabel(m.date) + if (what.isNotEmpty()) " · $what" else "", m.mark.toString(), markColor(m.mark)))
        }
        return rows
    }

    private fun homework(snap: Snapshot): List<Row> =
        snap.homework.map { Row(it.subject, it.text, dateLabel(it.date), GRAY) }
}
