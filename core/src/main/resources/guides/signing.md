# Sign release builds

Google Play accepts only signed release bundles, and a release APK must be signed to install on a
device. Debug builds are signed automatically.

## 1. Create an upload key

Already publishing this app? Use its existing upload key and skip this step.

```
keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
```

Keep the file and its passwords outside the repository, with a backup.

## 2. Save the passwords

Create `keystore.properties` in the project's root folder and add it to `.gitignore`:

```
storeFile=/home/me/keys/upload.jks
storePassword=...
keyAlias=upload
keyPassword=...
```

## 3. Connect the key in Gradle

In the app module's `build.gradle.kts`:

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

The `import` goes at the very top of the file. Merge the rest into the blocks you already have.

## 4. Check it

Run this in the project folder. The release variant must show your key, not `null`:

```
./gradlew signingReport
```

## Two different keys

With Play App Signing, your **upload key** only proves that the bundle comes from you. Google signs
what users install with a separate **app signing key**. If you lose the upload key, the account owner
can request a reset in Play Console.

Sign-in, Maps and similar services check the app signing key. Copy its SHA-1 and SHA-256 from the app
signing page in Play Console into your Firebase project, or they may fail in builds from the store.
