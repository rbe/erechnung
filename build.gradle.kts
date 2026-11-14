import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.jvm.tasks.Jar
import org.gradle.testing.jacoco.tasks.JacocoReport

plugins {
    id("java")
    id("application")
    jacoco
    id("com.github.ben-manes.versions") version "0.52.0"
    id("com.gradleup.shadow") version "8.3.11"
    id("org.graalvm.buildtools.native") version "1.1.14"
}

group = "eu.artofcoding.erechnung"
// The JAR stays 1.0.0 unless VERSION is set. CI does not set it.
// The published image tag and GitHub release come from `make version`.
version = System.getenv("VERSION")?.takeIf { it.isNotBlank() } ?: "1.0.0"

jacoco {
    toolVersion = "0.8.16"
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
    implementation("org.mustangproject:library:2.16.1")
    implementation("org.mustangproject:validator:2.16.1")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.18.2")
    // Microsoft Excel
    implementation("org.apache.poi:poi-ooxml:5.2.3")
    // Command Line
    implementation("info.picocli:picocli:4.7.0")
    annotationProcessor("info.picocli:picocli-codegen:4.7.0")
    // Tests
    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    // Gradle 9 no longer puts the JUnit Platform launcher on the test classpath.
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.mockito:mockito-junit-jupiter:5.11.0")
    testImplementation("org.xmlunit:xmlunit-assertj:2.8.2")
    // Logging
    implementation("org.slf4j:slf4j-api:2.0.9")
    implementation("org.slf4j:slf4j-simple:2.0.9")
    // POI logs through the Log4j API. Forward that to SLF4J. log4j-slf4j2-impl is the
    // opposite bridge and would fight slf4j-simple. Do not also ship log4j-core.
    implementation("org.apache.logging.log4j:log4j-to-slf4j:2.24.3")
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
        // PackagingTest reads the packed shadow JAR. test runs beside build in CI,
        // so the test task builds that JAR itself. make test and a CI run that
        // skips the build job still have the JAR.
        dependsOn(named("shadowJar"))
        finalizedBy(named("jacocoTestReport"))
    }

    processResources {
        from("shared/openapi.json")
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

    named("assemble") {
        dependsOn(named("shadowJar"))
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
