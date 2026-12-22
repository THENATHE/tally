<img src="src/main/resources/assets/tally/icon.png" alt="A copper golem bringing a block to a chest with a sign" width="128">

# Tally

Copper golems that know what is in every chest around them, for Minecraft 26.4 (Fabric). They share one memory of the
chests in their area, walk straight to the right one with a whole stack, and follow rules you write on signs.

Only the server needs Tally. Players join with an unmodded game and see all of it, and it works the same in single
player. Installed on a client too, it adds a helper for writing the signs.

**This is a test build.** What has been tested and what hasn't is listed [below](#testing). Please report problems under
[Issues](https://github.com/THENATHE/tally/issues).

## What it does

In the unmodded game a copper golem tries one chest after another, opens each to look inside, and moves 16 items at a
time. With Tally:

- **They know where things go.** A golem picks something up only if a chest in its area has room for it.
- **Whole stacks.** One trip moves a full stack, gathered from several slots if need be.
- **Quick.** Golems walk twice as fast as usual and spend one second at a chest instead of three. Both can be set.
- **Four chests high.** Golems reach chests stacked up to four high from the floor.
- **Quiet.** A lid opens only when a golem really takes or puts something. While there is nothing to sort, nothing
  opens; when something new arrives, they know.
- **Signs decide.** Write `Spruce Logs` on a sign on a chest and that is what it gets, even while it is empty.
- **Signs answer.** Lines the golems act on turn green, lines they don't understand turn red.

It adds no blocks, items or resource pack.

## Requirements

- Minecraft 26.4
- Fabric Loader 0.20.1 or newer
- Fabric API 0.169.2+26.4 or newer
- Java 25 or newer

## Installing

Put the jar and Fabric API in the `mods` folder of the server, or of your own game for single player. Players don't need
anything. Whoever wants the [sign helper](#the-sign-helper-optional) puts the same jar in their own `mods` folder.

## Getting started

1. Place a copper chest. This is where you drop things to be sorted.
2. Place some chests within 32 blocks of it.
3. Put a sign on one of them and write what belongs there, such as `Spruce`. The line turns green.
4. Bring a copper golem and fill the copper chest.

Chests without a sign work too: they get more of what they already hold, and an empty one takes whatever has no better
place.

## How sorting works

Golems take from copper chests, as in the unmodded game, and put into chests, trapped chests and barrels with a sign.
Each item goes to the first of these with room:

1. a chest whose sign names exactly that item;
2. a chest without a rule that already holds the item;
3. a chest whose sign fits the item by words, a tag or a group, the most specific sign first;
4. a `#Dump` chest, then a `*` chest;
5. an empty chest without a rule.

A signed chest never gets anything its sign doesn't ask for. When a chest is full, items go to the next in line.
Between equals, a chest that already has the item wins, then the nearest.

## Signs

Put any kind of sign on the chest: on its side, on top, or hanging from it or beside it. Every line is a rule, both
sides count, and several signs on a chest (or on either half of a double chest) add up. Capitals and plurals don't
matter, and waxed signs work.

| Line | What the chest takes |
|---|---|
| `Spruce` | everything with "spruce" in its name |
| `Spruce Logs` | what fits all the words: spruce logs and stripped spruce logs |
| `Stone` | stone first of all, and everything else with "stone" in its name |
| `=Stone` or `"Stone"` | only stone |
| `minecraft:stone` | only the item with that id |
| `#spruce`, `#red`, `#lights` | a group: everything made of spruce, dyed red, or giving light. [All groups](#groups) |
| `#logs`, `#c:ingots` | an item tag |
| `#spruce stairs` | what is in the group and fits the word: only spruce stairs |
| `Food` | a word from the alias table in the settings |
| `Spruce -leaves` | spruce, but no leaves from this line |
| `-leaves` or `!leaves` | on its own line: no leaves in this chest, whatever the other lines say |
| `Sand, Gravel` | two rules on one line |
| `#Dump` | whatever no other chest has or asks for, see below |
| `*` | the same, but after any `#Dump` chest |

A sign with only exclusions takes everything else, unless one of its other lines isn't understood: a misspelt word
next to `-leaves` doesn't turn the chest into a catch-all. Words such as "all" and "other" may be added and mean
nothing (`All other spruce` is `Spruce`), and frames like `[Logs]` or `- Logs -` and arrows like `-> Logs` are ignored.

### Groups

A `#` in front of a name means a group: `#spruce` is everything made of spruce, `#red` everything dyed red, `#lights`
everything that gives light. Tally brings the groups below, and every item tag of the game, of a data pack or of a mod
works the same way: `#planks`, `#logs`, `#stairs`, `#slabs`, `#walls`, `#fences`, `#doors`, `#signs`, `#wool`, `#beds`,
`#banners`, `#candles`, `#rails`, `#leaves`, `#saplings`, `#flowers`, `#crops`, `#seeds`, `#dyes`, `#ingots`, `#gems`,
`#potions`, `#buckets`, `#arrows`, `#tools` and many more.

- Names of several words can be written with spaces or underscores: `#dark oak`, `#dark_oak`. Singular and plural both
  work, except that `#stone` is what is made of stone and `#stones` is every kind of stone.
- On one line, everything has to fit: `#spruce stairs` or `#spruce #stairs` is only spruce stairs, `#red wool` only red
  wool.
- `-#planks` leaves a group out, like any other rule.
- Leaves and saplings are the tree, not made of its wood, so `#spruce` leaves them out while the word `Spruce` has them.
  They have tags of their own, and `#tree parts` has both.
- Items of mods are found by their names and tags: a "Spruce Table" is in `#spruce`.
- `/tally groups` lists all groups, `/tally groups dark oak` shows what is in one.

**Wood**

| Group | Items | What is in it |
|---|---|---|
| `#oak`, `#spruce`, `#birch`, `#jungle`, `#acacia`, `#dark oak`, `#pale oak`, `#mangrove`, `#cherry`, `#poplar`, `#bamboo`, `#crimson`, `#warped` | 16 to 20 each | everything made of that wood: logs, planks, stairs, slabs, fences, gates, doors, trapdoors, buttons, pressure plates, signs, shelves, boats |
| `#wooden` | 233 | everything made of any wood |
| `#wood` | 61 | logs, wood and planks of every kind |
| `#tree parts` | 34 | leaves, saplings, roots and nether fungi |

**Stone and other materials**

| Group | Items | What is in it |
|---|---|---|
| `#stone` | 22 | everything made of stone, stone bricks included |
| `#cobblestone` | 9 | cobblestone and mossy cobblestone, and what is made of them |
| `#deepslate` | 22 | everything made of deepslate, no ores |
| `#granite` | 7 | everything made of granite |
| `#diorite` | 7 | everything made of diorite |
| `#andesite` | 7 | everything made of andesite |
| `#tuff` | 14 | everything made of tuff |
| `#calcite` | 13 | everything made of calcite |
| `#cinnabar` | 13 | everything made of cinnabar |
| `#sulfur` | 15 | everything made of sulfur |
| `#basalt` | 3 | basalt, polished and smooth |
| `#blackstone` | 17 | everything made of blackstone |
| `#end stone` | 5 | everything made of end stone |
| `#stones` | 156 | every kind of stone in the groups above, and dripstone |
| `#sandstone` | 10 | everything made of yellow sandstone |
| `#red sandstone` | 10 | everything made of red sandstone |
| `#clay bricks` | 5 | the red bricks, what is made of them, and the brick item |
| `#mud bricks` | 4 | everything made of mud bricks |
| `#nether bricks` | 12 | nether bricks and red nether bricks, what is made of them, and the item |
| `#bricks` | 84 | every kind of bricks, from stone bricks to nether bricks |
| `#quartz` | 10 | quartz and everything made of it, no ore |
| `#prismarine` | 12 | prismarine, its shards and crystals, and what is made of it |
| `#purpur` | 4 | everything made of purpur |
| `#resin` | 8 | resin and everything made of it |
| `#copper` | 121 | every block made of copper, however weathered, no ore |
| `#amethyst` | 7 | amethyst blocks, buds and shards |
| `#ice` | 11 | every kind of ice and what is made of it |
| `#snow` | 8 | snow and what is made of it |
| `#soil` | 19 | dirt, sand, gravel, clay, mud and other ground |

**Colours**

| Group | Items | What is in it |
|---|---|---|
| `#white`, `#light gray`, `#gray`, `#black`, `#brown`, `#red`, `#orange`, `#yellow`, `#lime`, `#green`, `#cyan`, `#light blue`, `#blue`, `#purple`, `#magenta`, `#pink` | 20 each | everything dyed in that colour, and the dye; `#grey` and `#light grey` work too |
| `#colors` (`#colours`) | 320 | everything dyed, and all dyes |

**Kinds of block**

| Group | Items | What is in it |
|---|---|---|
| `#glass` | 35 | glass blocks and panes of every colour |
| `#panes` (`#glass panes`) | 17 | glass panes |
| `#carpets` | 18 | carpets, moss carpets too |
| `#pressure plates` | 17 | all pressure plates |
| `#shelves` | 13 | wooden shelves |
| `#torches` | 4 | all torches |
| `#lights` | 50 | torches, lanterns, candles, lamps, froglights and other light sources |
| `#minecarts` | 6 | all minecarts |
| `#coral` | 30 | coral, coral fans and coral blocks |
| `#heads` | 7 | mob heads and skulls |
| `#storage` | 47 | chests, barrels, shulker boxes, bundles and decorated pots |
| `#workstations` | 22 | crafting table, furnaces, anvils and other blocks to work at |
| `#metal blocks` | 7 | blocks of iron, gold, copper and netherite, raw ones too |
| `#building` (`#building blocks`) | 618 | blocks to build with: wood, stone, bricks, glass, concrete, wool, terracotta and their shapes |
| `#decoration` (`#decorations`) | 167 | carpets, candles, banners, beds, signs, pots, paintings, heads and the like |

**Sorting**

| Group | Items | What is in it |
|---|---|---|
| `#food` | 42 | everything to eat |
| `#raw food` | 9 | raw meat and raw fish |
| `#cooked food` | 8 | cooked meat, cooked fish and baked potatoes |
| `#fish` | 6 | fish, raw and cooked |
| `#farming` | 24 | crops, seeds, hoes and bone meal |
| `#plants` | 94 | flowers, saplings, leaves, mushrooms, vines, bushes, moss and water plants |
| `#mob drops` (`#drops`) | 23 | what mobs drop: bones, string, gunpowder, leather, pearls... |
| `#ores` | 19 | ore blocks and ancient debris |
| `#raw ores` (`#raw materials`) | 3 | raw iron, copper and gold |
| `#metals` | 10 | ingots, nuggets and raw metals |
| `#minerals` | 38 | ores, raw metals, ingots, nuggets, gems, coal, redstone and lapis |
| `#valuables` | 25 | diamonds, emeralds, netherite and rare finds |
| `#weapons` | 22 | swords, spears, bows, arrows, trident, mace and shield |
| `#armor` (`#armour`) | 41 | armour for players, horses, wolves and nautiluses |
| `#redstone` | 72 | redstone, its components, buttons, pressure plates, bulbs and lightning rods |
| `#brewing` | 18 | potions, bottles, the brewing stand and ingredients |
| `#books` | 5 | books, written and enchanted ones too |
| `#discs` (`#music discs`) | 24 | music discs |
| `#maps` | 18 | empty maps and all others |
| `#fireworks` | 2 | rockets and stars |
| `#patterns` (`#banner patterns`) | 10 | banner patterns |
| `#sherds` (`#pottery sherds`) | 23 | pottery sherds |
| `#templates` (`#smithing templates`, `#armor trims`) | 19 | smithing templates |
| `#spawn eggs` | 89 | all spawn eggs |
| `#transport` | 51 | rails, minecarts, boats, saddle, harnesses, elytra and leads |
| `#nether` | 110 | what comes from the Nether |
| `#end` (`#the end`) | 20 | what comes from the End |
| `#ocean` | 68 | prismarine, coral, sponges, sea plants, fish and sea treasure |

A `#name` is the first of these that exists: your own alias, a group from the tables above, an item tag. A namespace
says exactly which: `#minecraft:copper` or `#c:bricks` is always the tag, `#tally:copper` always Tally's group. These
groups share their name with a tag and hold more than it does:

| Group | The tag |
|---|---|
| `#copper` | `#minecraft:copper` is only the eight full blocks |
| `#bricks` | `#c:bricks` is only the items brick, nether brick and resin brick |
| `#stones` | `#c:stones` has the plain blocks of six stones |
| `#end stone` | `#c:end_stones` is only the plain block |
| `#ice` | `#c:ice` has no slabs, stairs, walls or icicles |
| `#ores` | `#minecraft:ores` has no ancient debris |
| `#music discs` | `#c:music_discs` has no disc fragments |

`#stone` and `#cobblestone` used to find the tags `#c:stones` and `#c:cobblestones` as their singular. They are groups
now; the tags still go by their own names, `#cobblestones` and `#c:stones`.

Words without a `#` mean what they always did. `Food` and `#food` are the same, but a word also fits names: `Lights`
includes light blue wool and `Armor` the armor stand, `#lights` and `#armor` don't.

### Example: three spruce chests

| Sign | Gets |
|---|---|
| `Spruce Logs` | spruce logs and stripped spruce logs |
| `Spruce Planks` | spruce planks |
| `Spruce` | every other spruce item |

With `#spruce` on the third sign it works the same, only without leaves and saplings. Nothing has to be put into the
chests first. The third chest leaves logs and planks to the others because their signs
are more specific; if the log chest fills up, logs go to the third one.

### What is more specific

1. The rule that names the item itself: `Stone` for stone, `=Stone`, `minecraft:stone`.
2. Of all other rules, the one that matches fewer items, whether it is made of words, tags or a group. `Tulip` (4 items)
   beats `#small_flowers`, `#spruce` beats `#wooden`, and `#wool` (16) beats a word that fits 40 items.
3. `#Dump`.
4. `*`, and signs with only exclusions.

What a rule leaves out counts: `Spruce -leaves` is more specific than `Spruce`, also with `-leaves` on its own line.
Between rules that match equally many, the chest that already has the item wins, then the nearest.

### `#Dump` and `*`

Both take what no other sign asks for and no chest without a sign already holds, and both come before an empty chest
without a sign. The only difference is their order: `#Dump` chests are filled first, and `*` chests get what no longer
fits. With just one such chest it doesn't matter which of the two you write.

- When every dump is full, items go on to `*`, then to an empty chest without a sign.
- With several dumps, one that already has the item comes first, then the nearest. A dump with exclusions comes before
  one without.
- Other lines on the sign work as usual: `#Dump` with `Sand` is a sand chest and a dump, and `-leaves` keeps leaves out.
- `#Dump` stands on its own: `#Dump spruce` isn't understood. Capitals don't matter. An item tag that is called "dump"
  needs its namespace, as in `#minecraft:dump`.

### Colours and messages

![A sign with three green lines and a red one](docs/images/sign-colours.png)

A line is coloured only while the sign is a working rule on a chest golems put things into. A plain label such as
`Welcome home`, where no line means anything, is left alone and the chest works as if it had no sign. Beside a sign
with rules it adds nothing to them. Colours are only shown, never stored: the sign keeps its own text, dye and glow,
and looks as written again once it is no rule. While a line is coloured its dye doesn't show. Whoever edits the sign
also gets one line above the hotbar saying what golems will put there.

## The sign helper (optional)

![The sign edit screen with the helper's preview and suggestions](docs/images/sign-helper.png)

With Tally on the client as well, the edit screen of a sign on a chest golems sort into also shows:

- suggestions for the line you are typing (Tab or click takes one), with how many items each would match;
- what golems make of each line, with item icons, and what the whole chest would accept, other signs included;
- which of those items would go to a more exact chest nearby first;
- how much room is left on the line, since the game ignores typing past the edge without saying so;
- a short list of the rules, and a button that turns the helper off (kept in `config/tally-client.json`).

After a `#` it suggests groups first, with a line on what is in them, then item tags. It uses the server's groups,
aliases and settings. On a server without Tally the helper stays away and signs are edited as
usual.

## Commands

For operators:

- `/tally info`: what the golems know about the chest you are looking at, what its signs mean, how many golems are in
  range, and why they leave it alone if they do.
- `/tally groups`: all groups for signs. With a name behind it, what is in that group or item tag.
- `/tally reload`: reads `config/tally.json` again. `/reload` does too.

## Settings

`config/tally.json`, made on first start. If a value in it can't be used, that setting keeps its default and the server
log says which one it is. A file that can't be read at all is left as it is.

| Setting | Default | |
|---|---|---|
| `enabled` | `true` | Off: golems behave as in the unmodded game. |
| `searchRadius` | `32` | How far from itself a golem works, sideways (1 to 64). |
| `verticalSearchRadius` | `8` | The same up and down (1 to 32). |
| `interactionTicks` | `20` | How long a golem spends at a chest, in ticks: 20 are one second, 60 are the unmodded game's three (10 to 60). |
| `speedMultiplier` | `2.0` | How fast golems walk compared to the unmodded game; 1.0 is its own speed (0.5 to 4.0). |
| `carryAmount` | `0` | Items per trip; 0 is a full stack. |
| `reachHeight` | `4` | How many chests high a golem reaches (1 to 8). |
| `settleTicks` | `40` | How long a copper chest has to be undisturbed before golems take part of a stack, so they don't run for every single item from a hopper. Full stacks go at once. |
| `barrels` | `SIGNED` | Barrels golems put into: `SIGNED` (only with a rule), `ALL` or `NONE`. |
| `signRules` | `true` | Whether signs count at all. |
| `signFeedback` | `true` | The line above the hotbar after editing a sign. |
| `signColors` | `true` | Coloured lines. |
| `workingColor`, `notUnderstoodColor` | `#005A10`, `#9E0000` | The colours on pale wood (oak, birch, cherry, pale oak, bamboo). |
| `workingColorOnDarkWood`, `notUnderstoodColorOnDarkWood` | `#5CFF5C`, `#FF7A6B` | The colours on every other wood. |
| `ignoredWords` | `all`, `any`, `other`... | Words that mean nothing in a rule. |
| `aliases` | `food`, `tools`, `ores`... | Your own words and groups, and the rules they stand for. |

An alias is a list of rules, written as on a sign, but it can't use other aliases. The log names rules that match no
item. It works as a word and with a `#`: `Snacks`, `#snacks`.

```json
"aliases": {
    "snacks": ["cookie", "=apple", "#c:foods/berry"],
    "building": ["#minecraft:planks", "bricks", "-nether"]
}
```

The [built-in groups](#groups) are not in this file, so a new version of Tally brings new ones to every server. An
alias of the same name changes one:

```json
"aliases": {
    "spruce": ["#spruce", "spruce leaves"],
    "valuables": ["diamond", "emerald"],
    "junk": ["rotten flesh", "poisonous potato"],
    "copper": []
}
```

- `#spruce` now has leaves too: inside an alias, `#spruce` is still the built-in group. Where an item tag has the same
  name, `#` inside an alias is the tag, and `#tally:copper` the group.
- `#valuables` is replaced.
- `#copper` is switched off, so it is the item tag again. Without such a tag the line isn't understood.
- The words that came with Tally in this file count as yours only once you change them.

## Good to know

- Rules use item ids and the game's English names, whatever language players use.
- Locked chests and loot chests nobody has opened yet are left alone.
- If a golem holds something that no longer has a place to go, it brings it back to a copper chest.
- The higher speed applies to every copper golem while Tally is on, and is never saved with it.
- Chests in chunks that aren't loaded aren't part of the memory.

## How it behaves (not an issue)

- A chest without a sign that already holds an item comes before any sign that doesn't name exactly that item, `#Dump`
  and `*` included.
- A sign on which no word is known, misspelt ones included, counts as no sign.
- While a hopper keeps feeding a copper chest, golems take partial stacks after five times `settleTicks`.
- A chest whose lid was blocked is noticed up to 10 seconds after it is free again.
- `/tally info` needs the crosshair on the chest, not on its sign.
- If the server crashes between saving chunks and golems, the stack a golem was carrying can be doubled or lost, as in
  the unmodded game.
- A golem in a boat or minecart sorts only between chests right beside it and carries nothing to another stop.

## Testing

Version 0.1.4+26.4 was tested with Minecraft 26.4, Fabric Loader 0.20.1 and Fabric API 0.169.2+26.4:

- 70 unit tests of the rule language, the groups with the game's real items and tags, the order of chests, settings and
  sign colours;
- 58 game tests with real golems, chests and signs on a test server;
- an unmodded client on a dedicated server with Tally: sorting with a `#spruce` chest, sign colours, `/tally groups`;
- a scripted client with Tally on that server: 21 checks of the sign helper and the sign colours.

A client with Tally on a server without it, single player, Lithium 0.27.1 beside Tally, Minecraft 26.4.1 and the server
load were tried with 0.1.3 and not again since: 40 golems among 600 chests with items coming in all the time took 0.7 ms
of each tick on a desktop computer, and unmodded golems in the same place 2.1 ms.

Not tested: sounds, long play, taking the mod out of a world, other mods beside it apart from Lithium, and proxy
servers.

## Building from source

`./gradlew build` with Java 25 puts the jar and a sources jar in `build/libs`. The unit tests run with it.

- `./gradlew runGameTest` runs the game tests on a server of their own.
- `qa/` has the scripts for a test server and a client on a virtual display (Linux, see the top of each script).
- `python3 art/draw_icon.py` draws the icon again.

How Tally works inside is in [docs/DESIGN.md](docs/DESIGN.md), what changed in [CHANGELOG.md](CHANGELOG.md).

## Licence

MIT, code and art alike, see [LICENSE](LICENSE).
