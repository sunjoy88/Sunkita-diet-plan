package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.ClinicalEngine
import com.example.data.db.SunkitaDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RecentPlansWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, RecentPlansWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        updateWidgets(context, manager, ids)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.example.widget.ACTION_REFRESH_RECENT_PLANS"
        const val EXTRA_PATIENT_PLAN_ID = "patient_plan_id"

        fun refreshAllWidgets(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, RecentPlansWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                updateWidgets(appCtx, manager, ids)
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val db = SunkitaDatabase.getInstance(context)
            val recent = runCatching { db.sunkitaDao().getRecentPlans(3) }.getOrDefault(emptyList())

            val rowSpecs = listOf(
                Triple(R.id.widget_row_1, R.id.widget_name_1, Pair(R.id.widget_meta_1, R.id.widget_status_1)),
                Triple(R.id.widget_row_2, R.id.widget_name_2, Pair(R.id.widget_meta_2, R.id.widget_status_2)),
                Triple(R.id.widget_row_3, R.id.widget_name_3, Pair(R.id.widget_meta_3, R.id.widget_status_3)),
            )

            appWidgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_recent_plans)

                // Root tap opens Sunkita home
                val homeIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val homePending = PendingIntent.getActivity(
                    context,
                    0,
                    homeIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_header_title, homePending)
                views.setOnClickPendingIntent(R.id.widget_logo, homePending)

                // Refresh action
                val refreshIntent = Intent(context, RecentPlansWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH
                }
                val refreshPending = PendingIntent.getBroadcast(
                    context,
                    widgetId + 1000,
                    refreshIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

                if (recent.isEmpty()) {
                    views.setViewVisibility(R.id.widget_empty_text, View.VISIBLE)
                    rowSpecs.forEach { (rowId, _, _) -> views.setViewVisibility(rowId, View.GONE) }
                } else {
                    views.setViewVisibility(R.id.widget_empty_text, View.GONE)
                    rowSpecs.forEachIndexed { idx, (rowId, nameId, metaStatus) ->
                        val plan = recent.getOrNull(idx)
                        if (plan == null) {
                            views.setViewVisibility(rowId, View.GONE)
                        } else {
                            views.setViewVisibility(rowId, View.VISIBLE)
                            views.setTextViewText(nameId, ClinicalEngine.formatPatientTitle(plan.patientName, plan.opdId))
                            views.setTextViewText(metaStatus.first, "%,d kcal · %s".format(plan.targetKcal, plan.timestampLabel))
                            views.setTextViewText(metaStatus.second, plan.status)

                            val openPlanIntent = Intent(context, MainActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(EXTRA_PATIENT_PLAN_ID, plan.id)
                            }
                            val planPending = PendingIntent.getActivity(
                                context,
                                (plan.id.toInt() + idx + 2000),
                                openPlanIntent,
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            )
                            views.setOnClickPendingIntent(rowId, planPending)
                        }
                    }
                }

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
