# Publisher Studio

Десктопний застосунок (Compose Multiplatform Desktop, Kotlin) для керування Android-проєктами:
зберігає список проєктів, збирає білд через Gradle і завантажує APK у **Firebase App Distribution**.

## Можливості

- **Автододавання перетягуванням**: перетягни теку(и) Android-проєкту у вікно — застосунок
  знаходить `google-services.json`, витягує **Firebase App ID** (`mobilesdk_app_id`) і package name
  для кожного зареєстрованого застосунку та створює готові конфігурації (по одній на кожен app).
  Якщо `google-services.json` немає — проєкт усе одно додається з порожнім App ID для ручного заповнення.
- **Читання flavor'ів + per-flavor App ID**: застосунок парсить `productFlavors { … }` у
  `build.gradle[.kts]` модуля (де лежить `google-services.json`) — підтримує Groovy (`dev { }`) і
  Kotlin DSL (`create("dev")`, `register(...)`), ігнорує закоментовані та вкладені блоки. Для
  кожного flavor'а витягує його `firebaseAppDistribution { appId = …; groups = … }`, тож вибір
  flavor'а одразу підставляє **правильний App ID** (і groups, якщо поле порожнє). Кнопка **Re-scan**
  оновлює список.
- **Вибір груп тестерів зі списку**: групи живуть у Firebase console, тому застосунок тягне їх
  звідти через `firebase appdistribution:groups:list` (номер проєкту береться з App ID) і показує
  чіпами з кількістю тестерів — клік вмикає/вимикає групу. Список оновлюється автоматично при
  виборі проєкту (і кешується на App ID), кнопка **Refresh** перечитує його примусово. Поле з
  комами лишилось для ручного вводу.
- **Вибір типу білда**: випадайка **Release / Debug** — таск компонується як
  `assemble<Flavor><BuildType>` (напр. `assembleBeekeeperDebug`). Debug-білд теж вантажиться у Firebase.
- Список Android-проєктів із персистентним збереженням (`~/.firebase-publisher/projects.json`).
- Для кожного проєкту налаштовуються: шлях, іконка (типово `app/src/main/res/mipmap-*/ic_launcher.webp|png`), Gradle-таск, App ID, групи/тестери, release notes.
- Дії:
  - **Build** — лише `./gradlew <task>`;
  - **Build & Distribute** — білд, автопошук APK, завантаження у Firebase;
  - **Build & Launch** — білд, `adb install -r` на підключений девайс/емулятор і запуск застосунку
    (package + launcher activity читаються з APK через `aapt dump badging`);
  - **Distribute last APK** — завантажити останній зібраний APK без ребілду;
  - **Clean** (блок **Troubleshooting**) — `gradlew clean` і зупинка вільних (IDLE) Gradle daemon-ів, щоб наступний білд ішов з нуля —
    напр. після зміни `local.properties`.
- **Troubleshooting** — **Check setup** перевіряє теку проєкту, Firebase CLI і вхід, App ID, Android SDK та девайси;
  поруч **Clean**, **Restart adb** і список типових проблем.
- **Published builds** — список релізів, уже завантажених у вибраний Firebase app; клік відкриває реліз у консолі.
- **Google Play** — збирає release App Bundle (`bundle<Flavor>Release`) і публікує його у вибраний трек:
  internal, closed (`alpha`), open (`beta`), production чи власний. Кожен розробник використовує свій ключ
  service account; у `projects.json` зберігається лише шлях до нього. Production без підтвердження лишається чернеткою.
- **Guides** — вбудовані інструкції. Новий туторіал: Markdown-файл у `core/src/main/resources/guides/` + рядок у
  `guide/Guide.kt`; він з'явиться і в застосунку, і в плагіні.
- **Мова інтерфейсу** — українська й англійська, перемикається в блоці **Settings / Налаштування** без перезапуску
  (типово — як у системі). Вибір зберігається в `~/.firebase-publisher/settings.json`; плагін підхоплює його, коли
  проєкт відкривають знову. CLI `fbpub` завжди англійською, щоб не ламати скрипти.
  Нова мова: `core/src/main/resources/i18n/strings_<мова>.properties`, інструкції в `resources/guides/<мова>/` і код
  мови в `LANGUAGES` (`i18n/Strings.kt`); повноту перекладу перевіряють тести.
