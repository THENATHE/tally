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
most 256 chests a tick over all golems. Signs are made into rules within a budget of their own, 64 ordinary signs a
tick, whether a golem plans or a chunk is sent to a player. If either runs out, the golem plans again two ticks later
and the sign goes out as written, to be coloured in one of the next ticks. A sign keeps its rule until its text or the
rules change. A hopper line costs a few field writes per item, however long it runs, and a change to any other block
entity three type checks.

All of this goes through `Tally.updateIndex`, which leaves the index to the server thread and catches exceptions.

An idle golem looks every 20 to 30 ticks whether the revision near it has moved, which is one map lookup per chunk in
range. It plans only if it has, or every 200 ticks for things that raise no revision, such as a cat leaving a lid.

A chest at the edge of the loaded area is not used until all four neighbouring chunks are known. Its sign may be in one
of them, and treating it as unsigned would undo the player's sorting.

## Trips and claims

`HaulPlanner` picks the largest load in the nearest copper chest that has a destination with room. `SortingBehavior`
checks the way to both chests before the first step and claims the trip. `Claims` makes the others count it as done:
items spoken for are not available, and room spoken for is not free. Hence two golems never walk for one stack or one
last slot. A claim is renewed every tick and runs out after 100, which covers golems that die or unload. Claims are
kept by chest as well as by golem, because a plan asks about them for every chest and every kind of item.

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
through `ContainerTransfers`, which keeps the count right at every step, even if something that listens to the chest
throws an exception. At any other moment an item is in
a chest or in the golem's hand, and the game already saves both, and drops what a golem holds when it dies (Tally
makes that drop certain).

Between planning and arriving anything may happen, so nothing planned is trusted:

- Every 20 ticks, and again before opening a lid, the trip is checked against the index.
- What to take is planned afresh in the tick it is taken, and whether the destination still accepts it is checked again
  in the tick it is put in.
- What doesn't fit stays in the hand and gets a new destination; without one it goes back to a copper chest.

## When something goes wrong

An exception in a hook, in the sign colours or in a golem's sorting is logged by `Faults`, at most once a minute, and
goes no further. The golem drops its trip and claim, keeps what it holds, and plans again after ten seconds.

`CopperGolemAiMixin` is the one hook that isn't required. A mod that rewrites the same method would otherwise crash the
server when the first golem loads; golems then do what that mod says, and Tally logs it.

Blocks are only looked up in loaded chunks. A chunk on its way out is still in the index for a moment, and asking the
game for a block in it would load it again.

`TallyConfig.fromJson` tries every setting by itself, so a mistake costs that setting and no other. A file that can't be
parsed leaves the settings as they were, or the defaults at start-up. Only a missing file is ever written.

## Which sign wins

`RuleCompiler` turns lines into a map from item to `Specificity`: a tier, then the number of items the rule matches,
fewer being better.

| Tier | Rule |
|---|---|
| `EXACT` | names this very item, by id or by its full name |
| `MATCHING` | words, tags and aliases |
| `DUMP` | `#Dump` |
| `ANYTHING` | `*`, or a sign with only exclusions and no line that isn't understood |

### One statement

All lines on a chest are compiled together, front, back and every sign on either half. A line break separates rules just
as a comma does, so `RuleCompiler` makes no difference between them, except that each line gets its own colour.
`ChestRule.isRule` is true as soon as any part is understood. A sign that is no rule by itself, such as a label, is left
out when the signs of a chest are put together.

An exclusion at the start of a line or behind a comma is a part of its own and applies to the chest. One behind a space
belongs to its rule.

`RuleCompiler.statements` joins a line that ends with an underscore to the next one, before anything else is read. An
underscore was free: names never end with one. `+` and `&` do turn up at the end of labels. The joining stops at an
empty line and at the end of a side: the back of a sign and other signs are pieces of their own to whoever reads them.

An item takes the best rule on its chest. The count is that of the whole rule, less what the sign leaves out. A rule
that covers a part of what another covers thus always comes before it, unless the other one names the item. A word that
is also an alias is one rule that matches both. Equal counts are a tie, settled by which chest holds the item, which is
nearer, and last by position (y, z, x). The last one matters only for equal distances. Without it the order of a hash
map would decide, which can change with a restart.

`DestinationRanking` holds the order between signed and unsigned chests: `EXACT` signs, unsigned chests that hold the
item, all other signs in the order of the table, empty unsigned chests. A ledger's list is `EXACT` too, see below.

`ItemVocabulary` keeps the items of every word and tag as bits, so combining them costs next to nothing, and the
compiler works out each distinct rule of a sign once. That matters because a modified client can put hundreds of rules
on a sign in one edit, `*,*,*` or `=a,=a,=a` for instance, and the server thread reads them. Reading an ordinary sign
for the first time, as after a chunk has loaded, takes about 0.04 ms; `RuleBook` then remembers it by its text, so signs
that say the same share one rule.

