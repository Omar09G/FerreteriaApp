# Inventario y retención de datos

## Política recomendada

No se deben borrar tablas completas ni aplicar una regla genérica por antigüedad:
ventas, compras, inventario, caja, nómina, fiscalidad y auditoría están relacionadas
por claves foráneas y sostienen reportes, conciliaciones y trazabilidad. La opción
segura es una lista explícita de datos operacionales expirables, lotes pequeños,
índices sobre la columna de vencimiento y transacciones independientes.

El backend ya tiene `@EnableScheduling` y usa PgBouncer en modo transacción; no se
requiere instalar `pg_cron` ni conectar un job como superusuario. Se conserva el
purgador diario de `notif.notificacion_bandeja` (90 días), ahora limitado a lotes de
1,000 filas y 100 lotes por ejecución de cada instancia; `SKIP LOCKED` permite
repartir filas sin duplicarlas entre réplicas. Un nuevo scheduler mensual, a las 03:30 del
primer día de mes en `America/Mexico_City`, depura únicamente:

La purga diaria existente se ejecuta en `BandejaService.purgarAntiguas()`; el job
mensual usa `AuthArtifactPurgeScheduler`, que delega en
`AuthArtifactPurgeService` y `AuthArtifactPurgeBatch`.

| Tabla | Retención | Condición |
|---|---:|---|
| `seg.otp_desafios` | 30 días después de `expira_en` | El desafío ya no se puede usar; el margen conserva evidencia operacional breve. |
| `seg.refresh_tokens` | 90 días después de `expires_at` | El token ya expiró; se conserva un margen para diagnóstico/replay. Los tokens revocados pero aún no vencidos no se borran. |

Cada lote de autenticación procesa como máximo 1,000 filas por tabla, confirma la
transacción antes del siguiente lote y usa `pg_try_advisory_xact_lock`, compatible
con PgBouncer transaction-pooling. El lock serializa las transacciones de purga,
pero se libera al confirmar cada lote: el límite de 100 lotes (hasta 100,000 filas
por tabla) aplica por ejecución/instancia, no como cuota global del clúster. Si se
alcanza, se registra una advertencia y el siguiente ciclo vuelve a revisar el
rezago; el máximo agregado depende del número de réplicas activas. No se eliminan registros financieros,
fiscales, de auditoría, sesiones, mensajes de chat ni historial de negocio.

Los intervalos de 30/90 días son para artefactos de autenticación, no una política
legal para toda la base. Retención de sesiones, conversaciones, cotizaciones y
documentos fiscales requiere aprobación del responsable del negocio/privacidad y
validación de obligaciones aplicables antes de automatizarla.

| Horizonte solicitado | Evaluación |
|---|---|
| 1 mes | `seg.otp_desafios`, ya automatizado 30 días después del vencimiento. |
| 2 meses | No identifiqué otra tabla que sea seguro borrar automáticamente con solo la evidencia del esquema. |
| 6 meses | `seg.sesiones` cerradas es candidata por minimización de IP/GeoIP, pendiente de aprobación de seguridad/privacidad. |
| 1 año | No asignar una regla genérica: pagos, nómina, facturas, ventas y auditoría requieren calendario legal/operativo. |
| 2 años | Conversaciones, cotizaciones expiradas sin venta y órdenes de compra en borrador son candidatas condicionadas; no están automatizadas. |

Un `DELETE` por lotes reduce el tamaño de cada transacción, pero no devuelve
inmediatamente espacio al sistema operativo: PostgreSQL marca tuplas muertas y
autovacuum recupera espacio para reutilización. No ejecutar `VACUUM FULL` como
parte del job: requiere un bloqueo fuerte. Para tablas de crecimiento sostenido,
particionar/archivar puede ser mejor que borrar fila por fila.

## Inventario de tablas

Inventario estático derivado de `scripts/02_tablas.sql` y las migraciones
incrementales actuales: 78 tablas en el SQL canónico y dos más en migraciones
(`cfg.ticket_config`, `seg.refresh_tokens`), 80 nombres distintos. No es un conteo
de una base activa. Hay una discrepancia que debe conciliarse en PostgreSQL aislado:
`FlywayCountsIT` esperaba 72 y se actualizó a 80 según las definiciones actuales;
la expectativa requiere confirmación ejecutando Testcontainers. No se consultó la
base desplegada ni se ejecutó una purga durante esta revisión.

