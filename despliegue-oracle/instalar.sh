#!/usr/bin/env bash
# Instala o actualiza GameLab en el servidor Ubuntu de Oracle Cloud.
# Lo lanza subir.sh por SSH; no hace falta ejecutarlo a mano.
#
#   sudo bash instalar.sh <IP_PUBLICA> [DOMINIO]
#
# Espera junto a él: gamelab.jar, gamelab.sql y la carpeta config/.
# Sin DOMINIO usa <ip-con-guiones>.sslip.io, que apunta solo a tu IP y no pide cuenta.
# Para volver a cargar la base desde gamelab.sql (borra lo que haya en el servidor): REIMPORTAR=1
set -euo pipefail

IP="${1:?Falta la IP pública}"
DOMINIO="${2:-${IP//./-}.sslip.io}"
AQUI="$(cd "$(dirname "$0")" && pwd)"
APP=/opt/gamelab
ENV_FILE=/etc/gamelab.env

paso() { echo; echo "==> $*"; }
[ "$(id -u)" -eq 0 ] || { echo "Ejecuta con sudo"; exit 1; }
for f in gamelab.jar gamelab.sql config; do [ -e "$AQUI/$f" ] || { echo "Falta $AQUI/$f"; exit 1; }; done
export DEBIAN_FRONTEND=noninteractive

# ---------------------------------------------------------------- memoria
RAM_MB=$(awk '/MemTotal/{print int($2/1024)}' /proc/meminfo)
if [ "$RAM_MB" -lt 3000 ] && ! swapon --show | grep -q .; then
  paso "Poca RAM (${RAM_MB} MB): creo 2 GB de swap"
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

# ---------------------------------------------------------------- paquetes
paso "Instalando Java 17, nginx y certbot"
apt-get update -q
apt-get install -y -q openjdk-17-jre-headless nginx certbot python3-certbot-nginx curl gnupg iptables-persistent

if ! command -v mysqld >/dev/null; then
  if apt-cache policy mysql-server | grep -q 'Candidate: 8\.4'; then
    paso "Instalando MySQL 8.4 (repositorio de Ubuntu)"
    apt-get install -y -q mysql-server
  else
    paso "Instalando MySQL 8.4 LTS (repositorio oficial de MySQL)"
    . /etc/os-release
    if curl -fsSL https://repo.mysql.com/RPM-GPG-KEY-mysql-2023 | gpg --dearmor -o /usr/share/keyrings/mysql.gpg \
       && echo "deb [signed-by=/usr/share/keyrings/mysql.gpg] http://repo.mysql.com/apt/ubuntu $VERSION_CODENAME mysql-8.4-lts" \
            > /etc/apt/sources.list.d/mysql.list \
       && apt-get update -q && apt-get install -y -q mysql-server; then
      :
    else
      echo "   El repositorio oficial no tiene MySQL 8.4 para este equipo; uso el MySQL de Ubuntu."
      rm -f /etc/apt/sources.list.d/mysql.list; apt-get update -q
      apt-get install -y -q mysql-server
    fi
  fi
fi
systemctl enable --now mysql
mysql --version

# ---------------------------------------------------------------- base de datos
paso "Preparando la base gamelab"
if [ -f "$ENV_FILE" ]; then
  DB_PASS=$(grep '^DB_PASSWORD=' "$ENV_FILE" | cut -d= -f2-)
else
  DB_PASS=$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 24)
