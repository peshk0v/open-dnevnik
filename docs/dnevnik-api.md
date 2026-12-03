# API Дневник.ру (v2) — схема, используемая приложением

Документ описывает только имена полей и типы, зафиксированные реальными
ответами `https://api.dnevnik.ru/v2/`. Значения, идентификаторы, ФИО и
названия школ сюда не попадают.

Авторизация: OAuth implicit через `https://login.dnevnik.ru/oauth2`,
готовый токен передаётся в заголовке `Access-Token`. Cookie хранятся в
`DnevnikCookieJar`. Сторонние домены не используются.

## Наблюдаемые статусы

| Эндпоинт | Статус | Примечание |
| --- | --- | --- |
| `GET users/me` | 200 | базовая учётная запись |
| `GET users/me/context` | 403 | у тестового аккаунта нет доступа; не используется для профиля |
| `GET users/me/schools` | 200 | пустой массив |
| `GET users/me/edu-groups` | 200 | массив числовых id групп |
| `GET persons/{person}` | 200 | краткие данные персоны |
| `GET persons/{person}/edu-groups` | 200 | полные объекты групп (fallback) |
| `GET schools/{school}` | 200 | название школы |
| `GET edu-groups/{group}` | 200 | полный объект группы |
| `GET edu-groups/{group}/reporting-periods` | 200 | массив периодов |
| `GET edu-groups/{group}/subjects` | 200 | массив предметов |
| `GET persons/{person}/groups/{group}/schedules?startDate=&endDate=` | 200 | основное расписание, дни с уроками |
| `GET edu-groups/{group}/lessons/{from}/{to}` | 200 | fallback-расписание, без времени урока |
| `GET persons/{person}/schools/{school}/homeworks?startDate=&endDate=` | 404 | у тестового аккаунта; используется следующий вариант |
| `GET persons/{person}/school/{school}/homeworks?startDate=&endDate=` | 200 | рабочий вариант, ключи `works/subjects/lessons/files/teachers` |
| `GET users/me/school/{school}/homeworks?startDate=&endDate=` | не проверялся | вызывается только если предыдущий вариант не ответил |
| `GET lessons/{lesson}/tasks` | не вызывался | зарезервирован для детализации задания |
| `GET tasks/{task}` | не вызывался | зарезервирован для детализации задания |
| `GET works/{work}` | не вызывался | зарезервирован для детализации работы |
| `GET persons/{person}/schools/{school}/marks/{from}/{to}` | 200 | ключи `type,value,textValue,work,lesson,date,...` |
| `GET persons/{person}/edu-groups/{group}/marks/{from}/{to}` | не проверялся | fallback, если школьный вариант недоступен |
| `GET persons/{person}/reporting-periods/{period}/avg-mark` | не вызывался | серверный средний балл необязателен |
| `GET persons/{person}/edu-groups/{group}/final-marks` | 400 / 200 | `?periodId=` даёт 400; путь `.../reporting-periods/{period}/final-marks` — 200 и пустой массив |
| `GET marks/values` | не вызывался | справочник не требуется для маппинга |
| `GET persons/{person}/lesson-log-entries?startDate=&endDate=` | не вызывался | посещаемость не входит в GPA |

Статусы зафиксированы на устройстве через `adb logcat` по тегу
`DnevnikApi`: в лог попадают только HTTP-статус и имена ключей верхнего
уровня. Строки «не вызывался»/«не проверялся» означают, что приложение
не обращалось к эндпоинту в проверенном сценарии. Если эндпоинт отвечает
403/404, приложение переходит к следующему варианту из таблицы, а для
домашних заданий — к расписанию
`persons/{person}/groups/{group}/schedules`, подтверждённому выше.
Предмет оценки разрешается через `lesson`/`work` из расписания или
`edu-groups/{group}/lessons/{from}/{to}`.

Пустой успешный ответ (например, `[]` или `{"days":[]}`) — это пустое
состояние, а не ошибка.

## Модели

### `users/me` → `DnevnikMe`

```
id              number   // id пользователя
id_str          string
personId        number
personId_str    string
login           string
shortName       string   // «Фамилия И.О.»; разбирается маппером
locale          string
timezone        string
sex             string
birthday        string
roles           string[] // например, EduStudent
phone           string
```

`users/me/context` на тестовом аккаунте вернул 403 и тело
`{type, description}`. Модель `DnevnikContext` содержит только эти ключи;
для построения профиля контекст не требуется.