| Tabla | Retención / recomendación |
|---|---|
| `cat.unidades_medida` | Catálogo maestro; conservar. |
| `cat.marcas` | Catálogo maestro; conservar. |
| `cat.categorias` | Árbol de catálogo; conservar y desactivar si aplica. |
| `cat.formas_pago` | Catálogo referenciado por transacciones; conservar. |
| `cat.motivos_movimiento` | Catálogo referenciado por kardex; conservar. |
| `cat.tipos_gasto` | Catálogo referenciado por gastos; conservar. |
| `cat.puestos` | Catálogo de personal; conservar. |
| `cat.estados` | Catálogo geográfico; conservar. |
| `cat.ciudades` | Catálogo geográfico referenciado; conservar. |
| `cfg.configuracion` | Configuración vigente; no purgar por fecha. |
| `cfg.folios` | Consecutivos críticos; nunca purgar automáticamente. |
| `cfg.ticket_config` | Configuración de impresión; conservar. |
| `com.proveedores` | Maestro vinculado a compras y pagos; conservar/desactivar. |
| `com.ordenes_compra` | Historial de compras; conservar. Borradores sin recepción >6 meses son candidatos a revisión, no borrado automático. |
| `com.orden_compra_detalles` | Parte de la orden; conserva junto con su padre. |
| `com.compras` | Registro financiero/fiscal; conservar y archivar según política aprobada. |
| `com.compra_detalles` | Detalle de compra; conserva junto con su padre. |
| `com.devoluciones_compra` | Registro financiero de devoluciones; conservar. |
| `com.devolucion_compra_detalles` | Detalle de devolución; conservar junto con su padre. |
| `com.cuentas_pagar` | Saldo y conciliación; conservar hasta cumplir retención legal y obligaciones pendientes. |
| `com.pagos_proveedor` | Evidencia de pago; conservar junto con la cuenta. |
| `fin.cajas` | Configuración de caja referenciada; conservar/desactivar. |
| `fin.turnos_caja` | Historial de operación y origen de movimientos; conservar. |
| `fin.movimientos_caja` | Libro de caja; conservar y archivar, no purgar por antigüedad genérica. |
| `fin.gastos` | Evidencia contable; conservar conforme a política fiscal aprobada. |
| `fin.ingresos_otros` | Evidencia de ingresos; conservar. |
| `fin.cortes_caja` | Snapshot histórico e inmutable; conservar. |
| `fis.formas_pago_sat` | Catálogo fiscal versionado; conservar. |
| `fis.metodos_pago_sat` | Catálogo fiscal versionado; conservar. |
| `fis.regimenes_fiscales` | Catálogo fiscal versionado; conservar. |
| `fis.usos_cfdi` | Catálogo fiscal versionado; conservar. |
| `fis.claves_prod_serv` | Catálogo fiscal versionado; conservar. |
| `fis.unidades_sat` | Catálogo fiscal versionado; conservar. |
| `fis.impuestos` | Catálogo fiscal referenciado; conservar. |
| `fis.tasas_impuesto` | Mantener tasas históricas para reconstruir operaciones anteriores. |
| `fis.producto_impuesto` | Relación de catálogo vigente; no tiene retención temporal. |
| `fis.facturas` | CFDI/documentos fiscales; no borrar automáticamente; retención legal a validar. |
| `inv.productos` | Maestro relacionado con movimientos y ventas; conservar/desactivar. |
| `inv.producto_codigos_barras` | Relación del catálogo; limpiar solo al retirar producto con proceso explícito. |
| `inv.producto_proveedores` | Relación del catálogo; conservar mientras exista el producto/proveedor. |
| `inv.almacenes` | Maestro referenciado; conservar/desactivar. |
| `inv.inventario` | Estado actual, no historial; conservar. |
| `inv.movimientos_inventario` | Kardex auditable y de alto volumen; conservar/particionar, no purgar automáticamente. |
| `inv.conteos_fisicos` | Evidencia de conciliación de existencias; conservar. |
| `inv.conteos_fisicos_detalle` | Detalle de conciliación; conservar junto con su padre. |
| `inv.traslados` | Historial de movimientos entre almacenes; conservar. |
| `inv.traslado_detalles` | Detalle del traslado; conservar junto con su padre. |
| `notif.notificacion_jobs` | No borrar `PENDIENTE`, `PROCESANDO` ni `ERROR`; los enviados respaldan idempotencia por `(tipo, ref_id)`, por lo que también se conservan hasta rediseñar esa garantía. |
| `notif.notificacion_bandeja` | Purga vigente a 90 días, en lotes de 1,000; conservar esta política de historial de usuario. |
| `notif.chat_conversacion` | Conversaciones: candidato a 2 años, sujeto a política de privacidad/negocio; no automático. |
| `notif.chat_participante` | Retención ligada a conversación/usuario; no borrar por separado. |
| `notif.chat_mensaje` | Contenido: candidato a 2 años con aprobación; conservar mensajes requeridos por investigación/negocio. |
| `rh.empleados` | Maestro con datos personales y nómina asociada; conservar/desactivar, no purgar. |
| `rh.nominas` | Registro de nómina; retención legal/contable a validar, no borrar automáticamente. |
| `seg.roles` | Configuración de autorización; conservar. |
| `seg.permisos` | Configuración de autorización; conservar. |
| `seg.usuario_roles` | Relación de acceso; conservar mientras exista el usuario. |
| `seg.rol_permisos` | Relación de acceso; conservar. |
| `seg.usuarios` | Cuenta y referencias de auditoría/operación; desactivar o anonimizar con proceso aprobado, no purgar por antigüedad. |
| `seg.sesiones` | IP y ubicación son datos personales; 6 meses desde cierre es candidato para revisión, aún no automatizado. No borrar sesiones abiertas. |
| `seg.auditoria` | Append-only con trigger anti-`UPDATE`/`DELETE`; conservar. Para crecimiento, evaluar particionamiento y retención formal con auditoría/legal. |
| `seg.otp_desafios` | Purga mensual implementada: más de 30 días desde `expira_en`, lote máximo 1,000. |
| `seg.refresh_tokens` | Purga mensual implementada: más de 90 días desde `expires_at`, lote máximo 1,000; tokens revocados aún vigentes se conservan. |
| `ven.clientes` | Maestro vinculado a ventas/crédito; conservar/desactivar o anonimizar con proceso aprobado. |
| `ven.cotizaciones` | Candidatas a 2 años solo si expiradas, sin venta generada y no necesarias para disputa; revisión antes de automatizar. |
| `ven.cotizacion_detalles` | Sigue la retención de la cotización; no purgar por separado. |
| `ven.ventas` | Registro comercial/financiero; conservar y archivar según retención aprobada. |
| `ven.venta_detalles` | Evidencia del detalle vendido; conservar con la venta. |
| `ven.devoluciones_venta` | Registro de devolución ligado a venta; conservar. |
| `ven.devolucion_detalles` | Detalle de devolución ligado a venta/inventario; conservar. |
| `ven.cuentas_cobrar` | Obligaciones y saldos; conservar hasta liquidación y vencimiento de retención legal. |
| `ven.pagos_cliente` | Evidencia de pago; conservar con cuenta y movimiento de caja. |
| `ven.rentas` | Contratos, depósitos y estado de herramienta; conservar hasta liquidar y aplicar retención aprobada. |
| `ven.renta_detalles` | Detalle contractual; conservar con la renta. |
| `ven.lineas_credito` | Historial de autorización y vigencia; conservar mientras existan saldos/reclamos. |
| `ven.descuentos` | Configuración histórica; desactivar al vencer, no purgar. |
| `ven.promociones` | Configuración histórica; desactivar al vencer, no purgar. |
| `ven.promocion_categorias` | Relación histórica de promoción; conservar con su promoción. |
| `ven.promocion_productos` | Relación histórica de promoción; conservar con su promoción. |
| `ven.promocion_usos` | Evidencia de uso ligada a ventas/clientes; conservar para reportes y auditoría. |

