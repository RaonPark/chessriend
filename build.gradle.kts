buildscript {
    dependencies {
        // Flyway 10+ split database support modules; required on plugin classpath
        classpath("org.flywaydb:flyway-database-postgresql:11.16.0")
    }
}

plugins {
    kotlin("jvm") version "2.3.20"
    kotlin("plugin.spring") version "2.3.20"
    id("org.springframework.boot") version "4.0.5"
    id("io.spring.dependency-management") version "1.1.7"
    id("nu.studer.jooq") version "10.2.1"
    id("org.flywaydb.flyway") version "11.16.0"
    jacoco
}

group = "org.raonpark"
version = "0.0.1-SNAPSHOT"
description = "chessriend"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
    maven { url = uri("https://jitpack.io") } // com.github.bhlangonijr:chesslib
}

dependencies {
    // ── Spring WebFlux ──
    implementation("org.springframework.boot:spring-boot-starter-webflux")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")

    // ── Security (구글 로그인 OIDC + JWT 쿠키) ──
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-client")

    // ── Mail (가입 코드 · 비밀번호 재설정, SMTP) ──
    implementation("org.springframework.boot:spring-boot-starter-mail")

    // ── Monitoring (Prometheus) ──
    runtimeOnly("io.micrometer:micrometer-registry-prometheus")

    // ── Distributed Tracing (Tempo via OTLP) ──
    implementation("io.micrometer:micrometer-tracing-bridge-otel")
    implementation("io.opentelemetry:opentelemetry-exporter-otlp")

    // ── Centralized Logging (Loki) ──
    implementation("com.github.loki4j:loki-logback-appender:1.6.0")

    // ── Cache & Resilience (Local: Caffeine + PostgreSQL / Prod: Reactive Redis) ──
    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("org.springframework.boot:spring-boot-starter-data-redis-reactive")

    // ── Database (R2DBC + Flyway + jOOQ) ──
    implementation("org.springframework.boot:spring-boot-starter-data-r2dbc")
    implementation("org.postgresql:r2dbc-postgresql")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.jooq:jooq")
    implementation("org.jooq:jooq-kotlin")
    implementation("org.jooq:jooq-kotlin-coroutines")
    jooqGenerator("org.postgresql:postgresql")

    // ── Password hashing (Argon2PasswordEncoder 가 쓴다. Spring 이 버전을 관리하지 않는다) ──
    runtimeOnly("org.bouncycastle:bcprov-jdk18on:1.87")

    // ── Environment ──
    // Boot 4 전용 모듈. spring-dotenv 4.x 는 Boot 3 용이라 오류 없이 .env 를 안 읽는다
    implementation("me.paulschwarz:springboot4-dotenv:5.1.0")

    // ── Netty (macOS DNS resolver) ──
    runtimeOnly("io.netty:netty-resolver-dns-native-macos::osx-aarch_64")

    // ── Kotlin + Coroutines ──
    implementation("tools.jackson.module:jackson-module-kotlin")
    implementation("io.projectreactor.kotlin:reactor-kotlin-extensions")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-reactor:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-slf4j:1.10.2")

    // ── Logging ──
    implementation("io.github.oshai:kotlin-logging-jvm:7.0.7")

    // ── API Documentation ──
    implementation("org.springdoc:springdoc-openapi-starter-webflux-ui:3.0.1")

    // ── Chess (SAN→FEN 재구성 + 희생 판정용 공격자/방어자 계산) ──
    implementation("com.github.bhlangonijr:chesslib:1.3.6")

    // ── Test ──
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-webtestclient")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("io.projectreactor:reactor-test")
    testImplementation("org.testcontainers:testcontainers-postgresql:2.0.4")
    testImplementation("org.testcontainers:testcontainers-r2dbc:2.0.4")
    testImplementation("io.kotest:kotest-runner-junit5:6.1.4")
    testImplementation("io.kotest:kotest-assertions-core:6.1.4")
    // Kotest 6부터 Spring 확장은 본체와 같은 그룹·버전으로 배포된다 (5.x 시절 io.kotest.extensions:1.3.0 아님)
    testImplementation("io.kotest:kotest-extensions-spring:6.1.4")
    testImplementation("io.mockk:mockk:1.14.9")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("com.squareup.okhttp3:mockwebserver3:5.3.2")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
    }
}

sourceSets["main"].java.srcDir("build/generated-src/jooq/main")

// 패치 노트 글 — 정본은 docs/patch-notes/YYYY-MM-DD_*.md, 서버는 classpath:patch-notes/ 를 읽는다
// (TEMPLATE.md·EXAMPLES.md·GLOSSARY.md 는 쓰는 사람용이라 빼고 날짜로 시작하는 글만)
tasks.processResources {
    from("docs/patch-notes") {
        include("20??-??-??_*.md")
        into("patch-notes")
    }
}

flyway {
    url = "jdbc:postgresql://localhost:5432/chessriend"
    user = "chessriend"
    password = "chessriend"
    locations = arrayOf("filesystem:src/main/resources/db/migration")
}

jooq {
    version.set("3.19.31")

    configurations {
        create("main") {
            generateSchemaSourceOnCompilation.set(false)

            jooqConfiguration.apply {
                jdbc.apply {
                    driver = "org.postgresql.Driver"
                    url = "jdbc:postgresql://localhost:5432/chessriend"
                    user = "chessriend"
                    password = "chessriend"
                }
                generator.apply {
                    name = "org.jooq.codegen.KotlinGenerator"
                    database.apply {
                        name = "org.jooq.meta.postgres.PostgresDatabase"
                        inputSchema = "public"
                        excludes = "flyway_schema_history"
                    }
                    generate.apply {
                        isDeprecated = false
                        isRecords = true
                        isPojos = true
                    }
                    target.apply {
                        packageName = "org.raonpark.chessriend.jooq"
                        directory = "build/generated-src/jooq/main"
                    }
                }
            }
        }
    }
}

tasks.named("generateJooq") {
    mustRunAfter(tasks.named("flywayMigrate"))
}

tasks.withType<Test> {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

// jOOQ 코드 생성 산출물은 커버리지 집계에서 제외 (직접 작성한 코드가 아님)
val jacocoExcludes = listOf(
    "org/raonpark/chessriend/jooq/**",
)

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true
        html.required = true
    }
    classDirectories.setFrom(
        files(classDirectories.files.map { dir ->
            fileTree(dir) { exclude(jacocoExcludes) }
        })
    )
}

tasks.withType<JavaExec> {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
