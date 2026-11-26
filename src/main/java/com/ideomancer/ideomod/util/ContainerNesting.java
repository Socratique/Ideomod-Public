package com.ideomancer.ideomod.util;

import com.ideomancer.ideomod.item.ContentsBlockItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.capabilities.ForgeCapabilities;

/**
 * The rule that keeps items from being put inside one another without end: the protection
 * vanilla gives shulker boxes, in the narrow form that leaves ordinary machines alone.
 *
 * A machine block's item carries the item from the machine's slot. That slot took any item,
 * so it took another machine block's item carrying an item of its own, and so on. Every round
 * made the saved data one level deeper; past the game's limit, players loading the chunk were
 * disconnected.
 *
 * Every machine but the Machine Base always carries its slot item (a Pipe its hopper), so
 * "carries an item" cannot be what is refused everywhere: those items must stay storable in
 * shulker boxes and bundles, movable by pipes, placeable by other blocks. The rule:
 *
 *   - The MACHINE SLOT takes nothing that holds items or can ({@link #fitsMachineSlot}): none of
 *     our items that carry items, no shulker box or other container item, nothing with items in
 *     it, nothing another mod has made an inventory. That alone bounds the depth: the item in a
 *     machine's slot is always a plain one.
 *   - What is left is what old worlds already hold: a machine block's item whose slot item is
 *     itself a container or carries items ({@link #isNested}). Such an item does not fit inside
 *     container items ({@link #fitsInsideContainerItems}), so shulker boxes and bundles refuse
 *     it, and our own inventories (Machine Storage, a pipe's item in transit) refuse it too
 *     ({@link #fitsInventory}). It stays where it is and can be taken out and placed, but it
 *     travels no further and nests no deeper.
 *
 * Only putting an item IN is refused. Loading, saving, moving and dropping never ask.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class ContainerNesting {
    private ContainerNesting() {}

    /** Where a block's item keeps the data for the block entity it places. */
    private static final String ITEM_BLOCK_ENTITY_DATA = "BlockEntityTag";

    // The tags, in the block entity data an item carries, that hold items. Each is written by the
    // block entity named beside it; an item only has them if something put them there (a broken
    // machine's drop carries "Items" alone, creative pick-block with Ctrl carries all of them).
    // A shulker box's item keeps its contents under "Items" in the same place, and a bundle keeps
    // its own under "Items" in the item's own data.
    private static final String TAG_ITEMS = "Items";              // the machine slot; a container block's slots
    private static final String TAG_STORAGE = "Storage";          // MachineStorageBlockEntity
    private static final String TAG_TRANSIT_ITEM = "TransitItem"; // MachinePipeBlockEntity
    private static final String TAG_FUEL_ITEM = "FuelItem";       // MachineEngineBlockEntity

    /** True if the block this item places would come with items inside it (any items at all). */
    public static boolean carriesItems(ItemStack stack) {
        if (stack.isEmpty()) return false;
        CompoundTag data = stack.getTagElement(ITEM_BLOCK_ENTITY_DATA);
        return data != null && dataHoldsItems(data);
    }

    private static boolean dataHoldsItems(CompoundTag data) {
        return !data.getList(TAG_ITEMS, Tag.TAG_COMPOUND).isEmpty() || dataHoldsMoreThanSlotItems(data);
    }

    /** Items beyond the "Items" list: only creative pick-block or a command puts these on an item. */
    private static boolean dataHoldsMoreThanSlotItems(CompoundTag data) {
        return !data.getCompound(TAG_STORAGE).getList(TAG_ITEMS, Tag.TAG_COMPOUND).isEmpty()
                || data.contains(TAG_TRANSIT_ITEM, Tag.TAG_COMPOUND) || data.contains(TAG_FUEL_ITEM, Tag.TAG_COMPOUND);
    }

    /** True for an item with items in its own data, the way a filled bundle keeps them. */
    private static boolean holdsItemsItself(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag != null && !tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND).isEmpty();
    }

    /**
     * Whether the machine slot takes this item: nothing that holds items or can.
     * Refused: an item with items in it (a block's item carrying items, ours or not; a filled
     * bundle), an item vanilla keeps out of shulker boxes (a shulker box), and an item another
     * mod has made an inventory (it answers for an item handler; a backpack, say), which might
     * itself take our items and open the endless nesting again through that mod.
     */
    public static boolean fitsMachineSlot(ItemStack stack) {
        if (stack.isEmpty()) return true;
        if (carriesItems(stack) || holdsItemsItself(stack)) return false;
        return stack.getItem().canFitInsideContainerItems()
                && !stack.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent();
    }

    /**
     * True for one of our items whose carried item is itself a container or carries items: what
     * the machine slot no longer lets in, so only an old world (or a command) has it. Also true
     * for one carrying a Storage's slots, a pipe's item in transit or an Engine's fuel, which no
     * drop does (those spill); creative pick-block with Ctrl and commands can make one.
     *
     * Read from the saved form of the carried items, so it gives the same answer on the server
     * and the client.
     */
    public static boolean isNested(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof ContentsBlockItem)) return false;
        CompoundTag data = stack.getTagElement(ITEM_BLOCK_ENTITY_DATA);
        if (data == null) return false;
        if (dataHoldsMoreThanSlotItems(data)) return true;
        ListTag carried = data.getList(TAG_ITEMS, Tag.TAG_COMPOUND);
        for (int i = 0; i < carried.size(); i++) {
            if (savedItemHoldsItems(carried.getCompound(i))) return true;
        }
        return false;
    }

    /** The saved-form twin of "the machine slot would refuse this" (fitsMachineSlot). */
    private static boolean savedItemHoldsItems(CompoundTag saved) {
        ResourceLocation id = ResourceLocation.tryParse(saved.getString("id"));
        Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item != null) {
            ItemStack bare = new ItemStack(item);   // the kind of item: a shulker box, another mod's backpack
            if (!bare.isEmpty() && (!item.canFitInsideContainerItems()
                    || bare.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent())) return true;
        }
        CompoundTag tag = saved.getCompound("tag");
        if (!tag.getList(TAG_ITEMS, Tag.TAG_COMPOUND).isEmpty()) return true;
        return dataHoldsItems(tag.getCompound(ITEM_BLOCK_ENTITY_DATA));
    }

    /**
     * Whether this stack fits inside container items (shulker boxes, bundles). The game asks the
     * kind of item alone (Item.canFitInsideContainerItems, false for shulker boxes) and has no
     * way to answer for one stack, so the places where it asks are given this fuller question by
     * the mixins ShulkerBoxBlockEntityMixin, ShulkerBoxSlotMixin and BundleItemMixin: what the
     * kind of item says, and not a nested item of ours.
     */
    public static boolean fitsInsideContainerItems(ItemStack stack) {
        return stack.getItem().canFitInsideContainerItems() && !isNested(stack);
    }

    /**
     * Whether a Machine Storage or a pipe takes this item. They spill what they hold when broken,
     * as a chest and a hopper do, so they take everything a chest takes, ordinary machine items
     * and shulker boxes included; only a nested item of ours is refused.
     */
    public static boolean fitsInventory(ItemStack stack) {
        return !isNested(stack);
    }

    /**
     * The machine slot's item as clients are sent it. They need it to know what the block is and
     * to show it in the GUI. One that would not be let into the slot today (an old world's nested
     * item) is sent as the bare item, without what it carries.
     */
    public static ItemStack forClients(ItemStack stack) {
        return fitsMachineSlot(stack) ? stack : new ItemStack(stack.getItem(), stack.getCount());
    }
}
