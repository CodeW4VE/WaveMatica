# Banco de pruebas de WaveMatica

Server Fabric 1.21 local con el Syncmatica **original** (sakura.5) + servux, y clientes en Xvfb que se manejan solos
con el mod `driver/` (entra, comparte, carga, va al nether, reconecta, descarga) y escriben OK/FAIL.

1. `python3 bajar_jars.py` (jars del server, con sha512 de Modrinth). Copia `bedbot.litematic` y `19x19C_Sweeper.litematic` (o dos litematics cualquiera con esos nombres) a `schems/`.
2. Xvfb portátil en `x/usr/bin` (`dnf download xorg-x11-server-Xvfb xorg-x11-xauth` + `rpm2cpio | cpio -idm`).
3. En `driver/`: copia el jar de WaveMatica a `libs/` y corre `gradle bancoLaunch` (Java 21, Gradle 9.6.1).
4. Monta `server/` con `jars/fabric-server.jar` y los mods, y corre `./todo.sh`. Resultados en `resultados/*.txt`.

Guiones: `viejo1` (Syncmatica original comparte y prueba nether/reconexión: ahí falla, es el bug),
`nuevo1` (WaveMatica: carga sin copias, nether, reconexión, pantalla, abrir carpeta, Download, compartir),
`nuevo2` (WaveMatica con la schem ya en `schematics/` con otro nombre: no baja nada),
`viejo2` (el original carga lo que compartió WaveMatica). `foto` saca una captura de la pantalla.

Botón Materials (0.2.0), con MankeList en `server/mods/` y una litematic cualquiera como `schems/deco.litematic`
(y otra como `schems/otra.litematic`). `correr.sh` acepta varios jars separados por `:`:
`materiales` (jugador sin OP: el botón crea la lista, abre la checklist, ✔ y Claim llegan al server, reabrir no
duplica, `/ml open deco` por nombre), `sinmankelist` (solo WaveMatica en el cliente: contesta por chat) y `cerrado`
(con `anyoneCanOpenShared: false`: no crea lista nueva, la que existe se abre igual).

Sección Items del verificador (1.1): `hacer_items.py` (pide `pip install litemapy`) arma `schems/items.litematic`. Guiones
`items` (server con Servux), `itemslocal` (un jugador, con una copia de ese mundo) e `itemssinservux` (server sin Servux:
nada se da por vacío). En Windows los corre todos `./items-windows.sh`, sin Xvfb: el driver esconde la ventana.

Extras de la material list (1.2): `hacer_extras.py` arma `schems/extras.litematic` (cofres, carritos, armor stands, marcos,
una vaca que no tiene que salir). Guiones `extras`, `extraslocal` y `extrassinservux`, con el mismo `./items-windows.sh extras`.

WaveMatica 1.0 (MankeList adentro del jar): `./todo-1.0.sh` pone WaveMatica 1.0 también en el **server** (en vez del
Syncmatica original) y corre `viejo1`, `nuevo1`, `nuevo2`, `viejo2`, `materiales` (que también prueba el botón
"Material Lists" del menú de Litematica) y `doble` (un MankeList 1.0.1 suelto en `mods/` le gana al de adentro: el botón
tiene que quedar en gris y el de cada placement contestar por chat). Lo esperado: solo fallan las 4 de persistencia de
`viejo1`, que es el bug del Syncmatica original en el cliente. Necesita `schems/bedbot.litematic`,
`schems/19x19C_Sweeper.litematic` y `schems/deco.litematic`.

WaveMatica 1.4: `hacer_agua.py` (litemapy) arma `schems/agua.litematic`. `./agua.sh` levanta el server limpio y corre el guion
`agua`: cubo de agua con Easy Place en los 4 modos de `easyPlaceWaterBucketBehaviour` (clic derecho real: malilib y, si no
se lo come, la tecla de usar de vanilla), botones del menú de Litematica con GUI scale 1 y 2, pestañas All / WaveMatica de la
config y la migración de `materials.json`. `./correr-silenciar.sh`: "[Don't show again]" del aviso de actualización en 3 fases
(pulsarlo, reiniciar, versión por debajo de `minimum`). `./todo-1.4.sh` = la batería de siempre con el jar 1.4.
En Windows: `./agua-windows.sh` (JAVA_HOME con JDK 21, antes `gradle -p driver bancoLaunch`). `./hud.sh` (1.4.3): `materialListHud` en la pestaña WaveMatica contra la tecla J, en 2 fases. Desde 1.4.2 `agua` también
prueba render layers (motivo real, no "capa oculta") y el botón de la carpeta en la columna de WaveMatica con GUI scale 1 a 4.

1.5.0: `./menu.sh` (menu, partes, materia prima, avance de obra y stock por lista, con los 3 schems de ~/BoltMinas), `./shapes.sh`
(menú de ShapeBoard y un segundo jugador sin mod ni op) y `./cruces.sh` (1.5 contra 1.4.3 en los dos sentidos).

1.5.1: `./seleccion.sh` (la schematic seleccionada sigue así tras nether, reconexión y reinicio; pestañas en Render Layers; título de WaveMatica).
Va con 100 ms de latencia (`retardo.py`): sin ella el bug no sale ni en la 1.5.0. `EXTRA=` suma mods del cliente.
