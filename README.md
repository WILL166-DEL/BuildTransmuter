# BuildTransmuter

Build something, scan it, and the Scanner Machine turns it into matching items.
After 30 minutes of play, everyone is moved to an arena for a deathmatch inside a closing border.

| | |
|---|---|
| Minecraft | Java Edition 26.1.2 |
| Loader | Fabric Loader 0.20.1 or newer |
| Needs | Fabric API 0.155.5+26.1.2 |
| To build | Nothing on GitHub, or JDK 25 on your own computer |

## Build the jar with GitHub

Nothing to install. GitHub does the work.

1. Every push starts a build. To start one by hand: **Actions > Build and test mod > Run workflow**.
2. Open the newest run on the **Actions** tab.
3. When "Build the mod jar" has a green tick, download **BuildTransmuter-jar** under **Artifacts** (you must be signed in).
4. Unzip it. The mod is `buildtransmuter-1.1.0.jar`.

A second job, "Play test", starts Minecraft, scans a build in all five modes, plays a deathmatch and uploads screenshots.
If only that job is red, the jar was still built, but something in the game did not work as expected.

To publish a download page, push a tag such as `v1.1.0`. The jar is then attached to a release.

### Or on your own computer

Install JDK 25, open a terminal in this folder and run `gradlew.bat assemble` (Mac or Linux: `./gradlew assemble`).
The jar appears in `build/libs`. `gradlew.bat runClient` starts the game with the mod.

## Install

1. Install Fabric for Minecraft 26.1.2 from https://fabricmc.net/use.
2. Put `buildtransmuter-1.1.0.jar` and Fabric API into `.minecraft/mods`.
3. On a server, both files are needed on the server and on every client.

## Controls

| Action | Result |
|---|---|
| Sneak + right-click the machine with the remote | Link |
| Right-click a block with the remote | Corner 1 |
| Sneak + right-click a block with the remote | Corner 2 |
| Right-click the air | Open the remote: mode wheel, radius, corners, top and bottom, consume, scan |
| Sneak + right-click the air, or `N` | Scan |
| Sneak + scroll, or `V` | Change mode |
| Right-click the machine without sneaking | Machine screen and output slots |

## Test all five modes

In a creative test world with cheats on:

1. Run `/give @s buildtransmuter:scanner_machine` and `/give @s buildtransmuter:scan_remote`.
2. On flat ground, place the machine. Sneak + right-click it with the remote. You should see "Remote linked".
3. Stand on the machine and run one of the build commands below.
4. Right-click the air with the remote and press `Radius -` or `Radius +` until the box covers the build.
   The radius box starts level with the machine, so the ground is not scanned.
5. Pick the mode, press Scan, and wait for the result in chat. Take the items out of the machine.
6. Wait 10 seconds for the machine to recharge, then try the next one.

| Mode | Command | Expect |
|---|---|---|
| Weapons | `/fill ~2 ~-1 ~2 ~4 ~4 ~4 iron_block` | Mid tier: iron weapons, bows, arrows |
| Food | `/fill ~2 ~-1 ~2 ~6 ~1 ~6 gold_block` | High tier: golden apples and carrots |
| Armoury | `/fill ~2 ~-1 ~2 ~5 ~2 ~5 diamond_block` | High tier: enchanted diamond armour |
| Utility | `/fill ~2 ~-1 ~2 ~8 ~3 ~8 cobblestone hollow` | Basic tier: torches, ladders, stone tools |
| Ore | `/fill ~2 ~-1 ~2 ~3 ~ ~3 netherite_block` | Mythic tier: debris, scrap, diamonds |

Then check these:

- **Same build, same items.** Repeat a command and mode. Code and items must match.
- **Different build, different items.** Change one block. The code must change.
- **Blueprint.** Turn "Consume build" off and scan. The build stays and chat shows what you would get.
- **Protection.** On a server, scan inside spawn protection as a non-operator. Nothing is removed.
- **Full machine.** Leave items in all slots and scan. The build stays and you are told to empty the machine.

## Deathmatch

