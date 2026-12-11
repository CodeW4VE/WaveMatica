# WaveMatica

A client-side fork of [Syncmatica](https://github.com/sakura-ryoko/syncmatica) (the 1.21 port by sakura-ryoko,
originally by nnnik and samipourquoi, CC0) for Minecraft 1.21 / 1.21.1 on Fabric.

It speaks the same network protocol as Syncmatica `0.3.14-sakura.5`, so it **works on any server that runs regular
Syncmatica**, and players with regular Syncmatica keep seeing and loading the same shared placements.
Nothing changes on the server.

## What is different

- **No more copies in `schematics/sync/`.** When a shared placement is loaded, WaveMatica first looks in your
  `schematics/` folder (subfolders included) for a file with the same content and uses it as is. If you don't have it,
  the file goes to a hidden cache (`config/wavematica/cache/`) that does not show up in your schematic list.
- **Download button.** Saves a real copy of a shared schematic into `schematics/`, under the name it was shared with
  (with a ` (2)` suffix if a different file already has that name). It is greyed out when you already have that exact file.
- **Placements stay loaded.** A loaded shared placement is still there after changing dimension and after leaving and
  joining the same server again. With regular Syncmatica it disappears and has to be loaded again from the menu.
- **Open schematics folder** button on the shared placements screen.
- The always-disabled "Materials" button is gone, to make room for "Download".

## Requirements

- Minecraft 1.21 or 1.21.1, Fabric Loader 0.16+, Fabric API
- Litematica 0.19.59+ and MaLiLib 0.21.9+ (tested with Litematica 0.19.61 and MaLiLib 0.21.10)
- The server needs regular Syncmatica (tested against `syncmatica-fabric-1.21-0.3.14-sakura.5`)

WaveMatica **replaces** Syncmatica on the client: remove the Syncmatica jar from your `mods/` folder. It keeps the mod id
`syncmatica` (the network channel is `syncmatica:main`), so Fabric will refuse to start if both are installed.

## Building

```
JAVA_HOME=/path/to/jdk-21 ./gradlew build
```

The jar ends up in `build/libs/wavematica-<version>+1.21.jar`. `qa/` holds the local test bench used to check it
against a real server (in Spanish).

## License

CC0-1.0, like Syncmatica. The original README is kept in `README-SYNCMATICA.md`.
