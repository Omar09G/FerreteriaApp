# Sistema Integral de Ferretería

Monorepo con tres proyectos que componen el sistema completo: base de datos, API REST y
aplicación web (SPA).

| Proyecto | Descripción | Stack |
|---|---|---|
| [`ferreteriaDB/`](ferreteriaDB/) | Modelo de datos y despliegue de la BD | PostgreSQL 14+, Podman Compose / Kubernetes / Terraform |
| [`ferreteriaBackend/`](ferreteriaBackend/) | API REST | Spring Boot 4.1, Java 21, Flyway, JUnit/JaCoCo |
| [`ferreteriaFront/`](ferreteriaFront/) | SPA de caja, inventario y reportes | React 19, Vite 8, TypeScript, TanStack Query, Tailwind, motion, sonner |

## Arquitectura

- **Datos** — PostgreSQL con esquemas por módulo (`cat`, `cfg`, `rh`, `seg`, `inv`,
  `com`, `ven`, `fin`, `fis`, `notif`), integridad vía triggers/funciones y zona
  `America/Mexico_City`. Los scripts de `ferreteriaDB/scripts` son la fuente de verdad;
  el backend los consolida en migraciones Flyway.
- **Backend** — API REST en `http://localhost:8080` (`/api/v1`), autenticación JWT con
  refresh rotativo y sesión única, errores RFC 7807 con códigos estables y mensajes
  i18n. Tests unitarios + gates de cobertura JaCoCo (≥80% global).
- **Frontend** — SPA servida por Vite (dev `http://localhost:5173` con proxy `/api →
  :8080`; prod `VITE_API_URL`). Autenticación, roles, POS, caja/cortes, inventario,
  compras, reportes y dashboard.

### Mapa del sistema (contenedores, puertos y conexiones)

```mermaid
flowchart LR
    U(["👤 Usuario / navegador"])

    subgraph DEV["Local dev (procesos)"]
        VITE["Vite :5173<br/>proxy /api → :8080"]
        BOOT["bootRun :8080<br/>/api/v1"]
    end

    subgraph COMPOSE["podman compose (ferreteriaDB/deploy)"]
        FE["frontend :8080→80<br/>:8443→443 TLS"]
        BE["backend :8081→8080 TLS"]
        PGB["pgbouncer :6432"]
        PG["postgres :5432<br/>(admin directo)"]
        REPL["réplica :5433<br/>(solo lectura)"]
        FLOCI["floci :4566<br/>(S3 local predeterminado)"]
        MINIO["minio :9000 API<br/>(perfil heredado opcional)"]
        RAB["rabbitmq :5672 AMQP<br/>:15672 mgmt"]
        MP["mailpit :1025 SMTP<br/>:8025 bandeja"]
        OBS["otel :4317 · prom :9090<br/>grafana :3000 · tempo :3200"]
    end

    subgraph EXT["Externo (si se configura)"]
        TG[("Telegram API<br/>sendDocument")]
        EVO[("Evolution API<br/>(WhatsApp real, futuro)")]
    end

    U -->|"http :5173"| VITE
    U -->|"http :8081"| BE
    VITE -->|"proxy /api"| BOOT
    FE -->|" red app-net "| BE
    BOOT -->|"JDBC prepareThreshold=0"| PGB
    BE -->|"JDBC prepareThreshold=0"| PGB
    PGB -->|"pool transaction"| PG
    PG -->|"streaming"| REPL
    BOOT -->|"fotos + PDFs (S3)"| FLOCI
    BE -->|"fotos + PDFs (S3)"| FLOCI
    BOOT -->|"exchange ferreteria.events<br/>cola notificacion.jobs + DLQ"| RAB
    BE -->|"exchange ferreteria.events<br/>cola notificacion.jobs + DLQ"| RAB
    BOOT -->|"SMTP"| MP
    BE -->|"SMTP"| MP
    BOOT -->|"OTLP"| OBS
    BE -->|"OTLP"| OBS
    BOOT -.->|"si token+chat"| TG
    BE -.->|"si token+chat"| TG
    BOOT -.->|"si proveedor=evolution"| EVO
    U -->|"ver emails"| MP
    U -->|"ver colas"| RAB
    U -->|"fotos públicas"| FLOCI
    U -->|"ver métricas"| OBS
```

