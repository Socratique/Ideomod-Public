package com.ideomancer.ideomod.mixin;

import com.ideomancer.ideomod.util.ContainerNesting;
import net.minecraft.world.inventory.ShulkerBoxSlot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A shulker box's GUI slots ask the kind of item whether it fits inside. A nested machine item
 * of ours is refused as well: see ContainerNesting.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
@Mixin(ShulkerBoxSlot.class)
public abstract class ShulkerBoxSlotMixin {

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void ideomod$refuseNestedItems(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (ContainerNesting.isNested(stack)) cir.setReturnValue(false);
    }
}
