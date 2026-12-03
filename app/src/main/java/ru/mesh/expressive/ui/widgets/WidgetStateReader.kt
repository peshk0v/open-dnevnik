package ru.mesh.expressive.ui.widgets

import android.content.Context
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.data.model.HomeworkItem
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.SubjectSummary
import ru.mesh.expressive.ui.components.computeNextSchoolDayInfo
import ru.mesh.expressive.ui.components.matchesNextSchoolDay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ActiveLessonStatus(
    val currentLesson: LessonScheduleItem?,
    val nextLesson: LessonScheduleItem?,
    val isBreak: Boolean,
    val isFinishedForDay: Boolean,
    val isShowingTomorrow: Boolean,
    val progress: Float,
    val minutesLeft: Int,
    val phaseLabel: String,
    val lessonsList: List<LessonScheduleItem>
)

/**
 * Снимок данных для домашних Glance-виджетов.
 *
 * Источник — кэш [SessionManager], который заполняют Dnevnik-репозитории.
 * Никаких МЭШ-полей (питание, посещаемость, рейтинг, события, каникулы,
 * экзамены) здесь нет.
 */
data class WidgetSnapshot(
    val isLoggedIn: Boolean,
    val studentName: String,
    val className: String,
    val schedule: ActiveLessonStatus,
    val gpa: Double,
    val showWeightedGpa: Boolean,
    val activePeriodTitle: String,
    val recentMarks: List<MarkItem>,
    val subjects: List<SubjectSummary>,
    val activePointsCount: Int,
    val tomorrowDayTitle: String,
    val tomorrowAllHomeworks: List<HomeworkItem>,
    val tomorrowPendingHomeworks: List<HomeworkItem>,
    val tomorrowPendingCount: Int,
    val tomorrowDoneCount: Int,
    val updatedAtTime: String,
    val wavyProgress: Boolean = true,
    val liveProgressBg: Boolean = true,
    val showRoom: Boolean = true
) {
    val pendingHomeworks: List<HomeworkItem> get() = tomorrowPendingHomeworks
    val totalPendingHomeworkCount: Int get() = tomorrowPendingCount
    val tomorrowHomeworkCount: Int get() = tomorrowPendingCount

    companion object {
        fun demo(): WidgetSnapshot {
            val demoLessons = listOf(
                LessonScheduleItem(
                    id = "1",
                    subject = "Алгебра",
                    lessonNumber = 1,
                    startTime = "08:30",
                    endTime = "09:15",
                    room = "304",
                    teacherName = "Иванова Е.А.",
                    mark = 5,
                    rawMark = "5"
                ),
                LessonScheduleItem(
                    id = "2",
                    subject = "Физика",
                    lessonNumber = 2,
                    startTime = "09:25",
                    endTime = "10:10",
                    room = "212",
                    teacherName = "Петров В.С.",
                    isOngoing = true
                ),
                LessonScheduleItem(
                    id = "3",
                    subject = "История",
                    lessonNumber = 3,
                    startTime = "10:25",
                    endTime = "11:10",
                    room = "118",
                    teacherName = "Смирнова О.И."
                ),
                LessonScheduleItem(
                    id = "4",
                    subject = "Английский язык",
                    lessonNumber = 4,
                    startTime = "11:25",
                    endTime = "12:10",
                    room = "405",
                    teacherName = "Кузнецова М.Д."
                )
            )
            val demoMarks = listOf(
                MarkItem(id = "m1", subject = "Физика", value = 5, rawValue = "5", weight = 2.0, date = "2026-12-02"),
                MarkItem(id = "m2", subject = "Алгебра", value = 4, rawValue = "4", weight = 1.5, date = "2026-12-01"),
                MarkItem(id = "m3", subject = "История", value = 5, rawValue = "5", weight = 1.0, date = "2026-11-30")
            )
            val demoSubjects = listOf(
                SubjectSummary(subject = "Физика", averageMark = 4.85, marks = listOf(demoMarks[0])),
                SubjectSummary(subject = "Алгебра", averageMark = 4.58, marks = listOf(demoMarks[1])),
                SubjectSummary(subject = "История", averageMark = 4.92, marks = listOf(demoMarks[2]))
            )
            val demoHw = listOf(
                HomeworkItem(id = "h1", subject = "Алгебра", description = "№ 412 (а, б), № 415", dueDate = "Завтра"),
                HomeworkItem(id = "h2", subject = "Физика", description = "Параграф 14, задачи 3–5", dueDate = "Завтра"),
                HomeworkItem(id = "h3", subject = "История", description = "Конспект дат", dueDate = "Завтра")
            )
            return WidgetSnapshot(
                isLoggedIn = true,
                studentName = "Алексей",
                className = "10А",
                schedule = ActiveLessonStatus(
                    currentLesson = demoLessons[1],
                    nextLesson = demoLessons[2],
                    isBreak = false,
                    isFinishedForDay = false,
                    isShowingTomorrow = false,
                    progress = 0.64f,
                    minutesLeft = 16,
                    phaseLabel = "Идёт 2 урок · 16 мин",
                    lessonsList = demoLessons
                ),
                gpa = 4.78,
                showWeightedGpa = true,
                activePeriodTitle = "2 четверть",
                recentMarks = demoMarks,
                subjects = demoSubjects,
                activePointsCount = 0,
                tomorrowDayTitle = "на завтра",
                tomorrowAllHomeworks = demoHw,
                tomorrowPendingHomeworks = demoHw,
                tomorrowPendingCount = 3,
                tomorrowDoneCount = 0,
                updatedAtTime = "23:00"
            )
        }
    }
}

