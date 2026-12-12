package app.netwidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class NetSchoolWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) render(context, manager, id)
        manager.notifyAppWidgetViewDataChanged(ids, R.id.list)
        SyncWorker.enqueueNow(context)
    }

    override fun onEnabled(context: Context) {
        SyncWorker.schedulePeriodic(context)
    }

    override fun onDisabled(context: Context) {
        SyncWorker.cancelPeriodic(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PREV -> shift(context, -1)
            ACTION_NEXT -> shift(context, 1)
            ACTION_REFRESH -> {
                Store(context).syncing = true
                refreshAll(context)
                SyncWorker.enqueueNow(context)
            }
        }
    }

    private fun shift(context: Context, delta: Int) {
        val store = Store(context)
        val n = Pages.NAMES.size
        store.page = (store.page + delta + n) % n
        refreshAll(context)
    }

    companion object {
        const val ACTION_PREV = "app.netwidget.PREV"
        const val ACTION_NEXT = "app.netwidget.NEXT"
        const val ACTION_REFRESH = "app.netwidget.REFRESH"

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, NetSchoolWidget::class.java))
            if (ids.isEmpty()) return
            for (id in ids) render(context, mgr, id)
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.list)
        }

        private fun action(context: Context, action: String, code: Int): PendingIntent {
            val i = Intent(context, NetSchoolWidget::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun render(context: Context, mgr: AppWidgetManager, id: Int) {
            val store = Store(context)
            val page = store.page.coerceIn(0, Pages.NAMES.size - 1)
            val snap = store.snapshot
            val hasCreds = store.credentials != null
            val rv = RemoteViews(context.packageName, R.layout.widget_main)

            var title = Pages.NAMES[page]
            if (page == 0) title += " · " + Pages.dateLabel(LocalDate.now().toString())
            if (page == 1) title += " · " + Pages.dateLabel(LocalDate.now().plusDays(1).toString())
            rv.setTextViewText(R.id.title, title)

            rv.setTextViewText(
                R.id.dots,
                Pages.NAMES.indices.joinToString(" ") { if (it == page) "●" else "○" }
            )

            val status = when {
                !hasCreds -> "Не выполнен вход"
                store.syncing -> "Обновляю…"
                store.lastError.isNotEmpty() -> store.lastError
                snap != null -> "Обновлено " + Instant.ofEpochMilli(snap.updated)
                    .atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))
                else -> "Загрузка…"
            }
            rv.setTextViewText(R.id.status, status)

            val empty = when {
                !hasCreds -> "Открой приложение и войди"
                snap == null -> "Загружаю данные…"
                else -> when (page) {
                    0 -> "Сегодня уроков нет"
                    1 -> "Завтра уроков нет"
                    2 -> "Оценок за последние недели нет"
                    else -> "Домашки нет"
                }
            }
            rv.setTextViewText(R.id.empty, empty)

            val svc = Intent(context, WidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                data = Uri.parse(toUri(Intent.URI_INTENT_SCHEME))
            }
            rv.setRemoteAdapter(R.id.list, svc)
            rv.setEmptyView(R.id.list, R.id.empty)

            rv.setOnClickPendingIntent(R.id.btn_prev, action(context, ACTION_PREV, 1))
            rv.setOnClickPendingIntent(R.id.btn_next, action(context, ACTION_NEXT, 2))
            rv.setOnClickPendingIntent(R.id.btn_refresh, action(context, ACTION_REFRESH, 3))
            rv.setOnClickPendingIntent(
                R.id.title,
                PendingIntent.getActivity(
                    context, 4, Intent(context, LoginActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
            )

            mgr.updateAppWidget(id, rv)
        }
    }
}
