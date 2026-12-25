# SoundPad

## Структура
    settings.gradle.kts, build.gradle.kts, gradle.properties
    app/build.gradle.kts
    app/src/main/AndroidManifest.xml
    app/src/main/java/com/example/soundpad/
        SoundPadApp.kt             общие объекты
        MainActivity.kt            разрешения и главный тумблер
        MainScreen.kt              папки, сетка звуков, настройки
        FloatingOverlayService.kt  плавающее окно
        SoundEngine.kt             звук, громкость, вибро, root
        Data.kt                    настройки и файлы
    .github/workflows/apk.yml      сборка APK в GitHub

## Сборка в Android Studio
1. Распакуйте архив, в Android Studio: Open и выберите папку SoundPad.
2. Дождитесь Gradle Sync (нужен интернет). Если попросит SDK 35, согласитесь.
3. Build > Build App Bundle(s) / APK(s) > Build APK(s).
4. Файл: app/build/outputs/apk/debug/app-debug.apk

## Сборка без компьютера с Android Studio
1. Создайте репозиторий на github.com и загрузите в него содержимое папки SoundPad,
   включая скрытую папку .github.
2. Вкладка Actions > Build APK. Когда сборка станет зелёной, скачайте SoundPad-apk.

## Первый запуск
Установите APK, включите тумблер, разрешите показ поверх других приложений,
включите тумблер ещё раз.

## Как звук попадает к собеседнику
Обычный Android не позволяет приложению подмешивать звук в микрофон.
AudioPlaybackCapture только записывает чужое воспроизведение и для этого не подходит.

* Без root: звук идёт из динамика и ловится микрофоном. Нужна громкая связь.
  Шумоподавление и эхоподавление могут глушить звук. Студийного качества не будет.
* С наушниками: приложение пробует играть в наушники и динамик одновременно.
  Не все телефоны это позволяют, а микрофон гарнитуры может не услышать динамик.
* Root: только сотовые звонки и только если в аудиодрайвере есть путь incall music.
  Команды tinymix зависят от чипа. Значения по умолчанию взяты как пример для Qualcomm
  и не проверены. На Pixel (Tensor) они, скорее всего, не подойдут. tinymix должен
  быть установлен на телефоне. Для Discord и Telegram этот способ не работает.
* Shizuku не реализован.
* Надёжный вариант для Discord: зайти в тот же канал с компьютера и пользоваться
  soundpad там, или использовать встроенную звуковую панель Discord.
