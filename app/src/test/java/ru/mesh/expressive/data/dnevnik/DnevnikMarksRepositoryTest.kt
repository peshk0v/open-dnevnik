package ru.mesh.expressive.data.dnevnik

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mesh.expressive.data.dnevnik.model.DnevnikMark
import ru.mesh.expressive.data.dnevnik.model.DnevnikReportingPeriod
import ru.mesh.expressive.data.dnevnik.model.DnevnikSubject
import ru.mesh.expressive.data.model.HomeworkItem
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.SubjectSummary
import java.io.IOException
import java.lang.reflect.Type
import java.time.LocalDate

class DnevnikMarksRepositoryTest {

    @Test
    fun marksAreCachedAfterSuccessfulLoad() = runBlocking {
        val session = FakeSession()
        val api = FakeApi(
            mutableMapOf(
                SUBJECTS_PATH to Result.success(
                    listOf(DnevnikSubject(id = 1, name = "Математика"))
                ),
                MARKS_PATH to Result.success(
                    listOf(DnevnikMark(id = "1", mark = jsonNumber(5), date = "2026-11-10T00:00:00", subjectId = 1))
                )
            )
        )
        val repository = DnevnikMarksRepository(session, api)

        val result = repository.loadMarks(
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 12, 30)
        )

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow().size)
        assertEquals(1, session.cachedDnevnikMarks?.size)
        assertFalse(repository.isOffline.value)
    }

    @Test
    fun periodChangeInvalidatesCachedSummaries() = runBlocking {
        val session = FakeSession()
        val api = FakeApi(
            mutableMapOf(
                SUBJECTS_PATH to Result.success(
                    listOf(DnevnikSubject(id = 1, name = "Математика"))
                ),
                PERIODS_PATH to Result.success(
                    listOf(
                        DnevnikReportingPeriod(
                            id = 7,
                            start = "2026-09-01T00:00:00",
                            finish = "2026-10-30T00:00:00",
                            name = "I четверть"
                        ),
                        DnevnikReportingPeriod(
                            id = 8,
                            start = "2026-11-01T00:00:00",
                            finish = "2026-12-30T00:00:00",
                            name = "II четверть"
                        )
                    )
                ),
                "persons/202/schools/404/marks/2026-09-01/2026-10-30" to Result.success(
                    listOf(DnevnikMark(id = "1", mark = jsonNumber(5), subjectId = 1))
                ),
                FINAL_PATH_7 to Result.success(emptyList<Any>()),
                "persons/202/schools/404/marks/2026-11-01/2026-12-30" to Result.success(
                    listOf(DnevnikMark(id = "2", mark = jsonNumber(4), subjectId = 1))
                ),
                FINAL_PATH_8 to Result.success(emptyList<Any>())
            )
        )
        val repository = DnevnikMarksRepository(session, api)

        val first = repository.loadSubjectSummaries("7")
        assertTrue(first.isSuccess)
        assertEquals(5, first.getOrThrow().first().marks.first().value)
        assertEquals("7", session.cachedDnevnikMarksPeriodId)

        val second = repository.loadSubjectSummaries("8")

        assertTrue(second.isSuccess)
        assertEquals(4, second.getOrThrow().first().marks.first().value)
        assertEquals("8", session.cachedDnevnikMarksPeriodId)
    }

    @Test
    fun networkFailureReturnsCachedMarks() = runBlocking {
        val session = FakeSession(
            cachedDnevnikMarks = listOf(
                MarkItem(id = "9", subject = "Математика", subjectId = 1, value = 5, rawValue = "5")
            )
        )
        val api = FakeApi(
            mutableMapOf(
                SUBJECTS_PATH to Result.success(emptyList<Any>()),
                MARKS_PATH to Result.failure(DnevnikApiError.Network(IOException("offline")))
            )
        )
        val repository = DnevnikMarksRepository(session, api)

        val result = repository.loadMarks(
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 12, 30)
        )

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow().size)
        assertTrue(repository.isOffline.value)
    }

    @Test
    fun emptyMarksProduceEmptySummaries() = runBlocking {
        val session = FakeSession()
        val api = FakeApi(
            mutableMapOf(
                SUBJECTS_PATH to Result.success(emptyList<Any>()),
                PERIODS_PATH to Result.success(
                    listOf(
                        DnevnikReportingPeriod(
                            id = 7,
                            start = "2026-11-01T00:00:00",
                            finish = "2026-12-30T00:00:00",
                            name = "II четверть"
                        )
                    )
                ),
                "persons/202/schools/404/marks/2026-11-01/2026-12-30" to Result.success(emptyList<Any>()),
                FINAL_PATH_7 to Result.success(emptyList<Any>())
            )
        )
        val repository = DnevnikMarksRepository(session, api)

        val result = repository.loadSubjectSummaries("7")

        assertTrue(result.isSuccess)
        assertTrue(result.getOrThrow().isEmpty())
    }

    @Test
    fun unauthorizedClearsSessionAndEmitsEvent() = runBlocking {
        val session = FakeSession(dnevnikAccessToken = "secret-token")
        val api = FakeApi(
            mutableMapOf(
                SUBJECTS_PATH to Result.success(emptyList<Any>()),
                MARKS_PATH to Result.failure(DnevnikApiError.Unauthorized)
            )
        )
        val repository = DnevnikMarksRepository(session, api)
        var unauthorizedSeen = false
        val job = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.unauthorized.collect { unauthorizedSeen = true }
        }
        yield()

        val result = repository.loadMarks(
            LocalDate.of(2026, 11, 1),
            LocalDate.of(2026, 12, 30)
        )
        yield()

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is DnevnikApiError.Unauthorized)
        assertNull(session.dnevnikAccessToken)
        assertFalse(session.isDnevnikLoggedIn)
        assertTrue(unauthorizedSeen)
        job.cancel()
    }

    private fun jsonNumber(value: Int) = com.google.gson.JsonPrimitive(value)

    private class FakeSession(
        override var dnevnikAccessToken: String? = "token",
        override var cachedDnevnikMarks: List<MarkItem>? = null
    ) : DnevnikSessionStore {
        override var dnevnikPersonId: Long = 202L
        override var dnevnikUserId: Long = 101L
        override var dnevnikSchoolId: Long = 404L
        override var dnevnikEduGroupId: Long = 303L
        override var dnevnikUserName: String? = null
        override var dnevnikIsCollege: Boolean = false
        override var dnevnikCookies: String? = null
        override var cachedProfile: StudentProfile? = null
        override var cachedWeekSchedule: Map<String, List<LessonScheduleItem>>? = null
        override var cachedDnevnikHomeworkList: List<HomeworkItem>? = null
        override var cachedDnevnikSubjectSummaries: List<SubjectSummary>? = null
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
        override suspend fun <T> get(path: String, type: Type): Result<T> =
            (routes[path] ?: Result.failure(DnevnikApiError.Http(404))) as Result<T>
    }

    private companion object {
        const val SUBJECTS_PATH = "edu-groups/303/subjects"
        const val PERIODS_PATH = "edu-groups/303/reporting-periods"
        const val MARKS_PATH = "persons/202/schools/404/marks/2026-11-01/2026-12-30"
        const val FINAL_PATH_7 = "persons/202/edu-groups/303/final-marks?periodId=7"
        const val FINAL_PATH_8 = "persons/202/edu-groups/303/final-marks?periodId=8"
    }
}
