package ru.mesh.expressive.data.dnevnik

import ru.mesh.expressive.data.dnevnik.model.DnevnikDaySubject
import ru.mesh.expressive.data.dnevnik.model.DnevnikEduGroup
import ru.mesh.expressive.data.dnevnik.model.DnevnikHomework
import ru.mesh.expressive.data.dnevnik.model.DnevnikLesson
import ru.mesh.expressive.data.dnevnik.model.DnevnikMe
import ru.mesh.expressive.data.dnevnik.model.DnevnikPerson
import ru.mesh.expressive.data.dnevnik.model.DnevnikReportingPeriod
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleDay
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleLesson
import ru.mesh.expressive.data.dnevnik.model.DnevnikScheduleResponse
import ru.mesh.expressive.data.dnevnik.model.DnevnikSchool
import ru.mesh.expressive.data.dnevnik.model.DnevnikSubject
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.StudyPeriodOption
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Преобразование ответов Дневник.ру в модели приложения.
 *
 * Маппер не ходит в сеть и не логирует значения: его можно покрывать
 * unit-тестами на синтетическом JSON.
 */
object DnevnikMapper {

    data class PersonName(
        val firstName: String,
        val lastName: String,
        val middleName: String
    )

    fun toStudentProfile(
        me: DnevnikMe,
        person: DnevnikPerson? = null,
        group: DnevnikEduGroup? = null,
        school: DnevnikSchool? = null
    ): StudentProfile {
        val rawShortName = person?.shortName ?: me.shortName
        val name = parseShortName(rawShortName)
        val personId = me.personId ?: person?.id ?: 0L
        return StudentProfile(
            id = (me.userId ?: 0L).takeIf { it > 0L }?.toString().orEmpty(),
            personId = personId,
            classUid = group?.id?.toString().orEmpty(),
            schoolId = group?.schoolId ?: 0L,
            firstName = name.firstName,
            lastName = name.lastName,
            middleName = name.middleName,
            greetingName = resolveGreetingName(rawShortName, name),
            className = group?.name.orEmpty(),
            schoolName = school?.name?.takeIf { it.isNotBlank() }
                ?: school?.fullName.orEmpty()
        )
    }

    fun toStudyPeriods(
        periods: List<DnevnikReportingPeriod>,
        today: LocalDate = LocalDate.now()
    ): List<StudyPeriodOption> = periods.map { period ->
        val start = normalizeDate(period.start)
        val finish = normalizeDate(period.finish)
        StudyPeriodOption(
            id = period.id?.toString().orEmpty(),
            title = period.name.orEmpty(),
            shortTitle = period.name.orEmpty(),
            startDate = start,
            endDate = finish,
            isCurrent = isWithin(start, finish, today)
        )
    }

    fun toWeekSchedule(
        response: DnevnikScheduleResponse,
        fallbackSubjects: Map<Long, String> = emptyMap()
    ): Map<String, List<LessonScheduleItem>> {
        val days = response.days.orEmpty()
        return days.associate { day ->
            val date = normalizeDate(day.date).ifBlank {
                normalizeDate(day.lessons?.firstOrNull()?.date)
            }
            date to toDayLessons(day, fallbackSubjects)
        }
    }

    fun toDayLessons(
        day: DnevnikScheduleDay,
        fallbackSubjects: Map<Long, String> = emptyMap()
    ): List<LessonScheduleItem> {
        val subjectNames = subjectNames(day.subjects.orEmpty(), fallbackSubjects)
        val teacherNames = day.teachers.orEmpty().mapNotNull { teacher ->
            val person = teacher.person ?: return@mapNotNull null
            val id = person.id ?: return@mapNotNull null
            id to person.shortName.orEmpty()
        }.toMap()
        val homeworkByLesson = homeworkByLesson(day.homeworks.orEmpty())

        return day.lessons.orEmpty().map { lesson ->
            toLessonItem(
                lesson = lesson,
                date = normalizeDate(day.date),
                subjectNames = subjectNames,
                teacherNames = teacherNames,
                homeworkByLesson = homeworkByLesson
            )
        }.sortedBy { it.lessonNumber }
    }

    fun toLessonItemsFromFallback(lessons: List<DnevnikLesson>): List<LessonScheduleItem> =
        lessons.map { lesson ->
            LessonScheduleItem(
                id = lesson.id?.toString().orEmpty(),
                subject = lesson.subject?.name.orEmpty(),
                subjectId = lesson.subject?.id ?: 0L,
                date = normalizeDate(lesson.date),
                lessonNumber = lesson.number ?: 0,
                startTime = "",
                endTime = "",
                room = "",
                teacherName = lesson.teachersStr.orEmpty()
                    .filter { it.isNotBlank() }
                    .joinToString(", "),
                homework = lesson.works.orEmpty()
                    .mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
                    .joinToString("; ")
                    .takeIf { it.isNotBlank() },
                topic = lesson.title?.takeIf { it.isNotBlank() }
            )
        }.sortedBy { it.lessonNumber }

