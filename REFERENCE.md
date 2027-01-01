# BuildTransmuter reference

Settings, adding your own items, and building the jar. To install and test the mod, see [README.md](README.md).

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
| `arenaSize`, `arenaFinalSize` | 100, 8 | Border width at the start and end. 100 is the largest: the arena's wall stands there |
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

`examples/gun-weapons-datapack` adds Vic's Point Blank guns to Weapons. It is optional and has not been tested with the gun mod yet.
Copy the folder into the world's `datapacks` folder and run `/reload`. Its pattern takes every `pointblank:` item except names that look like ammo or
attachments. If something unwanted turns up, add its name to the excluded words in `guns.json`.

## Build the jar with GitHub

Nothing to install. GitHub does the work.

1. Every push starts a build. To start one by hand: **Actions > Build and test mod > Run workflow**.
2. Open the newest run on the **Actions** tab.
3. When "Build the mod jar" has a green tick, download **BuildTransmuter-jar** under **Artifacts** (you must be signed in).
4. Unzip it. The mod is `buildtransmuter-1.2.0.jar`.

A second job, "Play test", starts Minecraft, scans a build in all five modes, plays a deathmatch and uploads screenshots.
If only that job is red, the jar was still built, but something in the game did not work as expected.

To publish a download page, push a tag such as `v1.2.0`. The jar is then attached to a release.

### Or on your own computer

Install JDK 25, open a terminal in this folder and run `gradlew.bat assemble` (Mac or Linux: `./gradlew assemble`).
The jar appears in `build/libs`. `gradlew.bat runClient` starts the game with the mod.

## Project structure

```
.github/
  workflows/
    build.yml
.gitignore
README.md
REFERENCE.md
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
            ArenaGameTest.java
            DeathmatchGameTest.java
            ReadmeGameTest.java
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
            ArenaDesign.java
            ArenaTile.java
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
