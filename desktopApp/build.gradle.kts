import java.util.Properties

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
    }
}

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val gameDir: String = local.getProperty("historyline.game.dir") ?: rootProject.file("../History Lines 1914 To 1918 (1992)(Blue Byte)").path

tasks.withType<Test>().configureEach {
    systemProperty("historyline.game.dir", gameDir)
    inputs.files(gameDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("historyline.game.dir")
    testLogging {
        events("skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

// Paths on the command line and ./game-data count from the project, not from desktopApp.
tasks.withType<JavaExec>().configureEach { workingDir = rootProject.projectDir }
