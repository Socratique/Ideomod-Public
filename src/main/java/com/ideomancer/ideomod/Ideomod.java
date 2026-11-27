package com.ideomancer.ideomod;

import com.ideomancer.ideomod.compat.MachineModCompat;
import com.ideomancer.ideomod.config.IdeomodConfig;
import com.ideomancer.ideomod.item.RedstoneRodSignalManager;
import com.ideomancer.ideomod.block.frame.FrameActivation;
import com.ideomancer.ideomod.block.frame.FramedBlock;
import com.ideomancer.ideomod.block.frame.FrameMaterial;
import com.ideomancer.ideomod.block.frame.IFrameBlock;
import com.ideomancer.ideomod.block.machine.MachineFrameBlock;
import com.ideomancer.ideomod.block.machine.IMachineFamily;
import com.ideomancer.ideomod.block.machine.MachineGrabberBlock;
import com.ideomancer.ideomod.block.machine.MachineSwapHelper;
import com.ideomancer.ideomod.network.ModNetworking;
import com.ideomancer.ideomod.registry.ModRecipeSerializers;
import com.ideomancer.ideomod.block.OddSlimeBlock;
import com.ideomancer.ideomod.block.OddstoneBlock;
import com.ideomancer.ideomod.block.movement.StickinessRules;
import com.ideomancer.ideomod.block.movement.StickyType;
import com.ideomancer.ideomod.block.portal.EnderPearlPortalHandler;
import com.ideomancer.ideomod.worldgen.ModFeatures;
import com.ideomancer.ideomod.registry.ModBlockEntities;
import com.ideomancer.ideomod.registry.ModBlocks;
import com.ideomancer.ideomod.registry.ModCreativeTabs;
import com.ideomancer.ideomod.registry.ModItems;
import com.ideomancer.ideomod.registry.ModMenuTypes;
import com.ideomancer.ideomod.registry.ModParticles;
import com.ideomancer.ideomod.multiblock.StructureManager;
import com.ideomancer.ideomod.multiblock.definitions.FurnaceArrayDefinition;
import com.mojang.logging.LogUtils;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;


/**
 * Main mod class for Ideomod
 * A vanilla+ style overhaul mod by Ideomancer
 *
 * Updated by Claude, directed and guided by The Ideomancer.
 */
@Mod(Ideomod.MOD_ID)
public class Ideomod {
    public static final String MOD_ID = "ideomod";
    public static final Logger LOGGER = LogUtils.getLogger();

