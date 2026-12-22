# Changelog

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