Aliases can't use aliases, and a group that comes across itself sees itself as empty, so neither can loop. Names come
from the game's `en_us.json` on both sides, so the preview on a client in another language agrees with the server.

### Groups

`#name` is looked up in one place, `RuleCompiler.named`. On a sign it is the first of these that has items, a name
written exactly going before one that only fits as a plural:

1. an alias the owner added or changed;
2. a built-in group;
3. an item tag;
4. an alias that came with Tally.

A name that is none of these may be made of two, `#iron_tools`. `RuleCompiler.pair` cuts it at each underscore, from the
right, and takes the items both halves share:

1. where both halves are groups, tags or the owner's aliases;
2. else, if the whole is the name of an item, that item. `#oak_leaves` is one, since leaves aren't in `#oak`;
3. else, where one half is a name and the other fits as words: `#wooden_tools`.

This comes last, so it never changes a name that means something already. With a space the words behind a group stay
words, as they were before; only if no item of the group has them are they tried as a name (`#iron weapons`), and not
behind a minus inside a rule. A catch-all alias is never a half. A group for a part is written out only where a pair
would miss something, as raw iron in `#iron_ore`.

A name with a namespace is only looked up as a tag, or as a group behind `tally:`, and never cut in two. `m:` stands for
`minecraft:`. It is resolved in two places, `RuleCompiler.fullTagName` and `positionById`, right before the lookup, so
everything after that sees the long form, and `NamespaceTest` compares the two for every tag and item of the game. A mod
with the id `m` is possible, so a name that exists under the real `m` goes first. Nothing written before 1.0.0 is
affected: `m:` was never understood. There is no `t:` for `tally:`. The groups are what a bare name finds anyway, and
another prefix is one more that a mod could have, and this one reads like "tag".

Farms are groups like any other. Their lists are plain items, taken from the loot tables of 26.4, because "what a farm
gives" can't be told from names. `MaterialsAndFarmsTest` checks that every one of them exists and that each product with
a storage block has it beside it, fishing aside.

The groups are in `tally/groups.json` in the jar, in the language of the aliases with two additions: `brick_*` is an id
with anything in place of the star, and the tags `#tally:is/block` and `#tally:is/edible` say what no tag does. They are
made of words, tags and exceptions rather than lists of items, so new items of the game and of mods fall into them.
Rules that match nothing are named in the log. `GroupsTest` compares every wood, colour and stone with patterns over the
game's real ids, which is where "dark oak" in `#oak` or a jungle pyramid map in `#jungle` would show.

Groups aren't written into the settings file, because every file already holds a copy of the alias table and would
never see a new one. For the same reason being in the file doesn't make an alias the owner's: `TallyConfig.ownAliases`
compares it with the table that came with Tally. That table hasn't changed since 0.1.0; if it ever does, the older one
has to be compared as well.

- Inside an alias a tag comes before a group, so aliases from before 0.1.4 keep their meaning. An alias can therefore
  extend the group it replaces: `"spruce": ["#spruce", "spruce leaves"]`.
- Words without a `#` never reach a group. A chest labelled `Valuables` or `Building` had no rule before, and would
  have got one with the update.
- A group that shares its name with a tag holds all of the tag, so signs that name it lose nothing. `#tools`, `#rails`
  and `#seeds` stay tags because the alias of that name means something else.
- `#junk` has no group: the alias `Junk` is a catch-all, and `#junk` is the same.

What a group holds is worked out once, when the rules are built; all of them together take about 3 ms. A sign with a
group is read as quickly as one with words. The server sends the groups to the helper with its aliases, about 33 KB once
per player with Tally, so both agree even if their versions differ.

## Ledgers

### The item

A ledger is an enchanted book without enchantments, marked by the compound `tally:ledger` in `minecraft:custom_data`,
which also holds the list as item ids. Name, green cover and description are components of the item. Clients need
nothing to show it, and without Tally it stays what it is, a harmless book in the save.

The item had to be one that nothing else acts on. Using an enchanted book does nothing on the client or the server, it
doesn't stack, no recipe takes it and no villager buys it. The others were worse:

- A plain book is an ingredient of bookshelves and more, and librarians buy it.
- A bundle would show icons, but only of real contents. The game hands those out on a right-click, also after the mod is
  gone, which would be free items.
- Writable and written books open their own screens on the client, and using a knowledge book uses it up.

A chiseled bookshelf takes it, and gives it back. An anvil would do more, since what lets it rename an enchanted book
also lets that book take up the enchantments of another, or be used up beside something that is renamed.
`AnvilMenuMixin` leaves no result when a ledger is in either slot and the second one isn't empty, so an anvil only
names a ledger. The grindstone pays experience for the enchantments of what goes in. Should a ledger carry any, from a
command or another mod, `Ledger.cleared` takes them off with the list; left on, every clearing would pay for them again.

