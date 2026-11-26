package com.ideomancer.ideomod.client.render;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side cache for framed block data during piston transit.
 *
 * When a piston starts moving a FramedBlock, PistonBaseBlockClientMixin
 * captures the inner block ID and facing direction BEFORE vanilla destroys
 * the block entity, and stores them here keyed by destination position.
 *
 * PistonMovingBlockEntityRendererMixin reads from this cache to know which
 * inner block to render and what facing to use during the 2-tick sliding
 * animation.
 *
 * CLIENT-SIDE ONLY. Never access from server code.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class MovingFrameData {

    /**
     * Data stored per framed block in transit.
     * @param innerBlockId Registry name of the inner block (e.g. "minecraft:stone")
     * @param facing       The framed block's FACING direction (for directional inner blocks)
     * @param innerSticky  The framed block's INNER_STICKY value (for constructing correct inner state)
     * @param innerState   For a Hollowstone: its inner block's state as it was put in. Null for a framed block.
     */
    public record FrameTransitInfo(ResourceLocation innerBlockId, Direction facing, int innerSticky, long storedAt,
                                   @Nullable BlockState innerState) {}

    /** Entries older than this are dropped; a piston move takes 100 ms. */
    private static final long KEEP_MS = 1000;

    /**
     * Map of destination position -> transit info.
     * ConcurrentHashMap because render thread and main thread may access
     * simultaneously.
     */
    private static final Map<BlockPos, FrameTransitInfo> TRANSIT_DATA = new ConcurrentHashMap<>();

    private MovingFrameData() {}

    /**
     * Store transit data for a framed block about to enter piston transit.
     *
     * @param destPos      The position where the block will arrive after the move
     * @param innerBlockId The inner block's registry name
     * @param facing       The framed block's FACING property value
     * @param innerSticky  The framed block's INNER_STICKY property value
     */
    public static void store(BlockPos destPos, ResourceLocation innerBlockId,
                              Direction facing, int innerSticky) {
        TRANSIT_DATA.put(destPos.immutable(), new FrameTransitInfo(innerBlockId, facing, innerSticky, System.currentTimeMillis(), null));
    }

    /**
     * Store transit data for a Hollowstone about to enter piston transit: the state of its inner
     * block, which the transit renderer draws as it is (facing and inner sticky are not used).
     *
     * @param destPos    The position where the block will arrive after the move
     * @param innerState The inner block's state
     */
    public static void storeHollowstone(BlockPos destPos, BlockState innerState) {
        TRANSIT_DATA.put(destPos.immutable(), new FrameTransitInfo(
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(innerState.getBlock()),
                Direction.NORTH, 0, System.currentTimeMillis(), innerState));
    }

    /**
     * Look up transit data for a position currently in piston transit.
     *
     * @param pos The position of the MovingPistonBlock (destination position)
     * @return The transit info, or null if not a framed block
     */
    @Nullable
    public static FrameTransitInfo get(BlockPos pos) {
        return TRANSIT_DATA.get(pos);
    }

    /**
     * Remove data for a position.
     */
    public static void remove(BlockPos pos) {
        TRANSIT_DATA.remove(pos);
    }

    /**
     * Clear all transit data.
     */
    public static void clearAll() {
        TRANSIT_DATA.clear();
    }

    /**
     * Drops entries from finished moves. Called as a move starts, in place of clearAll(), which
     * also wiped the entries of another piston that started in the same tick (its framed blocks
     * then rendered hollow in transit).
     */
    public static void prune() {
        long cutoff = System.currentTimeMillis() - KEEP_MS;
        TRANSIT_DATA.values().removeIf(info -> info.storedAt() < cutoff);
    }

    public static int size() {
        return TRANSIT_DATA.size();
    }
}
