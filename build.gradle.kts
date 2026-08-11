plugins {
    kotlin("jvm") version "2.1.0" apply false
    kotlin("plugin.serialization") version "2.1.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.0" apply false
    id("org.jetbrains.compose") version "1.7.3" apply false
    id("org.jetbrains.intellij.platform") version "2.5.0" apply false
}

allprojects {
    group = "com.fivesky.fbpublisher"
    version = "1.0.0"
}
