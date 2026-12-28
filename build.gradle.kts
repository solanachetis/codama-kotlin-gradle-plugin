plugins {
    `java-gradle-plugin`
    `maven-publish`
}

// JitPack builds from a tag and says under which coordinates it serves the result.
val jitpack = System.getenv("JITPACK") == "true"
if (jitpack) {
    group = System.getenv("GROUP")
    version = System.getenv("VERSION")
} else {
    group = "io.github.solanachetis"
}

java { withSourcesJar() }

// Written in Java on purpose: a Kotlin plugin is tied to the Kotlin version that each Gradle version embeds.
tasks.withType<JavaCompile>().configureEach {
    options.release = 17
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial", "-Werror"))
}

dependencies {
    // Only present when the app uses the Android Gradle plugin, which brings it.
    compileOnly("com.android.tools.build:gradle-api:8.12.0")

    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

gradlePlugin {
    // JitPack renames everything when a build publishes more than one artifact, and Gradle would not find the marker that
    // links the id to the plugin. So only the plugin goes there: the README shows how to link the id.
    isAutomatedPublishing = !jitpack
    plugins.create("codamaKotlin") {
        id = "io.github.solanachetis.codama-kotlin"
        implementationClass = "io.github.solanachetis.codama.gradle.CodamaKotlinPlugin"
        displayName = "codama-kotlin"
        description = "Generates Kotlin clients for Solana programs from Codama 2 or Anchor IDLs during the build."
    }
}

publishing {
    if (jitpack) publications.create<MavenPublication>("release") { from(components["java"]) }
    publications.withType<MavenPublication>().configureEach {
        pom {
            name = "codama-kotlin Gradle plugin"
            description = "Generates Kotlin clients for Solana programs from Codama 2 or Anchor IDLs during the build. Unofficial."
            url = "https://github.com/solanachetis/codama-kotlin-gradle-plugin"
            licenses {
                license {
                    name = "MIT License"
                    url = "https://opensource.org/license/mit"
                }
            }
            scm { url = "https://github.com/solanachetis/codama-kotlin-gradle-plugin" }
        }
    }
}

tasks.test {
    useJUnitPlatform()
    // Each test is a build of its own, in its own folder.
    systemProperty("junit.jupiter.execution.parallel.enabled", "true")
    systemProperty("junit.jupiter.execution.parallel.mode.default", "concurrent")
    systemProperty("junit.jupiter.execution.parallel.config.strategy", "fixed")
    systemProperty("junit.jupiter.execution.parallel.config.fixed.parallelism", "3")
    // The generator installed by `npm ci`.
    val nodeModules = layout.projectDirectory.dir("node_modules")
    inputs.file("package-lock.json").withPathSensitivity(PathSensitivity.NONE)
    systemProperty("codama.nodeModules", nodeModules.asFile.path)
    doFirst {
        check(nodeModules.dir("codama-kotlin").asFile.isDirectory) { "Run `npm ci` first: the tests need codama-kotlin." }
    }
    providers.gradleProperty("testGradleVersion").orNull?.let { systemProperty("codama.gradleVersion", it) }
    testLogging {
        events("passed", "failed", "skipped")
        // The output of the build under test is in the message: on GitHub, the log is all there is.
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
