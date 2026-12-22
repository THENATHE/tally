# How Tally works

Everything about golems runs on the server. The client source set holds the sign helper and nothing else.

## The index

`StorageIndex`, one per level, holds every loaded chest, copper chest, barrel and sign, grouped by chunk. It lives in
memory only and is built from what the game loads, so there is nothing to save, migrate or clean up.

Nothing scans the world or polls containers. The index hears about changes:

| What happened | How the index knows |
|---|---|
| A chunk loads or unloads | Fabric's chunk events |
| A chest or sign is placed or broken | Fabric's block entity events |
| Contents, sign text or a lock change | `BlockEntityMixin` on `setChanged()`, which anything that alters a container has to call for the game to save it |
| Double chests join or part, copper ages | `BlockEntityMixin` on `setBlockState` |
| Settings, aliases or tags are reloaded | `StorageIndex.rulesChanged` |

A change only marks the entry stale and raises its chunk's revision. The contents are read when a golem next plans, at
most 256 chests a tick over all golems; if that runs out, the golem plans again next check. A hopper line costs a few
field writes per item, however long it runs.

An idle golem looks every 20 to 30 ticks whether the revision near it has moved, which is one map lookup per chunk in
range. It plans only if it has, or every 200 ticks for things that raise no revision, such as a cat leaving a lid.

A chest at the edge of the loaded area is not used until all four neighbouring chunks are known. Its sign may be in one
of them, and treating it as unsigned would undo the player's sorting.

## Trips and claims

`HaulPlanner` picks the largest load in the nearest copper chest that has a destination with room. `SortingBehavior`
checks the way to both chests before the first step and claims the trip. `Claims` makes the others count it as done:
items spoken for are not available, and room spoken for is not free. Hence two golems never walk for one stack or one
last slot. A claim is renewed every tick and runs out after 100, which covers golems that die or unload.

`SortingBehavior` takes the place of the unmodded behaviour through one constructor call (`CopperGolemAiMixin`) and
extends it, so `enabled: false` hands golems back to the original code. A trip still under way ends at that moment.

Copper chests are left to settle for `settleTicks` before a partial stack is taken, or at most five times that if they
never come to rest.

## Pace

`GolemSpeed` gives every copper golem a transient attribute modifier when it loads and again after a reload. Transient
modifiers aren't saved, so taking the mod out leaves nothing behind. The game applies a mob's speed attribute twice on
the ground, which makes the real speed go with its square; the modifier is therefore the square root of
`speedMultiplier`.

Unmodded clients play a fixed three-second animation at a chest: the golem leans in, and after 15 ticks twists sideways
to rummage. Cut off at one second it would snap out of the twist. For visits under 30 ticks the server therefore ends
the pose at tick 15, while the golem is still leaning in, and it stands at the chest until the lid closes. A visit is
never shorter than 10 ticks, the time a lid takes to open. Items still move in the last tick of a visit.

## Why no items are lost

Items change place in two methods, `takeItems` and `putItems`. Each runs within one tick on the server thread and goes
through `ContainerTransfers`, which returns every item it removed or couldn't place. At any other moment an item is in
a chest or in the golem's hand, and the game already saves both, and drops what a golem holds when it dies (Tally
makes that drop certain).

Between planning and arriving anything may happen, so nothing planned is trusted:

- Every 20 ticks, and again before opening a lid, the trip is checked against the index.
- What to take is planned afresh in the tick it is taken, and whether the destination still accepts it is checked again
  in the tick it is put in.
- What doesn't fit stays in the hand and gets a new destination; without one it goes back to a copper chest.

## Which sign wins

`RuleCompiler` turns lines into a map from item to `Specificity`: a tier, then the number of items the rule matches,
fewer being better.

| Tier | Rule |
|---|---|
| `EXACT` | names this very item, by id or by its full name |
| `MATCHING` | words, tags and aliases |
| `DUMP` | `#Dump` |
| `ANYTHING` | `*`, or a sign with only exclusions and no line that isn't understood |

A sign that is no rule by itself, such as a label, is left out when the signs of a chest are put together.

An item takes the best rule on its chest. The count is that of the whole rule, less what the sign leaves out. A rule
that covers a part of what another covers thus always comes before it, unless the other one names the item. A word that
is also an alias is one rule that matches both. Equal counts are a tie, settled by which chest holds the item and which
is nearer.

`DestinationRanking` holds the order between signed and unsigned chests. An item is asked for if a chest in reach has an
`EXACT` or `MATCHING` rule for it, full or not. Dumps come before unsigned chests only for items that aren't asked for;
for the others they keep their place in the table, just above the catch-all.

`ItemVocabulary` keeps the items of every word and tag as bits, so combining them costs next to nothing, and the
compiler works out each distinct rule of a sign once. That matters because a modified client can put hundreds of rules
on a sign in one edit, `*,*,*` or `=a,=a,=a` for instance, and the server thread reads them. Reading an ordinary sign
for the first time, as after a chunk has loaded, takes about 0.04 ms; `RuleBook` then remembers it by its text.

Aliases can't use aliases, so the table can't loop. Names come from the game's `en_us.json` on both sides, so the
preview on a client in another language agrees with the server.

## Sign colours

Lines are coloured in the packet, not in the sign. `SignBlockEntityMixin` changes what `getUpdateTag` returns, which is
what players are sent; the block entity and the save keep the text as written. This was chosen over storing styled text
because:

- there is nothing to restore when a sign stops being a rule, a setting changes or the mod is removed;
- editing sends plain strings back, so colours can't build up or get into the rule text;
- it is ordinary styled text, which an unmodded client draws.

The dye and glow are sent unchanged, but a line's own colour is drawn over the dye.

The index remembers what each sign last looked like to players and sends the sign again only when that changes, at most
64 a tick. Pale and dark wood have separate colours since no single green can be read on both birch and dark oak.
Whether a golem is in range is not shown on the sign: golems wander, and the colour would flicker. `/tally info` tells.

## The helper

The server sends its aliases and ignored words to clients that say they understand the payload, and the client runs the
same `RuleBook` on them. When the screen opens the client asks for the signs of nearby chests; the server answers only
for a sign within reach and at most twice a second. A vanilla client is never sent any of it, and without the server's
settings the helper never appears.

## Two decisions kept in one place

- **May golems use this container?** `StorageCell.canBeUsed()`. Everything else sees chests through `StorageIndex.at`
  and `StorageIndex.near`, which leave out what it refuses. The answer is remembered until the container changes, so a
  reason that can change by itself has to call `StorageIndex.changed`.
- **What item is this stack, for sorting?** `StackKey.sortingItem()`. Signs, chests that already hold the item and
  other golems' claims are all matched against it. Counting and moving use the stack itself.

## Tests

- `./gradlew test`: the rule language, completions, destination order, settings and sign colours.
- `./gradlew runGameTest`: real golems and signs on a test server. `MishapGameTests` holds what goes wrong midway,
  `PaceGameTests` speed and the length of visits.
- `qa/`: `run_server.py` and `run_client.py` run a server and either an unmodded client (`--vanilla`) or one with the
  driver in `src/clientqa`, always on a virtual display.
