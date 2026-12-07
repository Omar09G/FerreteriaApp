plugins {
    java
    jacoco
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "mx.ferreteria"
version = "0.0.1-SNAPSHOT"

java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }

// Boot 4.1.2 BOM defaults are vulnerable to CVE-2026-110879; stay on the
// compatible Jackson LTS lines with their corrected releases.
extra["jackson-bom.version"] = "3.1.8"
extra["jackson-2-bom.version"] = "2.21.8"

repositories { mavenCentral() }

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    // Compatibilidad temporal: varios componentes usan ObjectMapper de Jackson 2.
    implementation("org.springframework.boot:spring-boot-jackson2")
    // Métricas Prometheus nativas vía Spring Boot Actuator + Micrometer.
    // Complementa al OTel agent (que se enfoca en trazas/logs) — el /actuator/prometheus
    // expone métricas JVM/HTTP/HikariCP sin pasar por el collector.
    implementation("io.micrometer:micrometer-registry-prometheus")
    // OpenTelemetry: API + SDK + exporters OTLP para que el backend pueda emitir
    // trazas/métricas/logs programáticamente (sin javaagent). El javaagent en Docker
    // ya hace auto-instrumentación, pero tener el SDK disponible permite agregar
    // trazas manuales en puntos críticos (login, checkout, etc.).
    implementation("io.opentelemetry:opentelemetry-api:1.68.0")
    implementation("io.opentelemetry:opentelemetry-sdk:1.68.0")
    implementation("io.opentelemetry:opentelemetry-exporter-otlp:1.68.0")
    implementation("io.opentelemetry:opentelemetry-exporter-logging:1.68.0")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.2.1")
    // M7 endurecimiento: rate limiting por controller (bucket4j) con buckets en memoria (Caffeine)
    implementation("com.bucket4j:bucket4j-core:8.10.1")
    // BACK-ESC-001: rate limit distribuido (buckets compartidos entre replicas).
    // Solo se activa con RATE_LIMIT_DISTRIBUTED=true + RATE_LIMIT_REDIS_URI;
    // por defecto el limitador sigue en Caffeine local sin tocar Redis.
    // lettuce-core viene gestionado por el BOM de Spring Boot (sin version).
    implementation("com.bucket4j:bucket4j-redis:8.10.1")
    implementation("io.lettuce:lettuce-core")
    implementation("com.github.ben-manes.caffeine:caffeine")
    implementation("org.springframework.boot:spring-boot-starter-cache")
    implementation("io.jsonwebtoken:jjwt-api:0.13.0")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.13.0")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.13.0")
    runtimeOnly("org.postgresql:postgresql")
    // Fotos de entidades: SDK S3-compatible para MinIO autohospedado.
    implementation("io.minio:minio:8.6.0")
    // Fotos vía Floci (S3 local): AWS SDK v2 con endpointOverride. El BOM
    // alinea auth/http-client; apache-client es el transporte HTTP.
    implementation(platform("software.amazon.awssdk:bom:2.59.16"))
    implementation("software.amazon.awssdk:s3")
    implementation("software.amazon.awssdk:apache-client")
    // Decodificador WebP en Java puro (el ImageIO del JDK no lee WebP).
    // JPEG/PNG se decodifican con el ImageIO estándar; todo se normaliza
    // a JPEG optimizado en OptimizadorImagen.
    implementation("org.sejda.imageio:webp-imageio:0.1.6")
    // PDFs de ticket/nómina (OpenPDF, fork mantenida de iText 2.x, AGPL).
    implementation("com.github.librepdf:openpdf:1.3.43")
    // Excel del recordatorio de stock bajo (recordatorio diario a gerencia).
    implementation("org.apache.poi:poi-ooxml:5.3.0")
    // RabbitMQ: publisher/consumer de notificaciones (seam async).
    implementation("org.springframework.boot:spring-boot-starter-amqp")
    // Email transaccional (dev: Mailpit; prod: SMTP real).
    implementation("org.springframework.boot:spring-boot-starter-mail")
    // GeoIP local (MaxMind GeoLite2-City): ubicación aproximada del login
    // sin llamadas externas. La base .mmdb NO se versiona (licencia MaxMind):
    // se apunta con GEOIP_DB_PATH; sin archivo el servicio se deshabilita solo.
    implementation("com.maxmind.geoip2:geoip2:4.2.1")

    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-restclient")
    testImplementation("org.springframework.boot:spring-boot-resttestclient")
    testImplementation("org.apache.httpcomponents.client5:httpclient5")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("com.tngtech.archunit:archunit-junit5:1.5.1")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
}

