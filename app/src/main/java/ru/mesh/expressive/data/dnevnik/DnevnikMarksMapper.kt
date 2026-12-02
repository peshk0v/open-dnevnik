package ru.mesh.expressive.data.dnevnik

import com.google.gson.JsonElement
import ru.mesh.expressive.data.dnevnik.model.DnevnikFinalMark
import ru.mesh.expressive.data.dnevnik.model.DnevnikLessonLog
import ru.mesh.expressive.data.dnevnik.model.DnevnikMark
import ru.mesh.expressive.data.model.AttendanceMark
import ru.mesh.expressive.data.model.AttendanceType
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.StudyPeriodOption
import ru.mesh.expressive.data.model.SubjectPeriodInfo
import ru.mesh.expressive.data.model.SubjectSummary

/**
 * Преобразование ответов Дневник.ру в [MarkItem] и [SubjectSummary].
 *
 * Отметки «З», «ОСВ», «Н/А», «н», «зачёт», «незачёт» сохраняются в
 * [MarkItem.rawValue], но получают `value = 0` и не участвуют в GPA.
 * Точки («5.») распознаются по признаку точки в ответе.
 */
object DnevnikMarksMapper {

    fun toMarkItems(
        marks: List<DnevnikMark>,
        subjectNames: Map<Long, String> = emptyMap(),
        lessonSubjectIds: Map<Long, Long> = emptyMap(),
        workSubjectIds: Map<Long, Long> = emptyMap()
    ): List<MarkItem> = marks
        .filterNot { isAttendance(it) }
        .map { toMarkItem(it, subjectNames, lessonSubjectIds, workSubjectIds) }
        .filter { it.rawValue.isNotBlank() }

    /**
     * Метки посещаемости («н», «от», «б», «п»). В [toMarkItems] они не попадают,
     * поэтому не участвуют в среднем балле и GPA.
     */
    fun toAttendanceItems(
        marks: List<DnevnikMark>,
        subjectNames: Map<Long, String> = emptyMap(),
        lessonSubjectIds: Map<Long, Long> = emptyMap(),
        workSubjectIds: Map<Long, Long> = emptyMap()
    ): List<AttendanceMark> = marks
        .filter { isAttendance(it) }
        .mapNotNull { mark ->
            val type = toAttendanceType(mark.type) ?: return@mapNotNull null
            val subjectId = subjectIdFor(mark, lessonSubjectIds, workSubjectIds)
            AttendanceMark(
                id = mark.id.orEmpty(),
                date = DnevnikMapper.normalizeDate(mark.date),
                subjectId = subjectId,
                subject = subjectNames[subjectId]
                    ?: subjectNameFrom(mark.subject).orEmpty(),
                type = type,
                label = attendanceLabel(mark.textValue, type),
                comment = mark.comment
            )
        }

    /**
     * Метки посещаемости из журнала (`lesson-log-entries`). В отличие от
     * [DnevnikMark], эти записи не попадают в список оценок вообще.
     */
    fun toAttendanceItemsFromLogs(
        logs: List<DnevnikLessonLog>,
        subjectNames: Map<Long, String> = emptyMap(),
        lessonSubjectIds: Map<Long, Long> = emptyMap(),
        lessonDates: Map<Long, String> = emptyMap()
    ): List<AttendanceMark> = logs.mapNotNull { log ->
        val type = toAttendanceType(log.status) ?: return@mapNotNull null
        val subjectId = log.lesson?.let { lessonSubjectIds[it] } ?: 0L
        val date = log.lesson?.let { lessonDates[it] }?.takeIf { it.isNotBlank() }
            ?: DnevnikMapper.normalizeDate(log.date ?: log.createdDate)
        AttendanceMark(
            id = log.id?.toString().orEmpty(),
            date = date,
            subjectId = subjectId,
            subject = subjectNames[subjectId].orEmpty(),
            type = type,
            label = attendanceLogLabel(log.status, type),
            comment = log.comment
        )
    }

