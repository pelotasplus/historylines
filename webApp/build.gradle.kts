import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

// The distribution must never hold game data: players bring their own.
kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("historyline")
        browser {
            commonWebpackConfig {
                outputFileName = "historyline.js"
            }
        }
        binaries.executable()
    }

    sourceSets {
        wasmJsMain.dependencies {
            implementation(projects.sharedUI)
            implementation(compose.runtime)
            implementation(compose.ui)
        }
        wasmJsTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