- Живий лог виконання з підсвіткою.
- **Logcat** — живий `adb logcat` вибраного застосунку: стежить за pid між перезапусками, фільтри в синтаксисі Android Studio
  з regex, історія фільтрів, вибір пакета зі списку запущених, налаштовувані колонки. Довідка: `core/src/main/resources/guides/uk/logcat.md`.
- Індикатор наявності/версії `firebase` CLI.

## Вимоги

- **JDK 17** (є в системі).
- **Firebase CLI** (`firebase-tools`), авторизований через `firebase login`.
  - firebase-tools 15+ потребує **Node.js ≥ 20**. Якщо `node` у PATH старіший, застосунок
    автоматично шукає новіший Node (`~/.nvm`, `~/.gradle/nodejs`, `~/.fnm`) і підставляє його
    у PATH лише для виклику `firebase` — див. `Runner.nodeBinDir()`.
- Кожен Android-проєкт має власний `gradlew` у своїй теці.
- Для **Build & Launch** / `fbpub launch` — Android SDK з `adb` (platform-tools) і `aapt`
  (build-tools) та підключений девайс/емулятор. SDK шукається в `$ANDROID_HOME` /
  `$ANDROID_SDK_ROOT`, далі `~/Android/Sdk` (Linux), `~/Library/Android/sdk` (macOS).

## Запуск

```bash
./gradlew :app:run
```

## CLI — `fbpub`

Той самий рушій, але з терміналу (зручно для автоматизації / скриптів / агентів). Читає той самий
`~/.firebase-publisher/projects.json`, тож проєкти, налаштовані у GUI, доступні **за іменем**.

```bash
./fbpub list                                              # проєкти
./fbpub info calendar                                     # деталі + per-flavor App ID
./fbpub distribute calendar --flavor beekeeper --type debug   # білд + заливка у Firebase
./fbpub launch calendar --flavor beekeeper --type debug    # білд + install на девайс + запуск
./fbpub build calendar --type release                     # тільки білд
./fbpub add /path/to/project                              # аналіз google-services.json → додати
./fbpub flavors calendar                                  # пересканувати flavor'и
./fbpub app calendar                                      # Firebase-додатки (applicationId) проєкту, * = вибраний
./fbpub app calendar com.example.dev                      # вибрати applicationId для заливки
./fbpub rename calendar "Calendar EU"                      # кастомне ім'я проєкту
./fbpub groups calendar                                   # групи тестерів із Firebase (* = вибрані)
./fbpub groups calendar --set qa,beta                     # зберегти вибір груп у проєкт
./fbpub tracks calendar --key ~/keys/play.json            # треки Google Play, заодно перевірка доступу
./fbpub play calendar --flavor beekeeper --track internal --notes "Що нового"   # білд AAB + публікація
./fbpub gui                                               # десктопний застосунок
```

- `--flavor` компонує таск `assemble<Flavor><Type>` **і** підставляє App ID цього flavor'а.
- `--app <package>` разово вибирає Firebase-додаток (applicationId), має пріоритет над App ID flavor'а.
- `--type debug|release` (типово — з таска проєкту). `--no-build` бере останній зібраний APK без
  ребілда (для `distribute` і `launch`).
- `--device <serial>` (для `launch`) — на який пристрій із `adb devices` ставити. Без нього при
  кількох пристроях `launch` питає в терміналі, а без терміналу (скрипт) — завершується помилкою.
- `launch` (аліас `run`) = `Build & Launch` з GUI: потребує `adb`/`aapt` і девайса в `adb devices`.
- `play` бере ключ, package і трек із проєкту; `--key`, `--package`, `--track` змінюють їх разово. `--draft`
  створює чернетку, а для production справжній реліз робить лише `--rollout`. Налаштування доступу:
  [google-play.md](core/src/main/resources/guides/google-play.md).
- Exit code 0 = успіх. Перший запуск сам збирає jar; `./fbpub --rebuild …` оновлює його після змін коду.

Standalone jar: `core/build/cli/fbpub.jar` (~4 МБ, без Compose) — `./gradlew :core:cliJar`.

**Встановлення в систему** (щоб звати просто `fbpub` звідусіль):
```bash
ln -sf "$PWD/fbpub" ~/.local/bin/fbpub    # ~/.local/bin має бути в $PATH
```
Обгортка стійка до симлінків (`readlink -f`), тож jar/gradle резолвляться відносно репозиторію.

