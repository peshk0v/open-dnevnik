package ru.mesh.expressive.data.dnevnik

import ru.mesh.expressive.data.dnevnik.model.DnevnikHomework
import ru.mesh.expressive.data.dnevnik.model.DnevnikHomeworkEntry
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import ru.mesh.expressive.data.dnevnik.model.DnevnikWork
import ru.mesh.expressive.data.model.HomeworkAttachmentItem
import ru.mesh.expressive.data.model.HomeworkItem

/**
 * Преобразование ответов Дневник.ру в [HomeworkItem].
 *
 * Маппер чистый: не ходит в сеть, не логирует значения и работает на
 * синтетических фикстурах в unit-тестах. Нечисловые статусы не влияют на
 * отметки — это отдельный поток.
 */
object DnevnikHomeworkMapper {

    /** Домашние задания из ответа `homeworks` (контейнеры дней или работы). */
    fun toHomeworkItems(
        entries: List<DnevnikHomeworkEntry>,
        subjectNames: Map<Long, String> = emptyMap()
    ): List<HomeworkItem> {
        val items = mutableListOf<HomeworkItem>()
        entries.forEach { entry ->
            val entrySubjectNames = subjectNames + subjectNamesOf(entry)
            val lessonSubjectIds = lessonSubjectIds(entry)
            val lessonDates = lessonDates(entry)
            val dayHomeworks = entry.homeworks.orEmpty()
            when {
                dayHomeworks.isNotEmpty() -> {
                    items += dayHomeworks.map { work ->
                        toHomeworkItem(
                            work = work,
                            assignedDate = lessonDates[work.lesson].orEmpty()
                                .ifBlank { DnevnikMapper.normalizeDate(entry.date) },
                            subjectNames = entrySubjectNames
                        )
                    }
                }
                !entry.works.isNullOrEmpty() -> {
                    items += entry.works.orEmpty().mapNotNull { work ->
                        toHomeworkItemFromWork(
                            work = work,
                            assignedDate = lessonDates[work.lesson].orEmpty()
                                .ifBlank { DnevnikMapper.normalizeDate(entry.date) },
                            subjectNames = entrySubjectNames,
                            lessonSubjectIds = lessonSubjectIds
                        )
                    }
                }
                !entry.text.isNullOrBlank() -> {
                    items += toHomeworkItem(
                        work = DnevnikHomework(
                            id = entry.id,
                            lesson = entry.lesson,
                            text = entry.text,
                            subjectId = entry.subjectId,
                            targetDate = entry.targetDate,
                            date = entry.date,
                            sentDate = entry.sentDate,
                            type = entry.type,
                            workType = entry.workType,
                            status = entry.status,
                            markCount = entry.markCount,
                            files = entry.files,
                            oneDriveLinks = entry.oneDriveLinks
                        ),
                        assignedDate = DnevnikMapper.normalizeDate(entry.date),
                        subjectNames = entrySubjectNames
                    )
                }
            }
        }
        return sortByDueDate(items)
    }

    /** Работа из ответа `works` или дня расписания. */
    fun toHomeworkItemFromWork(
        work: DnevnikWork,
        assignedDate: String = "",
        subjectNames: Map<Long, String> = emptyMap(),
        lessonSubjectIds: Map<Long, Long> = emptyMap()
    ): HomeworkItem {
        val subjectId = work.subjectId?.takeIf { it > 0L }
            ?: work.lesson?.let { lessonSubjectIds[it] }
            ?: 0L
        return toHomeworkItem(
            work = DnevnikHomework(
                id = work.id,
                lesson = work.lesson,
                text = work.text,
                subjectId = subjectId,
                targetDate = work.targetDate,
                sentDate = work.sentDate,
                type = work.type,
                workType = work.workType,
                status = work.status,
                markCount = work.markCount,
                maxMarkValue = work.maxMarkValue,
                files = work.files,
                oneDriveLinks = work.oneDriveLinks
            ),
            assignedDate = assignedDate,
            subjectNames = subjectNames
        )
    }

    /** Домашние задания из дня расписания (подтверждённый эндпоинт этапа 3). */
    fun toHomeworkItemsFromSchedule(
        response: DnevnikScheduleResponse,
        subjectNames: Map<Long, String> = emptyMap()
    ): List<HomeworkItem> {
        val items = mutableListOf<HomeworkItem>()
        response.days.orEmpty().forEach { day ->
            val daySubjects = day.subjects.orEmpty()
                .mapNotNull { subject ->
                    val id = subject.id ?: return@mapNotNull null
                    val name = subject.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                    id to name
                }
                .toMap()
            val names = subjectNames + daySubjects
            val lessonSubjects = day.lessons.orEmpty()
                .mapNotNull { lesson ->
                    val id = lesson.id ?: return@mapNotNull null
                    val subjectId = lesson.subjectId ?: return@mapNotNull null
                    id to subjectId
                }
                .toMap()
            val lessonDates = day.lessons.orEmpty()
                .mapNotNull { lesson ->
                    val id = lesson.id ?: return@mapNotNull null
                    id to DnevnikMapper.normalizeDate(lesson.date)
                }
                .toMap()
            val homeworks = day.homeworks.orEmpty()
            if (homeworks.isNotEmpty()) {
                homeworks.forEach { homework ->
                    items += toHomeworkItem(
                        work = homework,
                        assignedDate = lessonDates[homework.lesson].orEmpty()
                            .ifBlank { DnevnikMapper.normalizeDate(day.date) },
                        subjectNames = names
                    )
                }
            } else {
                day.works.orEmpty().forEach { work ->
                    items += toHomeworkItemFromWork(
                        work = work,
                        assignedDate = lessonDates[work.lesson].orEmpty()
                            .ifBlank { DnevnikMapper.normalizeDate(day.date) },
                        subjectNames = names,
                        lessonSubjectIds = lessonSubjects
                    )
                }
            }
        }
        return sortByDueDate(items)
    }

