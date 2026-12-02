package ru.mesh.expressive.data.local

import org.junit.Assert.assertFalse
import org.junit.Test

class AttendancePreferenceDefaultTest {

    @Test
    fun `attendance badges are hidden by default`() {
        assertFalse(SessionManager.DEFAULT_SHOW_ATTENDANCE_IN_MARKS)
    }
}
