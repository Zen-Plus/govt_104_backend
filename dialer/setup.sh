#!/usr/bin/env bash
# Installs the phone server (Asterisk) in /opt/dialer. Does not touch the CRM containers.
# Usage:  bash dialer/setup.sh <PUBLIC_IP> <DOMAIN[:PORT]>
# Safe to run again: the existing secret is kept.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"
PUBLIC_IP="${1:-}"; SITE="${2:-}"; T=/opt/dialer
[[ "$PUBLIC_IP" =~ ^[0-9]{1,3}(\.[0-9]{1,3}){3}$ && -n "$SITE" ]] || { echo "Usage: bash dialer/setup.sh <PUBLIC_IP> <DOMAIN[:PORT]>" >&2; exit 1; }
[ -d "$T" ] && [ -w "$T" ] || { echo "First run:  sudo mkdir -p $T && sudo chown \$USER: $T" >&2; exit 1; }

# The folder is private; the files inside stay readable for the Asterisk user in the container.
chmod 700 "$T"; mkdir -p "$T/asterisk"
cp asterisk/docker-compose.yml asterisk/generate-pjsip-users.mjs "$T/"
cp asterisk/conf/*.conf "$T/asterisk/"

umask 077
if [ ! -f "$T/.env" ]; then
  printf 'DIALER_SECRET=%s\nEXT_START=1000\nEXT_END=1999\nSIP_CONTEXT=internal\n' "$(openssl rand -hex 32)" > "$T/.env"
  echo "New DIALER_SECRET generated in $T/.env"
fi
get() { sed -n "s/^$1=//p" "$T/.env"; }
# Read by the backend container (docker-compose.override.yml). Same secret, so the passwords match.
cat > "$T/backend-dialer.env" <<EOF
DIALER_SECRET=$(get DIALER_SECRET)
DIALER_EXT_START=$(get EXT_START)
DIALER_EXT_END=$(get EXT_END)
DIALER_WS_URL=wss://$SITE/ws
DIALER_DOMAIN=${SITE%%:*}
EOF
printf 'SIP_WS_ORIGIN=wss://%s\n' "$SITE" > "$T/frontend-dialer.env"

cat > "$T/asterisk/rtp.conf" <<EOF
[general]
rtpstart=10000
rtpend=10100
icesupport=yes

; Tell browsers the public address instead of the Docker one.
[ice_host_candidates]
172.30.0.10 => $PUBLIC_IP,include_local_address
EOF

docker run --rm --user "$(id -u):$(id -g)" -v "$T:/work" -w /work -e OUTPUT=/work/asterisk/pjsip_users.conf \
  node:22-alpine node generate-pjsip-users.mjs > /dev/null
chmod 644 "$T"/asterisk/*.conf

cd "$T"
docker compose up -d
docker compose restart asterisk >/dev/null   # re-read the settings (this drops calls in progress)
for _ in $(seq 1 30); do docker exec asterisk asterisk -rx 'core show uptime' >/dev/null 2>&1 && break; sleep 1; done
docker exec asterisk asterisk -rx 'core waitfullybooted' || true
echo "Expected 1000 -> $(docker exec asterisk asterisk -rx 'pjsip show endpoints' | grep 'Objects found')"
docker exec asterisk asterisk -rx 'dialplan show internal' | grep _1XXX
