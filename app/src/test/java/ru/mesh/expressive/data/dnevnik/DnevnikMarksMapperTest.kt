package ru.mesh.expressive.data.dnevnik

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mesh.expressive.data.dnevnik.model.DnevnikFinalMark
import ru.mesh.expressive.data.dnevnik.model.DnevnikMark
import ru.mesh.expressive.data.model.AttendanceType
import ru.mesh.expressive.data.model.StudyPeriodOption
import java.lang.reflect.Type

class DnevnikMarksMapperTest {

    private val gson = Gson()

    @Test
    fun numericAndTextMarksAreMappedWithoutCrash() {
        val json = """
            [
              {
                "id": 1,
                "mark": 5,
                "weight": 2.0,
                "date": "2026-11-01T00:00:00",
                "subject": {"id": 1, "name": "Математика"},
                "controlForm": {"name": "Контрольная"},
                "comment": "ок",
                "isExam": true
              },
              {"id": 2, "mark": "З", "date": "2026-11-02T00:00:00", "subjectId": 2},
              {"id": 3, "mark": "ОСВ", "date": "2026-11-03T00:00:00", "subjectId": 2},
              {"id": 4, "mark": "Н/А", "date": "2026-11-04T00:00:00", "subjectId": 2},
              {"id": 5, "mark": "5.", "date": "2026-11-05T00:00:00", "subjectId": 1, "isPoint": true},
              {"id": 6, "mark": 4, "date": "2026-11-06T00:00:00", "subjectId": 1}
            ]
        """.trimIndent()

        val marks = DnevnikMarksMapper.toMarkItems(
            marks = gson.fromJson(json, markListType),
            subjectNames = mapOf(1L to "Математика", 2L to "История")
        )

        assertEquals(6, marks.size)

        val five = marks.first { it.id == "1" }
        assertEquals(5, five.value)
        assertEquals("5", five.rawValue)
        assertEquals(2.0, five.weight, 0.0001)
        assertEquals("Математика", five.subject)
        assertEquals("Контрольная", five.controlFormName)
        assertTrue(five.isExam)

        val letter = marks.first { it.id == "2" }
        assertEquals(0, letter.value)
        assertEquals("З", letter.rawValue)
        assertEquals(1.0, letter.weight, 0.0001)

        assertEquals(0, marks.first { it.id == "3" }.value)
        assertEquals("ОСВ", marks.first { it.id == "3" }.rawValue)
        assertEquals(0, marks.first { it.id == "4" }.value)
        assertEquals("Н/А", marks.first { it.id == "4" }.rawValue)

        val point = marks.first { it.id == "5" }
        assertEquals(5, point.value)
        assertTrue(point.isPoint)
        assertTrue(point.rawValue.endsWith("."))

        assertFalse(marks.first { it.id == "6" }.isPoint)
    }

    @Test
    fun subjectSummariesIgnoreNonNumericMarksInAverage() {
        val marks = listOf(
            mark(id = "1", value = 5, subjectId = 1, weight = 1.0),
            mark(id = "2", value = 4, subjectId = 1, weight = 3.0),
            mark(id = "3", value = 0, raw = "З", subjectId = 1)
        )
        val period = StudyPeriodOption(
            id = "7",
            title = "II четверть",
            startDate = "2026-11-01",
            endDate = "2026-12-30"
        )

        val summaries = DnevnikMarksMapper.toSubjectSummaries(
            marks = marks,
            finalMarks = mapOf(1L to "4"),
            period = period
        )

        assertEquals(1, summaries.size)
        val summary = summaries.first()
        assertEquals(4.25, summary.averageMark, 0.0001)
        assertEquals("4", summary.finalMark)
        assertEquals(4.25, summary.getEffectiveAverage(showWeighted = true), 0.0001)
        assertEquals("II четверть", summary.periods.first().title)
        assertEquals("4", summary.periods.first().fixedValue)
    }

