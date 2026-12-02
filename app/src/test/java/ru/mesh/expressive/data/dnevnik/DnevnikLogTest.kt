package ru.mesh.expressive.data.dnevnik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DnevnikLogTest {

    @Test
    fun logLineContainsKeyNamesButNotValues() {
        val json = """
            {
              "firstName": "Иванов",
              "password": "qwerty123",
              "access_token": "secret-token",
              "cookies": "sessionid=abc"
            }
        """.trimIndent()

        val line = DnevnikLog.describe(200, json)

        assertTrue(line.contains("status=200"))
        assertTrue(line.contains("firstName"))
        assertTrue(line.contains("password"))
        assertTrue(line.contains("access_token"))
        assertTrue(line.contains("cookies"))
        assertFalse(line.contains("Иванов"))
        assertFalse(line.contains("qwerty123"))
        assertFalse(line.contains("secret-token"))
        assertFalse(line.contains("sessionid=abc"))
    }

    @Test
    fun arrayResponseUsesKeysOfFirstObject() {
        val json = """[{"id":1,"name":"Иванов Иван","mark":5}]"""

        val line = DnevnikLog.describe(200, json)

        assertTrue(line.contains("id"))
        assertTrue(line.contains("name"))
        assertTrue(line.contains("mark"))
        assertFalse(line.contains("Иванов"))
        assertFalse(line.contains("5"))
    }

    @Test
    fun emptyBodyGivesNoKeys() {
        assertEquals("status=204 keys=", DnevnikLog.describe(204, null))
        assertTrue(DnevnikLog.topLevelKeys("").isEmpty())
    }
}
