# BuildTransmuter

Build something, scan it, and the Scanner Machine turns it into matching items.
After 30 minutes of play, everyone is moved to an arena for a deathmatch inside a closing border.

This page covers what you need, how to install it and how to test it.
Settings and adding your own items are in [REFERENCE.md](REFERENCE.md).

## What you need

| | Version | Needed? |
|---|---|---|
| Minecraft Java Edition | 26.1.2 | Yes |
| [Fabric Loader](https://fabricmc.net/use) | 0.20.1 or newer | Yes |
| [Fabric API](https://modrinth.com/mod/fabric-api) | 0.155.5+26.1.2, or a newer one for 26.1.2 | **Yes, the only other mod you need** |
| BuildTransmuter | 1.2.0 | Yes |
| Vic's Point Blank and GeckoLib | Their Fabric 26.1.2 versions | No, only if you want guns in Weapons mode |

The mod does not work on Forge or NeoForge, or on other Minecraft versions such as 26.4.

**Playing with friends:** everyone who joins needs the same Minecraft version, Fabric, Fabric API and BuildTransmuter.
A server needs them too.

## Install

1. Install Fabric for Minecraft 26.1.2.
2. Get the jar: open the **Actions** tab of this repository, click the newest run with a green tick, and download
   **BuildTransmuter-jar** (you must be signed in to GitHub). Unzip it.
3. Put `buildtransmuter-1.2.0.jar` and the Fabric API jar into the `mods` folder. Remove any older BuildTransmuter jar.
4. Start the Fabric 26.1.2 profile.

## Test the scanner

### 1. Set up

Create a new world: game mode **Creative**, commands **on**, world type **Superflat**. Then run:

```
/give @s buildtransmuter:scanner_machine
/give @s buildtransmuter:scan_remote
```

1. Place the Scanner Machine on the ground.
2. Hold the Scan Remote. **Sneak + right-click** the machine. You should see "Remote linked to the machine at ...".
3. Look at the sky and **right-click**. The remote's screen opens.
4. Press **Radius +** once, then press Esc. A coloured outline appears around the machine.

### 2. Try all five modes

For each row below:

1. Stand **on top of** the machine and run the command. The build appears beside you, inside the outline.
2. Look at the sky, right-click, choose the mode and press **Scan**.
3. The build disappears and chat lists what you got. Right-click the machine without sneaking to take the items out.
4. Wait 10 seconds before the next scan.

| Mode | Command | You should get |
|---|---|---|
| Weapons | `/fill ~2 ~-1 ~2 ~4 ~4 ~4 iron_block` | Iron sword, iron spear, copper sword, crossbow, bow, 32 spectral arrows |
| Food | `/fill ~2 ~-1 ~2 ~6 ~1 ~6 gold_block` | 27 golden apples, 64 golden carrots, 64 steak, 16 glistering melon slices, cake |
| Armoury | `/fill ~2 ~-1 ~2 ~5 ~2 ~5 diamond_block` | Diamond helmet, chestplate, leggings and boots, golden boots, shield |
| Utility | `/fill ~2 ~-1 ~2 ~6 ~3 ~6 cobblestone hollow` | Stone pickaxe, stone shovel, fishing rod, 13 torches, 7 ladders, 6 scaffolding |
| Ore | `/fill ~2 ~-1 ~2 ~3 ~ ~3 netherite_block` | 16 netherite ingots, 32 netherite scrap, 16 ancient debris, 64 diamonds, 64 emeralds |

These lists are exact with the default settings and no extra data packs, because the same build always gives the same items.

### 3. Check the rest

| Test | What should happen |
|---|---|
| Run the same command and mode again | Same items and the same code in chat |
| Break one block of the build, then scan | A different code |
| Turn **Consume build** off in the remote, then scan | The build stays, and chat only shows what you would get |
| Right-click one block, then sneak + right-click another | Corner 1 and corner 2 are set, and the outline moves |
| Sneak + scroll, or press `V` | The mode changes |
| Sneak + right-click the sky, or press `N` | A scan starts |

If you set corners by hand, do not include the ground, or it is scanned and used up too.

## Test the deathmatch

You do not have to wait 30 minutes:

```
/deathmatch timer 1
```

1. Chat warns you at 30 seconds, and a bar at the top counts down. The last 10 seconds are shown in large numbers.
2. You are teleported to the arena. Nobody can be hurt for 10 seconds.
3. The border closes from 100 blocks wide to 8 over 5 minutes. Step outside it and you lose health.
4. A beaten player keeps their items and watches as a spectator. The last one standing wins.
5. Ten seconds later everyone is back where they were.

Alone, you win when the border has finished closing. To leave earlier, run `/deathmatch stop`.
For a real fight you need at least two players.

To make test matches shorter, close the game and set `arenaShrinkSeconds` to `30` in `config/buildtransmuter.json`.

### The arena

![Preview of the arena](docs/arena-preview.jpg)

(Preview drawn from the arena's plan. The game adds its own textures and lighting.)

A round colosseum under a dark sky, split into five sectors, one for each conversion mode. Each has its own colours and
a giant sculpture that is also cover:

| Sector | Sculpture |
|---|---|
| Weapons (red) | A sword driven into glowing rock |
| Food (orange) | A golden apple on a plate |
| Armoury (blue) | A knight's helmet. It is hollow, with a way in at the back |
| Utility (green) | A burning torch in a copper cogwheel |
| Ore (purple) | Crystals growing out of ore |

Between them are five lookouts to jump up on, broken columns and a ring of lava under glass, which is safe to walk on.
The border closes in on the raised stage in the middle, under the floating scanner core.

Good to know:

- The timer only runs while someone is online. It is saved with the world.
- There is one match per world. Set `deathmatchRepeats` to `true` for one every 30 minutes.
- A minute after the border stops, everyone slowly loses health, so a match always ends.
- The arena is its own dimension, so nothing in your main world is damaged.
- Leaving a match for more than 30 seconds counts as losing.

## All commands

| Command | Who can use it | What it does |
|---|---|---|
| `/give @s buildtransmuter:scanner_machine` | Operators, or commands on | Gives you the machine |
| `/give @s buildtransmuter:scan_remote` | Operators, or commands on | Gives you the remote |
| `/deathmatch` | Everyone | Shows the time left, or players left |
| `/deathmatch start` | Operators, or commands on | Starts a match in 10 seconds |
| `/deathmatch stop` | Operators, or commands on | Ends the match and sends everyone home |
| `/deathmatch timer <minutes>` | Operators, or commands on | Sets the time left, and allows another match |

The scanner needs no commands: it is used with the remote and the machine's screen.

## Crafting in survival

```
Scanner Machine                      Scan Remote

Iron      Glass     Iron             -      Redstone torch   -
Redstone  Observer  Redstone         -      Redstone         Iron
Iron      Diamond   Iron             -      Iron             -
```

(All iron is iron ingots.) Mine the machine with an iron pickaxe or better, or it drops nothing.

## If something goes wrong

| Problem | Fix |
|---|---|
| The game says a mod is missing or will not start | Check that Fabric API is in `mods` and that both jars are for 26.1.2 |
| "This remote is not linked" | Sneak + right-click the machine while holding the remote |
| "Set both corners first" | Open the remote and press Radius +, or set two corners |
| "Nothing to scan here" | The build is outside the outline. Chests, plants and fluids do not count |
| "This build is not worth enough yet" | Use more blocks or better ones |
| "Not enough room in the machine" | Take the items out first |
| "You don't have access to this machine" | Only the player who placed a machine can use it. Change `ownerOnly` in the config |
| "Machine out of range" | Stay within 128 blocks, in the same dimension |
| `/deathmatch` says it has been played | Run `/deathmatch timer 30` |

If the game crashes, the newest file in `crash-reports` (or `logs/latest.log`) says why.
