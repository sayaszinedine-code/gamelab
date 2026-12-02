#!/usr/bin/env bash
# Arma el APK de GameLab solo con el SDK de Android (sin Gradle):
#   ./construir-apk.sh https://TU-DOMINIO [versionName] [versionCode]
# Ej.: ./construir-apk.sh https://129-146-10-20.sslip.io 1.0 1
# Una URL http:// (red local) solo sirve para probar: el APK permitirá tráfico sin cifrar.
#
# La primera vez crea la llave de firma en android/firma/ (NO se sube a git). Guárdala:
# sin ella no se puede publicar una actualización de la app con el mismo nombre de paquete.
set -euo pipefail

URL="${1:?Uso: construir-apk.sh <URL de la tienda> [versionName] [versionCode]}"
VERSION="${2:-1.0}"
CODIGO="${3:-1}"
[[ "$URL" =~ ^https?://[A-Za-z0-9.:-]+/?$ ]] || { echo "URL inválida: $URL (ej.: https://mi-dominio.com)"; exit 1; }
# Un dominio real lleva un punto (o es una IP): así no se arma un APK con el ejemplo «TU-DOMINIO».
HOST="${URL#*://}"; HOST="${HOST%%[:/]*}"
[[ "$HOST" == *.* ]] || { echo "«$HOST» no es un dominio: usa el de tu servidor (ej.: https://129-146-10-20.sslip.io)"; exit 1; }
URL="${URL%/}/"
CLEARTEXT=false; [[ "$URL" == http://* ]] && CLEARTEXT=true

SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
BT="$SDK/build-tools/$(ls "$SDK/build-tools" | sort -V | tail -1)"
PLAT="$SDK/platforms/android-34/android.jar"
[ -f "$PLAT" ] || { echo "Falta la plataforma android-34 en $SDK"; exit 1; }

AQUI="$(cd "$(dirname "$0")" && pwd)"
OBRA="$AQUI/build"
rm -rf "$OBRA"; mkdir -p "$OBRA"/{res,gen,classes,dex}
trap 'rm -rf "$OBRA/res" "$OBRA/gen" "$OBRA/classes" "$OBRA/dex"' EXIT

echo "==> Recursos (URL $URL)"
cp -r "$AQUI/app/res/." "$OBRA/res/"
sed -i "s|__URL__|$URL|" "$OBRA/res/values/valores.xml"
sed "s|__CLEARTEXT__|$CLEARTEXT|" "$AQUI/app/AndroidManifest.xml" > "$OBRA/AndroidManifest.xml"
"$BT/aapt2" compile --dir "$OBRA/res" -o "$OBRA/recursos.zip"
"$BT/aapt2" link -o "$OBRA/base.apk" -I "$PLAT" --manifest "$OBRA/AndroidManifest.xml" \
  --java "$OBRA/gen" --min-sdk-version 24 --target-sdk-version 34 \
  --version-name "$VERSION" --version-code "$CODIGO" "$OBRA/recursos.zip"

echo "==> Código"
# Rutas en arreglos: la carpeta del proyecto tiene espacios.
mapfile -d '' FUENTES < <(find "$AQUI/app/src" "$OBRA/gen" -name '*.java' -print0)
javac --release 8 -encoding UTF-8 -nowarn -classpath "$PLAT" -d "$OBRA/classes" "${FUENTES[@]}"
mapfile -d '' CLASES < <(find "$OBRA/classes" -name '*.class' -print0)
"$BT/d8" --release --min-api 24 --lib "$PLAT" --output "$OBRA/dex" "${CLASES[@]}"
cp "$OBRA/base.apk" "$OBRA/sin-firmar.apk"
(cd "$OBRA/dex" && zip -q -j "$OBRA/sin-firmar.apk" classes.dex)
"$BT/zipalign" -f -p 4 "$OBRA/sin-firmar.apk" "$OBRA/alineado.apk"

echo "==> Firma"
FIRMA="$AQUI/firma"
if [ ! -f "$FIRMA/gamelab.jks" ]; then
  mkdir -p "$FIRMA"; chmod 700 "$FIRMA"
  head -c 24 /dev/urandom | base64 | tr -d '/+=' > "$FIRMA/clave.txt"; chmod 600 "$FIRMA/clave.txt"
  keytool -genkeypair -keystore "$FIRMA/gamelab.jks" -storepass:file "$FIRMA/clave.txt" -keypass:file "$FIRMA/clave.txt" \
    -alias gamelab -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=GameLab, O=GameLab, C=PE" >/dev/null 2>&1
  chmod 600 "$FIRMA/gamelab.jks"
  echo "   Llave de firma nueva en $FIRMA (guárdala en un lugar seguro)"
fi
SALIDA="$AQUI/GameLab-$VERSION.apk"
"$BT/apksigner" sign --ks "$FIRMA/gamelab.jks" --ks-pass "file:$FIRMA/clave.txt" \
  --ks-key-alias gamelab --out "$SALIDA" "$OBRA/alineado.apk"
"$BT/apksigner" verify "$SALIDA"
rm -rf "$OBRA"
echo "==> Listo: $SALIDA ($(du -h "$SALIDA" | cut -f1))"
echo "   Instalar en un celular conectado por USB:  adb install -r \"$SALIDA\""
