package com.ideomancer.ideomod.block.movement;

import com.ideomancer.ideomod.Ideomod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Static registry for block entity data that is in transit during piston moves.
 *
 * When a block with an IPistonMovable block entity is moved by a piston,
 * the block entity's NBT is saved here keyed by DESTINATION position.
 * After the 2-tick animation, PistonMovingBlockEntityMixin retrieves
 * and restores the data into the fresh block entity.
 *
 * CRITICAL: Only PistonMovingBlockEntityMixin should call retrieve().
 * retrieve() CONSUMES (removes) the data. If anything else calls it
 * first (e.g. Block.onPlace()), the data is lost before the mixin
 * can restore it. This was the cause of the original data loss bug.
 *
 * CRITICAL: Only SERVER-side code should call store().
 * MovingBlockEntityData is a shared static map. If client-side code
 * stores data (e.g. from a client block entity with empty inventory),
 * it overwrites the server's valid data. This was the cause of the
 * "client overwrites server" bug.
 *
 * KEY FORMAT (Audit #K):
 * ======================
 * Keys use pipe '|' delimiters between dimension and coordinates, and
 * semicolons ';' between coordinate components:
 *   "minecraft:overworld|0;64;0"
 * Previously used ":" and "," which could collide with modded dimension
 * names containing those characters (e.g., "mymod:my:dimension").
 * Pipe and semicolon are not valid in ResourceLocation strings, so
 * collisions are impossible.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public class MovingBlockEntityData {

    private static final Map<String, CompoundTag> pendingData = new ConcurrentHashMap<>();

    /** The destination a moving block is being put down at right now, on this thread (set by the piston mixin). */
    private static final ThreadLocal<BlockPos> LANDING = new ThreadLocal<>();

    /** Called as a moving block starts its tick: it may land in it. Nested landings keep the outer one. */
    public static void beginLanding(BlockPos pos) {
        if (LANDING.get() == null) LANDING.set(pos.immutable());
    }

    /** Per world: the game time a moving block (any block, not only machines) last landed at each position. */
    private static final Map<net.minecraft.world.level.Level, Map<Long, Long>> LANDED = new java.util.WeakHashMap<>();

    /** Called when a moving block has been put down at {@code pos} (server only). */
    public static void markLanded(net.minecraft.world.level.Level level, BlockPos pos) {
        Map<Long, Long> landed = LANDED.computeIfAbsent(level, l -> new java.util.HashMap<>());
        long now = level.getGameTime();
        if (landed.size() > 4096) landed.values().removeIf(t -> now - t > 4);
        landed.put(pos.asLong(), now);
    }

    /**
     * True if the block at {@code pos} came there by a piston move in the last {@code ticks} ticks, or is
     * being put down there right now. Lets a block that just landed tell a neighbour that moved with it
     * (part of the same machine) from one that was standing there already.
     */
    public static boolean movedWithin(net.minecraft.world.level.Level level, BlockPos pos, int ticks) {
        if (pos.equals(LANDING.get())) return true;
        Map<Long, Long> landed = LANDED.get(level);
        Long t = landed == null ? null : landed.get(pos.asLong());
        return t != null && level.getGameTime() - t <= ticks;
    }

    /** Called as that tick ends, landed or not. */
    public static void endLanding(BlockPos pos) {
        if (pos.equals(LANDING.get())) LANDING.remove();
    }

    /**
     * True while a piston is putting a block down at {@code pos} and has not yet handed back its
     * saved data. Only then: data left behind by a move that never landed (a moving block replaced
     * by a command, say) does not count, or the block later placed there would read as silent.
     */
    public static boolean isLanding(String dimensionKey, BlockPos pos) {
        return pos.equals(LANDING.get()) && pendingData.containsKey(makeKey(dimensionKey, pos));
    }

    public static void store(String dimensionKey, BlockPos destPos, CompoundTag data) {
        String key = makeKey(dimensionKey, destPos);
        pendingData.put(key, data);
        Ideomod.LOGGER.debug("[MovingBEData] STORE key={} dataSize={} mapSize={}",
                key, data.size(), pendingData.size());
    }

    public static CompoundTag retrieve(String dimensionKey, BlockPos pos) {
        String key = makeKey(dimensionKey, pos);
        CompoundTag result = pendingData.remove(key);
        if (result != null) {
            Ideomod.LOGGER.debug("[MovingBEData] RETRIEVE SUCCESS key={} dataSize={}",
                    key, result.size());
        }
        return result;
    }

    public static boolean hasPending(String dimensionKey, BlockPos pos) {
        return pendingData.containsKey(makeKey(dimensionKey, pos));
    }

    /** The data waiting for this destination, without consuming it (for saving the moving block). */
    public static CompoundTag peek(String dimensionKey, BlockPos pos) {
        return pendingData.get(makeKey(dimensionKey, pos));
    }

    /**
     * For a block's getDrops: what the block carries when it is destroyed WHILE A PISTON IS MOVING
     * IT, as a block entity of the block's own kind with the carried data loaded into it. Null
     * when the block is not in mid-move (the usual case) or carries nothing.
     *
     * A moving block is a vanilla moving-piston block. When that is destroyed (an explosion, a
     * mob that breaks blocks, "/setblock ... destroy") vanilla asks the moved block's state for
     * its drops and hands it the MOVING block's block entity. Our blocks looked for their own
     * block entity there, found none, and dropped as if empty; what they carried was thrown away
     * a moment later (the moving block's removal "lands" it, and there is no block left to give
     * the data to). Found by review, 2026-11-26.
     *
     * The data is TAKEN: the waiting copy is removed and the moving block's saved copy cleared,
     * so it can be dropped only once and cannot land in a block put there afterwards. The block
     * entity returned is not in the world (it has no level); it exists to be read by the drop
     * code exactly as the block's real one would be.
     */
    @javax.annotation.Nullable
    public static net.minecraft.world.level.block.entity.BlockEntity takeCarriedForDrops(
            net.minecraft.world.level.block.state.BlockState movedState,
            net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        net.minecraft.world.level.block.entity.BlockEntity given = builder.getOptionalParameter(
                net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        if (!(given instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity moving)
                || !moving.getMovedState().is(movedState.getBlock())) return null;

        net.minecraft.server.level.ServerLevel level = builder.getLevel();
        BlockPos pos = moving.getBlockPos();
        CompoundTag data = retrieve(level.dimension().location().toString(), pos);
        if (given instanceof MovingDataHolder holder) {
            if (data == null) data = holder.ideomod$getSavedMoveData();
            holder.ideomod$clearSavedMoveData();
        }
        if (data == null || !(movedState.getBlock() instanceof net.minecraft.world.level.block.EntityBlock entityBlock)) return null;

        net.minecraft.world.level.block.entity.BlockEntity carried = entityBlock.newBlockEntity(pos, movedState);
        if (!(carried instanceof IPistonMovable movable)) return null;
        movable.loadMovementData(data);
        return carried;
    }

    /**
     * Forgets everything in transit. Called once the server has stopped, after the world is saved
     * (the moving blocks carry their own copy in the save), so one world's in-flight data can
     * never land in another world opened in the same game session.
     */
    public static void clearAll() {
        pendingData.clear();
    }

    /**
     * Build a unique key from dimension + position.
     * Uses '|' between dimension and coords, ';' between x/y/z.
     * Neither character is valid in ResourceLocation strings, so
     * no modded dimension name can create ambiguous keys.
     */
    private static String makeKey(String dimensionKey, BlockPos pos) {
        return dimensionKey + "|" + pos.getX() + ";" + pos.getY() + ";" + pos.getZ();
    }
}