1. The timer counts 30 minutes of play. It only runs while someone is online, and it is saved with the world.
2. Chat warns at 15, 10, 5, 2 and 1 minutes and at 30 seconds. A bar shows the last 5 minutes.
3. Everyone is moved to the arena, healed and fed. For 10 seconds nobody can be hurt.
4. The border closes in from 100 blocks wide to 8 over 5 minutes. Being outside it costs a heart every half second.
5. A beaten player does not die. They keep their items and watch as a spectator.
6. A minute after the border stops, everyone slowly loses health, so the match always ends.
7. The last player standing wins. Ten seconds later everyone is back where they were, in their old game mode.

The arena is its own dimension, so the border and the fighting never touch the main world. Fighters are in adventure mode,
so they cannot dig or build. Someone alone plays until the border has closed. Leaving for more than 30 seconds counts as
losing. If the world is closed during a match, everyone goes home and the match starts again after a minute of play.

| Command | Who | Result |
|---|---|---|
| `/deathmatch` | Everyone | Time left, or players left |
| `/deathmatch start` | Operators, or cheats on | Start now |
| `/deathmatch stop` | Operators, or cheats on | End the match and send everyone home |
| `/deathmatch timer <minutes>` | Operators, or cheats on | Set the time left. Also allows another match |

## How a result is worked out

1. The build gets a fingerprint from every block's type and relative position, plus counts, size, symmetry,
   variety and surface detail. Moving or turning the whole build does not change it.
2. Score = 100 x material grade (0 to 3) + up to 50 for size + up to 50 for complexity.
   Below 100 is basic, 100 mid, 200 high, 300 mythic. A grade counts once 10% of the blocks reach it.
3. Every block is worth points. The points, times the tier multiplier, are the budget.
4. The fingerprint picks items from the mode's list for that tier until the budget or six stacks are used up.
   Points beyond that are lost, so preview a very valuable build with Blueprint first.

Items cost at least what they would be worth if you built with them again, so you cannot
loop diamonds into more diamonds.

Chests, machines and other blocks that store data are skipped and left standing. So are plants, fluids and bedrock.

## Config: `config/buildtransmuter.json`

Created on first start. Restart after changing it. On a server, the server's file counts.

| Setting | Default | Meaning |
|---|---|---|
| `maxScanVolume` | 65536 | Largest region, counting air |
| `maxScannedBlocks` | 16384 | Most blocks in one build |
| `maxRadius` | 16 | Largest radius |
| `cellsPerTick` | 2048 | Scan speed |
| `remoteRange` | 128 | How far the remote reaches |
| `maxRegionDistance` | 64 | How far the region may be from the machine |
| `cooldownSeconds` | 10 | Recharge time |
| `consumeBlocksByDefault` | true | Setting for newly placed machines |
| `maxOutputStacks` | 6 | Stacks per scan, up to 9 |
| `minMaterialShare` | 0.1 | Share of blocks needed for a grade to count |
| `tierMultipliers` | 0.7, 0.8, 0.85, 0.9 | Points kept at basic, mid, high, mythic |
| `complexityBonus` | 0.1 | Extra for detailed builds |
| `conserveValue` | true | Never give back more than went in |
| `blueprintGivesItems` | false | Give items without consuming. This makes free items |
| `rememberedBlueprints` | 64 | With the setting above: scans each machine refuses to repeat |
| `ownerOnly` | true | Only the player who placed a machine may use it |
| `respectBreakProtection` | true | Ask claim mods about every block |
| `scanParticles`, `scanSounds` | true | Effects |
| `deathmatchEnabled` | true | Turn the deathmatch on or off |
| `deathmatchMinutes` | 30 | Play time before the match |
| `deathmatchRepeats` | false | Start the timer again after each match |
| `deathmatchMinPlayers` | 1 | Wait for this many players |
| `arenaSize`, `arenaFinalSize` | 100, 8 | Border width at the start and end |
| `arenaShrinkSeconds` | 300 | How long the border takes to close |
| `arenaGraceSeconds` | 10 | Safe time at the start |
| `arenaBorderDamage` | 2.0 | Damage every half second outside the border (2 is one heart) |
| `suddenDeathSeconds` | 60 | Time after closing before everyone loses health |
| `losersDropItems` | false | Beaten players drop everything they carry |

Permission mods can use `buildtransmuter:use` and `buildtransmuter:bypass_owner`.

## Add your own items

Put files like this in any data pack or mod, at `data/<name>/buildtransmuter/modes/<anything>.json`.
They are added to the built-in lists. `/reload` applies changes.

