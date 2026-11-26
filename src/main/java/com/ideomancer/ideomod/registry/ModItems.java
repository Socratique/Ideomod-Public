package com.ideomancer.ideomod.registry;

import com.ideomancer.ideomod.Ideomod;
import com.ideomancer.ideomod.block.frame.FrameMaterial;
import com.ideomancer.ideomod.block.frame.FramedBlockItem;
import com.ideomancer.ideomod.item.RedstoneRodItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for all mod items.
 *
 * Updated by Claude, directed and guided by The Ideomancer.
 */
public class ModItems {
    
    public static final DeferredRegister<Item> ITEMS = 
            DeferredRegister.create(ForgeRegistries.ITEMS, Ideomod.MOD_ID);
    
    
    public static final RegistryObject<Item> ODDSTONE = ITEMS.register("oddstone",
            () -> new BlockItem(ModBlocks.ODDSTONE.get(), new Item.Properties()));

    // Oddstone variants
    public static final RegistryObject<Item> COBBLED_ODDSTONE = ITEMS.register("cobbled_oddstone",
            () -> new BlockItem(ModBlocks.COBBLED_ODDSTONE.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODDSTONE_BRICKS = ITEMS.register("oddstone_bricks",
            () -> new BlockItem(ModBlocks.ODDSTONE_BRICKS.get(), new Item.Properties()));

    // Oddstone walls/stairs/slabs
    public static final RegistryObject<Item> ODDSTONE_WALL = ITEMS.register("oddstone_wall",
            () -> new BlockItem(ModBlocks.ODDSTONE_WALL.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODDSTONE_STAIRS = ITEMS.register("oddstone_stairs",
            () -> new BlockItem(ModBlocks.ODDSTONE_STAIRS.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODDSTONE_SLAB = ITEMS.register("oddstone_slab",
            () -> new BlockItem(ModBlocks.ODDSTONE_SLAB.get(), new Item.Properties()));

    // Cobbled Oddstone walls/stairs/slabs
    public static final RegistryObject<Item> COBBLED_ODDSTONE_WALL = ITEMS.register("cobbled_oddstone_wall",
            () -> new BlockItem(ModBlocks.COBBLED_ODDSTONE_WALL.get(), new Item.Properties()));

    public static final RegistryObject<Item> COBBLED_ODDSTONE_STAIRS = ITEMS.register("cobbled_oddstone_stairs",
            () -> new BlockItem(ModBlocks.COBBLED_ODDSTONE_STAIRS.get(), new Item.Properties()));

    public static final RegistryObject<Item> COBBLED_ODDSTONE_SLAB = ITEMS.register("cobbled_oddstone_slab",
            () -> new BlockItem(ModBlocks.COBBLED_ODDSTONE_SLAB.get(), new Item.Properties()));

    // Oddstone Brick walls/stairs/slabs
    public static final RegistryObject<Item> ODDSTONE_BRICK_WALL = ITEMS.register("oddstone_brick_wall",
            () -> new BlockItem(ModBlocks.ODDSTONE_BRICK_WALL.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODDSTONE_BRICK_STAIRS = ITEMS.register("oddstone_brick_stairs",
            () -> new BlockItem(ModBlocks.ODDSTONE_BRICK_STAIRS.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODDSTONE_BRICK_SLAB = ITEMS.register("oddstone_brick_slab",
            () -> new BlockItem(ModBlocks.ODDSTONE_BRICK_SLAB.get(), new Item.Properties()));

    // Hollowstone
    public static final RegistryObject<Item> HOLLOW_STONE = ITEMS.register("hollow_stone",
            () -> new com.ideomancer.ideomod.block.HollowstoneBlockItem(ModBlocks.HOLLOW_STONE.get(), new Item.Properties()));

    public static final RegistryObject<Item> HOLLOW_STONE_SHARD = ITEMS.register("hollow_stone_shard",
            () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_BLOCK = ITEMS.register("machine_block",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_BLOCK.get(), new Item.Properties()));
    
    public static final RegistryObject<Item> PLACER = ITEMS.register("placer",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.PLACER.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODD_SLIME = ITEMS.register("odd_slime",
            () -> new BlockItem(ModBlocks.ODD_SLIME.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODDSTONE_REPULSER = ITEMS.register("oddstone_repulser",
            () -> new BlockItem(ModBlocks.ODDSTONE_REPULSER.get(), new Item.Properties()));

    public static final RegistryObject<Item> ODDSTONE_ATTRACTOR = ITEMS.register("oddstone_attractor",
            () -> new BlockItem(ModBlocks.ODDSTONE_ATTRACTOR.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_TRACK = ITEMS.register("machine_track",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_TRACK.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_TROLLEY = ITEMS.register("machine_trolley",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_TROLLEY.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_CONDUCTOR = ITEMS.register("machine_conductor",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_CONDUCTOR.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_PIPE = ITEMS.register("machine_pipe",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_FLUID_PIPE = ITEMS.register("machine_fluid_pipe",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_FLUID_PIPE.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_PISTON = ITEMS.register("machine_piston",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_PISTON.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_STICKY_PISTON = ITEMS.register("machine_sticky_piston",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_STICKY_PISTON.get(), new Item.Properties()));

    // No item for MACHINE_PISTON_HEAD -- it is not player-placeable.

    public static final RegistryObject<Item> MACHINE_BRACE = ITEMS.register("machine_brace",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_BRACE.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_STORAGE = ITEMS.register("machine_storage",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_STORAGE.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_SEAT = ITEMS.register("machine_seat",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_SEAT.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_DRILL = ITEMS.register("machine_drill",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_DRILL.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_REPEATER = ITEMS.register("machine_repeater",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_REPEATER.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_TOGGLE = ITEMS.register("machine_toggle",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_TOGGLE.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_TRANSFORMER = ITEMS.register("machine_transformer",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_TRANSFORMER.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_TIMER = ITEMS.register("machine_timer",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_TIMER.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_ENGINE = ITEMS.register("machine_engine",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_ENGINE.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_COUNTER = ITEMS.register("machine_counter",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_COUNTER.get(), new Item.Properties()));
    public static final RegistryObject<Item> MACHINE_PULSER = ITEMS.register("machine_pulser",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_PULSER.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_SLIME_GRABBER = ITEMS.register("machine_slime_grabber",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_SLIME_GRABBER.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_HONEY_GRABBER = ITEMS.register("machine_honey_grabber",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_HONEY_GRABBER.get(), new Item.Properties()));

    public static final RegistryObject<Item> MACHINE_TRANSMITTER = ITEMS.register("machine_transmitter",
            () -> new com.ideomancer.ideomod.item.ContentsBlockItem(ModBlocks.MACHINE_TRANSMITTER.get(), new Item.Properties()));

    public static final RegistryObject<Item> REDSTONE_ROD = ITEMS.register("redstone_rod",
            () -> new RedstoneRodItem(new Item.Properties().stacksTo(1)));

    public static final RegistryObject<Item> STRUCTURE_DEBUG_STICK = ITEMS.register(
            "structure_debug_stick", () -> new Item(new Item.Properties().stacksTo(1)));

    // ========================================================================
    // FRAME BLOCKS
    // ========================================================================

    public static final RegistryObject<Item> IRON_FRAME = ITEMS.register("iron_frame",
            () -> new BlockItem(ModBlocks.IRON_FRAME.get(), new Item.Properties()));

    public static final RegistryObject<Item> COPPER_FRAME = ITEMS.register("copper_frame",
            () -> new BlockItem(ModBlocks.COPPER_FRAME.get(), new Item.Properties()));

    /** Copper nugget, which vanilla 1.20.1 lacks (added in 1.21.9). Edges of the Copper Frame recipe. */
    public static final RegistryObject<Item> COPPER_NUGGET = ITEMS.register("copper_nugget",
            () -> new Item(new Item.Properties()));

    // ========================================================================
    // FRAMED BLOCKS (custom BlockItem with NBT inner block data)
    // ========================================================================

    public static final RegistryObject<Item> IRON_FRAMED_BLOCK = ITEMS.register("iron_framed_block",
            () -> new FramedBlockItem(ModBlocks.IRON_FRAMED_BLOCK.get(),
                    FrameMaterial.IRON, new Item.Properties()));

    public static final RegistryObject<Item> COPPER_FRAMED_BLOCK = ITEMS.register("copper_framed_block",
            () -> new FramedBlockItem(ModBlocks.COPPER_FRAMED_BLOCK.get(),
                    FrameMaterial.COPPER, new Item.Properties()));
}
