#!/usr/bin/env bash
# MankeList 1.1 / WaveMatica 1.5 contra la 1.4.3 (MankeList 1.0.2), en los dos sentidos, y el guion materiales
set -u
B=$(cd "$(dirname "$0")" && pwd)
N=$B/../build/libs/wavematica-1.5.0+1.21.jar; V=$B/../build/libs/wavematica-1.4.3+1.21.jar
export BANCO_PUERTO=${BANCO_PUERTO:-25596}
S=${TMPDIR:-/tmp}/wavematica-qa/cruces  # en RAM: el disco D tarda minutos en guardar un mundo
U=$(python3 -c "import hashlib,uuid;print(uuid.UUID(bytes=hashlib.md5(b'OfflinePlayer:Nuevo').digest(),version=3))")
levanta() {
  mkdir -p $(dirname $S); rm -rf $S; mkdir -p $S/mods; cp $B/server/eula.txt $S/; sed "s/^server-port=.*/server-port=$BANCO_PUERTO/" $B/server/server.properties > $S/server.properties; ln -s $B/server/libraries $B/server/versions $S/
  cp $1 $B/jars/servux* $B/jars/fabric-api* $S/mods/; echo "[{\"uuid\":\"$U\",\"name\":\"Nuevo\",\"level\":4,\"bypassesPlayerLimit\":false}]" > $S/ops.json
  cd $S; nice ~/.local/opt/jdk-21/bin/java -Xmx2G -jar $B/jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null &
  J=$!; cd $B
  for i in $(seq 1 90); do grep -q "Done (" $S/server.out && break; sleep 1; done
}
baja() { kill $J; wait $J 2>/dev/null; }
una() { rm -rf $B/clientes/$1; BANCO_FASE=1 nice $B/correr.sh $2 $1 $3 Nuevo > /dev/null; cp $B/resultados/$2.txt $B/resultados/cruce-$1.txt; }
levanta $N; una materiales materiales $N; baja
levanta $N; una viejo-en-nuevo hud $V; baja
levanta $V; una nuevo-en-viejo hud $N; baja
echo "=== resumen"; grep -c "^OK" $B/resultados/cruce-*.txt; grep "^FAIL\|^salida" $B/resultados/cruce-*.txt; echo FIN