Notas:
- En dev local el backend (`bootRun :8080`) habla con la infra de compose por
  `localhost` (PgBouncer `:6432`, Floci `:4566`, RabbitMQ
  `:5672`, Mailpit `:1025`); dentro de compose usa DNS interno
  (`pgbouncer`, `floci`, `rabbitmq`, `mailpit`) con los mismos puertos de
  contenedor; `minio` solo aparece al activar `minio-legacy`.
- El backend **nunca** toca Postgres directo (`:5432` es solo admin) ni la
  réplica (`:5433`, lectura para reportes).
- Buckets: `ferreteria-fotos` (público) y `ferreteria-tickets` (privado) en
  Floci local por defecto. El contenedor comunitario MinIO está archivado y
  solo se inicia con el perfil `minio-legacy`; el adaptador `minio` también
  puede apuntar a un servicio S3 externo mantenido.
- Observabilidad (`otel`, `prometheus`, `grafana`, `tempo`,
  `postgres-exporter`) es opcional y no afecta el flujo funcional.

## Quickstart (todo el stack)

```bash
# 1) Base de datos (PostgreSQL + PgBouncer) + TLS de prueba
cd ferreteriaDB/deploy && cp .env.example .env && ./scripts/gen-dev-cert.sh && podman compose up -d

# 2) Backend (aplica migraciones al arrancar; Gradle carga `.env` solo con JWT_SECRET, obligatorio sin default)
#    El .env incluye PG_SSL_PARAMS para el TLS backend→PgBouncer del compose.
cd ../../ferreteriaBackend
./gradlew bootRun

# 3) Frontend
cd ../ferreteriaFront && bun install && bun run dev
```

Detalles y comandos de pruebas/build en el README de cada proyecto.

> **Tras reiniciar el host nada arranca solo** (podman sin linger): repetir
> `podman compose up -d` en `ferreteriaDB/deploy` y luego `bootRun` + `bun run dev`.
> El `.env` del backend ya incluye el bloque de notificaciones
> (`APP_NOTIF_ENABLED=true`, `RABBITMQ_*`, `MAIL_*`), así que el `bootRun`
> levanta con jobs+email sin exports extra. Floci arranca sin UI y sin montar
> el socket de Podman/Docker.

## Tests (cómo correrlos)

### Backend (`ferreteriaBackend/`)

```bash
./gradlew test                                         # suite completa (~1195 tests)
./gradlew test --tests "mx.ferreteria.api.ven.service.VentaServiceTest"  # uno solo
./gradlew build                                        # compila + tests + gates JaCoCo
```

- **Gates** — JaCoCo ≥80% global y ≥85% en `common/i18n`, `common/error`,
  `common/web` (estado: 85.4% global, `build` en verde).
- **Convenciones** — unitarios JUnit5 + Mockito (`LENIENT`,
  `@Mock`/`@InjectMocks`), excepciones asertadas por `ErrorCode` (nunca por
  texto), sin contexto Spring ni BD. Los `*IT` (ej. `AuthFlowIT`) requieren
  socket Docker/Podman y se saltan sin él.
- **Reglas ArchUnit** (`MensajesSoloDesdeErrorCodeTest`, 8 reglas): mensajes
  solo vía `ErrorCode`, sin ciclos entre módulos, naming `@Service`/`@Controller`,
  controllers sin `*Repository`, sin `@Service` en `common.web`, entidades no
  expuestas como controllers, y cada `*Gateway` con exactamente una
   implementación. Los ciclos `cat↔inv/ven` se rompieron con ports lado-consumidor
   (`StockPort`/`CreditoPort` en `cat` + adapters en `inv`/`ven`); igual el ciclo
   `seg→notif` del OTP (`OtpWhatsappPort` en `seg` + adapter en `notif`).

### Frontend (`ferreteriaFront/`)

```bash
bunx vitest run                   # suite completa (122 archivos, 1282 tests)
bunx vitest run src/test/ventas   # por carpeta/archivo
bunx vitest run --coverage        # con reporte + gate de thresholds
bun run lint && bun run build     # los tests también deben tipar (tsc)
```

- **Gate** — thresholds 80% en líneas/funciones/ramas/statements
  (estado: 98.7% / 89.8% / 91.5% / 98.7%).
