plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    systemProperty("user.language", "en") // tests compare English messages
}

// Standalone fat jar for the `fbpub` CLI (core deps only — no Compose/Skiko).
tasks.register<Jar>("cliJar") {
    archiveFileName.set("fbpub.jar")
    destinationDirectory.set(layout.buildDirectory.dir("cli"))
    manifest { attributes["Main-Class"] = "com.fivesky.fbpublisher.cli.MainKt" }
    from(sourceSets["main"].output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.endsWith("jar") }
            .map { zipTree(it) }
    })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/versions/**")
}

// Convenience: run the CLI via Gradle (`./gradlew :core:runCli --args="list"`).
tasks.register<JavaExec>("runCli") {
    group = "application"
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.fivesky.fbpublisher.cli.MainKt")
}
