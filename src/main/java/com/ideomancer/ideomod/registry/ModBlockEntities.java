package com.ideomancer.ideomod.registry;

import com.ideomancer.ideomod.Ideomod;
import com.ideomancer.ideomod.block.HollowstoneBlockEntity;
import com.ideomancer.ideomod.block.frame.FramedBlockEntity;
import com.ideomancer.ideomod.block.machine.MachineEngineBlockEntity;
import com.ideomancer.ideomod.block.machine.MachineFluidPipeBlockEntity;
import com.ideomancer.ideomod.block.machine.MachineFrameBlockEntity;
import com.ideomancer.ideomod.block.machine.MachinePipeBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Registry for all mod block entity types.
 * Uses DeferredRegister for safe, ordered registration.
 *
 * Updated by Claude, directed and guided by The Ideomancer.
 */
public class ModBlockEntities {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Ideomod.MOD_ID);

    /**
     * Machine Base block entity type. Shared by all Machine Family blocks
     * that use the base MachineFrameBlockEntity (single specialization slot):
     * Machine Base, Machine Track, Machine Trolley, Machine Conductor,
     * Machine Piston, Machine Sticky Piston, Machine Brace, Machine Repeater,
     * Machine Toggle, Machine Transformer, Machine Timer.
     * Each specialization stores its trigger item in the single slot.
     */
    public static final RegistryObject<BlockEntityType<MachineFrameBlockEntity>> MACHINE_FRAME =
            BLOCK_ENTITIES.register("machine_frame",
                    () -> BlockEntityType.Builder.of(
                            MachineFrameBlockEntity::new,
                            ModBlocks.MACHINE_BLOCK.get(),
                            ModBlocks.MACHINE_TRACK.get(),
                            ModBlocks.MACHINE_TROLLEY.get(),
                            ModBlocks.MACHINE_CONDUCTOR.get(),
                            ModBlocks.MACHINE_PISTON.get(),
                            ModBlocks.MACHINE_STICKY_PISTON.get(),
                            ModBlocks.MACHINE_BRACE.get(),
                            ModBlocks.MACHINE_DRILL.get(),
                            ModBlocks.MACHINE_SEAT.get(),
                            ModBlocks.MACHINE_REPEATER.get(),
                            ModBlocks.MACHINE_TOGGLE.get(),
                            ModBlocks.MACHINE_TRANSFORMER.get(),
                            ModBlocks.MACHINE_TIMER.get(),
                            ModBlocks.MACHINE_PULSER.get(),
                            ModBlocks.MACHINE_COUNTER.get(),
                            ModBlocks.MACHINE_SLIME_GRABBER.get(),
                            ModBlocks.MACHINE_HONEY_GRABBER.get(),
                            ModBlocks.MACHINE_TRANSMITTER.get()
                    ).build(null));

    /**
     * Machine Engine block entity type. Separate from MACHINE_FRAME because
     * the engine has a fuel slot, ticker, and fuel-specific NBT.
     * Only used by MachineEngineBlock.
     */
    public static final RegistryObject<BlockEntityType<MachineEngineBlockEntity>> MACHINE_ENGINE =
            BLOCK_ENTITIES.register("machine_engine",
                    () -> BlockEntityType.Builder.of(
                            MachineEngineBlockEntity::new,
                            ModBlocks.MACHINE_ENGINE.get()
                    ).build(null));

    /**
     * Machine Pipe block entity type. Separate from MACHINE_FRAME because
     * the pipe has a transit slot, ticker, and pipe-specific NBT.
     * Only used by MachinePipeBlock.
     */
    public static final RegistryObject<BlockEntityType<MachinePipeBlockEntity>> MACHINE_PIPE =
            BLOCK_ENTITIES.register("machine_pipe",
                    () -> BlockEntityType.Builder.of(
                            MachinePipeBlockEntity::new,
                            ModBlocks.MACHINE_PIPE.get()
                    ).build(null));

    /**
     * Machine Storage block entity type. Separate from MACHINE_FRAME because
     * the storage has nine more slots and its own NBT.
     */
    public static final RegistryObject<BlockEntityType<com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity>> MACHINE_STORAGE =
            BLOCK_ENTITIES.register("machine_storage",
                    () -> BlockEntityType.Builder.of(
                            com.ideomancer.ideomod.block.machine.MachineStorageBlockEntity::new,
                            ModBlocks.MACHINE_STORAGE.get()
                    ).build(null));

    /**
     * Machine Fluid Pipe block entity type. Separate from MACHINE_FRAME because
     * the fluid pipe has fluid type tracking, ticker, IFluidHandler capability,
     * and fluid-pipe-specific NBT. Only used by MachineFluidPipeBlock.
     */
    public static final RegistryObject<BlockEntityType<MachineFluidPipeBlockEntity>> MACHINE_FLUID_PIPE =
            BLOCK_ENTITIES.register("machine_fluid_pipe",
                    () -> BlockEntityType.Builder.of(
                            MachineFluidPipeBlockEntity::new,
                            ModBlocks.MACHINE_FLUID_PIPE.get()
                    ).build(null));

    /**
     * Hollowstone block entity type. Stores the inner decorative block identity.
     * Only used by HollowstoneBlock.
     */
    public static final RegistryObject<BlockEntityType<HollowstoneBlockEntity>> HOLLOW_STONE =
            BLOCK_ENTITIES.register("hollow_stone",
                    () -> BlockEntityType.Builder.of(
                            HollowstoneBlockEntity::new,
                            ModBlocks.HOLLOW_STONE.get()
                    ).build(null));

    /** The Placer's nine slots (a dispenser-style container that survives piston moves). */
    public static final RegistryObject<BlockEntityType<com.ideomancer.ideomod.block.PlacerBlockEntity>> PLACER =
            BLOCK_ENTITIES.register("placer",
                    () -> BlockEntityType.Builder.of(
                            com.ideomancer.ideomod.block.PlacerBlockEntity::new,
                            ModBlocks.PLACER.get()
                    ).build(null));

    /**
     * Framed Block entity type. Shared by both iron and copper framed blocks.
     * Stores the inner block identity for behavioral delegation and rendering.
     */
    public static final RegistryObject<BlockEntityType<FramedBlockEntity>> FRAMED_BLOCK =
            BLOCK_ENTITIES.register("framed_block",
                    () -> BlockEntityType.Builder.of(
                            FramedBlockEntity::new,
                            ModBlocks.IRON_FRAMED_BLOCK.get(),
                            ModBlocks.COPPER_FRAMED_BLOCK.get()
                    ).build(null));
}
