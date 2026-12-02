package ru.mesh.expressive.data.dnevnik

import ru.mesh.expressive.data.model.LessonScheduleItem
import ru.mesh.expressive.data.model.StudentProfile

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

    val isDnevnikLoggedIn: Boolean

    fun logoutDnevnik()
}
