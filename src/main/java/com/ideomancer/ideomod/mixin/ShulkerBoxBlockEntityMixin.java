package com.ideomancer.ideomod.mixin;

import com.ideomancer.ideomod.util.ContainerNesting;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A shulker box asks the kind of item whether it fits inside (hoppers and item handlers come
 * through here). A nested machine item of ours is refused as well: see ContainerNesting.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
@Mixin(ShulkerBoxBlockEntity.class)
public abstract class ShulkerBoxBlockEntityMixin {

    @Inject(method = "canPlaceItemThroughFace", at = @At("HEAD"), cancellable = true)
    private void ideomod$refuseNestedItems(int slot, ItemStack stack, Direction face, CallbackInfoReturnable<Boolean> cir) {
        if (ContainerNesting.isNested(stack)) cir.setReturnValue(false);
    }
}
