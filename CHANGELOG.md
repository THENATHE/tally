# Changelog

## 1.1.0+26.4 - 2026-12-30

- Copper ledgers: a book with eight copper ingots around it makes a list of up to 54 items. In a chest, golems bring
  what is on it, as if a sign on the chest named every one. Several in one chest add up, and with signs they make one
  rule, exclusions included. Unmodded clients can do all of it.
- Right-click a ledger to edit it, in your hand, in your inventory or in a chest. Items you click go on the list, entries
  you click come off it; nothing is used up. With the ledger on the cursor, left-clicking an item adds or removes it.
- Items that aren't listed behave as before: a chest with only a ledger still takes more of what it holds.
- A ledger whose name starts with `#`, given on an anvil, counts as a sign: `#spruce`, `#iron -#armor`.
- A grindstone clears the list, and a crafting grid turns the ledger back into a book.
- An anvil only names a ledger. It doesn't put a book's enchantments on one, and a ledger isn't used up for something
  else.
- Golems never carry ledgers off, out of copper chests neither.
- `/tally info` says what the ledgers in a chest add, and that they say nothing in a copper chest. The sign helper
  counts them in.
- Settings `ledgers`, `ledgerSize` and `ledgerQuickAdd`. Existing files aren't touched; without them the defaults apply.
- With `ledgers` off, the ledgers that exist change nothing and stay as they are: a chest sorts as if the ledger weren't
  in it, golems don't carry it, and it can't be edited or cleared. Switched on again, they count as before.
- Beside Vanilla+ Features, which has clicks of its own for shulker boxes, each mod keeps to its own items.

