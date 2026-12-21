# WaveMatica

Share schematics with your server **and build them together**: a fork of
[Syncmatica](https://github.com/sakura-ryoko/syncmatica) (the 1.21 port by sakura-ryoko, originally by nnnik and
samipourquoi, CC0) for Minecraft 1.21 / 1.21.1 on Fabric, with shared material lists built in.

It speaks the same network protocol as Syncmatica `0.3.14-sakura.5`: players with regular Syncmatica keep seeing and
loading the same shared placements, and on the client it works on any server that runs regular Syncmatica.

## Material lists (new in 1.0)

Every shared schematic gets a **Materials** button. One click turns it into a list everybody on the server shares and
opens the **checklist**: item, total, what is still missing (minus what you carry and what is already stocked), what you
carry, and who is on it. Check materials off, claim the ones you are farming, filter by pending or your own claims.
The **Material Lists** button of Litematica's main menu opens it too, and so does `Shift+K` in game.

Behind it is [MankeList](https://github.com/CodeW4VE/MankeList), bundled inside the jar: an optional HUD with live
inventory counts, `/ml` commands for everyone (no mod needed to check things off from chat), Manke's pickup prompts,
stocking areas and a self-updating Discord board. See its README for the commands and the server config.

For material lists the **server needs WaveMatica too** (or MankeList next to regular Syncmatica). Without it everything
else works and the material buttons just stay hidden or greyed out.

## Items in the Schematic Verifier (new in 1.1)

Litematica's Schematic Verifier only looks at blocks: an empty item filter counts as correct. WaveMatica adds an
**Items** section to it that checks what is inside every container the schematic has items in, slot by slot:

- **Red**: the amount is different (an empty slot included).
- **Yellow**: the amount is right but it is another item.
- Renamed items count as the same item, and what is inside shulker boxes is compared too.
- Containers that are empty in the schematic are ignored.

It runs when you press Start in the verifier, marks the wrong containers in the world, and the ones next to you clear up
as you fix them. A container the server did not answer for shows as **not checked**, never as empty.

Only your client needs WaveMatica for this, for any placement, shared or not. The server needs
[Servux](https://modrinth.com/mod/servux), and Litematica's `entityDataSync` has to be on (the Items section has a
button for it). In single player it needs neither.

## Container items and entities in the material list (new in 1.2)

Litematica's own material list only counts blocks. WaveMatica adds to it:

- **Container items**: whatever the schematic has inside chests, hoppers, barrels, chest minecarts... Shulker boxes count
  along with what is inside them.
- **Entities**: minecarts, boats, armor stands, item frames, paintings, end crystals... with what they hold or wear. Mobs
  and dropped items are left out.

They share the row of the block if it is the same item, and a chest or a minecart icon next to the counts says how many go
where (when the window is wide enough). Each has its own switch on the screen, both on by default.

Missing compares with the world: entities near you, and what your containers already hold. For that second part the server
needs [Servux](https://modrinth.com/mod/servux) and Litematica's `entityDataSync` has to be on; otherwise container items
stay as missing. In single player it needs neither. The shared checklist (`Shift+K`) still counts blocks only.

## Updates (new in 1.3)

When you join a server WaveMatica checks `https://mine.w4ve.xyz/dl/wavematica-latest.json`. If there is a newer
version, chat says so with an **[Update]** link, and the pause menu gets an **Update WaveMatica** button. One click
downloads it (checked against its sha256), puts it in `mods/` and deletes the old jar; on Windows, where the game
keeps it locked, it is deleted as soon as Minecraft closes. It takes effect the next time you start the game.
`/wavematica update` does the same by hand, `/wavematica version` says which one you have. On start, any
`wavematica*.jar.disabled` an older update left behind is deleted.

You need to install 1.3 by hand once: 1.2 and older do not have the updater.

## Easy Place with water (new in 1.4)

Litematica's Easy Place refuses a water bucket everywhere: the block under it never matches the schematic, because
it is the water that is missing. WaveMatica decides it instead. With a water bucket in hand and Easy Place on, the
water only goes where the schematic has it, and nowhere else inside a placement:

- **Waterlogged blocks** that are still dry (slabs, stairs, fences, trapdoors...). A block that already has its water
  is refused, so a second click does not spill it on top.
- **Water sources** where the schematic has one.
- Outside of every placement the bucket is left alone.

`easyPlaceWaterBucketBehaviour` in the WaveMatica tab picks what is allowed: `waterlogged` (default),
`water source`, `both` or `none`. The refusals go wherever Litematica puts its own (`placementRestrictionWarn`) and
say why: already wet, build the block first, too far for the bucket...

Since 1.4.1:

- **Pick block for water.** Clicking with anything else in hand on a block that only lacks its water takes a water
  bucket from the hotbar, the inventory or, with Litematica's `pickBlockShulkers`, a shulker box, and pours it.
  Litematica's pick block (middle click) on such a block gives you the bucket instead of the block.
- **Empty buckets go together.** In survival, after Easy Place pours, the empty buckets are merged into one stack
  instead of one per slot (`easyPlaceStackEmptyBuckets`, on by default). Handy with Tweakeroo's hand restock.
- The bucket works from the off hand when the main hand is empty.
- `/wavematica why` says what WaveMatica makes of the block you are looking at, and why.
- Works with Litemoretica, which used to block the bucket with "Action prevented by Easy Place".

## WaveMatica and All tabs in Litematica's config (new in 1.4)

Litematica's configuration screen gets a **WaveMatica** tab with WaveMatica's own options (the water bucket and the
material list switches), and an **All** tab with every Litematica option in one searchable list. When the tabs do not
fit in one row they wrap into a second one.

Update notices have a **[Don't show again]** link: that version is not announced any more, the next one is.
`/wavematica skip <version>` does the same.

## What else is different from Syncmatica

- **No more copies in `schematics/sync/`.** When a shared placement is loaded, WaveMatica first looks in your
  `schematics/` folder (subfolders included) for a file with the same content and uses it as is. If you don't have it,
  the file goes to a hidden cache (`config/wavematica/cache/`) that does not show up in your schematic list.
- **Download button.** Saves a real copy of a shared schematic into `schematics/`, under the name it was shared with
  (with a ` (2)` suffix if a different file already has that name). It is greyed out when you already have that exact file.
- **Placements stay loaded.** A loaded shared placement is still there after changing dimension and after leaving and
  joining the same server again. With regular Syncmatica it disappears and has to be loaded again from the menu.
- **Open schematics folder** button in Litematica's main menu (under Material Lists) and on the shared placements screen.
- Rows of the shared placements screen cut long names instead of letting the buttons cover them.

## Requirements

- Minecraft 1.21 or 1.21.1, Fabric Loader 0.16+, Fabric API
- Litematica 0.19.59+ and MaLiLib 0.21.9+ (tested with Litematica 0.19.61 and MaLiLib 0.21.10)
- The server runs WaveMatica (for material lists) or regular Syncmatica (tested against
  `syncmatica-fabric-1.21-0.3.14-sakura.5`)

WaveMatica **replaces** Syncmatica, on the client and on the server: remove the Syncmatica jar from your `mods/` folder.
Remove a separate MankeList jar too: WaveMatica already includes it, and Fabric uses the jar in `mods/` even when it is
older than the one inside WaveMatica. It keeps the mod id
`syncmatica` (the network channel is `syncmatica:main`), so Fabric will refuse to start if both are installed.

## Building

```
JAVA_HOME=/path/to/jdk-21 ./gradlew build
```

The jar ends up in `build/libs/wavematica-<version>+1.21.jar`. `qa/` holds the local test bench used to check it
against a real server (in Spanish).

## License

CC0-1.0, like Syncmatica. The original README is kept in `README-SYNCMATICA.md`.
