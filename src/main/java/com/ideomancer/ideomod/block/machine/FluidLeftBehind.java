package com.ideomancer.ideomod.block.machine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The fluid a full Fluid Pipe leaves where it stood when it is broken (2026-11-26, the Ideomancer:
 * a block that is broken leaves its contents behind instead of carrying them in its item).
 *
 * WHY NOT AT ONCE: the pipe learns that it is going in onRemove, in the middle of the change that
 * removes it. A block put there at that moment makes vanilla report the removal as failed, and a
 * player's break then gives no drops (the same trap as Hollowstone's inner block, 2026-11-15). So
 * the fluid is noted here and put down when the change is over: at the next start or end of that
 * world's tick, whichever comes first.
 *
 * HOW IT IS PUT DOWN: as an emptied bucket would be, by vanilla's own bucket code. Into air or a
 * block a fluid may replace it becomes a source block; a block that takes the fluid into itself
 * takes it; water in an ultra-warm dimension (the Nether) hisses away. If by then something else
 * stands there that no bucket could be emptied into, the fluid is gone.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class FluidLeftBehind {

    private FluidLeftBehind() {}

    private record Left(BlockPos pos, FluidType fluid) {}

    /** Per world: fluid waiting to be put down. */
    private static final Map<Level, List<Left>> WAITING = new WeakHashMap<>();

    /** A Fluid Pipe that stood at {@code pos} is gone and held this fluid (server only). */
    static void leave(Level level, BlockPos pos, FluidType fluid) {
        if (level.isClientSide() || fluid == FluidType.EMPTY) return;
        WAITING.computeIfAbsent(level, l -> new ArrayList<>()).add(new Left(pos.immutable(), fluid));
    }

    /** At the start and at the end of each world's tick. */
    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.level instanceof ServerLevel level) putDown(level);
    }

    private static void putDown(ServerLevel level) {
        List<Left> waiting = WAITING.get(level);
        if (waiting == null || waiting.isEmpty()) return;
        List<Left> now = new ArrayList<>(waiting);
        waiting.clear();
        for (Left left : now) {
            if (level.isLoaded(left.pos())) place(level, left.pos(), left.fluid());
        }
    }

    private static void place(ServerLevel level, BlockPos pos, FluidType fluid) {
        boolean water = fluid == FluidType.WATER;
        BlockState there = level.getBlockState(pos);
        // Vanilla's bucket shows the Nether's smoke only on the client of the player holding it;
        // nobody holds this one, so the hiss and smoke are sent from here (as the pipe's own
        // outlet does when it lets water out in the Nether).
        if (water && level.dimensionType().ultraWarm() && (there.isAir() || there.canBeReplaced(Fluids.WATER))) {
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F,
                    2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    8, 0.3, 0.3, 0.3, 0.0);
            return;
        }
        BucketItem bucket = (BucketItem) (water ? Items.WATER_BUCKET : Items.LAVA_BUCKET);
        bucket.emptyContents(null, level, pos, null);
    }
}
