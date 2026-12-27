import java.util.Properties
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

// Files, rules and pictures of the game. Must NOT depend on Compose.
kotlin {
    // Must match :desktopApp, or the desktop run fails with UnsupportedClassVersionError.
    jvmToolchain(17)

    jvm()

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    sourceSets {
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

// Tests against the original. Both folders are task inputs, so a cached run without them is not reused.
val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val gameDir: String = local.getProperty("historyline.game.dir") ?: rootProject.file("../History Lines 1914 To 1918 (1992)(Blue Byte)").path
val capturesDir: String = local.getProperty("historyline.captures.dir") ?: rootProject.file("../captures").path

tasks.withType<Test>().configureEach {
    for ((name, dir) in listOf("historyline.game.dir" to gameDir, "historyline.captures.dir" to capturesDir)) {
        systemProperty(name, dir)
        inputs.files(dir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName(name)
    }
    providers.systemProperty("historyline.pictures").orNull?.let { systemProperty("historyline.pictures", it) }
    testLogging {
        events("skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
