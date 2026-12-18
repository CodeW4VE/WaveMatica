#!/usr/bin/env bash
# Guion "actualizar" (1.3): botón de carpeta en el menú de Litematica + actualizador contra un JSON local.
# Uso: ./correr-actualizar.sh <jar-wavematica-1.3+> [jar-viejo-para-el-.disabled]
# Necesita el server del banco corriendo en 127.0.0.1:25599 (como todo.sh).
set -eu
B=$(cd "$(dirname "$0")" && pwd)
jar=$(realpath "$1"); viejo=${2:-$jar}
web=$B/resultados/web; port=25601
rm -rf "$web" "$B/clientes/upd"; mkdir -p "$web" "$B/clientes/upd/mods"
cp "$jar" "$web/wavematica-9.9.9-1.21.jar"
sha=$(sha256sum "$jar" | cut -d' ' -f1)
cat > "$web/wavematica-latest.json" <<JSON
{"1.21": {"version": "9.9.9", "url": "http://127.0.0.1:$port/wavematica-9.9.9-1.21.jar", "sha256": "$sha",
          "minimum": "1.0.0", "summary_en": "Banco: versión falsa", "summary_es": "Banco: versión falsa"}}
JSON
# Lo que dejaron "actualizaciones" anteriores: uno nuestro (se barre) y un Syncmatica normal (no se toca).
cp "$viejo" "$B/clientes/upd/mods/wavematica-1.2.0+1.21.jar.disabled"
cp "$B/jars/syncmatica-fabric-1.21-0.3.14-sakura.5.jar" "$B/clientes/upd/mods/syncmatica-sakura.jar.disabled"
(cd "$web" && exec python3 -m http.server $port --bind 127.0.0.1 > "$B/resultados/web.log" 2>&1) &
web_pid=$!
trap 'kill $web_pid 2>/dev/null' EXIT
sleep 1
BANCO_UPDATE_URL=http://127.0.0.1:$port/wavematica-latest.json "$B/correr.sh" actualizar upd "$jar" Upd
echo "--- mods/ al final:"; ls "$B/clientes/upd/mods"