The idea is from [Copper Ledgers](https://modrinth.com/mod/copper_ledgers) by dmendio. No code or art was taken from it.

## 1.0.0+26.4 - 2026-12-23

- `m:` is short for `minecraft:` on signs, in aliases and in `/tally groups`: `#m:planks`, `m:stone`, `-#m:logs`. It
  means exactly what the long form does and leaves more room on a line. If a mod is really called `m`, its own names
  come first.
- The sign helper completes items and tags after `m:`, and the list of rules mentions it.
- The README explains namespaces, and how `#stones` differs from `#c:stones`.
- What signs written for 0.1.5 mean hasn't changed.

This is the first public version since 0.1.3. 0.1.4 and 0.1.5 were never published; what they brought is listed below.

## 0.1.5+26.4 - 2026-12-22

- Groups for metals and gems: `#iron`, `#gold`, `#diamond`, `#netherite`, `#emerald`, `#lapis`, `#coal` and
  `#redstone_material`, with ore, raw metal, blocks, tools and armor. `#iron_ore` and `#iron_blocks` are parts of them.
- Two names make one: `#iron_tools` is what `#iron` and `#tools` share, and so with any groups or item tags, such as
  `#gold_armor`, `#copper_doors` or `#deepslate_ores`.
- Groups for farms: `#iron_farm` takes iron ingots, poppies and iron blocks. There are 83, for mobs, animals, plants and
  blocks, each with the blocks made of what it gives.
- `#iron -#armor` works, as does leaving out any group, tag or name made of two, on the same line, behind a comma or on
  another line or sign.
- A line that ends with `_` goes on in the next: `#light_blue_` above `wool`.
- A line with a part that isn't understood still works for the rest of it, as it always did on separate lines: `Iron,
  Blorp` takes iron. The line stays red. Before, a sign with nothing but such a line had no rule.
- Between chests that are equal in everything, distance included, golems now always choose the same one, also after a
  restart.
- `#coal`, `#iron_ore`, `#gold_ore` and `#copper_ore` used to be item tags and are groups now, with everything the tag
  has and more: coal ore and blocks, raw metal. `#minecraft:coals` and `#minecraft:iron_ores` still are the tags. Words
  without a `#` mean what they did.
- The sign helper suggests the new names, writes them with underscores, shows a rule over two lines as one, and counts
  without what is left out.

## 0.1.4+26.4 - 2026-12-22

- Groups for signs: `#spruce` is everything made of spruce, `#stone` everything made of stone, `#red` everything dyed
  red, and `#glass`, `#lights`, `#ores`, `#nether`, `#building`, `#mob drops`... There are 105 of them, listed in the
  README and by `/tally groups`. Before, `#spruce` wasn't understood, and the sign helper turned it into `#spruce_logs`.
- Names of several words may be written with spaces after a `#`: `#dark oak`, `#small flowers`.
- `#spruce stairs` or `#spruce #stairs` is only spruce stairs.
- Your aliases work with a `#` too, and one with the name of a built-in group changes or switches off that group. New
  groups reach servers with an older settings file; the file isn't touched.
- The sign helper suggests groups first and says what is in them. Tab no longer replaces a group that is already written
  out.
- `/tally groups` lists the groups, `/tally groups <name>` shows what one contains.
- `#stone`, `#cobblestone`, `#end stone`, `#copper`, `#bricks`, `#stones`, `#ice`, `#ores` and `#music discs` used to be
  item tags and are groups now. `#c:stones`, `#minecraft:copper` and so on still are the tags. Words without a `#` mean
  exactly what they did.

## 0.1.3+26.4 - 2026-12-22

- Faster in large halls. With 600 chests, half of them signed, and 81 kinds of items waiting, a golem works out its
  next trip in about 0.8 ms instead of 2.2, and in 1 ms instead of 18 while 40 other trips are under way.
- Many signs that nobody has read yet, as when a storage hall loads, are now read over several ticks. Lines may get
  their colours a moment after the sign appears.
- Fixed: an exception while golems plan or move, from a clash with another mod for instance, could stop the server. It
  now ends in the log, the golem pauses for ten seconds, and no item is lost or doubled.
- Fixed: a single wrong value in `config/tally.json` made the server use the defaults for all settings. Now only that
  setting falls back, and the log names it. Settings that don't exist, numbers out of range and aliases that match no
  item are named too. The file is never changed.
- Fixed: "the" on a sign wasn't ignored. `The spruce` was not understood, and `The misc` asked for lily of the valley
  and Heart of the Sea.
- Fixed: `-> Logs` was read as "everything but logs". Arrows are now decoration.
- Fixed: looking for a chest could load a chunk again that was just being unloaded.
- If another mod replaces what copper golems do, Tally says so in the log instead of crashing when a golem loads.
- `/tally info` says why golems leave a chest or barrel alone, and whether Tally is switched off.

## 0.1.2+26.4 - 2026-12-21

- Changed: `#Dump` no longer goes ahead of a chest without a sign that already holds the item. The order is now: signs
  that name the item, chests that already hold it, signs that fit it by words, tags or groups, `#Dump`, `*`, and empty
  chests without a sign.
- The sign helper, the line above the hotbar and `/tally info` describe `#Dump` accordingly.
- New: an icon for mod lists.

## 0.1.1+26.4 - 2026-12-21

- New: `#Dump` on a sign makes a chest the place for everything no other sign asks for, ahead of chests without a sign.
  When it is full, items go where they went before. The sign helper knows it too.
- Changed: of two rules that both fit an item, the one that matches fewer items now always wins, whether it is a word, a
  tag or a group. `Tulip` used to lose to `#small_flowers`. Exact names still come first. Existing signs may trade
  places where a group or large tag was narrower than a word.
- Fixed: editing a sign with very long lines, which takes a modified client, could cost the server about 90 ms. It now
  takes less than 1 ms. Lines over 384 characters, which only commands can write, are not read as rules.
- The README describes the remaining peculiarities under "How it behaves".

## 0.1.0+26.4 - 2026-12-21

First version, for Minecraft 26.4 with Fabric Loader 0.20.1 and Fabric API 0.169.2+26.4.

- Copper golems share a memory of every chest in their area and walk straight to the right one.
- Golems carry whole stacks, reach four chests high, and open a chest only to move something.
- Golems walk twice as fast and spend one second at a chest, both adjustable (`speedMultiplier`, `interactionTicks`).
- Signs on chests decide what goes in: words, tags, groups, exclusions and a catch-all, the most specific sign first.
- Lines that work turn green on the sign and lines that don't turn red, for every player.
- `/tally info`, `/tally reload` and `config/tally.json`.
- Installed on a client too, a helper on the sign edit screen with suggestions and a preview.
