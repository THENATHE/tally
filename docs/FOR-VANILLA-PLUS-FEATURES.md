# Copper ledgers beside Vanilla+ Features

For whoever works on Vanilla+ Features next. It assumes nothing about [Tally](https://github.com/THENATHE/tally), a
mod that makes copper golems sort chests, except that it may be installed on the same server. Class and method names
are those of Vanilla+ Features 1.3.3+26.4 and Tally 1.1.0+26.4.

**In short:** the two already work together, nothing is lost and nothing has to change. What follows adds two comforts:
closing a ledger brings back the box or chest that was open, and the ledger's screen no longer says "Right-click to
open" on shulker boxes. It is one new class and four small edits, about 60 lines.

## What a ledger is

A copper ledger is a list of items that lies in a chest and tells golems what to bring there. It is a vanilla
`minecraft:enchanted_book` with no enchantments, a maximum stack of 1, and this in its components:

```
minecraft:custom_data = {"tally:ledger": {items: ["minecraft:iron_ingot", "minecraft:gold_ingot"]}}
```

A stack is a ledger if it is an enchanted book whose custom data has a compound named `tally:ledger`; `items` is missing
while the list is empty. That mark never changes. Nothing below needs it, because ledgers are recognised by their screen.

The list is edited on a screen of the vanilla type `generic_9x1` to `generic_9x6`. On the server it is the class
`com.thenathe.tally.ledger.LedgerMenu`, a direct subclass of `AbstractContainerMenu`. It overrides `clicked` and never
calls the original, so no click on it moves an item. Its upper slots show pictures of the listed items.

## Which clicks belong to whom

| Click, always `ContainerInput.PICKUP` | Goes to |
|---|---|
| Right, empty cursor, on a shulker box or ender chest | Vanilla+ Features, as before |
| Right, empty cursor, on a ledger in the player's inventory or a chest, barrel or other block | Tally: opens the list |
| Left, ledger on the cursor, on any item but another ledger | Tally: puts the item on the list or takes it off |
| Any click on the ledger's screen | Tally |
| Everything else | The game |

Using a ledger in the hand opens it too (`UseItemCallback`), unless another screen is open.

No click is claimed twice: one mod looks for boxes under an empty cursor, the other for ledgers. Should that ever
change, Vanilla+ Features goes first. Tally's mixins into `AbstractContainerMenu.clicked` and
`ServerGamePacketListenerImpl.handleContainerClick` have priority 1500, so the hooks of `ContainerClickMixin` and
`ServerGamePacketListenerMixin`, at the default 1000, run before them, and a cancelled click never gets to Tally.

`PortableOpening.interceptClick` is not called for clicks on the ledger's screen, as it hooks into the `clicked` that
the screen doesn't call. **Please keep it that way.** The shulker boxes among the pictures aren't real.

## What happens today with both installed

- Opening boxes and ender chests from any slot works as without Tally, and so do ledgers.
- With a box from the inventory open, a right-click on a ledger in the inventory part closes the box, which saves it, and
  opens the ledger. Closing the ledger then goes back to the game and not to the box. Edit 3 changes that.
- The same goes for a ledger that lies in a chest: closing it doesn't bring the chest back. Edit 3 covers it as well.
- On the ledger's screen, unmodded players read "Right-click to open" on shulker boxes, although a click there puts the
  box on the list. Edit 2 changes that.
- A ledger inside an opened box is picked up by a right-click, like any item. It can't be opened there: the contents of
  an opened box are written back when its screen closes, and opening the ledger closes it. With the ledger on the cursor,
  left-clicking items in the box works.
- `GrindstoneMenuMixin` replaces the grindstone's slots with ones that ask the originals first, so ledgers go in, and
  none of its operations takes a lone enchanted book without enchantments. Clearing a ledger works.

## The code

There is no dependency either way and no version to check. Without Tally no screen has that class name, and all of this
does nothing.

It was compiled against the sources of 1.3.3+26.4 for Java 25, without warnings, and points 1 to 4 below were gone through
with an unmodded client on a server with Tally 1.1.0+26.4 and the 1.3.3+26.4 jar with these classes put in. What the
section above says about today was seen the same way with the unchanged jar.

### 1. New class `com.thenathe.vanillaplus.portable.TallyLedgers`

```java
package com.thenathe.vanillaplus.portable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * The screens of copper ledgers, from the mod Tally. A ledger opened from a slot closes the box or chest it was
 * clicked in, so that one is remembered here and opened again, as for a box opened from a chest.
 */
public final class TallyLedgers {
    /** Tally keeps this name for us. Its class isn't used, so the mod needn't be there. */
    private static final String SCREEN = "com.thenathe.tally.ledger.LedgerMenu";
    private static final Map<UUID, OpenedLedger> OPENED = new HashMap<>();

    private record OpenedLedger(AbstractContainerMenu screen, ParentScreen parent) {
    }

    private TallyLedgers() {
    }

    public static boolean isScreen(AbstractContainerMenu menu) {
        return menu.getClass().getName().equals(SCREEN);
    }

    /** A menu has been opened for the player. {@code parent} is the screen that was open before, or null. */
    public static void menuOpened(ServerPlayer player, ParentScreen parent) {
        if (parent != null && isScreen(player.containerMenu)) {
            OPENED.put(player.getUUID(), new OpenedLedger(player.containerMenu, parent));
        } else {
            OPENED.remove(player.getUUID());
        }
    }

    /** The player closed the ledger's screen: go back to the one before it. */
    static void closed(ServerPlayer player, AbstractContainerMenu screen) {
        OpenedLedger opened = OPENED.remove(player.getUUID());
        if (opened != null && opened.screen() == screen) {
            opened.parent().reopen(player);
        }
    }

    static void forget(UUID player) {
        OPENED.remove(player);
    }
}
```

### 2. `com.thenathe.vanillaplus.portable.HintingSynchronizer`

Replace `sendInitialData` and `sendSlotChange` with these. Only the condition is new. `HintAwareSlot` needs no change, as
it accepts an item without the line too.

```java
    @Override
    public void sendInitialData(AbstractContainerMenu container, List<ItemStack> slotItems, ItemStack carried, int[] dataSlots) {
        // A click on a ledger's screen edits the list, so nothing opens there.
        List<ItemStack> hinted = TallyLedgers.isScreen(container) ? slotItems : OpenHints.forDisplay(player, slotItems);
        List<ItemStack> shown = OpenHints.forDisplay(player, container, hinted);
        shownPrice = AnvilLimit.unseenPrice(player, container);
        original.sendInitialData(container, AnvilLimit.forDisplay(player, container, shown), OpenHints.forDisplay(player, carried), dataSlots);
    }

    @Override
    public void sendSlotChange(AbstractContainerMenu container, int slotIndex, ItemStack itemStack) {
        ItemStack hinted = TallyLedgers.isScreen(container) ? itemStack : OpenHints.forDisplay(player, itemStack);
        ItemStack shown = OpenHints.forDisplay(player, container, slotIndex, hinted);
        if (container instanceof AnvilMenu && slotIndex == AnvilMenu.RESULT_SLOT) {
            shownPrice = AnvilLimit.unseenPrice(player, container);
        }
        original.sendSlotChange(container, slotIndex, AnvilLimit.forDisplay(player, container, slotIndex, shown));
    }
```

### 3. Going back to the box or chest

In `com.thenathe.vanillaplus.portable.PortableOpening`, next to `captureParent`:

```java
    /** The screen a ledger opened now would have to go back to, or null. */
    public static ParentScreen screenBehindLedger(ServerPlayer player) {
        return captureParent(player);
    }
```

Still there, replace the first lines of `afterClientClose`, up to and including the `return` for other menus:

```java
    /** The player closed a screen themselves. Go back to where an opened box or a ledger came from. */
    public static void afterClientClose(ServerPlayer player, AbstractContainerMenu closed) {
        if (TallyLedgers.isScreen(closed)) {
            TallyLedgers.closed(player, closed);
            return;
        }
        if (!(closed instanceof PortableMenus.PortableMenu portable)) {
            return;
        }
```

and in `forget`, after `RETURN_HINT.remove(id);`:

```java
        TallyLedgers.forget(id);
```

In `com.thenathe.vanillaplus.mixin.ServerPlayerMenuMixin`, add the field and the first method, and replace
`vanillaPlus$rememberProvider` with the second:

```java
    @Unique private ParentScreen vanillaPlus$screenBefore;

    /** Opening a menu closes the one before it, so what a ledger should go back to is worked out first. */
    @Inject(method = "openMenu", at = @At("HEAD"))
    private void vanillaPlus$rememberScreenBefore(MenuProvider provider, CallbackInfoReturnable<OptionalInt> callback) {
        vanillaPlus$screenBefore = PortableOpening.screenBehindLedger((ServerPlayer) (Object) this);
    }

    /** Remembers which provider opened each menu, so a chest can be reopened after a box opened from it closes. */
    @Inject(method = "openMenu", at = @At("RETURN"))
    private void vanillaPlus$rememberProvider(MenuProvider provider, CallbackInfoReturnable<OptionalInt> callback) {
        ParentScreen before = vanillaPlus$screenBefore;
        vanillaPlus$screenBefore = null;
        OptionalInt containerId = callback.getReturnValue();
        if (provider != null && containerId.isPresent()) {
            PortableOpening.rememberProvider((ServerPlayer) (Object) this, provider, containerId.getAsInt());
            TallyLedgers.menuOpened((ServerPlayer) (Object) this, before);
        }
    }
```

It needs these imports:

```java
import com.thenathe.vanillaplus.portable.ParentScreen;
import com.thenathe.vanillaplus.portable.TallyLedgers;
import org.spongepowered.asm.mixin.Unique;
```

A box is opened again only if it is still where it was, and a chest only if the player is still near it, because
`ParentScreen` and `PortableOpening.reopen` check that already. If the server closes the ledger, for instance because
somebody took it out of the chest, nothing is opened again: `afterClientClose` runs only for the player's own closing.

## How to test

On a server with both mods and a player without either. `/give @s copper_ingot 8` and a book make a ledger.

1. Right-click a shulker box in the inventory. In its screen, right-click the ledger below. Click an item, close: the
   box is open again, with its contents unchanged and the item on the list.
2. The same with the ledger in a chest: closing it brings the chest back.
3. Open the ledger from the hand and from the inventory: closing it goes back to the game.
4. Hold the pointer over a shulker box on the ledger's screen: no "Right-click to open". In the inventory the line is
   still there afterwards.
5. Click a shulker box on the ledger's screen with both buttons, in the inventory and on the list. It goes on and off
   the list, never opens, and the number of boxes stays the same.
6. With the ledger on the cursor, left-click items in an opened box. Close it: the box holds what it held.
7. Start the server without Tally: boxes and ender chests as before.
