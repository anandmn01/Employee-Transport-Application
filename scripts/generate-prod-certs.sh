#!/usr/bin/env bash
set -euo pipefail

# Generates development/staging TLS certificates for docker-compose.prod.yml:
#   - deploy/certs/kafka/kafka.broker.keystore.p12 + kafka.truststore.p12 (Kafka SASL_SSL)
#   - deploy/certs/edge/tls.crt + tls.key (Nginx :443 TLS termination)
# For internet-facing production, replace deploy/certs/edge/* and deploy/certs/kafka/*
# with certificates issued by your enterprise PKI / ACME / cert-manager.

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]:-$0}")/.." && pwd)"
KAFKA_DIR="$REPO_ROOT/deploy/certs/kafka"
EDGE_DIR="$REPO_ROOT/deploy/certs/edge"

KEYSTORE_PASS="${KAFKA_SSL_KEYSTORE_PASSWORD:?Set KAFKA_SSL_KEYSTORE_PASSWORD}"
TRUSTSTORE_PASS="${KAFKA_SSL_TRUSTSTORE_PASSWORD:?Set KAFKA_SSL_TRUSTSTORE_PASSWORD}"

mkdir -p "$KAFKA_DIR" "$EDGE_DIR"

echo "================================================================================"
echo "[STAGING / LOCAL ONLY] Generating self-signed certificates for 'localhost' and"
echo "internal Docker DNS 'kafka'. NEVER use self-signed certs for public production"
echo "endpoints—provision CA-signed / ACME (Let's Encrypt) certificates instead."
echo "================================================================================"

echo "1. Generating internal CA..."
openssl req -x509 -newkey rsa:4096 -sha256 -days 365 -nodes \
  -keyout "$KAFKA_DIR/ca.key" \
  -out "$KAFKA_DIR/ca.crt" \
  -subj "/CN=FleetPulse-Internal-CA/O=FleetPulse" >/dev/null 2>&1

echo "2. Generating Kafka broker certificate (SAN: DNS:kafka, DNS:localhost, IP:127.0.0.1)..."
cat > "$KAFKA_DIR/broker-ext.cnf" <<'EOF'
basicConstraints=CA:FALSE
keyUsage=critical,digitalSignature,keyEncipherment
extendedKeyUsage=serverAuth,clientAuth
subjectAltName=DNS:kafka,DNS:localhost,IP:127.0.0.1
EOF

openssl req -newkey rsa:2048 -nodes \
  -keyout "$KAFKA_DIR/broker.key" \
  -out "$KAFKA_DIR/broker.csr" \
  -subj "/CN=kafka/O=FleetPulse" >/dev/null 2>&1

openssl x509 -req -in "$KAFKA_DIR/broker.csr" \
  -CA "$KAFKA_DIR/ca.crt" -CAkey "$KAFKA_DIR/ca.key" -CAcreateserial \
  -out "$KAFKA_DIR/broker.crt" -days 365 -sha256 -extfile "$KAFKA_DIR/broker-ext.cnf" >/dev/null 2>&1

openssl verify -CAfile "$KAFKA_DIR/ca.crt" "$KAFKA_DIR/broker.crt"

openssl pkcs12 -export \
  -in "$KAFKA_DIR/broker.crt" -inkey "$KAFKA_DIR/broker.key" -certfile "$KAFKA_DIR/ca.crt" \
  -name kafka -out "$KAFKA_DIR/kafka.broker.keystore.p12" \
  -passout "pass:$KEYSTORE_PASS"

rm -f "$KAFKA_DIR/kafka.truststore.p12"
keytool -importcert -noprompt -alias fleetpulse-ca \
  -file "$KAFKA_DIR/ca.crt" \
  -keystore "$KAFKA_DIR/kafka.truststore.p12" \
  -storetype PKCS12 \
  -storepass "$TRUSTSTORE_PASS" >/dev/null 2>&1

echo "3. Generating Nginx Edge HTTPS certificate..."
openssl req -x509 -newkey rsa:2048 -sha256 -days 365 -nodes \
  -keyout "$EDGE_DIR/tls.key" \
  -out "$EDGE_DIR/tls.crt" \
  -subj "/CN=localhost/O=FleetPulse" \
  -addext "subjectAltName=DNS:localhost,IP:127.0.0.1" >/dev/null 2>&1

rm -f "$KAFKA_DIR/broker.csr" "$KAFKA_DIR/broker-ext.cnf" "$KAFKA_DIR/ca.srl" "$KAFKA_DIR/broker.key" "$KAFKA_DIR/broker.crt"
chmod 755 "$KAFKA_DIR" "$EDGE_DIR"
chmod 600 "$KAFKA_DIR/ca.key" "$EDGE_DIR/tls.key"
chmod 644 "$KAFKA_DIR/ca.crt" "$KAFKA_DIR/kafka.broker.keystore.p12" "$KAFKA_DIR/kafka.truststore.p12" "$EDGE_DIR/tls.crt"

echo "Generated TLS assets under deploy/certs/kafka and deploy/certs/edge"
