# Despliegue — Sistema Integral de Ferretería · PostgreSQL

Tres formas de desplegar la misma base, de menor a mayor escala:

| Opción | Uso | Escalamiento |
|--------|-----|--------------|
| **Podman Compose** (`docker-compose.yml`) | Desarrollo / servidor único | Vertical (límites CPU/RAM) + réplica de lectura opcional |
| **Kubernetes** (`k8s/`) | Clúster | Vertical (StatefulSet) + horizontal (HPA en PgBouncer) |
| **Terraform** (`terraform/`) | El clúster anterior, como código | Los mismos knobs como variables |

---

## 1) Podman Compose

```bash
cd deploy
cp .env.example .env        # EDITAR credenciales antes de producción
./scripts/gen-dev-cert.sh   # TLS de prueba (CA + certs front/back + PgBouncer)
podman compose up -d        # o: podman-compose up -d

# La app queda en HTTPS: https://localhost:8443 (http://localhost:8080 redirige).
# Desde otro dispositivo usa https://<IP-LAN>:8443 e instala certs/dev-ca.crt.
# El backend también conecta a PgBouncer con TLS (sslmode=verify-full).

# Con réplica de lectura (streaming replication):
podman compose --profile replica up -d
```

Qué hace automáticamente en el primer arranque:
1. Crea rol `replicator` y aplica contraseñas desde `.env`.
2. Ejecuta `../scripts/01..05` en orden → esquemas, 70 tablas, vistas,
   parametría, usuario `admin` y datos demo.
3. Levanta PgBouncer con pool transaccional (1000 clientes / ~60 conexiones reales).

**La aplicación se conecta a:** `localhost:6432` · bd `ferreteria` · usuario `ferreteria_app`
con TLS (`sslmode=verify-full`, CA en `certs/dev-ca.crt`). El primario directo
queda en `5432` solo para administración; la réplica en `5433`. La pata
PgBouncer→PostgreSQL viaja dentro de la red aislada `db-net`.

```bash
# Verificación rápida
podman exec ferreteria-postgres-primary psql -U postgres -d ferreteria \
  -c "SELECT * FROM ven.vw_resumen_dashboard;"
```

Detalles probados que conviene conocer:
- El entrypoint oficial **ignora subdirectorios** en `initdb.d`: los mounts son archivos planos con prefijos de orden (`00_roles.sh`, `10_01_…sql`, …).
- `99_app_password.sh` corre al final porque el rol `ferreteria_app` nace dentro de `01_base_esquemas.sql`.
- La imagen oficial de PgBouncer tiene el binario en `/opt/pgbouncer/pgbouncer`; su entrypoint propio exige otras variables, por eso el servicio lo reemplaza (`entrypoint: []`) y renderiza `pgbouncer.ini` + `userlist.txt` desde `.env`.

---

## 2) Kubernetes

```bash
cd deploy/k8s
kubectl apply -f 00-base.yaml
kubectl apply -f 10-postgres.yaml
kubectl rollout status statefulset/postgres -n ferreteria --timeout=180s

# Scripts SQL como ConfigMap + migración inicial
kubectl -n ferreteria create configmap ferreteria-sql \
  --from-file=../../scripts/ --dry-run=client -o yaml | kubectl apply -f -
kubectl apply -f 40-migration-job.yaml && kubectl -n ferreteria logs job/ferreteria-db-init -f

kubectl apply -f 20-pgbouncer.yaml
kubectl apply -f 30-networkpolicy.yaml
```

- **Vertical**: resources/PVC del StatefulSet.
- **Horizontal**: HPA de PgBouncer 2→4 réplicas por CPU 70 % + PDB minAvailable=1.
- **Red**: NetworkPolicies zero-trust (PgBouncer y Job de migración → PostgreSQL).
- HA completa con failover: migrar al operador CloudNativePG manteniendo el mismo modelo SQL.

## 3) Terraform

```bash
cd deploy/terraform
cp terraform.tfvars.example terraform.tfvars   # editar credenciales
terraform init && terraform plan && terraform apply
```

Variables clave: `pg_cpu_limit` / `pg_memory_limit` / `storage_size` (vertical),
`pgbouncer_hpa_min/max/cpu_target` (horizontal; máximo inicial 4 para mantener
el pool por debajo de `max_connections`), `load_demo_data=false` por defecto.
Salidas: DSN JDBC vía PgBouncer listo para Spring Boot.

> Nota: Terraform requiere binario `terraform` (o OpenTofu ≥1.6) instalado; los manifiestos
> generados equivalen 1:1 a los YAML de `k8s/`.

---

## Producción (checklist)

- [ ] Cambiar TODAS las credenciales de `.env` / secrets (usar Vault/SealedSecrets)
- [ ] Fijar versiones de imagen por digest (`PGBOUNCER_IMAGE@sha256:…`)
- [ ] Demo fuera de prod por construcción: compose no monta `05_dummy.sql` y el job
  `40-migration-job.yaml` usa lista explícita 01–04+vistas (demo solo vía backend
  perfil `demo`); aun así verificar ausencia de usuarios demo tras init
- [ ] Migraciones: owner declarado; backend con Flyway `enabled:false` en prod →
  esquema vía job `40-migration-job.yaml`, deltas vía migraciones V*. Registrar
  `SHOW wal_level/archive_mode` y drill de restore en staging
- [ ] Red: CNI con enforcement de NetworkPolicy (Calico/Cilium); probar
  denegado pod no autorizado→postgres:5432 y permitido pgbouncer/db-init→postgres
- [ ] Backups: pgBackRest/WAL-G sobre el volumen + prueba de restauración
- [ ] Monitoreo: `postgres_exporter` + alertas sobre `pg_stat_statements`, replicación y autovacuum
- [ ] Réplicas de lectura para reportes si el POS crece a varias sucursales
