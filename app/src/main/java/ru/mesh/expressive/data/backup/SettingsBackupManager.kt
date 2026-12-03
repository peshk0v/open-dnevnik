package ru.mesh.expressive.data.backup

import android.content.Context
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import ru.mesh.expressive.BuildConfig
import ru.mesh.expressive.data.local.SessionManager
import java.time.Instant

internal enum class SettingsValueType { BOOLEAN, INT, LONG, FLOAT, STRING, STRING_SET }

internal data class SettingsSpec(val key: String, val type: SettingsValueType)

/**
 * Белый список переносимых настроек.
 *
 * Здесь нет токенов, cookie, идентификаторов ученика и профиля, а также
 * производственного кэша `cached_*`: файл должен переносить только то, что
 * пользователь выбрал сам.
 */
internal object SettingsBackupPolicy {

    val specs: List<SettingsSpec> = listOf(
        // Оформление
        SettingsSpec("theme_mode", SettingsValueType.STRING),
        SettingsSpec("is_amoled_dark", SettingsValueType.BOOLEAN),
        SettingsSpec("is_monet_enabled", SettingsValueType.BOOLEAN),
        SettingsSpec("accent_preset_id", SettingsValueType.STRING),
        SettingsSpec("custom_accent_argb", SettingsValueType.INT),
        SettingsSpec("wallpaper_accent_argb", SettingsValueType.INT),
        SettingsSpec("wallpaper_dim", SettingsValueType.FLOAT),
        SettingsSpec("wallpaper_blur", SettingsValueType.FLOAT),
        SettingsSpec("is_translucent_cards", SettingsValueType.BOOLEAN),
        SettingsSpec("card_opacity", SettingsValueType.FLOAT),
        SettingsSpec("enable_spring_physics", SettingsValueType.BOOLEAN),
        SettingsSpec("is_snow_enabled", SettingsValueType.BOOLEAN),
        SettingsSpec("snow_mode", SettingsValueType.STRING),
        SettingsSpec("snow_shape", SettingsValueType.STRING),
        SettingsSpec("snow_over_cards", SettingsValueType.BOOLEAN),
        SettingsSpec("snow_custom_count", SettingsValueType.INT),
        SettingsSpec("snow_custom_size", SettingsValueType.FLOAT),
        SettingsSpec("snow_custom_speed", SettingsValueType.FLOAT),
        SettingsSpec("snow_custom_wind", SettingsValueType.FLOAT),

        // Навигация
        SettingsSpec("dock_style", SettingsValueType.STRING),
        SettingsSpec("dock_right_action", SettingsValueType.STRING),
        SettingsSpec("search_placement", SettingsValueType.STRING),
        SettingsSpec("events_feed_placement", SettingsValueType.STRING),
        SettingsSpec("dock_tabs_order", SettingsValueType.STRING),
        SettingsSpec("drawer_visible_tabs", SettingsValueType.STRING),
        SettingsSpec("dashboard_blocks_order", SettingsValueType.STRING),
        SettingsSpec("start_tab", SettingsValueType.STRING),

        // Расписание
        SettingsSpec("is_compact_schedule", SettingsValueType.BOOLEAN),
        SettingsSpec("hide_extra_activities", SettingsValueType.BOOLEAN),
        SettingsSpec("hide_empty_schedule_days", SettingsValueType.BOOLEAN),

        // Оценки
        SettingsSpec("marks_view_mode", SettingsValueType.STRING),
        SettingsSpec("show_weighted_gpa", SettingsValueType.BOOLEAN),
        SettingsSpec("gpa_target_score", SettingsValueType.FLOAT),
        SettingsSpec("has_server_rounding_limits", SettingsValueType.BOOLEAN),
        SettingsSpec("server_rounding_limit_3", SettingsValueType.FLOAT),
        SettingsSpec("server_rounding_limit_4", SettingsValueType.FLOAT),
        SettingsSpec("server_rounding_limit_5", SettingsValueType.FLOAT),
        SettingsSpec("is_manual_rounding_override", SettingsValueType.BOOLEAN),
        SettingsSpec("manual_rounding_limit_3", SettingsValueType.FLOAT),
        SettingsSpec("manual_rounding_limit_4", SettingsValueType.FLOAT),
        SettingsSpec("manual_rounding_limit_5", SettingsValueType.FLOAT),
        SettingsSpec("show_attendance_in_marks", SettingsValueType.BOOLEAN),
        SettingsSpec("study_period_mode", SettingsValueType.STRING),

        // Уведомления
        SettingsSpec("marks_notify_enabled", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_new", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_changed", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_final", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_point", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_point_expiring", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_birthdays", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_quiet_hours", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_show_details", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_show_gpa_delta", SettingsValueType.BOOLEAN),
        SettingsSpec("marks_notify_values", SettingsValueType.STRING),
        SettingsSpec("marks_notify_interval_min", SettingsValueType.INT),

        // Прочее
        SettingsSpec("haptic_feedback_enabled", SettingsValueType.BOOLEAN),
        SettingsSpec("is_onboarding_completed", SettingsValueType.BOOLEAN),
        SettingsSpec("auto_refresh_interval_minutes", SettingsValueType.INT),
        SettingsSpec("is_auto_updates_counter_enabled", SettingsValueType.BOOLEAN),
        SettingsSpec("check_updates_on_startup", SettingsValueType.BOOLEAN),
        SettingsSpec("dismissed_update_version", SettingsValueType.STRING),
        SettingsSpec("infinite_stars_override", SettingsValueType.BOOLEAN),
        SettingsSpec("hide_completed_homework", SettingsValueType.BOOLEAN),
        SettingsSpec("hide_completed_quests", SettingsValueType.BOOLEAN),

        // Виджеты
        SettingsSpec("carousel_widget_index", SettingsValueType.INT),
        SettingsSpec("carousel_widget_direction", SettingsValueType.INT),
        SettingsSpec("widget_wavy_progress", SettingsValueType.BOOLEAN),
        SettingsSpec("widget_live_progress_bg", SettingsValueType.BOOLEAN),
        SettingsSpec("widget_show_room", SettingsValueType.BOOLEAN),
        SettingsSpec("widget_auto_tomorrow", SettingsValueType.BOOLEAN),
        SettingsSpec("widget_use_app_theme", SettingsValueType.BOOLEAN),
        SettingsSpec("widget_tick_interval_sec", SettingsValueType.INT),
        SettingsSpec("widget_alpha_percent", SettingsValueType.INT)
    )

    val keys: Set<String> = specs.mapTo(linkedSetOf()) { it.key }

    fun collect(values: Map<String, Any?>): Map<String, Any?> =
        values.filterKeys { it in keys }.filterValues { it != null }

    fun coerce(spec: SettingsSpec, value: Any?): Any? {
        if (value == null) return null
        return when (spec.type) {
            SettingsValueType.BOOLEAN -> when (value) {
                is Boolean -> value
                is String -> value.toBooleanStrictOrNull()
                else -> null
            }
            SettingsValueType.INT -> when (value) {
                is Number -> value.toInt()
                is String -> value.toIntOrNull()
                else -> null
            }
            SettingsValueType.LONG -> when (value) {
                is Number -> value.toLong()
                is String -> value.toLongOrNull()
                else -> null
            }
            SettingsValueType.FLOAT -> when (value) {
                is Number -> value.toFloat()
                is String -> value.toFloatOrNull()
                else -> null
            }
            SettingsValueType.STRING -> value as? String
            SettingsValueType.STRING_SET -> when (value) {
                is Collection<*> -> value.filterIsInstance<String>()
                    .filter { it.isNotBlank() }
                    .toSet()
                is String -> value.split(",")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .toSet()
                else -> null
            }
        }
    }
}

internal object SettingsBackupCodec {