    /** Домашние задания из массива работ. */
    fun toHomeworkItemsFromWorks(
        works: List<DnevnikWork>,
        subjectNames: Map<Long, String> = emptyMap(),
        lessonDates: Map<Long, String> = emptyMap()
    ): List<HomeworkItem> = sortByDueDate(
        works.mapNotNull { work ->
            val text = work.text.orEmpty()
            if (text.isBlank()) return@mapNotNull null
            toHomeworkItem(
                work = DnevnikHomework(
                    id = work.id,
                    lesson = work.lesson,
                    text = work.text,
                    subjectId = work.subjectId,
                    targetDate = work.targetDate,
                    sentDate = work.sentDate,
                    type = work.type,
                    workType = work.workType,
                    status = work.status,
                    markCount = work.markCount,
                    files = work.files,
                    oneDriveLinks = work.oneDriveLinks
                ),
                assignedDate = work.lesson?.let { lessonDates[it] }.orEmpty(),
                subjectNames = subjectNames
            )
        }
    )

    private fun subjectNamesOf(entry: DnevnikHomeworkEntry): Map<Long, String> =
        entry.subjects.orEmpty().mapNotNull { subject ->
            val id = subject.id ?: return@mapNotNull null
            val name = subject.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            id to name
        }.toMap()

    private fun lessonSubjectIds(entry: DnevnikHomeworkEntry): Map<Long, Long> =
        entry.lessons.orEmpty().mapNotNull { lesson ->
            val id = lesson.id ?: return@mapNotNull null
            val subjectId = lesson.subjectId ?: return@mapNotNull null
            id to subjectId
        }.toMap()

    private fun lessonDates(entry: DnevnikHomeworkEntry): Map<Long, String> =
        entry.lessons.orEmpty().mapNotNull { lesson ->
            val id = lesson.id ?: return@mapNotNull null
            id to DnevnikMapper.normalizeDate(lesson.date)
        }.toMap()

    fun toHomeworkItem(
        work: DnevnikHomework,
        assignedDate: String = "",
        subjectNames: Map<Long, String> = emptyMap()
    ): HomeworkItem {
        val rawDue = work.targetDate.orEmpty()
        val dueDate = DnevnikMapper.normalizeDate(rawDue)
        val subjectId = work.subjectId ?: 0L
        val attachments = buildAttachments(work)
        return HomeworkItem(
            id = resolveId(work),
            lessonId = work.lesson?.takeIf { it > 0L },
            subject = subjectNames[subjectId].orEmpty(),
            subjectId = subjectId,
            description = work.text.orEmpty(),
            date = assignedDate.ifBlank { DnevnikMapper.normalizeDate(work.date) },
            dueDate = dueDate,
            isDone = isDoneStatus(work.status),
            attachments = attachments,
            materialsCount = attachments.size,
            rawDueDate = rawDue,
            rawTargetDate = rawDue,
            targetDate = dueDate,
            assignedDate = assignedDate.ifBlank { DnevnikMapper.normalizeDate(work.date) },
            createdAt = work.sentDate
        )
    }

    fun isDoneStatus(status: String?): Boolean =
        status?.trim()?.lowercase() in DONE_STATUSES

    private fun resolveId(work: DnevnikHomework): String {
        val id = work.id ?: 0L
        if (id > 0L) return id.toString()
        val fallback = "${work.lesson ?: 0L}_${work.targetDate.orEmpty()}_${work.text.orEmpty().take(48)}"
        return fallback
    }

    private fun buildAttachments(work: DnevnikHomework): List<HomeworkAttachmentItem> {
        val files = work.files.orEmpty().mapIndexed { index, file ->
            HomeworkAttachmentItem(
                id = file.id?.toLongOrNull() ?: index.toLong(),
                fileId = file.id?.toLongOrNull(),
                name = file.name.orEmpty(),
                url = file.url.orEmpty()
            )
        }
        val links = work.oneDriveLinks.orEmpty().mapIndexed { index, link ->
            HomeworkAttachmentItem(
                id = link.id?.toLongOrNull() ?: (files.size + index).toLong(),
                name = link.name.orEmpty(),
                url = link.url.orEmpty()
            )
        }
        return files + links
    }

    private fun sortByDueDate(items: List<HomeworkItem>): List<HomeworkItem> =
        items.sortedWith(
            compareBy<HomeworkItem> { it.dueDate.ifBlank { "9999-99-99" } }
                .thenBy { it.subject }
                .thenBy { it.id }
        )

    private val DONE_STATUSES = setOf(
        "done", "completed", "complete", "checked", "accepted", "выполнено", "принято"
    )
}
