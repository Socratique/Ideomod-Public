package com.ideomancer.ideomod.block;

import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Block state properties shared by more than one of our blocks.
 *
 * From 1.20.5 a block state finds a property by the exact object, not by its name: two
 * properties both called "active" are different properties, and asking a block for the one it
 * was not built with throws. 1.20.1 still goes by name, but every property name has one object
 * here too (or vanilla's BlockStateProperties where vanilla has it: powered, lit, power, delay),
 * so the two lines of the mod stay alike.
 *
 * Written by Claude, directed and guided by The Ideomancer.
 */
public final class ModBlockStateProperties {
    private ModBlockStateProperties() {}

    /** Frames and framed blocks: part of a powered frame network. */
    public static final BooleanProperty ACTIVE = BooleanProperty.create("active");

    /** Hollow Stone holding a block; Machine Pipe holding an item. */
    public static final BooleanProperty FILLED = BooleanProperty.create("filled");
}
