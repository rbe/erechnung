import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.jvm.tasks.Jar
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    id("java")
    id("application")
    jacoco
    checkstyle
    alias(libs.plugins.versions)
    alias(libs.plugins.shadow)
    alias(libs.plugins.graalvm)
    alias(libs.plugins.spotless)
}

group = "eu.artofcoding.erechnung"
// The JAR stays 1.5.0 unless VERSION is set. CI does not set it.
// The published image tag and GitHub release come from `make version`.
version = System.getenv("VERSION")?.takeIf { it.isNotBlank() } ?: "1.5.0"

jacoco {
    toolVersion = libs.versions.jacoco.get()
}

// Checkstyle is the one linter. google-java-format, through Spotless, is the
// one formatter.
checkstyle {
    toolVersion = libs.versions.checkstyle.get()
    configFile = file("config/checkstyle/checkstyle.xml")
}

spotless {
    java {
        target("server/src/**/*.java")
        googleJavaFormat()
    }
}

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

// The application lives in server/. The Gradle project stays at the repository
// root so make, the shadow JAR, and the container publish keep their paths.
sourceSets {
    named("main") {
        java.setSrcDirs(listOf("server/src/main/java"))
        resources.setSrcDirs(listOf("server/src/main/resources"))
    }
    named("test") {
        java.setSrcDirs(listOf("server/src/test/java"))
        resources.setSrcDirs(listOf("server/src/test/resources"))
    }
}

dependencies {
    // Mustang
    implementation(libs.mustang.library)
    implementation(libs.mustang.validator)
    implementation(libs.jackson.databind)
    // Microsoft Excel
    implementation(libs.poi.ooxml)
    // Command Line
    implementation(libs.picocli)
    annotationProcessor(libs.picocli.codegen)
    // Tests
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    // Gradle 9 no longer puts the JUnit Platform launcher on the test classpath.
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.junit.jupiter)
    testImplementation(libs.xmlunit.assertj)
    // Logging
    implementation(libs.slf4j.api)
    implementation(libs.slf4j.simple)
    // POI logs through the Log4j API. Forward that to SLF4J. log4j-slf4j2-impl is the
    // opposite bridge and would fight slf4j-simple. Do not also ship log4j-core.
    implementation(libs.log4j.to.slf4j)
}

configurations.configureEach {
    exclude(group = "org.apache.logging.log4j", module = "log4j-core")
}

application {
    mainClass.set("eu.artofcoding.erechnung.application.Main")
}

tasks {
    // Git tracks instruction files. The JAR leaves them, and private files, unpacked.
    withType<Jar>().configureEach {
        exclude(
                "docs/**",
                ".claude/**",
                "AGENTS.md",
                "CLAUDE.md",
                "ANALYSIS.md",
                ".cursor/**",
                ".cursorrules",
                "**/.env",
                "**/.env.*",
                "**/*.pem")
    }

    register("resolveDependencies") {
        group = "setup"
        description = "Resolve the runtime and test classpaths."
        doLast {
            listOf("runtimeClasspath", "testRuntimeClasspath").forEach { name ->
                configurations.getByName(name).resolve()
            }
        }
    }

    test {
        useJUnitPlatform()
        // Each test class has its own JVM, so make test-changed can select by coverage.
        forkEvery = 1
        // PackagingTest reads the packed shadow JAR in build/dist. test runs beside
        // build in CI, so the test task builds that JAR itself. make test and a CI
        // run that skips the build job still have the JAR.
        dependsOn(named("distJar"))
        inputs.files(named("distJar"), "Makefile")
        systemProperty("erechnung.version", project.version.toString())
        finalizedBy(named("jacocoTestReport"))
    }

    // make demo-data calls it with the demo folder as the argument.
    register<JavaExec>("demoData") {
        group = "application"
        description = "Write the invented invoices of the demo data."
        classpath = sourceSets["test"].runtimeClasspath
        mainClass.set("eu.artofcoding.erechnung.application.http.DemoData")
        // Only a problem is printed, not each step of the PDF programs.
        systemProperty("org.slf4j.simpleLogger.defaultLogLevel", "error")
    }

    processResources {
        from("shared/openapi.json")
        // GET /health answers the version of the JAR (docs/adr/ADR-0010.md rule 1).
        val jarVersion = project.version.toString()
        inputs.property("jarVersion", jarVersion)
        filesMatching("erechnung-version.properties") {
            expand("version" to jarVersion)
        }
    }

    named<JacocoReport>("jacocoTestReport") {
        reports {
            xml.required.set(true)
            html.required.set(true)
        }
    }

    withType<ShadowJar> {
        archiveBaseName.set("erechnung")
        archiveClassifier.set("") // Produce the main, unclassified JAR
        archiveVersion.set(project.version.toString())
        manifest {
            attributes["Main-Class"] = "eu.artofcoding.erechnung.application.Main"
        }
        mergeServiceFiles()
    }

    // Add a classifier to the standard JAR to avoid filename conflicts
    named<Jar>("jar") {
        archiveClassifier.set("original")
    }

    // The image holds build/dist/erechnung.jar (docs/adr/ADR-0008.md). Gradle copies the
    // JAR of this version, because build/libs also keeps the JARs of earlier versions.
    register<Copy>("distJar") {
        group = "build"
        description = "Copy the shadow JAR of this version to build/dist/erechnung.jar."
        from(named<ShadowJar>("shadowJar"))
        into(layout.buildDirectory.dir("dist"))
        rename { "erechnung.jar" }
    }

    named("assemble") {
        dependsOn(named("distJar"))
    }
}

graalvmNative {
    // nativeCompile needs a GraalVM JDK and a C toolchain, plus reachability
    // metadata for Mustang, Apache POI, and the PDF libraries. The container
    // therefore runs the shadow JAR on a JRE. Toolchain detection stays off so
    // a JAR build does not download GraalVM.
    toolchainDetection.set(false)

    binaries {
        named("main") {
            imageName.set("erechnung")
            mainClass.set("eu.artofcoding.erechnung.application.Main")
            buildArgs.add("--no-fallback")
        }
    }
}
