#!/usr/bin/env bash
# ============================================================================
# gen-dev-cert.sh — Certificados TLS de PRUEBA para el stack de ferretería
# ----------------------------------------------------------------------------
# Genera una CA local y certificados de servidor firmados por ella:
#
#   dev-ca.crt / dev-ca.key       CA local. Instala dev-ca.crt en el
#                                 dispositivo cliente para confiar sin warnings.
#   server.crt / server.key       Certificado para nginx (frontend) y Spring
#                                 Boot (SAN localhost + ferreteria-backend + LAN).
#   backend.p12                   El mismo cert de server en PKCS12 (Spring).
#   pgbouncer.crt / pgbouncer.key Certificado para la conexión TLS del backend
#                                 a PgBouncer (SAN DNS:pgbouncer + LAN).
#
# Uso:
#   ./scripts/gen-dev-cert.sh                 # detecta las IPs de la LAN
#   LAN_IPS="192.168.1.50 10.0.0.7" ./scripts/gen-dev-cert.sh
#   EXTRA_SANS="DNS:mi-host.local" ./scripts/gen-dev-cert.sh
#   SSL_KEY_STORE_PASSWORD=mipass ./scripts/gen-dev-cert.sh
#   REGEN_CA=1 ./scripts/gen-dev-cert.sh      # fuerza una CA nueva
#
# Por defecto reutiliza la CA existente para no invalidar la confianza ya
# instalada en los clientes; solo reemite los certificados de servidor.
#
# Las claves NO se versionan ni se hornean en las imágenes: certs/ está en
# .gitignore y docker-compose.yml lo monta en runtime (read-only).
# ============================================================================
set -euo pipefail

SCRIPT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)"
OUT_DIR="${1:-$SCRIPT_DIR/../certs}"
P12_PASS="${SSL_KEY_STORE_PASSWORD:-ferreteria-dev-tls}"
DAYS="${TLS_DAYS:-825}"

command -v openssl >/dev/null 2>&1 || {
  echo "ERROR: falta openssl en el host." >&2
  exit 1
}

mkdir -p "$OUT_DIR"
# 755 para que los usuarios no-root de los contenedores (backend y pgbouncer)
# puedan atravesar el directorio y leer sus certificados/claves.
chmod 755 "$OUT_DIR"

# ── SANs: localhost + nombre interno + todas las IPv4 de la LAN ─────────────
SAN="DNS:localhost,DNS:ferreteria-backend,IP:127.0.0.1"
if [[ -n "${LAN_IPS:-}" ]]; then
  LAN_LIST="$LAN_IPS"
else
  LAN_LIST="$(ip -4 -o addr show scope global 2>/dev/null | awk '{print $4}' | cut -d/ -f1 | sort -u)"
fi
for ip in $LAN_LIST; do
  [[ "$ip" == 127.* ]] && continue
  SAN="$SAN,IP:$ip"
done
if [[ -n "${EXTRA_SANS:-}" ]]; then
  SAN="$SAN,${EXTRA_SANS}"
fi
# PgBouncer se consume por el nombre de servicio de compose.
PG_SAN="DNS:pgbouncer,$SAN"

# ── CA: reutilizar salvo REGEN_CA=1 ─────────────────────────────────────────
if [[ "${REGEN_CA:-0}" == "1" || ! -f "$OUT_DIR/dev-ca.crt" || ! -f "$OUT_DIR/dev-ca.key" ]]; then
  echo "→ Generando CA local en $OUT_DIR"
  rm -f "$OUT_DIR/dev-ca.srl"
  openssl req -x509 -newkey rsa:2048 -sha256 -days "$DAYS" -nodes \
    -keyout "$OUT_DIR/dev-ca.key" -out "$OUT_DIR/dev-ca.crt" \
    -subj "/CN=Ferreteria Dev CA/O=Ferreteria Dev" \
    -addext "basicConstraints=critical,CA:TRUE" \
    -addext "keyUsage=critical,keyCertSign,cRLSign"
else
  echo "→ Reutilizando CA existente en $OUT_DIR (REGEN_CA=1 para renovarla)"
fi

issue_cert() {
  local name="$1" san="$2" key_mode="$3"

  echo "→ Generando certificado $name (SAN: $san)"
  openssl req -newkey rsa:2048 -sha256 -nodes \
    -keyout "$OUT_DIR/$name.key" -out "$OUT_DIR/$name.csr" \
    -subj "/CN=$name/O=Ferreteria Dev"

  cat > "$OUT_DIR/$name.ext" <<EOF
basicConstraints=CA:FALSE
keyUsage=digitalSignature,keyEncipherment
extendedKeyUsage=serverAuth
subjectAltName=$san
EOF

  openssl x509 -req -in "$OUT_DIR/$name.csr" \
    -CA "$OUT_DIR/dev-ca.crt" -CAkey "$OUT_DIR/dev-ca.key" -CAcreateserial \
    -out "$OUT_DIR/$name.crt" -days "$DAYS" -sha256 -extfile "$OUT_DIR/$name.ext"

  chmod "$key_mode" "$OUT_DIR/$name.key"
  chmod 644 "$OUT_DIR/$name.crt"
  rm -f "$OUT_DIR/$name.csr" "$OUT_DIR/$name.ext"
}

issue_cert server "$SAN" 600
# La imagen de PgBouncer corre como usuario `postgres` (no-root): su clave
# debe ser legible por ese usuario. Es un certificado de desarrollo, no de prod.
issue_cert pgbouncer "$PG_SAN" 644

echo "→ Empaquetando PKCS12 para Spring Boot (alias=ferreteria)"
openssl pkcs12 -export \
  -in "$OUT_DIR/server.crt" -inkey "$OUT_DIR/server.key" \
  -name ferreteria -out "$OUT_DIR/backend.p12" -passout "pass:$P12_PASS"

# Permisos: claves privadas PEM solo para el usuario; el .p12 va 644 porque el
# contenedor del backend corre como usuario no-root y debe poder leerlo (va
# cifrado con P12_PASS). La clave de PgBouncer queda 644 por el usuario del
# contenedor; solo es válida para desarrollo.
chmod 600 "$OUT_DIR/dev-ca.key" "$OUT_DIR/server.key"
chmod 644 "$OUT_DIR/dev-ca.crt" "$OUT_DIR/server.crt" "$OUT_DIR/backend.p12"

echo
echo "✔ Certificados listos:"
echo "  - Front (nginx):   https://<IP-LAN>:8443   (cert: server.crt)"
echo "  - Back  (Spring):  https://<IP-LAN>:8083   (keystore: backend.p12)"
echo "  - BD    (PgBouncer): TLS en :6432          (cert: pgbouncer.crt)"
echo "  - Confía en la CA instalando: $OUT_DIR/dev-ca.crt"
echo
echo "  SANs server:    $SAN"
echo "  SANs pgbouncer: $PG_SAN"
echo
echo "  psql con TLS (ejemplo):"
echo "    psql \"host=<IP-LAN> port=6432 dbname=ferreteria user=ferreteria_app \\"
echo "          sslmode=verify-full sslrootcert=$OUT_DIR/dev-ca.crt\""
