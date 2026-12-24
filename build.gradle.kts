import tasks.ReportGenerateTask

plugins {
    `java-library`
    `maven-publish`
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.ksp)
}

group = "org.zeravrix"
version = "1.0.0"

tasks.test {
    outputs.file(layout.buildDirectory.file("reports/adapter-handlers.tsv"))
    useJUnitPlatform { excludeTags("live") }
    systemProperty("junit.jupiter.execution.parallel.enabled", "false")
}

val selectedSource = providers.gradleProperty("source")
tasks.register<Test>("liveTest") {
    description = "Run opt-in external checks for one source key"
    group = "verification"
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform { includeTags("live") }
    maxParallelForks = 1
    outputs.upToDateWhen { false }
    doFirst {
        val key = selectedSource.orNull
        require(!key.isNullOrBlank()) { "Select a single source with -Psource=KEY" }
        systemProperty("source", key)
    }
}

ksp {
    arg("summaryOutputDir", "${projectDir}/.github")
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=kotlin.contracts.ExperimentalContracts",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=org.zeravrix.cataloge.rs.InternalParsersApi",
        )
    }
}

kotlin {
    jvmToolchain(8)
    explicitApiWarning()
    sourceSets["main"].kotlin.srcDirs("build/generated/ksp/main/kotlin")
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
        }
    }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.okhttp)
    implementation(libs.okio)
    implementation(libs.json)
    implementation(libs.tweetnacl)
    implementation(libs.hkdf)
    implementation(libs.androidx.collection)
    api(libs.jsoup)

    ksp(project(":zeravrix-cataloge-rs-ksp"))

    testImplementation(libs.junit.api)
    testImplementation(libs.junit.engine)
    testImplementation(libs.junit.params)
    testRuntimeOnly(libs.junit.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.quickjs)
}

tasks.register<ReportGenerateTask>("generateTestsReport")

// Resolve the test worker classpath before CI switches Gradle to offline mode.
tasks.register("prepareOfflineTests") {
    dependsOn(tasks.testClasses)
    val runtime = configurations.testRuntimeClasspath
    inputs.files(runtime)
    doLast { logger.lifecycle("Resolved {} test runtime files", runtime.get().files.size) }
}
