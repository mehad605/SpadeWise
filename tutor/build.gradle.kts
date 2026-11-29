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
    api(project(":engine"))
    testImplementation(libs.junit)
}

tasks.test {
    maxHeapSize = "2048m"
    systemProperty("spadewise.exportSelfPlay", System.getProperty("spadewise.exportSelfPlay") ?: "false")
    systemProperty("spadewise.exportPath", System.getProperty("spadewise.exportPath") ?: "")
}
