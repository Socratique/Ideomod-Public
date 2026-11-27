package com.ideomancer.ideomod.block.movement;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiPredicate;
import com.ideomancer.ideomod.block.frame.FrameActivation;
import com.ideomancer.ideomod.block.OddstoneBlock;
import com.ideomancer.ideomod.block.frame.FramedBlock;
import com.ideomancer.ideomod.block.frame.IFrameBlock;
import com.ideomancer.ideomod.block.machine.MachineFrameBlock;

/**
 * Registry for one-way (asymmetric) and directional stickiness rules.
 * 
 * THE PROBLEM:
 * ============
 * Stickiness is normally mutual. If slime is next to Oddstone and gets
 * pushed by a piston, slime grabs Oddstone because slime sticks to
 * everything except honey. There's no vanilla way to prevent this.
 * 
 * But we want Oddstone and Machine Base to have asymmetric stickiness
 * with slime - one direction works, the other doesn't.
 * 
 * Additionally, Odd Slime needs DIRECTIONAL stickiness — it only grabs
 * when the piston's push direction matches the block's FACING property.
 * This requires knowing the push direction, which standard rules don't have.
 * 
 * THE SOLUTION:
 * =============
 * Two rule types:
 * 
 * 1. GRAB IMMUNITY rules (original): (grabberState, targetState) -> blocked?
 *    Used for one-way stickiness (slime can't grab Oddstone, etc.)
 * 
 * 2. DIRECTIONAL GRAB rules (new): (grabberState, pushDirection) -> blocked?
 *    Used for blocks whose stickiness depends on push direction.
 *    If any rule returns true, the block acts non-sticky for this push.
 * 
 * Both rule types are asked through the stickiness system ({@link Stickiness}), which is what
 * the piston mixin and everything else calls. This class is only the list of rules.
 * 
 * NOTE: This class lives in the block.movement package, NOT the mixin
 * package. The mixin system locks down its package - no regular classes
 * allowed in there, and normal code can't reference classes in the mixin
 * package. This class needs to be called by both Ideomod.java (to register
 * rules) and the mixin (to check rules), so it must be in a normal package.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class StickinessRules {

    // ========================================================================
    // GRAB IMMUNITY RULES (type-based, no direction)
    // ========================================================================

    /**
     * Each rule tests (expandingBlockState, neighborBlockState).
     * Returns true if the grab should be BLOCKED.
     * 
     * "Expanding" = the sticky block whose neighbors are being checked
     * "Neighbor"  = the adjacent block being considered for the grab
     */
    private static final List<BiPredicate<BlockState, BlockState>> grabImmunityRules = new ArrayList<>();

    /**
     * Register a grab immunity rule.
     * 
     * @param rule (expandingBlockState, neighborBlockState) -> true if grab should be BLOCKED
     */
    public static void registerGrabImmunity(BiPredicate<BlockState, BlockState> rule) {
        grabImmunityRules.add(rule);
    }

    /**
     * Check if any rule prevents the expanding block from grabbing the neighbor.
     * Called by the PistonStructureResolver mixin.
     * 
     * @param expandingState The sticky block doing the grabbing
     * @param neighborState  The block being grabbed
     * @return true if the grab should be BLOCKED
     */
    public static boolean isGrabBlocked(BlockState expandingState, BlockState neighborState) {
        for (BiPredicate<BlockState, BlockState> rule : grabImmunityRules) {
            if (rule.test(expandingState, neighborState)) {
                return true;
            }
        }
        return false;
    }

    // ========================================================================
    // DIRECTIONAL GRAB RULES (direction-aware)
    // ========================================================================

    /**
     * Each rule tests (expandingBlockState, pushDirection).
     * Returns true if the block should NOT be sticky for this push direction.
     * 
     * This is separate from grab immunity because it doesn't care about
     * the neighbor — it cares about the direction of movement. A block
     * either IS or ISN'T sticky for a given push, regardless of what's
     * next to it. (What it sticks TO is still handled by canStickTo.)
     */
    private static final List<BiPredicate<BlockState, Direction>> directionalRules = new ArrayList<>();

    /**
     * Register a directional stickiness rule.
     * 
     * @param rule (blockState, pushDirection) -> true if stickiness should be DISABLED
     */
    public static void registerDirectionalRule(BiPredicate<BlockState, Direction> rule) {
        directionalRules.add(rule);
    }

    /**
     * Check if a block's stickiness is disabled for the given push direction.
     * Called by the PistonStructureResolver mixin during branching.
     * 
     * @param state         The sticky block being checked
     * @param pushDirection The direction the piston is pushing
     * @return true if this block should act NON-STICKY for this push
     */
    public static boolean isDirectionalGrabBlocked(BlockState state, Direction pushDirection) {
        for (BiPredicate<BlockState, Direction> rule : directionalRules) {
            if (rule.test(state, pushDirection)) {
                return true;
            }
        }
        return false;
    }

    // ========================================================================
    // TYPE-CHECK HELPERS (used in rule predicates)
    // ========================================================================

    /**
     * Check if a block is part of the Frame Family (any material).
     * Covers Iron Frame, Copper Frame, and future Framed Block variants.
     * Convenience wrapper around FrameActivation.isFrameFamily() for use
     * in rule registration predicates.
     */
    public static boolean isFrameFamily(Block block) {
        return FrameActivation.isFrameFamily(block);
    }

    // ========================================================================
    // STICKINESS HELPER METHODS
    // ========================================================================

    /**
     * Check if a BlockState is an oddstone-type block (real OddstoneBlock
     * or FramedBlock with INNER_STICKY=ODDSTONE).
     */
    public static boolean isOddstoneType(BlockState state) {
        if (state.getBlock() instanceof OddstoneBlock) return true;
        if (state.getBlock() instanceof com.ideomancer.ideomod.block.CobbledOddstoneBlock) return true;
        if (state.getBlock() instanceof com.ideomancer.ideomod.block.OddstoneBricksBlock) return true;
        if (state.getBlock() instanceof com.ideomancer.ideomod.block.ISympathetic) return true; // walls, stairs, slabs
        if (state.getBlock() instanceof FramedBlock) {
            return state.getValue(FramedBlock.INNER_STICKY) == FramedBlock.STICKY_ODDSTONE;
        }
        return false;
    }

    /**
     * Check if a BlockState is a framed oddstone (FramedBlock with INNER_STICKY=ODDSTONE).
     * Does NOT match bare OddstoneBlock.
     */
    public static boolean isFramedOddstone(BlockState state) {
        return state.getBlock() instanceof FramedBlock
            && state.getValue(FramedBlock.INNER_STICKY) == FramedBlock.STICKY_ODDSTONE;
    }

    /**
     * Check if a grabber is an ACTIVE same-material IFrameBlock that can connect
     * to a framed oddstone target. This is the shared carve-out logic used in
     * Rules 1 and 4 for allowing frame network connections to framed oddstone.
     */
    public static boolean isActiveFrameConnection(BlockState grabber, BlockState target) {
        if (!(grabber.getBlock() instanceof IFrameBlock grabberFrame)) return false;
        if (!(target.getBlock() instanceof FramedBlock targetFramed)) return false;
        if (!IFrameBlock.isActive(grabber)) return false;
        return grabberFrame.getFrameMaterial() == targetFramed.getFrameMaterial();
    }

    /**
     * Check if a FramedBlock grabber's INNER_STICKY matches or covers the target type.
     * "Covers" means: Framed Oddstone (INNER_STICKY=ODDSTONE) covers slime-family types
     * (since real Oddstone grabs slime/honey/odd_slime). Note: oddstone-to-oddstone
     * connections resolve via sympathetic movement, not direct stickiness, but this
     * method is used for grab immunity carve-outs where canStickTo is the final gate.
     */
    public static boolean hasMatchingInnerSticky(BlockState grabber, StickyType targetType) {
        if (!(grabber.getBlock() instanceof FramedBlock)) return false;
        StickyType grabberType = StickyType.fromInnerStickyValue(
            grabber.getValue(FramedBlock.INNER_STICKY));
        if (grabberType == targetType) return true;
        // Framed Oddstone covers slime-family types (oddstone grabs slime/honey/odd_slime).
        // Note: canGrab(ODDSTONE) now returns false, so oddstone-to-oddstone
        // connections are blocked at the canStickTo level even if this returns true.
        if (grabberType == StickyType.ODDSTONE && targetType != StickyType.NONE) return true;
        return false;
    }
}
