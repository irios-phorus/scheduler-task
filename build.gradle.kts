import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    application
    jacoco
    kotlin("jvm").version("2.1.0")
    kotlin("plugin.spring").version("2.1.0")
    id("org.springframework.boot").version("3.4.1")
    id("io.spring.dependency-management").version("1.1.7")
}

group = "com.irios"
description = "Kotlin / Distributed Job Scheduler"
version = "1.0.0"

java {
    sourceCompatibility = JavaVersion.VERSION_20
    targetCompatibility = JavaVersion.VERSION_20
    withSourcesJar()
    withJavadocJar()
}

application {
    applicationName = "app"
    mainClass.set("com.aiven.scheduler.ApplicationKt")
}

repositories {
    mavenCentral()
}

dependencies {
    // Spring WebFlux + R2DBC
    implementation("org.springframework.boot:spring-boot-starter-webflux")
    implementation("org.springframework.boot:spring-boot-starter-data-r2dbc")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    // R2DBC PostgreSQL driver
    runtimeOnly("org.postgresql:r2dbc-postgresql")

    // Flyway
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")

    // Jackson
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")

    // Kotlin coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-reactor")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core")
    implementation("org.jetbrains.kotlin:kotlin-reflect")

    // Cron expression parsing
    implementation("org.springframework:spring-context-support")

    // Unit tests
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("io.mockk:mockk:1.14.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test")

    // Integration tests
    testImplementation("org.testcontainers:testcontainers")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:r2dbc")
    testImplementation("io.cucumber:cucumber-java:7.20.1")
    testImplementation("io.cucumber:cucumber-spring:7.20.1")
    testImplementation("io.cucumber:cucumber-junit-platform-engine:7.20.1")
    testImplementation("org.junit.platform:junit-platform-suite")
    testImplementation("io.projectreactor:reactor-test")

    // WireMock for HTTP mocking
    testImplementation("org.wiremock:wiremock-standalone:3.3.1")
}

tasks {
    withType<KotlinCompile> {
        compilerOptions {
            freeCompilerArgs.add("-Xjsr305=strict")
            jvmTarget.set(JvmTarget.fromTarget(java.targetCompatibility.toString()))
        }
    }

    jacocoTestReport {
        reports {
            xml.required.set(true)
            csv.required.set(true)
        }
    }

    withType<Test> {
        useJUnitPlatform()
        finalizedBy(jacocoTestReport)
    }

    register<Test>("unitTest") {
        description = "Run unit tests only"
        group = "verification"

        useJUnitPlatform {
            exclude("**/CucumberIntegrationTest.class")
        }

        finalizedBy(jacocoTestReport)
    }

    register<Test>("integrationTest") {
        description = "Run integration tests only"
        group = "verification"

        useJUnitPlatform {
            include("**/CucumberIntegrationTest.class")
        }

        systemProperty("cucumber.execution.parallel.enabled", "false")
        finalizedBy(jacocoTestReport)
    }
}
