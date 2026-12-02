package ru.mesh.expressive.data.dnevnik.model

import com.google.gson.JsonElement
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
    @SerializedName("timeZone") val timeZone: String? = null,
    @SerializedName("educationType") val educationType: String? = null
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
    @SerializedName("works") val works: List<DnevnikWork>? = null,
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

/** Файл, приложенный к работе. */
data class DnevnikFile(
    @SerializedName("id") val id: String? = null,
    @SerializedName(value = "name", alternate = ["fileName"]) val name: String? = null,
    @SerializedName("size") val size: Long? = null,
    @SerializedName(value = "url", alternate = ["downloadUrl"]) val url: String? = null,
    @SerializedName("mime") val mime: String? = null
)

/** Ссылка на облачный документ. */
data class DnevnikOneDriveLink(
    @SerializedName("id") val id: String? = null,
    @SerializedName(value = "name", alternate = ["title"]) val name: String? = null,
    @SerializedName("url") val url: String? = null,
    @SerializedName("type") val type: String? = null
)

/** Домашнее задание в дне расписания и в ответе `homeworks`. */
data class DnevnikHomework(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("lesson") val lesson: Long? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName(value = "targetDate", alternate = ["dueDate"]) val targetDate: String? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("sentDate") val sentDate: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("workType") val workType: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("markCount") val markCount: Int? = null,
    @SerializedName("maxMarkValue") val maxMarkValue: Int? = null,
    @SerializedName("files") val files: List<DnevnikFile>? = null,
    @SerializedName("oneDriveLinks") val oneDriveLinks: List<DnevnikOneDriveLink>? = null
)

/**
 * Элемент ответа `homeworks` за диапазон дат.
 *
 * API отдаёт либо контейнер дня (`date` + `homeworks`), либо сразу работу
 * (`lesson`, `text`, `targetDate`). Модель поддерживает обе формы, выбор
 * делает репозиторий.
 */
data class DnevnikHomeworkEntry(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("homeworks") val homeworks: List<DnevnikHomework>? = null,
    @SerializedName("works") val works: List<DnevnikWork>? = null,
    @SerializedName("subjects") val subjects: List<DnevnikDaySubject>? = null,
    @SerializedName("lessons") val lessons: List<DnevnikScheduleLesson>? = null,
    @SerializedName("lesson") val lesson: Long? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName(value = "targetDate", alternate = ["dueDate"]) val targetDate: String? = null,
    @SerializedName("sentDate") val sentDate: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("workType") val workType: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("markCount") val markCount: Int? = null,
    @SerializedName("files") val files: List<DnevnikFile>? = null,
    @SerializedName("oneDriveLinks") val oneDriveLinks: List<DnevnikOneDriveLink>? = null
)

/** Задание урока из `lessons/{lesson}/tasks`. */
data class DnevnikTask(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName("targetDate") val targetDate: String? = null,
    @SerializedName("files") val files: List<DnevnikFile>? = null,
    @SerializedName("oneDriveLinks") val oneDriveLinks: List<DnevnikOneDriveLink>? = null
)

/** Работа (`works/{work}`), в том числе домашнее задание. */
data class DnevnikWork(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("lesson") val lesson: Long? = null,
    @SerializedName("text") val text: String? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName(value = "targetDate", alternate = ["dueDate"]) val targetDate: String? = null,
    @SerializedName("sentDate") val sentDate: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("workType") val workType: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("markCount") val markCount: Int? = null,
    @SerializedName("maxMarkValue") val maxMarkValue: Int? = null,
    @SerializedName("files") val files: List<DnevnikFile>? = null,
    @SerializedName("oneDriveLinks") val oneDriveLinks: List<DnevnikOneDriveLink>? = null
)

/** Справочник значений отметок (`marks/values`). */
data class DnevnikMarkValue(
    @SerializedName("id") val id: Long? = null,
    @SerializedName(value = "value", alternate = ["name"]) val value: String? = null,
    @SerializedName(value = "name", alternate = ["shortName"]) val name: String? = null,
    @SerializedName("shortName") val shortName: String? = null,
    @SerializedName(value = "markType", alternate = ["type"]) val type: String? = null
)

/**
 * Отметка из `marks/{from}/{to}` или `edu-groups/{group}/marks/{from}/{to}`.
 *
 * `subject` и `mark` приходят то объектом, то числом/строкой, поэтому
 * разбираются лениво в [ru.mesh.expressive.data.dnevnik.DnevnikMarksMapper].
 */
data class DnevnikMark(
    @SerializedName(value = "id", alternate = ["id_str"]) val id: String? = null,
    @SerializedName(value = "mark", alternate = ["value", "markValue"]) val mark: JsonElement? = null,
    @SerializedName("textValue") val textValue: String? = null,
    @SerializedName("type") val type: String? = null,
    @SerializedName("weight") val weight: Double? = null,
    @SerializedName("date") val date: String? = null,
    @SerializedName("createdAt") val createdAt: String? = null,
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName("subject") val subject: JsonElement? = null,
    @SerializedName("lesson") val lesson: Long? = null,
    @SerializedName("work") val work: JsonElement? = null,
    @SerializedName("number") val number: Int? = null,
    @SerializedName("topic") val topic: String? = null,
    @SerializedName(value = "controlFormName", alternate = ["controlForm"]) val controlFormName: JsonElement? = null,
    @SerializedName("comment") val comment: String? = null,
    @SerializedName("isExam") val isExam: Boolean? = null,
    @SerializedName(value = "isPoint", alternate = ["point"]) val isPoint: Boolean? = null,
    @SerializedName("pointDate") val pointDate: String? = null
)

/** Итоговая отметка (`.../final-marks`). */
data class DnevnikFinalMark(
    @SerializedName("subjectId") val subjectId: Long? = null,
    @SerializedName("subject") val subject: JsonElement? = null,
    @SerializedName(value = "mark", alternate = ["value", "finalMark"]) val mark: JsonElement? = null,
    @SerializedName("periodId") val periodId: Long? = null,
    @SerializedName("period") val period: JsonElement? = null
)

/** Запись журнала посещаемости (`lesson-log-entries`). */
data class DnevnikLessonLog(
    @SerializedName("id") val id: Long? = null,
    @SerializedName("person") val person: Long? = null,
    @SerializedName("lesson") val lesson: Long? = null,
    @SerializedName("comment") val comment: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("createdDate") val createdDate: String? = null,
    @SerializedName("date") val date: String? = null
)

/** Средний балл за период (`reporting-periods/{period}/avg-mark`). */
data class DnevnikAvgMark(
    @SerializedName(value = "value", alternate = ["mark", "average"]) val value: Double? = null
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
