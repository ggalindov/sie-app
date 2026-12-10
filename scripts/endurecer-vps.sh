#!/bin/bash
# Endurecimiento del VPS (caida total 2026-12-09 21:59 hora Colombia). Causa real, segun los
# logs: el agente de Hostinger (qemu-ga) corrio un mantenimiento de disco (fstrim/unmap) a las
# 21:41 y a las 21:59 la VM se detuvo desde el hipervisor, sin apagado del sistema, y quedo en
# estado "Parada" hasta el reinicio manual. No fue memoria, CPU, disco ni el codigo de SIE.
# Nada dentro de la VM puede encender una VM detenida: la defensa contra eso es un monitor
# EXTERNO con alertas (ver DEPLOY.md). Este script cubre lo que si depende de la VM: que todo
# arranque solo tras un reinicio, que un kernel colgado se reinicie, y que nada muera en silencio.
# Idempotente: se puede correr las veces que sea. Uso (en el VPS, como root):
#   bash /root/sie-juridicos/scripts/endurecer-vps.sh
set -u

echo "== 1. Swap de 2 GB y reinicio automatico si el kernel se cuelga =="
if ! swapon --show | grep -q '/swapfile'; then
  [ -f /swapfile ] || { fallocate -l 2G /swapfile || dd if=/dev/zero of=/swapfile bs=1M count=2048; }
  chmod 600 /swapfile
  mkswap /swapfile >/dev/null
  swapon /swapfile
fi
grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
cat > /etc/sysctl.d/99-sie.conf <<'EOF'
vm.swappiness=10
vm.vfs_cache_pressure=50
# Si el kernel se cuelga de verdad, que se reinicie solo a los 10 s en vez de quedar muerto.
kernel.panic=10
EOF
sysctl -p /etc/sysctl.d/99-sie.conf >/dev/null

echo "== 2. Docker y sshd arrancan solos al reiniciar =="
systemctl enable docker containerd ssh >/dev/null 2>&1 || systemctl enable docker containerd sshd >/dev/null 2>&1

echo "== 3. Logs del sistema acotados (que no llenen el disco) =="
mkdir -p /etc/systemd/journald.conf.d
printf '[Journal]\nSystemMaxUse=300M\n' > /etc/systemd/journald.conf.d/sie.conf
systemctl restart systemd-journald

echo "== 4. Cron: vigilante del backend, respaldo nocturno, limpieza semanal de Docker =="
chmod +x /root/sie-juridicos/scripts/*.sh
TMP=$(mktemp)
crontab -l 2>/dev/null | grep -v -e 'vigilante-backend.sh' -e 'respaldo-db.sh' -e 'docker builder prune' -e 'docker image prune' > "$TMP"
cat >> "$TMP" <<'EOF'
* * * * * /root/sie-juridicos/scripts/vigilante-backend.sh >> /var/log/vigilante-backend.log 2>&1
0 3 * * * /root/sie-juridicos/scripts/respaldo-db.sh < /dev/null >> /root/respaldos-db/respaldo.log 2>&1
30 4 * * 0 docker builder prune -af --filter until=168h >/dev/null 2>&1; docker image prune -af --filter until=168h >/dev/null 2>&1
EOF
crontab "$TMP"; rm -f "$TMP"
mkdir -p /root/respaldos-db

echo "== Estado final =="
free -m; swapon --show; df -h /; systemctl is-active docker; crontab -l
