package ru.mesh.expressive.data.dnevnik

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mesh.expressive.data.dnevnik.model.DnevnikEduGroup
import ru.mesh.expressive.data.dnevnik.model.DnevnikMe
import ru.mesh.expressive.data.dnevnik.model.DnevnikPerson
import ru.mesh.expressive.data.dnevnik.model.DnevnikReportingPeriod
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import ru.mesh.expressive.data.dnevnik.model.DnevnikSchool
import java.time.LocalDate

class DnevnikMapperTest {

    private val gson = Gson()

    @Test
    fun profileIsMappedFromSyntheticJson() {
        val me = gson.fromJson(
            """{"id":101,"personId":202,"shortName":"Иванов Иван Иванович","roles":["EduStudent"]}""",
            DnevnikMe::class.java
        )
        val person = gson.fromJson(
            """{"id":202,"userId":101,"shortName":"Иванов Иван Иванович"}""",
            DnevnikPerson::class.java
        )
        val group = gson.fromJson(
            """{"id":303,"schoolID":404,"name":"7А"}""",
            DnevnikEduGroup::class.java
        )
        val school = gson.fromJson(
            """{"id":404,"name":"Школа №1","fullName":"Школа №1"}""",
            DnevnikSchool::class.java
        )

        val profile = DnevnikMapper.toStudentProfile(me, person, group, school)

        assertEquals("101", profile.id)
        assertEquals(202L, profile.personId)
        assertEquals(404L, profile.schoolId)
        assertEquals("Иван", profile.firstName)
        assertEquals("Иванов", profile.lastName)
        assertEquals("Иванович", profile.middleName)
        assertEquals("7А", profile.className)
        assertEquals("Школа №1", profile.schoolName)
        assertEquals("303", profile.classUid)
    }

    @Test
    fun shortNameWithInitialsIsParsed() {
        val name = DnevnikMapper.parseShortName("Иванов И.И.")

        assertEquals("Иванов", name.lastName)
        assertEquals("И", name.firstName)
        assertEquals("И", name.middleName)
    }

    @Test
    fun greetingNameUsesGivenNameFromFullShortName() {
        val name = DnevnikMapper.parseShortName("Иванов Иван Иванович")

        assertEquals("Иван", DnevnikMapper.resolveGreetingName("Иванов Иван Иванович", name))
    }

    @Test
    fun greetingNameFallsBackToFirstNameForInitials() {
        val name = DnevnikMapper.parseShortName("Иванов И.И.")

        assertEquals("И", DnevnikMapper.resolveGreetingName("Иванов И.И.", name))
    }

    @Test
    fun greetingNameIsEmptyForSingleToken() {
        val name = DnevnikMapper.parseShortName("И")

        assertEquals("", DnevnikMapper.resolveGreetingName("И", name))
    }

    @Test
    fun greetingNameUsesFullFirstTokenWhenSecondIsBareSurnameInitial() {
        val name = DnevnikMapper.parseShortName("Иван И")

        assertEquals("Иван", DnevnikMapper.resolveGreetingName("Иван И", name))
    }

    @Test
    fun studyPeriodsMarkCurrentAndNormalizeDates() {
        val type = object : TypeToken<List<DnevnikReportingPeriod>>() {}.type
        val periods: List<DnevnikReportingPeriod> = gson.fromJson(
            """[
                {"id":1,"start":"2026-09-01T00:00:00","finish":"2026-10-25T00:00:00","name":"I четверть"},
                {"id":2,"start":"2026-11-05T00:00:00","finish":"2026-12-30T00:00:00","name":"II четверть"}
            ]""",
            type
        )

        val result = DnevnikMapper.toStudyPeriods(periods, LocalDate.of(2026, 12, 2))

        assertEquals(2, result.size)
        assertEquals("1", result[0].id)
        assertEquals("I четверть", result[0].title)
        assertEquals("2026-09-01", result[0].startDate)
        assertEquals("2026-10-25", result[0].endDate)
        assertFalse(result[0].isCurrent)
        assertEquals("II четверть", result[1].title)
        assertTrue(result[1].isCurrent)
    }

    @Test
    fun lessonIsMappedWithSubjectTeacherHomeworkAndRoom() {
        val response = gson.fromJson(
            """{
                "days":[{
                    "date":"2026-12-02T00:00:00",
                    "subjects":[{"id":10,"name":"Математика"}],
                    "teachers":[{"person":{"id":20,"shortName":"Петров Пётр"},"role":"teacher"}],
                    "homeworks":[{"id":30,"lesson":40,"text":"№ 1"}],
                    "lessons":[{
                        "id":40,
                        "date":"2026-12-02T00:00:00",
                        "number":2,
                        "subjectId":10,
                        "title":"Дроби",
                        "hours":"09:00 - 09:45",
                        "place":"12",
                        "teachers":[20]
                    }]
                }]
            }""",
            DnevnikScheduleResponse::class.java
        )

        val week = DnevnikMapper.toWeekSchedule(response)
        val lesson = week.getValue("2026-12-02").single()

        assertEquals("40", lesson.id)
        assertEquals("Математика", lesson.subject)
        assertEquals(10L, lesson.subjectId)
        assertEquals("2026-12-02", lesson.date)
        assertEquals(2, lesson.lessonNumber)
        assertEquals("09:00", lesson.startTime)
        assertEquals("09:45", lesson.endTime)
        assertEquals("12", lesson.room)
        assertEquals("Петров Пётр", lesson.teacherName)
        assertEquals("№ 1", lesson.homework)
        assertEquals("Дроби", lesson.topic)
    }

    @Test
    fun emptyDayProducesEmptyList() {
        val response = gson.fromJson(
            """{"days":[{"date":"2026-12-06T00:00:00","lessons":[]}]}""",
            DnevnikScheduleResponse::class.java
        )

        val week = DnevnikMapper.toWeekSchedule(response)

        assertTrue(week.containsKey("2026-12-06"))
        assertTrue(week.getValue("2026-12-06").isEmpty())
    }

    @Test
    fun fallbackLessonsAreGroupedByDate() {
        val lessons = DnevnikMapper.toLessonItemsFromFallback(
            listOf(
                ru.mesh.expressive.data.dnevnik.model.DnevnikLesson(
                    id = 1,
                    date = "2026-12-02T00:00:00",
                    number = 1,
                    subject = ru.mesh.expressive.data.dnevnik.model.DnevnikSubject(id = 5, name = "Физика"),
                    teachersStr = listOf("Сидоров Сидор")
                )
            )
        )

        assertEquals(1, lessons.size)
        assertEquals("Физика", lessons[0].subject)
        assertEquals("Сидоров Сидор", lessons[0].teacherName)
        assertEquals("2026-12-02", lessons[0].date)
    }
}
