package com.ideomancer.ideomod.block.machine;

import com.ideomancer.ideomod.config.IdeomodConfig;
import com.ideomancer.ideomod.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import com.ideomancer.ideomod.block.movement.IPistonMovable;

/**
 * Shared block entity for ALL Machine Family blocks.
 *
 * Stores a single item that determines the block's specialization. When
 * the slot contents change, calls MachineSwapHelper to check if the block
 * type should change. The menu uses PositionBoundContainer so it
 * automatically sees the new block entity after a swap — no rebind needed.
 *
 * Also stores an inputFace for redstone-active specializations (Conductor,
 * Repeater, Toggle, Timer, Transformer, future Pulser/Arm). The input face
 * is the direction from which signal is received; the block outputs on all
 * other faces. Specializations that don't use redstone (Track, Trolley, Frame)
 * ignore this field. inputFace is reset to null on every specialization swap
 * to prevent stale directional data from leaking between specialization types.
 *
 * Also stores repeaterDelay for the Machine Repeater specialization (1-4
 * redstone ticks). Reset to 1 on every specialization swap.
 *
 * Also stores transformerLevel for the Machine Transformer specialization
 * (1-15 signal strength output). Reset to 1 on every specialization swap.
 *
 * Also stores inputWasLow for edge-triggered specializations (Toggle, Timer).
 * Tracks whether the input signal has dropped to 0 since the last activation,
 * arming the block for the next rising edge. Reset to false on every swap.
 *
 * Also stores timerDuration and timerTicksRemaining for the Machine Timer
 * specialization. timerDuration is the player-configured output duration
 * in ticks. timerTicksRemaining counts down while the timer is active.
 * Both reset on specialization swap.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class MachineFrameBlockEntity extends BlockEntity
        implements WorldlyContainer, MenuProvider, IPistonMovable {

    private NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
    private static final int[] SLOTS = {0};

    private static final String TAG_INPUT_FACE = "InputFace";
    private static final String TAG_REPEATER_DELAY = "RepeaterDelay";
    private static final String TAG_TRANSFORMER_LEVEL = "TransformerLevel";
    private static final String TAG_INPUT_WAS_LOW = "InputWasLow";
    private static final String TAG_TRACK_INPUTS = "TrackInputs";
    private static final String TAG_PENDING_EDGE = "PendingEdge";
    private static final String TAG_TIMER_DURATION = "TimerDuration";
    private static final String TAG_COUNTER_TARGET = "CounterTarget";
    private static final String TAG_COUNTER_COUNT = "CounterCount";
    private static final String TAG_TIMER_TICKS_REMAINING = "TimerTicksRemaining";
    private static final String TAG_PULSER_TICKS_REMAINING = "PulserTicksRemaining";
    private static final String TAG_TRANSMITTER_SIGNAL = "TransmitterSignal";
    private static final String TAG_MOVEMENT_POWERED = "MovementPowered";
    private static final String TAG_MOVEMENT_PENDING_TICK = "MovementPendingTick";
    private static final String TAG_TRACK_SEEN = "TrackSeen";
    private static final String TAG_TRACK_PENDING = "TrackPending";
    private static final String TAG_TRACK_PENDING_FROM = "TrackPendingFrom";
    private static final String TAG_DRILL_CUTS = "DrillCuts";

    /**
     * The face from which this block receives redstone signal.
     * Null = no input (unpowered). Used by Conductor, Repeater, Toggle,
     * Timer, Transformer, and future redstone specializations. Signal is
     * output on all faces EXCEPT this one.
     *
     * IMPORTANT: This field is reset to null whenever the specialization
     * item changes (via triggerSwapCheck) to prevent stale directional
     * data from a previous specialization affecting the new one.
     */
    @Nullable
    private Direction inputFace = null;

    /**
     * Delay setting for the Machine Repeater, in redstone ticks (1-4).
     * Each redstone tick = 2 game ticks. Default 1 (fastest).
     * Only meaningful when the block is a MachineRepeaterBlock; other
     * specializations ignore this field.
     *
     * Reset to 1 on every specialization swap (via triggerSwapCheck).
     */
    private int repeaterDelay = 1;

    /**
     * Output level setting for the Machine Transformer (1-15).
     * When powered, the Transformer outputs this signal strength on all
     * non-input faces. Default 1 (minimum).
     * Only meaningful when the block is a MachineTransformerBlock; other
     * specializations ignore this field.
     *
     * Reset to 1 on every specialization swap (via triggerSwapCheck).
     */
    private int transformerLevel = 1;

    /**
     * Edge detection state for edge-triggered specializations (Toggle, Timer).
     * Tracks whether the input signal has been seen at 0 since the last
     * activation event. When true, the next rising edge on the input face
     * triggers the block's action.
     *
     * Reset to false on every specialization swap (via triggerSwapCheck).
     */
    private boolean inputWasLow = false;

    /**
     * Track only: which faces had a redstone signal last time the Track looked (one bit per
     * Direction), so it can pulse on a rising edge. -1 = not known yet (a Track saved before this
     * existed): its first look only records the faces, so an upgraded world gets no stray pulse.
     */
    private int trackInputs = 0;

    /**
     * Track only: the id of the last pulse this Track passed on (it ignores that one if it comes
     * round again), and the pulse it is holding to pass on at its next scheduled tick, with the
     * side it came from. Saved with the block, so a pulse on its way down a line goes on after the
     * chunk is unloaded or the world closed (the scheduled tick is saved by the game). Until
     * 2026-11-27 both were kept in maps in memory: a pulse in flight was lost on unload, and the
     * map of last pulses only ever lost an entry when a Track was removed. Not carried by a piston
     * move: a moved Track starts clean, as it did when a move removed its map entries.
     */
    private boolean trackHasSeen = false;
    private long trackSeen = 0L;
    @Nullable private Direction trackPendingFrom = null;
    private long trackPending = 0L;

    /**
     * Drill only: the cuts in progress (MachineDrillBlock works on this list in its tick). Saved
     * with the block, so a cut goes on from where it was after a save; until 2026-11-27 they were
     * kept in a map in memory and started again from nothing. Not carried by a piston move (a
     * Drill cannot be moved while it cuts).
     */
    private final java.util.List<MachineDrillBlock.Cut> drillCuts = new java.util.ArrayList<>();

    /**
     * Configured output duration for the Machine Timer, in game ticks.
     * Default comes from config (first entry in timer durations array).
     * Only meaningful when the block is a MachineTimerBlock.
     *
     * Reset to config default on every specialization swap.
     */
    // New block entities start at the configured default (timer.default_index). Saving still
    // leaves 20 out and loading still reads a missing value as 20, so saved Timers read back as
    // they always did. (It used to be a fixed 20, so the setting had no effect on new Timers.)
    private int timerDuration = IdeomodConfig.getTimerDefaultDuration();

    /** Machine Counter: fires on every Nth rising edge (N = counterTarget, 1-256). */
    private int counterTarget = 4;
    /** Machine Counter: rising edges counted since it last fired. */
    private int counterCount = 0;

    /**
     * Countdown ticks remaining for the Machine Timer. When the timer
     * turns on, this is set to timerDuration and decrements each tick.
     * When it reaches 0, the timer turns off.
     *
     * Reset to 0 on every specialization swap.
     */
    private int timerTicksRemaining = 0;

    /**
     * Countdown ticks remaining for the Machine Pulser. When the pulser
     * activates, this is set from config (IdeomodConfig.getPulserPulseDuration())
     * and decrements each tick. When it reaches 0, the pulser turns off.
     * No per-block-entity duration field needed — reads from config each time.
     *
     * Reset to 0 on every specialization swap.
     */
    private int pulserTicksRemaining = 0;

    /**
     * Signal strength stored by Machine Transmitter. For a SOURCE, this
     * is the external signal strength received. For a RECEIVER, this is
     * the output strength (source strength minus 1). Other specializations
     * ignore this field.
     *
     * Reset to 0 on every specialization swap.
     */
    private int transmitterSignalStrength = 0;

    /**
     * Transient field used only during piston movement to preserve the
     * POWERED blockstate across the move. Saved in saveMovementData(),
     * restored in loadMovementData(), and applied to the blockstate in
     * onMovementRestored(). Critical for the Toggle (a latch that holds
     * ON without continuous input) — without this, movement resets the
     * default blockstate to POWERED=false.
     */
    private boolean movementPowered = false;

    /**
     * Transient field used only during piston movement: true when this block
     * had a scheduled tick waiting at the moment it was moved (e.g. a Pulser
     * that has seen a rising edge and is about to turn on). Scheduled ticks
     * are lost in transit, so onMovementRestored() re-schedules exactly these
     * (plus powered blocks mid-countdown) and leaves idle blocks alone.
     */
    private boolean movementPendingTick = false;

    /**
     * Transient flag: true from the moment this block has its data back after a piston move until
     * MachineLanding has had it look at its input (the end of that tick). While true the block
     * ignores neighbour changes: the blocks moved with it are set down one by one, so a neighbour
     * may be missing for a moment. Checked in one place, AbstractMachineBlock.neighborChanged.
     * (A Storage also sets it for the tick after it is placed by hand.) Not saved.
     */
    private boolean pistonSettling = false;

    // ========================================================================
    // ARM ANIMATION STATE (for Machine Piston / Sticky Piston)
    // ========================================================================
    // Per-face animation for omnidirectional piston arms.
    // animDirection: +1 = extending, -1 = retracting, 0 = idle
    // progress: 0.0 to 1.0 (advances 0.5 per tick, 2 ticks total)
    // progressO: previous tick's progress (for partialTick interpolation)
    // These fields are transient — not saved to NBT. Animation is short
    // enough (2 ticks) that it doesn't survive chunk unload/reload.
    // Block events re-trigger on chunk load via neighborChanged anyway.

    private final float[] armProgress = new float[6];
    private final float[] armProgressO = new float[6];
    private final int[] armAnimDirection = new int[6]; // +1, -1, or 0

    public MachineFrameBlockEntity(BlockPos pos, BlockState state) {
        this(ModBlockEntities.MACHINE_FRAME.get(), pos, state);
    }

    /**
     * Protected constructor for subclasses (e.g. MachinePipeBlockEntity)
     * that need to register with their own BlockEntityType.
     */
    protected MachineFrameBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type,
                                       BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ========================================================================
    // INPUT FACE (for redstone specializations)
    // ========================================================================

    @Nullable
    public Direction getInputFace() {
        return this.inputFace;
    }

    public void setInputFace(@Nullable Direction face) {
        if (this.inputFace != face) {
            this.inputFace = face;
            this.setChanged();
        }
    }

    // ========================================================================
    // REPEATER DELAY (for Machine Repeater)
    // ========================================================================

    /**
     * Get the repeater delay in redstone ticks (1-4).
     */
    public int getRepeaterDelay() {
        return this.repeaterDelay;
    }

    /**
     * Set the repeater delay in redstone ticks (1-4).
     * Clamps to valid range. Syncs DELAY blockstate if the block is a Repeater.
     */
    public void setRepeaterDelay(int delay) {
        delay = Math.max(1, Math.min(4, delay));
        if (this.repeaterDelay != delay) {
            this.repeaterDelay = delay;
            this.setChanged();

            // Sync the DELAY blockstate property on the block
            if (this.level != null && !this.level.isClientSide()) {
                BlockState state = this.getBlockState();
                if (state.getBlock() instanceof MachineRepeaterBlock) {
                    this.level.setBlock(this.worldPosition,
                            state.setValue(MachineRepeaterBlock.DELAY, delay), 2);
                }
            }
        }
    }

    // ========================================================================
    // TRANSFORMER LEVEL (for Machine Transformer)
    // ========================================================================

    /**
     * Get the transformer output level (1-15).
     */
    public int getTransformerLevel() {
        return this.transformerLevel;
    }

    /**
     * Set the transformer output level (1-15).
     * Clamps to valid range. Syncs OUTPUT_LEVEL blockstate if the block is a Transformer.
     */
    public void setTransformerLevel(int level) {
        level = Math.max(1, Math.min(15, level));
        if (this.transformerLevel != level) {
            this.transformerLevel = level;
            this.setChanged();

            // Sync the OUTPUT_LEVEL blockstate property on the block
            if (this.level != null && !this.level.isClientSide()) {
                BlockState state = this.getBlockState();
                if (state.getBlock() instanceof MachineTransformerBlock) {
                    this.level.setBlock(this.worldPosition,
                            state.setValue(MachineTransformerBlock.OUTPUT_LEVEL, level), 3);
                }
            }
        }
    }

    // ========================================================================
    // TOGGLE / TIMER EDGE DETECTION
    // ========================================================================

    /**
     * Whether the input signal has been seen at 0 since the last activation.
     * Used by Toggle (toggle-off arming) and Timer (re-trigger arming).
     */
    public boolean isInputWasLow() {
        return this.inputWasLow;
    }

    /**
     * Set the edge detection arm state.
     */
    public void setInputWasLow(boolean value) {
        if (this.inputWasLow != value) {
            this.inputWasLow = value;
            this.setChanged();
        }
    }

    /** Track only: the faces that had a redstone signal last time (bit per Direction), or -1 if unknown. */
    /**
     * Toggle only: the face a rising edge arrived on, waiting for the Toggle's scheduled tick to flip.
     * Kept apart from inputFace because a short pulse can drop (clearing inputFace) before that tick:
     * the edge still counts. Not saved: it lives for the two ticks before the flip.
     */
    @Nullable
    private Direction pendingEdge = null;

    /** Game time this block landed from a piston move already outputting (not saved). */
    private long cameBackOnAt = Long.MIN_VALUE;
    /** Game time this block last landed from a piston move (its data restored); not saved. */
    private long landedAt = Long.MIN_VALUE;

    /**
     * True within {@code ticks} ticks after this block landed from a piston move. The rest of its
     * moving group lands around it in that time (farthest from the piston first), and a steady source
     * landing next to it is not a new signal.
     */
    public boolean landedWithin(int ticks) {
        return level != null && landedAt != Long.MIN_VALUE && level.getGameTime() - landedAt <= ticks;
    }

    /** Whether this block landed from a piston move in the last 2 ticks, outputting as it was before. */
    /**
     * True for the moment between a piston setting this block down and handing back its saved data
     * (vanilla places the block, which updates its neighbours, before the mod restores the data).
     */
    public boolean isLanding() {
        return level instanceof ServerLevel && com.ideomancer.ideomod.block.movement.MovingBlockEntityData.isLanding(
                level.dimension().location().toString(), worldPosition);
    }

    public boolean cameBackOn() {
        return this.level != null && this.cameBackOnAt != Long.MIN_VALUE && this.level.getGameTime() - this.cameBackOnAt <= 2;
    }

    /**
     * Whether a signal on {@code face} of the block at {@code pos} is a ghost of a move rather than a
     * rising edge: the neighbour there was already on before a piston moved it and has just landed on
     * again. Its neighbours already answered that signal before the move. A neighbour that was off and
     * turns on after landing (a Transmitter receiver relaying, say) is a real edge.
     */
    public static boolean isGhostEdge(Level level, BlockPos pos, @Nullable Direction face) {
        return face != null && level.getBlockEntity(pos.relative(face)) instanceof MachineFrameBlockEntity n && n.cameBackOn();
    }

    @Nullable
    public Direction getPendingEdge() {
        return this.pendingEdge;
    }

    public void setPendingEdge(@Nullable Direction face) {
        this.pendingEdge = face;
    }

    public int getTrackInputs() {
        return this.trackInputs;
    }

    public void setTrackInputs(int mask) {
        if (this.trackInputs != mask) {
            this.trackInputs = mask;
            this.setChanged();
        }
    }

    /** Marks the chunk as needing a save, without the comparator updates setChanged() also sends. */
    private void markUnsaved() {
        if (this.level != null) this.level.blockEntityChanged(this.worldPosition);
    }

    /** Track: notes the pulse as the last one passed on; false if it already was (it has come round again). */
    public boolean noteTrackPulse(long id) {
        if (this.trackHasSeen && this.trackSeen == id) return false;
        this.trackHasSeen = true;
        this.trackSeen = id;
        markUnsaved();
        return true;
    }

    /** Track: holds a pulse to pass on at the next scheduled tick. */
    public void holdTrackPulse(long id, Direction from) {
        this.trackPending = id;
        this.trackPendingFrom = from;
        markUnsaved();
    }

    public boolean holdsTrackPulse() {
        return this.trackPendingFrom != null;
    }

    public long getHeldTrackPulse() {
        return this.trackPending;
    }

    /** Track: the side the held pulse came from, taking the pulse out; null if none is held. */
    @Nullable
    public Direction takeHeldTrackPulse() {
        Direction from = this.trackPendingFrom;
        if (from != null) {
            this.trackPendingFrom = null;
            markUnsaved();
        }
        return from;
    }

    /** Track: forgets the last pulse and any pulse held (the Track is going). */
    public void forgetTrackPulses() {
        this.trackHasSeen = false;
        this.trackSeen = 0L;
        this.trackPendingFrom = null;
        this.trackPending = 0L;
    }

    /** Drill: the cuts in progress, for MachineDrillBlock to work on. */
    java.util.List<MachineDrillBlock.Cut> getDrillCuts() {
        return this.drillCuts;
    }

    // ========================================================================
    // TIMER DURATION AND COUNTDOWN (for Machine Timer)
    // ========================================================================

    /**
     * Get the configured timer duration in game ticks.
     */
    public static final int MAX_COUNTER_TARGET = 256;

    public int getCounterTarget() {
        return this.counterTarget;
    }

    /** Set N (1-256). The count so far is kept, but never left at or above N. */
    public void setCounterTarget(int target) {
        this.counterTarget = Math.max(1, Math.min(MAX_COUNTER_TARGET, target));
        if (this.counterCount >= this.counterTarget) this.counterCount = 0;
        this.setChanged();
    }

    public int getCounterCount() {
        return this.counterCount;
    }

    public void setCounterCount(int count) {
        this.counterCount = Math.max(0, count);
        this.setChanged();
    }

    public int getTimerDuration() {
        return this.timerDuration;
    }

    /**
     * Set the configured timer duration in game ticks.
     * Does NOT affect a currently-running timer — only the next activation.
     */
    public void setTimerDuration(int duration) {
        duration = Math.max(1, duration);
        if (this.timerDuration != duration) {
            this.timerDuration = duration;
            this.setChanged();
        }
    }

    /**
     * Get the remaining countdown ticks. 0 = timer not running.
     */
    public int getTimerTicksRemaining() {
        return this.timerTicksRemaining;
    }

    /**
     * Set the remaining countdown ticks.
     */
    public void setTimerTicksRemaining(int ticks) {
        this.timerTicksRemaining = Math.max(0, ticks);
        this.setChanged();
    }

    // ========================================================================
    // PULSER COUNTDOWN (for Machine Pulser)
    // ========================================================================

    /**
     * Get the remaining countdown ticks for the Pulser. 0 = not pulsing.
     */
    public int getPulserTicksRemaining() {
        return this.pulserTicksRemaining;
    }

    /**
     * Set the remaining countdown ticks for the Pulser.
     */
    public void setPulserTicksRemaining(int ticks) {
        this.pulserTicksRemaining = Math.max(0, ticks);
        this.setChanged();
    }

    // ========================================================================
    // TRANSMITTER SIGNAL STRENGTH
    // ========================================================================

    /**
     * Get the stored signal strength for the Machine Transmitter.
     * For sources: the external strength received.
     * For receivers: the output strength (source strength - 1).
     */
    public int getTransmitterSignalStrength() {
        return this.transmitterSignalStrength;
    }

    /**
     * Set the stored signal strength for the Machine Transmitter.
     * Clamped to 0-15.
     */
    public void setTransmitterSignalStrength(int strength) {
        int clamped = Math.max(0, Math.min(15, strength));
        if (this.transmitterSignalStrength != clamped) {
            this.transmitterSignalStrength = clamped;
            this.setChanged();
            syncToClients(); // Push updated strength to client for indicator tint
        }
    }

    // ========================================================================
    // PISTON SETTLEMENT
    // ========================================================================

    /** Whether this block is still settling after a piston move (see MachineLanding). */
    public boolean isPistonSettling() {
        return this.pistonSettling;
    }

    /** Set by MachineLanding when the block lands and cleared by it when the whole group is down. */
    public void setPistonSettling(boolean settling) {
        this.pistonSettling = settling;
    }

    // ========================================================================
    // ARM ANIMATION ACCESSORS
    // ========================================================================

    public float getArmProgress(Direction dir) {
        return armProgress[dir.get3DDataValue()];
    }

    public void setArmProgress(Direction dir, float value) {
        armProgress[dir.get3DDataValue()] = value;
    }

    public float getArmProgressO(Direction dir) {
        return armProgressO[dir.get3DDataValue()];
    }

    public void setArmProgressO(Direction dir, float value) {
        armProgressO[dir.get3DDataValue()] = value;
    }

    public int getArmAnimDirection(Direction dir) {
        return armAnimDirection[dir.get3DDataValue()];
    }

    public void setArmAnimDirection(Direction dir, int value) {
        armAnimDirection[dir.get3DDataValue()] = value;
    }

    /**
     * Returns the interpolated arm progress for rendering.
     * Uses partialTick for smooth sub-tick animation.
     */
    public float getArmRenderProgress(Direction dir, float partialTick) {
        return net.minecraft.util.Mth.lerp(partialTick, armProgressO[dir.get3DDataValue()], armProgress[dir.get3DDataValue()]);
    }

    // ========================================================================
    // NBT PERSISTENCE
    // ========================================================================

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, this.items, true);
        if (this.pendingEdge != null) tag.putInt(TAG_PENDING_EDGE, this.pendingEdge.get3DDataValue());
        if (this.inputFace != null) {
            tag.putInt(TAG_INPUT_FACE, this.inputFace.get3DDataValue());
        }
        if (this.repeaterDelay != 1) {
            tag.putInt(TAG_REPEATER_DELAY, this.repeaterDelay);
        }
        if (this.transformerLevel != 1) {
            tag.putInt(TAG_TRANSFORMER_LEVEL, this.transformerLevel);
        }
        if (this.inputWasLow) {
            tag.putBoolean(TAG_INPUT_WAS_LOW, true);
        }
        if (this.timerDuration != 20) {
            tag.putInt(TAG_TIMER_DURATION, this.timerDuration);
        }
        if (this.counterTarget != 4) {
            tag.putInt(TAG_COUNTER_TARGET, this.counterTarget);
        }
        if (this.counterCount != 0) {
            tag.putInt(TAG_COUNTER_COUNT, this.counterCount);
        }
        if (this.timerTicksRemaining > 0) {
            tag.putInt(TAG_TIMER_TICKS_REMAINING, this.timerTicksRemaining);
        }
        if (this.pulserTicksRemaining > 0) {
            tag.putInt(TAG_PULSER_TICKS_REMAINING, this.pulserTicksRemaining);
        }
        if (this.transmitterSignalStrength > 0) {
            tag.putInt(TAG_TRANSMITTER_SIGNAL, this.transmitterSignalStrength);
        }
        if (this.getBlockState().getBlock() instanceof MachineTrackBlock) {
            tag.putInt(TAG_TRACK_INPUTS, this.trackInputs);
        }
        if (this.trackHasSeen) tag.putLong(TAG_TRACK_SEEN, this.trackSeen);
        if (this.trackPendingFrom != null) {
            tag.putLong(TAG_TRACK_PENDING, this.trackPending);
            tag.putInt(TAG_TRACK_PENDING_FROM, this.trackPendingFrom.get3DDataValue());
        }
        if (!this.drillCuts.isEmpty()) tag.put(TAG_DRILL_CUTS, MachineDrillBlock.saveCuts(this.drillCuts));
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        this.items = NonNullList.withSize(1, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, this.items);
        this.pendingEdge = tag.contains(TAG_PENDING_EDGE) ? Direction.from3DDataValue(tag.getInt(TAG_PENDING_EDGE)) : null;
        rememberSpec();
        if (tag.contains(TAG_INPUT_FACE)) {
            this.inputFace = Direction.from3DDataValue(tag.getInt(TAG_INPUT_FACE));
        } else {
            this.inputFace = null;
        }
        if (tag.contains(TAG_REPEATER_DELAY)) {
            this.repeaterDelay = Math.max(1, Math.min(4, tag.getInt(TAG_REPEATER_DELAY)));
        } else {
            this.repeaterDelay = 1;
        }
        if (tag.contains(TAG_TRANSFORMER_LEVEL)) {
            this.transformerLevel = Math.max(1, Math.min(15, tag.getInt(TAG_TRANSFORMER_LEVEL)));
        } else {
            this.transformerLevel = 1;
        }
        this.inputWasLow = tag.getBoolean(TAG_INPUT_WAS_LOW);
        this.trackInputs = tag.contains(TAG_TRACK_INPUTS) ? tag.getInt(TAG_TRACK_INPUTS) : -1;
        this.trackHasSeen = tag.contains(TAG_TRACK_SEEN);
        this.trackSeen = tag.getLong(TAG_TRACK_SEEN);
        this.trackPendingFrom = tag.contains(TAG_TRACK_PENDING_FROM)
                ? Direction.from3DDataValue(tag.getInt(TAG_TRACK_PENDING_FROM)) : null;
        this.trackPending = tag.getLong(TAG_TRACK_PENDING);
        this.drillCuts.clear();
        if (tag.contains(TAG_DRILL_CUTS)) {
            this.drillCuts.addAll(MachineDrillBlock.loadCuts(tag.getList(TAG_DRILL_CUTS, net.minecraft.nbt.Tag.TAG_COMPOUND)));
        }
        if (tag.contains(TAG_TIMER_DURATION)) {
            this.timerDuration = Math.max(1, tag.getInt(TAG_TIMER_DURATION));
        } else {
            this.timerDuration = 20;
        }
        this.counterTarget = tag.contains(TAG_COUNTER_TARGET)
                ? Math.max(1, Math.min(MAX_COUNTER_TARGET, tag.getInt(TAG_COUNTER_TARGET))) : 4;
        this.counterCount = Math.max(0, tag.getInt(TAG_COUNTER_COUNT));
        if (tag.contains(TAG_TIMER_TICKS_REMAINING)) {
            this.timerTicksRemaining = Math.max(0, tag.getInt(TAG_TIMER_TICKS_REMAINING));
        } else {
            this.timerTicksRemaining = 0;
        }
        if (tag.contains(TAG_PULSER_TICKS_REMAINING)) {
            this.pulserTicksRemaining = Math.max(0, tag.getInt(TAG_PULSER_TICKS_REMAINING));
        } else {
            this.pulserTicksRemaining = 0;
        }
        if (tag.contains(TAG_TRANSMITTER_SIGNAL)) {
            this.transmitterSignalStrength = Math.max(0, Math.min(15, tag.getInt(TAG_TRANSMITTER_SIGNAL)));
        } else {
            this.transmitterSignalStrength = 0;
        }
    }

    // ========================================================================
    // CLIENT SYNC
    // ========================================================================

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /**
     * Called on the CLIENT when a block entity data packet arrives
     * (triggered by syncToClients / sendBlockUpdated on the server).
     *
     * Compares transmitter signal strength before and after loading
     * the new data. If the strength changed, requests a model data
     * update which triggers a chunk section rebuild — this causes
     * the block color handler to re-query the BE and update the
     * indicator tint without needing a blockstate property.
     */
    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        int oldStrength = this.transmitterSignalStrength;
        CompoundTag tag = pkt.getTag();
        if (tag != null) {
            this.readingClientUpdate = true;
            try {
                load(tag);
            } finally {
                this.readingClientUpdate = false;
            }
        }
        if (level != null && level.isClientSide() && this.transmitterSignalStrength != oldStrength) {
            requestModelDataUpdate();
        }
    }

    /**
     * True while load is reading what the server sends every client near the block
     * (getUpdateTag) rather than a save. That update leaves out the items only the open GUI shows
     * (a Storage's nine slots, a pipe's item in transit, an Engine's fuel), and the GUI fills them
     * in on its own, so a subclass reading it must leave those as they are, not empty them.
     */
    protected boolean readingClientUpdate = false;

    /** The update a client gets with the chunk: read like the one in onDataPacket. */
    @Override
    public void handleUpdateTag(CompoundTag tag) {
        this.readingClientUpdate = true;
        try {
            super.handleUpdateTag(tag);
        } finally {
            this.readingClientUpdate = false;
        }
    }

    /**
     * What every client near the block is sent. Clients use the settings below (a Transmitter's
     * strength tints it) and the slot's item (which says what the block is; a Fluid Pipe reads its
     * fluid from the bucket); an old world's nested slot item goes as the bare item. Nothing else
     * a machine holds is sent: see readingClientUpdate.
     */
    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = super.getUpdateTag();
        ContainerHelper.saveAllItems(tag, NonNullList.of(ItemStack.EMPTY,
                com.ideomancer.ideomod.util.ContainerNesting.forClients(this.items.get(0))), true);
        if (this.inputFace != null) {
            tag.putInt(TAG_INPUT_FACE, this.inputFace.get3DDataValue());
        }
        if (this.repeaterDelay != 1) {
            tag.putInt(TAG_REPEATER_DELAY, this.repeaterDelay);
        }
        if (this.transformerLevel != 1) {
            tag.putInt(TAG_TRANSFORMER_LEVEL, this.transformerLevel);
        }
        if (this.inputWasLow) {
            tag.putBoolean(TAG_INPUT_WAS_LOW, true);
        }
        if (this.timerDuration != 20) {
            tag.putInt(TAG_TIMER_DURATION, this.timerDuration);
        }
        if (this.counterTarget != 4) {
            tag.putInt(TAG_COUNTER_TARGET, this.counterTarget);
        }
        if (this.counterCount != 0) {
            tag.putInt(TAG_COUNTER_COUNT, this.counterCount);
        }
        if (this.timerTicksRemaining > 0) {
            tag.putInt(TAG_TIMER_TICKS_REMAINING, this.timerTicksRemaining);
        }
        if (this.pulserTicksRemaining > 0) {
            tag.putInt(TAG_PULSER_TICKS_REMAINING, this.pulserTicksRemaining);
        }
        if (this.transmitterSignalStrength > 0) {
            tag.putInt(TAG_TRANSMITTER_SIGNAL, this.transmitterSignalStrength);
        }
        return tag;
    }

    public void syncToClients() {
        if (this.level != null && !this.level.isClientSide()) {
            this.level.sendBlockUpdated(this.worldPosition,
                    this.getBlockState(), this.getBlockState(),
                    Block.UPDATE_CLIENTS);
        }
    }

    // ========================================================================
    // IPISTON MOVABLE
    // ========================================================================

    @Override
    public CompoundTag saveMovementData() {
        CompoundTag tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, this.items, true);
        if (this.inputFace != null) {
            tag.putInt(TAG_INPUT_FACE, this.inputFace.get3DDataValue());
        }
        if (this.repeaterDelay != 1) {
            tag.putInt(TAG_REPEATER_DELAY, this.repeaterDelay);
        }
        if (this.transformerLevel != 1) {
            tag.putInt(TAG_TRANSFORMER_LEVEL, this.transformerLevel);
        }
        if (this.inputWasLow) {
            tag.putBoolean(TAG_INPUT_WAS_LOW, true);
        }
        if (this.timerDuration != 20) {
            tag.putInt(TAG_TIMER_DURATION, this.timerDuration);
        }
        if (this.counterTarget != 4) {
            tag.putInt(TAG_COUNTER_TARGET, this.counterTarget);
        }
        if (this.counterCount != 0) {
            tag.putInt(TAG_COUNTER_COUNT, this.counterCount);
        }
        if (this.timerTicksRemaining > 0) {
            tag.putInt(TAG_TIMER_TICKS_REMAINING, this.timerTicksRemaining);
        }
        if (this.pulserTicksRemaining > 0) {
            tag.putInt(TAG_PULSER_TICKS_REMAINING, this.pulserTicksRemaining);
        }
        if (this.transmitterSignalStrength > 0) {
            tag.putInt(TAG_TRANSMITTER_SIGNAL, this.transmitterSignalStrength);
        }
        if (this.pendingEdge != null) {
            tag.putInt(TAG_PENDING_EDGE, this.pendingEdge.get3DDataValue());  // a flip waiting across the move
        }
        if (this.getBlockState().getBlock() instanceof MachineTrackBlock) {
            tag.putInt(TAG_TRACK_INPUTS, this.trackInputs);  // the sides lit before the move
        }
        // Save the POWERED blockstate so it survives piston movement.
        // Critical for the Toggle (a latch), but saved generically for all
        // machine blocks so none of them flicker OFF during movement.
        if (this.level != null) {
            BlockState currentState = this.level.getBlockState(this.getBlockPos());
            if (currentState.getBlock() instanceof AbstractMachineBlock) {
                tag.putBoolean(TAG_MOVEMENT_POWERED,
                        ((AbstractMachineBlock) currentState.getBlock()).getRedstoneOutput(currentState) > 0);
                if (this.level instanceof ServerLevel serverLevel
                        && serverLevel.getBlockTicks().hasScheduledTick(this.getBlockPos(), currentState.getBlock())) {
                    tag.putBoolean(TAG_MOVEMENT_PENDING_TICK, true);
                }
            }
        }
        return tag;
    }

    @Override
    public void loadMovementData(CompoundTag tag) {
        this.items = NonNullList.withSize(1, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, this.items);
        rememberSpec();
        if (tag.contains(TAG_INPUT_FACE)) {
            this.inputFace = Direction.from3DDataValue(tag.getInt(TAG_INPUT_FACE));
        } else {
            this.inputFace = null;
        }
        if (tag.contains(TAG_REPEATER_DELAY)) {
            this.repeaterDelay = Math.max(1, Math.min(4, tag.getInt(TAG_REPEATER_DELAY)));
        } else {
            this.repeaterDelay = 1;
        }
        if (tag.contains(TAG_TRANSFORMER_LEVEL)) {
            this.transformerLevel = Math.max(1, Math.min(15, tag.getInt(TAG_TRANSFORMER_LEVEL)));
        } else {
            this.transformerLevel = 1;
        }
        this.pendingEdge = tag.contains(TAG_PENDING_EDGE) ? Direction.from3DDataValue(tag.getInt(TAG_PENDING_EDGE)) : null;
        this.inputWasLow = tag.getBoolean(TAG_INPUT_WAS_LOW);
        if (tag.contains(TAG_TIMER_DURATION)) {
            this.timerDuration = Math.max(1, tag.getInt(TAG_TIMER_DURATION));
        } else {
            this.timerDuration = 20;
        }
        this.counterTarget = tag.contains(TAG_COUNTER_TARGET)
                ? Math.max(1, Math.min(MAX_COUNTER_TARGET, tag.getInt(TAG_COUNTER_TARGET))) : 4;
        this.counterCount = Math.max(0, tag.getInt(TAG_COUNTER_COUNT));
        if (tag.contains(TAG_TIMER_TICKS_REMAINING)) {
            this.timerTicksRemaining = Math.max(0, tag.getInt(TAG_TIMER_TICKS_REMAINING));
        } else {
            this.timerTicksRemaining = 0;
        }
        if (tag.contains(TAG_PULSER_TICKS_REMAINING)) {
            this.pulserTicksRemaining = Math.max(0, tag.getInt(TAG_PULSER_TICKS_REMAINING));
        } else {
            this.pulserTicksRemaining = 0;
        }
        if (tag.contains(TAG_TRANSMITTER_SIGNAL)) {
            this.transmitterSignalStrength = Math.max(0, Math.min(15, tag.getInt(TAG_TRANSMITTER_SIGNAL)));
        } else {
            this.transmitterSignalStrength = 0;
        }
        if (tag.contains(TAG_TRACK_INPUTS)) this.trackInputs = tag.getInt(TAG_TRACK_INPUTS);  // a Track's lit sides
        this.movementPowered = tag.getBoolean(TAG_MOVEMENT_POWERED);
        this.movementPendingTick = tag.getBoolean(TAG_MOVEMENT_PENDING_TICK);
        this.setChanged();
    }

    @Override
    public void onMovementRestored(Level level, BlockPos pos) {
        if (this.movementPowered) this.cameBackOnAt = level.getGameTime();
        this.landedAt = level.getGameTime();
        // Scheduled ticks are lost during piston movement. If the block at
        // this position is a redstone machine that uses tick-based processing
        // (Repeater, Transformer, Toggle, Timer, Pulser), schedule a tick so
        // it can resume its countdown or carry out the tick it was waiting for.
        if (level instanceof ServerLevel serverLevel) {
            BlockState state = level.getBlockState(pos);
            Block block = state.getBlock();
            if (block instanceof AbstractMachineBlock) {
                // Its data is back. Once everything moved with it is down too, MachineLanding has it
                // look at its redstone input: the one landing step every machine block shares. Until
                // then it ignores neighbour changes (marked first: the updates below come back to it).
                MachineLanding.landed(level, pos, this);

                boolean skipTick = false;

                // Restore POWERED blockstate for ALL machine
                // blocks that have it, not just Toggle. Vanilla preserves the
                // original blockstate through movedState, but neighbor updates
                // from piston head removal (which fires before vanilla captures
                // blockstates) can cause transient state changes. Explicitly
                // restoring from movementPowered acts as a safety net.
                //
                // Toggle special case: must also restore INPUT_FACE property
                // and skip the tick (tick() on a POWERED toggle means "toggle OFF").
                if (block instanceof MachineToggleBlock && this.movementPowered) {
                    MachineToggleBlock.InputFace inputFaceEnum = this.inputFace != null
                            ? MachineToggleBlock.InputFace.fromDirection(this.inputFace)
                            : MachineToggleBlock.InputFace.NONE;
                    BlockState restoredState = state
                            .setValue(MachineToggleBlock.POWERED, true)
                            .setValue(MachineToggleBlock.INPUT_FACE, inputFaceEnum);
                    if (!restoredState.equals(state)) {
                        level.setBlock(pos, restoredState, 2); // UPDATE_CLIENTS only
                    }
                    // The latch holds: tick() on a powered Toggle means "flip off", so it gets one
                    // only if a flip was waiting when it was moved.
                    skipTick = !this.movementPendingTick;

                } else if (this.movementPowered) {
                    // Non-toggle machine blocks with POWERED property:
                    // Pulser, Timer, Repeater, Transformer, Engine.
                    // Restore POWERED=true and let the tick continue their
                    // countdown / re-evaluation. Use property lookup so this
                    // works generically for any machine block with a "powered"
                    // property, without needing instanceof checks for each type.
                    net.minecraft.world.level.block.state.properties.Property<?> poweredProp =
                            state.getBlock().getStateDefinition().getProperty("powered");
                    if (poweredProp instanceof net.minecraft.world.level.block.state.properties.BooleanProperty bp) {
                        if (!state.getValue(bp)) {
                            // movedState had POWERED=false but we saved POWERED=true.
                            // Restore it.
                            BlockState restoredState = state.setValue(bp, true);
                            level.setBlock(pos, restoredState, 2);
                            state = restoredState; // update local ref for tick scheduling
                        }
                    }
                }
                boolean hadPendingTick = this.movementPendingTick;
                this.movementPowered = false; // consumed
                this.movementPendingTick = false;

                // only blocks that
                // were mid-countdown (POWERED) or had a tick waiting when they
                // were moved get one now. Idle blocks used to get a tick too;
                // tick() turns an unpowered block on whenever its input is lit,
                // so idle Pulsers in a moving ring all fired in the same tick,
                // each one lighting the next. Idle blocks hear about lit
                // neighbours through the normal neighborChanged() edge
                // detection, like any other block.
                boolean currentlyPowered = false;
                net.minecraft.world.level.block.state.properties.Property<?> tickProp =
                        state.getBlock().getStateDefinition().getProperty("powered");
                if (tickProp instanceof net.minecraft.world.level.block.state.properties.BooleanProperty tbp) {
                    currentlyPowered = state.getValue(tbp);
                }
                if (!currentlyPowered && !hadPendingTick) {
                    skipTick = true;
                }

                if (!skipTick && !serverLevel.getBlockTicks().willTickThisTick(pos, block)) {
                    // Stagger tick delays to preserve pulse cascades.
                    // POWERED blocks (mid-countdown) get delay 2 so that UNPOWERED
                    // neighbors can process first at delay 1 and detect the signal
                    // before the sender's countdown expires.  Without this stagger,
                    // both fire at delay 1 and tick ordering is non-deterministic —
                    // the sender can expire before the receiver sees the signal.
                    serverLevel.scheduleTick(pos, block, currentlyPowered ? 2 : 1);
                }

                // It landed while its neighbours were told it was silent (its data was not back yet):
                // a block that is on tells them again, or a lamp, dust or piston beside it stays off.
                if (((AbstractMachineBlock) block).getRedstoneOutput(level.getBlockState(pos)) > 0) {
                    level.updateNeighborsAt(pos, block);
                    for (net.minecraft.core.Direction dir : net.minecraft.core.Direction.values()) {
                        level.updateNeighborsAt(pos.relative(dir), block);
                    }
                }
            }
        }
    }

    // ========================================================================
    // SPECIALIZATION QUERY
    // ========================================================================

    public ItemStack getSpecializationItem() {
        return this.items.get(0);
    }

    public boolean hasSpecialization() {
        return !this.items.get(0).isEmpty();
    }

    // ========================================================================
    // CONTAINER INTERFACE
    // ========================================================================

    @Override
    public int getContainerSize() { return 1; }

    @Override
    public boolean isEmpty() { return this.items.get(0).isEmpty(); }

    @Override
    public ItemStack getItem(int slot) { return this.items.get(slot); }

    /**
     * The item last seen in the specialization slot. The menu's shift-click empties the slot's
     * stack in place before calling setItem, so the slot itself can't say what was taken out;
     * the block still needs to know (a Transmitter switches its channel's receivers off).
     */
    private ItemStack specMemory = ItemStack.EMPTY;

    private void rememberSpec() {
        this.specMemory = this.items.get(0).copy();
    }

    /** Tells the current block that the item behind it is going (before any swap replaces it). */
    private void notifySpecChanging(ItemStack oldStack, ItemStack newStack) {
        if (this.level != null && !this.level.isClientSide()
                && !ItemStack.isSameItemSameTags(oldStack, newStack)) {
            Block block = this.level.getBlockState(this.worldPosition).getBlock();
            if (block instanceof AbstractMachineBlock machineBlock) {
                machineBlock.onSpecItemChanging(this.level, this.worldPosition, oldStack);
            }
        }
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack old = slot == 0 ? this.specMemory.copy() : ItemStack.EMPTY;
        ItemStack result = ContainerHelper.removeItem(this.items, slot, amount);
        if (!result.isEmpty()) {
            if (slot == 0) {
                rememberSpec();
                notifySpecChanging(old, this.items.get(0));
            }
            this.setChanged();
            triggerSwapCheck();
        }
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(this.items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        // The item that is already there, put there again, changes nothing. The menu does this:
        // a drag across the occupied slot with the same item in hand sets the slot to a copy of
        // what it holds, and a click on it with the same item sets it to its own stack. Both used
        // to go through the swap check below, which put the machine's settings back to their
        // defaults (input face, Repeater delay, Timer, Transmitter strength...) and left its block
        // state as it was.
        if (slot == 0 && !stack.isEmpty() && ItemStack.matches(this.items.get(0), stack)) {
            this.items.set(0, stack);
            return;
        }
        ItemStack oldStack = slot == 0 ? this.specMemory.copy() : this.items.get(slot).copy();
        this.items.set(slot, stack);
        if (stack.getCount() > this.getMaxStackSize()) {
            stack.setCount(this.getMaxStackSize());
        }
        if (slot == 0) rememberSpec();

        // PRE-SWAP: Let the current block clean up state tied to the old item
        // (e.g., transmitter turning off old-channel receivers). Must happen
        // BEFORE triggerSwapCheck, which may replace the block entirely.
        notifySpecChanging(oldStack, stack);

        this.setChanged();
        triggerSwapCheck();

        // POST-SWAP: Let the block at this position re-evaluate for the new
        // item. This works for BOTH cases:
        //   - Same block type (oddstone variant swap): this BE is still alive,
        //     re-evaluates for the new channel.
        //   - Cross block type (e.g., conductor → transmitter): checkAndSwap
        //     replaced the block and set the item via setItemDirect. The NEW
        //     block's onSpecItemChanged runs and can now see the spec item.
        if (this.level != null && !this.level.isClientSide()
                && !ItemStack.isSameItemSameTags(oldStack, stack)) {
            Block block = this.level.getBlockState(this.worldPosition).getBlock();
            if (block instanceof AbstractMachineBlock machineBlock) {
                machineBlock.onSpecItemChanged(this.level, this.worldPosition, stack);
            }
        }
    }

    /**
     * Sets the item WITHOUT triggering a swap check. Used by
     * MachineSwapHelper after it has already performed the block swap.
     */
    public void setItemDirect(ItemStack stack) {
        this.items.set(0, stack);
        if (stack.getCount() > this.getMaxStackSize()) {
            stack.setCount(this.getMaxStackSize());
        }
        rememberSpec();
        this.setChanged();
    }

    private void triggerSwapCheck() {
        // Server only. On the client this runs when the open menu fills its slot, and the resets
        // below wiped the client's copy of the settings (a Transmitter's GUI showed strength 0).
        // The client gets its values from the server's sync.
        if (this.level != null && this.level.isClientSide()) return;
        // Clear stale directional data from the previous specialization.
        this.inputFace = null;
        // Reset repeater delay to default (prevents stale delay leaking)
        this.repeaterDelay = 1;
        // Reset transformer level to default (prevents stale level leaking)
        this.transformerLevel = 1;
        // Reset toggle/timer edge detection state
        this.inputWasLow = false;
        // Reset timer fields to defaults
        int[] durations = IdeomodConfig.getTimerDurations();
        int defaultIdx = IdeomodConfig.getTimerDefaultIndex();
        this.timerDuration = (defaultIdx >= 0 && defaultIdx < durations.length)
                ? durations[defaultIdx] : 20;
        this.timerTicksRemaining = 0;
        // Reset counter
        this.counterTarget = 4;
        this.counterCount = 0;
        // Reset pulser countdown
        this.pulserTicksRemaining = 0;
        // Reset transmitter signal strength
        this.transmitterSignalStrength = 0;

        // Reset engine fields (if switching away from engine)
        // Note: MachineEngineBlockEntity has its own fuel fields that are
        // not stored here; the block entity itself is replaced on swap.
        // This reset is a safety net for the base class fields.

        if (this.level != null && !this.level.isClientSide()) {
            MachineSwapHelper.checkAndSwap(this.level, this.worldPosition, this.items.get(0));
        }
    }

    @Override
    public boolean stillValid(Player player) {
        if (this.level.getBlockEntity(this.worldPosition) != this) {
            return false;
        }
        return player.distanceToSqr(
                this.worldPosition.getX() + 0.5,
                this.worldPosition.getY() + 0.5,
                this.worldPosition.getZ() + 0.5
        ) <= 64.0;
    }

    @Override
    public void clearContent() { this.items.clear(); rememberSpec(); }

    @Override
    public int getMaxStackSize() { return 1; }

    // ========================================================================
    // WORLDLY CONTAINER
    // ========================================================================

    @Override
    public int[] getSlotsForFace(net.minecraft.core.Direction side) { return SLOTS; }

    /**
     * What may be put in, by any way of putting things in (the GUI's slots, hoppers, pipes, other
     * mods' item handlers all ask this). The machine slot's item travels inside the block's own
     * item, so it takes nothing that holds items or can; the other slots (a Storage's nine, a
     * pipe's item in transit, an Engine's fuel) refuse only an old world's nested items of ours.
     * See ContainerNesting. setItem itself never refuses: loading a save and the mod's own code
     * go through it, and an old world's nested item must stay where it is.
     */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot == 0
                ? com.ideomancer.ideomod.util.ContainerNesting.fitsMachineSlot(stack)
                : com.ideomancer.ideomod.util.ContainerNesting.fitsInventory(stack);
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable net.minecraft.core.Direction direction) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, net.minecraft.core.Direction direction) {
        // A hopper may put the item that makes a machine into an empty Machine Base, but never
        // takes a machine's item out (it used to: a hopper under a Drill took its pickaxe).
        // Storage, Pipe and Engine expose their own other slots for that.
        return slot != 0;
    }

    // ========================================================================
    // MENU PROVIDER
    // ========================================================================

    @Override
    public Component getDisplayName() {
        return Component.translatable(this.getBlockState().getBlock().getDescriptionId());
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInv, Player player) {
        return new MachineFrameMenu(containerId, playerInv, this.worldPosition);
    }
}
