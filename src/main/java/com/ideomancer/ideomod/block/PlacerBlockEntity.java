package com.ideomancer.ideomod.block;

import com.ideomancer.ideomod.block.movement.IPistonMovable;
import com.ideomancer.ideomod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The Placer's nine slots. Built on vanilla's dispenser container, so it gets the
 * 3x3 Dispenser screen, hopper input and comparator reading for free (the same
 * way vanilla's Dropper does). IPistonMovable carries the items through piston moves.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class PlacerBlockEntity extends DispenserBlockEntity implements IPistonMovable {

    public PlacerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PLACER.get(), pos, state);
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.ideomod.placer");
    }

    /**
     * Refuses an old world's nested items of ours (see ContainerNesting), whichever way they come:
     * hoppers and item handlers ask this, and the GUI's slots below do too.
     */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return com.ideomancer.ideomod.util.ContainerNesting.fitsInventory(stack);
    }

    /**
     * The vanilla 3x3 menu, with the Placer's nine slots asking canPlaceItem (vanilla's take
     * anything). The client's own copy of the menu is plain vanilla, so there a refused item
     * seems to go in for a moment; the server, which decides, puts it back.
     */
    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory playerInventory) {
        DispenserMenu menu = new DispenserMenu(id, playerInventory, this);
        for (int i = 0; i < this.getContainerSize(); i++) {
            Slot plain = menu.slots.get(i);
            Slot checked = new Slot(this, plain.getContainerSlot(), plain.x, plain.y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return this.container.canPlaceItem(this.getContainerSlot(), stack);
                }
            };
            checked.index = plain.index;
            menu.slots.set(i, checked);
        }
        return menu;
    }

    @Override
    public CompoundTag saveMovementData() {
        return this.saveWithoutMetadata();
    }

    @Override
    public void loadMovementData(CompoundTag tag) {
        this.load(tag);
    }
}