    fun toWeekScheduleFromFallback(
        lessons: List<DnevnikLesson>
    ): Map<String, List<LessonScheduleItem>> =
        toLessonItemsFromFallback(lessons).groupBy { it.date }

    fun parseShortName(value: String?): PersonName {
        val tokens = value.orEmpty().trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        return when {
            tokens.isEmpty() -> PersonName("", "", "")
            tokens.size >= 3 -> PersonName(
                firstName = tokens[1],
                lastName = tokens[0],
                middleName = tokens.drop(2).joinToString(" ")
            )
            tokens.size == 2 && tokens[1].contains('.') -> {
                val initials = tokens[1].replace(".", "").trim()
                PersonName(
                    firstName = initials.take(1),
                    lastName = tokens[0],
                    middleName = initials.drop(1).take(1)
                )
            }
            tokens.size == 2 -> PersonName(
                firstName = tokens[1],
                lastName = tokens[0],
                middleName = ""
            )
            else -> PersonName(
                firstName = "",
                lastName = tokens[0],
                middleName = ""
            )
        }
    }

    fun resolveGreetingName(value: String?, parsed: PersonName): String {
        val tokens = value.orEmpty().trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
        if (tokens.size >= 2) {
            val second = tokens[1]
            val isDottedInitial = second.contains('.')
            val isInitial = isDottedInitial || second.length == 1
            if (!isInitial) return second
            if (!isDottedInitial && second.length == 1 && tokens[0].length > 1) {
                return tokens[0]
            }
        }
        return parsed.firstName
    }

    fun normalizeDate(value: String?): String =
        value.orEmpty().substringBefore('T').trim()

    private fun toLessonItem(
        lesson: DnevnikScheduleLesson,
        date: String,
        subjectNames: Map<Long, String>,
        teacherNames: Map<Long, String>,
        homeworkByLesson: Map<Long, String>
    ): LessonScheduleItem {
        val subjectId = lesson.subjectId ?: 0L
        val times = parseHours(lesson.hours)
        return LessonScheduleItem(
            id = lesson.id?.toString().orEmpty(),
            subject = subjectNames[subjectId].orEmpty(),
            subjectId = subjectId,
            date = date.ifBlank { normalizeDate(lesson.date) },
            lessonNumber = lesson.number ?: 0,
            startTime = times.first,
            endTime = times.second,
            room = listOfNotNull(lesson.place, lesson.building, lesson.floor)
                .map { it.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty(),
            teacherName = lesson.teachers.orEmpty()
                .mapNotNull { teacherNames[it] }
                .filter { it.isNotBlank() }
                .joinToString(", "),
            homework = lesson.id?.let { homeworkByLesson[it] }?.takeIf { it.isNotBlank() },
            topic = lesson.title?.takeIf { it.isNotBlank() }
        )
    }

    private fun subjectNames(
        subjects: List<DnevnikDaySubject>,
        fallback: Map<Long, String>
    ): Map<Long, String> {
        val fromDay = subjects.mapNotNull { subject ->
            val id = subject.id ?: return@mapNotNull null
            val name = subject.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            id to name
        }.toMap()
        return fallback + fromDay
    }

    private fun homeworkByLesson(homeworks: List<DnevnikHomework>): Map<Long, String> =
        homeworks
            .filter { it.lesson != null }
            .groupBy { it.lesson ?: 0L }
            .mapValues { (_, items) ->
                items.mapNotNull { it.text?.trim()?.takeIf(String::isNotEmpty) }
                    .joinToString("; ")
            }
            .filterValues { it.isNotBlank() }

    private fun parseHours(value: String?): Pair<String, String> {
        val raw = value.orEmpty().trim()
        if (raw.isEmpty()) return "" to ""
        val parts = raw.split('-').map { it.trim() }.filter { it.isNotEmpty() }
        return when {
            parts.size >= 2 -> parts[0] to parts[1]
            else -> raw to ""
        }
    }

    private fun isWithin(start: String, end: String, today: LocalDate): Boolean {
        if (start.isBlank() || end.isBlank()) return false
        return try {
            val startDate = LocalDate.parse(start)
            val endDate = LocalDate.parse(end)
            !today.isBefore(startDate) && !today.isAfter(endDate)
        } catch (_: DateTimeParseException) {
            false
        }
    }
}