    fun toMarkItem(
        mark: DnevnikMark,
        subjectNames: Map<Long, String> = emptyMap(),
        lessonSubjectIds: Map<Long, Long> = emptyMap(),
        workSubjectIds: Map<Long, Long> = emptyMap()
    ): MarkItem {
        val subjectId = subjectIdFor(mark, lessonSubjectIds, workSubjectIds)
        val rawValue = mark.textValue?.takeIf { it.isNotBlank() }
            ?: rawMark(mark.mark).orEmpty()
        val isPoint = mark.isPoint == true ||
            rawValue.trim().endsWith(".") ||
            !mark.pointDate.isNullOrBlank()
        return MarkItem(
            id = mark.id.orEmpty(),
            subject = subjectNames[subjectId]
                ?: subjectNameFrom(mark.subject).orEmpty(),
            subjectId = subjectId,
            value = numericValue(rawValue),
            rawValue = rawValue,
            isPoint = isPoint,
            pointDate = mark.pointDate,
            weight = mark.weight?.takeIf { it > 0.0 } ?: 1.0,
            date = DnevnikMapper.normalizeDate(mark.date),
            topic = mark.topic.orEmpty(),
            isExam = mark.isExam == true,
            controlFormName = controlForm(mark.controlFormName),
            comment = mark.comment,
            createdAt = mark.createdAt
        )
    }

    private fun isAttendance(mark: DnevnikMark): Boolean =
        toAttendanceType(mark.type) != null

    private fun subjectIdFor(
        mark: DnevnikMark,
        lessonSubjectIds: Map<Long, Long>,
        workSubjectIds: Map<Long, Long>
    ): Long {
        val workId = idFromElement(mark.work)
        return mark.subjectId?.takeIf { it > 0L }
            ?: subjectIdFrom(mark.subject).takeIf { it > 0L }
            ?: mark.lesson?.let { lessonSubjectIds[it] }
            ?: workId?.let { workSubjectIds[it] }
            ?: 0L
    }

    /** Подпись метки: исходный текст («н», «от», «б», «п») или значение по типу. */
    private fun attendanceLabel(textValue: String?, type: AttendanceType): String {
        val raw = textValue?.trim().orEmpty()
        if (raw.isNotEmpty()) return raw
        return when (type) {
            AttendanceType.PRESENT -> "✓"
            AttendanceType.ABSENT_EXCUSED -> "от"
            AttendanceType.ABSENT_ILLNESS -> "б"
            AttendanceType.ABSENT_UNEXCUSED -> "н"
            AttendanceType.LATE -> "п"
        }
    }

    /** В журнале `type` может быть как «н»/«от», так и «Absent» — берём короткую кириллицу. */
    private fun attendanceLogLabel(type: String?, resolved: AttendanceType): String {
        val raw = type?.trim().orEmpty()
        val isShortCyrillic = raw.length in 1..4 && raw.all { it.isLetter() } &&
            raw.any { it in 'а'..'я' || it == 'ё' }
        return if (isShortCyrillic) raw else attendanceLabel(null, resolved)
    }

    /**
     * Числовое значение только для 2..5. Точка «5.» даёт 5, текстовые
     * отметки («З», «ОСВ», «Н/А», «зачёт») — 0.
     */
    fun numericValue(rawValue: String?): Int {
        val cleaned = rawValue.orEmpty().trim().removeSuffix(".").trim()
        return cleaned.toIntOrNull()?.takeIf { it in 2..5 } ?: 0
    }

    fun toFinalMarks(finalMarks: List<DnevnikFinalMark>): Map<Long, String> =
        finalMarks.mapNotNull { final ->
            val id = final.subjectId ?: subjectIdFrom(final.subject)
            val value = rawMark(final.mark)?.trim()
            if (id <= 0L || value.isNullOrBlank()) null else id to value
        }.toMap()

