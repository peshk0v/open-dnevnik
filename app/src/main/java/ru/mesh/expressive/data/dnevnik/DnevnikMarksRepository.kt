package ru.mesh.expressive.data.dnevnik

import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.mesh.expressive.data.dnevnik.model.DnevnikAvgMark
import ru.mesh.expressive.data.dnevnik.model.DnevnikFinalMark
import ru.mesh.expressive.data.dnevnik.model.DnevnikLesson
import ru.mesh.expressive.data.dnevnik.model.DnevnikLessonLog
import ru.mesh.expressive.data.dnevnik.model.DnevnikMark
import ru.mesh.expressive.data.dnevnik.model.DnevnikReportingPeriod
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import ru.mesh.expressive.data.dnevnik.model.DnevnikSubject
import ru.mesh.expressive.data.model.AttendanceMark
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.StudyPeriodOption
import ru.mesh.expressive.data.model.SubjectSummary
import java.lang.reflect.Type
import java.time.LocalDate

/**
 * Источник оценок Дневник.ру.
 *
 * Оценки загружаются за диапазон дат (`marks`), сводки строятся по периоду
 * с итоговыми отметками. Кэш хранится в [DnevnikSessionStore] и
 * инвалидируется при смене периода. При 401 сессия очищается и эмитится
 * [unauthorized].
 */
