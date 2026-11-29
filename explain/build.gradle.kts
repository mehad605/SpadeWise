plugins {
    `java-library`
    alias(libs.plugins.kotlin.jvm)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

dependencies {
    api(project(":tutor"))
    implementation(project(":engine"))
    testImplementation(libs.junit)
}

tasks.test {
    maxHeapSize = "2048m"
    systemProperty("spadewise.runBenchmark", System.getProperty("spadewise.runBenchmark") ?: "false")
    val defaultOut = "$rootDir/build/benchmark-metrics.json"
    systemProperty("spadewise.benchmarkOut", System.getProperty("spadewise.benchmarkOut") ?: defaultOut)
}
