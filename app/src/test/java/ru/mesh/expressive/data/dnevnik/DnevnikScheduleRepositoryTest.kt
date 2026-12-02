package ru.mesh.expressive.data.dnevnik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import ru.mesh.expressive.data.dnevnik.model.DnevnikDaySubject
import ru.mesh.expressive.data.dnevnik.model.DnevnikEduGroup
import ru.mesh.expressive.data.dnevnik.model.DnevnikMe
import ru.mesh.expressive.data.dnevnik.model.DnevnikPerson
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleDay
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleLesson
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import ru.mesh.expressive.data.dnevnik.model.DnevnikSchool
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.StudentProfile
import java.io.IOException
import java.lang.reflect.Type
import java.time.LocalDate

class DnevnikScheduleRepositoryTest {

    @Test
    fun profileIsCachedAfterSuccessfulLoad() = runSuspend {
        val session = FakeSession()
        val api = FakeApi(
            mutableMapOf<String, Result<Any>>(
                "users/me" to Result.success(DnevnikMe(userId = 101, personId = 202, shortName = "Иванов Иван Иванович")),
                "persons/202" to Result.success(DnevnikPerson(id = 202, shortName = "Иванов Иван Иванович")),
                "users/me/edu-groups" to Result.success(listOf(303L)),
                "edu-groups/303" to Result.success(
                    DnevnikEduGroup(id = 303, schoolId = 404, name = "7А")
                ),
                "schools/404" to Result.success(DnevnikSchool(id = 404, name = "Школа №1"))
            )
        )
        val repository = DnevnikScheduleRepository(session, api)

        val result = repository.loadProfile()

        assertTrue(result.isSuccess)
        val profile = result.getOrThrow()
        assertEquals("101", profile.id)
        assertEquals(202L, profile.personId)
        assertEquals("7А", profile.className)
        assertEquals("Школа №1", profile.schoolName)
        assertNotNull(session.cachedProfile)
        assertEquals(303L, session.dnevnikEduGroupId)
        assertEquals(404L, session.dnevnikSchoolId)
    }

    @Test
    fun unauthorizedClearsSessionAndEmitsEvent() = runBlocking {
        val session = FakeSession(dnevnikAccessToken = "secret-token")
        val api = FakeApi(
            mutableMapOf<String, Result<Any>>(
                "users/me" to Result.failure(DnevnikApiError.Unauthorized)
            )
        )
        val repository = DnevnikScheduleRepository(session, api)
        var unauthorizedSeen = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.unauthorized.collect { unauthorizedSeen = true }
        }
        yield()

