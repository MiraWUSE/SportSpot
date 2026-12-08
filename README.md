# SportSpot

[![Android CI](https://github.com/MiraWUSE/SportSpot/actions/workflows/android-ci.yml/badge.svg?branch=master)](https://github.com/MiraWUSE/SportSpot/actions/workflows/android-ci.yml)
[![Kover Domain 83,61%](https://img.shields.io/badge/Kover%20Domain-83.61%25-blue)](#тестирование)
[![Kover Presentation 74,54%](https://img.shields.io/badge/Kover%20Presentation%20logic-74.54%25-blue)](#тестирование)

SportSpot — Android-приложение для поиска общедоступных спортивных площадок, просмотра их характеристик и обмена отзывами с другими пользователями. Требуется Android 7.0 или новее.

## Установка APK

[Скачать SportSpot 1.0](https://github.com/MiraWUSE/SportSpot/releases/download/v1.0/SportSpot-v1.0.apk) · [Все версии в GitHub Releases](https://github.com/MiraWUSE/SportSpot/releases)

[<img src="docs/release/SportSpot-v1.0-qr.png" alt="QR-код для скачивания SportSpot 1.0" width="156">](https://github.com/MiraWUSE/SportSpot/releases/download/v1.0/SportSpot-v1.0.apk)

Ссылка и QR-код заработают после публикации `v1.0`. Скачайте `SportSpot-v1.0.apk` и `SHA256SUMS.txt` из раздела **Assets** релиза. В PowerShell из папки загрузки выполните `Get-FileHash .\SportSpot-v1.0.apk -Algorithm SHA256` и сравните результат с `SHA256SUMS.txt`. Откройте APK на телефоне. Если Android запросит разрешение на установку из выбранного источника, выдайте его для этой установки.

## Возможности

- Поиск по GPS, названию или адресу загруженных площадок. Выбор радиуса, вида спорта, покрытия и освещения, сортировка по расстоянию и названию.
- Карта OpenStreetMap на MapLibre с подгрузкой площадок при перемещении и масштабировании. Список на карте показывает площадки в видимой области.
- Карточка площадки с характеристиками, оценками, отзывами и фотографиями. Пеший маршрут открывается во внешнем картографическом приложении.
- Просмотр в гостевом режиме, вход по электронной почте, личный профиль и избранное. Авторизованные пользователи могут оставлять отзывы, добавлять фотографии и предлагать новые площадки.
- Одобренные площадки и фотографии публикуются после модерации. Вместе с фотографиями Wikimedia Commons показывается атрибуция.
- Просмотр ранее загруженных площадок без сети, фоновое обновление кеша по запросу и ручной повтор при ошибке соединения.

## Скриншоты

<p>
  <img src="docs/release/home.png" alt="Главный экран SportSpot со списком площадок" width="230">
  <img src="docs/release/map.png" alt="Карта спортивных площадок в SportSpot" width="230">
  <img src="docs/release/details.png" alt="Карточка спортивной площадки в SportSpot" width="230">
</p>

## Запуск из исходников

1. Клонируйте репозиторий и откройте каталог `android` в Android Studio. Используйте JDK 25 и установите Android SDK 37 через SDK Manager.
2. Для работы онлайн добавьте свой публичный `sb_publishable_…` ключ в `android/local.properties` под именем `supabase.publishableKey` или задайте переменную окружения `SUPABASE_PUBLISHABLE_KEY`.
3. Выберите запущенный эмулятор или подключённый Android-смартфон и нажмите **Run**. Для сборки Debug APK из каталога `android` в Windows PowerShell используйте `./gradlew.bat :app:assembleDebug`.

Приложение использует Kotlin, Compose и Hilt. Модули `domain`, `data`, `presentation` и `app` отвечают за правила приложения, данные, интерфейс и запуск. Площадки OpenStreetMap загружаются через Supabase Edge Function с Overpass API и кешируются в Room. [Авторы данных OpenStreetMap](https://www.openstreetmap.org/copyright)

## Тестирование

Бейджи Kover показывают снимок покрытия строк на [`453de24`](https://github.com/MiraWUSE/SportSpot/commit/453de24dfe75a3ef20a5f7262d916112fe886c07). Для Presentation измерялась логика экранов и ViewModel. Чтобы воспроизвести расчёт, из каталога `android` выполните `./gradlew.bat :domain:koverXmlReport :presentation:koverXmlReportLogic` в PowerShell.

- [Тест-план и результаты ручной проверки](docs/25-app-testing.docx)
- [Техническое задание](docs/02-tz.docx) · [Архитектура](docs/04-architecture.docx) · [Дизайн-система](docs/05-design-system.docx)
- [Макеты и карта навигации](docs/design)
- [Серверная часть](backend/README.md) · [Описание изменений](CHANGELOG.md)