// ---------------------------------------------------------------------------
// generateMigrations: genera las migraciones Flyway desde los scripts canónicos
// de ../ferreteriaDB (única fuente de verdad del esquema).
//  - Resuelve meta-comandos psql (\connect se elimina, \ir se empata en línea).
//  - V1__base.sql  = 01_base_esquemas + 02_tablas(+vistas_core empalado)
//  - V2__parametria.sql = 03_parametria + refresh_tokens (backend)
//  - Copia 05_dummy.sql a db/demo (SOLO perfil demo, nunca en migración).
// Los archivos generados se versionan para que la imagen Docker construya sola.
// ---------------------------------------------------------------------------
val dbScriptsDir = rootProject.projectDir.resolve("../ferreteriaDB/scripts")
val migrationSrc = "src/main/resources/db/migration"
val demoSrc = "src/main/resources/db/demo"

tasks.register("generateMigrations") {
    group = "build"
    description = "Genera migraciones Flyway desde ferreteriaDB/scripts (fuente canónica)"
    onlyIf { dbScriptsDir.resolve("01_base_esquemas.sql").exists() }
    doLast {
        fun read(name: String) = dbScriptsDir.resolve(name).readText()
        val header = """
            -- GENERATED by :generateMigrations — NO EDITAR A MANO.
            -- Fuente: ../ferreteriaDB/scripts (canonico). Regenerar con ./gradlew generateMigrations
        """.trimIndent() + "\n"

        // V1: base + tablas (empalando vistas en lugar de \ir) — sin \connect
        // sqlPuro: neutraliza meta-comandos psql EN LINEA (\gexec al final de SELECT)
        fun sqlPuro(texto: String) = texto.lineSequence()
            .map { l ->
                if (Regex("\\\\g(exec|set)?\\s*$").containsMatchIn(l))
                    "-- [generateMigrations] meta-comando psql omitido"
                else l
            }
            .joinToString("\n")
        val base = sqlPuro(read("01_base_esquemas.sql")).lineSequence()
            .filterNot { it.trimStart().startsWith("\\connect") }.joinToString("\n")
        // El bloque condicional de CREATE DATABASE usa \gexec como terminador:
        // bajo Flyway no aplica (ya estamos DENTRO de la BD objetivo) -> se elimina.
        val baseLimpio = base.replace(
            Regex("(?s)SELECT format\\(\\s*'CREATE DATABASE.*?meta-comando psql omitido"),
            "-- [generateMigrations] CREATE DATABASE condicional omitido (Flyway corre dentro de la BD)"
        )
        val tablasLines = read("02_tablas.sql").lines()
        val irIdx = tablasLines.indexOfFirst { it.trimStart().startsWith("\\ir") }
        require(irIdx >= 0) { "02_tablas.sql sin \\ir vistas_core.sql" }
        val v1 = baseLimpio + "\n\n" +
            tablasLines.take(irIdx).joinToString("\n") + "\n" +
            read("vistas_core.sql") + "\n" +
            tablasLines.drop(irIdx + 1).joinToString("\n")
        val migDir = projectDir.resolve(migrationSrc)
        val demoDir = projectDir.resolve(demoSrc)
        migDir.mkdirs()
        demoDir.mkdirs()
        File(migDir, "V1__base.sql").writeText(header + v1)

        // V2: parametría + tabla de refresh tokens propia del backend
        val refreshTokens = """

            -- ------------------------------------------------------------------
            -- Backend: tokens de refresco JWT (rotacion en logout)
            -- ------------------------------------------------------------------
            CREATE TABLE IF NOT EXISTS seg.refresh_tokens (
                refresh_token_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                usuario_id       INTEGER NOT NULL REFERENCES seg.usuarios(usuario_id) ON DELETE CASCADE,
                token_hash       VARCHAR(100) NOT NULL UNIQUE,
                expires_at       TIMESTAMPTZ NOT NULL,
                revoked_at       TIMESTAMPTZ,
                creado_en        TIMESTAMPTZ NOT NULL DEFAULT now()
            );
            CREATE INDEX IF NOT EXISTS idx_refresh_usuario ON seg.refresh_tokens(usuario_id);
        """.trimIndent()
        File(migDir, "V2__parametria.sql").writeText(header + read("03_parametria.sql") + "\n" + refreshTokens)

        // Demo data SOLO como recurso del perfil demo
        File(demoDir, "05_dummy.sql").writeText(read("05_dummy.sql"))
        println("generateMigrations: V1/V2 + demo generados desde $dbScriptsDir")
    }
}

