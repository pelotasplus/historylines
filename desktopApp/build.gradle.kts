import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(projects.sharedUI)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutinesSwing)
    testImplementation(libs.kotlin.test)
}

compose.desktop {
    application {
        mainClass = "dev.pelotasplus.historyline.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Historyline"
            packageVersion = "1.0.0"
            description = "Historyline 1914-1918, for the files of the original"
            macOS {
                bundleID = "dev.pelotasplus.historyline"
                iconFile = file("icons/historyline.icns")
            }
            windows {
                iconFile = file("icons/historyline.ico")
                menu = true
                shortcut = true
                upgradeUuid = "f58c1e28-15bd-4a7d-8e9d-9f4e9e70a876"
            }
            linux { iconFile = file("src/main/resources/icon.png") }
        }
    }
}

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
    testLogging {
        events("skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Paths on the command line and ./game-data count from the project, not from desktopApp.
tasks.withType<JavaExec>().configureEach { workingDir = rootProject.projectDir }
