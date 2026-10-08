import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.gradle.jvm.tasks.Jar

plugins {
    id("java")
    id("application")
    id("com.github.ben-manes.versions") version "0.52.0"
    id("com.gradleup.shadow") version "8.3.5"
    id("org.graalvm.buildtools.native") version "0.9.28"
}

group = "eu.artofcoding.erechnung"
version = "1.0.0"

repositories {
    mavenCentral()
}

// Disable explicit toolchain requests. If you don't have GraalVM installed locally,
// Gradle will not be able to find it automatically without proper toolchain setup.
// However, the toolchain setup is crashing the plugin. Let's revert to a state where we 
// explicitly define GRAALVM_HOME or let the plugin fail gracefully to prompt for a local install.
// java {
//     toolchain {
//         languageVersion.set(JavaLanguageVersion.of(21))
//     }
// }

dependencies {
    // Mustang
    implementation("org.mustangproject:library:2.16.1")
    implementation("org.mustangproject:validator:2.16.1")
    implementation("com.fasterxml.jackson.core:jackson-databind:2.18.2")
    compileOnly("org.codehaus.groovy:groovy-all:2.3.11")
    // Microsoft Excel
    implementation("org.apache.poi:poi-ooxml:5.2.3")
    // Command Line
    implementation("info.picocli:picocli:4.7.0")
    annotationProcessor("info.picocli:picocli-codegen:4.7.0")
    // Tests
    testImplementation(platform("org.junit:junit-bom:5.10.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.11.0")
    testImplementation("org.mockito:mockito-junit-jupiter:5.11.0")
    testImplementation("org.xmlunit:xmlunit-assertj:2.8.2")
    // Logging
    implementation("org.slf4j:slf4j-api:2.0.9")
    implementation("org.slf4j:slf4j-simple:2.0.9")
    implementation("org.apache.logging.log4j:log4j-core:2.24.3")
}

application {
    mainClass.set("eu.artofcoding.erechnung.application.Main")
}

tasks {
    test {
        useJUnitPlatform()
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
}

graalvmNative {
    // Disable toolchain detection to stop the javaLauncher crash
    toolchainDetection.set(false)
    
    binaries {
        named("main") {
            imageName.set("erechnung")
            mainClass.set("eu.artofcoding.erechnung.application.Main")
            buildArgs.add("--no-fallback")
        }
    }
}
