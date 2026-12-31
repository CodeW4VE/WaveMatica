#!/usr/bin/env bash
# WaveMatica 1.5.1: la schematic seleccionada sigue seleccionada al reconectar, y Render Layers trae las pestañas All / WaveMatica (GUI scale 1 a 4).
# Mundo en RAM y puerto propio. Con RETARDO ms de latencia (sin ella la selección no falla ni en la 1.5.0). Fase 2 = cliente reiniciado.
# EXTRA=jar1:jar2 suma mods del cliente. JAR=otro.jar prueba otra versión (con la 1.5.0 tiene que fallar).
set -u
B=$(cd "$(dirname "$0")" && pwd)
W=${JAR:-$(ls $B/../build/libs/wavematica-1.5.1+1.21.jar)}
export BANCO_PUERTO=${BANCO_PUERTO:-25597} BANCO_PANTALLA=${BANCO_PANTALLA:-107}
S=${TMPDIR:-/tmp}/wavematica-qa/seleccion
rm -rf $S $B/clientes/seleccion; mkdir -p $S/mods; cp $B/server/eula.txt $S/
sed "s/^server-port=.*/server-port=$((BANCO_PUERTO + 100))/" $B/server/server.properties > $S/server.properties; ln -s $B/server/libraries $B/server/versions $S/
cp $W $B/jars/servux* $B/jars/fabric-api* $S/mods/; mkdir -p $B/clientes/seleccion/schematics
U=$(python3 -c "import hashlib,uuid;print(uuid.UUID(bytes=hashlib.md5(b'OfflinePlayer:Nuevo').digest(),version=3))"); echo "[{\"uuid\":\"$U\",\"name\":\"Nuevo\",\"level\":4,\"bypassesPlayerLimit\":false}]" > $S/ops.json
cd $S && (nice ~/.local/opt/jdk-21/bin/java -Xmx2G -jar $B/jars/fabric-server.jar nogui > server.out 2>&1 < /dev/null & echo $! > pid)
for i in $(seq 1 60); do grep -q "Done (" $S/server.out && break; sleep 1; done
python3 $B/retardo.py $BANCO_PUERTO $((BANCO_PUERTO + 100)) ${RETARDO:-100} & P=$!
for f in 1 2; do BANCO_FASE=$f nice $B/correr.sh seleccion seleccion "$W${EXTRA:+:$EXTRA}" Nuevo; cp $B/resultados/seleccion.txt $B/resultados/seleccion-$f.txt; done
kill $P
kill $(cat $S/pid)
echo "=== resumen"; grep -c "^OK" $B/resultados/seleccion-*.txt; grep "^FAIL\|^salida" $B/resultados/seleccion-*.txt