    const val SCHEMA_VERSION = 1

    private val gson = Gson()
    private val prettyGson = GsonBuilder().setPrettyPrinting().create()
    private val mapType = object : TypeToken<Map<String, Any?>>() {}.type

    fun encode(settings: Map<String, Any?>, appVersion: String, now: Instant): String {
        val root = JsonObject().apply {
            addProperty("schemaVersion", SCHEMA_VERSION)
            addProperty("appVersion", appVersion)
            addProperty("exportedAt", now.toString())
            add("settings", gson.toJsonTree(settings))
        }
        return prettyGson.toJson(root)
    }

    fun decode(raw: String): Map<String, Any?> {
        val root = JsonParser.parseString(raw).asJsonObject
        val schema = root.get("schemaVersion")
            ?.takeIf { it.isJsonPrimitive }
            ?.asInt
            ?: 0
        require(schema == SCHEMA_VERSION) { "Неподдерживаемая версия файла: $schema" }
        val settingsElement = root.get("settings")
        require(settingsElement != null && settingsElement.isJsonObject) { "В файле нет блока settings" }
        return gson.fromJson(settingsElement, mapType)
    }
}

class SettingsBackupManager(
    private val context: Context,
    private val sessionManager: SessionManager,
    private val appVersion: String = BuildConfig.VERSION_NAME,
    private val now: () -> Instant = { Instant.now() }
) {

    fun export(uri: Uri): Result<Int> = runCatching {
        val values = SettingsBackupPolicy.specs.associate { spec ->
            spec.key to sessionManager.settingsValue(spec.key)
        }
        val collected = SettingsBackupPolicy.collect(values)
        val json = SettingsBackupCodec.encode(collected, appVersion, now())
        context.contentResolver.openOutputStream(uri)?.use {
            it.write(json.toByteArray(Charsets.UTF_8))
        } ?: error("Не удалось открыть файл для записи")
        collected.size
    }

    fun import(uri: Uri): Result<Int> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use {
            it.readBytes().toString(Charsets.UTF_8)
        } ?: error("Не удалось открыть файл для чтения")
        val settings = SettingsBackupCodec.decode(raw)
        var applied = 0
        settings.forEach { (key, value) ->
            val spec = SettingsBackupPolicy.specs.firstOrNull { it.key == key } ?: return@forEach
            val coerced = SettingsBackupPolicy.coerce(spec, value) ?: return@forEach
            sessionManager.restoreSettingsValue(key, coerced)
            applied++
        }
        applied
    }
}
