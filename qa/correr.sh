#!/usr/bin/env bash
# correr.sh <guion> <carpeta-cliente> <jar-variante> <usuario>
set -eu
B=$(cd "$(dirname "$0")" && pwd)
guion=$1; dir=$B/clientes/$2; jar=$3; user=$4
mkdir -p "$dir/mods" "$dir/schematics"
rm -f "$dir"/mods/*.jar; IFS=: read -ra jars <<< "$jar"; cp "${jars[@]}" "$dir/mods/"  # varios jars separados por ":"
[ -f "$dir/options.txt" ] || cp "$B/options.txt" "$dir/"
export JAVA_HOME=$HOME/.local/opt/jdk-21 PATH="$B/x/usr/bin:$HOME/.local/opt/jdk-21/bin:$PATH"
export WAYLAND_DISPLAY= XDG_SESSION_TYPE=x11 ALSOFT_DRIVERS=null LIBGL_ALWAYS_SOFTWARE=1 __GLX_VENDOR_LIBRARY_NAME=mesa
unset DBUS_SESSION_BUS_ADDRESS
export BANCO_GUION=$guion BANCO_OUT=$B/resultados/$guion.txt BANCO_SCHEMS=$B/schems
mkdir -p "$B/resultados"; rm -f "$BANCO_OUT"
cd "$dir"
timeout 900 xvfb-run -a -n "${BANCO_PANTALLA:-99}" -s '-screen 0 854x480x24 -nolisten tcp' \
  java -Duser.home="$dir" @"$B/driver/launch.args" --username "$user" --quickPlayMultiplayer 127.0.0.1:${BANCO_PUERTO:-25599} > "$B/resultados/$guion.log" 2>&1 || echo "salida $?" >> "$BANCO_OUT"
cat "$BANCO_OUT"
