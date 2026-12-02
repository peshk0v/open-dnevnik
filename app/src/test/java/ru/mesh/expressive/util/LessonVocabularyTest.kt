package ru.mesh.expressive.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mesh.expressive.data.dnevnik.model.DnevnikSchool

class LessonVocabularyTest {

    @Test
    fun `school term declines by count`() {
        assertEquals("1 урок", LessonVocabulary.withCount(1, isCollege = false))
        assertEquals("2 урока", LessonVocabulary.withCount(2, isCollege = false))
        assertEquals("5 уроков", LessonVocabulary.withCount(5, isCollege = false))
        assertEquals("11 уроков", LessonVocabulary.withCount(11, isCollege = false))
        assertEquals("21 урок", LessonVocabulary.withCount(21, isCollege = false))
    }

    @Test
    fun `college term declines by count`() {
        assertEquals("1 пара", LessonVocabulary.withCount(1, isCollege = true))
        assertEquals("2 пары", LessonVocabulary.withCount(2, isCollege = true))
        assertEquals("5 пар", LessonVocabulary.withCount(5, isCollege = true))
        assertEquals("12 пар", LessonVocabulary.withCount(12, isCollege = true))
        assertEquals("22 пары", LessonVocabulary.withCount(22, isCollege = true))
    }

    @Test
    fun `user facing strings switch between school and college`() {
        assertEquals("Расписание уроков", LessonVocabulary.scheduleTitle(isCollege = false))
        assertEquals("Расписание пар", LessonVocabulary.scheduleTitle(isCollege = true))
        assertEquals("Нет уроков", LessonVocabulary.empty(isCollege = false))
        assertEquals("Нет пар", LessonVocabulary.empty(isCollege = true))
        assertEquals("Тема урока", LessonVocabulary.topicTitle(isCollege = false))
        assertEquals("Тема пары", LessonVocabulary.topicTitle(isCollege = true))
        assertEquals("Оценка за урок", LessonVocabulary.markForLesson(isCollege = false))
        assertEquals("Оценка за пару", LessonVocabulary.markForLesson(isCollege = true))
    }

    @Test
    fun `assigned homework title switches between school and college`() {
        assertEquals("Задание на этот урок", LessonVocabulary.assignedHomeworkTitle(isCollege = false))
        assertEquals("Задание на эту пару", LessonVocabulary.assignedHomeworkTitle(isCollege = true))
    }

    @Test
    fun `college detected by school name`() {
        assertTrue(
            DnevnikSchoolKind.isCollege(
                DnevnikSchool(name = "Волгоградский колледж управления и новых технологий")
            )
        )
        assertTrue(
            DnevnikSchoolKind.isCollege(
                DnevnikSchool(name = "Техникум", fullName = "ГБПОУ «Волгоградский техникум»")
            )
        )
        assertTrue(DnevnikSchoolKind.isCollege(DnevnikSchool(fullName = "Профессиональное училище № 12")))
    }

    @Test
    fun `school with regular name is not college`() {
        assertFalse(DnevnikSchoolKind.isCollege(DnevnikSchool(name = "Гимназия № 5")))
        assertFalse(DnevnikSchoolKind.isCollege(DnevnikSchool(name = "Лицей № 1", fullName = "МБОУ Лицей № 1")))
        assertFalse(DnevnikSchoolKind.isCollege(null))
    }
}
