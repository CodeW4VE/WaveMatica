#!/usr/bin/env bash
# WaveMatica 1.4: cubo de agua con Easy Place (los 4 modos), botones del menú de Litematica y pestañas All / WaveMatica.
# Necesita schems/agua.litematic (python3 hacer_agua.py). Mundo nuevo cada vez.
set -u
B=$(cd "$(dirname "$0")" && pwd)
W=$B/../build/libs/wavematica-1.4.3+1.21.jar
kill $(pgrep -f "jars/fabric-server[.]jar") 2>/dev/null; sleep 2
rm -rf $B/server/world $B/server/syncmatics $B/server/config $B/clientes/agua $B/resultados/agua*
mkdir -p $B/server/syncmatics $B/clientes/agua/config/wavematica
# lo que deja una 1.3: los dos interruptores en materials.json (tiene que pasar a wavematica.json)
echo '{"containers":false,"entities":true}' > $B/clientes/agua/config/wavematica/materials.json
mkdir -p $B/server/mods && rm -f $B/server/mods/*.jar && cp $W $B/jars/servux* $B/jars/fabric-api* $B/server/mods/
cd $B/server && (~/.local/opt/jdk-21/bin/java -Xmx2G -jar ../jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -q "Done (" $B/server/server.out && break; sleep 2; done
$B/correr.sh agua agua "$W${EXTRA:+:$EXTRA}" Nuevo  # EXTRA=jar1:jar2 suma mods del cliente (TweakerMore, MasaGadget...)
kill $(pgrep -f "jars/fabric-server[.]jar") 2>/dev/null
echo "=== resumen"; grep -h "^FAIL\|^salida" $B/resultados/agua.txt; grep -c "^OK" $B/resultados/agua.txt
