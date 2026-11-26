package com.ideomancer.ideomod.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Placer -- an Odd Family block that places blocks: the inverse of the Drill.
 *
 * Nine slots, opened with right-click (the vanilla Dispenser screen). On each
 * redstone rising edge it takes one block from the first slot holding a
 * placeable block (reading left to right, top to bottom, so a machine builds in
 * a predictable order) and places it in front, if that space can be built in
 * (air, water, grass...). Nothing to place, or the space taken: a click, as a
 * dispenser makes.
 *
 * Movable: the block entity implements IPistonMovable, so pistons, Machine
 * Pistons, Repulsers and Tracks carry it with its inventory; the inventory spills
 * only when the block is broken. A comparator reads how full it is.
 *
 * Framing (placing a frame onto an existing block) is planned, not built.
 * Recipe (Ideomancer, 2026-10-25): Cobbled Oddstone across the top and bottom,
 * redstone, dropper, Hollow Stone across the middle.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class PlacerBlock extends BaseEntityBlock {

    public static final DirectionProperty FACING = DirectionalBlock.FACING;
    public static final BooleanProperty TRIGGERED = BlockStateProperties.TRIGGERED;

    public PlacerBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(TRIGGERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, TRIGGERED);
    }

    /** Faces the player's look direction, like a piston or dispenser. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getNearestLookingDirection().getOpposite());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlacerBlockEntity(pos, state);
    }

    @Override
    public PushReaction getPistonPushReaction(BlockState state) {
        return PushReaction.NORMAL;
    }

    // ==================== GUI ====================

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player,
                                 InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof PlacerBlockEntity placer) {
            player.openMenu(placer);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    // ==================== Redstone ====================

    @Override
    public void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
                                BlockPos neighborPos, boolean movedByPiston) {
        if (level.isClientSide) return;
        boolean powered = level.hasNeighborSignal(pos);
        boolean triggered = state.getValue(TRIGGERED);
        if (powered == triggered) return;
        level.setBlock(pos, state.setValue(TRIGGERED, powered), 4);
        if (powered) place(level, pos, state.getValue(FACING));
    }

    /** Places one block in front. Returns whether a block was placed. */
    public static boolean place(Level level, BlockPos pos, Direction facing) {
        if (!(level.getBlockEntity(pos) instanceof PlacerBlockEntity placer)) return false;
        BlockPos target = pos.relative(facing);
        if (level.getBlockState(target).canBeReplaced()) {
            for (int slot = 0; slot < placer.getContainerSize(); slot++) {
                ItemStack stack = placer.getItem(slot);
                if (!(stack.getItem() instanceof BlockItem blockItem)) continue;
                InteractionResult result = blockItem.place(new DirectionalPlaceContext(level, target, facing, stack, facing));
                if (result.consumesAction()) {
                    placer.setChanged();
                    return true;
                }
            }
        }
        level.levelEvent(1001, pos, 0); // dispenser "nothing to do" click
        return false;
    }

    // ==================== Removal / comparator ====================

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            // Moved by a piston: the inventory travels with it (IPistonMovable), don't spill it.
            if (!movedByPiston && level.getBlockEntity(pos) instanceof PlacerBlockEntity placer) {
                Containers.dropContents(level, pos, placer);
                level.updateNeighbourForOutputSignal(pos, this);
            }
            super.onRemove(state, level, pos, newState, movedByPiston);
        }
    }

    /**
     * Destroyed while a piston was moving it, the Placer has no onRemove to spill its items (the
     * block in the world is vanilla's moving block), so they are dropped here, with the Placer.
     * Standing still this adds nothing. See MovingBlockEntityData.takeCarriedForDrops.
     */
    @Override
    @SuppressWarnings("deprecation")
    public java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        java.util.List<ItemStack> drops = super.getDrops(state, builder);
        if (com.ideomancer.ideomod.block.movement.MovingBlockEntityData.takeCarriedForDrops(state, builder)
                instanceof PlacerBlockEntity carried) {
            drops = new java.util.ArrayList<>(drops);
            if (carried.hasCustomName()) {   // the loot table copies the name from the block entity, and found none
                for (ItemStack drop : drops) {
                    if (drop.is(this.asItem())) drop.setHoverName(carried.getCustomName());
                }
            }
            for (int slot = 0; slot < carried.getContainerSize(); slot++) {
                ItemStack held = carried.getItem(slot);
                if (!held.isEmpty()) drops.add(held);
            }
        }
        return drops;
    }

    @Override
    public boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    public int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }

    @Override
    public BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    public BlockState mirror(BlockState state, Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }
}
