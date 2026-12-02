package ru.mesh.expressive.data.dnevnik

import ru.mesh.expressive.data.model.HomeworkItem
import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.MarkItem
import ru.mesh.expressive.data.model.StudentProfile
import ru.mesh.expressive.data.model.SubjectSummary

/**
 * Минимальный набор состояния Дневник.ру, нужный клиенту и репозиторию.
 *
 * Реализуется [ru.mesh.expressive.data.local.SessionManager]; отдельный
 * интерфейс позволяет покрывать репозиторий unit-тестами без Android.
 */
interface DnevnikSessionStore {
    var dnevnikAccessToken: String?
    var dnevnikPersonId: Long
    var dnevnikUserId: Long
    var dnevnikSchoolId: Long
    var dnevnikEduGroupId: Long
    var dnevnikUserName: String?
    var dnevnikCookies: String?

    var cachedProfile: StudentProfile?
    var cachedWeekSchedule: Map<String, List<LessonScheduleItem>>?

    /**
     * Кэш домашних заданий Дневник.ру.
     *
     * Отдельный от [ru.mesh.expressive.data.local.SessionManager.cachedHomeworkList]
     * МЭШ-кэша, чтобы источники не перезаписывали данные друг друга.
     */
    var cachedDnevnikHomeworkList: List<HomeworkItem>?

    /** Кэш оценок Дневник.ру за последний загруженный период. */
    var cachedDnevnikMarks: List<MarkItem>?

    /** Кэш сводок по предметам Дневник.ру. */
    var cachedDnevnikSubjectSummaries: List<SubjectSummary>?

    /** Период, к которому относится [cachedDnevnikSubjectSummaries]. */
    var cachedDnevnikMarksPeriodId: String?

    val isDnevnikLoggedIn: Boolean

    /** Школа (false) или колледж/СПО (true) по данным Дневник.ру. */
    var dnevnikIsCollege: Boolean

    fun logoutDnevnik()
}