An entry is a kind of item, like everything chests are matched by (`StackKey.sortingItem`): one potion stands for all.
Ids stay on the list when their mod is gone, and `/tally info` names them. An id longer than a line of a sign may be,
which only a command or a made-up client can write, stays on the list too and is left out of the rule.

### What it means

`StorageIndex.withRule` turns the list into lines of ids and compiles them with the signs of the chest. That makes a
listed item `EXACT`, lets exclusions work and adds ledgers up without any rule of its own. `RuleBook` remembers the
result by its text, so a list is read once until it changes. A chest whose rule comes only from lists isn't closed:
`Storage.takesOnlyByRule` is false, and what it holds already still goes in. A sign closes it as always, and so does a
ledger whose custom name starts with `#`, which is read as a line of a sign. Other names are labels.

`ContainerContents` keeps ledgers apart from the contents. So golems never see one as something to take, a ledger
attracts no other books, and a chest with one isn't empty. A ledger that somebody puts in a golem's hand goes to a copper
chest. Nothing looks for ledgers: they are found when a changed chest is read anyway, at the cost of one comparison a
stack.

### Why no items are lost

`LedgerMenu` is a chest screen to the client and nothing of the kind on the server. `clicked` is the one way a client can
act on a menu, and this one never calls the game's. It takes the slot from the click, changes the text on the ledger and
is done, so no click, however made up, moves anything. The entries are pictures that no code takes out. The client has
guessed otherwise and moved the item on its side; the game compares after every click and sends back what differs. The
offhand has no slot on that screen, so it is sent by hand.

The ledger is known by the stack object, not by its slot. If it leaves its container, the screen closes and nothing is
written. A removed entry leaves a gap until the screen is opened again, or the second half of a double-click would remove
the next one. `LedgerScreenGameTests` sends every kind of click with every button to every slot and compares the
inventory.

The clicks outside that screen are in `LedgerClicks`, before the game acts on them: right with an empty cursor on a
ledger opens it, left with a ledger on the cursor writes. Ledgers open in place only in the player's inventory and in
blocks, since the container of another mod may be a copy where writing is lost. In creative mode's own inventory the
client moves items by itself and the server never learns what is on the cursor, so neither click exists there.

### Switched off

With `ledgers` false, the ledgers that exist are neither read nor touched. `StorageIndex.withRule` leaves them out, and
`Storage.isEmpty` doesn't count them, so a chest sorts exactly as it would with that slot empty. `ContainerContents`
still keeps them apart from the contents, and that is what keeps golems from carrying them off meanwhile. No click
opens or writes one, the grindstone gives no result for one, and the recipes are gone. Nothing is rewritten, so
switching the setting on again brings everything back.

The recipes are in the jar's data pack behind the condition `tally:ledgers`, which reads the setting. They change with
`/reload`, not with `/tally reload`.

### Vanilla+ Features

It opens shulker boxes and ender chests from a slot, with the same right-click. The two never want the same one, and
Tally's hooks have the lower priority, so what the other mod takes never reaches them. Tally asks for nothing and doesn't
look whether the mod is there. [FOR-VANILLA-PLUS-FEATURES.md](FOR-VANILLA-PLUS-FEATURES.md) says what the other side
could add.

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

The server sends its aliases, groups and ignored words to clients that say they understand the payload, and the client
runs the same `RuleBook` on them. When the screen opens the client asks for the signs of nearby chests; the server
answers only for a sign within reach and at most twice a second, and adds what the ledgers in the sign's own chest say. A vanilla client is never sent any of it, and without
the server's settings the helper never appears.

## Two decisions kept in one place

- **May golems use this container?** `StorageCell.canBeUsed()`. Everything else sees chests through `StorageIndex.at`
  and `StorageIndex.near`, which leave out what it refuses. The answer is remembered until the container changes, so a
  reason that can change by itself has to call `StorageIndex.changed`.
- **What item is this stack, for sorting?** `StackKey.sortingItem()`. Signs, chests that already hold the item and
  other golems' claims are all matched against it. Counting and moving use the stack itself.

## Tests

- `./gradlew test`: the rule language, groups, namespaces, completions, destination order, settings, sign colours and
  the lists of ledgers.
- `./gradlew runGameTest`: real golems and signs on a test server. `MishapGameTests` holds what goes wrong midway,
  `PaceGameTests` speed and the length of visits, `RobustnessGameTests` failing chests, budgets and a crowded hall.
  `LedgerSortingGameTests` is what golems make of ledgers, `LedgerScreenGameTests` the clicks and packets of a client.
- `qa/`: `run_server.py` and `run_client.py` run a server and either an unmodded client (`--vanilla`) or one with the
  driver in `src/clientqa`, always on a virtual display.
