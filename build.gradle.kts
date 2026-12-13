plugins {
    id("java")
    id("org.graalvm.buildtools.native") version "0.10.3"
    application
    alias(libs.plugins.shadow)
}

group = "dev.youssef"
version = "0.1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}


graalvmNative {
    binaries {
        named("main") {
            imageName.set("mdview")
            buildArgs.add("--no-fallback")
        }
    }
}

dependencies {
    implementation("info.picocli:picocli:4.7.6")
    annotationProcessor("info.picocli:picocli-codegen:4.7.6")
    implementation(libs.picocli)
    implementation(libs.jline.terminal)
    implementation(libs.jline.terminal.jna)
    implementation(libs.commonmark)
    implementation(libs.commonmark.ext.autolink)
    implementation(libs.commonmark.ext.footnotes)
    implementation(libs.commonmark.ext.gfm.strikethrough)
    implementation(libs.commonmark.ext.gfm.tables)
    implementation(libs.commonmark.ext.task.list.items)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.assertj.core)
}

application {
    mainClass = "dev.youssef.mdview.Main"
    applicationName = "mdview"
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-serial", "-Xlint:-processing"))
    options.compilerArgs.add("-Aproject=${project.group}/${project.name}")
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.shadowJar {
    archiveClassifier = "all"
}

tasks.register<Exec>("terminalMatrix") {
    group = "verification"
    description = "Runs the pty renderer/terminal regression matrix against the installed distribution."
    dependsOn("installDist")
    mustRunAfter("test")
    commandLine("python3", "scripts/terminal_matrix.py")
}

tasks.register("ci") {
    group = "verification"
    description = "Full CI gate: compile, unit tests, installDist, and the terminal regression matrix."
    dependsOn("build", "installDist", "terminalMatrix")
}