### `persons/{person}` → `DnevnikPerson`

```
id        number
id_str    string
userId    number
userId_str string
shortName string
sex       string
```

### `schools/{school}` → `DnevnikSchool`

```
id                 number
id_str             string
name               string
fullName           string
city               string
municipality       string
regionid           number
markType           number
timeZone           string
uses_avg           boolean
uses_weighted_avg  boolean
educationType      number
```

### `edu-groups/{group}` → `DnevnikEduGroup`

```
id                 number
id_str             string
schoolID           number
schoolId_str       string
parentIds          number[] | null
parentIds_str      string[] | null
type               string
name               string   // класс / группа
fullName           string
parallel           number
timetable          number
timetable_str      string
status             string
studyyear          number
subjects           DnevnikSubject[]
journaltype        string
educationLanguages null
```

### `edu-groups/{group}/subjects` → `DnevnikSubject[]`

```
id               number
id_str           string
name             string
knowledgeArea    string
knowledgeAreaId  number
fgosSubjectId    number | null
espSubjectName   string | null
externalId       string | null
halfYear         boolean
```

### `edu-groups/{group}/reporting-periods` → `DnevnikReportingPeriod[]`

```
id       number
id_str   string
start    string   // ISO: yyyy-MM-ddTHH:mm:ss
finish   string   // ISO: yyyy-MM-ddTHH:mm:ss
number   number
type     string
name     string
year     number
```

### `persons/{person}/groups/{group}/schedules` → `DnevnikScheduleResponse`

```
days: [
  {
    date: string              // yyyy-MM-ddTHH:mm:ss
    nextDate: string | null
    lessons: [
      {
        id: number
        title: string | null  // тема урока, часто null
        date: string
        number: number        // номер урока
        subjectId: number
        status: string
        resultPlaceId: number | null
        building: string | null
        place: string | null  // кабинет
        floor: number | null
        hours: string         // "HH:mm - HH:mm"
        works: number[]       // id работ
        teachers: number[]    // id персон
      }
    ]
    marks: array
    works: [
      {
        id, id_str, type, workType, markType, markCount,
        lesson, lesson_str, displayInJournal, status,
        eduGroup, eduGroup_str, text, periodNumber, periodType,
        subjectId, isImportant, targetDate, sentDate, createdBy,
        files, oneDriveLinks, maxMarkValue
      }
    ]
    homeworks: [ /* та же структура, что works */ ]
    subjects: [ { id: number, name: string, knowledgeAreaId: number } ]
    workTypes: [ { id, schoolId, abbreviation, name, isFinal, isImportant, kindId, kind } ]
    lessonLogEntries: array
    teachers: [
      { person: { id, id_str, userId, userId_str, shortName, sex }, role: string }
    ]
  }
]
```

Сопоставление для урока:

- предмет — `days[].subjects[]` по `lesson.subjectId`;
- учитель — `days[].teachers[]` по id из `lesson.teachers`;
- кабинет — `lesson.place`, затем `building`;
- время — `lesson.hours`, разделитель `" - "`;
- домашнее задание — `days[].homeworks[]` по `homework.lesson == lesson.id`;
- тема — `lesson.title`.

Отдельных признаков замены или отмены урока в ответе расписания нет: поле `lesson.status` присутствует, но набор его значений не подтверждён. Поэтому бейджи «Замена» и «Отменено» в расписании не показываются, а учитель берётся из `lesson.teachers`.

### `edu-groups/{group}/lessons/{from}/{to}` → `DnevnikLesson[]`

```
id           number
id_str       string
title        string | null
date         string        // yyyy-MM-ddTHH:mm:ss
number       number
subject: { id, id_str, name, knowledgeArea, knowledgeAreaId,
           fgosSubjectId, espSubjectName, externalId, halfYear }
group        number
status       string
resultPlaceId number | null
works: [ { id, id_str, type, workType, text, targetDate, ... } ]
teachers     number[]
teachers_str string[]     // готовые подписи учителей
```

В fallback-ответе нет поля `hours`, поэтому `startTime`/`endTime`
остаются пустыми; остальные поля маппинга совпадают.

## Правила маппинга

- `StudentProfile.id` — `users/me.id`;
- `personId` — `users/me.personId`;
- `schoolId` — `edu-groups/{group}.schoolID`;
- `className` — `edu-groups/{group}.name`;
- `schoolName` — `schools/{school}.name` (fallback `fullName`);
- `classUid` — строковый id группы;
- `StudyPeriodOption.startDate/endDate` — дата из ISO-строки до `T`;
- `isCurrent` — сегодня внутри периода;
- пустой день недели — пустой список уроков.

