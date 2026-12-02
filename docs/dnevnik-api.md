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