    fun toSubjectSummaries(
        marks: List<MarkItem>,
        finalMarks: Map<Long, String> = emptyMap(),
        period: StudyPeriodOption? = null,
        subjectAverages: Map<Long, Double> = emptyMap(),
        attendanceBySubject: Map<Long, List<AttendanceMark>> = emptyMap()
    ): List<SubjectSummary> = marks
        .groupBy { it.subjectId to it.subject }
        .map { (key, subjectMarks) ->
            val (subjectId, subjectName) = key
            val valid = subjectMarks.filter {
                (!it.isPoint || it.isPointExpired) && it.effectiveValue in 2..5
            }
            val localAverage = if (valid.isEmpty()) {
                0.0
            } else {
                val totalWeight = valid.sumOf { it.weight }
                if (totalWeight > 0.0) {
                    valid.sumOf { it.effectiveValue * it.weight } / totalWeight
                } else {
                    valid.map { it.effectiveValue }.average()
                }
            }
            val average = subjectAverages[subjectId]?.takeIf { it > 0.0 } ?: localAverage
            val finalMark = finalMarks[subjectId]
            val periods = if (period != null) {
                listOf(
                    SubjectPeriodInfo(
                        title = period.title,
                        average = average,
                        fixedValue = finalMark,
                        startDate = period.startDate,
                        endDate = period.endDate,
                        count = subjectMarks.size,
                        marks = subjectMarks
                    )
                )
            } else {
                emptyList()
            }
            SubjectSummary(
                subject = subjectName,
                subjectId = subjectId,
                averageMark = average,
                finalMark = finalMark,
                marks = subjectMarks,
                attendance = attendanceBySubject[subjectId].orEmpty(),
                periods = periods
            )
        }
        .filter { it.marks.isNotEmpty() || it.attendance.isNotEmpty() }
        .sortedWith(compareBy({ it.subject }, { it.subjectId }))

    /** Посещаемость не является отметкой и не попадает в GPA. */
    fun toAttendanceType(type: String?): AttendanceType? =
        when (type.orEmpty().trim().lowercase()) {
            "present", "attend", "attendence", "attend." -> AttendanceType.PRESENT
            "absentexcused", "excused", "respectful", "respectfulabsence", "validabsence",
            "у", "от", "отпущен", "отпуск", "уваж" -> AttendanceType.ABSENT_EXCUSED
            "ill", "sick", "absentillness", "б", "болезнь" -> AttendanceType.ABSENT_ILLNESS
            "late", "опоздание", "оп", "опоздал" -> AttendanceType.LATE
            "absent", "absentunexcused", "unexcused", "pass", "skip", "н", "п", "неуваж" ->
                AttendanceType.ABSENT_UNEXCUSED
            else -> null
        }

    fun rawMark(element: JsonElement?): String? = when {
        element == null || element.isJsonNull -> null
        element.isJsonPrimitive -> element.asJsonPrimitive.asString
        element.isJsonObject -> {
            val obj = element.asJsonObject
            rawMark(obj.get("value"))
                ?: rawMark(obj.get("name"))
                ?: rawMark(obj.get("shortName"))
        }
        else -> null
    }

    private fun idFromElement(element: JsonElement?): Long? {
        if (element == null || element.isJsonNull) return null
        if (element.isJsonPrimitive) {
            return element.asJsonPrimitive.asString.toLongOrNull()
        }
        if (element.isJsonObject) {
            val id = element.asJsonObject.get("id") ?: return null
            return runCatching { id.asJsonPrimitive.asString.toLongOrNull() }.getOrNull()
        }
        return null
    }

    private fun subjectIdFrom(element: JsonElement?): Long {
        if (element == null || element.isJsonNull) return 0L
        if (element.isJsonPrimitive) {
            return runCatching { element.asJsonPrimitive.asLong }.getOrDefault(0L)
        }
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            obj.get("id")?.let { id ->
                runCatching { id.asJsonPrimitive.asLong }.getOrNull()?.let { return it }
            }
        }
        return 0L
    }

    private fun subjectNameFrom(element: JsonElement?): String? {
        if (element == null || element.isJsonNull) return null
        if (element.isJsonPrimitive && element.asJsonPrimitive.isString) {
            val value = element.asJsonPrimitive.asString
            return value.takeIf { it.toLongOrNull() == null }
        }
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            return rawMark(obj.get("name")) ?: rawMark(obj.get("shortName"))
        }
        return null
    }

    private fun controlForm(element: JsonElement?): String? {
        if (element == null || element.isJsonNull) return null
        if (element.isJsonPrimitive) return element.asJsonPrimitive.asString
        if (element.isJsonObject) {
            val obj = element.asJsonObject
            return rawMark(obj.get("name")) ?: rawMark(obj.get("title"))
        }
        return null
    }
}
