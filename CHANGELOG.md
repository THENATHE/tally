# Changelog

## 0.1.0+26.4 - 2026-12-21

First version, for Minecraft 26.4 with Fabric Loader 0.20.1 and Fabric API 0.169.2+26.4.

- Copper golems share a memory of every chest in their area and walk straight to the right one.
- Golems carry whole stacks, reach four chests high, and open a chest only to move something.
- Golems walk twice as fast and spend one second at a chest, both adjustable (`speedMultiplier`, `interactionTicks`).
- Signs on chests decide what goes in: words, tags, groups, exclusions and a catch-all, the most specific sign first.
- Lines that work turn green on the sign and lines that don't turn red, for every player.
- `/tally info`, `/tally reload` and `config/tally.json`.
- Installed on a client too, a helper on the sign edit screen with suggestions and a preview.
