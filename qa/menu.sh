#!/usr/bin/env bash
# WaveMatica 1.5.0 / MankeList 1.1: menu, partes, materia prima, avance de obra y stock por lista, con los schems del bolt (~/BoltMinas/entrega/schems)
set -u
B=$(cd "$(dirname "$0")" && pwd)
W=$B/../build/libs/wavematica-1.5.1+1.21.jar
export BANCO_PUERTO=${BANCO_PUERTO:-25598}
S=${TMPDIR:-/tmp}/wavematica-qa/menu  # en RAM: el disco D tarda minutos en guardar un mundo
rm -rf $S $B/clientes/menu; mkdir -p $S/mods $S/config; cp $B/server/eula.txt $S/; sed "s/^server-port=.*/server-port=$BANCO_PUERTO/" $B/server/server.properties > $S/server.properties; ln -s $B/server/libraries $B/server/versions $S/
cp $W $B/jars/servux* $B/jars/fabric-api* $S/mods/; cp ~/BoltMinas/entrega/schems/*.litematic $B/schems/
echo '{"stockScanSeconds":10,"buildScanSeconds":10}' > $S/config/mankelist-server.json
U=$(python3 -c "import hashlib,uuid;print(uuid.UUID(bytes=hashlib.md5(b'OfflinePlayer:Nuevo').digest(),version=3))"); echo "[{\"uuid\":\"$U\",\"name\":\"Nuevo\",\"level\":4,\"bypassesPlayerLimit\":false}]" > $S/ops.json
cd $S && (nice ~/.local/opt/jdk-21/bin/java -Xmx2G -jar $B/jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null & echo $! > pid)
for i in $(seq 1 60); do grep -q "Done (" $S/server.out && break; sleep 1; done
nice $B/correr.sh menu menu $W Nuevo
kill $(cat $S/pid)
echo "=== resumen"; grep -c "^OK" $B/resultados/menu.txt; grep "^FAIL\|^salida" $B/resultados/menu.txt; grep -E "WARN|ERROR|Can't keep up|following the build" $S/server.out | cut -c1-220 | tail -15
