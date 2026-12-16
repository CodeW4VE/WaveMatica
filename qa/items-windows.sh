#!/usr/bin/env bash
# Guiones de la sección Items del verificador y de los extras de la material list, en Windows con Git Bash (sin Xvfb: el driver esconde la ventana).
# Antes: bajar_jars.py, hacer_items.py, hacer_extras.py, el jar en driver/libs/ y `../gradlew -p driver bancoLaunch`.
# items (server con Servux), itemslocal (un jugador, copia de ese mundo) e itemssinservux (server sin Servux).
set -u
B=$(cd "$(dirname "$0")" && pwd -W)
J="${JAVA_HOME:?falta JAVA_HOME con un JDK 21}/bin/java"
W=$(ls "$B"/../build/libs/wavematica-*+1.21.jar | tail -1)
rm -rf "$B"/server/{world,syncmatics,config,mods} "$B"/clientes/items "$B/resultados"; mkdir -p "$B/resultados"

server() { # server <jars extra...>
  rm -rf "$B/server/mods"; mkdir -p "$B/server/mods"; cp "$W" "$B"/jars/fabric-api* "$@" "$B/server/mods/"
  coproc SRV { cd "$B/server" && exec "$J" -Xmx2G -jar ../jars/fabric-server.jar nogui > server.out 2>&1; }
  for _ in $(seq 1 120); do grep -q "Done (" "$B/server/server.out" 2>/dev/null && return; sleep 1; done
  echo "el server no arrancó"; tail -20 "$B/server/server.out"; exit 1
}
parar() { echo stop >&"${SRV[1]}"; wait "$SRV_PID"; }
cliente() { # cliente <guion> <argumentos de quickPlay...>
  local dir=$B/clientes/items guion=$1; shift
  mkdir -p "$dir/mods" "$dir/schematics"; rm -f "$dir"/mods/*.jar; cp "$W" "$dir/mods/"
  [ -f "$dir/options.txt" ] || cp "$B/options.txt" "$dir/"
  (cd "$dir" && BANCO_OCULTO=1 BANCO_GUION=$guion BANCO_OUT=$B/resultados/$guion.txt BANCO_SCHEMS=$B/schems \
    timeout 600 "$J" @"$B/driver/launch.args" --username Nuevo "$@" > "$B/resultados/$guion.log" 2>&1)
  echo "salida $?" >> "$B/resultados/$guion.txt"; echo "== $guion"; cat "$B/resultados/$guion.txt"
}

for g in ${*:-items extras}; do  # items, extras o los dos
  rm -rf "$B/server/world" "$B/clientes/items"
  server "$B"/jars/servux*
  cliente $g --quickPlayMultiplayer 127.0.0.1:25599
  parar
  mkdir -p "$B/clientes/items/saves"; cp -r "$B/server/world" "$B/clientes/items/saves/mundo"
  cliente ${g}local --quickPlaySingleplayer mundo
  server
  cliente ${g}sinservux --quickPlayMultiplayer 127.0.0.1:25599
  parar
  mkdir -p "$B/resultados/fotos"; cp "$B"/clientes/items/screenshots/*.png "$B/resultados/fotos/" 2>/dev/null
done
echo "=== resumen"; grep -h "^FAIL" "$B"/resultados/*.txt; grep -c "^OK" "$B"/resultados/*.txt
