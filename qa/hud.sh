#!/usr/bin/env bash
# WaveMatica 1.4.3: materialListHud (pestaña WaveMatica) = la tecla J de MankeList. Fase 1 lo usa, fase 2 reinicia el cliente.
set -u
B=$(cd "$(dirname "$0")" && pwd)
W=$B/../build/libs/wavematica-1.4.3+1.21.jar
kill $(pgrep -f "jars/fabric-server[.]jar") 2>/dev/null; sleep 2
rm -rf $B/server/world $B/server/syncmatics $B/server/config $B/clientes/hud $B/resultados/hud*
mkdir -p $B/server/syncmatics $B/server/mods && rm -f $B/server/mods/*.jar && cp $W $B/jars/servux* $B/jars/fabric-api* $B/server/mods/
cd $B/server && (~/.local/opt/jdk-21/bin/java -Xmx2G -jar ../jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -q "Done (" $B/server/server.out && break; sleep 2; done
for f in 1 2; do BANCO_FASE=$f $B/correr.sh hud hud $W Nuevo; cp $B/resultados/hud.txt $B/resultados/hud-$f.txt; done
kill $(pgrep -f "jars/fabric-server[.]jar") 2>/dev/null
echo "=== resumen"; grep -h "^FAIL\|^salida" $B/resultados/hud-*.txt; grep -c "^OK" $B/resultados/hud-*.txt
