#!/bin/bash
# Vigilante del stack de produccion. Corre cada minuto desde cron (lo instala
# scripts/endurecer-vps.sh).
#
# - Caida 2026-11-19: la JVM quedo viva pero sin atender HTTP durante horas y Docker no la
#   reinicio porque el proceso nunca termino. Si /api/salud (backend) o "/" (frontend) fallan
#   3 veces seguidas, se reinicia ese contenedor.
# - Caida 2026-12-09: si algun contenedor del stack no esta corriendo (p. ej. tras un reinicio
#   del host o un OOM-kill), se levanta de nuevo con docker compose up -d.

cd /root/sie-juridicos || exit 1
COMPOSE="docker compose -f docker-compose.prod.yml --env-file .env.prod"
MAX_FALLOS=3

# No intervenir mientras alguien despliega (compose up/build/down en curso) ni solaparse
# consigo mismo si una corrida anterior sigue viva.
exec 9>/tmp/vigilante.lock
flock -n 9 || exit 0
if pgrep -f "docker compose .*(up|build|down|restart)" >/dev/null || pgrep -f "docker-buildx" >/dev/null; then
  exit 0
fi

# 1. Contenedores caidos o ausentes -> levantar el stack (sin --build: nunca compila aqui).
CORRIENDO=$($COMPOSE ps --status running --services 2>/dev/null | sort | tr '\n' ' ')
ESPERADOS=$($COMPOSE config --services 2>/dev/null | sort | tr '\n' ' ')
if [ -n "$ESPERADOS" ] && [ "$CORRIENDO" != "$ESPERADOS" ]; then
  echo "$(date -Is) contenedores corriendo [$CORRIENDO] != esperados [$ESPERADOS], levantando stack"
  $COMPOSE up -d >/dev/null 2>&1
  exit 0
fi

# 2. Contenedores vivos pero sordos -> reiniciar.
revisar() {
  local contenedor="$1" url="$2" estado="/tmp/vigilante-$1.fallos"
  local inicio segundos fallos
  inicio=$(docker inspect -f '{{.State.StartedAt}}' "$contenedor" 2>/dev/null)
  if [ -n "$inicio" ]; then
    segundos=$(( $(date +%s) - $(date -d "$inicio" +%s) ))
    [ "$segundos" -lt 120 ] && return 0
  fi
  if docker exec "$contenedor" wget -q -T 5 -O /dev/null "$url"; then
    rm -f "$estado"; return 0
  fi
  fallos=$(( $(cat "$estado" 2>/dev/null || echo 0) + 1 ))
  echo "$fallos" > "$estado"
  echo "$(date -Is) $contenedor no responde en $url ($fallos/$MAX_FALLOS)"
  if [ "$fallos" -ge "$MAX_FALLOS" ]; then
    echo "$(date -Is) REINICIANDO $contenedor"
    docker restart "$contenedor"
    rm -f "$estado"
  fi
}

revisar sie-juridicos-prod-backend-1 http://127.0.0.1:8080/api/salud
revisar sie-juridicos-prod-frontend-1 http://127.0.0.1:3000/
