#!/usr/bin/env bash
# Sube GameLab a tu servidor de Oracle Cloud y lo deja funcionando.
#
#   bash despliegue-oracle/subir.sh <IP_PUBLICA> <RUTA_DE_LA_LLAVE.key> [DOMINIO]
#
# Ejemplo:
#   bash despliegue-oracle/subir.sh 129.146.10.20 ~/Descargas/ssh-key-2026-11-14.key
#
# Junta el jar recién compilado, una copia actual de la base gamelab y la carpeta config/
# (tokens privados), los copia por SSH y ejecuta instalar.sh en el servidor.
# Puedes volver a ejecutarlo cuando cambies el código: actualiza el jar sin borrar la base.
# Con REIMPORTAR=1 delante también reemplaza la base del servidor por la de tu laptop.
set -euo pipefail

IP="${1:?Uso: subir.sh <IP_PUBLICA> <LLAVE.key> [DOMINIO]}"
LLAVE="${2:?Falta la ruta de la llave .key que descargaste de Oracle}"
DOMINIO="${3:-}"
PROYECTO="$(cd "$(dirname "$0")/.." && pwd)"
PAQUETE="$PROYECTO/despliegue-oracle/paquete"
SSH_OPC=(-i "$LLAVE" -o StrictHostKeyChecking=accept-new -o ConnectTimeout=15)

[ -f "$LLAVE" ] || { echo "No encuentro la llave: $LLAVE"; exit 1; }
chmod 600 "$LLAVE"

echo "==> Compilando el jar"
cd "$PROYECTO"
MVN=$(command -v mvn || echo "$HOME/.local/bin/mvn")
"$MVN" -q package -DskipTests

# Pase lo que pase (error, Ctrl+C), el paquete local con tokens y datos de clientes se borra al salir.
trap 'rm -rf "$PAQUETE"' EXIT

echo "==> Armando el paquete"
# Siempre desde cero: el paquete lleva secretos y la copia de la base, nada viejo debe colarse.
rm -rf "$PAQUETE"
mkdir -p "$PAQUETE/config"
chmod 700 "$PAQUETE"
cp target/comparador-laptops-1.0.0.jar "$PAQUETE/gamelab.jar"
cp config/*.properties "$PAQUETE/config/"
DB_PASS=$(grep '^db.password=' src/main/resources/db.properties | cut -d= -f2-)
MYSQL_PWD="$DB_PASS" mysqldump -ugamelab --single-transaction --no-tablespaces \
  --default-character-set=utf8mb4 gamelab > "$PAQUETE/gamelab.sql"
echo "   Laptops en la copia: $(grep -o "INSERT INTO \`laptops\`" "$PAQUETE/gamelab.sql" | wc -l) bloque(s), base de $(du -h "$PAQUETE/gamelab.sql" | cut -f1)"
cp despliegue-oracle/instalar.sh "$PAQUETE/"

echo "==> Copiando al servidor $IP (puede tardar un par de minutos)"
ssh "${SSH_OPC[@]}" "ubuntu@$IP" 'mkdir -p ~/gamelab && chmod 700 ~/gamelab'
scp "${SSH_OPC[@]}" -r "$PAQUETE"/* "ubuntu@$IP:~/gamelab/"

echo "==> Instalando en el servidor"
ssh "${SSH_OPC[@]}" "ubuntu@$IP" "sudo REIMPORTAR=${REIMPORTAR:-0} bash ~/gamelab/instalar.sh $IP $DOMINIO"

echo "==> Borrando el paquete local (tokens y copia de la base con datos de clientes)"
rm -rf "$PAQUETE"