fi
mysql <<SQL
CREATE DATABASE IF NOT EXISTS gamelab CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'gamelab'@'localhost' IDENTIFIED BY '${DB_PASS}';
ALTER USER 'gamelab'@'localhost' IDENTIFIED BY '${DB_PASS}';
GRANT ALL PRIVILEGES ON gamelab.* TO 'gamelab'@'localhost';
FLUSH PRIVILEGES;
SQL
TABLAS=$(mysql -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='gamelab'")
if [ "$TABLAS" -eq 0 ] || [ "${REIMPORTAR:-0}" = 1 ]; then
  if [ "$TABLAS" -gt 0 ]; then
    mysqldump --single-transaction --no-tablespaces gamelab > "/root/gamelab-antes-$(date +%Y%m%d-%H%M%S).sql"
    echo "   Copia de la base anterior guardada en /root"
  fi
  mysql gamelab < "$AQUI/gamelab.sql"
  echo "   Base importada"
else
  echo "   La base ya tiene datos; no la toco (usa REIMPORTAR=1 para reemplazarla)"
fi
mysql -N -e "SELECT CONCAT('   Laptops: ', COUNT(*)) FROM gamelab.laptops"

# ---------------------------------------------------------------- aplicación
paso "Copiando la aplicación a $APP"
id gamelab >/dev/null 2>&1 || useradd --system --home "$APP" --shell /usr/sbin/nologin gamelab
mkdir -p "$APP/config"
install -m 644 "$AQUI/gamelab.jar" "$APP/gamelab.jar"
cp "$AQUI"/config/*.properties "$APP/config/"
# El QR local debe abrir la dirección pública, no la IP interna del servidor
if grep -q '^qr.urlPublica=' "$APP/config/pagos.properties" 2>/dev/null; then
  sed -i "s|^qr.urlPublica=.*|qr.urlPublica=https://${DOMINIO}|" "$APP/config/pagos.properties"
fi
chown -R gamelab:gamelab "$APP"
chmod 700 "$APP/config"; chmod 600 "$APP"/config/*

umask 077
cat > "$ENV_FILE" <<EOF
DB_URL=jdbc:mysql://localhost:3306/gamelab?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=utf8
DB_USER=gamelab
DB_PASSWORD=${DB_PASS}
# Producción: modo prueba APAGADO (sin pagos simulados, sin DNI simulado, sin cuentas demo).
# Solo para una demo en el servidor: GAMELAB_MODO_PRUEBA=true
GAMELAB_MODO_PRUEBA=false
EOF
umask 022

if [ "$RAM_MB" -lt 3000 ]; then XMX=384m; else XMX=1g; fi
cat > /etc/systemd/system/gamelab.service <<EOF
[Unit]
Description=GameLab (comparador de laptops)
After=network.target mysql.service
Requires=mysql.service

[Service]
User=gamelab
WorkingDirectory=$APP
EnvironmentFile=$ENV_FILE
ExecStart=/usr/bin/java -Xmx$XMX -Dfile.encoding=UTF-8 -jar $APP/gamelab.jar 8080
Restart=always
RestartSec=5
NoNewPrivileges=yes
PrivateTmp=yes
ProtectSystem=full
ProtectHome=yes

[Install]
WantedBy=multi-user.target
EOF
systemctl daemon-reload
systemctl enable gamelab
systemctl restart gamelab

# ---------------------------------------------------------------- cortafuegos del servidor
paso "Abriendo los puertos 80 y 443 en el cortafuegos del servidor"
for PUERTO in 80 443; do
  if ! iptables -C INPUT -p tcp --dport $PUERTO -m state --state NEW -j ACCEPT 2>/dev/null; then
    N=$(iptables -L INPUT --line-numbers | awk '/REJECT/{print $1; exit}')
    if [ -n "$N" ]; then iptables -I INPUT "$N" -p tcp --dport $PUERTO -m state --state NEW -j ACCEPT
    else iptables -A INPUT -p tcp --dport $PUERTO -m state --state NEW -j ACCEPT; fi
  fi
done
netfilter-persistent save >/dev/null
if command -v ufw >/dev/null && ufw status | grep -q active; then ufw allow 80/tcp; ufw allow 443/tcp; fi

# ---------------------------------------------------------------- nginx
paso "Configurando nginx para $DOMINIO"
cat > /etc/nginx/sites-available/gamelab <<EOF
# Login y registro: como mucho 10 por minuto por IP (ráfaga de 10). La app además limita por IP y por cuenta.
limit_req_zone \$binary_remote_addr zone=gamelab_auth:10m rate=10r/m;

server {
    listen 80;
    listen [::]:80;
    server_name $DOMINIO;
    client_max_body_size 10m;
    server_tokens off;

    # Cabeceras de seguridad (HSTS solo cuenta por HTTPS; certbot redirige HTTP a HTTPS).
    add_header Strict-Transport-Security "max-age=31536000" always;
    add_header X-Frame-Options "DENY" always;
    add_header X-Content-Type-Options "nosniff" always;
    add_header Referrer-Policy "strict-origin-when-cross-origin" always;

    location ~ ^/api/(login|register) {
        limit_req zone=gamelab_auth burst=10 nodelay;
        limit_req_status 429;
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
    }

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host \$host;
        proxy_set_header X-Real-IP \$remote_addr;
        proxy_set_header X-Forwarded-For \$proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto \$scheme;
        proxy_read_timeout 60s;
    }
}
EOF
ln -sf /etc/nginx/sites-available/gamelab /etc/nginx/sites-enabled/gamelab
rm -f /etc/nginx/sites-enabled/default
nginx -t
systemctl reload nginx

paso "Esperando a que GameLab arranque"
for i in $(seq 1 60); do
  curl -fs -o /dev/null http://127.0.0.1:8080/ && break
  sleep 2
done
if ! curl -fs -o /dev/null http://127.0.0.1:8080/; then
  echo "GameLab no respondió. Últimas líneas del registro:"
  journalctl -u gamelab -n 40 --no-pager
  exit 1
fi
echo "   GameLab responde en el puerto 8080"

# ---------------------------------------------------------------- HTTPS
paso "Pidiendo el certificado HTTPS gratuito (Let's Encrypt)"
# Con CORREO_CERT=tu@correo Let's Encrypt avisa antes de que el certificado venza.
if [ -n "${CORREO_CERT:-}" ]; then CORREO_OPC=(-m "$CORREO_CERT"); else CORREO_OPC=(--register-unsafely-without-email); fi
if certbot --nginx -d "$DOMINIO" --non-interactive --agree-tos "${CORREO_OPC[@]}" --redirect; then
  URL="https://$DOMINIO"
else
  echo
  echo "   No se pudo obtener el certificado. Lo más común: los puertos 80/443 no están"
  echo "   abiertos en la Security List de Oracle. Ábrelos y vuelve a ejecutar subir.sh."
  if [ "${PERMITIR_HTTP:-0}" != 1 ]; then
    # Sin HTTPS las contraseñas y la cookie de sesión viajarían sin cifrar: no se publica.
    echo "   GameLab NO queda publicado sin HTTPS. Se detiene nginx (PERMITIR_HTTP=1 para forzarlo)."
    systemctl stop nginx
    exit 1
  fi
  URL="http://$DOMINIO"
fi

# El paquete subido (tokens y copia de la base con datos de clientes) ya está instalado: se borra.
shred -u "$AQUI/gamelab.sql" 2>/dev/null || rm -f "$AQUI/gamelab.sql"
find "$AQUI/config" -type f -exec shred -u {} \; 2>/dev/null || rm -rf "$AQUI/config"

echo
echo "====================================================="
echo "  GameLab publicado en: $URL"
echo "  Registro:  sudo journalctl -u gamelab -f"
echo "  Reiniciar: sudo systemctl restart gamelab"
echo "====================================================="