- **Convenciones** — todos los tests en `src/test/` como espejo de `src/`
  (config `include` solo `src/test/**`; nada de `*.test.*` junto al fuente),
  imports con `@/...`, red mockeada con `vi.mock("@/lib/api/*")`, providers
  `MemoryRouter` + `QueryClientProvider(retry:false)` + `ToastProvider`, roles
  vía `useAuthStore.setState`. Sin backend real.
- **Exclusiones de cobertura** — `src/main.tsx`, `src/vite-env.d.ts` y
  `src/telemetry/otel.ts` (la rama OTLP real exige collector con red;
  en jsdom solo se cubre el modo noop).
- **Animación** — `motion` (tap global en `Button`, enter/exit en `Dialog`,
  stagger opt-in `animada` en `DataTable`, contadores con spring en dashboard)
  + `sonner` solo para feedback nuevo del POS (`<Toaster/>` en el shell
  privado). Todo respeta `prefers-reduced-motion` (`MotionConfig
  reducedMotion="user"` + `motion-reduce:`); `useToast`/Swal sigue intacto.

## CI y despliegue Kubernetes

- **CI** (`.github/workflows/ci.yml`, corre en push a `main` y PRs):
  `gitleaks` → backend (`./gradlew build`: compila + tests + gates JaCoCo) →
  frontend (  `bun install` + `bun run lint` + `bun run test` = `vitest run` +
  `bun run build`). SonarQube/Fortify quedan como job comentado hasta tener
  servidor y tokens (`SONAR_TOKEN`).
- **Hooks y bundle** — pre-commit con husky + lint-staged (`eslint --fix` sobre
  staged del front; el backend lo cubre CI). Tras clonar: `git config
  core.hooksPath .husky`. Presupuesto de bundle en CI
  (`bun run check:bundle`: chunk inicial gzip ≤190 kB, total ≤1000 kB).
- **Secretos** — `.gitleaks.toml` usa las reglas por defecto y solo permite
  placeholders documentados (`REPLACE_ME_VIA_EXTERNAL_SECRETS`, `cambia_*` de
  `.env.example`, credenciales demo de `04_admin.sql`/`05_dummy.sql` con
  alcance por archivo). Nada real se commitea: `deploy/.env` está git-ignorado
  y los Secrets de K8s se sustituyen con SealedSecrets/ExternalSecrets/Vault.
- **K8s** (`ferreteriaDB/deploy/k8s/`, orden de aplicado en su README):
  `00-base` (namespace + `ferreteria-db-secret` placeholder) →
  `10-postgres` → `40-migration-job` → `20-pgbouncer` → `25-redis` (rate limit
  distribuido, efímero por diseño) →
  `45-backend` (Service + Deployment `ferreteria-backend`, 2 réplicas,
  `JWT_SECRET` desde `ferreteria-backend-secret`, probes
  `startup/liveness` a `/actuator/health/liveness` y `readiness` a
  `/actuator/health/readiness`) → `50-backend-hpa` (2–8 réplicas por CPU 70% +
  p95) + PDB. Operador: fijar `CORS_ALLOWED_ORIGINS` real antes del deploy.
- **Rate limit distribuido** (`BACK-ESC-001`) — con `RATE_LIMIT_DISTRIBUTED=true`
  + `RATE_LIMIT_REDIS_URI` los buckets viven en Redis (capacidad global entre
  réplicas, apto para HPA); sin URI el arranque aborta (fail-fast). En
  `false` (default fuera de compose) sigue Caffeine local por réplica.

## Puertos y conexiones (dev local)

La app corre con `bootRun` + `bun run dev` en el host; solo datos, storage y
observabilidad van en contenedores (`ferreteriaDB/deploy`, red `db-net`/`app-net`/`obs-net`).

