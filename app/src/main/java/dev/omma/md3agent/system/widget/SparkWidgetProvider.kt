package dev.omma.md3agent.system.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import dev.omma.md3agent.MainActivity
import dev.omma.md3agent.R
import dev.omma.md3agent.ui.navigation.LaunchTarget

/**
 * Home-screen widget: one tap starts a new chat, the search row opens the
 * app with chat search expanded. Both go through the same [LaunchTarget]
 * intents as the quick-settings tiles, so no extra navigation state exists.
 */
class SparkWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> manager.updateAppWidget(id, views(context)) }
    }

    private fun views(context: Context): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_spark).apply {
            setOnClickPendingIntent(R.id.widget_new_chat, target(context, LaunchTarget.NEW_CHAT, REQUEST_NEW_CHAT))
            setOnClickPendingIntent(R.id.widget_search, target(context, LaunchTarget.SEARCH, REQUEST_SEARCH))
            setOnClickPendingIntent(R.id.widget_root, target(context, LaunchTarget.NEW_CHAT, REQUEST_NEW_CHAT))
        }

    private fun target(context: Context, target: LaunchTarget, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context,
            requestCode,
            MainActivity.targetIntent(context, target),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private companion object {
        const val REQUEST_NEW_CHAT = 4_201
        const val REQUEST_SEARCH = 4_202
    }
}
