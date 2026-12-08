# Підпис release-білдів

Google Play приймає лише підписані release bundle, а release APK без підпису не встановиться на пристрій.
Debug-білди підписуються автоматично.

## 1. Створіть upload key

Уже публікуєте цей застосунок? Використайте наявний upload key і пропустіть цей крок.

```
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

Зберігайте файл і паролі поза репозиторієм і зробіть резервну копію.

## 2. Збережіть паролі

Створіть `keystore.properties` у кореневій теці проєкту й додайте його в `.gitignore`:

```
storeFile=/home/me/keys/upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

## 3. Підключіть ключ у Gradle

У `build.gradle.kts` модуля застосунку:

```
import java.util.Properties

val keystore = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    signingConfigs {
        create("release") {
            keystore.getProperty("storeFile")?.let { storeFile = file(it) }
            storePassword = keystore.getProperty("storePassword")
            keyAlias = keystore.getProperty("keyAlias")
            keyPassword = keystore.getProperty("keyPassword")
        }
    }
    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
        }
    }
}
```

Рядок `import` має бути на самому початку файлу. Решту додайте до блоків, які у вас уже є.

## 4. Перевірте

Виконайте це в теці проєкту. Для варіанта release має бути ваш ключ, а не `null`:

```
./gradlew signingReport
```

## Два різні ключі

З Play App Signing ваш **upload key** лише підтверджує, що bundle надійшов від вас. Те, що встановлюють
користувачі, Google підписує окремим **app signing key**. Якщо ви втратите upload key, власник акаунта може
попросити скинути його в Play Console.

Вхід через Google, Maps та подібні сервіси перевіряють саме app signing key. Скопіюйте його SHA-1 і SHA-256
зі сторінки підпису застосунку в Play Console у свій проєкт Firebase, інакше в білдах із магазину ці
сервіси можуть не працювати.
