#!/usr/bin/env bash
# WaveMatica 1.4: "No volver a mostrar" en el aviso de actualización, contra un JSON local con una 9.9.9 falsa.
# Fase 1 lo pulsa, fase 2 reinicia el cliente (no avisa), fase 3 con minimum 9.9.9 (avisa igual, sin enlace).
set -u
B=$(cd "$(dirname "$0")" && pwd)
W=$B/../build/libs/wavematica-1.4.0+1.21.jar
web=$B/resultados/web-silenciar; port=25602
kill $(pgrep -f "jars/fabric-server[.]jar") 2>/dev/null; sleep 2
rm -rf $B/server/world $B/server/syncmatics $B/server/config $B/clientes/silenciar "$web" $B/resultados/silenciar*
mkdir -p "$web" $B/server/syncmatics
mkdir -p $B/server/mods && rm -f $B/server/mods/*.jar && cp $W $B/jars/servux* $B/jars/fabric-api* $B/server/mods/
cd $B/server && (~/.local/opt/jdk-21/bin/java -Xmx2G -jar ../jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -q "Done (" $B/server/server.out && break; sleep 2; done
cp $W "$web/wavematica-9.9.9-1.21.jar"; sha=$(sha256sum $W | cut -d' ' -f1)
json() { echo "{\"1.21\": {\"version\": \"9.9.9\", \"url\": \"http://127.0.0.1:$port/wavematica-9.9.9-1.21.jar\", \"sha256\": \"$sha\", \"minimum\": \"$1\"}}" > "$web/wavematica-latest.json"; }
(cd "$web" && exec python3 -m http.server $port --bind 127.0.0.1 > "$web.log" 2>&1) &
web_pid=$!; trap 'kill $web_pid 2>/dev/null; kill $(pgrep -f "jars/fabric-server[.]jar") 2>/dev/null' EXIT
sleep 1
export BANCO_UPDATE_URL=http://127.0.0.1:$port/wavematica-latest.json
json 1.0.0; BANCO_FASE=1 $B/correr.sh silenciar silenciar $W Nuevo; cp $B/resultados/silenciar.txt $B/resultados/silenciar-1.txt
BANCO_FASE=2 $B/correr.sh silenciar silenciar $W Nuevo; cp $B/resultados/silenciar.txt $B/resultados/silenciar-2.txt
json 9.9.9; BANCO_FASE=3 $B/correr.sh silenciar silenciar $W Nuevo; cp $B/resultados/silenciar.txt $B/resultados/silenciar-3.txt
echo "=== resumen"; grep -h "^FAIL\|^salida" $B/resultados/silenciar-*.txt; grep -c "^OK" $B/resultados/silenciar-*.txt