object WidgetStateReader {

    fun read(context: Context, nowMs: Long = System.currentTimeMillis()): WidgetSnapshot {
        val session = SessionManager(context)
        val profile: StudentProfile? = session.cachedProfile

        val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val today = iso.format(Date(nowMs))
        val tomorrow = iso.format(Date(nowMs + 86_400_000L))
        val week = session.cachedWeekSchedule.orEmpty()

        val todayList = filterLessons(week[today].orEmpty(), session.hideExtraActivities)
        val tomorrowList = if (session.widgetAutoTomorrow) {
            filterLessons(week[tomorrow].orEmpty(), session.hideExtraActivities)
        } else {
            emptyList()
        }

        val scheduleStatus = computeScheduleStatus(todayList, tomorrowList, nowMs)

        val rawSubjects = session.cachedDnevnikSubjectSummaries
            ?: session.cachedSubjectSummaries
            ?: emptyList()
        val showWeighted = session.showWeightedGpa

        val orderedSubjects = rawSubjects.sortedWith(
            compareByDescending<SubjectSummary> {
                it.getEffectiveAverage(showWeighted) > 0.0 || it.marks.isNotEmpty() || !it.finalMark.isNullOrBlank()
            }
                .thenByDescending { it.getEffectiveAverage(showWeighted) }
                .thenBy { it.subject }
        )

        val gpa = computeGpa(profile, orderedSubjects, showWeighted)
        val allMarks = orderedSubjects.flatMap { it.marks }
            .sortedByDescending { it.createdAt ?: it.date }
        val activePoints = allMarks.count { (it.isPoint || !it.pointDate.isNullOrBlank()) && !it.isPointCorrected }
        val activePeriodTitle = orderedSubjects.asSequence()
            .flatMap { it.periods.asSequence() }
            .map { it.title.trim() }
            .firstOrNull { it.isNotBlank() }
            ?: "Оценки"

        val nextSchoolDayInfo = computeNextSchoolDayInfo()
        val allHw = session.cachedDnevnikHomeworkList.orEmpty()
        val tomorrowAllHw = allHw.filter { it.matchesNextSchoolDay(nextSchoolDayInfo) }
        val tomorrowPendingHw = tomorrowAllHw.filter { !it.isDone }
        val tomorrowDoneCount = (tomorrowAllHw.size - tomorrowPendingHw.size).coerceAtLeast(0)

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(nowMs))

