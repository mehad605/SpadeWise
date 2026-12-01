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
                api(project(":tutor"))
                implementation(project(":engine"))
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
    systemProperty("spadewise.runBenchmark", System.getProperty("spadewise.runBenchmark") ?: "false")
    val defaultOut = "$rootDir/build/benchmark-metrics.json"
    systemProperty("spadewise.benchmarkOut", System.getProperty("spadewise.benchmarkOut") ?: defaultOut)
}
