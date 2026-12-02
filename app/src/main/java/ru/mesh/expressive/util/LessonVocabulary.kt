package ru.mesh.expressive.util

import ru.mesh.expressive.data.dnevnik.model.DnevnikSchool

/**
 * Терминология занятия: в школе — «урок», в колледже/СПО — «пара».
 *
 * Формы подставляются по правилам русского языка: 1 пара, 2 пары, 5 пар.
 */
enum class LessonTerm(
    val one: String,
    val few: String,
    val many: String
) {
    SCHOOL("урок", "урока", "уроков"),
    COLLEGE("пара", "пары", "пар");

    fun plural(count: Int): String {
        val mod100 = count % 100
        val mod10 = count % 10
        return when {
            mod100 in 11..14 -> many
            mod10 == 1 -> one
            mod10 in 2..4 -> few
            else -> many
        }
    }

    companion object {
        fun forCollege(isCollege: Boolean): LessonTerm = if (isCollege) COLLEGE else SCHOOL
    }
}

object LessonVocabulary {

    fun term(isCollege: Boolean): LessonTerm = LessonTerm.forCollege(isCollege)

    /** «1 урок», «2 урока», «5 уроков» / «1 пара», «2 пары», «5 пар». */
    fun withCount(count: Int, isCollege: Boolean): String =
        "$count ${term(isCollege).plural(count)}"

    /** Заголовок раздела: «Уроки» / «Пары». */
    fun title(isCollege: Boolean): String = if (isCollege) "Пары" else "Уроки"

    /** «Расписание уроков» / «Расписание пар». */
    fun scheduleTitle(isCollege: Boolean): String =
        if (isCollege) "Расписание пар" else "Расписание уроков"

    /** «Нет уроков» / «Нет пар». */
    fun empty(isCollege: Boolean): String = if (isCollege) "Нет пар" else "Нет уроков"

    /** «Уроков сегодня: N» / «Пар сегодня: N». */
    fun todayCount(count: Int, isCollege: Boolean): String =
        if (isCollege) "Пар сегодня: $count" else "Уроков сегодня: $count"

    /** «На выбранный день уроков в расписании нет» / «…пар…». */
    fun emptyScheduleSubtitle(isCollege: Boolean): String =
        if (isCollege) "На выбранный день пар в расписании нет"
        else "На выбранный день уроков в расписании нет"

    /** «Тема урока» / «Тема пары». */
    fun topicTitle(isCollege: Boolean): String = if (isCollege) "Тема пары" else "Тема урока"

    /** «Заданное на этот урок задание» / «Заданное на эту пару задание». */
    fun assignedHomeworkTitle(isCollege: Boolean): String =
        if (isCollege) "Заданное на эту пару задание" else "Заданное на этот урок задание"

    /** «Домашнее задание на этот урок не задано» / «…на эту пару…». */
    fun noHomework(isCollege: Boolean): String =
        if (isCollege) "Домашнее задание на эту пару не задано"
        else "Домашнее задание на этот урок не задано"

    /** «Фото работы к уроку» / «Фото работы к паре». */
    fun workPhotoTitle(isCollege: Boolean): String =
        if (isCollege) "Фото работы к паре" else "Фото работы к уроку"

    /** «Оценка за урок» / «Оценка за пару». */
    fun markForLesson(isCollege: Boolean): String =
        if (isCollege) "Оценка за пару" else "Оценка за урок"

    /** «Рейтинг класса за урок» / «Рейтинг класса за пару». */
    fun classRatingForLesson(isCollege: Boolean): String =
        if (isCollege) "Рейтинг класса за пару" else "Рейтинг класса за урок"

    /** «Задано на урок: …» / «Задано на пару: …». */
    fun assignedOnLesson(target: String, isCollege: Boolean): String =
        if (isCollege) "Задано на пару: $target" else "Задано на урок: $target"

    /** «Уменьшенные карточки уроков…» / «…пар…». */
    fun compactCardsSubtitle(isCollege: Boolean): String =
        if (isCollege) "Уменьшенные карточки пар для плотного отображения"
        else "Уменьшенные карточки уроков для плотного отображения"

    /** «Не показывать в полоске дни без запланированных уроков» / «…пар». */
    fun hideEmptyDaysSubtitle(isCollege: Boolean): String =
        if (isCollege) "Не показывать в полоске дни без запланированных пар"
        else "Не показывать в полоске дни без запланированных уроков"
}

object DnevnikSchoolKind {

    private val COLLEGE_KEYWORDS = listOf(
        "колледж",
        "техникум",
        "училище",
        "спо",
        "среднее профессиональное"
    )

    /**
     * Определяет колледж/СПО по данным школы Дневник.ру.
     *
     * Поле `educationType` в API присутствует, но его значения не подтверждены на реальном
     * колледж-аккаунте, поэтому основной признак — название учреждения. `educationType`
     * сохраняется в модели для последующей проверки.
     */
    fun isCollege(school: DnevnikSchool?): Boolean {
        if (school == null) return false
        val text = listOfNotNull(school.name, school.fullName)
            .joinToString(" ")
            .lowercase()
        if (text.isBlank()) return false
        return COLLEGE_KEYWORDS.any { text.contains(it) }
    }
}