## Alternativas para crecimiento

- Antes de desplegar V40, medir tamaño/filas en staging con una consulta de
  `pg_stat_user_tables` y revisar el plan de los `DELETE`. V40 crea índices
  normales dentro de Flyway; sobre una tabla grande, la construcción puede
  bloquear escrituras. No ejecutar esa migración en producción sin validar el
  tiempo/impacto; si el volumen lo requiere, planear la construcción concurrente
  desde una conexión operativa directa a PostgreSQL, no desde PgBouncer.
  Estimación de tamaño (solo lectura):

  ```sql
  SELECT schemaname, relname, n_live_tup AS filas_estimadas,
         pg_size_pretty(pg_total_relation_size(relid)) AS tamano_total
  FROM pg_stat_user_tables
  WHERE (schemaname, relname) IN (
      ('seg', 'otp_desafios'), ('seg', 'refresh_tokens'),
      ('notif', 'notificacion_bandeja')
  )
  ORDER BY pg_total_relation_size(relid) DESC;
  ```

- Para `seg.auditoria` e `inv.movimientos_inventario`, usar particionamiento temporal
  y archivado verificable antes de cualquier expiración; el delta de particionamiento
  actual requiere ventana y coordinación manual.
- Para la cola de notificaciones, conservar los errores para reintento/diagnóstico;
  definir una retención de `ENVIADA` solo después de separar la clave idempotente del
  historial eliminable.
- Para sesiones, chat, cotizaciones y borradores de compra, tomar la decisión con
  negocio/privacidad, medir filas/índices en staging y hacer una restauración de
  respaldo/PITR antes de habilitar una política destructiva.
- Validar en un PostgreSQL efímero: esquema Flyway limpio, límite exacto de lote,
  exclusión de datos dentro de retención, bloqueo advisory entre dos trabajadores,
  métricas de filas/tiempo/WAL y repetición idempotente. Después probar en staging
  con respaldo restaurable; nunca usar la base productiva como banco de pruebas.