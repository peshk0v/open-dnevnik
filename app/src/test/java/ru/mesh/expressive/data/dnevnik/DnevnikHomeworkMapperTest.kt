package ru.mesh.expressive.data.dnevnik

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mesh.expressive.data.dnevnik.model.DnevnikHomeworkEntry
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import java.lang.reflect.Type

class DnevnikHomeworkMapperTest {

    private val gson = Gson()

    @Test
    fun homeworkContainersAndWorksAreFlattened() {
        val json = """
            [
              {
                "date": "2026-12-01T00:00:00",
                "homeworks": [
                  {
                    "id": 10,
                    "lesson": 100,
                    "text": "Упражнение 5",
                    "subjectId": 1,
                    "targetDate": "2026-12-03T00:00:00",
                    "status": "Assigned",
                    "files": [{"id": "f1", "name": "file.pdf", "url": "https://example.test/file"}],
                    "oneDriveLinks": [{"id": "o1", "name": "doc", "url": "https://example.test/doc"}]
                  }
                ]
              },
              {
                "id": 11,
                "lesson": 101,
                "text": "Параграф 3",
                "subjectId": 2,
                "targetDate": "2026-12-04T00:00:00",
                "status": "Done"
              }
            ]
        """.trimIndent()

        val items = DnevnikHomeworkMapper.toHomeworkItems(
            entries = gson.fromJson(json, entryListType),
            subjectNames = mapOf(1L to "Математика", 2L to "История")
        )

        assertEquals(2, items.size)
        val first = items.first { it.id == "10" }
        assertEquals("Математика", first.subject)
        assertEquals("Упражнение 5", first.description)
        assertEquals("2026-12-03", first.dueDate)
        assertEquals("2026-12-03T00:00:00", first.rawDueDate)
        assertEquals("2026-12-01", first.date)
        assertEquals(100L, first.lessonId)
        assertFalse(first.isDone)
        assertEquals(2, first.materialsCount)
        assertEquals("file.pdf", first.attachments.first().name)

        val second = items.first { it.id == "11" }
        assertEquals("История", second.subject)
        assertTrue(second.isDone)
    }

    @Test
    fun scheduleHomeworksUseDaySubjects() {
        val json = """
            {
              "days": [
                {
                  "date": "2026-12-02T00:00:00",
                  "subjects": [{"id": 7, "name": "Физика"}],
                  "homeworks": [
                    {
                      "id": 20,
                      "lesson": 200,
                      "text": "Задача 12",
                      "subjectId": 7,
                      "targetDate": "2026-12-03T00:00:00"
                    }
                  ]
                }
              ]
            }
        """.trimIndent()

        val response = gson.fromJson(json, DnevnikScheduleResponse::class.java)
        val items = DnevnikHomeworkMapper.toHomeworkItemsFromSchedule(response)

        assertEquals(1, items.size)
        assertEquals("Физика", items.first().subject)
        assertEquals("Задача 12", items.first().description)
    }

    @Test
    fun emptyResponseProducesEmptyList() {
        val map = DnevnikHomeworkMapper.toHomeworkItems(emptyList())
        assertTrue(map.isEmpty())

        val schedule = DnevnikHomeworkMapper.toHomeworkItemsFromSchedule(
            DnevnikScheduleResponse(days = emptyList())
        )
        assertTrue(schedule.isEmpty())
    }

    @Test
    fun nestedWorksSubjectsAndLessonsAreResolved() {
        val json = """
            {
              "date": "2026-12-01T00:00:00",
              "subjects": [{"id": 7, "name": "Физика"}],
              "lessons": [{"id": 200, "subjectId": 7, "date": "2026-12-01T00:00:00"}],
              "works": [
                {
                  "id": 30,
                  "lesson": 200,
                  "text": "Лабораторная",
                  "targetDate": "2026-12-05T00:00:00",
                  "status": "Assigned"
                }
              ]
            }
        """.trimIndent()

        val entry = gson.fromJson(json, DnevnikHomeworkEntry::class.java)
        val items = DnevnikHomeworkMapper.toHomeworkItems(listOf(entry))

        assertEquals(1, items.size)
        assertEquals("Физика", items.first().subject)
        assertEquals("Лабораторная", items.first().description)
        assertEquals("2026-12-05", items.first().dueDate)
        assertEquals("2026-12-01", items.first().date)
    }

    @Test
    fun blankTextIsSkipped() {
        val entries = listOf(
            DnevnikHomeworkEntry(id = 1, text = "   "),
            DnevnikHomeworkEntry(id = 2, text = null)
        )

        assertTrue(DnevnikHomeworkMapper.toHomeworkItems(entries).isEmpty())
    }

    private val entryListType: Type =
        object : TypeToken<List<DnevnikHomeworkEntry>>() {}.type
}