tasks.processResources { dependsOn("generateMigrations") }

// ---------------------------------------------------------------------------
// bootRun local: carga .env del proyecto (dev) sin pasos manuales.
// - Solo si existe el archivo; el entorno real siempre gana.
// - No afecta a test/build ni a la imagen Docker (que usa env del deploy).
// ---------------------------------------------------------------------------
tasks.named<JavaExec>("bootRun") {
    val dotenv = projectDir.resolve(".env")
    if (dotenv.exists()) {
        dotenv.forEachLine { raw ->
            var line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachLine
            if (line.startsWith("export ")) line = line.removePrefix("export ").trim()
            val eq = line.indexOf('=')
            if (eq <= 0) return@forEachLine
            val key = line.substring(0, eq).trim()
            var value = line.substring(eq + 1).trim()
            // comentario trailing " #..." (con espacio previo) + comillas externas
            value = value.replace(Regex("\\s+#.*$"), "").trim()
                .removeSurrounding("\"").removeSurrounding("'")
            if (key.isNotEmpty() && System.getenv(key) == null) {
                environment(key, value)
            }
        }
    }
}

jacoco { toolVersion = "0.8.13" }

// DTOs/config/bootstrap quedan fuera del cálculo de cobertura
val coverageExclusions = listOf(
    "mx/ferreteria/api/common/config/**",
    "mx/ferreteria/api/**/dto/**",
    "**/*Application*",
    "mx/ferreteria/api/common/demo/**",
    "mx/ferreteria/api/**/repo/**"
)

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    classDirectories.setFrom(
        fileTree("build/classes/java/main") { exclude(coverageExclusions) }
    )
    reports {
        xml.required = true
        html.required = true
    }
}

tasks.jacocoTestCoverageVerification {
    classDirectories.setFrom(
        fileTree("build/classes/java/main") { exclude(coverageExclusions) }
    )
    violationRules {
        rule {   // gate global: >= 80% instrucciones
            element = "BUNDLE"
            limit { counter = "INSTRUCTION"; value = "COVEREDRATIO"; minimum = "0.80".toBigDecimal() }
        }
        rule {   // gate estricto donde vive la lógica: >= 85%
            element = "PACKAGE"
            includes = listOf(
                "mx.ferreteria.api.common.i18n",
                "mx.ferreteria.api.common.error",
                "mx.ferreteria.api.common.web"
            )
            limit { counter = "INSTRUCTION"; value = "COVEREDRATIO"; minimum = "0.85".toBigDecimal() }
        }
    }
}

tasks.check { dependsOn(tasks.jacocoTestCoverageVerification) }
