#!/usr/bin/env bash
# ShapeBoard 1.7.5 (menu de cofre) y MankeList 1.1 entre dos jugadores, el segundo sin mod y sin op
set -u
B=$(cd "$(dirname "$0")" && pwd)
W=$B/../build/libs/wavematica-1.5.0+1.21.jar
export BANCO_PUERTO=${BANCO_PUERTO:-25597}
S=${TMPDIR:-/tmp}/wavematica-qa/shapes  # en RAM: el disco D tarda minutos en guardar un mundo
rm -rf $S $B/clientes/shapes $B/clientes/sinmod; mkdir -p $S/mods $S/config; cp $B/server/eula.txt $S/; sed "s/^server-port=.*/server-port=$BANCO_PUERTO/" $B/server/server.properties > $S/server.properties; ln -s $B/server/libraries $B/server/versions $S/
cp $W $B/jars/servux* $B/jars/fabric-api* /mnt/games/MineWave/W4VE/ShapeBoard/build/libs/shapeboard-1.7.5+1.21.jar $S/mods/; cp ~/BoltMinas/entrega/schems/*.litematic $B/schems/
echo '{"stockScanSeconds":10,"buildScanSeconds":10}' > $S/config/mankelist-server.json
U=$(python3 -c "import hashlib,uuid;print(uuid.UUID(bytes=hashlib.md5(b'OfflinePlayer:Nuevo').digest(),version=3))"); echo "[{\"uuid\":\"$U\",\"name\":\"Nuevo\",\"level\":4,\"bypassesPlayerLimit\":false}]" > $S/ops.json
cd $S && (nice ~/.local/opt/jdk-21/bin/java -Xmx2G -jar $B/jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null & echo $! > pid)
for i in $(seq 1 60); do grep -q "Done (" $S/server.out && break; sleep 1; done
nice $B/correr.sh shapes shapes $W Nuevo
BANCO_MATERIAL=$(python3 -c "import json;d=json.load(open('$S/config/mankelist/state.json'));print(max((b for l in d['lists'].values() for b in l['blocks']),key=lambda b:b['count'])['id'].replace('minecraft:',''))") nice $B/correr.sh sinmod sinmod $B/jars/syncmatica-fabric-1.21-0.3.14-sakura.5.jar Viejo
kill $(cat $S/pid)
echo "=== resumen"; grep -c "^OK" $B/resultados/shapes.txt $B/resultados/sinmod.txt; grep "^FAIL\|^salida" $B/resultados/shapes.txt $B/resultados/sinmod.txt; grep -E "WARN|ERROR|Can't keep up|following the build" $S/server.out | cut -c1-220 | tail -15
