#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
source scripts/java21.sh
case "${1:-}" in
  --built) test -f app/target/startlaan.jar && test -f kontaktregister/target/kontaktregister.jar || {
    echo "Bygg først med ./verify.sh eller start med ./start.sh." >&2; exit 1; } ;;
  "") mvn -B -ntp -DskipTests package ;;
  *) echo "Bruk ./start.sh [--built]" >&2; exit 1 ;;
esac
for port in 8090 8091; do
  if (echo >/dev/tcp/127.0.0.1/"$port") >/dev/null 2>&1; then
    echo "Port $port er i bruk. Stopp den forrige kjøringen først." >&2
    exit 1
  fi
done
docker compose up -d --wait
mkdir -p target
java -Xmx192m -jar kontaktregister/target/kontaktregister.jar >target/kontaktregister.log 2>&1 &
registry=$!
cleanup() {
  kill "$registry" ${app:-} 2>/dev/null || true
  wait "$registry" ${app:-} 2>/dev/null || true
}
trap cleanup EXIT
trap 'exit 130' INT TERM
java -Xmx384m -jar app/target/startlaan.jar >target/startlaan.log 2>&1 &
app=$!
for ((i=0;i<90;i++)); do
  if ! kill -0 "$app" "$registry" 2>/dev/null; then break; fi
  if curl -fsS --max-time 2 http://127.0.0.1:8090/api/session >/dev/null 2>&1 &&
      curl -fsS --max-time 2 -H 'Content-Type: application/json' -d '{"fodselsnummer":"32019000001"}' \
        http://127.0.0.1:8091/kontaktregister/oppslag >/dev/null 2>&1; then
    echo 'Startlån er klar på http://127.0.0.1:8090'
    echo 'Ctrl+C stopper begge JAR-ene. Stopp Kafka og PostgreSQL med docker compose stop.'
    wait "$app"
    exit $?
  fi
  sleep 1
done
tail -n 30 target/{kontaktregister,startlaan}.log
exit 1
