# Подписанная сборка SportSpot v0.9.0

APK предназначен для прямой установки на Android. Публичная публикация выполняется отдельно.

| Параметр | Значение |
|---|---|
| Application ID | com.mirawuse.sportspot |
| versionName | 0.9.0 |
| versionCode | 9 |
| SHA-256 сертификата владельца | Заполнить после проверки своей подписанной сборки |
| SHA-256 финального APK | Из SHA256SUMS.txt после сборки с ключом владельца |

Для следующей публикации увеличивайте versionCode и обновляйте ожидаемую версию в android-release.yml. Для обновлений сохраняйте Application ID и тот же ключ подписи.

## 1. Подготовьте ключ владельца

Если для SportSpot уже есть постоянный релизный keystore, используйте его. Для нового ключа в Android Studio откройте **Build → Generate Signed Bundle / APK → APK → Create new**. Выберите место вне репозитория, запишите alias, задайте сильные пароли и сохраните keystore. Запишите пароли отдельно в защищённом менеджере. Сделайте минимум две проверенные защищённые копии keystore вне Git.

При прямой раздаче APK потеря ключа лишает возможности обновлять уже установленные экземпляры приложения с этой подписью. [Android App Signing](https://developer.android.com/studio/publish/app-signing).

## 2. Соберите Release APK на Windows

Из папки репозитория перейдите в android и используйте PowerShell 7. Укажите проверенный путь к постоянному keystore и alias. Read-Host -MaskInput скрывает ввод пароля и не добавляет его значение в историю команд. JDK 25 и Android SDK настраиваются так же, как для Debug.

~~~powershell
cd android
try {
    $env:SPORTSPOT_RELEASE_STORE_FILE = (Resolve-Path -LiteralPath (Read-Host 'Путь к keystore')).Path
    $env:SPORTSPOT_RELEASE_KEY_ALIAS = Read-Host 'Alias'
    $env:SPORTSPOT_RELEASE_STORE_PASSWORD = Read-Host 'Пароль хранилища' -MaskInput
    $env:SPORTSPOT_RELEASE_KEY_PASSWORD = Read-Host 'Пароль ключа' -MaskInput
    .\gradlew.bat :app:assembleRelease --no-daemon --no-build-cache --no-configuration-cache
    if ($LASTEXITCODE -ne 0) { throw 'Release APK не собран' }
} finally {
    Remove-Item Env:SPORTSPOT_RELEASE_STORE_FILE,Env:SPORTSPOT_RELEASE_KEY_ALIAS,Env:SPORTSPOT_RELEASE_STORE_PASSWORD,Env:SPORTSPOT_RELEASE_KEY_PASSWORD -ErrorAction SilentlyContinue
}
~~~

Для подключения к API заранее задайте существующий публичный ключ SUPABASE_PUBLISHABLE_KEY в окружении или в игнорируемом android/local.properties под ключом supabase.publishableKey. При отсутствии параметров подписи Gradle сообщает их имена. Кеш конфигурации и кеш задач при подписанной сборке отключаются командой выше.

APK создаётся в app/build/outputs/apk/release/app-release.apk. Укажите путь к установленной версии Android SDK Build Tools, если ваш SDK отличается от стандартного расположения:

~~~powershell
$apk = (Resolve-Path 'app/build/outputs/apk/release/app-release.apk').Path
$tools = Join-Path $env:LOCALAPPDATA 'Android/Sdk/build-tools/36.0.0'
& (Join-Path $tools 'apksigner.bat') verify --verbose --print-certs $apk
if ($LASTEXITCODE -ne 0) { throw 'Проверка подписи не прошла' }
& (Join-Path $tools 'aapt2.exe') dump badging $apk
$sha256 = (Get-FileHash -Algorithm SHA256 -LiteralPath $apk).Hash.ToLowerInvariant()
$sums = Join-Path (Split-Path $apk) 'SHA256SUMS.txt'
[IO.File]::WriteAllText($sums, "$sha256  app-release.apk`n", [Text.Encoding]::ASCII)
~~~

Проверьте пакет, версии и отсутствие строки application-debuggable. Сверьте публичный SHA-256 сертификата с SHA-256 своего ключа в Android Studio или в выводе keytool -list -v. Сохраните fingerprint как эталон для следующих выпусков. [Проверка подписи APK](https://developer.android.com/tools/apksigner).

## 3. Настройте GitHub Actions после merge

В **Settings → Environments** создайте окружение release. Разрешите для него ветку master. При наличии required reviewers включите подтверждение владельцем. В secrets окружения добавьте следующие имена:

| Secret | Содержимое |
|---|---|
| SPORTSPOT_RELEASE_KEYSTORE_BASE64 | Байты постоянного keystore в Base64 |
| SPORTSPOT_RELEASE_STORE_PASSWORD | Пароль хранилища |
| SPORTSPOT_RELEASE_KEY_ALIAS | Alias |
| SPORTSPOT_RELEASE_KEY_PASSWORD | Пароль ключа |
| SUPABASE_PUBLISHABLE_KEY | Публичный ключ Supabase. Подходит уже существующий repository secret с тем же именем |

Base64 позволяет передать байты и не шифрует их. Если установлен GitHub CLI и выполнен вход под владельцем, можно отправить Base64 сразу в secret без вывода в терминал:

~~~powershell
$keystore = (Resolve-Path -LiteralPath (Read-Host 'Путь к keystore')).Path
[Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) |
    gh secret set SPORTSPOT_RELEASE_KEYSTORE_BASE64 --repo MiraWUSE/SportSpot --env release
Remove-Variable -Name keystore
~~~

Для ввода через веб-интерфейс отключите историю и синхронизацию буфера обмена. Скопируйте значение без вывода в терминал:

~~~powershell
$keystore = (Resolve-Path -LiteralPath (Read-Host 'Путь к keystore')).Path
Set-Clipboard -Value ([Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)))
Remove-Variable -Name keystore
~~~

Вставьте значение в форму **New environment secret**, сохраните его и замените содержимое буфера командой Set-Clipboard -Value ' '. [GitHub Actions secrets](https://docs.github.com/en/actions/how-tos/write-workflows/choose-what-workflows-do/use-secrets).

После merge и настройки окружения откройте **Actions → SportSpot – signed Release APK (master only) → Run workflow → master**. В сводке успешного запуска появится SHA-256 сертификата. Скачайте артефакт sportspot-v0.9-mvp-release-apk (хранится 7 дней). В нём SportSpot-v0.9.0.apk и SHA256SUMS.txt. Сверьте хеш скачанного APK через Get-FileHash и fingerprint через apksigner. Ветка PR проверяется обычным Android CI. [Ручной запуск GitHub Actions](https://docs.github.com/en/actions/reference/workflows-and-actions/events-that-trigger-workflows#workflow_dispatch).

## 4. Проверьте установку

Проведите первую чистую установку на запасном устройстве или чистом эмуляторе. Например, с помощью adb install и явного serial нужного устройства. У Debug APK обычно другая подпись, поэтому установить Release поверх него нельзя. Удаление старого приложения стирает локальные данные и требует отдельного решения владельца.

Для проверки обновления используйте два последовательных Release APK с одинаковыми Application ID и подписью и возрастающим versionCode. Сначала установите раннюю сборку, затем более новую через adb install -r. Для публичного выпуска зафиксируйте SHA коммита, контрольную сумму APK и ожидаемый fingerprint сертификата владельца.