    @Test
    fun finalMarksAreKeyedBySubjectId() {
        val json = """
            [
              {"subjectId": 1, "mark": 5},
              {"subject": {"id": 2, "name": "Русский"}, "mark": "зачёт"}
            ]
        """.trimIndent()

        val result = DnevnikMarksMapper.toFinalMarks(
            gson.fromJson(json, finalListType)
        )

        assertEquals("5", result[1L])
        assertEquals("зачёт", result[2L])
    }

    @Test
    fun lessonLogEntriesBecomeAttendanceMarks() {
        val logs = listOf(
            ru.mesh.expressive.data.dnevnik.model.DnevnikLessonLog(
                id = 1, lesson = 10, date = "2026-11-02T00:00:00", status = "Absent"
            ),
            ru.mesh.expressive.data.dnevnik.model.DnevnikLessonLog(
                id = 2, lesson = 11, date = "2026-11-03T00:00:00", status = "Ill"
            ),
            ru.mesh.expressive.data.dnevnik.model.DnevnikLessonLog(
                id = 3, lesson = 12, date = "2026-11-04T00:00:00", status = "Late"
            ),
            ru.mesh.expressive.data.dnevnik.model.DnevnikLessonLog(
                id = 4, lesson = 13, date = "2026-11-05T00:00:00", status = "Pass"
            )
        )

        val attendance = DnevnikMarksMapper.toAttendanceItemsFromLogs(
            logs = logs,
            subjectNames = mapOf(1L to "История"),
            lessonSubjectIds = mapOf(10L to 1L, 11L to 1L, 12L to 1L, 13L to 1L)
        )

        assertEquals(4, attendance.size)
        assertEquals(listOf("н", "б", "п", "н"), attendance.map { it.label })
        assertEquals("История", attendance.first().subject)
        assertEquals("2026-11-02", attendance.first().date)
    }

    @Test
    fun attendanceTypesAreNotMarks() {
        assertEquals(AttendanceType.PRESENT, DnevnikMarksMapper.toAttendanceType("Present"))
        assertEquals(AttendanceType.ABSENT_UNEXCUSED, DnevnikMarksMapper.toAttendanceType("Absent"))
        assertEquals(AttendanceType.ABSENT_EXCUSED, DnevnikMarksMapper.toAttendanceType("Excused"))
        assertEquals(AttendanceType.ABSENT_EXCUSED, DnevnikMarksMapper.toAttendanceType("от"))
        assertEquals(AttendanceType.ABSENT_ILLNESS, DnevnikMarksMapper.toAttendanceType("Ill"))
        assertEquals(AttendanceType.LATE, DnevnikMarksMapper.toAttendanceType("Late"))
        assertEquals(AttendanceType.ABSENT_UNEXCUSED, DnevnikMarksMapper.toAttendanceType("Pass"))
        assertEquals(null, DnevnikMarksMapper.toAttendanceType("NotSet"))
        assertEquals(null, DnevnikMarksMapper.toAttendanceType("unknown"))
    }

