package ru.mesh.expressive.data.dnevnik.model

import com.google.gson.annotations.SerializedName

/**
 * Ответ `GET users/me`.
 *
 * В API идентификатор пользователя приходит в поле `id`; имя класса
 * сохраняет привычное приложению имя [userId].
 */
data class DnevnikMe(
    @SerializedName("id") val userId: Long? = null,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("personId") val personId: Long? = null,
    @SerializedName("personId_str") val personIdStr: String? = null,
    @SerializedName("shortName") val shortName: String? = null,
    @SerializedName("timezone") val timezone: String? = null,
    @SerializedName("roles") val roles: List<String> = emptyList()
)

/**
 * Ответ `GET users/me/context`.
 *
 * На тестовом аккаунте эндпоинт вернул 403 и тело `{type, description}`.
 * Успешная схема в документации не зафиксирована, поэтому профиль
 * собирается из `users/me`, группы и школы.
 */
data class DnevnikContext(
    @SerializedName("type") val type: String? = null,
    @SerializedName("description") val description: String? = null
)

/** Ответ `GET persons/{person}`. */
data class DnevnikPerson(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("userId") val userId: Long? = null,
    @SerializedName("userId_str") val userIdStr: String? = null,
    @SerializedName("shortName") val shortName: String? = null,
    @SerializedName("sex") val sex: String? = null
)

/** Ответ `GET schools/{school}`. */
data class DnevnikSchool(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("fullName") val fullName: String? = null,
    @SerializedName("city") val city: String? = null,
    @SerializedName("municipality") val municipality: String? = null,
    @SerializedName("regionid") val regionId: Long? = null,
    @SerializedName("timeZone") val timeZone: String? = null
)

/** Ответ `GET edu-groups/{group}`. */
data class DnevnikEduGroup(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("schoolID") val schoolId: Long? = null,
    @SerializedName("schoolId_str") val schoolIdStr: String? = null,
    @SerializedName("parentIds") val parentIds: List<Long>? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("fullName") val fullName: String? = null,
    @SerializedName("parallel") val parallel: Int? = null,
    @SerializedName("timetable") val timetable: Long? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("studyyear") val studyYear: Int? = null,
    @SerializedName("subjects") val subjects: List<DnevnikSubject>? = null,
    @SerializedName("journaltype") val journalType: String? = null
)

/** Ответ `GET edu-groups/{group}/subjects`. */
data class DnevnikSubject(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("knowledgeArea") val knowledgeArea: String? = null,
    @SerializedName("knowledgeAreaId") val knowledgeAreaId: Long? = null,
    @SerializedName("fgosSubjectId") val fgosSubjectId: Long? = null,
    @SerializedName("espSubjectName") val espSubjectName: String? = null,
    @SerializedName("externalId") val externalId: String? = null,
    @SerializedName("halfYear") val halfYear: Boolean? = null
)

/** Ответ `GET edu-groups/{group}/reporting-periods`. */
data class DnevnikReportingPeriod(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("start") val start: String? = null,
    @SerializedName("finish") val finish: String? = null,
    @SerializedName("number") val number: Int? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("year") val year: Int? = null
)

/** Ответ `GET persons/{person}/groups/{group}/schedules`. */
data class DnevnikScheduleResponse(
    @SerializedName("days") val days: List<DnevnikScheduleDay>? = null
)

/** День расписания. */
data class DnevnikScheduleDay(
    @SerializedName("date") val date: String? = null,
    @SerializedName("nextDate") val nextDate: String? = null,
    @SerializedName("lessons") val lessons: List<DnevnikScheduleLesson>? = null,
    @SerializedName("homeworks") val homeworks: List<DnevnikHomework>? = null,
    @SerializedName("subjects") val subjects: List<DnevnikDaySubject>? = null,
    @SerializedName("teachers") val teachers: List<DnevnikTeacher>? = null
)

/** Урок в основном ответе расписания. */
data class DnevnikScheduleLesson(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("number") val number: Int? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("building") val building: String? = null,
    @SerializedName("place") val place: String? = null,
    @SerializedName("floor") val floor: String? = null,
    @SerializedName("hours") val hours: String? = null,
    @SerializedName("works") val works: List<Long>? = null,
    @SerializedName("teachers") val teachers: List<Long>? = null
)

/** Предмет в дне расписания: id и подпись. */
data class DnevnikDaySubject(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("name") val name: String? = null,
    @SerializedName("knowledgeAreaId") val knowledgeAreaId: Long? = null
)

/** Учитель в дне расписания. */
data class DnevnikTeacher(
    @SerializedName("person") val person: DnevnikPerson? = null,
    @SerializedName("role") val role: String? = null
)

/** Домашнее задание в дне расписания. */
data class DnevnikHomework(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("lesson") val lesson: Long? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName("targetDate") val targetDate: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("workType") val workType: String? = null
)

/** Урок из fallback-ответа `edu-groups/{group}/lessons/{from}/{to}`. */
data class DnevnikLesson(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("id_str") val idStr: String? = null,
    @SerializedName("title") val title: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("number") val number: Int? = null,
    @SerializedName("subject") val subject: DnevnikSubject? = null,
    @SerializedName("group") val group: Long? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("works") val works: List<DnevnikLessonWork>? = null,
    @SerializedName("teachers") val teachers: List<Long>? = null,
    @SerializedName("teachers_str") val teachersStr: List<String>? = null
)

/** Работа (в том числе домашнее задание) в fallback-уроке. */
data class DnevnikLessonWork(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName("targetDate") val targetDate: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("workType") val workType: String? = null
)
