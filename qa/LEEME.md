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
