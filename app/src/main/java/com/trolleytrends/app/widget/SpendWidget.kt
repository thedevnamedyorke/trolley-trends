package com.trolleytrends.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.trolleytrends.app.MainActivity
import com.trolleytrends.app.R
import com.trolleytrends.app.data.OrderStore
import com.trolleytrends.app.data.Spend
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Home-screen widget: this month's food spend, and the budget if one is set. */
class SpendWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        render(context, manager, ids)
    }

    companion object {
        /** Redraws every placed widget. Called when orders change. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, SpendWidget::class.java))
            if (ids.isNotEmpty()) render(context, manager, ids)
        }

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val today = LocalDate.now()
            val orders = OrderStore(context).load().filter { !it.excluded }
            val spent = Spend.inMonth(orders, today)
            val budget = context.getSharedPreferences("app", Context.MODE_PRIVATE).getLong("budgetPence", 0L)
            val fmt = NumberFormat.getCurrencyInstance(Locale.UK).apply { maximumFractionDigits = 0 }
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_spend).apply {
                setTextViewText(R.id.widget_label, today.month.getDisplayName(TextStyle.FULL, Locale.UK) + " food spend")
                setTextViewText(R.id.widget_amount, fmt.format(spent / 100.0))
                if (budget > 0) {
                    setViewVisibility(R.id.widget_bar, View.VISIBLE)
                    setProgressBar(R.id.widget_bar, 100, ((spent * 100) / budget).toInt().coerceIn(0, 100), false)
                    val left = budget - spent
                    setTextViewText(R.id.widget_sub, if (left >= 0) "${fmt.format(left / 100.0)} left of ${fmt.format(budget / 100.0)}" else "${fmt.format(-left / 100.0)} over budget")
                } else {
                    setViewVisibility(R.id.widget_bar, View.GONE)
                    setTextViewText(R.id.widget_sub, if (orders.isEmpty()) "Open to connect a shop" else "Trolley Trends")
                }
                setOnClickPendingIntent(R.id.widget_root, open)
            }
            manager.updateAppWidget(ids, views)
        }
    }
}
