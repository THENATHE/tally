<img src="src/main/resources/assets/tally/icon.png" alt="A copper golem bringing a block to a chest with a sign" width="128">

# Tally

Copper golems that know what is in every chest around them, for Minecraft 26.4 (Fabric). They share one memory of the
chests in their area, walk straight to the right one with a whole stack, and follow rules you write on signs or keep
in a ledger.

Only the server needs Tally. Players join with an unmodded game and see all of it, and it works the same in single
player. Installed on a client too, it adds a helper for writing the signs.

What has been tested and what hasn't is listed [below](#testing). Please report problems under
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
- **Or ledgers decide.** Put a [copper ledger](#copper-ledgers) in a chest and golems bring what is on its list.

It adds no blocks and no resource pack. Its one item, the copper ledger, is an ordinary book to an unmodded game.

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
place. If you would sooner click items than write them, use a [copper ledger](#copper-ledgers).

## How sorting works

Golems take from copper chests, as in the unmodded game, and put into chests, trapped chests and barrels with a sign or
a ledger. Each item goes to the first of these with room:

1. a chest whose sign or ledger names exactly that item;
2. a chest without a rule that already holds the item;
3. a chest whose sign fits the item by words, a tag or a group, the most specific sign first;
4. a `#Dump` chest, then a `*` chest;
5. an empty chest without a rule.

A signed chest never gets anything its sign doesn't ask for, unless a ledger in it does. A chest with only a ledger
also gets more of what it already holds. When a chest is full, items go to the next in line.
Between equals, a chest that already has the item wins, then the nearest.

## Signs

Put any kind of sign on the chest: on its side, on top, or hanging from it or beside it. Capitals and plurals don't
matter, and waxed signs work.

| Line | What the chest takes |
|---|---|
| `Spruce` | everything with "spruce" in its name |
| `Spruce Logs` | what fits all the words: spruce logs and stripped spruce logs |
| `Stone` | stone first of all, and everything else with "stone" in its name |
| `=Stone` or `"Stone"` | only stone |
| `minecraft:stone` or `m:stone` | only the item with that id. `m:` is [short for `minecraft:`](#namespaces) |
| `#spruce`, `#iron`, `#lights` | a group: everything made of spruce, of iron, or giving light. [All groups](#groups) |
| `#iron_tools` | what two groups have in common: tools of iron |
| `#iron_farm` | what an iron farm gives: iron ingots, poppies, and iron blocks |
| `#logs`, `#m:logs`, `#c:ingots` | an item tag |
| `#spruce stairs` | what is in the group and fits the word: only spruce stairs |
| `Food` | a word from the alias table in the settings |
| `Spruce -leaves` | spruce, but no leaves from this rule |
| `#iron -#armor` | everything of iron except armor |
| `-leaves` or `!leaves` | on its own line or after a comma: no leaves in this chest, whatever the rest says |
| `Sand, Gravel` | two rules on one line: sand and gravel |
| `#Dump` | whatever no other chest has or asks for, see below |
| `*` | the same, but after any `#Dump` chest |

A sign with only exclusions takes everything else, unless one of its other lines isn't understood: a misspelt word
next to `-leaves` doesn't turn the chest into a catch-all. Words such as "all" and "other" may be added and mean
nothing (`All other spruce` is `Spruce`), and frames like `[Logs]` or `- Logs -` and arrows like `-> Logs` are ignored.

### Several lines, several signs

All lines on a chest are one statement, front and back and on every sign the chest or its other half has. It makes no
difference how you spread it:

- **A new line is a comma.** Both start a new rule, and the chest takes what any of its rules asks for. `Sand` above
  `Gravel` is `Sand, Gravel`.
- **A space narrows.** Everything within one rule has to fit: `Spruce Logs` is not spruce and logs, but the logs of
  spruce.
- **Leaving things out** works for the whole chest when it stands on its own, on a line, behind a comma or on another
  sign. `#iron -#armor`, `#iron, -#armor` and `#iron` above `-#armor` are the same. Behind a space it counts only for
  the rule it is in, which matters once there are more: `#iron -#armor, #gold` still takes golden armor.
- **Too long for one line?** End the line with `_` and the rule goes on in the next: `#light_blue_` above `wool` is
  `#light_blue_wool`, `#iron_` above `-#armor` is `#iron -#armor`. This works on lines that follow each other on one
  side of a sign.

Every part is judged by itself. With `Iron, Blorp` the chest gets iron, and the line is red because of "Blorp".

### Groups

A `#` in front of a name means a group: `#spruce` is everything made of spruce, `#red` everything dyed red, `#lights`
everything that gives light. Tally brings the groups below, and every item tag of the game, of a data pack or of a mod
works the same way: `#planks`, `#logs`, `#stairs`, `#slabs`, `#walls`, `#fences`, `#doors`, `#signs`, `#wool`, `#beds`,
`#banners`, `#candles`, `#rails`, `#leaves`, `#saplings`, `#flowers`, `#crops`, `#seeds`, `#dyes`, `#ingots`, `#gems`,
`#potions`, `#buckets`, `#arrows`, `#tools` and many more.

- Names of several words can be written with underscores or spaces: `#dark_oak`, `#dark oak`. Singular and plural both
  work, except that `#stone` is what is made of stone and `#stones` is every kind of stone.
- **Two names make one.** `#iron_tools` is what `#iron` and `#tools` share, and so with any two groups or tags:
  `#gold_armor`, `#copper_doors`, `#spruce_stairs`, `#deepslate_ores`. If that finds nothing, `#raw_iron` or
  `#oak_leaves` is the item of that name, and one half may be a plain word, as in `#wooden_tools`.
- `#spruce stairs` and `#spruce #stairs` are only spruce stairs too. Words behind a space stay words, though:
  `#red wool` is all red things with "wool" in their name, stairs and slabs too, and `#red_wool` just the block.
- `-#planks` leaves a group out, like any other rule: `#spruce -#planks -#stairs`, `-#iron_armor`, `-#minecraft:logs`.
- Leaves and saplings are the tree, not made of its wood, so `#spruce` leaves them out while the word `Spruce` has them.
  They have tags of their own, and `#tree_parts` has both.
- Items of mods are found by their names and tags: a "Spruce Table" is in `#spruce`.
- `/tally groups` lists all groups, `/tally groups iron_farm` shows what is in one.

**Wood**

| Group | Items | What is in it |
|---|---|---|
| `#oak`, `#spruce`, `#birch`, `#jungle`, `#acacia`, `#dark_oak`, `#pale_oak`, `#mangrove`, `#cherry`, `#poplar`, `#bamboo`, `#crimson`, `#warped` | 16 to 20 each | everything made of that wood: logs, planks, stairs, slabs, fences, gates, doors, trapdoors, buttons, pressure plates, signs, shelves, boats |
| `#wooden` | 233 | everything made of any wood |
| `#wood` | 61 | logs, wood and planks of every kind |
| `#tree_parts` | 34 | leaves, saplings, roots and nether fungi |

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
| `#end_stone` | 5 | everything made of end stone |
| `#stones` | 156 | every kind of stone in the groups above, and dripstone |
| `#sandstone` | 10 | everything made of yellow sandstone |
| `#red_sandstone` | 10 | everything made of red sandstone |
| `#clay_bricks` | 5 | the red bricks, what is made of them, and the brick item |
| `#mud_bricks` | 4 | everything made of mud bricks |
| `#nether_bricks` | 12 | nether bricks and red nether bricks, what is made of them, and the item |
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

**Metals and gems**

| Group | Items | What is in it |
|---|---|---|
| `#iron` | 23 | everything of iron: ore, raw iron, ingots, blocks, tools, weapons, armor, doors, bars and chains |
| `#iron_ore` | 3 | iron ore and raw iron |
| `#iron_blocks` | 2 | blocks of iron and of raw iron |
| `#gold` (`#golden`) | 24 | everything of gold: ore, raw gold, ingots, blocks, tools, weapons, armor, golden food |
| `#gold_ore` | 4 | gold ore and raw gold |
| `#gold_blocks` | 2 | blocks of gold and of raw gold |
| `#diamond` | 16 | everything of diamond: ore, gems, blocks, tools, weapons and armor |
| `#netherite` | 17 | everything of netherite, ancient debris and the upgrade template too |
| `#emerald` | 4 | emeralds, their ore and blocks |
| `#lapis` | 4 | lapis lazuli, its ore and blocks |
| `#coal` | 5 | coal and charcoal, coal ore and blocks |
| `#copper_ore` | 3 | copper ore and raw copper |
| `#copper_blocks` | 9 | plain blocks of copper, however weathered, and of raw copper |
| `#redstone_material` | 4 | redstone dust, its ore and blocks |
| `#redstone_blocks` | 1 | blocks of redstone |

The parts of a metal come from the two names in one:

| | Items | What is in it |
|---|---|---|
| `#iron_tools` | 6 | axe, hoe, pickaxe, shovel, and sword and spear, which the tag `#tools` counts as tools |
| `#iron_weapons` | 2 | sword and spear; narrower than `#iron_tools`, so with both chests they go here |
| `#iron_armor` | 6 | helmet to boots, horse and nautilus armor |
| `#iron_ingots`, `#iron_nuggets` | 1 each | |

The same goes for gold, diamond, netherite and copper, as far as the items exist. The ores of diamond, emerald, lapis,
coal, redstone and quartz are `#diamond_ore` and so on, their blocks `#diamond_blocks`. Take away what you don't want:
`#iron -#armor -#ores`. What is only crafted with iron, such as buckets, shears and hoppers, isn't in `#iron`.

**Colours**

| Group | Items | What is in it |
|---|---|---|
| `#white`, `#light_gray`, `#gray`, `#black`, `#brown`, `#red`, `#orange`, `#yellow`, `#lime`, `#green`, `#cyan`, `#light_blue`, `#blue`, `#purple`, `#magenta`, `#pink` | 20 each | everything dyed in that colour, and the dye; `#grey` and `#light_grey` work too |
| `#colors` (`#colours`) | 320 | everything dyed, and all dyes |

**Kinds of block**

| Group | Items | What is in it |
|---|---|---|
| `#glass` | 35 | glass blocks and panes of every colour |
| `#panes` (`#glass_panes`) | 17 | glass panes |
| `#carpets` | 18 | carpets, moss carpets too |
| `#pressure_plates` | 17 | all pressure plates |
| `#shelves` | 13 | wooden shelves |
| `#torches` | 4 | all torches |
| `#lights` | 50 | torches, lanterns, candles, lamps, froglights and other light sources |
| `#minecarts` | 6 | all minecarts |
| `#coral` | 30 | coral, coral fans and coral blocks |
| `#heads` | 7 | mob heads and skulls |
| `#storage` | 47 | chests, barrels, shulker boxes, bundles and decorated pots |
| `#workstations` | 22 | crafting table, furnaces, anvils and other blocks to work at |
| `#metal_blocks` | 7 | blocks of iron, gold, copper and netherite, raw ones too |
| `#building` (`#building_blocks`) | 618 | blocks to build with: wood, stone, bricks, glass, concrete, wool, terracotta and their shapes |
| `#decoration` (`#decorations`) | 167 | carpets, candles, banners, beds, signs, pots, paintings, heads and the like |

**Sorting**

| Group | Items | What is in it |
|---|---|---|
| `#food` | 42 | everything to eat |
| `#raw_food` | 9 | raw meat and raw fish |
| `#cooked_food` | 8 | cooked meat, cooked fish and baked potatoes |
| `#fish` | 6 | fish, raw and cooked |
| `#farming` | 24 | crops, seeds, hoes and bone meal |
| `#plants` | 94 | flowers, saplings, leaves, mushrooms, vines, bushes, moss and water plants |
| `#mob_drops` (`#drops`) | 23 | what mobs drop: bones, string, gunpowder, leather, pearls... |
| `#ores` | 19 | ore blocks and ancient debris |
| `#raw_ores` (`#raw_materials`) | 3 | raw iron, copper and gold |
| `#metals` | 10 | ingots, nuggets and raw metals |
| `#minerals` | 38 | ores, raw metals, ingots, nuggets, gems, coal, redstone and lapis |
| `#valuables` | 25 | diamonds, emeralds, netherite and rare finds |
| `#weapons` | 22 | swords, spears, bows, arrows, trident, mace and shield |
| `#armor` (`#armour`) | 41 | armour for players, horses, wolves and nautiluses |
| `#redstone` | 72 | redstone, its components, buttons, pressure plates, bulbs and lightning rods |
| `#brewing` | 18 | potions, bottles, the brewing stand and ingredients |
| `#books` | 5 | books, written and enchanted ones too |
| `#discs` (`#music_discs`) | 24 | music discs |
| `#maps` | 18 | empty maps and all others |
| `#fireworks` | 2 | rockets and stars |
| `#patterns` (`#banner_patterns`) | 10 | banner patterns |
| `#sherds` (`#pottery_sherds`) | 23 | pottery sherds |
| `#templates` (`#smithing_templates`, `#armor_trims`) | 19 | smithing templates |
| `#spawn_eggs` | 89 | all spawn eggs |
| `#transport` | 51 | rails, minecarts, boats, saddle, harnesses, elytra and leads |
| `#nether` | 110 | what comes from the Nether |
| `#end` (`#the_end`) | 20 | what comes from the End |
| `#ocean` | 68 | prismarine, coral, sponges, sea plants, fish and sea treasure |

### Namespaces

A `#name` is the first of these that exists: your own alias, a group from the tables above, an item tag. In front of a
colon you can say whose name you mean, and then nothing else is looked at:

| Written | Means |
|---|---|
| `#m:stairs`, `#m:copper` | the game's own tag of that name. `m:` is short for `minecraft:`, which works too but takes up half a line |
| `#c:stones`, `#c:ingots/iron` | a common tag. `c` belongs to no mod: it is the namespace Fabric API and most mods share, so that all their ingots or ores end up in one tag |
| `#somemod:gears` | a tag of that mod |
| `#tally:stones` | Tally's group, even if you have an alias of that name |
| `m:stone`, `somemod:gear` | without a `#`, the item with that id |

- `#m:` and `#c:` never mean a Tally group. `#stones` is Tally's group with every kind of stone and everything made of
  it (156 items); `#c:stones` is the tag, with only the plain blocks of six stones.
- They never mean two names in one either: `#iron_tools` is iron and tools, `#m:iron_tools` would have to be a tag, and
  there is none.
- They work wherever a name does: `#spruce -#m:planks`, `-m:stone`, `=m:stone`, `#m:logs spruce`, in aliases, and for a
  name that goes on in the next line after a `_`.
- If a mod is really called `m`, its own items and tags come first, and `m:` is Minecraft for all other names. The
  server log says so.

These groups share their name with a tag and hold more than it does:

| Group | The tag |
|---|---|
| `#copper` | `#minecraft:copper` is only the eight full blocks |
| `#bricks` | `#c:bricks` is only the items brick, nether brick and resin brick |
| `#stones` | `#c:stones` has the plain blocks of six stones |
| `#end stone` | `#c:end_stones` is only the plain block |
| `#ice` | `#c:ice` has no slabs, stairs, walls or icicles |
| `#ores` | `#minecraft:ores` has no ancient debris |
| `#coal`, `#coals` | `#minecraft:coals` is only coal and charcoal |
| `#iron_ores`, `#gold_ores`, `#copper_ores` | `#minecraft:iron_ores` and so on have no raw metal |
| `#music discs` | `#c:music_discs` has no disc fragments |

`#stone` and `#cobblestone` used to find the tags `#c:stones` and `#c:cobblestones` as their singular. They are groups
now; the tags still go by their own names, `#cobblestones` and `#c:stones`.

Words without a `#` mean what they always did. `Food` and `#food` are the same, but a word also fits names: `Lights`
includes light blue wool and `Armor` the armor stand, `#lights` and `#armor` don't.

### Farms

`#<name>_farm` is what comes out of a farm, together with the blocks made of it, so one word on one chest does for the
whole farm: `#iron_farm` takes iron ingots, poppies and iron blocks. The lists follow what the game lets those mobs and
plants drop. Worn armor and tools of zombies and skeletons are left out.

**Mobs**

| Farm | Items | What it takes |
|---|---|---|
| `#iron_farm` | 3 | what iron golems drop, and iron blocks |
| `#gold_farm` (`#zombified_piglin_farm`) | 6 | what zombified piglins drop, and gold blocks |
| `#mob_farm` (`#monster_farm`) | 21 | what zombies, skeletons, creepers, spiders and witches drop, and its blocks |
| `#zombie_farm` (`#husk_farm`) | 7 | what zombies and husks drop, and iron blocks |
| `#skeleton_farm` (`#bone_farm`, `#stray_farm`) | 6 | what skeletons and strays drop, bone meal and bone blocks |
| `#creeper_farm` (`#gunpowder_farm`, `#music_disc_farm`) | 13 | gunpowder and the music discs of creepers |
| `#spider_farm` (`#string_farm`, `#cave_spider_farm`) | 2 | string and spider eyes |
| `#drowned_farm` (`#copper_farm`, `#trident_farm`) | 6 | copper, tridents, shells and rotten flesh, and copper blocks |
| `#witch_farm` (`#redstone_farm`, `#glowstone_farm`) | 9 | what witches drop, and blocks of redstone and glowstone |
| `#slime_farm` | 2 | slime balls and blocks |
| `#enderman_farm` (`#ender_farm`, `#pearl_farm`) | 1 | ender pearls |
| `#phantom_farm` | 1 | phantom membranes |
| `#raid_farm` (`#emerald_farm`, `#totem_farm`) | 18 | what raiders drop, witches included, and blocks of emerald, redstone and glowstone |
| `#guardian_farm` (`#prismarine_farm`) | 10 | prismarine shards and crystals, fish and wet sponges, and prismarine blocks |
| `#blaze_farm` | 2 | blaze rods and powder |
| `#wither_skeleton_farm` (`#wither_skull_farm`) | 7 | skulls, coal, bones and stone swords, and blocks of coal and bone |
| `#ghast_farm` | 3 | ghast tears, gunpowder and their music disc |
| `#magma_cube_farm` (`#magma_farm`, `#froglight_farm`) | 5 | magma cream and froglights, and magma blocks |
| `#hoglin_farm` | 3 | porkchops and leather |
| `#bartering_farm` (`#barter_farm`, `#piglin_farm`) | 21 | what piglins give for gold, and blocks of quartz and nether bricks |
| `#shulker_farm` | 1 | shulker shells |
| `#wither_farm` (`#nether_star_farm`) | 1 | nether stars |
| `#wither_rose_farm` | 1 | wither roses |
| `#breeze_farm` | 2 | breeze rods and wind charges |
| `#creaking_farm` (`#resin_farm`) | 2 | resin, and resin blocks |
| `#frostbite_farm` | 2 | ice balls and rotten flesh |

**Animals**

| Farm | Items | What it takes |
|---|---|---|
| `#cow_farm` (`#leather_farm`, `#mooshroom_farm`) | 3 | beef and leather |
| `#pig_farm` | 2 | porkchops |
| `#sheep_farm` (`#wool_farm`) | 18 | wool of every colour and mutton |
| `#chicken_farm` (`#egg_farm`, `#feather_farm`) | 6 | eggs, feathers and chicken |
| `#rabbit_farm` | 4 | rabbit, hides and feet |
| `#bee_farm` (`#honey_farm`, `#honeycomb_farm`) | 4 | honeycombs and honey, and their blocks |
| `#squid_farm` (`#ink_farm`, `#glow_squid_farm`) | 2 | ink sacs, glowing ones too |
| `#fish_farm` (`#cod_farm`, `#salmon_farm`) | 8 | fish, raw and cooked, bone meal and bone blocks |
| `#fishing_farm` | 23 | everything a fishing rod can catch |
| `#turtle_farm` (`#turtle_scute_farm`) | 3 | turtle scutes, eggs and seagrass |
| `#armadillo_farm` (`#armadillo_scute_farm`) | 1 | armadillo scutes |
| `#sniffer_farm` | 4 | what sniffers dig up, and the flowers it grows into |
| `#goat_farm` (`#goat_horn_farm`) | 1 | goat horns |

**Plants**

| Farm | Items | What it takes |
|---|---|---|
| `#crop_farm` (`#villager_farm`) | 9 | what villagers farm: wheat, carrots, potatoes, beetroot and their seeds, bread and hay |
| `#wheat_farm` | 3 | wheat, its seeds and hay |
| `#carrot_farm` | 1 | carrots |
| `#potato_farm` | 3 | potatoes, baked and poisonous ones too |
| `#beetroot_farm` | 2 | beetroot and its seeds |
| `#pumpkin_farm` | 3 | pumpkins, whole and carved, and their seeds |
| `#melon_farm` | 3 | melons, slices and seeds |
| `#sugar_cane_farm` (`#sugarcane_farm`, `#cane_farm`) | 1 | sugar cane |
| `#bamboo_farm` | 2 | bamboo and its blocks |
| `#cactus_farm` | 2 | cactus and its flowers |
| `#kelp_farm` | 3 | kelp, dried kelp and its blocks |
| `#nether_wart_farm` (`#wart_farm`) | 2 | nether wart and its blocks |
| `#berry_farm` (`#sweet_berry_farm`, `#glow_berry_farm`) | 2 | sweet berries and glow berries |
| `#cocoa_farm` (`#cocoa_bean_farm`) | 1 | cocoa beans |
| `#mushroom_farm` | 6 | mushrooms and the blocks of huge ones |
| `#chorus_farm` | 3 | chorus fruit and flowers |
| `#flower_farm` | 31 | flowers of every kind |
| `#vine_farm` | 3 | vines, weeping and twisting ones too |
| `#moss_farm` | 6 | moss and what grows on it |
| `#dripleaf_farm` | 2 | dripleaf |
| `#sea_pickle_farm` | 1 | sea pickles |
| `#bone_meal_farm` (`#bonemeal_farm`, `#compost_farm`) | 2 | bone meal and bone blocks |
| `#tree_farm` | 68 | logs, leaves and saplings of every tree, sticks and apples |
| `#oak_farm` | 8 | what oak trees give: logs, leaves, saplings, sticks and apples |
| `#spruce_farm`, `#birch_farm`, `#jungle_farm`, `#acacia_farm`, `#pale_oak_farm`, `#mangrove_farm`, `#cherry_farm` | 7 each | their logs, leaves and saplings, and sticks |
| `#dark_oak_farm` | 8 | what dark oak trees give: logs, leaves, saplings, sticks and apples |
| `#poplar_farm` | 9 | what poplar trees give: logs, leaves, saplings and sticks |
| `#fungus_farm` (`#nether_tree_farm`, `#crimson_farm`, `#warped_farm`) | 13 | stems, wart blocks and shroomlights of huge fungi, and the fungi |

**Blocks**

| Farm | Items | What it takes |
|---|---|---|
| `#cobblestone_farm` (`#cobble_farm`, `#stone_farm`) | 2 | cobblestone and stone |
| `#basalt_farm` | 1 | basalt |
| `#obsidian_farm` | 1 | obsidian |
| `#amethyst_farm` | 3 | amethyst shards and clusters, and amethyst blocks |
| `#dripstone_farm` | 2 | pointed dripstone and dripstone blocks |
| `#lava_farm` | 2 | lava buckets and empty ones |
| `#clay_farm` (`#mud_farm`) | 3 | clay and mud |
| `#snow_farm` (`#snow_golem_farm`) | 3 | snowballs, snow and snow blocks |
| `#ice_farm` | 3 | ice, packed and blue ice |
| `#sculk_farm` | 5 | sculk and all that grows on it |

A farm is narrow, so its chest comes before broader ones: with `#iron_farm` (3 items) and `#iron` (23) side by side,
ingots go to the farm's chest. That also goes for the big farms: `#mob_farm` (21) comes before `#iron` too, because
zombies drop iron. `#mob_farm -#iron` leaves iron to others.

Is something missing from a farm? Change it in the [settings](#settings), here with iron nuggets added:

```json
"aliases": {
    "iron_farm": ["#iron_farm", "=iron nugget"]
}
```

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

When several signs ask for the same item, these decide, one after the other:

1. The rule that names the item itself: `Stone` for stone, `=Stone`, `minecraft:stone`.
2. Of all other rules, the one that matches fewer items. It makes no difference whether it is made of words, a group or
   an item tag. `Tulip` (4 items) beats `#small_flowers`, and `#wool` (16) beats a word that fits 40 items.
3. `#Dump`.
4. `*`, and signs with only exclusions.

If two rules match equally many, the chest that already has the item wins, then the nearest one, and at the same
distance always the same one: the lower, then the one further north, then further west. Nothing is left to chance, and a
restart changes nothing.

Two examples:

- Spruce stairs, with one chest for `#stairs` (102 items) and one for `#spruce` (18), go to `#spruce`. When that is
  full, they go to `#stairs`.
- An iron pickaxe, with `#tools` (51) and `#iron` (23), goes to `#iron`. If it should go with the tools, write
  `#iron -#tools` on the iron chest. `#iron_tools` (6) beats both.

What is counted is the single rule that fits, not the whole sign: `Sand` stays just as narrow with ten other lines
beside it. What the sign leaves out isn't counted, so `Spruce -leaves` is more specific than `Spruce`, also with
`-leaves` on its own line. Items of mods count too, so the numbers can differ from those above. `/tally groups <name>`
tells them.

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

## Copper ledgers

![A copper ledger in a chest, with its list in the tooltip](docs/images/ledger.png)

A copper ledger is a list of items that lies in a chest. Golems bring what is on it, as if a sign on the chest named
every one. Use ledgers instead of signs or together with them; an unmodded client can do all of it.

**Make one** from a book with eight copper ingots around it.

**Fill it.** Right-click with the ledger in your hand, or on it in your inventory or in a chest. Click items in your
inventory to put them on the list, click entries to take them off. Nothing is used up, and up to 54 items fit.

**Or without opening it:** take the ledger on the cursor and left-click items in any inventory or chest. Each click
adds the item or takes it off. A right-click swaps the two as usual.

**Put it in a chest,** trapped chest or barrel:

- Several ledgers in one chest add up, in both halves of a double chest too.
- With signs on the chest they make one rule. What a sign leaves out (`-#armor`) counts for the list as well.
- With only a ledger, the chest still gets more of what it already holds, but it no longer counts as an empty chest.
- Golems never carry ledgers off.

**Name it on an anvil** with a `#` in front and the name counts as a sign: `#spruce`, `#iron -#armor`. Any other name is
just a label.

**Clear it** in a grindstone, or put it in a crafting grid to get the book back. The copper is not returned.

Good to know:

- An entry stands for the kind of item: a potion means all potions, an enchanted book all enchanted books.
- In creative mode's own inventory a ledger can only be moved, because the game doesn't tell the server about clicks
  there. It opens in your hand and in the screen of a chest.
- In an ender chest or an opened shulker box a right-click picks the ledger up. A ledger in a shulker box in a chest
  doesn't count for that chest.
- With Vanilla+ Features on the server, opening shulker boxes and ledgers from the inventory work side by side.
- To the game a ledger is an enchanted book, so a chiseled bookshelf takes it. An anvil only names it and puts no
  enchantments on it.
- Without Tally a ledger is a book that does nothing, and its list stays on it.

The idea is from [Copper Ledgers](https://modrinth.com/mod/copper_ledgers) by dmendio. No code or art was taken from it,
and the two mods don't know each other's ledgers.

## The sign helper (optional)

![The sign edit screen with the helper's preview and suggestions](docs/images/sign-helper.png)

With Tally on the client as well, the edit screen of a sign on a chest golems sort into also shows:

- suggestions for the line you are typing (Tab or click takes one), with how many items each would match;
- what golems make of each line, with item icons, and what the whole chest would accept, other signs and ledgers
  included;
- which of those items would go to a more exact chest nearby first;
- how much room is left on the line, since the game ignores typing past the edge without saying so;
- a short list of the rules, and a button that turns the helper off (kept in `config/tally-client.json`).

After a `#` it suggests groups first, with a line on what is in them, then names made of two (`#iron_tools`), then item
tags. After `m:` or `#m:` it completes the game's items and tags in the short form. All numbers are without what is left
out. It uses the server's groups, aliases and settings. On a server without Tally the helper stays away and signs are
edited as usual.

## Commands

For operators:

- `/tally info`: what the golems know about the chest you are looking at, what its signs mean and its ledgers add, how
  many golems are in range, and why they leave it alone if they do. For a ledger in a copper chest it says that it
  does nothing there.
- `/tally groups`: all groups for signs. With a name behind it, what is in that group or item tag, or in a name made of
  two such as `iron_tools`. `/tally groups m:copper` shows the tag.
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
| `barrels` | `SIGNED` | Barrels golems put into: `SIGNED` (only with a rule, on a sign or in a ledger), `ALL` or `NONE`. |
| `signRules` | `true` | Whether signs count at all. Ledgers work either way. |
| `ledgers` | `true` | Whether copper ledgers count and can be made and edited. While it is off, existing ledgers change nothing and stay as they are. The recipe follows at the next `/reload`. |
| `ledgerSize` | `54` | How many items fit on one ledger (1 to 54). |
| `ledgerQuickAdd` | `true` | Adding and removing items with the ledger on the cursor. |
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
- With `ledgers` off, the ledgers that exist change nothing and are left as they are: a chest sorts as if the ledger
  weren't in it, golems don't carry it, and it can't be edited or cleared. Set it back to `true` and they count as
  before. With `enabled` off, golems are the game's own, to which a ledger is a book like any other.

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

Version 1.1.0+26.4 was tested with Minecraft 26.4, Fabric Loader 0.20.1 and Fabric API 0.169.2+26.4:

- 109 unit tests of the rule language, groups, ledgers, the order of chests, settings and sign colours;
- 81 game tests with real golems, chests, signs and ledgers, also with Lithium 0.27.1 and on Minecraft 26.4.1. One
  sends every kind of click to every slot of a ledger's screen without an item moving, another names a ledger at an
  anvil and finds that the anvil does nothing else with it, and a third runs a golem with `ledgers` off;
- an unmodded client on a dedicated server: crafting, filling, using and clearing ledgers, also beside Vanilla+
  Features 1.3.3;
- scripted clients with Tally on that server (12 checks) and in single player (5 checks). These client runs were made
  before the last fixes and not repeated;
- a world with ledgers opened without Tally and again with it: nothing lost;
- a settings file from before 1.1.0: not changed.

The server load was measured with 0.1.3 and not again since: 40 golems among 600 chests with items coming in all the
time took 0.7 ms of each tick on a desktop computer, and unmodded golems in the same place 2.1 ms.

Not tested: sounds, long play, naming a ledger at an anvil by hand (a game test does it with a client's packets), other
mods beside it apart from Lithium and Vanilla+ Features, and proxy servers.

## Building from source

`./gradlew build` with Java 25 puts the jar and a sources jar in `build/libs`. The unit tests run with it.

- `./gradlew runGameTest` runs the game tests on a server of their own.
- `qa/` has the scripts for a test server and a client on a virtual display (Linux, see the top of each script).
- `python3 art/draw_icon.py` draws the icon again.

How Tally works inside is in [docs/DESIGN.md](docs/DESIGN.md), what changed in [CHANGELOG.md](CHANGELOG.md).

## Licence

MIT, code and art alike, see [LICENSE](LICENSE).