class DnevnikMarksRepository(
    private val session: DnevnikSessionStore,
    private val api: DnevnikApi = DnevnikApiClient(session),
    private val today: () -> LocalDate = { LocalDate.now() }
) {

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _unauthorized = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unauthorized: SharedFlow<Unit> = _unauthorized.asSharedFlow()

    @Volatile
    private var subjectNamesCache: Map<Long, String>? = null

    @Volatile
    private var periodsCache: List<StudyPeriodOption>? = null

    suspend fun loadMarks(from: LocalDate, to: LocalDate): Result<List<MarkItem>> =
        loadMarkData(from, to).map { it.marks }

    private data class MarkData(
        val marks: List<MarkItem>,
        val attendance: List<AttendanceMark>
    )

    private suspend fun loadMarkData(from: LocalDate, to: LocalDate): Result<MarkData> {
        if (!session.isDnevnikLoggedIn) return Result.success(MarkData(emptyList(), emptyList()))

        val personId = session.dnevnikPersonId
        val schoolId = session.dnevnikSchoolId
        val groupId = session.dnevnikEduGroupId
        if (personId <= 0L) return Result.success(MarkData(emptyList(), emptyList()))

        val start = from.toString()
        val end = to.toString()
        val subjectNames = ensureSubjectNames(groupId)

        var error: Throwable? = null
        val paths = buildList {
            if (schoolId > 0L) {
                add("persons/$personId/schools/$schoolId/marks/$start/$end")
            }
            if (groupId > 0L) {
                add("persons/$personId/edu-groups/$groupId/marks/$start/$end")
            }
        }

        for (path in paths) {
            val result = api.get<List<DnevnikMark>>(path, MARK_LIST_TYPE)
            if (result.isSuccess) {
                val rawMarks = result.getOrThrow()
                val needsSubjectMaps = rawMarks.any { (it.subjectId ?: 0L) <= 0L }
                val subjectMaps = if (needsSubjectMaps || groupId > 0L) {
                    loadSubjectMaps(personId, groupId, start, end)
                } else {
                    ScheduleMaps()
                }
                val allSubjectNames = subjectNames + subjectMaps.subjectNames
                val groupLogsResult = if (groupId > 0L) {
                    api.get<List<DnevnikLessonLog>>(
                        "lesson-log-entries/group/$groupId?from=${start}T00:00:00&to=${end}T23:59:59",
                        LESSON_LOG_LIST_TYPE
                    )
                } else {
                    Result.success(emptyList())
                }
                val lessonLogs = groupLogsResult.getOrNull().orEmpty()
                    .filter { it.person == personId }
                val marks = DnevnikMarksMapper.toMarkItems(
                    marks = rawMarks,
                    subjectNames = allSubjectNames,
                    lessonSubjectIds = subjectMaps.lessonSubjectIds,
                    workSubjectIds = subjectMaps.workSubjectIds
                )
                val attendanceFromMarks = DnevnikMarksMapper.toAttendanceItems(
                    marks = rawMarks,
                    subjectNames = allSubjectNames,
                    lessonSubjectIds = subjectMaps.lessonSubjectIds,
                    workSubjectIds = subjectMaps.workSubjectIds
                )
                val attendanceFromLogs = DnevnikMarksMapper.toAttendanceItemsFromLogs(
                    logs = lessonLogs,
                    subjectNames = allSubjectNames,
                    lessonSubjectIds = subjectMaps.lessonSubjectIds,
                    lessonDates = subjectMaps.lessonDates
                )
                val attendance = (attendanceFromLogs + attendanceFromMarks).distinctBy {
                    it.id.ifBlank { "${it.subjectId}_${it.date}_${it.type}_${it.label}" }
                }
                session.cachedDnevnikMarks = marks
                _isOffline.value = false
                return Result.success(MarkData(marks, attendance))
            }
            val failure = result.exceptionOrNull() ?: DnevnikApiError.EmptyBody
            if (failure is DnevnikApiError.Unauthorized) return fail(failure)
            if (error == null) error = failure
        }

        val failure = error ?: DnevnikApiError.EmptyBody
        if (failure is DnevnikApiError.Network) {
            val cached = session.cachedDnevnikMarks.orEmpty()
            if (cached.isNotEmpty()) {
                _isOffline.value = true
                return Result.success(MarkData(cached, emptyList()))
            }
        }
        return fail(failure)
    }

    suspend fun loadStudyPeriods(): Result<List<StudyPeriodOption>> {
        periodsCache?.let { return Result.success(it) }
        val groupId = session.dnevnikEduGroupId
        if (groupId <= 0L) return Result.success(emptyList())

        val result = api.get<List<DnevnikReportingPeriod>>(
            "edu-groups/$groupId/reporting-periods",
            PERIOD_LIST_TYPE
        )
        if (result.isFailure) {
            return fail(result.exceptionOrNull() ?: DnevnikApiError.EmptyBody)
        }
        val periods = DnevnikMapper.toStudyPeriods(result.getOrThrow(), today())
        periodsCache = periods
        return Result.success(periods)
    }

    suspend fun loadSubjectSummaries(periodId: String): Result<List<SubjectSummary>> {
        if (!session.isDnevnikLoggedIn) return Result.success(emptyList())

        invalidateIfPeriodChanged(periodId)

        val period = resolvePeriod(periodId)
        val from = period?.startDate.orEmpty()
        val to = period?.endDate.orEmpty()
        if (from.isBlank() || to.isBlank()) {
            return Result.success(emptyList())
        }

        val marksResult = loadMarkData(LocalDate.parse(from), LocalDate.parse(to))
        if (marksResult.isFailure) {
            val failure = marksResult.exceptionOrNull() ?: DnevnikApiError.EmptyBody
            if (failure is DnevnikApiError.Network) {
                val cached = session.cachedDnevnikSubjectSummaries
                if (!cached.isNullOrEmpty()) {
                    _isOffline.value = true
                    return Result.success(cached)
                }
            }
            return Result.failure(failure)
        }

        val markData = marksResult.getOrThrow()
        val finalMarks = loadFinalMarks(periodId).getOrElse { emptyMap() }
        val summaries = DnevnikMarksMapper.toSubjectSummaries(
            marks = markData.marks,
            finalMarks = finalMarks,
            period = period,
            attendanceBySubject = markData.attendance.groupBy { it.subjectId }
        )
        session.cachedDnevnikSubjectSummaries = summaries
        session.cachedDnevnikMarksPeriodId = periodId
        _isOffline.value = false
        return Result.success(summaries)
    }

    suspend fun loadFinalMarks(periodId: String): Result<Map<Long, String>> {
        val personId = session.dnevnikPersonId
        val groupId = session.dnevnikEduGroupId
        if (personId <= 0L || groupId <= 0L) return Result.success(emptyMap())

        val paths = listOf(
            "persons/$personId/edu-groups/$groupId/final-marks?periodId=$periodId",
            "persons/$personId/edu-groups/$groupId/reporting-periods/$periodId/final-marks"
        )
        var error: Throwable? = null
        for (path in paths) {
            val result = api.get<List<DnevnikFinalMark>>(path, FINAL_LIST_TYPE)
            if (result.isSuccess) {
                return Result.success(DnevnikMarksMapper.toFinalMarks(result.getOrThrow()))
            }
            val failure = result.exceptionOrNull() ?: DnevnikApiError.EmptyBody
            if (failure is DnevnikApiError.Unauthorized) return fail(failure)
            if (error == null) error = failure
        }
        val failure = error ?: DnevnikApiError.EmptyBody
        if (failure is DnevnikApiError.Network) {
            return Result.success(emptyMap())
        }
        return fail(failure)
    }

    /** Средний балл за период, если сервер его отдаёт. */
    suspend fun loadPeriodAverage(periodId: String): Result<Double?> {
        val personId = session.dnevnikPersonId
        if (personId <= 0L) return Result.success(null)
        val result = api.get<DnevnikAvgMark>(
            "persons/$personId/reporting-periods/$periodId/avg-mark",
            DnevnikAvgMark::class.java
        )
        if (result.isFailure) {
            val failure = result.exceptionOrNull() ?: DnevnikApiError.EmptyBody
            if (failure is DnevnikApiError.Unauthorized) return fail(failure)
            return Result.success(null)
        }
        return Result.success(result.getOrThrow().value)
    }

    /** Сбрасывает кэш оценок при смене периода. */
    fun invalidatePeriodCache() {
        session.cachedDnevnikMarks = null
        session.cachedDnevnikSubjectSummaries = null
        session.cachedDnevnikMarksPeriodId = null
    }

    private fun invalidateIfPeriodChanged(periodId: String) {
        val cachedPeriod = session.cachedDnevnikMarksPeriodId
        if (!cachedPeriod.isNullOrBlank() && cachedPeriod != periodId) {
            session.cachedDnevnikMarks = null
            session.cachedDnevnikSubjectSummaries = null
        }
    }

    private suspend fun resolvePeriod(periodId: String): StudyPeriodOption? {
        if (periodId == ALL_PERIODS_ID) {
            val start = academicYearStart(today())
            return StudyPeriodOption(
                id = ALL_PERIODS_ID,
                title = "Весь год",
                shortTitle = "Все",
                startDate = start.toString(),
                endDate = today().toString()
            )
        }
        return loadStudyPeriods().getOrNull()?.firstOrNull { it.id == periodId }
    }

    private fun academicYearStart(date: LocalDate): LocalDate {
        val year = if (date.monthValue >= 8) date.year else date.year - 1
        return LocalDate.of(year, 8, 1)
    }

    private suspend fun loadSubjectMaps(
        personId: Long,
        groupId: Long,
        start: String,
        end: String
    ): ScheduleMaps {
        if (groupId <= 0L) return ScheduleMaps()
        val names = mutableMapOf<Long, String>()
        val lessonSubjects = mutableMapOf<Long, Long>()
        val workSubjects = mutableMapOf<Long, Long>()
        val lessonDates = mutableMapOf<Long, String>()

        if (personId > 0L) {
            val result = api.get<DnevnikScheduleResponse>(
                "persons/$personId/groups/$groupId/schedules?startDate=$start&endDate=$end",
                DnevnikScheduleResponse::class.java
            )
            result.getOrNull()?.days.orEmpty().forEach { day ->
                day.subjects.orEmpty().forEach { subject ->
                    val id = subject.id
                    val name = subject.name?.takeIf { it.isNotBlank() }
                    if (id != null && name != null) {
                        names[id] = name
                    }
                }
                day.lessons.orEmpty().forEach { lesson ->
                    val id = lesson.id
                    val subjectId = lesson.subjectId
                    if (id != null) {
                        lesson.date?.takeIf { it.isNotBlank() }?.let { date ->
                            lessonDates[id] = DnevnikMapper.normalizeDate(date)
                        }
                    }
                    if (id != null && subjectId != null) {
                        lessonSubjects[id] = subjectId
                        lesson.works.orEmpty().forEach { workId ->
                            workSubjects[workId] = subjectId
                        }
                    }
                }
                day.works.orEmpty().forEach { work ->
                    val id = work.id
                    val subjectId = work.subjectId
                    if (id != null && subjectId != null) {
                        workSubjects[id] = subjectId
                    }
                }
            }
        }

        if (names.isEmpty() || lessonSubjects.isEmpty()) {
            val lessonsResult = api.get<List<DnevnikLesson>>(
                "edu-groups/$groupId/lessons/$start/$end",
                LESSON_LIST_TYPE
            )
            lessonsResult.getOrNull().orEmpty().forEach { lesson ->
                val subjectId = lesson.subject?.id ?: 0L
                val subjectName = lesson.subject?.name?.takeIf { it.isNotBlank() }
                if (subjectId > 0L && subjectName != null) {
                    names[subjectId] = subjectName
                }
                val lessonId = lesson.id
                if (lessonId != null) {
                    lesson.date?.takeIf { it.isNotBlank() }?.let { date ->
                        lessonDates[lessonId] = DnevnikMapper.normalizeDate(date)
                    }
                }
                if (lessonId != null && subjectId > 0L) {
                    lessonSubjects[lessonId] = subjectId
                }
                lesson.works.orEmpty().forEach { work ->
                    val workId = work.id
                    val workSubjectId = work.subjectId?.takeIf { it > 0L } ?: subjectId
                    if (workId != null && workSubjectId > 0L) {
                        workSubjects[workId] = workSubjectId
                    }
                }
            }
        }

        return ScheduleMaps(names, lessonSubjects, workSubjects, lessonDates)
    }

    private data class ScheduleMaps(
        val subjectNames: Map<Long, String> = emptyMap(),
        val lessonSubjectIds: Map<Long, Long> = emptyMap(),
        val workSubjectIds: Map<Long, Long> = emptyMap(),
        val lessonDates: Map<Long, String> = emptyMap()
    )

    private suspend fun ensureSubjectNames(groupId: Long): Map<Long, String> {
        subjectNamesCache?.let { return it }
        if (groupId <= 0L) return emptyMap()
        val result = api.get<List<DnevnikSubject>>(
            "edu-groups/$groupId/subjects",
            SUBJECT_LIST_TYPE
        )
        val names = result.getOrNull().orEmpty().mapNotNull { subject ->
            val id = subject.id ?: return@mapNotNull null
            val name = subject.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            id to name
        }.toMap()
        if (names.isNotEmpty()) {
            subjectNamesCache = names
        }
        return names
    }

    private fun <T> fail(error: Throwable): Result<T> {
        if (error is DnevnikApiError.Unauthorized) {
            session.logoutDnevnik()
            _unauthorized.tryEmit(Unit)
        }
        return Result.failure(error)
    }

    companion object {
        const val ALL_PERIODS_ID = "all"

        private val MARK_LIST_TYPE: Type = object : TypeToken<List<DnevnikMark>>() {}.type
        private val FINAL_LIST_TYPE: Type = object : TypeToken<List<DnevnikFinalMark>>() {}.type
        private val PERIOD_LIST_TYPE: Type = object : TypeToken<List<DnevnikReportingPeriod>>() {}.type
        private val SUBJECT_LIST_TYPE: Type = object : TypeToken<List<DnevnikSubject>>() {}.type
        private val LESSON_LIST_TYPE: Type = object : TypeToken<List<DnevnikLesson>>() {}.type
        private val LESSON_LOG_LIST_TYPE: Type = object : TypeToken<List<DnevnikLessonLog>>() {}.type
    }
}
