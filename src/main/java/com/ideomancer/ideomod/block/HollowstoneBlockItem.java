package com.ideomancer.ideomod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Hollowstone item. A filled Hollowstone mined with Silk Touch keeps its inner block in the item
 * (BlockEntityTag.InnerBlock), as framed block items do, and is named after it:
 * "Hollowstone with Glass". Placing it restores the filled block.
 *
 * WHICH WAY THE INNER BLOCK FACES is decided when the item is placed, not kept from before: see
 * place. The Silk Touch drop and the pick-block item carry only which block is inside
 * (InnerBlock), so items holding the same block stack. An item that does carry a state
 * (InnerState: from a command) keeps it only when placed without a player.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class HollowstoneBlockItem extends BlockItem {

    public HollowstoneBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    /**
     * Placed by a player, a filled Hollowstone's inner block follows its own placement rules for
     * this placement, exactly as if it were being placed here itself: a furnace faces the player,
     * a log lies along the axis of the clicked face (HollowstoneBlock.innerStateFor, which is
     * also what turns a block put into a Hollowstone in the world).
     *
     * Vanilla's placement first loads the item's data into the new block entity (InnerBlock, and
     * InnerState if the item has one); the turned state is set after that, on the server, and
     * setInnerState sends it to clients.
     *
     * Placed with no player (the Placer, a dispenser, a command, a structure) nothing is turned:
     * the block inside is as the item's data says.
     */
    @Override
    public InteractionResult place(BlockPlaceContext context) {
        // Read before placing: placing uses the item up, and an empty stack has no data.
        Player player = context.getPlayer();
        Block inner = player == null ? null : HollowstoneBlock.innerFromStack(context.getItemInHand());
        BlockState stored = inner == null ? null : HollowstoneBlockEntity.getInnerStateFromStack(context.getItemInHand());
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        InteractionHand hand = context.getHand();
        BlockHitResult hit = new BlockHitResult(context.getClickLocation(), context.getClickedFace(), pos, context.isInside());

        InteractionResult result = super.place(context);

        if (inner != null && result.consumesAction() && !level.isClientSide()
                && level.getBlockEntity(pos) instanceof HollowstoneBlockEntity hollowBE && hollowBE.getInnerBlock() == inner) {
            BlockState turned = HollowstoneBlock.innerStateFor(inner, stored, new ItemStack(inner), level, pos, player, hand, hit);
            if (turned != null && turned != hollowBE.getInnerState()) {
                hollowBE.setInnerState(turned);
            }
        }
        return result;
    }

    @Override
    public Component getName(ItemStack stack) {
        Block inner = HollowstoneBlock.innerFromStack(stack);
        if (inner != null) {
            return Component.translatable("item.ideomod.hollow_stone.filled", inner.getName());
        }
        return super.getName(stack);
    }
}
