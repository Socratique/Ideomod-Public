package com.ideomancer.ideomod.block.movement;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.extensions.IForgeBlock;

/**
 * A block of ours that takes part in piston stickiness. A block says two things: whether it is
 * sticky in a given state, and whether it agrees to stick to a given neighbour. Everything else
 * (who may grab whom, direction, frames) is decided by {@link Stickiness}.
 *
 * THIS FILE IS THE LOADER'S SIDE OF THE STICKINESS SYSTEM, and the only one. Forge (like NeoForge)
 * gives every block two hooks, isStickyBlock and canStickTo (IForgeBlock; on NeoForge 1.21.1
 * IBlockExtension), which the game's piston code and other mods call. The two default methods below answer those hooks from this interface, so a
 * block of ours is written once, against isSticky / sticksTo, and the loader's hooks can never
 * say something different. On a loader with no such hooks (Fabric) this file is the interface
 * alone, with the two static methods answering for vanilla slime and honey, and the piston mixin
 * asks {@link Stickiness} directly.
 *
 * Do not override isStickyBlock or canStickTo in a block: implement this interface. The game test
 * stickinessSystemAndLoaderHooksAgree fails if a block answers the hooks any other way.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public interface StickyBlock extends IForgeBlock {

    /** Is this block sticky in this state (does a piston moving it look at its neighbours)? */
    boolean isSticky(BlockState state);

    /**
     * Does this block agree to stick to the other? Two blocks stick only when both agree, so a
     * block that should be grabbable by slime says yes to slime here; the one-way cases (slime
     * may not drag Oddstone) are the grab rules in {@link StickinessRules}.
     */
    boolean sticksTo(BlockState state, BlockState other);

    // ---- the loader's hooks, answered from the two methods above ----

    @Override
    default boolean isStickyBlock(BlockState state) {
        return isSticky(state);
    }

    @Override
    default boolean canStickTo(BlockState state, BlockState other) {
        return sticksTo(state, other);
    }

    // ---- blocks that are not ours (vanilla, other mods): ask the loader ----

    /** Is a block that is not a StickyBlock sticky? (Vanilla slime and honey, other mods' blocks.) */
    static boolean otherIsSticky(BlockState state) {
        return state.isStickyBlock();
    }

    /** Does a block that is not a StickyBlock agree to stick to the other? */
    static boolean otherSticksTo(BlockState state, BlockState other) {
        return state.canStickTo(other);
    }
}
