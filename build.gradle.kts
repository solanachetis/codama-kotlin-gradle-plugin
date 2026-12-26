plugins {
    `java-gradle-plugin`
}

group = "io.github.solanachetis"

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
    plugins.create("codamaKotlin") {
        id = "io.github.solanachetis.codama-kotlin"
        implementationClass = "io.github.solanachetis.codama.gradle.CodamaKotlinPlugin"
        displayName = "codama-kotlin"
        description = "Generates Kotlin clients for Solana programs from Codama 2 IDLs during the build."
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
    testLogging { events("passed", "failed", "skipped") }
}
