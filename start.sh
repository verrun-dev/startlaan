#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
# With no arguments Docker Desktop owns everything. In debug mode the
# public URL stays fixed and only the selected process moves to IntelliJ.
mode=${1:-all}
case "$mode" in
  stop) exec docker compose stop ;;
  all|sak|portal|begge)
    files=(-f compose.yaml)
    local_apps=()
    for app in portal sak; do
      port=8092
      [[ "$app" == sak ]] && port=8093
      if [[ "$mode" == "$app" || "$mode" == begge ]]; then
        files+=(-f "compose.debug-$app.yaml")
        local_apps+=("$app")
      elif (echo >/dev/tcp/127.0.0.1/"$port") >/dev/null 2>&1; then
        echo "Port $port er i bruk. Stopp $app i IntelliJ før du bytter modus." >&2
        exit 1
      fi
    done
    if (( ${#local_apps[@]} > 0 )); then
      # An inactive Compose profile does not stop an already running consumer.
      docker compose stop "${local_apps[@]}"
    fi
    export COMPOSE_PARALLEL_LIMIT=1
    docker compose "${files[@]}" up -d --build --wait
    if [[ "$mode" == sak || "$mode" == begge ]]; then
      echo "Velg Debug i IntelliJ → Startlån – Saksbehandling (8093)"
    fi
    if [[ "$mode" == portal || "$mode" == begge ]]; then
      echo "Velg Debug i IntelliJ → Startlån – Søknadsportal (8092)"
    fi
    echo "Søknadsportal   http://127.0.0.1:${STARTLAAN_PORT:-8090}/#portal"
    echo "Saksbehandling  http://127.0.0.1:${STARTLAAN_PORT:-8090}/"
    echo "Stopp med ./start.sh stop. Data beholdes."
    exit 0 ;;
  --local|--built) ;;
  *) echo "Bruk ./start.sh [sak|portal|begge|stop|--local|--built]" >&2; exit 1 ;;
esac
source scripts/java21.sh
case "${1:-}" in
  --built) test -f app/target/startlaan.jar && test -f kontaktregister/target/kontaktregister.jar || {
    echo "Bygg først med ./verify.sh eller start med ./start.sh." >&2; exit 1; } ;;
  --local) mvn -B -ntp -DskipTests package ;;
esac
for port in 8090 8091; do
  if (echo >/dev/tcp/127.0.0.1/"$port") >/dev/null 2>&1; then
    echo "Port $port er i bruk. Stopp den forrige kjøringen først." >&2
    exit 1
  fi
done
docker compose up -d --wait postgres kafka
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
