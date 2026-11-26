package com.ideomancer.ideomod.mixin;

import com.ideomancer.ideomod.util.ContainerNesting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A bundle asks the kind of item whether it fits inside. A nested machine item of ours is
 * refused as well: see ContainerNesting.
 *
 * Two places. "add" is where every item goes into a bundle. A bundle clicked onto a slot takes
 * the item out of the slot BEFORE it calls add, so that click is stopped earlier: refused there
 * only by add, the item would be taken from the slot and then lost.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
@Mixin(BundleItem.class)
public abstract class BundleItemMixin {

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private static void ideomod$refuseNestedItems(ItemStack bundle, ItemStack inserted, CallbackInfoReturnable<Integer> cir) {
        if (ContainerNesting.isNested(inserted)) cir.setReturnValue(0);
    }

    @Inject(method = "overrideStackedOnOther", at = @At("HEAD"), cancellable = true)
    private void ideomod$leaveNestedItemsInTheirSlot(ItemStack bundle, Slot slot, ClickAction action, Player player,
                                                    CallbackInfoReturnable<Boolean> cir) {
        // the click vanilla would handle (one bundle, right-click), on a slot holding a nested item:
        // handled, and nothing moves, as for a shulker box in that slot
        if (bundle.getCount() == 1 && action == ClickAction.SECONDARY && ContainerNesting.isNested(slot.getItem())) {
            cir.setReturnValue(true);
        }
    }
}