    @Test
    fun attendanceIsCollectedSeparatelyFromMarksAndGpa() {
        val json = """
            [
              {"id": 1, "mark": 5, "date": "2026-11-01T00:00:00", "subjectId": 1},
              {"id": 2, "type": "Absent", "textValue": "н", "date": "2026-11-02T00:00:00", "subjectId": 1},
              {"id": 3, "type": "Ill", "textValue": "б", "date": "2026-11-03T00:00:00", "subjectId": 1},
              {"id": 4, "type": "Late", "textValue": "оп", "date": "2026-11-04T00:00:00", "subjectId": 1},
              {"id": 5, "type": "Pass", "textValue": "п", "date": "2026-11-05T00:00:00", "subjectId": 1}
            ]
        """.trimIndent()

        val raw: List<DnevnikMark> = gson.fromJson(json, markListType)
        val subjectNames = mapOf(1L to "Математика")
        val marks = DnevnikMarksMapper.toMarkItems(raw, subjectNames = subjectNames)
        val attendance = DnevnikMarksMapper.toAttendanceItems(raw, subjectNames = subjectNames)

        assertEquals(1, marks.size)
        assertEquals(5, marks.first().value)
        assertEquals(4, attendance.size)
        assertEquals(listOf("н", "б", "оп", "п"), attendance.map { it.label })

        val summary = DnevnikMarksMapper.toSubjectSummaries(
            marks = marks,
            attendanceBySubject = attendance.groupBy { it.subjectId }
        ).first()

        assertEquals(5.0, summary.averageMark, 0.0001)
        assertEquals(1, summary.marks.size)
        assertEquals(4, summary.attendance.size)
        assertEquals(AttendanceType.ABSENT_UNEXCUSED, summary.attendance[0].type)
        assertEquals(AttendanceType.ABSENT_ILLNESS, summary.attendance[1].type)
        assertEquals(AttendanceType.LATE, summary.attendance[2].type)
        assertEquals(AttendanceType.ABSENT_UNEXCUSED, summary.attendance[3].type)
    }

    @Test
    fun attendanceLabelFallsBackToTypeWhenTextValueIsMissing() {
        val json = """
            [
              {"id": 1, "type": "Absent", "date": "2026-11-02T00:00:00", "subjectId": 1},
              {"id": 2, "type": "Ill", "date": "2026-11-03T00:00:00", "subjectId": 1}
            ]
        """.trimIndent()

        val attendance = DnevnikMarksMapper.toAttendanceItems(
            marks = gson.fromJson(json, markListType),
            subjectNames = mapOf(1L to "Математика")
        )

        assertEquals(listOf("н", "б"), attendance.map { it.label })
    }

    @Test
    fun numericValueAcceptsOnlyTwoToFive() {
        assertEquals(2, DnevnikMarksMapper.numericValue("2"))
        assertEquals(5, DnevnikMarksMapper.numericValue("5."))
        assertEquals(0, DnevnikMarksMapper.numericValue("1"))
        assertEquals(0, DnevnikMarksMapper.numericValue("6"))
        assertEquals(0, DnevnikMarksMapper.numericValue("н"))
        assertEquals(0, DnevnikMarksMapper.numericValue(null))
    }

    @Test
    fun textValueAndLessonSubjectAreUsed() {
        val json = """
            [
              {"id": 1, "value": 5, "textValue": "5", "type": "Mark", "lesson": 100, "date": "2026-11-10T00:00:00"},
              {"id": 2, "value": null, "textValue": "З", "type": "Mark", "lesson": 101, "date": "2026-11-11T00:00:00"},
              {"id": 3, "type": "Absent", "lesson": 102, "date": "2026-11-12T00:00:00"}
            ]
        """.trimIndent()

        val marks = DnevnikMarksMapper.toMarkItems(
            marks = gson.fromJson(json, markListType),
            subjectNames = mapOf(1L to "Математика", 2L to "История"),
            lessonSubjectIds = mapOf(100L to 1L, 101L to 2L)
        )

        assertEquals(2, marks.size)
        assertEquals("Математика", marks[0].subject)
        assertEquals(5, marks[0].value)
        assertEquals("З", marks[1].rawValue)
        assertEquals(0, marks[1].value)
        assertEquals("История", marks[1].subject)
    }

    private fun mark(
        id: String,
        value: Int,
        subjectId: Long,
        weight: Double = 1.0,
        raw: String? = null
    ) = ru.mesh.expressive.data.model.MarkItem(
        id = id,
        subject = "Математика",
        subjectId = subjectId,
        value = value,
        rawValue = raw ?: value.toString(),
        weight = weight
    )

    private val markListType: Type = object : TypeToken<List<DnevnikMark>>() {}.type
    private val finalListType: Type = object : TypeToken<List<DnevnikFinalMark>>() {}.type
}
