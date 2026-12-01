import io.gitlab.arturbosch.detekt.extensions.DetektExtension
import org.jlleitschuh.gradle.ktlint.KtlintExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.ktlint) apply false
}

subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    apply(plugin = "org.jlleitschuh.gradle.ktlint")

    extensions.configure<DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.files("config/detekt/detekt.yml"))
        parallel = true
    }

    extensions.configure<KtlintExtension> {
        version.set("1.5.0")
        android.set(true)
        outputToConsole.set(true)
        ignoreFailures.set(false)
        filter {
            exclude("**/generated/**")
            exclude("**/build/**")
        }
    }
}

tasks.register("checkSkinPurity") {
    group = "verification"
    description = "Gate G6: Fails if hardcoded Color/font/dimension literals appear in :app or :cards main sources."
    doLast {
        val forbiddenPatterns = listOf(
            "Hardcoded Color(...) constructor" to Regex("""\bColor\s*\("""),
            "Hardcoded Color.<Name> literal" to Regex("""\bColor\.(White|Black|Red|Blue|Green|Yellow|Cyan|Magenta|Gray|LightGray|DarkGray|Transparent|Unspecified)\b"""),
            "Hardcoded .dp dimension literal" to Regex("""(?<![A-Za-z0-9_])\d+(\.\d+)?\.dp\b"""),
            "Hardcoded .sp text size literal" to Regex("""(?<![A-Za-z0-9_])\d+(\.\d+)?\.sp\b"""),
            "Hardcoded FontFamily constructor" to Regex("""\bFontFamily\s*\("""),
            "Hardcoded FontFamily.<Name>" to Regex("""\bFontFamily\.(Default|SansSerif|Serif|Monospace|Cursive)\b"""),
            "Hardcoded Font(...) constructor" to Regex("""\bFont\s*\("""),
        )
        val roots = listOf(file("app/src/main/java"), file("cards/src/main/java"))
        val violations = mutableListOf<String>()
        roots.filter { it.exists() }.forEach { root ->
            root.walkTopDown()
                .filter { it.isFile && it.extension == "kt" }
                .forEach { ktFile ->
                    ktFile.readLines().forEachIndexed { idx, rawLine ->
                        val line = rawLine.substringBefore("//").trim()
                        if (line.isEmpty() || line.startsWith("*") || line.startsWith("/*")) return@forEachIndexed
                        forbiddenPatterns.forEach { (label, regex) ->
                            if (regex.containsMatchIn(line)) {
                                violations += "${ktFile.relativeTo(rootDir)}:${idx + 1}: $label -> $line"
                            }
                        }
                    }
                }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Skin purity check (G6) failed with ${violations.size} violation(s):\n" +
                    violations.joinToString("\n"),
            )
        }
        logger.lifecycle("checkSkinPurity PASSED: 0 hardcoded color/font/dimension literals in :app and :cards.")
    }
}

tasks.register("checkZeroRasterAssets") {
    group = "verification"
    description = "Gate G8: Fails if any raster image asset exists under main resources or assets."
    doLast {
        val rasterExts = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp", "ico")
        val violations = mutableListOf<String>()
        subprojects.forEach { sub ->
            listOf("src/main/res", "src/main/assets").forEach { rel ->
                val dir = sub.file(rel)
                if (dir.exists()) {
                    dir.walkTopDown()
                        .filter { it.isFile && it.extension.lowercase() in rasterExts }
                        .forEach { violations += it.relativeTo(rootDir).path }
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException("Zero-raster gate failed; found raster files:\n${violations.joinToString("\n")}")
        }
        logger.lifecycle("checkZeroRasterAssets PASSED: 0 raster assets in main sources.")
    }
}

tasks.register("checkNoInternetPermission") {
    group = "verification"
    description = "Gate G7: Ensures INTERNET permission is absent from all manifests."
    doLast {
        val violations = mutableListOf<String>()
        subprojects.forEach { sub ->
            sub.fileTree("src") { include("**/AndroidManifest.xml") }.forEach { manifest ->
                val text = manifest.readText()
                if (text.contains("android.permission.INTERNET") || text.contains("ACCESS_NETWORK_STATE")) {
                    violations += manifest.relativeTo(rootDir).path
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException("Forbidden network permission found in:\n${violations.joinToString("\n")}")
        }
        logger.lifecycle("checkNoInternetPermission PASSED: 0 network permissions declared.")
    }
}

tasks.register("checkModuleBoundaries") {
    group = "verification"
    description = "Verifies strict module dependency DAG and pure-JVM boundaries."
    doLast {
        val allowedDeps = mapOf(
            "engine" to emptySet(),
            "skins" to emptySet(),
            "tutor" to setOf("engine"),
            "explain" to setOf("tutor", "engine"),
            "cards" to setOf("skins", "engine"),
            "app" to setOf("cards", "explain", "skins", "tutor", "engine"),
        )
        val pureJvmModules = setOf("engine", "tutor", "explain")
        val depRegex = Regex("""project\s*\(\s*":([a-zA-Z0-9_-]+)"\s*\)""")
        val violations = mutableListOf<String>()

        allowedDeps.forEach { (module, allowed) ->
            val buildFile = file("$module/build.gradle.kts")
            if (!buildFile.exists()) {
                violations += "Missing build file for :$module"
                return@forEach
            }
            val text = buildFile.readText()
            val found = depRegex.findAll(text).map { it.groupValues[1] }.toSet()
            val illegal = found - allowed
            if (illegal.isNotEmpty()) {
                violations += ":$module has disallowed project dependencies: $illegal (allowed: $allowed)"
            }
            if (module in pureJvmModules) {
                if (text.contains("android.library") || text.contains("android.application") || text.contains("androidx.")) {
                    violations += ":$module must be pure Kotlin/JVM with zero Android deps"
                }
                val srcDir = file("$module/src/main")
                if (srcDir.exists()) {
                    srcDir.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { kt ->
                        val content = kt.readText()
                        if (content.contains("import android.") || content.contains("import androidx.")) {
                            violations += "${kt.relativeTo(rootDir)} imports Android/AndroidX in pure JVM module :$module"
                        }
                    }
                }
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException("Module boundary check failed:\n${violations.joinToString("\n")}")
        }
        logger.lifecycle("checkModuleBoundaries PASSED: dependency DAG and pure-JVM boundaries intact.")
    }
}
