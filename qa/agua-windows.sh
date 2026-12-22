#!/usr/bin/env bash
# El guion `agua` (cubo de agua con Easy Place, botones del menú, pestañas) en Windows con Git Bash, sin Xvfb.
# Antes: el jar en driver/libs/ y gradle -p driver bancoLaunch (launch.args con rutas de Windows).
# EXTRA=jar1:jar2 suma mods al cliente (p. ej. jars/extra/litemoretica-*.jar y sus dependencias).
set -u
B=$(cd "$(dirname "$0")" && pwd -W)
J="${JAVA_HOME:?falta JAVA_HOME con un JDK 21}/bin/java"
W=$(ls "$B"/../build/libs/wavematica-*+1.21.jar | sort -V | tail -1)
echo "jar: $W"
rm -rf "$B"/server/{world,syncmatics,config,mods} "$B/clientes/agua" "$B"/resultados/agua*; mkdir -p "$B/resultados" "$B/server/mods"
# lo que deja una 1.3: los dos interruptores en materials.json (tiene que pasar a wavematica.json)
mkdir -p "$B/clientes/agua/config/wavematica" "$B/clientes/agua/mods" "$B/clientes/agua/schematics"
echo '{"containers":false,"entities":true}' > "$B/clientes/agua/config/wavematica/materials.json"
cp "$W" "$B"/jars/servux* "$B"/jars/fabric-api* "$B/server/mods/"
coproc SRV { cd "$B/server" && exec "$J" -Xmx2G -jar ../jars/fabric-server.jar nogui > server.out 2>&1; }
for _ in $(seq 1 120); do grep -q "Done (" "$B/server/server.out" 2>/dev/null && break; sleep 1; done
grep -q "Done (" "$B/server/server.out" || { echo "el server no arrancó"; tail -20 "$B/server/server.out"; exit 1; }

dir=$B/clientes/agua
cp "$W" "$dir/mods/"; [ -n "${EXTRA:-}" ] && { IFS=: read -ra ex <<< "$EXTRA"; cp "${ex[@]}" "$dir/mods/"; }
cp "$B/options.txt" "$dir/"
(cd "$dir" && BANCO_OCULTO=1 BANCO_GUION=agua BANCO_OUT=$B/resultados/agua.txt BANCO_SCHEMS=$B/schems \
  timeout 900 "$J" @"$B/driver/launch.args" --username Nuevo --quickPlayMultiplayer 127.0.0.1:25599 > "$B/resultados/agua.log" 2>&1)
echo "salida $?" >> "$B/resultados/agua.txt"
echo stop >&"${SRV[1]}"; wait "$SRV_PID"
mkdir -p "$B/resultados/fotos"; cp "$dir"/screenshots/*.png "$B/resultados/fotos/" 2>/dev/null
echo "=== resumen"; grep -h "^FAIL\|^salida" "$B/resultados/agua.txt"; grep -c "^OK" "$B/resultados/agua.txt"