| Servicio | Contenedor / proceso | Puerto host | URL / uso |
|---|---|---|---|
| Frontend Vite | host (`bun run dev`) | 5173 | http://localhost:5173 · proxy `/api → :8080` |
| Backend API | host (`./gradlew bootRun`) | 8080 | http://localhost:8080/`api/v1` · `/actuator/health` |
| PostgreSQL primario | `ferreteria-postgres-primary` | 5432 | admin directo (la app usa PgBouncer) |
| PostgreSQL réplica | `ferreteria-postgres-replica` | 5433 | solo lectura |
| PgBouncer | `ferreteria-pgbouncer` | 6432 | conexión de la app (`PG_HOST/PORT`) |
| Floci S3 (fotos + PDFs) | `ferreteria-floci` | 4566 | S3 local; proveedor predeterminado, publicado solo en loopback |
| MinIO legado (opcional) | `ferreteria-minio` | 9000 / 9001 | Solo con `--profile minio-legacy`; upstream archivado |
| Floci UI | — | — | Deshabilitada por defecto; no se monta el socket de Podman/Docker |
| Backend contenerizado (opcional) | `ferreteria-backend` | 8081 | HTTPS swagger/health directo; dentro de compose usa `FLOCI_ENDPOINT=http://floci:4566` |
| Frontend contenerizado (opcional) | `ferreteria-frontend` | 8080 / 8443 | Nginx `:80` redirige a `:443` (HTTPS); solo prod/staging (choca con bootRun) |
| RabbitMQ (notificaciones) | `ferreteria-rabbitmq` | 5672 + 15672 | AMQP (`RABBITMQ_USER/PASSWORD`) y consola mgmt http://localhost:15672 |
| Mailpit (email dev) | `ferreteria-mailpit` | 1025 + 8025 | SMTP de mentira; bandeja en http://localhost:8025 |

Notas:
- Proveedor de fotos/documentos (`STORAGE_PROVEEDOR=floci` por defecto):
  Floci S3 (`floci:4566` interno, `FLOCI_PUBLIC_URL` al browser). MinIO solo
  queda para rollback explícito (`STORAGE_PROVEEDOR=minio` y perfil
  `minio-legacy`). El proveedor activo usa dos URLs distintas con propósito
  distinto: **ENDPOINT** = lo que usa el backend
  en red interna para subir; **PUBLIC_URL** = base de la URL que se guarda en
  `foto_url`/`imagen_url` y resuelve el browser (debe ser alcanzable desde
  quien use la app, no necesariamente localhost).
- `bootRun` en host usa `FLOCI_ENDPOINT=http://localhost:4566`; en Compose usa
  `http://floci:4566`. `FLOCI_PUBLIC_URL` debe ser alcanzable desde el browser
  (dev: `http://localhost:4566`). El puerto se limita a loopback.
- Subir fotos: `POST /api/v1/archivos/imagen` (multipart `archivo`,
  jpeg/png/webp ≤5 MB, requiere rol operativo + header `X-XSRF-TOKEN`) →
  `201 { data: { url } }` → esa URL pública va en `fotoUrl`/`imagenUrl` del
  create/update. El backend optimiza a JPEG, renombra a UUID y crea el bucket
  público solo si no existe.
- Floci exige autenticación S3; el backend firma con `test`/`test`. La consola
  está deshabilitada para no conceder acceso al socket del motor.
- MinIO comunitario está archivado y no recibe nuevas imágenes de seguridad;
  se conserva como perfil heredado opcional, no como servicio predeterminado.

## Notificaciones (ticket PDF / nómina pagada)

- **Flujo** — `checkout`/`pagar` publican eventos de dominio (`VentaCreadaEvent`,
  `NominaPagadaEvent`; los dominios no dependen del módulo `notif`). El hook
  `AFTER_COMMIT` crea el job en `notif.notificacion_jobs` y lo procesa en tx
  propia (`REQUIRES_NEW`): genera el PDF (OpenPDF, datos solo de BD), lo sube al
  bucket PRIVADO `ferreteria-tickets` (claves `tickets/`/`nominas/`, Floci por
  defecto), refleja la clave en
  `ven.ventas.pdf_url`, publica en el exchange `ferreteria.events` y el consumer
  envía por **email** (adjunto) / **Telegram** (`sendDocument`, si hay token+chat) /
  **WhatsApp** (mock en proceso por default; Evolution API real con
  `WHATSAPP_PROVEEDOR=evolution` + base-url/instancia/api-key, sin cambiar
  código). Destinatario venta =
  `Cliente.email/whatsapp`; nómina = `rh.empleados.email/whatsapp` (columna V21).
  Fallos → job en `ERROR` + reconciler cada 30 s (cola durable + DLQ
  `notificacion.jobs.dlq`).
