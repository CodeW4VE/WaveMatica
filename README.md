# WaveMatica

[![Release](https://img.shields.io/github/v/release/CodeW4VE/WaveMatica?label=release)](https://github.com/CodeW4VE/WaveMatica/releases)
![Minecraft](https://img.shields.io/badge/minecraft-1.21%20%7C%201.21.1-62B47A)
[![License](https://img.shields.io/badge/license-CC0--1.0-blue)](LICENSE)

Share Litematica schematics with your server and build them together. WaveMatica is a fork of [Syncmatica](https://github.com/sakura-ryoko/syncmatica) with shared material lists, item checks and placements that stay loaded.

![A house being built from a shared schematic, with the material list on screen](docs/img/wavematica.gif)

*The shared list reaches 11/11 as the builder checks off the last two materials.*

It uses the same network protocol as Syncmatica `0.3.14-sakura.5`: players with regular Syncmatica see and load the same placements.

## Features

- **Shared material lists.** Turn a schematic into a list for the whole server. Check materials off, claim the ones you are collecting, and follow the progress on a HUD.
- **Items in the Schematic Verifier.** Checks what is inside every container, slot by slot, not only the blocks.
- **Complete material counts.** Adds container contents and entities, such as minecarts and item frames, to Litematica's material list.
- **Easy Place with water.** A water bucket only pours where the schematic has water.
- **Placements stay loaded** after changing dimension or rejoining the server.
- **No duplicate files.** Uses the schematic you already have, and saves a copy only when you press **Download**.

### Material list

![The shared checklist: total, missing, what you have and who claimed each item](docs/img/wavematica-materials.jpg)

*Everyone on the server sees the same list. TVTvirus claimed the stairs, and glass and furnace are done.*

### Items in the verifier

![The verifier lists each wrong slot, with the expected and the found item](docs/img/verifier.jpg)

![In the world, one barrel is marked in red and another in yellow](docs/img/verifier-world.jpg)

*Red: wrong amount. Yellow: a different item. The orange slabs still need their water.*

Each feature is explained in [docs/features.md](docs/features.md).

## Installation

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.16 or newer and [Fabric API](https://modrinth.com/mod/fabric-api).
2. On the client, add [Litematica](https://modrinth.com/mod/litematica) 0.19.59 or newer and [MaLiLib](https://modrinth.com/mod/malilib) 0.21.9 or newer.
3. Download WaveMatica from [Releases](https://github.com/CodeW4VE/WaveMatica/releases) and put it in `mods/`.
4. **Remove the Syncmatica jar**, and MankeList if you have it. WaveMatica replaces the first and includes the second.

| Feature | What the server needs |
| --- | --- |
| Sharing placements | WaveMatica or Syncmatica |
| Material lists | WaveMatica, or MankeList next to Syncmatica |
| Items in the verifier, container contents already placed | [Servux](https://modrinth.com/mod/servux), with Litematica's `entityDataSync` on |

## Usage

1. Load a schematic in Litematica and place it.
2. Open **Schematic Placements**, hold `Shift` and click **Share**.
3. Other players find it under **View Syncmatics** in Litematica's main menu.
4. Press **Materials** to create the shared list. `Shift + K` opens it in game.

## Building

```
JAVA_HOME=/path/to/jdk-21 ./gradlew build
```

The jar is written to `build/libs/`.

## Credits and license

Based on [Syncmatica](https://github.com/sakura-ryoko/syncmatica), the 1.21 port by sakura-ryoko of the mod by nnnik and samipourquoi. [CC0-1.0](LICENSE), like the original, whose README is kept in [README-SYNCMATICA.md](README-SYNCMATICA.md).
