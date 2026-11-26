package com.ideomancer.ideomod.block.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The one place where a machine block that a piston has set down looks at its redstone input again.
 *
 * WHY: a moved block is put down in steps. Vanilla places the block (a fresh, empty block entity) and
 * tells it and its neighbours; the mod then hands its saved data back; the other blocks moved with it
 * land around it in the same tick, one after another. Each machine block used to deal with that in its
 * own way (or not at all), so whether a block noticed a signal standing where it landed depended on the
 * block, and on whether something beside it happened to change afterwards.
 *
 * HOW, for every machine block alike, on a full move and on one cut short (vanilla's finalTick):
 *   1. From the moment it is set down until this step has run, the block ignores neighbour changes
 *      ({@link #isSettling}, checked once in AbstractMachineBlock.neighborChanged). What it knew about
 *      its input before the move (input side, armed or not, a pulse waiting, the Track's lit sides, its
 *      on/off state) travels in its saved data and is not touched meanwhile.
 *   2. When every block moved in that tick is down (the end of that tick, or the start of the next for
 *      a block set down outside the world's own tick), each one is handed to
 *      {@link AbstractMachineBlock#afterLanding}, which by default is just the block's ordinary
 *      neighbour-change handling: the same code as when a lever is flipped beside it.
 * The rules then follow from the ordinary handling, with nothing landing-specific in the blocks:
 *   - a source that moved along sits on the same side as before: no change, nothing fires;
 *   - a source that was standing where the block lands is a signal that has just come on;
 *   - a signal that was left behind is a signal that has just gone off.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class MachineLanding {

    private MachineLanding() {}

    /** How long a block that lost its input side gets to turn off before it is asked to look again (the slowest Repeater takes 8 ticks). */
    private static final int LOOK_AGAIN_WITHIN = 12;

    /** Per world: where machine blocks have landed and not yet looked at their input. */
    private static final Map<Level, List<BlockPos>> LANDED = new WeakHashMap<>();

    private record LookAgain(BlockPos pos, long until) {}

    /** Per world: blocks to hand to their ordinary handling once more, when they have turned off. */
    private static final Map<Level, List<LookAgain>> LOOK_AGAIN = new WeakHashMap<>();

    /** A moved machine block has its data back (called by the block entity; server only). */
    static void landed(Level level, BlockPos pos, MachineFrameBlockEntity be) {
        be.setPistonSettling(true);
        LANDED.computeIfAbsent(level, l -> new ArrayList<>()).add(pos.immutable());
    }

    /** True from the moment a piston sets the block at {@code pos} down until it has looked at its input here. */
    public static boolean isSettling(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof MachineFrameBlockEntity be && (be.isPistonSettling() || be.isLanding());
    }

    /**
     * Landing can be two changes at once: the side the block's input was on is empty now, and another
     * side has a signal. A block that watches only its input side while it is on answers the first (it
     * turns off after its delay) and would never hear of the second. This hands it to its ordinary
     * handling once more when it has turned off.
     */
    static void lookAgainWhenOff(Level level, BlockPos pos) {
        LOOK_AGAIN.computeIfAbsent(level, l -> new ArrayList<>())
                .add(new LookAgain(pos.immutable(), level.getGameTime() + LOOK_AGAIN_WITHIN));
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (!(event.level instanceof ServerLevel level)) return;
        settle(level);
        if (event.phase == TickEvent.Phase.END) lookAgain(level);
    }

    private static void settle(ServerLevel level) {
        List<BlockPos> waiting = LANDED.get(level);
        if (waiting == null || waiting.isEmpty()) return;
        List<BlockPos> landed = new ArrayList<>(waiting);
        waiting.clear();
        // All of them stop ignoring their neighbours first, so one block's answer reaches the next.
        List<MachineFrameBlockEntity> settled = new ArrayList<>();
        for (BlockPos pos : landed) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof MachineFrameBlockEntity be && be.isPistonSettling()) {
                be.setPistonSettling(false);
                settled.add(be);
            }
        }
        for (MachineFrameBlockEntity be : settled) {
            if (be.isRemoved()) continue;
            BlockPos pos = be.getBlockPos();
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof AbstractMachineBlock block) block.afterLanding(state, level, pos, be);
        }
    }

    private static void lookAgain(ServerLevel level) {
        List<LookAgain> waiting = LOOK_AGAIN.get(level);
        if (waiting == null || waiting.isEmpty()) return;
        List<LookAgain> due = new ArrayList<>();
        waiting.removeIf(w -> {
            if (!level.isLoaded(w.pos()) || level.getGameTime() > w.until()
                    || !(level.getBlockEntity(w.pos()) instanceof MachineFrameBlockEntity be) || be.isPistonSettling()
                    || !(level.getBlockState(w.pos()).getBlock() instanceof AbstractMachineBlock block)) return true;
            if (block.getRedstoneOutput(level.getBlockState(w.pos())) > 0) return false;   // still on: wait
            due.add(w);
            return true;
        });
        for (LookAgain w : due) {
            BlockState state = level.getBlockState(w.pos());
            state.neighborChanged(level, w.pos(), state.getBlock(), w.pos(), false);
        }
    }
}
