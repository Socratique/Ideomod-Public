package com.ideomancer.ideomod.block.movement;

import com.ideomancer.ideomod.block.frame.FramedBlock;
import com.ideomancer.ideomod.block.frame.IFrameBlock;
import com.ideomancer.ideomod.block.machine.MachineFrameBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The stickiness system: the one place that answers every question about what sticks to what
 * when a piston moves blocks. The piston mixin, the movement scan and the loader's hooks all ask
 * here; none of them holds a rule of its own.
 *
 * THE PARTS
 *   {@link StickyBlock}      what a block of ours says about itself (sticky? agrees to stick to X?)
 *   {@link StickyType}       the kinds of sticky (slime, honey, Odd Slime, Oddstone) and which exclude which
 *   {@link StickinessRules}  the registered pair rules: one-way grabs, and stickiness that depends on
 *                            the push direction (registered in Ideomod.registerStickinessRules)
 *   this class               puts them together
 *
 * THE QUESTIONS, in the order a piston asks them
 *   1. {@link #isSticky}: does this block look at its neighbours at all?
 *   2. {@link #stickTogether}: do the two blocks both agree to stick? (Vanilla's rule: both sides.)
 *   3. the pair rules, which the two answers above cannot express because they know neither the
 *      push direction nor who is doing the grabbing:
 *        {@link #refusesSidewaysGrab}  a moving sticky block and a neighbour beside it
 *        {@link #refusesLinePair}      a moving block and the block behind it in the line
 *
 * {@link #grabsSideways} and {@link #pullsAlong} are the whole answer in one call (1 + 2 + 3), for
 * callers with no game code doing steps 1 and 2 for them.
 *
 * On Forge and NeoForge the game's own piston code does steps 1 and 2 through the loader's hooks, which
 * {@link StickyBlock} answers from here, and the mixin adds step 3. Nothing in this class or in
 * StickyType / StickinessRules depends on the loader; StickyBlock is the only file that does.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class Stickiness {
    private Stickiness() {}

    // ========================================================================
    // 1 and 2: what the blocks say
    // ========================================================================

    /** Is this block sticky in this state? */
    public static boolean isSticky(BlockState state) {
        return state.getBlock() instanceof StickyBlock sticky ? sticky.isSticky(state) : StickyBlock.otherIsSticky(state);
    }

    /** One side's answer: does {@code state} agree to stick to {@code other}? */
    public static boolean sticksTo(BlockState state, BlockState other) {
        return state.getBlock() instanceof StickyBlock sticky ? sticky.sticksTo(state, other) : StickyBlock.otherSticksTo(state, other);
    }

    /** Both sides agree to stick. */
    public static boolean stickTogether(BlockState a, BlockState b) {
        return sticksTo(a, b) && sticksTo(b, a);
    }

    /**
     * The answer every Oddstone block gives (full blocks, cobbled, bricks, walls, stairs, slabs):
     * it grabs slime, honey and Odd Slime, framed or not, and nothing else. Oddstone never sticks
     * to Oddstone by touch; that link is sympathetic movement.
     */
    public static boolean oddstoneSticksTo(BlockState other) {
        StickyType otherType = StickyType.of(other);
        return StickyType.ODDSTONE.canGrab(otherType) && otherType != StickyType.NONE;
    }

    // ========================================================================
    // 3: the pair rules
    // ========================================================================

    /**
     * Is this block's stickiness switched off for a push in this direction? (Odd Slime, bare or
     * framed, is sticky only when pushed the way it faces.)
     */
    public static boolean isOffForPush(BlockState state, Direction pushDirection) {
        return StickinessRules.isDirectionalGrabBlocked(state, pushDirection);
    }

    /**
     * Does the frame around {@code framed} hold {@code neighbour} whatever is inside the frame?
     * An active framed block holds frames of its own material and machine blocks. This is what
     * lets a framed Odd Slime pushed the "wrong" way still move with its frame network.
     */
    public static boolean frameHolds(BlockState framed, BlockState neighbour) {
        if (!(framed.getBlock() instanceof FramedBlock framedBlock)) return false;
        if (!framed.getValue(FramedBlock.ACTIVE)) return false;
        if (neighbour.getBlock() instanceof IFrameBlock otherFrame) {
            // same frame material only: no cross-material mediation
            return otherFrame.getFrameMaterial() == framedBlock.getFrameMaterial();
        }
        return MachineFrameBlock.isMachineFamily(neighbour.getBlock());
    }

    /** Off for this push, and no frame holding the pair together anyway. */
    private static boolean offAndNotFramed(BlockState state, BlockState other, Direction pushDirection) {
        return isOffForPush(state, pushDirection) && !frameHolds(state, other);
    }

    /**
     * A sticky block is moving and {@code neighbour} stands beside it. The two already agree to
     * stick. Do the pair rules refuse the grab all the same? (The grabber is off for this push
     * direction, or a one-way rule says this grabber may not take this neighbour.)
     */
    public static boolean refusesSidewaysGrab(BlockState grabber, BlockState neighbour, Direction pushDirection) {
        if (!isSticky(grabber)) return false;
        return offAndNotFramed(grabber, neighbour, pushDirection) || StickinessRules.isGrabBlocked(grabber, neighbour);
    }

    /**
     * {@code front} is moving and {@code behind} is the next block back along the line (the one
     * it would pull along). The two already agree to stick. Do the pair rules refuse? Either
     * block being off for this push breaks the pair; the one-way rules are asked with the front
     * block as the grabber.
     */
    public static boolean refusesLinePair(BlockState front, BlockState behind, Direction pushDirection) {
        return offAndNotFramed(front, behind, pushDirection)
                || offAndNotFramed(behind, front, pushDirection)
                || StickinessRules.isGrabBlocked(front, behind);
    }

    // ========================================================================
    // the whole answer in one call
    // ========================================================================

    /** Does a moving {@code grabber} take the block beside it along? (Steps 1, 2 and 3.) */
    public static boolean grabsSideways(BlockState grabber, BlockState neighbour, Direction pushDirection) {
        return isSticky(grabber) && stickTogether(grabber, neighbour)
                && !refusesSidewaysGrab(grabber, neighbour, pushDirection);
    }

    /** Does a moving {@code front} pull the block behind it along? (Steps 1, 2 and 3.) */
    public static boolean pullsAlong(BlockState front, BlockState behind, Direction pushDirection) {
        return isSticky(front) && stickTogether(front, behind)
                && !refusesLinePair(front, behind, pushDirection);
    }
}
