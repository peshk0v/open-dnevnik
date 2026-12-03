package ru.mesh.expressive.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class SettingsBackupTest {

    @Test
    fun `export keeps only whitelisted settings`() {
        val input = mapOf(
            "theme_mode" to "DARK",
            "is_amoled_dark" to true,
            "auth_token" to "secret",
            "dnevnik_access_token" to "secret",
            "cookie_session_login" to true,
            "dnevnik_person_id" to 42L,
            "cached_week_schedule" to "{}",
            "person_id" to 1L,
            "class_uid" to "x",
            "wallpaper_path" to "/tmp/a"
        )

        val collected = SettingsBackupPolicy.collect(input)

        assertEquals(setOf("theme_mode", "is_amoled_dark"), collected.keys)
        assertFalse(collected.containsKey("auth_token"))
        assertFalse(collected.containsKey("dnevnik_person_id"))
        assertFalse(collected.containsKey("cached_week_schedule"))
    }

    @Test
    fun `encoded json contains no secrets or cache`() {
        val json = SettingsBackupCodec.encode(
            SettingsBackupPolicy.collect(
                mapOf(
                    "theme_mode" to "SYSTEM",
                    "auth_token" to "t",
                    "dnevnik_cookies" to "c",
                    "cached_dnevnik_marks" to "[]",
                    "marks_notify_values" to "2,3,4,5"
                )
            ),
            appVersion = "2.9.4",
            now = Instant.parse("2026-01-02T03:04:05Z")
        )

        assertFalse(json.contains("auth_token"))
        assertFalse(json.contains("dnevnik_cookies"))
        assertFalse(json.contains("cached_"))
        assertTrue(json.contains("schemaVersion"))
        assertTrue(json.contains("2.9.4"))
    }

    @Test
    fun `round trip preserves value types`() {
        val source = mapOf(
            "theme_mode" to "DARK",
            "is_amoled_dark" to true,
            "custom_accent_argb" to 0xFF112233.toInt(),
            "card_opacity" to 0.85f,
            "marks_notify_values" to "2,3,4,5"
        )

        val decoded = SettingsBackupCodec.decode(
            SettingsBackupCodec.encode(source, "2.9.4", Instant.EPOCH)
        )

        assertEquals("DARK", decoded["theme_mode"])
        assertEquals(true, decoded["is_amoled_dark"])
        assertEquals(0xFF112233.toInt(), (decoded["custom_accent_argb"] as Number).toInt())
        assertEquals(0.85f, (decoded["card_opacity"] as Number).toFloat(), 0.0001f)
        assertEquals("2,3,4,5", decoded["marks_notify_values"])
    }

    @Test
    fun `missing keys are not restored as defaults`() {
        val decoded = SettingsBackupCodec.decode(
            SettingsBackupCodec.encode(
                mapOf("theme_mode" to "DARK"),
                "2.9.4",
                Instant.EPOCH
            )
        )

        assertEquals(setOf("theme_mode"), decoded.keys)
    }

    @Test
    fun `wrong schema version fails`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingsBackupCodec.decode("""{"schemaVersion":2,"settings":{}}""")
        }
    }

    @Test
    fun `file without settings block fails`() {
        assertThrows(IllegalArgumentException::class.java) {
            SettingsBackupCodec.decode("""{"schemaVersion":1}""")
        }
    }

    @Test
    fun `coerce rejects incompatible values`() {
        val booleanSpec = SettingsSpec("is_amoled_dark", SettingsValueType.BOOLEAN)
        val intSpec = SettingsSpec("widget_alpha_percent", SettingsValueType.INT)

        assertNull(SettingsBackupPolicy.coerce(booleanSpec, "not a bool"))
        assertNull(SettingsBackupPolicy.coerce(intSpec, "many"))
        assertEquals(75, SettingsBackupPolicy.coerce(intSpec, 75.0) as Int)
    }
}
