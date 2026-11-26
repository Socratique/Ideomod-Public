package com.ideomancer.ideomod.block.machine;

import com.ideomancer.ideomod.item.RedstoneRodSignalManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shared signal detection utility for Machine Family redstone specializations.
 *
 * SINGLE SOURCE OF TRUTH for "what signal is my neighbor providing to me?"
 *
 * Every Machine Family redstone specialization (Repeater, Toggle, Transformer,
 * and future Clock/Pulser) calls these methods instead of maintaining its own
 * copy of getIncomingSignalFromFace(). Adding a new redstone specialization
 * only requires updating THIS file — all existing specializations automatically
 * recognize it.
 *
 * The Conductor is the exception: it has its own simpler version that treats
 * all non-wire blocks as sources (no decay). This is correct because the
 * Conductor is a wire that decays signal, while the other machines are
 * "devices" that output a fixed level. The Conductor reads machine device
 * output via vanilla level.getSignal() which works correctly.
 *
 * NEIGHBOR TYPE HANDLING:
 * =======================
 *   MachineConductorBlock → read getSignal with -1 decay (wire)
 *   Any powered machine device → read output level, input-face check (device)
 *   RedStoneWireBlock → POWER with -1 decay (wire)
 *   Everything else → vanilla level.getSignal (source)
 *
 * "Machine device" = any AbstractMachineBlock that has a POWERED boolean
 * blockstate and uses the input/output face model. Currently: Repeater,
 * Toggle, Transformer. Detected generically via getRedstoneOutput().
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class MachineRedstoneHelper {

    private MachineRedstoneHelper() {} // Utility class

    /**
     * Get the incoming signal strength from a specific face for a machine device.
     *
     * @param level The world
     * @param pos Our block position (the block doing the scanning)
     * @param face The face to check (direction from us to the neighbor)
     * @param scanningPos The calling block's scanningPos ThreadLocal — will be
     *                    set to our position during vanilla signal reads so that
     *                    our OWN getDirectSignal returns 0 (preventing self-reads
     *                    through solid blocks) while OTHER instances of the same
     *                    class can still output normally. For Conductors (wire
     *                    behavior), any non-null value suppresses all instances.
     * @return Signal strength (0-15)
     */
    public static int getIncomingSignalFromFace(Level level, BlockPos pos, Direction face,
                                                 ThreadLocal<BlockPos> scanningPos) {
        BlockPos neighborPos = pos.relative(face);

        // --- Redstone Rod phantom signal (highest priority) ---
        // The rod injects signals via a static map that our mixin on
        // BlockStateBase.getSignal() reads. However, the special-case paths
        // below (Conductor, Machine device, RedStoneWireBlock) bypass
        // BlockStateBase.getSignal() and read block properties directly.
        // This check ensures rod signals are visible even on those faces.
        int rodSignal = RedstoneRodSignalManager.getInjectedSignal(level, neighborPos, face);
        if (rodSignal > 0) {
            return rodSignal;
        }

        BlockState neighborState = level.getBlockState(neighborPos);
        Block neighborBlock = neighborState.getBlock();

        // --- Wire type: Conductor (solid-block redstone wire) ---
        // Read via getSignal which respects their input face suppression.
        // Apply -1 decay (same as dust-to-dust).
        if (neighborBlock instanceof MachineConductorBlock) {
            int signal = neighborState.getSignal(level, neighborPos, face);
            return Math.max(0, signal - 1);
        }

        // --- Transmitter: its real output is in the block entity, which getSignal reads;
        // getRedstoneOutput() is only a rough on/off (a receiver read
        // as 1 lost the strongest-face contest to almost any other input). No decay.
        if (neighborBlock instanceof MachineTransmitterBlock) {
            return neighborState.getSignal(level, neighborPos, face);
        }

        // --- Device type: any Machine Family redstone device ---
        // These are "source-like" blocks that output a fixed level on non-input faces.
        // Read their output level directly, respecting input face suppression.
        // No decay — they are sources, not wires.
        if (neighborBlock instanceof AbstractMachineBlock machineBlock) {
            int output = machineBlock.getRedstoneOutput(neighborState);
            if (output > 0) {
                // Check input face suppression: if we're on their input face, they
                // output 0 toward us.
                Direction neighborInputFace = getNeighborInputFace(level, neighborPos, neighborState);
                if (neighborInputFace != null && neighborInputFace == face.getOpposite()) {
                    return 0; // We're on their input face — they don't output toward us
                }
                // Just set down by a piston, its saved data (input side included) not back yet: it would
                // seem to output on every side, and a Pulser behind it in a moving ring fired backwards.
                if (neighborInputFace == null && !(neighborBlock instanceof MachineToggleBlock)
                        && level.getBlockEntity(neighborPos) instanceof MachineFrameBlockEntity nMachine
                        && nMachine.isLanding()) {
                    return 0;
                }
                return output;
            }
            return 0;
        }

        // --- Wire type: vanilla redstone dust ---
        // Read POWER directly with -1 decay. We can't use dust's getSignal
        // because it's directional and may return 0 if the dust isn't
        // "pointing" at us.
        if (neighborBlock instanceof RedStoneWireBlock) {
            int power = neighborState.getValue(RedStoneWireBlock.POWER);
            return Math.max(0, power - 1);
        }

        // --- Everything else: vanilla source ---
        // Levers, buttons, redstone blocks, comparators, etc.
        // Read via vanilla level.getSignal with scanningPos set to OUR position.
        // This makes our own getDirectSignal return 0 (preventing self-reads
        // through solid blocks) while other instances of the same class can
        // still output normally. For Conductors, any non-null scanningPos
        // suppresses all instances (wire behavior, like vanilla dust).
        scanningPos.set(pos);
        try {
            return level.getSignal(neighborPos, face);
        } finally {
            scanningPos.set(null);
        }
    }

    /**
     * Scan all 6 faces for the best incoming signal.
     *
     * @return int[2]: [bestSignal, bestFaceOrdinal]. bestFaceOrdinal is -1 if no signal.
     */
    public static int[] scanAllFaces(Level level, BlockPos pos, ThreadLocal<BlockPos> scanningPos) {
        int bestSignal = 0;
        int bestFaceOrd = -1;
        for (Direction dir : Direction.values()) {
            int signal = getIncomingSignalFromFace(level, pos, dir, scanningPos);
            if (signal > bestSignal) {
                bestSignal = signal;
                bestFaceOrd = dir.ordinal();
            }
        }
        return new int[]{bestSignal, bestFaceOrd};
    }

    /**
     * Determine which face a source position is on relative to us.
     * Returns null if sourcePos is not an immediate neighbor.
     */
    public static Direction getFaceFromSourcePos(BlockPos myPos, BlockPos sourcePos) {
        int dx = sourcePos.getX() - myPos.getX();
        int dy = sourcePos.getY() - myPos.getY();
        int dz = sourcePos.getZ() - myPos.getZ();

        if (dx == 1 && dy == 0 && dz == 0) return Direction.EAST;
        if (dx == -1 && dy == 0 && dz == 0) return Direction.WEST;
        if (dx == 0 && dy == 1 && dz == 0) return Direction.UP;
        if (dx == 0 && dy == -1 && dz == 0) return Direction.DOWN;
        if (dx == 0 && dy == 0 && dz == 1) return Direction.SOUTH;
        if (dx == 0 && dy == 0 && dz == -1) return Direction.NORTH;
        return null;
    }

    // ========================================================================
    // INTERNAL HELPERS
    // ========================================================================

    /**
     * Get the input face of a neighbor machine block.
     *
     * For Toggle, the input face is stored in the blockstate (INPUT_FACE property)
     * for BlockGetter compatibility. For all others, it's in the block entity.
     * This method checks both sources.
     */
    private static Direction getNeighborInputFace(Level level, BlockPos neighborPos,
                                                   BlockState neighborState) {
        // Toggle stores input face in blockstate
        if (neighborState.getBlock() instanceof MachineToggleBlock) {
            return neighborState.getValue(MachineToggleBlock.INPUT_FACE).getDirection();
        }

        // All others store input face in BE
        BlockEntity nbe = level.getBlockEntity(neighborPos);
        if (nbe instanceof MachineFrameBlockEntity nMachine) {
            return nMachine.getInputFace();
        }
        return null;
    }
}
