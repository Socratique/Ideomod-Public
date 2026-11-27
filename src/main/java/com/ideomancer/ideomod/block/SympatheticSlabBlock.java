package com.ideomancer.ideomod.block;

import com.ideomancer.ideomod.block.movement.StickyBlock;
import com.ideomancer.ideomod.block.movement.Stickiness;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A SlabBlock variant that participates in sympathetic movement.
 * The sympathetic channel is set at construction and determines which
 * other sympathetic blocks this slab will link with at range.
 *
 * isStickyBlock() returns true so vanilla's resolver calls addBranchingBlocks,
 * which triggers the sympathetic search mixin. canStickTo() answers as the full Oddstone blocks do:
 * it grabs slime, honey and Odd Slime, and links to other Oddstone only through
 * sympathetic movement.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class SympatheticSlabBlock extends SlabBlock implements ISympathetic, StickyBlock {

    private final String channel;

    public SympatheticSlabBlock(String channel, BlockBehaviour.Properties properties) {
        super(properties);
        this.channel = channel;
    }

    @Override
    public String getSympatheticChannel() {
        return channel;
    }

    @Override
    public boolean isSticky(BlockState state) {
        return true;
    }

    @Override
    public boolean sticksTo(BlockState state, BlockState other) {
        return Stickiness.oddstoneSticksTo(other);
    }

    /** Land mobs avoid it, as they do the full Oddstone blocks (see OddstonePathing). */
    @Override
    public @Nullable BlockPathTypes getBlockPathType(BlockState state, BlockGetter level,
                                                      BlockPos pos, @Nullable Mob mob) {
        return OddstonePathing.onBlock(mob);
    }

    @Override
    public @Nullable BlockPathTypes getAdjacentBlockPathType(BlockState state, BlockGetter level,
                                                              BlockPos pos, @Nullable Mob mob,
                                                              BlockPathTypes originalType) {
        return OddstonePathing.beside(mob);
    }
}