        return WidgetSnapshot(
            isLoggedIn = session.isDnevnikLoggedIn,
            studentName = profile?.preferredGreetingName?.ifBlank { "Ученик" } ?: "Ученик",
            className = profile?.className.orEmpty(),
            schedule = scheduleStatus,
            gpa = gpa,
            showWeightedGpa = showWeighted,
            activePeriodTitle = activePeriodTitle,
            recentMarks = allMarks.take(15),
            subjects = orderedSubjects,
            activePointsCount = activePoints,
            tomorrowDayTitle = nextSchoolDayInfo.dayTitle,
            tomorrowAllHomeworks = tomorrowAllHw,
            tomorrowPendingHomeworks = tomorrowPendingHw,
            tomorrowPendingCount = tomorrowPendingHw.size,
            tomorrowDoneCount = tomorrowDoneCount,
            updatedAtTime = timeFmt,
            wavyProgress = session.widgetWavyProgress,
            liveProgressBg = session.widgetLiveProgressBg,
            showRoom = session.widgetShowRoom
        )
    }

    private fun filterLessons(list: List<LessonScheduleItem>, hideExtra: Boolean): List<LessonScheduleItem> {
        return list
            .filter { !hideExtra || !it.isExtraActivity }
            .sortedBy { parseMinutesOfDay(it.startTime) ?: (it.lessonNumber * 60) }
    }

    private fun computeGpa(
        profile: StudentProfile?,
        subjects: List<SubjectSummary>,
        showWeighted: Boolean
    ): Double {
        val valid = subjects.map { it.getEffectiveAverage(showWeighted) }.filter { it > 0.0 }
        if (valid.isNotEmpty()) return valid.average()
        return profile?.gpa ?: 0.0
    }

    fun computeScheduleStatus(
        todayList: List<LessonScheduleItem>,
        tomorrowList: List<LessonScheduleItem>,
        nowMs: Long
    ): ActiveLessonStatus {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMs }
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        if (todayList.isEmpty()) {
            val firstTomorrow = tomorrowList.firstOrNull()
            return ActiveLessonStatus(
                currentLesson = null,
                nextLesson = firstTomorrow,
                isBreak = false,
                isFinishedForDay = true,
                isShowingTomorrow = tomorrowList.isNotEmpty(),
                progress = 0f,
                minutesLeft = 0,
                phaseLabel = if (tomorrowList.isNotEmpty()) "Завтра · ${tomorrowList.size} ур." else "Нет уроков",
                lessonsList = tomorrowList
            )
        }

        for (i in todayList.indices) {
            val lesson = todayList[i]
            val startMin = parseMinutesOfDay(lesson.startTime)
            val endMin = parseMinutesOfDay(lesson.endTime)
            if (startMin != null && endMin != null && endMin > startMin) {
                if (nowMinutes in startMin until endMin) {
                    val total = (endMin - startMin).coerceAtLeast(1)
                    val elapsed = (nowMinutes - startMin).coerceIn(0, total)
                    val progress = elapsed.toFloat() / total.toFloat()
                    val left = (endMin - nowMinutes).coerceAtLeast(1)
                    val next = todayList.getOrNull(i + 1)
                    return ActiveLessonStatus(
                        currentLesson = lesson,
                        nextLesson = next,
                        isBreak = false,
                        isFinishedForDay = false,
                        isShowingTomorrow = false,
                        progress = progress,
                        minutesLeft = left,
                        phaseLabel = "Идёт ${lesson.lessonNumber} ур. · $left мин",
                        lessonsList = todayList
                    )
                }
            }
        }

        for (i in todayList.indices) {
            val lesson = todayList[i]
            val startMin = parseMinutesOfDay(lesson.startTime) ?: continue
            if (nowMinutes < startMin) {
                val prevLesson = todayList.getOrNull(i - 1)
                val prevEndMin = prevLesson?.let { parseMinutesOfDay(it.endTime) }
                val isBreak = prevEndMin != null && nowMinutes >= prevEndMin
                val left = (startMin - nowMinutes).coerceAtLeast(1)
                val breakProgress = if (isBreak && prevEndMin != null) {
                    val breakLen = (startMin - prevEndMin).coerceAtLeast(1)
                    ((nowMinutes - prevEndMin).toFloat() / breakLen.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val label = if (isBreak) {
                    "Перемена · $left мин"
                } else {
                    "Через $left мин · ${lesson.startTime}"
                }
                return ActiveLessonStatus(
                    currentLesson = null,
                    nextLesson = lesson,
                    isBreak = isBreak,
                    isFinishedForDay = false,
                    isShowingTomorrow = false,
                    progress = breakProgress,
                    minutesLeft = left,
                    phaseLabel = label,
                    lessonsList = todayList
                )
            }
        }

        val showTomorrow = tomorrowList.isNotEmpty()
        return ActiveLessonStatus(
            currentLesson = null,
            nextLesson = tomorrowList.firstOrNull(),
            isBreak = false,
            isFinishedForDay = true,
            isShowingTomorrow = showTomorrow,
            progress = 1f,
            minutesLeft = 0,
            phaseLabel = if (showTomorrow) "Завтра · ${tomorrowList.size} ур." else "Уроки окончены",
            lessonsList = if (showTomorrow) tomorrowList else todayList
        )
    }

    private fun parseMinutesOfDay(timeStr: String?): Int? {
        if (timeStr.isNullOrBlank()) return null
        val clean = timeStr.trim().substringBefore(" ")
        val parts = clean.split(":")
        if (parts.size < 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }
}