## Домашние задания и работы

Ответ `homeworks` встречается в двух формах: контейнер дня или сразу
работа. Модель `DnevnikHomeworkEntry` поддерживает обе; репозиторий
выбирает форму по наличию `homeworks`/`text`.

### `homeworks` → `DnevnikHomeworkEntry[]`

```
id            number
date          string        // дата дня или работы, ISO
homeworks     DnevnikHomework[] | null
lesson        number        // id урока
text          string        // описание задания
subjectId     number
targetDate    string        // срок сдачи, ISO
sentDate      string | null
type          string
workType      string
status        string        // Assigned / Done / ...
markCount     number
files         DnevnikFile[]
oneDriveLinks DnevnikOneDriveLink[]
```

### `lessons/{lesson}/tasks` → `DnevnikTask[]`, `works/{work}` → `DnevnikWork`

```
DnevnikTask:  id, text, type, subjectId, targetDate, files, oneDriveLinks
DnevnikWork:  id, lesson, text, subjectId, targetDate, sentDate, type,
              workType, status, markCount, maxMarkValue, files, oneDriveLinks
DnevnikFile:  id, name, size, url, mime
DnevnikOneDriveLink: id, name, url, type
```

Маппинг в `HomeworkItem`:

- `id` — `id` или стабильный fallback `lesson_targetDate_text`;
- `lessonId` — `lesson`;
- `subject` — название из `edu-groups/{group}/subjects` или `days[].subjects`;
- `description` — `text`;
- `date` — дата дня/урока, `dueDate`/`targetDate` — `targetDate` без `T`;
- `rawDueDate`/`rawTargetDate` — исходный ISO;
- `isDone` — `status` из набора `Done/Completed/Checked/Accepted`;
- `attachments` — `files` + `oneDriveLinks`;
- `materialsCount` — число вложений.

## Оценки

### `marks/{from}/{to}` → `DnevnikMark[]`

`subject`, `mark` и `controlForm` приходят то объектом, то примитивом,
поэтому в модели это `JsonElement`; разбор выполняет
`DnevnikMarksMapper`.

```
id              number | string
mark | value    number | string   // 2..5, «З», «ОСВ», «Н/А», «зачёт»
weight          number            // нет — 1.0
date            string
createdAt       string
subjectId       number
subject         { id, name } | number
topic           string
controlFormName { name } | string
comment         string
isExam          boolean
isPoint         boolean
pointDate       string
```

Правила:

- `MarkItem.value` — только 2..5; для текстовых отметок `0`;
- `MarkItem.rawValue` — исходное значение без изменений;
- точка («5.») даёт `value = 5`, `isPoint = true`;
- `weight` — из ответа, иначе `1.0`;
- `Attend/Absent/Ill/Late/Pass` — `AttendanceType`, в `MarkItem` не попадают.

### `.../final-marks` → `DnevnikFinalMark[]`

```
subjectId  number
subject    { id, name } | number
mark|value number | string
periodId   number
period     { id, name } | number
```

Итоговые отметки сохраняются как `Map<subjectId, String>` и попадают в
`SubjectSummary.finalMark` и `SubjectPeriodInfo.fixedValue`.

### `reporting-periods/{period}/avg-mark` → `DnevnikAvgMark`

```
value | mark | average   number
```

Используется как необязательный серверный средний балл за период; при
ошибке сводка считается по оценкам.

### `lesson-log-entries` → `DnevnikLessonLog[]`

```
id      number
lesson  number
date    string
type    string   // Present / Absent / Ill / Late / Pass
comment string
```

### `marks/values` → `DnevnikMarkValue[]`

```
id        number
value     string
name      string
shortName string
markType  string
```

## Кэш и ошибки

- `cachedDnevnikHomeworkList` — задания Дневник.ру (отдельно от МЭШ);
- `cachedDnevnikMarks` — оценки за последний диапазон;
- `cachedDnevnikSubjectSummaries` + `cachedDnevnikMarksPeriodId` — сводки
  и период, к которому они относятся;
- смена периода очищает кэш оценок;
- при сетевой ошибке возвращается кэш и включается офлайн-плашка;
- при 401 токен очищается, приложение возвращается на экран входа.
