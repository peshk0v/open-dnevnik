package ru.mesh.expressive.data.dnevnik

import android.util.Log
import com.google.gson.JsonParser

/**
 * Логирование ответов Дневник.ру.
 *
 * В лог разрешено писать только HTTP-статус и имена ключей JSON верхнего
 * уровня. Значения полей, ФИО, cookie и токены не логируются.
 */
object DnevnikLog {
    private const val TAG = "DnevnikApi"

    fun log(status: Int, body: String?) {
        Log.d(TAG, describe(status, body))
    }

    /** Чистая функция форматирования: пригодна для unit-тестов. */
    fun describe(status: Int, body: String?): String {
        val keys = topLevelKeys(body)
        return "status=$status keys=${keys.joinToString(",")}"
    }

    fun topLevelKeys(body: String?): List<String> {
        if (body.isNullOrBlank()) return emptyList()
        return runCatching {
            val element = JsonParser.parseString(body)
            when {
                element.isJsonObject -> element.asJsonObject.entrySet().map { it.key }
                element.isJsonArray -> element.asJsonArray
                    .firstOrNull()
                    ?.takeIf { it.isJsonObject }
                    ?.asJsonObject
                    ?.entrySet()
                    ?.map { it.key }
                    .orEmpty()
                else -> emptyList()
            }
        }.getOrDefault(emptyList())
    }
}
