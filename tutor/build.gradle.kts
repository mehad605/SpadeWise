import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    jvmToolchain(21)

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
            allWarningsAsErrors.set(true)
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser()
    }

    sourceSets {
        commonMain {
            kotlin.srcDir("src/main/java")
            dependencies {
                api(project(":engine"))
            }
        }
        jvmTest {
            kotlin.srcDir("src/test/java")
            dependencies {
                implementation(libs.junit)
            }
        }
    }
}

tasks.named<Test>("jvmTest") {
    maxHeapSize = "2048m"
    systemProperty("spadewise.exportSelfPlay", System.getProperty("spadewise.exportSelfPlay") ?: "false")
    systemProperty("spadewise.exportPath", System.getProperty("spadewise.exportPath") ?: "")
}