        val result = repository.loadProfile()
        yield()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is DnevnikApiError.Unauthorized)
        assertNull(session.dnevnikAccessToken)
        assertFalse(session.isDnevnikLoggedIn)
        assertTrue(unauthorizedSeen)
        job.cancel()
    }

    @Test
    fun emptyScheduleProducesEmptyDays() = runSuspend {
        val session = FakeSession()
        val start = LocalDate.of(2026, 11, 30)
        val end = LocalDate.of(2026, 12, 6)
        val api = FakeApi(
            mutableMapOf<String, Result<Any>>(
                schedulePath(start, end) to Result.success(DnevnikScheduleResponse(emptyList()))
            )
        )
        val repository = DnevnikScheduleRepository(session, api)

        val result = repository.loadWeek(start, end)

        assertTrue(result.isSuccess)
        val week = result.getOrThrow()
        assertEquals(7, week.size)
        assertTrue(week.values.all { it.isEmpty() })
        assertNotNull(session.cachedWeekSchedule)
    }

    @Test
    fun networkFailureReturnsCachedWeek() = runSuspend {
        val session = FakeSession()
        val start = LocalDate.of(2026, 11, 30)
        val end = LocalDate.of(2026, 12, 6)
        val schedulePath = schedulePath(start, end)
        val route = DnevnikScheduleResponse(
            days = listOf(
                DnevnikScheduleDay(
                    date = "2026-12-02T00:00:00",
                    subjects = listOf(DnevnikDaySubject(id = 10, name = "Математика")),
                    lessons = listOf(
                        DnevnikScheduleLesson(
                            id = 40,
                            number = 1,
                            subjectId = 10,
                            hours = "09:00 - 09:45",
                            place = "12"
                        )
                    )
                )
            )
        )
        val api = FakeApi(
            mutableMapOf<String, Result<Any>>(schedulePath to Result.success(route))
        )
        val repository = DnevnikScheduleRepository(session, api)

        val online = repository.loadWeek(start, end)
        assertTrue(online.isSuccess)
        assertEquals(1, online.getOrThrow().getValue("2026-12-02").size)

        api.routes[schedulePath] = Result.failure(DnevnikApiError.Network(IOException("offline")))
        api.routes["edu-groups/303/lessons/$start/$end"] =
            Result.failure(DnevnikApiError.Network(IOException("offline")))

        val offline = repository.loadWeek(start, end)

        assertTrue(offline.isSuccess)
        assertTrue(repository.isOffline.value)
        assertEquals(1, offline.getOrThrow().getValue("2026-12-02").size)
        assertTrue(offline.getOrThrow().getValue("2026-12-06").isEmpty())
    }

    @Test
    fun emptyDayIsReturnedAsEmptyList() = runSuspend {
        val session = FakeSession()
        val start = LocalDate.of(2026, 11, 30)
        val end = LocalDate.of(2026, 12, 6)
        val api = FakeApi(
            mutableMapOf<String, Result<Any>>(
                schedulePath(start, end) to Result.success(
                    DnevnikScheduleResponse(
                        days = listOf(DnevnikScheduleDay(date = "2026-12-06T00:00:00", lessons = emptyList()))
                    )
                )
            )
        )
        val repository = DnevnikScheduleRepository(session, api)

        val result = repository.loadDay(LocalDate.of(2026, 12, 6))

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    private fun schedulePath(start: LocalDate, end: LocalDate): String =
        "persons/202/groups/303/schedules?startDate=$start&endDate=$end"

    private fun runSuspend(block: suspend () -> Unit) {
        kotlinx.coroutines.runBlocking { block() }
    }

    private class FakeSession(
        override var dnevnikAccessToken: String? = "token"
    ) : DnevnikSessionStore {
        override var dnevnikPersonId: Long = 202L
        override var dnevnikUserId: Long = 101L
        override var dnevnikSchoolId: Long = 0L
        override var dnevnikEduGroupId: Long = 303L
        override var dnevnikUserName: String? = null
        override var dnevnikIsCollege: Boolean = false
        override var dnevnikCookies: String? = null
        override var cachedProfile: StudentProfile? = null
        override var cachedWeekSchedule: Map<String, List<LessonScheduleItem>>? = null
        override var cachedDnevnikHomeworkList: List<ru.mesh.expressive.data.model.HomeworkItem>? = null
        override var cachedDnevnikMarks: List<ru.mesh.expressive.data.model.MarkItem>? = null
        override var cachedDnevnikSubjectSummaries: List<ru.mesh.expressive.data.model.SubjectSummary>? = null
        override var cachedDnevnikMarksPeriodId: String? = null
        override val isDnevnikLoggedIn: Boolean
            get() = !dnevnikAccessToken.isNullOrBlank()

        override fun logoutDnevnik() {
            dnevnikAccessToken = null
            dnevnikPersonId = 0L
            dnevnikUserId = 0L
            dnevnikSchoolId = 0L
            dnevnikEduGroupId = 0L
            dnevnikUserName = null
            dnevnikCookies = null
        }
    }

    private class FakeApi(
        val routes: MutableMap<String, Result<Any>>
    ) : DnevnikApi {
        @Suppress("UNCHECKED_CAST")
        override suspend fun <T> get(path: String, type: Type): Result<T> {
            val result = routes[path] ?: Result.failure(DnevnikApiError.Http(404))
            return result as Result<T>
        }
    }
}
