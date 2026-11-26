package com.ideomancer.ideomod.block.machine;

import com.ideomancer.ideomod.block.frame.FrameActivation;
import com.ideomancer.ideomod.config.IdeomodConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.ticks.TickPriority;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Machine Pulser — fixed-duration pulse generator.
 *
 * Converts any incoming rising-edge signal into a clean, fixed-length pulse.
 * Unlike the Timer (player-configurable duration via GUI buttons), the Pulser
 * has NO GUI controls beyond the specialization slot — its pulse duration is
 * fixed from config ({@code pulser.pulse_duration}, default 2 game ticks).
 *
 * Specialization item: Any vanilla button (tag-based: {@code ideomod:pulser_items}).
 *
 * EDGE DETECTION:
 *   Same rising-edge-only pattern as MachineToggleBlock / MachineTimerBlock.
 *   Uses inputWasLow in MachineFrameBlockEntity to track whether signal has
 *   dropped since last activation. After the pulse expires and output ends,
 *   the block requires a fresh signal (drop + rise) to fire again.
 *
 * PULSE COUNTDOWN:
 *   pulserTicksRemaining (in MachineFrameBlockEntity): counts down each tick.
 *   Duration read from IdeomodConfig.getPulserPulseDuration() each activation.
 *   When POWERED, the block schedules itself every 1 game tick. Each tick
 *   decrements pulserTicksRemaining. When it reaches 0, POWERED -> false.
 *
 * ANTI-FEEDBACK ARCHITECTURE (5 layers, identical to Repeater/Transformer/Timer):
 *   1. getSignal/getDirectSignal: return 0 toward input face, 15 on others.
 *   2. neighborChanged: if POWERED, only respond to input face updates.
 *   3. shouldSignal ThreadLocal: suppresses self-reads through solid blocks.
 *   4. updatingPos ThreadLocal: blocks re-entrant neighborChanged during setBlock.
 *   5. absorbing ThreadLocal: guards onPlace signal snapshot.
 *
 * GUI: No controls beyond the specialization slot (no buttons, no packet).
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class MachinePulserBlock extends AbstractMachineBlock {

    private static final Logger LOGGER = LoggerFactory.getLogger(MachinePulserBlock.class);

    public static final BooleanProperty POWERED = net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

    /**
     * Suppresses both isSignalSource and getDirectSignal during our own scan.
     * Prevents us from reading our own output through adjacent solid blocks.
     * Passed to MachineRedstoneHelper for vanilla signal reads.
     */
    /**
     * Position-based anti-feedback. See MachineRepeaterBlock for full Javadoc.
     * Changed from Boolean to BlockPos for same-type power through solid blocks.
     */
    static final ThreadLocal<BlockPos> shouldSignal = ThreadLocal.withInitial(() -> null);

    /**
     * Stores the position of the pulser currently inside its tick() setBlock call.
     * neighborChanged at THIS position is blocked (prevents stale dust reads).
     */
    private static final ThreadLocal<BlockPos> updatingPos = ThreadLocal.withInitial(() -> null);

    /**
     * Guard for onPlace signal snapshot. When true, the unpowered path in
     * neighborChanged skips scheduling a turn-on tick because onPlace is
     * handling the initial signal absorption.
     */
    private static final ThreadLocal<Boolean> absorbing = ThreadLocal.withInitial(() -> false);

    public MachinePulserBlock(Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any()
                .setValue(POWERED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED);
    }

    @Override
    public MachineType getMachineType() {
        return MachineType.PULSER;
    }

    @Override
    public int getRedstoneOutput(BlockState state) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    // ==================== Redstone Signal Output ====================

    @Override
    public boolean isSignalSource(BlockState state) {
        return true; // Always a signal source — position-based suppression in getSignal/getDirectSignal
    }

    @Override
    public int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (pos.equals(shouldSignal.get())) return 0; // Suppress self-reads only
        if (!state.getValue(POWERED)) return 0;

        // Suppress output toward our input face.
        if (level instanceof Level realLevel) {
            BlockEntity be = realLevel.getBlockEntity(pos);
            if (be instanceof MachineFrameBlockEntity machineBE) {
                Direction inputFace = machineBE.getInputFace();
                // Just landed from a piston move, saved data (input side included) not back yet: silent,
                // or it would light every side for that moment and fire the block behind it.
                if (inputFace == null && machineBE.isLanding()) return 0;
                if (inputFace != null && direction == inputFace.getOpposite()) {
                    return 0;
                }
            }
        }

        return 15;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (pos.equals(shouldSignal.get())) return 0; // Suppress self-reads only
        return getSignal(state, level, pos, direction);
    }

    // ==================== neighborChanged ====================

    @Override
    protected void onNeighborChanged(BlockState state, Level level, BlockPos pos,
                                 Block sourceBlock, BlockPos sourcePos, boolean movedByPiston) {
        if (level.isClientSide()) return;
        if (pos.equals(updatingPos.get())) return;
        if (absorbing.get()) return;

        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof MachineFrameBlockEntity machineBE)) return;

        boolean currentlyPowered = state.getValue(POWERED);

        if (currentlyPowered) {
            // === POWERED: only respond to input face updates ===
            Direction inputFace = machineBE.getInputFace();
            if (inputFace != null) {
                Direction sourceFace = MachineRedstoneHelper.getFaceFromSourcePos(pos, sourcePos);
                if (sourceFace != null && sourceFace != inputFace) {
                    return; // Output face update — ignore
                }
            }

            // While powered (pulse running), track input signal for arming
            // but do NOT affect the countdown — pulse always runs to completion.
            if (inputFace != null) {
                int inputSignal = MachineRedstoneHelper.getIncomingSignalFromFace(level, pos, inputFace, shouldSignal);
                if (inputSignal <= 0) {
                    // Signal dropped while pulse is running. Arm for next trigger.
                    if (!machineBE.isInputWasLow()) {
                        machineBE.setInputWasLow(true);
                        LOGGER.debug("[PULSER] input dropped at {} while running — armed", pos);
                    }
                }
            }

        } else {
            // === UNPOWERED: full scan to find new input ===
            if (machineBE.getPulserTicksRemaining() > 0) {
                // Pulse countdown still active but we're unpowered? Shouldn't happen.
                // Safety: ignore.
                return;
            }

            int[] scan = MachineRedstoneHelper.scanAllFaces(level, pos, shouldSignal);
            int bestSignal = scan[0];
            Direction bestFace = scan[1] >= 0 ? Direction.values()[scan[1]] : null;

            if (bestSignal > 0 && bestFace != null) {
                Direction currentInputFace = machineBE.getInputFace();

                if (currentInputFace != null && currentInputFace == bestFace
                        && !machineBE.isInputWasLow()) {
                    // Pre-existing signal — ignore until it drops and rises
                    LOGGER.debug("[PULSER] pre-existing signal on {} at {} — ignoring", bestFace, pos);
                    return;
                }

                // Genuine rising edge — schedule turn on.
                machineBE.setInputFace(bestFace);
                // An edge from a real signal change counts even if its pulse is short; a neighbour that was
                // already on before a piston move and lands on again is not a new edge (see isGhostEdge).
                if (!movedByPiston && !MachineFrameBlockEntity.isGhostEdge(level, pos, bestFace)) machineBE.setPendingEdge(bestFace);
                if (!level.getBlockTicks().willTickThisTick(pos, this)) {
                    level.scheduleTick(pos, this, 2, TickPriority.HIGH);
                }
            } else if (bestSignal <= 0) {
                // Signal dropped — arm for next trigger
                if (machineBE.getInputFace() != null && !machineBE.isInputWasLow()) {
                    machineBE.setInputWasLow(true);
                    LOGGER.debug("[PULSER] signal dropped at {} — now armed", pos);
                }
                machineBE.setInputFace(null);
            }
        }

        FrameActivation.markDirty(level, pos);
    }

    // ==================== tick ====================

    /**
     * Scheduled tick — handles both initial turn-on and pulse countdown.
     */
    @Override
    public void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        BlockEntity be = level.getBlockEntity(pos);
        if (!(be instanceof MachineFrameBlockEntity machineBE)) return;

        boolean wasPowered = state.getValue(POWERED);

        if (!wasPowered) {
            // UNPOWERED → check if we should turn ON and start pulse.
            Direction currentInput = machineBE.getInputFace();
            // A rising edge seen since the last tick counts even if its pulse is already over
            // (until 2026-11-18 a pulse shorter than the 2-tick delay was ignored).
            Direction edge = machineBE.getPendingEdge();
            machineBE.setPendingEdge(null);
            if (currentInput == null && edge != null) {
                currentInput = edge;
                machineBE.setInputFace(edge);
            }

            // After piston movement, a pulser that expired
            // "clean" (signal gone at expiry) has inputFace=null. Without a
            // scan, it sits idle even though a powered neighbor is adjacent.
            // Do a full face scan to recover the input direction.  In normal
            // gameplay this path is unreachable because neighborChanged always
            // sets inputFace before scheduling tick().
            if (currentInput == null) {
                int[] scan = MachineRedstoneHelper.scanAllFaces(level, pos, shouldSignal);
                if (scan[0] > 0 && scan[1] >= 0) {
                    currentInput = Direction.values()[scan[1]];
                    machineBE.setInputFace(currentInput);
                    LOGGER.debug("[PULSER] tick scan found signal on {} at {} — recovering", currentInput, pos);
                }
            }

            if (currentInput != null) {
                int inputSignal = MachineRedstoneHelper.getIncomingSignalFromFace(level, pos, currentInput, shouldSignal);

                // With no edge seen, a lit input turns it on, unless this block and the block feeding it
                // have just landed together: a steady source that is part of the same moving machine is
                // not a new signal. (Moving up to a source that was standing there still fires it.)
                boolean movedWithItsSource = machineBE.landedWithin(2)
                        && com.ideomancer.ideomod.block.movement.MovingBlockEntityData.movedWithin(level, pos.relative(currentInput), 2);
                boolean risingEdge = edge != null || (inputSignal > 0 && !movedWithItsSource);

                if (risingEdge && !shouldFire(machineBE)) {
                    // A subclass (the Counter) took this edge without firing: absorb it, so the next
                    // one needs the signal to drop and rise again. (A short pulse that is already
                    // over counts as an edge too, and leaves it armed.)
                    machineBE.setInputWasLow(inputSignal <= 0);
                    return;
                }

                if (risingEdge) {
                    // Start the pulse — read duration from config
                    int duration = IdeomodConfig.getPulserPulseDuration();
                    machineBE.setPulserTicksRemaining(duration);
                    machineBE.setInputWasLow(inputSignal <= 0);  // pulse already gone: armed for the next

                    LOGGER.debug("[PULSER] ON at {} input={} duration={}", pos, currentInput, duration);

                    updatingPos.set(pos);
                    try {
                        level.setBlock(pos, state.setValue(POWERED, true), 3);

                        // Notify neighbors of adjacent blocks so power
                        // propagates through solid blocks (like vanilla repeaters do).
                        for (Direction dir : Direction.values()) {
                            level.updateNeighborsAt(pos.relative(dir), this);
                        }
                    } finally {
                        updatingPos.set(null);
                    }

                    // Schedule the first countdown tick
                    level.scheduleTick(pos, this, 1);
                }
            }

        } else {
            // POWERED → pulse countdown
            int remaining = machineBE.getPulserTicksRemaining();
            remaining--;

            if (remaining <= 0) {
                // Pulse expired — turn off
                machineBE.setPulserTicksRemaining(0);

                // Check if input signal is still present for arming
                Direction currentInput = machineBE.getInputFace();
                int remainingSignal = 0;
                if (currentInput != null) {
                    remainingSignal = MachineRedstoneHelper.getIncomingSignalFromFace(level, pos, currentInput, shouldSignal);
                }

                if (remainingSignal > 0) {
                    // Signal still present — absorb it (don't re-trigger)
                    machineBE.setInputWasLow(false);
                    LOGGER.debug("[PULSER] expired at {} — absorbing remaining signal on {}", pos, currentInput);
                } else {
                    // Signal gone — clean state
                    machineBE.setInputFace(null);
                    machineBE.setInputWasLow(false);
                    LOGGER.debug("[PULSER] expired at {} — clean", pos);
                }

                updatingPos.set(pos);
                try {
                    level.setBlock(pos, state.setValue(POWERED, false), 3);

                    // Notify neighbors of adjacent blocks so power
                    // propagates through solid blocks (like vanilla repeaters do).
                    for (Direction dir : Direction.values()) {
                        level.updateNeighborsAt(pos.relative(dir), this);
                    }
                } finally {
                    updatingPos.set(null);
                }

            } else {
                // Pulse still running — save remaining and schedule next tick
                machineBE.setPulserTicksRemaining(remaining);
                level.scheduleTick(pos, this, 1);
            }
        }
    }

    /**
     * Called on each rising edge, just before the pulse starts. The Pulser always fires;
     * the Counter fires only on every Nth edge.
     */
    protected boolean shouldFire(MachineFrameBlockEntity machineBE) {
        return true;
    }

    // ==================== Lifecycle ====================

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos,
                         BlockState oldState, boolean movedByPiston) {
        movedByPiston = placedByPiston(level, pos, movedByPiston);  // a snapped (0-tick) move too
        // Added !movedByPiston guard. During piston movement,
        // block entity data (inputFace, inputWasLow, pulserTicksRemaining) is
        // restored via IPistonMovable.loadMovementData. Running the absorption
        // scan here would overwrite that restored state. onMovementRestored
        // handles rescheduling the countdown tick.
        if (!oldState.is(state.getBlock()) && !level.isClientSide() && !movedByPiston) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof MachineFrameBlockEntity machineBE) {
                absorbing.set(true);
                try {
                    int[] scan = MachineRedstoneHelper.scanAllFaces(level, pos, shouldSignal);
                    int bestSignal = scan[0];
                    Direction bestFace = scan[1] >= 0 ? Direction.values()[scan[1]] : null;

                    if (bestSignal > 0 && bestFace != null) {
                        machineBE.setInputFace(bestFace);
                        machineBE.setInputWasLow(false);
                        LOGGER.debug("[PULSER] placed at {} — absorbed pre-existing signal on {} (strength {})",
                                pos, bestFace, bestSignal);
                    }
                } finally {
                    absorbing.set(false);
                }
            }
            FrameActivation.markDirty(level, pos);
        }
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos,
                          BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            super.onRemove(state, level, pos, newState, movedByPiston);
            // Added !movedByPiston guard. During piston movement,
            // blocks are temporarily removed — firing neighbor updates here would
            // cause unnecessary redstone recalculations mid-move.
            if (!level.isClientSide() && !movedByPiston && state.getValue(POWERED)) {
                for (Direction dir : Direction.values()) {
                    level.updateNeighborsAt(pos.relative(dir), this);
                }
            }
        } else {
            super.onRemove(state, level, pos, newState, movedByPiston);
        }
    }

    @Override
    public void setPlacedBy(net.minecraft.world.level.Level level, BlockPos pos, BlockState state,
                             @javax.annotation.Nullable net.minecraft.world.entity.LivingEntity placer,
                             ItemStack stack) {
        // No-op — pulser doesn't need placement specialization swap logic.
    }
}
