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
| `#logs`, `#c:ingots` | an item tag |
| `Food` | a group from the alias table |
| `Spruce -leaves` | spruce, but no leaves from this line |
| `-leaves` or `!leaves` | on its own line: no leaves in this chest, whatever the other lines say |
| `Sand, Gravel` | two rules on one line |
| `#Dump` | whatever no other chest has or asks for, see below |
| `*` | the same, but after any `#Dump` chest |

A sign with only exclusions takes everything else, unless one of its other lines isn't understood: a misspelt word
next to `-leaves` doesn't turn the chest into a catch-all. Words such as "all" and "other" may be added and mean
nothing (`All other spruce` is `Spruce`), and frames like `[Logs]` or `- Logs -` and arrows like `-> Logs` are ignored.

### Example: three spruce chests

| Sign | Gets |
|---|---|
| `Spruce Logs` | spruce logs and stripped spruce logs |
| `Spruce Planks` | spruce planks |
| `Spruce` | every other spruce item |

Nothing has to be put into the chests first. The third chest leaves logs and planks to the others because their signs
are more specific; if the log chest fills up, logs go to the third one.

### What is more specific

1. The rule that names the item itself: `Stone` for stone, `=Stone`, `minecraft:stone`.
2. Of all other rules, the one that matches fewer items, whether it is made of words, tags or a group. `Tulip` (4 items)
   beats `#small_flowers`, and `#wool` (16) beats a word that fits 40 items.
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

It uses the server's aliases and settings. On a server without Tally the helper stays away and signs are edited as
usual.

## Commands

For operators:

- `/tally info`: what the golems know about the chest you are looking at, what its signs mean, how many golems are in
  range, and why they leave it alone if they do.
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
| `aliases` | `food`, `tools`, `ores`... | Your own words and the rules they stand for. |

An alias is a list of rules, written as on a sign, but it can't use other aliases. The log names rules that match no
item.

```json
"aliases": {
    "snacks": ["cookie", "=apple", "#c:foods/berry"],
    "building": ["#minecraft:planks", "bricks", "-nether"]
}
```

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

Version 0.1.3+26.4 was tested with Minecraft 26.4, Fabric Loader 0.20.1 and Fabric API 0.169.2+26.4:

- 53 unit tests of the rule language, the order of chests, settings and sign colours;
- 54 game tests with real golems, chests and signs on a test server, also with Lithium 0.27.1 and on Minecraft 26.4.1;
- an unmodded client on a dedicated server with Tally: sorting, sign colours, and editing a sign;
- a scripted client with Tally: 16 checks of the sign helper and the sign colours on a server with Tally, 7 on a server
  without it, and 4 in single player;
- server load, on a desktop computer: 40 golems among 600 chests with items coming in all the time took 0.7 ms of each
  tick, and unmodded golems in the same place 2.1 ms.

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
