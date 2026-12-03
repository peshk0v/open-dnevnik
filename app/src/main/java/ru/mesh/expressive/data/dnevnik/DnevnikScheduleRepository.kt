package ru.mesh.expressive.data.dnevnik

import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.mesh.expressive.data.dnevnik.model.DnevnikEduGroup
import ru.mesh.expressive.data.dnevnik.model.DnevnikLesson
import ru.mesh.expressive.data.dnevnik.model.DnevnikMe
import ru.mesh.expressive.data.dnevnik.model.DnevnikPerson
import ru.mesh.expressive.data.dnevnik.model.DnevnikReportingPeriod
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import ru.mesh.expressive.data.dnevnik.model.DnevnikSchool
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.StudyPeriodOption
import ru.mesh.expressive.util.DnevnikSchoolKind
import java.lang.reflect.Type
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Источник профиля и расписания Дневник.ру.
 *
 * Кэш профиля и недели хранится в [DnevnikSessionStore] (в приложении —
 * SessionManager). Пустые дни возвращаются пустыми списками, а не
 * ошибкой. При 401 сессия очищается и эмитится [unauthorized].
 */
class DnevnikScheduleRepository(
    private val session: DnevnikSessionStore,
    private val api: DnevnikApi = DnevnikApiClient(session),
    private val today: () -> LocalDate = { LocalDate.now() }
) {

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _unauthorized = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unauthorized: SharedFlow<Unit> = _unauthorized.asSharedFlow()

    suspend fun loadProfile(): Result<StudentProfile> {
        val meResult = api.get<DnevnikMe>("users/me", DnevnikMe::class.java)
        if (meResult.isFailure) {
            val error = meResult.exceptionOrNull() ?: DnevnikApiError.EmptyBody
            val cached = session.cachedProfile?.takeIf { session.dnevnikUserId > 0L }
            return offlineOrFailure(error, cached)
        }

        val me = meResult.getOrThrow()
        val personId = me.personId ?: 0L
        val person = if (personId > 0L) {
            api.get<DnevnikPerson>("persons/$personId", DnevnikPerson::class.java).getOrNull()
        } else {
            null
        }

        val groupIds = api.get<List<Long>>("users/me/edu-groups", LONG_LIST_TYPE)
            .getOrElse { emptyList() }
        var groupId = groupIds.firstOrNull() ?: 0L
        var group: DnevnikEduGroup? = if (groupId > 0L) {
            api.get<DnevnikEduGroup>("edu-groups/$groupId", DnevnikEduGroup::class.java).getOrNull()
        } else {
            null
        }

        if (group == null && personId > 0L) {
            val groups = api.get<List<DnevnikEduGroup>>("persons/$personId/edu-groups", EDU_GROUP_LIST_TYPE)
                .getOrElse { emptyList() }
            group = groups.firstOrNull()
            groupId = group?.id ?: groupId
        }

        val schoolId = group?.schoolId ?: 0L
        val school = if (schoolId > 0L) {
            api.get<DnevnikSchool>("schools/$schoolId", DnevnikSchool::class.java).getOrNull()
        } else {
            null
        }

        val profile = DnevnikMapper.toStudentProfile(me, person, group, school)

        session.dnevnikIsCollege = DnevnikSchoolKind.isCollege(school)
        session.dnevnikUserId = me.userId ?: 0L
        session.dnevnikPersonId = profile.personId
        session.dnevnikSchoolId = profile.schoolId
        session.dnevnikEduGroupId = profile.classUid.toLongOrNull() ?: groupId
        session.dnevnikUserName = listOf(profile.lastName, profile.firstName, profile.middleName)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .takeIf { it.isNotBlank() }
        session.cachedProfile = profile
        _isOffline.value = false
        return Result.success(profile)
    }

    suspend fun loadStudyPeriods(): Result<List<StudyPeriodOption>> {
        val groupId = ensureGroupId()
        if (groupId <= 0L) return Result.success(emptyList())

        val result = api.get<List<DnevnikReportingPeriod>>(
            "edu-groups/$groupId/reporting-periods",
            PERIOD_LIST_TYPE
        )
        if (result.isFailure) {
            return fail(result.exceptionOrNull() ?: DnevnikApiError.EmptyBody)
        }
        val periods = DnevnikMapper.toStudyPeriods(result.getOrThrow(), today())
        return Result.success(periods)
    }

    suspend fun loadWeek(
        start: LocalDate,
        end: LocalDate
    ): Result<Map<String, List<LessonScheduleItem>>> {
        val personId = ensurePersonId()
        val groupId = ensureGroupId()
        if (personId <= 0L || groupId <= 0L) {
            return fail(DnevnikApiError.Parse(IllegalStateException("Dnevnik profile is not resolved")))
        }

        val cachedWeek = session.cachedWeekSchedule
        if (cachedWeek != null &&
            session.dnevnikUserId > 0L &&
            coversWeek(cachedWeek, start, end) &&
            end.isBefore(today())
        ) {
            _isOffline.value = false
            return Result.success(fillWeek(start, end, cachedWeek))
        }

        val startStr = start.toString()
        val endStr = end.toString()

        val scheduleResult = api.get<DnevnikScheduleResponse>(
            "persons/$personId/groups/$groupId/schedules?startDate=$startStr&endDate=$endStr",
            DnevnikScheduleResponse::class.java
        )

        var mapped: Map<String, List<LessonScheduleItem>>? = null
        var error: Throwable? = null

        if (scheduleResult.isSuccess) {
            mapped = DnevnikMapper.toWeekSchedule(scheduleResult.getOrThrow())
        } else {
            error = scheduleResult.exceptionOrNull()
            if (error is DnevnikApiError.Unauthorized) return fail(error)

            val fallback = api.get<List<DnevnikLesson>>(
                "edu-groups/$groupId/lessons/$startStr/$endStr",
                LESSON_LIST_TYPE
            )
            if (fallback.isSuccess) {
                mapped = DnevnikMapper.toWeekScheduleFromFallback(fallback.getOrThrow())
                error = null
            } else {
                val fallbackError = fallback.exceptionOrNull()
                if (fallbackError is DnevnikApiError.Unauthorized) return fail(fallbackError)
                error = fallbackError ?: error
            }
        }

        if (mapped != null) {
            val fullWeek = fillWeek(start, end, mapped)
            session.cachedWeekSchedule = fullWeek
            _isOffline.value = false
            return Result.success(fullWeek)
        }

        val failure = error ?: DnevnikApiError.EmptyBody
        val cached = session.cachedWeekSchedule
        if (failure is DnevnikApiError.Network &&
            cached != null &&
            session.dnevnikUserId > 0L &&
            coversWeek(cached, start, end)
        ) {
            _isOffline.value = true
            return Result.success(fillWeek(start, end, cached))
        }
        return fail(failure)
    }

    suspend fun loadDay(date: LocalDate): Result<List<LessonScheduleItem>> {
        val monday = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val sunday = monday.plusDays(6)
        return loadWeek(monday, sunday).map { week ->
            week[date.toString()].orEmpty()
        }
    }

    private suspend fun ensurePersonId(): Long {
        val stored = session.dnevnikPersonId
        if (stored > 0L) return stored
        loadProfile()
        return session.dnevnikPersonId
    }

    private suspend fun ensureGroupId(): Long {
        val stored = session.dnevnikEduGroupId
        if (stored > 0L) return stored
        loadProfile()
        return session.dnevnikEduGroupId
    }

    private fun <T> fail(error: Throwable): Result<T> {
        if (error is DnevnikApiError.Unauthorized) {
            session.logoutDnevnik()
            _unauthorized.tryEmit(Unit)
        }
        return Result.failure(error)
    }

    private fun <T> offlineOrFailure(error: Throwable, cached: T?): Result<T> {
        if (error is DnevnikApiError.Network && cached != null) {
            _isOffline.value = true
            return Result.success(cached)
        }
        return fail(error)
    }

    private fun fillWeek(
        start: LocalDate,
        end: LocalDate,
        source: Map<String, List<LessonScheduleItem>>
    ): Map<String, List<LessonScheduleItem>> {
        val result = LinkedHashMap<String, List<LessonScheduleItem>>()
        var date = start
        while (!date.isAfter(end)) {
            val key = date.toString()
            result[key] = source[key].orEmpty()
            date = date.plusDays(1)
        }
        return result
    }

    private fun coversWeek(
        source: Map<String, List<LessonScheduleItem>>,
        start: LocalDate,
        end: LocalDate
    ): Boolean {
        var date = start
        while (!date.isAfter(end)) {
            if (!source.containsKey(date.toString())) return false
            date = date.plusDays(1)
        }
        return true
    }

    private companion object {
        val LONG_LIST_TYPE: Type = object : TypeToken<List<Long>>() {}.type
        val EDU_GROUP_LIST_TYPE: Type = object : TypeToken<List<DnevnikEduGroup>>() {}.type
        val PERIOD_LIST_TYPE: Type = object : TypeToken<List<DnevnikReportingPeriod>>() {}.type
        val LESSON_LIST_TYPE: Type = object : TypeToken<List<DnevnikLesson>>() {}.type
    }
}
