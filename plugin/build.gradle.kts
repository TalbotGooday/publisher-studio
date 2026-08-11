plugins {
    kotlin("jvm")
    id("org.jetbrains.intellij.platform")
}

kotlin {
    jvmToolchain(21) // the 2024.2+ platform (and Android Studio Ladybug+) runs on JVM 21
}

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

// kotlin-stdlib ships with the IDE; the Kotlin plugin adds it to this module too, so drop it here.
configurations.runtimeClasspath { exclude(group = "org.jetbrains.kotlin") }

dependencies {
    intellijPlatform {
        // Built against IDEA Community: the plugin only shells out to gradlew/firebase/adb,
        // so it needs no Android-specific API and still installs into Android Studio.
        create("IC", "2024.2.5")
    }
    // kotlin-stdlib and kotlinx-coroutines come from the IDE — bundling them breaks the
    // plugin classloader, so take core's classes without those transitive jars.
    implementation(project(":core")) {
        exclude(group = "org.jetbrains.kotlin")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core")
        exclude(group = "org.jetbrains.kotlinx", module = "kotlinx-coroutines-core-jvm")
    }
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
}

intellijPlatform {
    buildSearchableOptions = false // no settings UI to index

    // Optional API-compatibility check against a real IDE install:
    //   ./gradlew :plugin:verifyPlugin -PverifyIde=/path/to/android-studio
    pluginVerification {
        ides { providers.gradleProperty("verifyIde").orNull?.let { local(it) } }
    }
    pluginConfiguration {
        id = "com.fivesky.fbpublisher"
        name = "Firebase Publisher"
        version = project.version.toString()
        vendor { name = "5sky" }
        description = "Build an Android project and push the APK to Firebase App Distribution, " +
            "or install and launch it on a device — from a tool window inside the IDE. " +
            "Shares its project list with the fbpub CLI and the desktop app."
        ideaVersion {
            sinceBuild = "242"
            untilBuild = provider { null } // no upper bound: keep working on newer Studio releases
        }
    }
}