```json
{
  "mode": "weapons",
  "replace": false,
  "tiers": {
    "high": [
      { "item": "minecraft:diamond_sword", "value": 125, "weight": 10, "enchantments": { "minecraft:sharpness": [2, 4] } },
      { "tag": "c:tools/bow", "value": 60 },
      { "pattern": "somemod:.*_rifle", "value": 400, "weight": 30 }
    ]
  }
}
```

- `mode`: `weapons`, `food`, `armoury`, `utility` or `ore`. Tiers: `basic`, `mid`, `high`, `mythic`.
- Use one of `item`, `tag` or `pattern` (a regular expression over item names).
- `value`: price in points. `weight`: how likely (default 10). `max_count`: largest stack (default 1).
- `enchantments`: a level, or `[lowest, highest]`, which scales with build quality.
- `components`: optional item components, as in `/give`.
- `"replace": true` removes the built-in list for that mode first.
- Items from mods that are not installed are skipped.

Block values work the same way, at `data/<name>/buildtransmuter/materials/<anything>.json`:

```json
{ "entries": [ { "block": "somemod:steel_block", "value": 120, "grade": 1 }, { "tag": "c:storage_blocks/tin", "value": 60, "grade": 1 } ] }
```

Unlisted blocks are worth 1 point at grade 0. Add blocks to the tag `buildtransmuter:scan_ignored` to skip them.

### Guns

`examples/gun-weapons-datapack` adds Vic's Point Blank guns to Weapons. Copy the folder into the world's
`datapacks` folder and run `/reload`. Its pattern takes every `pointblank:` item except names that look like ammo or
attachments. If something unwanted turns up, add its name to the excluded words in `guns.json`.

## Project structure

```
.github/
  workflows/
    build.yml
.gitignore
README.md
build.gradle
examples/
  gun-weapons-datapack/
    data/
      gunpack/
        buildtransmuter/
          modes/
            guns.json
    pack.mcmeta
gradle.properties
gradle/
  wrapper/
    gradle-wrapper.jar
    gradle-wrapper.properties
gradlew
gradlew.bat
settings.gradle
src/
  client/
    java/
      dev/
        buildtransmuter/
          client/
            BuildTransmuterClient.java
            ModeIcons.java
            RegionPreviewRenderer.java
            RemoteScreen.java
            ScannerMachineScreen.java
  gametest/
    java/
      dev/
        buildtransmuter/
          test/
            DeathmatchGameTest.java
            TransmuteGameTest.java
    resources/
      fabric.mod.json
  main/
    java/
      dev/
        buildtransmuter/
          BuildTransmuter.java
          ModContent.java
          ModTags.java
          block/
            ScanJob.java
            ScanRegion.java
            ScannerMachineBlock.java
            ScannerMachineBlockEntity.java
          config/
            ModConfig.java
          core/
            BuildFingerprint.java
            BuildScore.java
            ConversionMode.java
            Hashing.java
            OutputSelector.java
            Tier.java
          data/
            OutputEntry.java
            TransmuteData.java
          deathmatch/
            Announcer.java
            Arena.java
            ArenaLayout.java
            Deathmatch.java
            DeathmatchCommand.java
            DeathmatchData.java
            ReturnPoint.java
          item/
            RemoteActions.java
            ScanRemoteItem.java
          menu/
            ScannerMachineMenu.java
          net/
            MachineStatePayload.java
            ModNetworking.java
            RemoteActionPayload.java
    resources/
      assets/
        buildtransmuter/
          blockstates/
            scanner_machine.json
          items/
            scan_remote.json
            scanner_machine.json
          lang/
            en_us.json
          models/
            block/
              scanner_machine.json
              scanner_machine_on.json
            item/
              scan_remote.json
          textures/
            ... (textures)
      data/
        buildtransmuter/
          buildtransmuter/
            materials/
              default.json
            modes/
              armoury.json
              food.json
              ore.json
              utility.json
              weapons.json
          loot_table/
            blocks/
              scanner_machine.json
          recipe/
            scan_remote.json
            scanner_machine.json
          tags/
            block/
              scan_ignored.json
        minecraft/
          tags/
            block/
              mineable/
                pickaxe.json
              needs_iron_tool.json
      fabric.mod.json
```