- **Diseño de los PDFs** — estilo único `common/pdf/PdfEstilo` (paleta de
  marca, tablas, moneda `es-MX`, pie con paginación): ticket con nombres de
  producto en tabla, informe con KPIs y semáforo de caja, nómina con ficha +
  desglose. Detalle en `ferreteriaBackend/README.md` (sección "PDFs que viajan
  por correo").
- **Endpoint** — `GET /api/v1/ventas/{id}/ticket.pdf` (`application/pdf`, mismos
  roles de lectura que ventas).
- **Informe diario del dashboard** — PDF con los 11 KPIs (`GET /reportes/dashboard`)
  + cierre diario (`GET /reportes/cierre-diario`), enviado por **correo y WhatsApp**
  a usuarios activos con rol `GERENTE`/`ADMINISTRADOR` que tengan correo en
  `seg.usuarios` o WhatsApp en `rh.empleados`. Dos vías: botón **Enviar informe**
  en el dashboard (solo GERENTE/ADMINISTRADOR; si ya se envió en el día pide
  confirmación de reenvío vía `GET .../informe/estado`) y JOB diario 1 vez al día
  (`POST .../dashboard/informe`). Auditoría en `notif.notificacion_jobs`
  (`tipo=INFORME_DASHBOARD`, un registro por día). Vars:
  `INFORME_DASHBOARD_CRON` (default `0 0 7 * * *`), `INFORME_DASHBOARD_ZONA`,
  `INFORME_DASHBOARD_JOB_ENABLED=false` (solo manual) / `true` (manual + JOB);
  requiere `APP_NOTIF_ENABLED=true`.
- **Informes semanales** — dos envíos a GERENTES/ADMINISTRADORES (mismos
  destinatarios y auditoría que el informe diario; solo envía si hay
  registros; sin destinatarios con correo → 422 `SINMOV_SIN_DESTINATARIOS` /
  `RESUMEN_SIN_DESTINATARIOS`):
  - **Productos sin movimiento** (lunes 09:25, `SINMOV_CRON` default
    `0 25 9 * * 1`): lista del reporte `GET /reportes/productos-sin-movimiento`,
    correo con resumen + **Excel** del detalle y WhatsApp con totales.
    Job `PRODUCTOS_SIN_MOV` (ref_id = epoch day de hoy). Manual:
    botón **Enviar informe** en Reportes → Inventario sin movimiento
    (`POST /api/v1/reportes/productos-sin-movimiento/informe` +
    `GET .../informe/estado` para reenvío). Flag
    `SINMOV_JOB_ENABLED` (default `true`).
  - **Resumen semanal comercial** (viernes 18:00, `SEMANA_CRON` default
    `0 0 18 * * 5`): KPIs lun–vie + top 10 productos y mejores vendedores;
    correo con tablas HTML y WhatsApp con el total. Job `RESUMEN_SEMANAL`
    (ref_id = epoch day del lunes del rango: un registro por semana).
    Manual: tarjeta **Resumen semanal comercial** en Reportes
    (`POST /api/v1/reportes/resumen-semanal/informe` + `GET .../estado`).
    Flag `SEMANA_JOB_ENABLED` (default `true`). Esquema V41 +
    `delta_informes_semanales.sql` (tipos/ref en jobs y bandeja).
- **Activación** — `APP_NOTIF_ENABLED=true` (compose lo trae; en `bootRun` local
  default `false`: los jobs quedan `PENDIENTE` y se procesan al habilitar).
  Vars: `RABBITMQ_*`, `NOTIF_MAX_INTENTOS`, `MAIL_HOST/PORT` (dev: Mailpit),
  `TELEGRAM_BOT_TOKEN/CHAT_ID`, `WHATSAPP_ENABLED=false`,
  `WHATSAPP_PROVEEDOR=mock` (mock) o `evolution` (real).
- **Tiempo real (SSE) + bandeja + chat** — cada evento de dominio y cada
  recordatorio deja una fila por destinatario en `notif.notificacion_bandeja`
  (V30, idempotente por usuario+tipo+ref, retención 90 días con purga 03:00) y
  empuja por **Server-Sent Events** a los conectados
  (`GET /api/v1/notificaciones/stream`, `text/event-stream`, auth por cookie
  HttpOnly como cualquier endpoint). El desconectado lo ve como contador +
  historial al entrar (`GET /api/v1/notificaciones`, `GET /no-leidas`,
  `PATCH /{id}/leida`, `PATCH /leidas`; campana en el header + página
  `/notificaciones`). Eventos: venta creada/cancelada, compra creada,
  apertura/corte de caja, nómina creada/pagada y los informes a gerencia
  (dashboard diario, recordatorios diarios e informes semanales). Dominio:
  GERENTES/ADMINISTRADORES + el usuario propio (vendedor, cajero, empleado).
  El **chat interno** (`/chat`, 1 a 1 idempotente + grupos, V31) reutiliza el
  mismo stream (tipo `CHAT_MENSAJE`): enviar es `POST /api/v1/chat/{id}/mensajes`
  y el hilo se refresca por SSE con polling de 5 s como respaldo.
- **Decisión SSE vs WebSocket (registrada)** — se usa SSE porque el flujo es
  unidireccional (servidor→navegador; el envío va por POST), reusa la auth por
  cookies sin handshake custom, no añade dependencias (`SseEmitter` viene en
  `spring-boot-starter-webmvc`; nada de `socket.io`/`stomp` en el front),
  reconecta solo (`EventSource` + `Last-Event-ID` + historial) y nginx ya trae
  `proxy_buffering off`. **Futura migración a WebSocket**: revisar solo si se
  pide algo realmente bidireccional (p. ej. "X está escribiendo…" en vivo o
  edición colaborativa); implicaría `spring-boot-starter-websocket` + STOMP +
  auth propia del handshake + cliente STOMP en el front. El contrato no
  cambiaría: mismos eventos, misma bandeja (`notificacion_bandeja` es
  agnóstica al transporte) y mismo `RealtimePushService` como punto de
  sustitución (hoy emisores en memoria por réplica; con N réplicas, fanout por
  el exchange `ferreteria.events` existente antes de pensar en WS).
- **Buckets** — `ferreteria-fotos` (público, fotos de entidades) vs
  `ferreteria-tickets` (privado, PDFs de ticket/nómina con claves
  `tickets/`/`nominas/`). Separados a propósito: las fotos se sirven por URL
  pública y los PDFs traen datos de cliente, así que nunca comparten policy.
  El backend crea `ferreteria-tickets` solo si no existe (sin política
  pública); override con `MINIO_DOCS_BUCKET`/`FLOCI_DOCS_BUCKET`.
- **Verificación E2E** — tras un `POST /api/v1/ventas`: job en `ENVIADA` con
  `pdf_url` en `notif.notificacion_jobs` (= `ven.ventas.pdf_url`), objeto en el
  bucket `ferreteria-tickets` (`tickets/<id>.pdf` en Floci; la UI está
  deshabilitada por defecto),
  1 publicado/1 entregado en la cola `notificacion.jobs` (DLQ vacía) y email con
  el PDF adjunto en Mailpit (http://localhost:8025). Los POST mutantes exigen
  CSRF (`GET /api/v1/auth/csrf-init` + header `X-XSRF-TOKEN`).
- **Floci UI** — deshabilitada por defecto; no desactives la autenticación S3
  ni montes el socket de Podman/Docker para uso normal.
- **BD existentes** — Flyway va deshabilitado en la app, así que un volumen con
  esquema viejo no se migra solo: aplicar en orden los deltas idempotentes de
  `ferreteriaDB/migrations/` (p. ej. `delta_ventas_motivo_cancelacion.sql`,
  `delta_notificacion_jobs.sql`, `delta_informe_dashboard.sql`,
  `delta_informes_semanales.sql`) con superusuario.

## Observabilidad (OTel + Prometheus)

| Servicio | Contenedor | Puerto host | Uso |
|---|---|---|---|
| OTel Collector | `ferreteria-otel-collector` | 4317 gRPC / 4318 HTTP / 8889 prom | OTLP del backend (4317) y del browser (4318, con CORS); `VITE_OTEL_ENABLED=false` en dev local |
| Tempo | `ferreteria-tempo` | 3200 | trazas (datasource de Grafana) |
| Prometheus | `ferreteria-prometheus` | 9090 | métricas (scrapea collector :8889 y postgres-exporter :9187) |
| Postgres exporter | `ferreteria-postgres-exporter` | 9187 | métricas de PG |
| Grafana | `ferreteria-grafana` | 3000 | dashboards (Tempo + Prometheus) |

## Scripts de soporte

- `collector/` — colección de requests HTTP de apoyo (collections para probar la API).


DoD global: `./gradlew build` (JaCoCo ≥80%), `bun test` en verde, validadores en
PASS y cada historia con test que falla antes y pasa después + replay en staging.
