package ru.mesh.expressive.ui.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.glance.GlanceId
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import ru.mesh.expressive.MainActivity
import ru.mesh.expressive.data.dnevnik.DnevnikHomeworkRepository
import ru.mesh.expressive.data.dnevnik.DnevnikMarksRepository
import ru.mesh.expressive.data.dnevnik.DnevnikScheduleRepository
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.ui.viewmodel.MainTab
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

object WidgetExtras {
    const val EXTRA_TARGET_TAB = "widget_target_tab"
}

fun openAppTabAction(tab: MainTab): Action {
    return actionStartActivity<MainActivity>(
        parameters = actionParametersOf(
            ActionParameters.Key<String>(WidgetExtras.EXTRA_TARGET_TAB) to tab.name
        )
    )
}

class RefreshWidgetsAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val session = SessionManager(context)
        if (session.isDnevnikLoggedIn) {
            runCatching {
                val today = LocalDate.now()
                val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

                DnevnikScheduleRepository(session).loadWeek(monday, monday.plusDays(6))

                DnevnikHomeworkRepository(session).loadRange(today, today.plusDays(7))

                val marksRepository = DnevnikMarksRepository(session)
                resolveActivePeriodId(session, marksRepository)?.let { periodId ->
                    marksRepository.loadSubjectSummaries(periodId)
                }
            }
        }
        WidgetUpdateManager.updateAllWidgets(context)
    }

    private suspend fun resolveActivePeriodId(
        session: SessionManager,
        marksRepository: DnevnikMarksRepository
    ): String? {
        val cached = session.cachedDnevnikMarksPeriodId
        if (!cached.isNullOrBlank()) return cached

        val periods = marksRepository.loadStudyPeriods().getOrNull().orEmpty()
        if (periods.isEmpty()) return null
        val today = LocalDate.now().toString()
        return periods.firstOrNull { it.isCurrent }?.id
            ?: periods.filter { it.endDate.isNotBlank() && it.endDate < today }.maxByOrNull { it.endDate }?.id
            ?: periods.lastOrNull()?.id
    }
}

class WidgetTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                WidgetUpdateManager.updateAllWidgets(context)
                WidgetUpdateManager.scheduleNextTick(context)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

object WidgetUpdateManager {
    private const val TICK_REQUEST_CODE = 44019

    suspend fun updateAllWidgets(context: Context) {
        runCatching { ScheduleWidget().updateAll(context) }
        runCatching { MarksWidget().updateAll(context) }
        runCatching { HomeworkWidget().updateAll(context) }
        runCatching { CarouselWidgetUpdater.updateAll(context) }
        runCatching { CountdownWidget().updateAll(context) }
        runCatching { DashboardWidget().updateAll(context) }
        scheduleNextTick(context)
    }

    fun triggerAsyncUpdate(context: Context) {
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            updateAllWidgets(appContext)
        }
    }

    suspend fun hasAnyWidgetsPlaced(context: Context): Boolean {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val hasCarousel = runCatching {
            appWidgetManager.getAppWidgetIds(ComponentName(context, CarouselWidgetReceiver::class.java)).isNotEmpty()
        }.getOrDefault(false)
        if (hasCarousel) return true
        val manager = GlanceAppWidgetManager(context)
        val classes = listOf(
            ScheduleWidget::class.java,
            MarksWidget::class.java,
            HomeworkWidget::class.java,
            CountdownWidget::class.java,
            DashboardWidget::class.java
        )
        return classes.any { manager.getGlanceIds(it).isNotEmpty() }
    }

    fun scheduleNextTick(context: Context) {
        val appContext = context.applicationContext
        val snapshot = runCatching { WidgetStateReader.read(appContext) }.getOrNull()
        val tickMs = (SessionManager(appContext).widgetTickIntervalSec.coerceIn(30, 300)) * 1000L
        val intervalMs = when {
            snapshot?.schedule?.currentLesson != null -> tickMs
            snapshot?.schedule?.isBreak == true -> tickMs
            else -> 15 * 60_000L
        }
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(appContext, WidgetTickReceiver::class.java)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getBroadcast(appContext, TICK_REQUEST_CODE, intent, flags)
        val triggerAt = System.currentTimeMillis() + intervalMs
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC, triggerAt, pi)
            } else {
                alarmManager.set(AlarmManager.RTC, triggerAt, pi)
            }
        }
    }
}
