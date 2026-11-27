package com.ideomancer.ideomod.block.movement;

import net.minecraft.world.level.block.piston.PistonStructureResolver;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;

/**
 * The piston structure resolver that most recently succeeded on this thread.
 *
 * Vanilla's PistonBaseBlock.moveBlocks builds a resolver, resolves it, and then asks it for the
 * blocks to move. PistonStructureResolverMixin records each successful resolver here, and the
 * piston mixins read it at the moment moveBlocks asks for that list: so they save machine data
 * (server) and capture framed-block render data (client) from vanilla's own answer, instead of
 * building and resolving a second resolver of their own on every piston move.
 *
 * Not every resolver that succeeds is taken: BlockMoveHelper resolves its own moves and reads the
 * result itself, and vanilla resolves once just to see whether a piston can extend. Such a resolver
 * used to stay here, and with it its level, until the next one came: on the client thread that kept
 * the last world alive after it was left. Now BlockMoveHelper clears what it recorded, leaving a
 * world clears the client thread's, and what is kept is only a weak reference (the caller that will
 * take it holds the resolver itself).
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class ResolvedMoves {

    private static final ThreadLocal<WeakReference<PistonStructureResolver>> LAST = new ThreadLocal<>();

    private ResolvedMoves() {}

    public static void record(PistonStructureResolver resolver) {
        LAST.set(new WeakReference<>(resolver));
    }

    /** The resolver that last succeeded on this thread, cleared as it is taken. */
    @Nullable
    public static PistonStructureResolver take() {
        WeakReference<PistonStructureResolver> resolver = LAST.get();
        LAST.remove();
        return resolver == null ? null : resolver.get();
    }

    /** Forgets this thread's resolver without using it. */
    public static void clear() {
        LAST.remove();
    }
}
