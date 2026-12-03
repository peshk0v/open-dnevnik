# Дневник

Клиент Дневник.ру для Android: расписание, домашние задания и оценки в интерфейсе Material 3 Expressive. Работает со школами и колледжами.

[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)](https://www.android.com/)
[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

<p align="center">
  <img src="docs/assets/screenshots/dashboard.webp" width="24%" alt="Главный экран с расписанием на день и средним баллом" />
  <img src="docs/assets/screenshots/schedule.webp" width="24%" alt="Расписание на неделю с уроками и домашними заданиями" />
  <img src="docs/assets/screenshots/homework.webp" width="24%" alt="Список домашних заданий по датам" />
  <img src="docs/assets/screenshots/marks.webp" width="24%" alt="Оценки за период по предметам" />
</p>

## Возможности

- Вход по логину и паролю Дневник.ру или через ЕСИА.
- Профиль ученика: имя, класс или группа, школа или колледж.
- Расписание на день и неделю: время, кабинет, преподаватель, домашнее задание.
- Домашние задания: фильтры «На сегодня», «На завтра», «Все», «Прошлые», «Активные» и отметка выполнения.
- Оценки за период: четверти, семестры или весь год, разбивка по предметам и датам.
- Итоговые оценки и GPA: средний и средневзвешенный балл, прогноз по предмету.
- Нечисловые отметки: «З», «А», «ОСВ», «Н/А» и другие.
- Офлайн-кэш профиля и расписания; отметки о выполнении заданий сохраняются локально.
- Автообновления: проверка новых релизов на GitHub и настраиваемый период обновления данных.
- Определение школы или колледжа: приложение использует «урок» или «пара».
- Светлая и тёмная тема, AMOLED-чёрный и акцентные палитры.
- Material 3 Expressive: крупная типографика, пружинные анимации и выразительные формы.

## Установка

1. Скачайте APK на [странице последнего релиза](https://github.com/peshk0v/open-dnevnik/releases/latest).
2. Разрешите установку приложений из неизвестных источников.
3. Откройте скачанный файл и установите приложение.
4. Войдите в аккаунт Дневник.ру по логину и паролю или через ЕСИА.

Требования: Android 8.0 (API 26) или новее, подключение к интернету и аккаунт Дневник.ру.

> Если новая сборка подписана другим ключом, Android может потребовать удалить предыдущую версию перед установкой.

## Сборка

Требования: JDK 17 и Android SDK 34.

```bash
git clone https://github.com/peshk0v/open-dnevnik.git
cd open-dnevnik
./gradlew assembleDebug
```

Готовый APK: `app/build/outputs/apk/debug/app-debug.apk`.

## Архитектура

- Kotlin, Jetpack Compose, Material 3 Expressive.
- MVVM и однонаправленный поток данных (UDF).
- Kotlin Coroutines и StateFlow.
- OkHttp и Gson для работы с API Дневник.ру.
- Jsoup как fallback для HTML-страниц.
- EncryptedSharedPreferences для токенов и локального кэша.
- Проверка обновлений через GitHub Releases API.

## Ограничения

- Приложение работает только с Дневник.ру.
- Поддержка МЭШ удалена, старые МЭШ-сессии недействительны.
- Доступны только те данные и разделы, которые отдаёт API Дневник.ру.

## Сайт

Сайт проекта: [peshk0v.github.io/open-dnevnik](https://peshk0v.github.io/open-dnevnik/).

Публикация через GitHub Actions:

1. Откройте **Settings → Pages**.
2. В разделе **Build and deployment** выберите **Source: GitHub Actions**.
3. Workflow [`.github/workflows/pages.yml`](.github/workflows/pages.yml) публикует папку `/docs` при push в `main` или при ручном запуске.
4. Jekyll и Docker не используются: на Pages загружается готовый статический артефакт.

## Ссылки

- [Сайт](https://peshk0v.github.io/open-dnevnik/)
- [Релизы и APK](https://github.com/peshk0v/open-dnevnik/releases)
- [Техническая документация API](docs/dnevnik-api.md)

## Лицензия

Форк проекта [mesh-expressive](https://github.com/ametistik1337/mesh_expressive) (ametistik1337), поддерживается [peshk0v](https://github.com/peshk0v/open-dnevnik).
Лицензия [MIT](LICENSE), оригинальное уведомление сохранено в LICENSE.
