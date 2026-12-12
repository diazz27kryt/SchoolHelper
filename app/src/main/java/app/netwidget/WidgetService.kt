package app.netwidget

import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class WidgetService : RemoteViewsService() {

    override fun onGetViewFactory(intent: Intent): RemoteViewsService.RemoteViewsFactory = Factory(applicationContext)

    private class Factory(private val ctx: Context) : RemoteViewsService.RemoteViewsFactory {
        private var rows: List<Row> = emptyList()

        override fun onCreate() {}

        override fun onDataSetChanged() {
            rows = Pages.build(Store(ctx))
        }

        override fun onDestroy() {}

        override fun getCount(): Int = rows.size

        override fun getViewAt(position: Int): RemoteViews {
            val rv = RemoteViews(ctx.packageName, R.layout.widget_row)
            val r = rows.getOrNull(position) ?: return rv
            rv.setTextViewText(R.id.row_title, r.title)
            rv.setTextViewText(R.id.row_sub, r.subtitle)
            rv.setViewVisibility(R.id.row_sub, if (r.subtitle.isEmpty()) View.GONE else View.VISIBLE)
            rv.setTextViewText(R.id.row_right, r.right)
            rv.setTextColor(R.id.row_right, r.rightColor)
            return rv
        }

        override fun getLoadingView(): RemoteViews? = null

        override fun getViewTypeCount(): Int = 1

        override fun getItemId(position: Int): Long = position.toLong()

        override fun hasStableIds(): Boolean = false
    }
}
