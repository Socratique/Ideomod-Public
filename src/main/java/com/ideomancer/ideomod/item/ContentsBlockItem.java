package com.ideomancer.ideomod.item;

import com.ideomancer.ideomod.util.ContainerNesting;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;

/**
 * The item of a block that can come with items inside it: every Machine Family block (the item
 * in its slot).
 *
 * An ordinary one fits inside container items like any block: a Machine Pipe's item carrying its
 * hopper goes into shulker boxes and bundles as it always did. Only a NESTED one does not fit,
 * as a shulker box does not: one whose carried item is itself a container or carries items
 * (see {@link ContainerNesting#isNested}). The machine slot no longer lets such items be made,
 * so only an old world has them; this keeps them from being nested deeper.
 *
 * This class only marks the items the rule is about. The game asks the kind of item whether it
 * fits (Item.canFitInsideContainerItems, with no stack to look at), which cannot tell a nested
 * one from an ordinary one, so the answer for one stack is
 * {@link ContainerNesting#fitsInsideContainerItems}, and three small mixins put that question
 * where shulker boxes and bundles ask theirs (ShulkerBoxBlockEntityMixin, ShulkerBoxSlotMixin,
 * BundleItemMixin).
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class ContentsBlockItem extends BlockItem {

    public ContentsBlockItem(Block block, Properties properties) {
        super(block, properties);
    }
}
