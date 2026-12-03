package ru.mesh.expressive.data.dnevnik

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.mesh.expressive.data.dnevnik.model.DnevnikHomeworkEntry
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import ru.mesh.expressive.data.dnevnik.model.DnevnikSubject
import ru.mesh.expressive.data.model.HomeworkItem
import java.lang.reflect.Type
import java.time.LocalDate

/**
 * Источник домашних заданий Дневник.ру.
 *
 * Сначала запрашивается `homeworks` за диапазон дат, затем — расписание,
 * которое уже подтверждено на этапе 3. Пустой ответ — пустой список, а не
 * ошибка. При 401 сессия очищается и эмитится [unauthorized].
 */
class DnevnikHomeworkRepository(
    private val session: DnevnikSessionStore,
    private val api: DnevnikApi = DnevnikApiClient(session),
    private val today: () -> LocalDate = { LocalDate.now() }
) {

    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()

    private val _unauthorized = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unauthorized: SharedFlow<Unit> = _unauthorized.asSharedFlow()

    private val gson = Gson()

    @Volatile
    private var subjectNamesCache: Map<Long, String>? = null

    suspend fun loadRange(from: LocalDate, to: LocalDate): Result<List<HomeworkItem>> {
        if (!session.isDnevnikLoggedIn) return Result.success(emptyList())

        val personId = session.dnevnikPersonId
        val schoolId = session.dnevnikSchoolId
        val groupId = session.dnevnikEduGroupId
        if (personId <= 0L && groupId <= 0L) return Result.success(emptyList())

        val start = from.toString()
        val end = to.toString()
        val subjectNames = ensureSubjectNames(groupId)

        var error: Throwable? = null
        var items: List<HomeworkItem>? = null

        if (personId > 0L && schoolId > 0L) {
            for (path in homeworkPaths(personId, schoolId, start, end)) {
                val result = api.get<JsonElement>(path, JsonElement::class.java)
                if (result.isSuccess) {
                    items = DnevnikHomeworkMapper.toHomeworkItems(
                        entries = parseEntries(result.getOrThrow()),
                        subjectNames = subjectNames
                    )
                    break
                }
                val failure = result.exceptionOrNull() ?: DnevnikApiError.EmptyBody
                if (failure is DnevnikApiError.Unauthorized) return fail(failure)
                if (error == null) error = failure
            }
        }

        if (items.isNullOrEmpty() && personId > 0L && groupId > 0L) {
            val result = api.get<DnevnikScheduleResponse>(
                "persons/$personId/groups/$groupId/schedules?startDate=$start&endDate=$end",
                DnevnikScheduleResponse::class.java
            )
            if (result.isSuccess) {
                items = DnevnikHomeworkMapper.toHomeworkItemsFromSchedule(
                    result.getOrThrow(),
                    subjectNames
                )
            } else {
                val failure = result.exceptionOrNull() ?: DnevnikApiError.EmptyBody
                if (failure is DnevnikApiError.Unauthorized) return fail(failure)
                if (error == null) error = failure
            }
        }

        if (items != null) {
            val merged = mergeDoneState(deduplicateHomework(items))
            session.cachedDnevnikHomeworkList = merged
            _isOffline.value = false
            return Result.success(merged)
        }

        val failure = error ?: DnevnikApiError.EmptyBody
        if (failure is DnevnikApiError.Network) {
            val cached = session.cachedDnevnikHomeworkList.orEmpty()
            if (cached.isNotEmpty()) {
                _isOffline.value = true
                return Result.success(cached)
            }
        }
        return fail(failure)
    }

    /** Отмечает задание выполненным локально и сохраняет состояние в кэш. */
    fun toggleDone(id: String): List<HomeworkItem> {
        val current = session.cachedDnevnikHomeworkList.orEmpty()
        val updated = current.map { item ->
            if (item.id == id) item.copy(isDone = !item.isDone) else item
        }
        session.cachedDnevnikHomeworkList = updated
        return updated
    }

    private fun mergeDoneState(items: List<HomeworkItem>): List<HomeworkItem> {
        val doneIds = session.cachedDnevnikHomeworkList.orEmpty()
            .filter { it.isDone }
            .map { it.id }
            .toSet()
        if (doneIds.isEmpty()) return items
        return items.map { item ->
            if (!item.isDone && item.id in doneIds) item.copy(isDone = true) else item
        }
    }

    private fun deduplicateHomework(items: List<HomeworkItem>): List<HomeworkItem> {
        val merged = LinkedHashMap<String, HomeworkItem>()
        val entryIdToKey = mutableMapOf<Long, String>()
        val lessonSubjectToKey = mutableMapOf<Pair<Long, String>, String>()

        items.forEach { item ->
            val dateKey = item.rawTargetDate.ifBlank { item.rawDueDate }.trim()
            val entryId = item.homeworkEntryStudentId?.takeIf { it > 0L }
            val lessonKey = item.lessonId?.takeIf { it > 0L }
                ?.let { it to item.subject.trim().lowercase() }
            val fallbackKey = "${item.subject}_${item.description.trim()}_$dateKey"

            val existingKey = entryId?.let { entryIdToKey[it] }
                ?: (if (entryId == null) lessonKey?.let { lessonSubjectToKey[it] } else null)
                ?: fallbackKey

            val existing = merged[existingKey]
            if (existing == null) {
                merged[existingKey] = item
                if (entryId != null) entryIdToKey[entryId] = existingKey
                if (lessonKey != null) lessonSubjectToKey.putIfAbsent(lessonKey, existingKey)
            } else {
                merged[existingKey] = existing.copy(
                    lessonId = existing.lessonId ?: item.lessonId,
                    homeworkEntryStudentId = existing.homeworkEntryStudentId ?: item.homeworkEntryStudentId,
                    isDone = existing.isDone || item.isDone,
                    hasDigitalTest = existing.hasDigitalTest || item.hasDigitalTest,
                    digitalTestUrl = existing.digitalTestUrl ?: item.digitalTestUrl,
                    materialsCount = maxOf(existing.materialsCount, item.materialsCount),
                    materialRefs = existing.materialRefs?.takeIf { it.isNotEmpty() } ?: item.materialRefs
                )
                if (entryId != null) entryIdToKey[entryId] = existingKey
            }
        }
        return merged.values.toList()
    }

    private fun parseEntries(element: JsonElement?): List<DnevnikHomeworkEntry> {
        if (element == null || element.isJsonNull) return emptyList()
        return when {
            element.isJsonArray -> element.asJsonArray.mapNotNull { item ->
                runCatching {
                    gson.fromJson(item, DnevnikHomeworkEntry::class.java)
                }.getOrNull()
            }
            element.isJsonObject -> listOfNotNull(
                runCatching {
                    gson.fromJson(element, DnevnikHomeworkEntry::class.java)
                }.getOrNull()
            )
            else -> emptyList()
        }
    }

    private suspend fun ensureSubjectNames(groupId: Long): Map<Long, String> {
        subjectNamesCache?.let { return it }
        if (groupId <= 0L) return emptyMap()
        val result = api.get<List<DnevnikSubject>>(
            "edu-groups/$groupId/subjects",
            SUBJECT_LIST_TYPE
        )
        val names = result.getOrNull().orEmpty().mapNotNull { subject ->
            val id = subject.id ?: return@mapNotNull null
            val name = subject.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            id to name
        }.toMap()
        if (names.isNotEmpty()) {
            subjectNamesCache = names
        }
        return names
    }

    private fun homeworkPaths(
        personId: Long,
        schoolId: Long,
        start: String,
        end: String
    ): List<String> = listOf(
        "persons/$personId/schools/$schoolId/homeworks?startDate=$start&endDate=$end",
        "persons/$personId/school/$schoolId/homeworks?startDate=$start&endDate=$end",
        "users/me/school/$schoolId/homeworks?startDate=$start&endDate=$end"
    )

    private fun <T> fail(error: Throwable): Result<T> {
        if (error is DnevnikApiError.Unauthorized) {
            session.logoutDnevnik()
            _unauthorized.tryEmit(Unit)
        }
        return Result.failure(error)
    }

    private companion object {
        val SUBJECT_LIST_TYPE: Type = object : TypeToken<List<DnevnikSubject>>() {}.type
    }
}
