#!/usr/bin/env bash
# WaveMatica 1.0 también en el SERVER (en vez del Syncmatica original): los guiones de siempre + materiales.
# Uso: ./todo-1.0.sh            (para el server antes con: kill $(pgrep -f "jars/fabric-server[.]jar"))
set -u
B=$(cd "$(dirname "$0")" && pwd)
W=$HOME/Proyectos/wavematica/build/libs/wavematica-1.0.0+1.21.jar; S=$B/jars/syncmatica-fabric-1.21-0.3.14-sakura.5.jar
rm -rf $B/server/world $B/server/syncmatics $B/server/config $B/clientes $B/resultados
mkdir -p $B/clientes/viejo/schematics $B/clientes/nuevo2/schematics $B/server/syncmatics
cp $B/schems/bedbot.litematic $B/clientes/viejo/schematics/
cp $B/schems/bedbot.litematic "$B/clientes/nuevo2/schematics/mi copia.litematic"
mkdir -p $B/server/mods && rm -f $B/server/mods/*.jar && cp $W $B/jars/servux* $B/jars/fabric-api* $B/server/mods/
cd $B/server && (~/.local/opt/jdk-21/bin/java -Xmx2G -jar ../jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null &)
for i in $(seq 1 90); do grep -q "Done (" $B/server/server.out && break; sleep 2; done
$B/correr.sh viejo1 viejo $S Viejo
$B/correr.sh nuevo1 nuevo $W Nuevo
$B/correr.sh nuevo2 nuevo2 $W Nuevo
$B/correr.sh viejo2 viejo $S Viejo
$B/correr.sh materiales mono $W Mono
$B/correr.sh doble doble "$W:$HOME/Documentos/W4VE/MankeList/build/multiversion/mankelist-1.0.1+1.21.jar" Doble
echo "=== resumen"; grep -h "^FAIL\|^salida" $B/resultados/*.txt; grep -c "^OK" $B/resultados/*.txt
