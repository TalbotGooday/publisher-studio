import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core"))
    implementation("com.fivesky.docking:docking:0.1.0") // ../compose-docking-system (includeBuild)
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
}

compose.desktop {
    application {
        mainClass = "com.fivesky.fbpublisher.MainKt"
        nativeDistributions {
            modules("java.net.http", "jdk.crypto.ec") // webhooks: HttpClient + HTTPS
            modules("jdk.localedata") // month names in languages other than English
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "publisher-studio"
            packageVersion = "1.0.0"
            description = "Manage Android projects: build and distribute to Firebase App Distribution"
            vendor = "5sky"
            linux { iconFile.set(project.file("src/main/resources/icon.png")) }
        }
    }
}