**Автодоповнення bash** (команди, імена проєктів, `--type`, `--flavor` цього проєкту):
```bash
ln -sf "$PWD/completions/fbpub.bash" ~/.local/share/bash-completion/completions/fbpub
```
Активується у новій сесії (або `source completions/fbpub.bash` тут і зараз).

## Збірка нативного пакета

```bash
./gradlew :app:packageDeb        # .deb
./gradlew :app:packageAppImage   # AppImage
```

## Плагін для Android Studio

Той самий рушій (`:core`) як плагін IDE: tool window «Publisher Studio» знизу — консоль
і кнопки Build / Distribute / Run on Device, плюс пікери проєкту, flavor, build type і **груп
тестерів** (мультивибір: список тягнеться з Firebase при відкритті вікна та при зміні проєкту,
пункт **Reload from Firebase** перечитує).

Пікер проєкту показує **всі** записи з `projects.json`, тому можна зібрати чи залити інший
проєкт, не відкриваючи його в IDE. За замовчуванням вибрано той, що відкритий у цьому вікні.

```bash
./gradlew :plugin:buildPlugin      # → plugin/build/distributions/plugin-1.0.0.zip
```

Встановлення: **Settings → Plugins → ⚙ → Install Plugin from Disk…** → вибрати цей zip → Restart.

Плагін бере конфіг із того самого `~/.firebase-publisher/projects.json`, шукаючи проєкт за
шляхом відкритої в IDE теки. Якщо його там немає — при першому запуску тека аналізується
(`google-services.json` + flavors) і додається автоматично, як `fbpub add`.

Корисне:

```bash
./gradlew :plugin:runIde                                  # пісочниця IDE з плагіном
./gradlew :plugin:verifyPlugin -PverifyIde=/path/to/android-studio   # перевірка сумісності API
```

Збирається проти IntelliJ IDEA CE 2024.2 (`since-build 242`, без верхньої межі) — Android API не
використовується, все через `gradlew` / `firebase` / `adb`, тому працює в Android Studio від
Ladybug і новіших (перевірено verifier'ом на AI-261 / Studio 2026.1).

## Налаштування проєкту в застосунку

| Поле | Приклад | Нотатка |
|------|---------|---------|
| Name | `Allyz` | Довільна назва |
| Project path | `/home/me/projects/allyz` | Тека з `gradlew` |
| Gradle task | `assembleRelease` або `assembleFreeRelease` | Кастомний таск/флейвор |
| APK name filter | `free-release` | Опційно, якщо таск дає кілька APK |
| Firebase App ID | `1:1234567890:android:abcdef` | З Firebase console |
| Tester groups | `qa,beta` | Чіпи зі списку Firebase або через кому |
| Testers emails | `a@x.com,b@x.com` | Через кому |
| Release notes | `New build` | Опційно |

APK шукається серед `**/build/outputs/**/*.apk`, свіжіших за момент старту білда.

## Структура (мультимодульна)

```
fbpub                        обгортка CLI
core/  (без Compose — спільне ядро, використовується і GUI, і CLI)
└── com/fivesky/fbpublisher/
    ├── model/Project.kt         модель (kotlinx.serialization)
    ├── model/Variants.kt        flavor/build type → assemble-таск (спільне для CLI та плагіна)
    ├── model/Store.kt           персистентність у ~/.firebase-publisher/projects.json
    ├── analyze/ProjectAnalyzer.kt  розбір google-services.json + productFlavors
    ├── build/Runner.kt          gradle build + пошук APK + firebase distribute (+ Node shim)
    ├── build/Play.kt            Google Play Developer API (service account, edits, треки)
    ├── guide/Guide.kt           вбудовані інструкції + міні-парсер Markdown
    └── cli/Main.kt              CLI-entrypoint `fbpub`
app/   (Compose Desktop GUI, залежить від :core)
└── com/fivesky/fbpublisher/
    ├── Main.kt                  вікно застосунку
    └── ui/App.kt               UI (список, редактор, лог, drag&drop, flavor/build пікери)
plugin/ (плагін IntelliJ/Android Studio, залежить від :core)
└── com/fivesky/fbpublisher/idea/
    ├── FbpubService.kt          конфіг проєкту IDE, консоль, запуск/скасування
    └── FbpubToolWindow.kt       tool window + кнопки та пікери
```