    public Ideomod() {
        // The game test server only: an empty flat world to test in (before server.properties is read)
        com.ideomancer.ideomod.gametest.GameTestWorld.prepare();
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();
        MachineModCompat.register(modEventBus);

        ModBlocks.BLOCKS.register(modEventBus);
        ModItems.ITEMS.register(modEventBus);
        ModCreativeTabs.CREATIVE_TABS.register(modEventBus);
        ModBlockEntities.BLOCK_ENTITIES.register(modEventBus);
        com.ideomancer.ideomod.registry.ModEntities.ENTITY_TYPES.register(modEventBus);
        ModMenuTypes.MENUS.register(modEventBus);
        ModParticles.PARTICLES.register(modEventBus);
        ModRecipeSerializers.RECIPE_SERIALIZERS.register(modEventBus);
        ModFeatures.FEATURES.register(modEventBus);
        ModFeatures.CHUNK_GENERATORS.register(modEventBus);

        // Register specialization mappings (item -> block) for machine swap system.
        MachineSwapHelper.registerMappings();

        modEventBus.addListener(this::commonSetup);

        MinecraftForge.EVENT_BUS.register(this);

        // Clear Redstone Rod phantom signals on server shutdown
        MinecraftForge.EVENT_BUS.addListener((ServerStoppingEvent e) ->
                RedstoneRodSignalManager.clearAll());
        // Forget machine data in transit once the world is saved (moving blocks keep their own copy)
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.server.ServerStoppedEvent e) ->
                com.ideomancer.ideomod.block.movement.MovingBlockEntityData.clearAll());

        LOGGER.info("Ideomod initializing!");
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // Load config early so all systems have values ready
        IdeomodConfig.loadConfig();

        // Register framed block items for each material before stickiness rules
        FrameMaterial.registerFramedBlockItem(FrameMaterial.IRON, ModItems.IRON_FRAMED_BLOCK::get);
        FrameMaterial.registerFramedBlockItem(FrameMaterial.COPPER, ModItems.COPPER_FRAMED_BLOCK::get);

        // Register network packets (must be done in commonSetup, not constructor)
        ModNetworking.registerPackets();

        registerStickinessRules();
        registerStructureDefinitions();
        registerStructureEventHandlers();
        registerPortalEventHandlers();
        registerFrameActivationTickHandler();
        LOGGER.info("Ideomod common setup complete!");
    }

    /**
     * Registers all stickiness rules for the mod.
     */
    private void registerStickinessRules() {
        // ================================================================
        // GRAB IMMUNITY RULES (type-based)
        // ================================================================

        // --- Rule 1: Non-Oddstone can't grab Oddstone (real, variants, or framed) ---
        StickinessRules.registerGrabImmunity(
                (grabber, target) -> {
                    boolean targetIsOddstone = target.getBlock() instanceof OddstoneBlock
                            || target.getBlock() instanceof com.ideomancer.ideomod.block.CobbledOddstoneBlock
                            || target.getBlock() instanceof com.ideomancer.ideomod.block.OddstoneBricksBlock
                            || target.getBlock() instanceof com.ideomancer.ideomod.block.ISympathetic; // walls, stairs, slabs
                    boolean targetIsFramedOddstone = StickinessRules.isFramedOddstone(target);
                    if (!targetIsOddstone && !targetIsFramedOddstone) return false;

                    if (StickinessRules.isOddstoneType(grabber)) return false;

                    if (targetIsFramedOddstone && target.getValue(FramedBlock.ACTIVE)) {
                        if (MachineFrameBlock.isMachineFamily(grabber.getBlock())) return false;
                        if (StickinessRules.isActiveFrameConnection(grabber, target)) return false;
                    }

                    return true;
                }
        );

        // --- Rule 2: Machine Family can't grab sticky blocks ---
        // Exception: Powered Machine Grabbers can grab their matching sticky type.
        // Slime Grabber (powered) can grab SlimeBlock, Honey Grabber can grab HoneyBlock.
        StickinessRules.registerGrabImmunity(
                (grabber, target) -> {
                    if (!MachineFrameBlock.isMachineFamily(grabber.getBlock())) return false;
                    Block targetBlock = target.getBlock();
                    boolean targetIsSticky = targetBlock instanceof SlimeBlock
                        || targetBlock instanceof HoneyBlock
                        || targetBlock instanceof OddSlimeBlock;
                    if (!targetIsSticky) return false;

                    // Carve-out: powered grabber matching its sticky type
                    if (grabber.getBlock() instanceof MachineGrabberBlock grabberBlock
                            && grabber.getValue(MachineGrabberBlock.POWERED)) {
                        if (grabberBlock.getGrabberType() == MachineGrabberBlock.GrabberType.SLIME
                                && targetBlock instanceof SlimeBlock) {
                            return false; // Allow slime grabber to grab slime
                        }
                        if (grabberBlock.getGrabberType() == MachineGrabberBlock.GrabberType.HONEY
                                && targetBlock instanceof HoneyBlock) {
                            return false; // Allow honey grabber to grab honey
                        }
                    }

                    return true; // Block all other Machine Family from grabbing sticky blocks
                }
        );

        // --- Rule 3: Slime/honey can't grab Odd Slime (mutual exclusion) ---
        StickinessRules.registerGrabImmunity(
                (grabber, target) -> {
                    if (!(target.getBlock() instanceof OddSlimeBlock)) return false;
                    Block grabberBlock = grabber.getBlock();
                    return grabberBlock instanceof SlimeBlock
                        || grabberBlock instanceof HoneyBlock;
                }
        );

        // --- Rule 4: Frame Family can't grab sticky blocks ---
        StickinessRules.registerGrabImmunity(
                (grabber, target) -> {
                    if (!StickinessRules.isFrameFamily(grabber.getBlock())) return false;
                    Block targetBlock = target.getBlock();
                    StickyType targetType = StickyType.of(target);

                    if (targetBlock instanceof SlimeBlock || targetBlock instanceof HoneyBlock
                            || targetBlock instanceof OddSlimeBlock) {
                        if (StickinessRules.hasMatchingInnerSticky(grabber, targetType)) return false;
                        return true;
                    }

                    if (StickinessRules.isOddstoneType(target)) {
                        if (StickinessRules.hasMatchingInnerSticky(grabber, StickyType.ODDSTONE)) return false;
                        if (StickinessRules.isFramedOddstone(target) && target.getValue(FramedBlock.ACTIVE)) {
                            if (StickinessRules.isActiveFrameConnection(grabber, target)) return false;
                        }
                        return true;
                    }

                    return false;
                }
        );

        // --- Rule 5: A switched-on Grabber is grabbed like slime: only by what would grab slime ---
        // Machine blocks accept a switched-on Grabber's grip (IMachineFamily), so the Grabber can
        // hold them as slime does. That agreement must stay one-way: a moving machine block does not
        // drag a switched-on Grabber along, just as it doesn't drag slime (Rule 2). It still comes
        // along with machine blocks that stick to Grabbers by type (Machine Bases, its own kind), and
        // a switched-on Grabber that moves still grabs everything beside it.
        StickinessRules.registerGrabImmunity(
                (grabber, target) -> {
                    if (!(target.getBlock() instanceof MachineGrabberBlock targetGrabber)
                            || !target.getValue(MachineGrabberBlock.POWERED)) return false;
                    if (!(grabber.getBlock() instanceof IMachineFamily grabberMachine)) return false;
                    if (grabber.getBlock() instanceof MachineGrabberBlock
                            && grabber.getValue(MachineGrabberBlock.POWERED)) return false;
                    return !grabberMachine.getMachineType().canStickToMachineType(targetGrabber.getMachineType());
                }
        );

        // ================================================================
        // DIRECTIONAL RULES
        // ================================================================

        // Odd Slime is sticky only when pushed the way it faces.
        StickinessRules.registerDirectionalRule(
                (state, pushDirection) -> {
                    if (!(state.getBlock() instanceof OddSlimeBlock)) return false;
                    return pushDirection != state.getValue(OddSlimeBlock.FACING);
                }
        );

        // So is a framed Odd Slime. (Until 2026-11-27 this one was written out in the piston mixin.)
        StickinessRules.registerDirectionalRule(
                (state, pushDirection) -> {
                    if (!(state.getBlock() instanceof FramedBlock)) return false;
                    if (state.getValue(FramedBlock.INNER_STICKY) != FramedBlock.STICKY_ODD_SLIME) return false;
                    return pushDirection != state.getValue(FramedBlock.FACING);
                }
        );

        LOGGER.info("Registered stickiness rules: 5 grab immunity + 2 directional");
    }

    private void registerStructureDefinitions() {
        StructureManager.registerDefinition(FurnaceArrayDefinition.create());
        LOGGER.info("Registered multiblock structure definitions");
    }

    private void registerStructureEventHandlers() {
        MinecraftForge.EVENT_BUS.register(new StructureManager.EventHandler());
        LOGGER.info("Registered structure event handlers");
    }

    private void registerFrameActivationTickHandler() {
        MinecraftForge.EVENT_BUS.register(new FrameActivation.TickHandler());
        // Machine blocks set down by a piston look at their redstone input once the whole group is down.
        MinecraftForge.EVENT_BUS.register(com.ideomancer.ideomod.block.machine.MachineLanding.class);
        // A broken full Fluid Pipe's fluid is put down where it stood, once the pipe is gone.
        MinecraftForge.EVENT_BUS.register(com.ideomancer.ideomod.block.machine.FluidLeftBehind.class);
        LOGGER.info("Registered frame activation tick handler");
    }

    private void registerPortalEventHandlers() {
        MinecraftForge.EVENT_BUS.register(new EnderPearlPortalHandler());
        // Items and mobs thrown by unlinked portals into chunks that aren't loaded wait for them to load.
        MinecraftForge.EVENT_BUS.register(com.ideomancer.ideomod.block.portal.ScatterQueue.class);
        LOGGER.info("Registered ender pearl portal activation handler");
    }
}
