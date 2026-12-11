#!/usr/bin/env bash
set -u
B=$(cd "$(dirname "$0")" && pwd); W=$HOME/Proyectos/wavematica/build/libs/wavematica-0.1.0+1.21.jar; S=$B/jars/syncmatica-fabric-1.21-0.3.14-sakura.5.jar
pkill -f "[f]abric-server.jar nogui" ; sleep 3
rm -rf $B/server/world $B/server/syncmatics $B/clientes $B/resultados
mkdir -p $B/clientes/viejo/schematics $B/clientes/nuevo2/schematics
cp $B/schems/bedbot.litematic $B/clientes/viejo/schematics/
cp $B/schems/bedbot.litematic "$B/clientes/nuevo2/schematics/mi copia.litematic"
mkdir -p $B/server/mods && cp $B/jars/{syncmatica*,servux*,fabric-api*} $B/server/mods/ 2>/dev/null; cd $B/server && (~/.local/opt/jdk-21/bin/java -Xmx2G -jar ../jars/fabric-server.jar nogui > server.out 2>&1 &)
for i in $(seq 1 90); do grep -q "Done (" $B/server/server.out && break; sleep 2; done
$B/correr.sh viejo1 viejo $S Viejo
$B/correr.sh nuevo1 nuevo $W Nuevo
$B/correr.sh nuevo2 nuevo2 $W Nuevo
$B/correr.sh viejo2 viejo $S Viejo
echo "=== resumen"; grep -h "^FAIL\|^salida" $B/resultados/*.txt; grep -c "^OK" $B/resultados/*.txt
