package ru.mesh.expressive.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.mesh.expressive.data.model.HomeworkItem

class HomeworkNextSchoolDayTest {

    private val info = NextSchoolDayInfo(
        targetIso = "2026-12-03",
        targetReadable = "3 декабря",
        tomorrowIso = "2026-12-03",
        tomorrowFormatted = "3 декабря",
        dayTitle = "на завтра",
        isWeekendJump = false
    )

    @Test
    fun `iso datetime target date matches tomorrow`() {
        val homework = HomeworkItem(
            id = "1",
            rawTargetDate = "2026-12-03T00:00:00",
            rawDueDate = "2026-12-03T00:00:00",
            targetDate = "2026-12-03",
            dueDate = "2026-12-03"
        )
        assertTrue(homework.matchesNextSchoolDay(info))
    }

    @Test
    fun `date only target date matches tomorrow`() {
        val homework = HomeworkItem(
            id = "2",
            rawTargetDate = "2026-12-03",
            targetDate = "2026-12-03"
        )
        assertTrue(homework.matchesNextSchoolDay(info))
    }

    @Test
    fun `homework for another day does not match`() {
        val homework = HomeworkItem(
            id = "3",
            rawTargetDate = "2026-12-05T00:00:00",
            rawDueDate = "2026-12-05T00:00:00",
            targetDate = "2026-12-05",
            dueDate = "2026-12-05"
        )
        assertFalse(homework.matchesNextSchoolDay(info))
    }
}
